package com.github.drewchase.fabric.transpo.bus;

import com.github.drewchase.fabric.transpo.persistence.ControllerIndex;
import com.github.drewchase.fabric.transpo.persistence.TranspoNetworks;
import com.github.drewchase.fabric.transpo.transfer.ControllerLink;
import com.github.drewchase.fabric.transpo.transfer.ControllerMode;
import com.github.drewchase.fabric.transpo.transfer.Network;
import com.github.drewchase.fabric.transpo.transfer.TransferOrder;
import com.github.drewchase.fabric.transpo.transfer.TransferType;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;

public final class BusRouter extends SavedData {
    private static final Direction[] DIRECTIONS = Direction.values();

    private final Map<ResourceKey<Level>, BusGraph> graphs;
    private final ControllerIndex controllers;
    private final TranspoNetworks networks;
    private final BiConsumer<TransferType, Face> wake;
    private final Map<Face, Plan> plans = new HashMap<>();
    private final Map<UUID, Set<Plan>> byNetwork = new HashMap<>();

    BusRouter(Map<ResourceKey<Level>, BusGraph> graphs, ControllerIndex controllers, TranspoNetworks networks, BiConsumer<TransferType, Face> wake) {
        this.graphs = graphs;
        this.controllers = controllers;
        this.networks = networks;
        this.wake = wake;
    }

    RouteNode route(Face source) {
        Plan plan = plans.get(source);
        if (plan == null) {
            plan = find(source);
            plan.sources.add(source);
            plans.put(source, plan);
            setDirty();
        }
        return plan.root;
    }

    List<RouteNode> nearest(Face source) {
        Plan plan = plans.get(source);
        return plan.nearest.computeIfAbsent(source.bus(), bus -> {
            List<RouteNode> sorted = new ArrayList<>(plan.root.children);
            sorted.sort(Comparator.comparingInt(node -> length(source, node)));
            return sorted;
        });
    }

    boolean reaches(Face source, Face target) {
        BusGraph graph = graphs.get(source.dimension());
        if (graph == null || graph.lineAt(source.bus().asLong()) == null) return false;
        route(source);
        Plan plan = plans.get(source);
        if (plan.destinations == null) {
            plan.destinations = new HashSet<>();
            collect(plan.root, plan.destinations);
        }
        return plan.destinations.contains(target);
    }

    private static void collect(RouteNode node, Set<Face> destinations) {
        if (node.face != null) destinations.add(node.face);
        for (RouteNode child : node.children) collect(child, destinations);
    }

    int length(Face source, RouteNode destination) {
        Plan plan = plans.get(source);
        int tier = destination.tier.ordinal();
        int length = 0;
        for (RouteNode end = destination; ; end = end.parent.parent) {
            GlobalPos from = end.parent.controller;
            Reach reach = new Reach(from != null ? from : GlobalPos.of(source.dimension(), source.bus()), from != null, tier);
            Long2IntOpenHashMap steps = plan.steps.computeIfAbsent(reach, key -> measure(plan.type, key));
            length += end.face != null ? steps.get(end.face.bus().asLong()) : nearest(steps, end.controller.pos()) + 1;
            if (from == null) return Math.max(1, length);
            length++;
        }
    }

    private Long2IntOpenHashMap measure(TransferType type, Reach reach) {
        LongList starts = new LongArrayList();
        if (reach.controller) {
            for (Direction direction : DIRECTIONS) starts.add(reach.from.pos().relative(direction).asLong());
        } else {
            starts.add(reach.from.pos().asLong());
        }
        return graphs.get(reach.from.dimension()).steps(starts, type, reach.tier);
    }

    private static int nearest(Long2IntOpenHashMap steps, BlockPos controller) {
        int nearest = Integer.MAX_VALUE;
        for (Direction direction : DIRECTIONS) {
            int step = steps.get(controller.relative(direction).asLong());
            if (step > 0) nearest = Math.min(nearest, step);
        }
        return nearest == Integer.MAX_VALUE ? 0 : nearest;
    }

    public int planCount() {
        return plans.size();
    }

    private Plan find(Face source) {
        BusGraph graph = graphs.get(source.dimension());
        long bus = source.bus().asLong();
        BusGraph.Line line = graph.lineAt(bus);
        if (line.uniform()) {
            for (Plan plan : line.plans) if (plan.start == line && plan.root.tier.ordinal() == BusGraph.tier(graph.node(bus))) return plan;
        }
        return new Builder(source, graph, bus, line).build();
    }

    void remove(Face source) {
        Plan plan = plans.remove(source);
        if (plan == null) return;
        plan.sources.remove(source);
        if (plan.sources.isEmpty()) forget(plan);
        setDirty();
    }

    void invalidate(BusGraph.Line line) {
        setDirty();
        if (!line.plans.isEmpty()) List.copyOf(line.plans).forEach(this::invalidate);
    }

    void invalidate(UUID network) {
        setDirty();
        Set<Plan> dependents = byNetwork.get(network);
        if (dependents != null) List.copyOf(dependents).forEach(this::invalidate);
    }

    private void invalidate(Plan plan) {
        forget(plan);
        for (Face source : plan.sources) {
            plans.remove(source);
            wake.accept(plan.type, source);
        }
    }

    private void remember(Plan plan) {
        for (BusGraph.Line line : plan.lines) line.plans.add(plan);
        for (UUID network : plan.networks) byNetwork.computeIfAbsent(network, id -> new ReferenceOpenHashSet<>()).add(plan);
    }

    private void forget(Plan plan) {
        for (BusGraph.Line line : plan.lines) line.plans.remove(plan);
        for (UUID network : plan.networks) {
            Set<Plan> dependents = byNetwork.get(network);
            if (dependents != null && dependents.remove(plan) && dependents.isEmpty()) byNetwork.remove(network);
        }
    }

    private record Reach(GlobalPos from, boolean controller, int tier) {
    }

    static final class Plan {
        private final TransferType type;
        private final BusGraph.Line start;
        private final RouteNode root;
        private final Map<BusGraph.Line, ResourceKey<Level>> dimensions = new LinkedHashMap<>();
        private final Set<BusGraph.Line> lines = dimensions.keySet();
        private final Set<UUID> networks = new HashSet<>();
        private final Set<Face> sources = new HashSet<>();
        private final Map<Reach, Long2IntOpenHashMap> steps = new HashMap<>();
        private @Nullable Set<Face> destinations;
        private final Map<BlockPos, List<RouteNode>> nearest = new HashMap<>();

        private Plan(TransferType type, BusGraph.Line start, RouteNode root) {
            this.type = type;
            this.start = start;
            this.root = root;
        }
    }

    private record Step(ResourceKey<Level> dimension, BusGraph graph, long pos, RouteNode parent) {
    }

    private final class Builder {
        private final TransferType type;
        private final BusTier startTier;
        private final Plan plan;
        private final List<ArrayDeque<Step>> queues = new ArrayList<>();
        private final Map<BusGraph, LongOpenHashSet> visitedBuses = new HashMap<>();
        private final Set<BusGraph.Line> visitedLines = new ReferenceOpenHashSet<>();
        private final Set<GlobalPos> visitedControllers = new HashSet<>();
        private final List<RouteNode> branches = new ArrayList<>();

        private Builder(Face source, BusGraph graph, long bus, BusGraph.Line line) {
            int node = graph.node(bus);
            this.type = BusGraph.type(node);
            this.startTier = BusTier.byOrdinal(BusGraph.tier(node));
            this.plan = new Plan(type, line, RouteNode.root(startTier));
            for (int i = 0; i < BusTier.values().length; i++) queues.add(new ArrayDeque<>());
            enter(source.dimension(), graph, bus, plan.root, startTier, true);
        }

        private Plan build() {
            for (int tier = queues.size() - 1; tier >= 0; tier--) {
                ArrayDeque<Step> queue = queues.get(tier);
                BusTier carried = BusTier.byOrdinal(tier);
                for (Step step = queue.poll(); step != null; step = queue.poll()) expand(step, carried);
            }
            for (int i = branches.size() - 1; i >= 0; i--) {
                RouteNode branch = branches.get(i);
                if (branch.children.isEmpty()) continue;
                branch.sort();
                branch.parent.children.add(branch);
            }
            plan.root.sort();
            remember(plan);
            return plan;
        }

        private void expand(Step step, BusTier carried) {
            BusGraph.Line line = step.graph.lineAt(step.pos);
            plan.dimensions.put(line, step.dimension);
            if (line.uniform()) {
                for (long end : line.ends) visit(step, end, carried);
                return;
            }
            visit(step, step.pos, carried);
            for (Direction direction : DIRECTIONS) {
                enter(step.dimension, step.graph, BusGraph.relative(step.pos, direction), step.parent, carried, true);
            }
        }

        private void enter(ResourceKey<Level> dimension, BusGraph graph, long pos, RouteNode parent, BusTier carried, boolean local) {
            int node = graph.node(pos);
            if (node == 0 || BusGraph.type(node) != type) return;
            BusGraph.Line line = graph.lineAt(pos);
            if (line.uniform() ? !visitedLines.add(line) : !visitedBuses.computeIfAbsent(graph, key -> new LongOpenHashSet()).add(pos)) return;
            ArrayDeque<Step> queue = queues.get(Math.min(carried.ordinal(), BusGraph.tier(node)));
            Step step = new Step(dimension, graph, pos, parent);
            if (local) queue.addFirst(step);
            else queue.addLast(step);
        }

        private void visit(Step step, long pos, BusTier carried) {
            int node = step.graph.node(pos);
            BlockPos bus = BlockPos.of(pos);
            boolean shared = step.parent == plan.root && carried == startTier && BusGraph.tier(node) == startTier.ordinal();
            for (Direction direction : DIRECTIONS) {
                FaceMode mode = BusGraph.mode(node, direction);
                if (mode == FaceMode.PUSH) {
                    step.parent.children.add(RouteNode.destination(step.parent, Face.ofBus(step.dimension, bus, direction), carried));
                } else if (mode == FaceMode.PULL && shared) {
                    Face source = Face.ofBus(step.dimension, bus, direction);
                    if (plans.putIfAbsent(source, plan) == null) plan.sources.add(source);
                }
                if (BusGraph.touchesController(node)) cross(GlobalPos.of(step.dimension, bus.relative(direction)), step.parent, carried);
            }
        }

        private void cross(GlobalPos input, RouteNode parent, BusTier carried) {
            ControllerLink link = controllers.get(input);
            if (link == null || link.mode() != ControllerMode.INPUT || !visitedControllers.add(input)) return;
            Network network = networks.network(link.network());
            if (network == null || network.getType() != type) return;
            plan.networks.add(link.network());
            RouteNode entry = branch(RouteNode.controller(parent, input, link.network(), link.order(), carried));
            for (GlobalPos output : controllers.controllers(link.network())) {
                ControllerLink exit = controllers.get(output);
                BusGraph graph = graphs.get(output.dimension());
                if (graph == null || exit.mode() != ControllerMode.OUTPUT || !visitedControllers.add(output)) continue;
                RouteNode branch = branch(RouteNode.controller(entry, output, null, exit.order(), carried));
                for (Direction direction : DIRECTIONS) {
                    enter(output.dimension(), graph, output.pos().relative(direction).asLong(), branch, carried, false);
                }
            }
        }

        private RouteNode branch(RouteNode node) {
            branches.add(node);
            return node;
        }
    }

    @Override
    public @NotNull CompoundTag save(CompoundTag tag) {
        CompoundTag revisions = new CompoundTag();
        graphs.forEach((dimension, graph) -> revisions.putInt(dimension.location().toString(), graph.revision()));
        ListTag list = new ListTag();
        for (Plan plan : new ReferenceOpenHashSet<>(plans.values())) list.add(savePlan(plan));
        tag.putInt("DataVersion", 1);
        tag.put("revisions", revisions);
        tag.put("plans", list);
        return tag;
    }

    private static CompoundTag savePlan(Plan plan) {
        CompoundTag tag = new CompoundTag();
        tag.putString("type", plan.type.id());
        ListTag sources = new ListTag();
        for (Face source : plan.sources) sources.add(source.save());
        ListTag lines = new ListTag();
        plan.dimensions.forEach((line, dimension) -> {
            CompoundTag entry = new CompoundTag();
            entry.putString("dimension", dimension.location().toString());
            entry.putInt("id", line.id);
            lines.add(entry);
        });
        ListTag networks = new ListTag();
        for (UUID network : plan.networks) networks.add(NbtUtils.createUUID(network));
        ListTag routes = new ListTag();
        List<RouteNode> nodes = new ArrayList<>();
        Map<RouteNode, Integer> indexes = new HashMap<>();
        nodes.add(plan.root);
        for (int i = 0; i < nodes.size(); i++) {
            RouteNode node = nodes.get(i);
            indexes.put(node, i);
            nodes.addAll(node.children);
            CompoundTag entry = node.face != null ? node.face.save() : node.controller != null ? Face.savePos(node.controller) : new CompoundTag();
            if (node.parent != null) entry.putInt("parent", indexes.get(node.parent));
            if (node.network != null) entry.putUUID("network", node.network);
            entry.putString("order", node.order.getId());
            entry.putByte("tier", (byte) node.tier.ordinal());
            entry.putInt("cursor", node.cursor);
            routes.add(entry);
        }
        tag.put("sources", sources);
        tag.put("lines", lines);
        tag.put("networks", networks);
        tag.put("routes", routes);
        return tag;
    }

    void load(CompoundTag tag) {
        CompoundTag revisions = tag.getCompound("revisions");
        for (Map.Entry<ResourceKey<Level>, BusGraph> entry : graphs.entrySet()) {
            if (revisions.getInt(entry.getKey().location().toString()) != entry.getValue().revision()) return;
        }
        for (Tag element : tag.getList("plans", Tag.TAG_COMPOUND)) loadPlan((CompoundTag) element);
    }

    private void loadPlan(CompoundTag tag) {
        Map<BusGraph.Line, ResourceKey<Level>> dimensions = new LinkedHashMap<>();
        for (Tag element : tag.getList("lines", Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag) element;
            ResourceLocation id = ResourceLocation.tryParse(entry.getString("dimension"));
            if (id == null) return;
            ResourceKey<Level> dimension = ResourceKey.create(Registries.DIMENSION, id);
            BusGraph graph = graphs.get(dimension);
            BusGraph.Line line = graph == null ? null : graph.line(entry.getInt("id"));
            if (line == null) return;
            dimensions.put(line, dimension);
        }
        ListTag routes = tag.getList("routes", Tag.TAG_COMPOUND);
        if (dimensions.isEmpty() || routes.isEmpty()) return;
        List<RouteNode> nodes = new ArrayList<>(routes.size());
        for (int i = 0; i < routes.size(); i++) {
            CompoundTag entry = routes.getCompound(i);
            BusTier tier = BusTier.byOrdinal(entry.getByte("tier"));
            RouteNode node;
            if (i == 0) {
                node = RouteNode.root(tier);
            } else {
                int index = entry.getInt("parent");
                if (index < 0 || index >= i) return;
                RouteNode parent = nodes.get(index);
                TransferOrder order = TransferOrder.fromId(entry.getString("order"));
                Face face = entry.contains("side") ? Face.load(entry) : null;
                GlobalPos controller = face == null ? Face.loadPos(entry) : null;
                if (order == null || face == null && controller == null) return;
                node = face != null
                        ? RouteNode.destination(parent, face, tier)
                        : RouteNode.controller(parent, controller, entry.hasUUID("network") ? entry.getUUID("network") : null, order, tier);
                parent.children.add(node);
            }
            node.cursor = entry.getInt("cursor");
            nodes.add(node);
        }
        Plan plan = new Plan(TransferType.fromId(tag.getString("type")), dimensions.keySet().iterator().next(), nodes.get(0));
        plan.dimensions.putAll(dimensions);
        for (Tag network : tag.getList("networks", Tag.TAG_INT_ARRAY)) plan.networks.add(NbtUtils.loadUUID(network));
        for (Tag element : tag.getList("sources", Tag.TAG_COMPOUND)) {
            Face source = Face.load((CompoundTag) element);
            if (source != null && plans.putIfAbsent(source, plan) == null) plan.sources.add(source);
        }
        if (!plan.sources.isEmpty()) remember(plan);
    }
}
