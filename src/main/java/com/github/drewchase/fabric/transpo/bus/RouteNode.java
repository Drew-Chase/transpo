package com.github.drewchase.fabric.transpo.bus;

import com.github.drewchase.fabric.transpo.compat.Vanilla;
import com.github.drewchase.fabric.transpo.transfer.TransferOrder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

final class RouteNode {
    private static final Comparator<RouteNode> STABLE = Comparator
            .comparing((RouteNode node) -> node.dimension().location())
            .thenComparing(RouteNode::pos)
            .thenComparingInt(node -> node.face == null ? 0 : node.face.side().ordinal());

    final @Nullable RouteNode parent;
    final @Nullable Face face;
    final @Nullable GlobalPos controller;
    final @Nullable UUID network;
    final TransferOrder order;
    final BusTier tier;
    final List<RouteNode> children = new ArrayList<>(0);
    int cursor;
    private @Nullable Path path;
    private @Nullable BusTier fastest;

    private RouteNode(@Nullable RouteNode parent, @Nullable Face face, @Nullable GlobalPos controller, @Nullable UUID network, TransferOrder order, BusTier tier) {
        this.parent = parent;
        this.face = face;
        this.controller = controller;
        this.network = network;
        this.order = order;
        this.tier = tier;
    }

    static RouteNode root(BusTier tier) {
        return new RouteNode(null, null, null, null, TransferOrder.ROUND_ROBIN, tier);
    }

    /** The start of a route that begins at a network's storage instead of at a bus. */
    static RouteNode storage(UUID network, BusTier tier) {
        return new RouteNode(null, null, null, network, TransferOrder.ROUND_ROBIN, tier);
    }

    static RouteNode controller(RouteNode parent, GlobalPos controller, @Nullable UUID network, TransferOrder order, BusTier tier) {
        return new RouteNode(parent, null, controller, network, order, tier);
    }

    static RouteNode destination(RouteNode parent, Face face, BusTier tier) {
        return new RouteNode(parent, face, null, null, TransferOrder.ROUND_ROBIN, tier);
    }

    ResourceKey<Level> dimension() {
        return face != null ? face.dimension() : controller.dimension();
    }

    BlockPos pos() {
        return face != null ? face.pos() : controller.pos();
    }

    void sort() {
        children.sort(order == TransferOrder.NEAREST_FIRST && controller != null ? Comparator.comparingDouble(this::distance).thenComparing(STABLE) : STABLE);
    }

    private double distance(RouteNode node) {
        return controller.dimension() == node.dimension() ? controller.pos().distSqr(node.pos()) : Double.MAX_VALUE;
    }

    /** The highest tier that reaches a destination below this node. */
    BusTier fastest() {
        if (fastest == null) {
            fastest = face != null ? tier : BusTier.TIER_1;
            for (RouteNode child : children) if (child.fastest().ordinal() > fastest.ordinal()) fastest = child.fastest();
        }
        return fastest;
    }

    Path path() {
        if (path == null) {
            path = to(parent);
        }
        return path;
    }

    /** The way to a node, with the node itself. */
    private static Path to(@Nullable RouteNode end) {
        List<UUID> networks = new ArrayList<>();
        List<Hop> controllers = new ArrayList<>();
        for (RouteNode node = end; node != null; node = node.parent) {
            // An Output controller belongs to the network its parent entered.
            if (node.controller != null) controllers.add(new Hop(node.network != null ? node.network : node.parent.network, node.controller));
            if (node.network != null) networks.add(node.network);
        }
        Collections.reverse(networks);
        Collections.reverse(controllers);
        return new Path(networks, controllers);
    }

    /** What this Input controller leads to, for energy that ends in the batteries of its network. */
    Entrance entrance() {
        return new Entrance(tier, to(this));
    }

    record Path(List<UUID> networks, List<Hop> controllers) {
        static final Path NONE = new Path(List.of(), List.of());

        void save(CompoundTag tag) {
            ListTag networks = new ListTag();
            for (UUID network : this.networks) networks.add(Vanilla.tag(network));
            ListTag controllers = new ListTag();
            for (Hop hop : this.controllers) {
                CompoundTag controller = Face.savePos(hop.controller());
                if (hop.network() != null) controller.putUUID("network", hop.network());
                controllers.add(controller);
            }
            tag.put("networks", networks);
            tag.put("controllers", controllers);
        }

        static Path load(CompoundTag tag) {
            List<UUID> networks = new ArrayList<>();
            for (Tag network : tag.getList("networks", Tag.TAG_INT_ARRAY)) networks.add(Vanilla.uuid(network));
            List<Hop> controllers = new ArrayList<>();
            for (Tag element : tag.getList("controllers", Tag.TAG_COMPOUND)) {
                CompoundTag entry = (CompoundTag) element;
                GlobalPos controller = Face.loadPos(entry);
                if (controller != null) controllers.add(new Hop(entry.hasUUID("network") ? entry.getUUID("network") : null, controller));
            }
            return new Path(networks, controllers);
        }
    }

    /** How a source reaches a network: the slowest bus on the way, and the way up to the Input controller of that network. */
    record Entrance(BusTier tier, Path path) {
    }

    /** A controller on the way, and the network it is linked to, which cargo saved by older versions does not know. */
    record Hop(@Nullable UUID network, GlobalPos controller) {
    }
}
