package com.github.drewchase.fabric.transpo.bus;

import com.github.drewchase.fabric.transpo.compat.Vanilla;
import com.github.drewchase.fabric.transpo.compat.ModSavedData;
import com.github.drewchase.fabric.transpo.block.NetworkBatteryBlock;
import com.github.drewchase.fabric.transpo.block.NetworkPort;
import com.github.drewchase.fabric.transpo.block.TransferBusBlock;
import com.github.drewchase.fabric.transpo.block.entity.TransferBusBlockEntity;
import com.github.drewchase.fabric.transpo.config.Settings;
import com.github.drewchase.fabric.transpo.persistence.BatteryIndex;
import com.github.drewchase.fabric.transpo.persistence.ControllerIndex.Port;
import com.github.drewchase.fabric.transpo.persistence.ControllerIndex;
import com.github.drewchase.fabric.transpo.persistence.NodeIndex;
import com.github.drewchase.fabric.transpo.persistence.TranspoNetworks;
import com.github.drewchase.fabric.transpo.platform.Events;
import com.github.drewchase.fabric.transpo.portal.PortalSystem;
import com.github.drewchase.fabric.transpo.storage.BlockStorages;
import com.github.drewchase.fabric.transpo.storage.Moves;
import com.github.drewchase.fabric.transpo.storage.Storage;
import com.github.drewchase.fabric.transpo.transfer.Access;
import com.github.drewchase.fabric.transpo.transfer.ControllerLink;
import com.github.drewchase.fabric.transpo.transfer.Network;
import com.github.drewchase.fabric.transpo.transfer.TransferOrder;
import com.github.drewchase.fabric.transpo.transfer.TransferType;
import it.unimi.dsi.fastutil.longs.LongArrays;
import it.unimi.dsi.fastutil.longs.LongList;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;
import java.util.stream.LongStream;

public final class BusSystem {
    private static final List<TransferKind<?>> KINDS = List.of(ItemTransferKind.INSTANCE, FluidTransferKind.INSTANCE, EnergyTransferKind.INSTANCE);
    private static final Direction[] DIRECTIONS = Direction.values();
    private static final int AUDITS_PER_TICK = 32;
    /** How many ticks {@link #stats()} looks back. */
    public static final int MEASURED_TICKS = 100;
    private static final int MAX_PULLING = 5;

    private static @Nullable BusSystem instance;

    private final MinecraftServer server;
    private final ControllerIndex controllers;
    private final TranspoNetworks networks;
    private final BatteryIndex batteries;
    private final Map<ResourceKey<Level>, BusGraph> graphs = new HashMap<>();
    private final Map<ResourceKey<Level>, Audit> audits = new HashMap<>();
    private final Map<TransferType, TransferEngine<?>> engines = new EnumMap<>(TransferType.class);
    private final BusRouter router;
    private Iterator<Port> controllerAudit = Collections.emptyIterator();
    private Iterator<GlobalPos> batteryAudit = Collections.emptyIterator();
    private boolean converting;
    /** Sides of buses next to blocks of other mods, to look at after the tick in which something changed there. */
    private final Set<Face> changed = new LinkedHashSet<>();
    private final long[] nanos = new long[MEASURED_TICKS];
    private int measured;
    private long asked = Long.MIN_VALUE;

    private BusSystem(MinecraftServer server) {
        this.server = server;
        this.controllers = ControllerIndex.get(server);
        this.networks = TranspoNetworks.get(server);
        this.batteries = BatteryIndex.get(server);
        for (ServerLevel level : server.getAllLevels()) loadGraph(level);
        router = ModSavedData.of(server.overworld(), tag -> {
            BusRouter loaded = createRouter(networks);
            loaded.load(tag);
            return loaded;
        }, () -> createRouter(networks), "transpo_routes");
        for (TransferKind<?> kind : KINDS) engines.put(kind.type(), new TransferEngine<>(this, kind, networks, batteries));
        controllers.setListener(this::controllerChanged);
        batteries.setListener(this::batteriesChanged);
        batteries.networks().forEach(network -> engines.get(TransferType.ENERGY).drain(network));
        for (ServerLevel level : server.getAllLevels()) addSources(level);
    }

    private BusRouter createRouter(TranspoNetworks networks) {
        return new BusRouter(graphs, controllers, networks, (type, face) -> engines.get(type).wake(face));
    }

    public static void register() {
        Events.beforeBlockBreak((level, player, pos, state) -> mayBreak(level, pos, state, player));
        Events.serverStarted(BusSystem::get);
        Events.serverStopped(server -> instance = null);
        Events.serverTick(server -> get(server).tick());
        Events.levelLoaded(level -> {
            if (instance != null && instance.server == level.getServer()) instance.attach(level);
        });
        Events.levelUnloaded(level -> {
            if (instance != null && instance.server == level.getServer() && level.getServer().isRunning()) instance.detach(level);
        });
    }

    /** A bus with cargo was loaded with its chunk. */
    public static void loaded(ServerLevel level, TransferBusBlockEntity bus) {
        get(level.getServer()).engine(bus).attach(level, bus);
    }

    /** A bus was removed, or unloaded with its chunk. */
    public static void unloaded(ServerLevel level, TransferBusBlockEntity bus) {
        if (instance != null && instance.server == level.getServer()) instance.engine(bus).detach(bus);
    }

    public static BusSystem get(MinecraftServer server) {
        if (instance == null || instance.server != server) instance = new BusSystem(server);
        return instance;
    }

    private TransferEngine<?> engine(TransferBusBlockEntity bus) {
        return engines.get(bus.kind().type());
    }

    public static boolean loaded(ServerLevel level, BlockPos pos) {
        ServerChunkCache chunks = level.getChunkSource();
        int x = pos.getX() >> 4;
        int z = pos.getZ() >> 4;
        int localX = pos.getX() & 15;
        int localZ = pos.getZ() & 15;
        return chunks.getChunkNow(x, z) != null
                && (localX != 0 || chunks.getChunkNow(x - 1, z) != null)
                && (localX != 15 || chunks.getChunkNow(x + 1, z) != null)
                && (localZ != 0 || chunks.getChunkNow(x, z - 1) != null)
                && (localZ != 15 || chunks.getChunkNow(x, z + 1) != null);
    }

    MinecraftServer server() {
        return server;
    }

    BusRouter router() {
        return router;
    }

    public BusGraph graph(ServerLevel level) {
        BusGraph graph = graphs.get(level.dimension());
        if (graph != null) return graph;
        attach(level);
        return graphs.get(level.dimension());
    }

    private void attach(ServerLevel level) {
        if (graphs.containsKey(level.dimension())) return;
        loadGraph(level);
        addSources(level);
    }

    private void loadGraph(ServerLevel level) {
        BusGraph graph = ModSavedData.of(level, BusGraph::load, BusGraph::new, "transpo_buses");
        graph.setListener(line -> router.invalidate(line));
        graphs.put(level.dimension(), graph);
        for (Port controller : controllers.ports()) {
            if (controller.dimension() != level.dimension()) continue;
            for (Direction direction : DIRECTIONS) {
                long bus = controller.pos().relative(direction).asLong();
                if (BusGraph.type(graph.node(bus)) == controller.type()) graph.setController(bus, true);
            }
        }
    }

    private void addSources(ServerLevel level) {
        BusGraph graph = graphs.get(level.dimension());
        for (long pos : graph.positions()) {
            int node = graph.node(pos);
            for (Direction direction : DIRECTIONS) {
                if (BusGraph.mode(node, direction) != FaceMode.PULL) continue;
                engines.get(BusGraph.type(node)).add(Face.ofBus(level.dimension(), BlockPos.of(pos), direction), BusTier.byOrdinal(BusGraph.tier(node)));
            }
        }
    }

    private void detach(ServerLevel level) {
        BusGraph graph = graphs.get(level.dimension());
        if (graph == null) return;
        for (long pos : graph.positions()) {
            router.invalidate(graph.lineAt(pos));
            removeSources(level, graph, pos);
        }
        graphs.remove(level.dimension());
        audits.remove(level.dimension());
        for (TransferEngine<?> engine : engines.values()) engine.forgetEndpoints();
    }

    public void place(ServerLevel level, BlockPos pos, TransferBusBlock block) {
        BusGraph graph = graph(level);
        long key = pos.asLong();
        if (converting || graph.node(key) != 0) return;
        Set<UUID> touched = touchedNetworks(level.dimension(), pos, block.kind().type());
        graph.place(key, block.kind().type(), block.tier(), !touched.isEmpty());
        touched.forEach(router::invalidate);
    }

    public void remove(ServerLevel level, BlockPos pos) {
        if (converting) return;
        if (level.getBlockEntity(pos) instanceof TransferBusBlockEntity bus) engine(bus).drop(level, bus);
        BusGraph graph = graph(level);
        long key = pos.asLong();
        if (graph.node(key) == 0) return;
        removeSources(level, graph, key);
        BusFilter filter = graph.filter(key);
        graph.remove(key);
        if (filter != null) Block.popResource(level, pos, filter.mesh());
    }

    private void removeSources(ServerLevel level, BusGraph graph, long pos) {
        int node = graph.node(pos);
        for (Direction direction : DIRECTIONS) {
            Face face = Face.ofBus(level.dimension(), BlockPos.of(pos), direction);
            if (BusGraph.mode(node, direction) == FaceMode.PULL) removeSource(BusGraph.type(node), face);
            // A pipe that only asked has a route as well.
            else router.remove(face);
        }
    }

    private void removeSource(TransferType type, Face source) {
        engines.get(type).remove(source);
        router.remove(source);
    }

    /** A pipe of another mod looked at what it can take from some buffer. */
    void asked(Buffer<?> buffer, long now) {
        buffer.ask(now);
        asked = now;
    }

    /** Whether any pipe did so lately. Without one, no line has to look for them, which saves a lookup for every transfer. */
    boolean hasAskers(long now) {
        return asked != Long.MIN_VALUE && now - asked <= Buffer.ASKED_TICKS;
    }

    static long now(ServerLevel level) {
        return level.getServer().overworld().getGameTime();
    }

    /** Looks at a side of a bus again at the end of the tick, when no other mod is in the middle of something. */
    public static void recheck(ServerLevel level, BlockPos pos, Direction side) {
        if (instance != null && instance.server == level.getServer()) instance.changed.add(Face.ofBus(level.dimension(), pos.immutable(), side));
    }

    static void bufferChanged(TransferBusBlockEntity bus, Direction side) {
        if (!(bus.getLevel() instanceof ServerLevel level) || instance == null || instance.server != level.getServer() || !bus.isFilled(side)) return;
        FaceMode mode = instance.mode(level, bus.getBlockPos(), side);
        if (mode == FaceMode.PULL) instance.engine(bus).arrived(Face.ofBus(level.dimension(), bus.getBlockPos(), side));
        else if (mode == FaceMode.IGNORE) recheck(level, bus.getBlockPos(), side);
    }

    private void recheckSides() {
        if (changed.isEmpty()) return;
        List<Face> faces = List.copyOf(changed);
        changed.clear();
        for (Face face : faces) recheck(face);
    }

    /**
     * Follows what happens next to a side: it starts to receive once a pipe of another mod brings something, and forgets that when the
     * pipe is gone and the line took what came last.
     */
    private void recheck(Face face) {
        ServerLevel level = server.getLevel(face.dimension());
        BlockPos pos = face.bus();
        Direction side = face.side().getOpposite();
        if (level == null || !loaded(level, pos) || !(level.getBlockEntity(pos) instanceof TransferBusBlockEntity bus)) return;
        BlockState neighbor = level.getBlockState(face.pos());
        boolean gone = isNothing(neighbor);
        if (!gone && bus.isReplaced(side, neighbor.getBlock())) {
            bus.leave(side);
            // If it is a pipe as well, it asks again.
            BlockStorages.changed(level, pos);
        }
        if (gone) {
            boolean wasClosed = bus.isClosed(side);
            bus.forget(side);
            if (wasClosed) BlockStorages.changed(level, pos);
        }
        FaceMode mode = mode(level, pos, side);
        if (bus.isReceiving(side) && !bus.isTouched(side)) {
            // The pipe is gone, whatever stands there now.
            if (mode == FaceMode.PULL && (bus.isFilled(side) || bus.holds(side))) {
                changed.add(face);
            } else {
                bus.setReceiving(side, false);
                if (mode == FaceMode.PULL) setMode(level, pos, side, FaceMode.IGNORE);
            }
        } else if (bus.isFilled(side)) {
            if (mode == FaceMode.IGNORE && !bus.isClosed(side)) {
                bus.setReceiving(side, true);
                setMode(level, pos, side, FaceMode.PULL);
                // The pipe can be gone again already.
                if (gone) changed.add(face);
            } else if (mode == FaceMode.PUSH && !gone) {
                empty(bus.kind(), level, bus, face);
            }
        }
        TransferBusBlock.refresh(level, pos, side);
    }

    /** Looks after sides where something still waits, though nothing beside them changes. */
    private void audit(ServerLevel level, BlockPos pos) {
        if (!(level.getBlockEntity(pos) instanceof TransferBusBlockEntity bus)) return;
        long now = now(level);
        for (Direction side : DIRECTIONS) {
            if (isGone(level, bus, side) || bus.isReceiving(side) && !bus.isTouched(side) || bus.isFilled(side) && !isAsked(bus.kind(), bus, side, now)) changed.add(Face.ofBus(level.dimension(), pos, side));
        }
    }

    /** Whether a pipe asked this side once, but is not there anymore. */
    private static boolean isGone(ServerLevel level, TransferBusBlockEntity bus, Direction side) {
        if (!bus.isTouched(side)) return false;
        BlockState neighbor = level.getBlockState(bus.getBlockPos().relative(side));
        return isNothing(neighbor) || bus.isReplaced(side, neighbor.getBlock());
    }

    private static <R> boolean isAsked(TransferKind<R> kind, TransferBusBlockEntity bus, Direction side, long now) {
        return bus.buffer(kind, side).isAsked(now);
    }

    /** What waited for a pipe goes into the block that stands there now, if that takes it. */
    private static <R> void empty(TransferKind<R> kind, ServerLevel level, TransferBusBlockEntity bus, Face face) {
        Storage<R> storage = kind.endpoint(level, face.pos(), face.side()).source().get();
        if (storage == null || !storage.supportsInsertion()) return;
        Buffer<R> buffer = bus.buffer(kind, face.side().getOpposite());
        for (R resource : buffer.resources()) Moves.move(buffer, storage, resource, buffer.amount(resource), rest -> buffer.load(resource, rest));
    }

    /** Whether a side can be set to a mode: its block has a storage for that, or is a pipe of another mod that comes to the bus itself. */
    public boolean allows(ServerLevel level, BlockPos pos, Direction side, TransferKind<?> kind, FaceMode mode) {
        BlockPos neighbor = pos.relative(side);
        return kind.supports(level, neighbor, side.getOpposite(), mode) || isPipe(level, pos, side);
    }

    boolean allows(ServerLevel level, Face face, TransferKind<?> kind, FaceMode mode) {
        return allows(level, face.bus(), face.side().getOpposite(), kind, mode);
    }

    /** A waterlogged pipe leaves water behind. */
    public static boolean isNothing(BlockState state) {
        return state.isAir() || state.getBlock() instanceof LiquidBlock;
    }

    /** Whether a block of another mod asked this side for a storage. */
    public static boolean isPipe(ServerLevel level, BlockPos pos, Direction side) {
        BlockState neighbor = level.getBlockState(pos.relative(side));
        return !isNothing(neighbor) && !(neighbor.getBlock() instanceof TransferBusBlock) && !(neighbor.getBlock() instanceof NetworkPort)
                && level.getBlockEntity(pos) instanceof TransferBusBlockEntity bus && bus.isTouched(side);
    }

    /** How much a pipe of another mod may bring. */
    <R> long wanted(ServerLevel level, Face face, TransferKind<R> kind, Buffer<R> buffer, R resource, long amount) {
        BlockPos pos = face.bus();
        int node = graph(level).node(pos.asLong());
        long now = now(level);
        if (converting || amount <= 0 || node == 0 || BusGraph.type(node) != kind.type() || buffer.isClosed(now)) return 0;
        if ((BusGraph.mode(node, face.side().getOpposite()) == FaceMode.IGNORE || buffer.isReceiving()) && !isOpen(level, face, buffer, now)) return 0;
        @SuppressWarnings("unchecked") TransferEngine<R> engine = (TransferEngine<R>) engines.get(kind.type());
        return engine.wanted(face, buffer, resource, amount);
    }

    /**
     * Whether a side that no player set takes something. Only on a public line, so strangers cannot use it to get in, and only from a
     * block beside it, because nobody would see where the rest is that a side with nothing there still holds.
     */
    private boolean isOpen(ServerLevel level, Face face, Buffer<?> buffer, long now) {
        if (buffer.isOpen(now)) return true;
        boolean open = loaded(level, face.pos()) && !isNothing(level.getBlockState(face.pos())) && isPublic(level, face.bus());
        if (open) buffer.open(now);
        else buffer.close(now);
        return open;
    }

    /** A line can touch several networks. A private one is enough to keep strangers out. */
    private boolean isPublic(ServerLevel level, BlockPos pos) {
        Network network = attached(level, pos, other -> !other.isPublic());
        if (network != null) return network.isPublic();
        Access access = access(level, pos);
        return access == null || access.isPublic();
    }

    /** Sets a side as a player wants it. Off then also means that pipes of other mods no longer connect. */
    public void choose(ServerLevel level, BlockPos pos, Direction direction, FaceMode mode) {
        setMode(level, pos, direction, mode);
        if (!(level.getBlockState(pos).getBlock() instanceof TransferBusBlock)) return;
        boolean off = mode == FaceMode.IGNORE;
        TransferBusBlockEntity bus = off || level.getBlockEntity(pos) instanceof TransferBusBlockEntity ? TransferBusBlockEntity.at(level, pos) : null;
        if (bus == null) return;
        bus.setReceiving(direction, false);
        if (bus.isClosed(direction) == off) return;
        bus.setClosed(direction, off);
        BlockStorages.changed(level, pos);
        TransferBusBlock.announce(level, pos);
    }

    public FaceMode mode(ServerLevel level, BlockPos pos, Direction direction) {
        return BusGraph.mode(graph(level).node(pos.asLong()), direction);
    }

    public void setMode(ServerLevel level, BlockPos pos, Direction direction, FaceMode mode) {
        BusGraph graph = graph(level);
        long key = pos.asLong();
        int node = graph.node(key);
        if (node == 0) return;
        FaceMode previous = graph.setMode(key, direction, mode);
        if (previous == mode) return;
        Face face = Face.ofBus(level.dimension(), pos, direction);
        if (previous == FaceMode.PULL) removeSource(BusGraph.type(node), face);
        if (previous == FaceMode.PUSH || mode == FaceMode.PUSH) graph.changed(graph.lineAt(key));
        if (mode == FaceMode.PULL) engines.get(BusGraph.type(node)).add(face, BusTier.byOrdinal(BusGraph.tier(node)));
        TransferBusBlock.refresh(level, pos, direction);
    }

    public TransferOrder order(ResourceKey<Level> dimension, BlockPos pos) {
        BusGraph graph = graphs.get(dimension);
        return graph == null ? TransferOrder.ROUND_ROBIN : BusGraph.order(graph.node(pos.asLong()));
    }

    public void setOrder(ServerLevel level, BlockPos pos, TransferOrder order) {
        graph(level).setOrder(pos.asLong(), order);
    }

    @Nullable BusFilter filter(Face face) {
        BusGraph graph = graphs.get(face.dimension());
        return graph == null ? null : graph.filter(face.bus().asLong());
    }

    public boolean converting() {
        return converting;
    }

    public @Nullable BusFilter filter(ServerLevel level, BlockPos pos) {
        return graph(level).filter(pos.asLong());
    }

    public @Nullable BusFilter setFilter(ServerLevel level, BlockPos pos, @Nullable BusFilter filter) {
        BusFilter previous = graph(level).setFilter(pos.asLong(), filter);
        for (Direction direction : DIRECTIONS) {
            if (mode(level, pos, direction) == FaceMode.PULL) engines.get(BusGraph.type(graph(level).node(pos.asLong()))).wake(Face.ofBus(level.dimension(), pos, direction));
        }
        return previous;
    }

    public @Nullable Access access(ServerLevel level, BlockPos pos) {
        return graph(level).access(pos.asLong());
    }

    public @Nullable Network attachedNetwork(ServerLevel level, BlockPos pos, @Nullable Player excluding) {
        return attached(level, pos, network -> excluding != null && !network.canLink(excluding));
    }

    /** A network the line touches, one that matches if there is any. */
    private @Nullable Network attached(ServerLevel level, BlockPos pos, Predicate<Network> preferred) {
        BusGraph graph = graph(level);
        BusGraph.Line line = graph.lineAt(pos.asLong());
        if (line == null) return null;
        Network first = null;
        for (long end : line.ends) {
            if (!BusGraph.touchesController(graph.node(end))) continue;
            for (UUID id : touchedNetworks(level.dimension(), BlockPos.of(end), BusGraph.type(graph.node(end)))) {
                Network network = networks.network(id);
                if (network == null) continue;
                if (preferred.test(network)) return network;
                if (first == null) first = network;
            }
        }
        return first;
    }

    public boolean canUse(ServerLevel level, BlockPos pos, Player player) {
        Network network = attachedNetwork(level, pos, player);
        if (network != null) return network.canLink(player);
        Access access = access(level, pos);
        return access == null || access.allows(player);
    }

    public boolean canEditAccess(ServerLevel level, BlockPos pos, Player player) {
        Access access = access(level, pos);
        return attachedNetwork(level, pos, null) == null && (access == null || access.canEdit(player));
    }

    public void editAccess(ServerLevel level, BlockPos pos, Player player, UnaryOperator<Access> edit) {
        if (!canEditAccess(level, pos, player)) return;
        Access current = access(level, pos);
        Access changed = edit.apply(current == null ? Access.of(player) : current);
        graph(level).setLineAccess(pos.asLong(), changed, access -> access == null || access.canEdit(player));
    }

    public void claim(ServerLevel level, BlockPos pos, Player player) {
        BusGraph graph = graph(level);
        if (graph.node(pos.asLong()) == 0) return;
        Access inherited = null;
        for (Direction direction : DIRECTIONS) {
            long next = pos.relative(direction).asLong();
            Access access = graph.access(next);
            if (access == null || graph.lineAt(next) != graph.lineAt(pos.asLong())) continue;
            if (inherited == null || inherited.isPublic()) inherited = access;
        }
        graph.setAccess(pos.asLong(), inherited == null ? Access.of(player) : inherited);
    }

    /** Whether a player may place a block here: a bus of type {@code bus}, or a controller when that is null. */
    public static boolean mayConnect(ServerLevel level, BlockPos pos, @Nullable TransferType bus, @Nullable Player player) {
        if (player == null) return true;
        BusSystem system = get(level.getServer());
        for (Direction direction : DIRECTIONS) {
            BlockPos next = pos.relative(direction);
            if (system.graph(level).node(next.asLong()) != 0 && !system.canUse(level, next, player)) return deny(player);
            if (bus != null && !system.canUseController(level, next, bus, player)) return deny(player);
        }
        return true;
    }

    private boolean canUseController(ServerLevel level, BlockPos pos, TransferType type, Player player) {
        ControllerLink link = controllers.get(Port.of(level, pos, type));
        return link == null || canUseNetwork(link.network(), player);
    }

    private boolean canUseNetwork(@Nullable UUID id, Player player) {
        Network network = id == null ? null : networks.network(id);
        return network == null || network.canLink(player);
    }

    private static boolean mayBreak(ServerLevel level, BlockPos pos, BlockState state, Player player) {
        BusSystem system = get(level.getServer());
        if (!PortalSystem.mayBreak(level, pos, player)) return deny(player);
        if (state.getBlock() instanceof TransferBusBlock) return system.canUse(level, pos, player) || deny(player);
        if (state.getBlock() instanceof NetworkBatteryBlock) return system.canUseNetwork(system.batteries.network(GlobalPos.of(level.dimension(), pos)), player) || deny(player);
        if (!(state.getBlock() instanceof NetworkPort port)) return true;
        for (TransferType type : port.types()) {
            if (!system.canUseController(level, pos, type, player)) return deny(player);
        }
        return true;
    }

    public static boolean deny(Player player) {
        Vanilla.tell(player, Component.translatable("message.transpo.private").withStyle(ChatFormatting.RED));
        return false;
    }

    public int convertible(ServerLevel level, BlockPos pos, BusTier tier) {
        BusGraph graph = graph(level);
        BusGraph.Line line = graph.lineAt(pos.asLong());
        if (line == null) return 0;
        boolean upgrade = tier.ordinal() > BusGraph.tier(graph.node(pos.asLong()));
        return upgrade ? line.count(0, tier.ordinal()) : line.count(tier.ordinal() + 1, BusTier.values().length);
    }

    public int[] convert(ServerLevel level, BlockPos origin, TransferBusBlock block, boolean wholeLine, int available, Player player) {
        BusGraph graph = graph(level);
        int[] replaced = new int[BusTier.values().length];
        LongList found = graph.convertible(origin.asLong(), block.tier(), wholeLine ? Integer.MAX_VALUE : 1);
        int remaining = Math.min(available, Settings.UPGRADE_BLOCKS.asInt());
        converting = true;
        try {
            for (int i = 0; i < found.size() && remaining > 0; i++) {
                BlockPos pos = BlockPos.of(found.getLong(i));
                if (level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) == null || !level.mayInteract(player, pos)) continue;
                int node = graph.node(pos.asLong());
                if (!(level.getBlockState(pos).getBlock() instanceof TransferBusBlock old) || old.tier().ordinal() != BusGraph.tier(node)) continue;
                TransferBusBlockEntity bus = level.getBlockEntity(pos) instanceof TransferBusBlockEntity existing ? existing : null;
                if (!level.setBlock(pos, block.withPropertiesOf(level.getBlockState(pos)), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE)) continue;
                // Since 1.21.5 Minecraft replaces the block entity together with the block, or only removes it if the bus has no open end.
                if (bus != null) {
                    TransferBusBlockEntity replacement = TransferBusBlockEntity.at(level, pos);
                    if (replacement != bus) replacement.takeOver(bus);
                }
                graph.setTier(pos.asLong(), block.tier());
                for (Direction direction : DIRECTIONS) {
                    if (BusGraph.mode(node, direction) == FaceMode.PULL) engines.get(BusGraph.type(node)).add(Face.ofBus(level.dimension(), pos, direction), block.tier());
                }
                replaced[old.tier().ordinal()]++;
                remaining--;
            }
        } finally {
            converting = false;
        }
        graph.changed(graph.lineAt(origin.asLong()));
        return replaced;
    }

    public boolean verify(ServerLevel level, BlockPos pos) {
        LevelChunk chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        if (chunk == null) return true;
        int node = graph(level).node(pos.asLong());
        BlockState state = chunk.getBlockState(pos);
        if (!(state.getBlock() instanceof TransferBusBlock bus)) {
            if (node != 0) remove(level, pos);
            return false;
        }
        if (node != 0 && BusGraph.type(node) == bus.kind().type() && BusGraph.tier(node) == bus.tier().ordinal()) return true;
        remove(level, pos);
        place(level, pos, bus);
        return false;
    }

    private Set<UUID> touchedNetworks(ResourceKey<Level> dimension, BlockPos pos, TransferType type) {
        Set<UUID> touched = new HashSet<>();
        for (Direction direction : DIRECTIONS) {
            ControllerLink link = controllers.get(new Port(GlobalPos.of(dimension, pos.relative(direction)), type));
            if (link != null) touched.add(link.network());
        }
        return touched;
    }

    private void controllerChanged(Port controller, UUID network) {
        BusGraph graph = graphs.get(controller.dimension());
        if (graph != null) {
            for (Direction direction : DIRECTIONS) {
                BlockPos bus = controller.pos().relative(direction);
                BusGraph.Line line = graph.lineAt(bus.asLong());
                if (line == null || BusGraph.type(graph.node(bus.asLong())) != controller.type()) continue;
                graph.setController(bus.asLong(), !touchedNetworks(controller.dimension(), bus, controller.type()).isEmpty());
                graph.changed(line);
            }
        }
        router.invalidate(network);
    }

    /** Sources that reach the network may start or stop charging it. */
    private void batteriesChanged(UUID network) {
        router.invalidate(network);
        engines.get(TransferType.ENERGY).drain(network);
    }

    private void tick() {
        long started = System.nanoTime();
        work();
        nanos[measured++ % MEASURED_TICKS] = System.nanoTime() - started;
    }

    private void work() {
        recheckSides();
        long now = server.overworld().getGameTime();
        long deadline = System.nanoTime() + Settings.TICK_BUDGET.get() * 1_000_000;
        int waiting = engines.size();
        for (TransferEngine<?> engine : engines.values()) {
            long start = System.nanoTime();
            engine.tick(now, start + Math.max(0, deadline - start) / waiting--);
        }
        auditController();
        auditBattery();
        for (ServerLevel level : server.getAllLevels()) audits.computeIfAbsent(level.dimension(), key -> new Audit()).advance(this, level);
        if (now % 20 == 0) for (ServerLevel level : server.getAllLevels()) showOutdated(level);
    }

    /** Finds every route again. Returns how many there were. */
    public int reroute() {
        return router.invalidateAll();
    }

    public Stats stats() {
        int buses = 0;
        int lines = 0;
        for (BusGraph graph : graphs.values()) {
            buses += graph.positions().length;
            lines += graph.lineCount();
        }
        int[] counts = new int[4];
        for (TransferEngine<?> engine : engines.values()) engine.count(counts);
        int ticks = Math.max(1, Math.min(measured, MEASURED_TICKS));
        return new Stats(buses, lines, counts[0], counts[1], counts[2], counts[3], router.planCount(), LongStream.of(nanos).sum() / 1e6 / ticks, LongStream.of(nanos).max().orElse(0) / 1e6);
    }

    /** Why the sides of a bus that pull move nothing, or null if there is no bus. */
    public @Nullable Diagnosis diagnose(ServerLevel level, BlockPos pos) {
        BusGraph graph = graph(level);
        int node = graph.node(pos.asLong());
        if (node == 0) return null;
        Map<Direction, List<TransferEngine.Reason>> sides = new EnumMap<>(Direction.class);
        for (Direction direction : DIRECTIONS) {
            if (BusGraph.mode(node, direction) == FaceMode.PULL) sides.put(direction, engines.get(BusGraph.type(node)).explain(Face.ofBus(level.dimension(), pos, direction)));
        }
        List<BlockPos> pulling = new ArrayList<>();
        if (sides.isEmpty()) for (long end : graph.lineAt(pos.asLong()).ends) {
            int other = graph.node(end);
            if (pulling.size() < MAX_PULLING && Arrays.stream(DIRECTIONS).anyMatch(direction -> BusGraph.mode(other, direction) == FaceMode.PULL)) pulling.add(BlockPos.of(end));
        }
        return new Diagnosis(sides, pulling);
    }

    /** The reasons for each side that pulls. Without one, some of the buses on the line that do. */
    public record Diagnosis(Map<Direction, List<TransferEngine.Reason>> sides, List<BlockPos> pulling) {
    }

    /** The sources are sides that pull. Asleep means that their chunks do not tick, stalled that they lead nowhere. */
    public record Stats(int buses, int lines, int sources, int asleep, int stalled, int cargo, int routes, double averageMillis, double longestMillis) {
    }

    /** Sets the sides of buses from an older mod version again, once their chunks are loaded. */
    private void showOutdated(ServerLevel level) {
        BusGraph graph = graph(level);
        if (graph.outdated().isEmpty()) return;
        boolean changed = graph.outdated().removeIf((long key) -> {
            BlockPos pos = BlockPos.of(key);
            if (!loaded(level, pos)) return false;
            BlockState state = level.getBlockState(pos);
            if (state.getBlock() instanceof TransferBusBlock) level.setBlock(pos, Block.updateFromNeighbourShapes(state, level, pos), Block.UPDATE_CLIENTS);
            return true;
        });
        if (changed) graph.setDirty();
    }

    private void auditController() {
        if (!controllerAudit.hasNext()) controllerAudit = List.copyOf(controllers.ports()).iterator();
        if (!controllerAudit.hasNext()) return;
        Port controller = controllerAudit.next();
        // Portals look after their own links.
        if (controller.type() == TransferType.ENTITY) return;
        ServerLevel level = server.getLevel(controller.dimension());
        LevelChunk chunk = level == null ? null : level.getChunkSource().getChunkNow(controller.pos().getX() >> 4, controller.pos().getZ() >> 4);
        if (chunk != null && NetworkPort.modeOf(chunk.getBlockState(controller.pos()), controller.type()) == null) {
            controllers.unlink(controller);
            if (!(chunk.getBlockState(controller.pos()).getBlock() instanceof NetworkPort) && batteries.tier(controller.block()) == null) NodeIndex.remove(level, controller.pos());
        }
    }

    private void auditBattery() {
        if (!batteryAudit.hasNext()) batteryAudit = List.copyOf(batteries.positions()).iterator();
        if (!batteryAudit.hasNext()) return;
        GlobalPos battery = batteryAudit.next();
        ServerLevel level = server.getLevel(battery.dimension());
        LevelChunk chunk = level == null ? null : level.getChunkSource().getChunkNow(battery.pos().getX() >> 4, battery.pos().getZ() >> 4);
        if (chunk != null && !(chunk.getBlockState(battery.pos()).getBlock() instanceof NetworkBatteryBlock)) batteries.remove(battery);
    }

    private static final class Audit {
        private long[] positions = LongArrays.EMPTY_ARRAY;
        private int next;

        private void advance(BusSystem system, ServerLevel level) {
            if (next >= positions.length) {
                positions = system.graph(level).positions();
                next = 0;
            }
            for (int end = Math.min(positions.length, next + AUDITS_PER_TICK); next < end; next++) {
                if (system.graph(level).node(positions[next]) != 0) {
                    BlockPos pos = BlockPos.of(positions[next]);
                    if (!system.verify(level, pos) || !loaded(level, pos)) continue;
                    TransferBusBlock.meet(level, pos, level.getBlockState(pos));
                    system.audit(level, pos);
                }
            }
        }
    }
}
