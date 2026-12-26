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
import com.github.drewchase.fabric.transpo.transfer.ControllerMode;
import com.github.drewchase.fabric.transpo.transfer.Network;
import com.github.drewchase.fabric.transpo.transfer.TransferOrder;
import com.github.drewchase.fabric.transpo.transfer.TransferType;
import it.unimi.dsi.fastutil.longs.LongArrays;
import it.unimi.dsi.fastutil.longs.LongList;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.WorldlyContainerHolder;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractCauldronBlock;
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
    /** At which sides of each Output a pipe of another mod may take something, when it was last looked at. */
    private final Map<Port, Integer> openSides = new HashMap<>();
    private Iterator<GlobalPos> batteryAudit = Collections.emptyIterator();
    private boolean converting;
    /** Sides next to blocks of other mods, to look at after the tick in which something changed there. */
    private final Set<End> changed = new LinkedHashSet<>();
    private final List<Runnable> afterwards = new ArrayList<>();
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
        return new BusRouter(graphs, controllers, networks, this::isAllowed, (type, face) -> engines.get(type).wake(face));
    }

    public static void register() {
        Events.beforeBlockBreak((level, player, pos, state) -> mayBreak(level, pos, state, player));
        Events.serverStarted(BusSystem::get);
        // Still before the world is saved.
        Events.serverStopping(server -> {
            if (instance != null && instance.server == server) instance.runAfterwards();
        });
        Events.serverStopped(server -> instance = null);
        Events.serverTick(server -> get(server).tick());
        Events.levelLoaded(level -> {
            if (instance != null && instance.server == level.getServer()) instance.attach(level);
        });
        Events.levelUnloaded(level -> {
            if (instance != null && instance.server == level.getServer() && level.getServer().isRunning()) instance.detach(level);
        });
    }

    /** A bus or controller with cargo was loaded with its chunk. */
    static void loaded(ServerLevel level, Carrier bus) {
        get(level.getServer()).engine(bus).attach(level, bus);
    }

    /** One was removed, or unloaded with its chunk. */
    static void unloaded(ServerLevel level, Carrier bus) {
        if (instance != null && instance.server == level.getServer()) instance.engine(bus).detach(bus);
    }

    public static BusSystem get(MinecraftServer server) {
        if (instance == null || instance.server != server) instance = new BusSystem(server);
        return instance;
    }

    private TransferEngine<?> engine(Carrier bus) {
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
        for (Port controller : controllers.ports()) if (controller.dimension() == level.dimension()) updateSources(controller);
    }

    /** Makes the engine take what pipes of other mods bring to a linked Input controller, and nothing else. */
    private void updateSources(Port controller) {
        TransferEngine<?> engine = engines.get(controller.type());
        if (engine == null) return;
        ControllerLink link = graphs.containsKey(controller.dimension()) ? controllers.get(controller) : null;
        for (Direction direction : DIRECTIONS) {
            Face face = Face.ofBus(controller.dimension(), controller.pos(), direction);
            boolean source = link != null && link.mode() == ControllerMode.INPUT && link.connects(direction);
            if (source == engine.has(face)) continue;
            if (source) engine.add(face, BusTier.FASTEST);
            else removeSource(controller.type(), face);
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
        for (Port controller : controllers.ports()) if (controller.dimension() == level.dimension()) updateSources(controller);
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
        if (level.getBlockEntity(pos) instanceof TransferBusBlockEntity bus) drop(level, bus.carrier());
        BusGraph graph = graph(level);
        long key = pos.asLong();
        if (graph.node(key) == 0) return;
        removeSources(level, graph, key);
        BusFilter filter = graph.filter(key);
        graph.remove(key);
        if (filter != null) Block.popResource(level, pos, filter.mesh());
    }

    /** Leaves everything on the ground that a block holds, before it is removed. */
    public static void drop(ServerLevel level, Carrier carrier) {
        BusSystem system = get(level.getServer());
        ControllerLink link = system.controllers.get(Port.of(level, carrier.pos(), carrier.kind().type()));
        BatteryIndex.Pool pool = link == null ? null : system.batteries.pool(link.network());
        if (pool != null) save(carrier.kind(), carrier, pool);
        system.engine(carrier).drop(level, carrier);
    }

    /** Commands that replace or move blocks empty them first, or their contents would exist twice. */
    public static void clear(@Nullable Level level, Carrier carrier) {
        if (level instanceof ServerLevel server) get(server.getServer()).engine(carrier).clear(carrier);
    }

    /** Energy cannot lie on the ground, so what waits at the sides of a controller goes to the batteries of its network. */
    private static <R> void save(TransferKind<R> kind, Carrier carrier, BatteryIndex.Pool pool) {
        Endpoint<R> endpoint = kind.storage(pool);
        Storage<R> storage = endpoint == null ? null : endpoint.source().get();
        if (storage == null) return;
        for (Direction side : DIRECTIONS) {
            if (!carrier.isFilled(side)) continue;
            Buffer<R> buffer = carrier.buffer(kind, side);
            for (R resource : buffer.resources()) Moves.move(buffer, storage, resource, buffer.amount(resource), rest -> buffer.load(resource, rest));
        }
    }

    private void removeSources(ServerLevel level, BusGraph graph, long pos) {
        int node = graph.node(pos);
        for (Direction direction : DIRECTIONS) {
            Face face = Face.ofBus(level.dimension(), BlockPos.of(pos), direction);
            if (BusGraph.mode(node, direction) == FaceMode.PULL) removeSource(BusGraph.type(node), face);
            // A pipe that only asked has a route as well.
            else router.remove(face, BusGraph.type(node));
        }
    }

    private void removeSource(TransferType type, Face source) {
        engines.get(type).remove(source);
        router.remove(source, type);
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

    /** Looks at a side of a bus or controller again at the end of the tick, when no other mod is in the middle of something. */
    public static void recheck(ServerLevel level, BlockPos pos, Direction side, TransferType type) {
        if (instance != null && instance.server == level.getServer()) instance.changed.add(new End(Face.ofBus(level.dimension(), pos.immutable(), side), type));
    }

    static void bufferChanged(Carrier bus, Direction side) {
        if (!(bus.level() instanceof ServerLevel level) || instance == null || instance.server != level.getServer() || !bus.isFilled(side)) return;
        FaceMode mode = instance.mode(level, bus.pos(), side, bus.kind().type());
        if (mode == FaceMode.PULL) instance.engine(bus).arrived(Face.ofBus(level.dimension(), bus.pos(), side));
        else if (mode == FaceMode.IGNORE) recheck(level, bus.pos(), side, bus.kind().type());
    }

    /** Runs something at the end of this tick, when no block is in the middle of being changed. */
    void afterwards(Runnable action) {
        afterwards.add(action);
    }

    private void runAfterwards() {
        if (afterwards.isEmpty()) return;
        List<Runnable> actions = List.copyOf(afterwards);
        afterwards.clear();
        actions.forEach(Runnable::run);
    }

    private void recheckSides() {
        if (changed.isEmpty()) return;
        List<End> ends = List.copyOf(changed);
        changed.clear();
        for (End end : ends) recheck(end);
    }

    private void recheck(End end) {
        Face face = end.face;
        ServerLevel level = server.getLevel(face.dimension());
        if (level == null || !loaded(level, face.bus())) return;
        Direction side = face.side().getOpposite();
        Carrier carrier = Carrier.find(level, face.bus(), end.type);
        if (carrier == null) {
            // A bus has none while it holds nothing and nothing is beside it.
            if (isAbandoned(level, face.bus(), side)) setMode(level, face.bus(), side, FaceMode.IGNORE);
            return;
        }
        BlockState neighbor = level.getBlockState(face.pos());
        boolean gone = isNothing(neighbor);
        if (!gone && carrier.isReplaced(side, neighbor.getBlock())) {
            carrier.leave(side);
            // If it is a pipe as well, it asks again.
            BlockStorages.changed(level, face.bus());
        }
        if (gone) {
            boolean wasClosed = carrier.isClosed(side);
            carrier.forget(side);
            if (wasClosed) BlockStorages.changed(level, face.bus());
        }
        if (NetworkPort.modeOf(level.getBlockState(face.bus()), end.type) != null) recheckController(level, carrier, end, gone);
        else recheckBus(level, carrier, end, gone);
    }

    /**
     * Connects a pipe of another mod to a linked controller, or takes that back. Strangers could place one as well, so a private network
     * only connects where a player with access allowed it.
     */
    private void recheckController(ServerLevel level, Carrier carrier, End end, boolean gone) {
        Direction side = end.face.side().getOpposite();
        Port port = Port.of(level, end.face.bus(), end.type);
        if (gone) controllers.setOpener(port, side, null);
        ControllerLink link = controllers.get(port);
        // An Output remembers its pipe while the network is private to it, so it works again as soon as it may, also unloaded.
        boolean connected = link != null && (link.mode() == ControllerMode.OUTPUT ? hasPipe(carrier, side) : connects(carrier, side, link));
        // What came last still has to leave, even if the pipe is gone already.
        boolean leaving = !connected && link != null && link.mode() == ControllerMode.INPUT && (carrier.isFilled(side) || carrier.holds(side));
        controllers.setConnected(port, side, connected || leaving);
        // What waits here for a pipe that may not have it anymore stays, until one may again or someone breaks the controller.
        if (leaving) changed.add(end);
    }

    private boolean connects(Carrier carrier, Direction side, ControllerLink link) {
        return hasPipe(carrier, side) && isAllowed(link, side);
    }

    private boolean hasPipe(Carrier carrier, Direction side) {
        return carrier.isTouched(side) && !carrier.isClosed(side) && isForeign(carrier.level().getBlockState(carrier.pos().relative(side)));
    }

    /** Whoever connected a pipe to a private network must still have access to it. */
    private boolean isAllowed(ControllerLink link, Direction side) {
        Network network = networks.network(link.network());
        if (network == null || network.isPublic()) return network != null;
        UUID opener = link.openers().get(side);
        return opener != null && !ControllerIndex.revoked(server, network, opener);
    }

    /**
     * Follows what happens next to a side: it starts to receive once a pipe of another mod brings something, and forgets that when the
     * pipe is gone and the line took what came last.
     */
    private void recheckBus(ServerLevel level, Carrier bus, End end, boolean gone) {
        Face face = end.face;
        BlockPos pos = face.bus();
        Direction side = face.side().getOpposite();
        if (!bus.isReceiving(side) && isAbandoned(level, pos, side)) {
            // What the line still has from there leaves first. A side that receives takes nothing from a block that is placed there meanwhile.
            if (mode(level, pos, side) == FaceMode.PULL && (bus.isFilled(side) || bus.holds(side))) bus.setReceiving(side, true);
            else setMode(level, pos, side, FaceMode.IGNORE);
        }
        FaceMode mode = mode(level, pos, side);
        if (bus.isReceiving(side) && !bus.isTouched(side)) {
            // The pipe is gone, whatever stands there now.
            if (mode == FaceMode.PULL && (bus.isFilled(side) || bus.holds(side))) {
                changed.add(end);
            } else {
                bus.setReceiving(side, false);
                if (mode == FaceMode.PULL) setMode(level, pos, side, FaceMode.IGNORE);
            }
        } else if (bus.isFilled(side)) {
            if (mode == FaceMode.IGNORE && !bus.isClosed(side)) {
                bus.setReceiving(side, true);
                setMode(level, pos, side, FaceMode.PULL);
                // The pipe can be gone again already.
                if (gone) changed.add(end);
            } else if (mode == FaceMode.PUSH && !gone) {
                empty(bus.kind(), level, bus, face);
            }
        }
        TransferBusBlock.refresh(level, pos, side);
    }

    /** Whether a side of a bus is set to pull or push, but the block it was set for is gone, and nothing there could be meant instead. */
    private boolean isAbandoned(ServerLevel level, BlockPos pos, Direction side) {
        int node = graph(level).node(pos.asLong());
        if (node == 0 || BusGraph.mode(node, side) == FaceMode.IGNORE) return false;
        BlockState neighbor = level.getBlockState(pos.relative(side));
        if (isNothing(neighbor) || neighbor.getBlock() instanceof TransferBusBlock) return true;
        // Blocks can hide their storages for a while, so only one that never has any counts.
        if (neighbor.hasBlockEntity() || mayHide(neighbor.getBlock())) return false;
        TransferKind<?> kind = TransferKind.of(BusGraph.type(node));
        return !allows(level, pos, side, kind, FaceMode.PULL) && !allows(level, pos, side, kind, FaceMode.PUSH);
    }

    /** Whether a block without a block entity could still hold something. On Forge, a composter shows nothing once it is full. */
    private static boolean mayHide(Block block) {
        return block instanceof WorldlyContainerHolder || block instanceof AbstractCauldronBlock || !BuiltInRegistries.BLOCK.getKey(block).getNamespace().equals("minecraft");
    }

    /** Looks at all sides of a bus again at the end of the tick, after something beside it changed. */
    public static void recheckBus(ServerLevel level, BlockPos pos, TransferType type) {
        boolean holds = level.getBlockEntity(pos) instanceof TransferBusBlockEntity;
        int node = holds ? 0 : get(level.getServer()).graph(level).node(pos.asLong());
        for (Direction side : DIRECTIONS) if (holds || BusGraph.mode(node, side) != FaceMode.IGNORE) recheck(level, pos, side, type);
    }

    /** Looks after sides where something still waits, or whose block is gone, though nothing reported a change beside them. */
    private void audit(ServerLevel level, BlockPos pos) {
        int node = graph(level).node(pos.asLong());
        for (Direction side : DIRECTIONS) if (isAbandoned(level, pos, side)) recheck(level, pos, side, BusGraph.type(node));
        if (!(level.getBlockEntity(pos) instanceof TransferBusBlockEntity entity)) return;
        Carrier bus = entity.carrier();
        long now = now(level);
        for (Direction side : DIRECTIONS) {
            if (isGone(level, bus, side) || bus.isReceiving(side) && !bus.isTouched(side) || bus.isFilled(side) && !isAsked(bus.kind(), bus, side, now)) recheck(level, pos, side, bus.kind().type());
        }
    }

    /** Whether a pipe asked this side once, but is not there anymore. */
    private static boolean isGone(ServerLevel level, Carrier bus, Direction side) {
        if (!bus.isTouched(side)) return false;
        BlockState neighbor = level.getBlockState(bus.pos().relative(side));
        return isNothing(neighbor) || bus.isReplaced(side, neighbor.getBlock());
    }

    private static <R> boolean isAsked(TransferKind<R> kind, Carrier bus, Direction side, long now) {
        return bus.buffer(kind, side).isAsked(now);
    }

    /** What waited for a pipe goes into the block that stands there now, if that takes it. */
    private static <R> void empty(TransferKind<R> kind, ServerLevel level, Carrier bus, Face face) {
        Storage<R> storage = kind.endpoint(level, face.pos(), face.side()).source().get();
        if (storage == null || !storage.supportsInsertion()) return;
        Buffer<R> buffer = bus.buffer(kind, face.side().getOpposite());
        for (R resource : buffer.resources()) Moves.move(buffer, storage, resource, buffer.amount(resource), rest -> buffer.load(resource, rest));
    }

    /** Whether a side can be set to a mode: its block has a storage for that, or is a pipe of another mod that comes to the bus itself. */
    public boolean allows(ServerLevel level, BlockPos pos, Direction side, TransferKind<?> kind, FaceMode mode) {
        BlockPos neighbor = pos.relative(side);
        return kind.supports(level, neighbor, side.getOpposite(), mode) || isPipe(level, pos, side, kind.type());
    }

    boolean allows(ServerLevel level, Face face, TransferKind<?> kind, FaceMode mode) {
        return allows(level, face.bus(), face.side().getOpposite(), kind, mode);
    }

    /** A waterlogged pipe leaves water behind. */
    public static boolean isNothing(BlockState state) {
        return state.isAir() || state.getBlock() instanceof LiquidBlock;
    }

    /** Whether a block of another mod asked this side for a storage. */
    public static boolean isPipe(ServerLevel level, BlockPos pos, Direction side, TransferType type) {
        if (!isForeign(level.getBlockState(pos.relative(side)))) return false;
        Carrier carrier = Carrier.find(level, pos, type);
        return carrier != null && carrier.isTouched(side);
    }

    /** How much a pipe of another mod may bring. */
    <R> long wanted(ServerLevel level, Face face, TransferKind<R> kind, Buffer<R> buffer, R resource, long amount) {
        int node = graph(level).node(face.bus().asLong());
        long now = now(level);
        if (converting || amount <= 0 || buffer.isClosed(now)) return 0;
        if (node == 0) {
            ControllerLink link = controllers.get(Port.of(level, face.bus(), kind.type()));
            if (link == null || link.mode() != ControllerMode.INPUT || !link.connects(face.side().getOpposite()) || !isOpen(level, face, buffer, kind.type(), now)) return 0;
        } else {
            if (BusGraph.type(node) != kind.type()) return 0;
            if ((BusGraph.mode(node, face.side().getOpposite()) == FaceMode.IGNORE || buffer.isReceiving()) && !isOpen(level, face, buffer, kind.type(), now)) return 0;
        }
        @SuppressWarnings("unchecked") TransferEngine<R> engine = (TransferEngine<R>) engines.get(kind.type());
        return engine.wanted(face, buffer, resource, amount);
    }

    /**
     * Whether a side that no player set takes something. Only on a public line, so strangers cannot use it to get in, and only from a
     * block beside it, because nobody would see where the rest is that a side with nothing there still holds.
     */
    private boolean isOpen(ServerLevel level, Face face, Buffer<?> buffer, TransferType type, long now) {
        if (buffer.isOpen(now)) return true;
        boolean open = loaded(level, face.pos()) && !isNothing(level.getBlockState(face.pos())) && isOpen(level, face, type);
        if (open) buffer.open(now);
        else buffer.close(now);
        return open;
    }

    private boolean isOpen(ServerLevel level, Face face, TransferType type) {
        ControllerLink link = controllers.get(Port.of(level, face.bus(), type));
        if (link == null) return isPublic(level, face.bus());
        Carrier carrier = Carrier.find(level, face.bus(), type);
        return carrier != null && connects(carrier, face.side().getOpposite(), link);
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
        if (!off && !(level.getBlockEntity(pos) instanceof TransferBusBlockEntity)) return;
        Carrier bus = TransferBusBlockEntity.at(level, pos).carrier();
        bus.setReceiving(direction, false);
        if (bus.isClosed(direction) == off) return;
        bus.setClosed(direction, off);
        BlockStorages.changed(level, pos);
        TransferBusBlock.announce(level, pos);
    }

    /** Something that could be a pipe of another mod, and not a bus or controller. */
    public static boolean isForeign(BlockState state) {
        return !isNothing(state) && !(state.getBlock() instanceof TransferBusBlock) && !(state.getBlock() instanceof NetworkPort);
    }

    /** The linked types of a controller that a pipe of another mod at this side asked for. It may be switched off. */
    public List<TransferType> pipes(ServerLevel level, BlockPos pos, NetworkPort block, Direction side) {
        List<TransferType> types = new ArrayList<>();
        for (TransferType type : block.types()) {
            Carrier carrier = Carrier.find(level, pos, type);
            if (carrier != null && controllers.get(Port.of(level, pos, type)) != null && (isPipe(level, pos, side, type) || carrier.isClosed(side))) types.add(type);
        }
        return types;
    }

    /** Whether a pipe of another mod may use a side of a controller. While its last goods leave, the link still counts it. */
    public boolean connects(ServerLevel level, BlockPos pos, Direction side, TransferType type) {
        ControllerLink link = controllers.get(Port.of(level, pos, type));
        Carrier carrier = Carrier.find(level, pos, type);
        return link != null && carrier != null && connects(carrier, side, link);
    }

    /** Connects pipes of other mods to a side of a controller, or keeps them out. The caller checks access. */
    public void allow(ServerLevel level, BlockPos pos, List<TransferType> types, Direction side, Player player, boolean on) {
        for (TransferType type : types) {
            Carrier carrier = Carrier.find(level, pos, type);
            if (carrier == null) continue;
            controllers.setOpener(Port.of(level, pos, type), side, on ? player.getUUID() : null);
            carrier.setClosed(side, !on);
            recheck(new End(Face.ofBus(level.dimension(), pos, side), type));
        }
        BlockStorages.changed(level, pos);
        level.updateNeighborsAt(pos, level.getBlockState(pos).getBlock());
        level.getBlockState(pos).updateNeighbourShapes(level, pos, Block.UPDATE_ALL);
    }

    public boolean canUseController(ServerLevel level, BlockPos pos, NetworkPort block, Player player) {
        for (TransferType type : block.types()) if (!canUseController(level, pos, type, player)) return false;
        return true;
    }

    public FaceMode mode(ServerLevel level, BlockPos pos, Direction direction) {
        return BusGraph.mode(graph(level).node(pos.asLong()), direction);
    }

    /** The same for a bus or controller. A controller has one mode for all sides where a pipe of another mod is connected. */
    FaceMode mode(ServerLevel level, BlockPos pos, Direction direction, TransferType type) {
        int node = graph(level).node(pos.asLong());
        if (node != 0) return BusGraph.type(node) == type ? BusGraph.mode(node, direction) : FaceMode.IGNORE;
        ControllerLink link = controllers.get(Port.of(level, pos, type));
        if (link == null || !link.connects(direction)) return FaceMode.IGNORE;
        if (link.mode() == ControllerMode.INPUT) return FaceMode.PULL;
        // The link also remembers a pipe that may not use the network at the moment.
        return isAllowed(link, direction) ? FaceMode.PUSH : FaceMode.IGNORE;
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

    public boolean canUseController(ServerLevel level, BlockPos pos, TransferType type, Player player) {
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
        return system.canUseController(level, pos, port, player) || deny(player);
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

    /** Whether a source may still be there: a side of a bus, or of a linked controller. */
    boolean verify(ServerLevel level, BlockPos pos, TransferType type) {
        if (controllers.get(Port.of(level, pos, type)) == null) return verify(level, pos);
        LevelChunk chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        if (chunk == null || NetworkPort.modeOf(chunk.getBlockState(pos), type) != null) return true;
        controllers.unlink(Port.of(level, pos, type));
        return false;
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
        // Whoever had access when the routes are built now, the audit has not seen it yet.
        openSides.remove(controller);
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
        updateSources(controller);
        for (Direction direction : DIRECTIONS) changed.add(new End(Face.ofBus(controller.dimension(), controller.pos(), direction), controller.type()));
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
        runAfterwards();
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

    /** Why the sides of a bus that pull move nothing, or null if there is no bus, and no controller that pipes of other mods bring something to. */
    public @Nullable Diagnosis diagnose(ServerLevel level, BlockPos pos) {
        BusGraph graph = graph(level);
        int node = graph.node(pos.asLong());
        Map<Direction, List<TransferEngine.Reason>> sides = new EnumMap<>(Direction.class);
        if (node == 0) {
            if (!(level.getBlockState(pos).getBlock() instanceof NetworkPort block)) return null;
            for (TransferType type : block.types()) for (Direction direction : DIRECTIONS) {
                Face face = Face.ofBus(level.dimension(), pos, direction);
                if (engines.containsKey(type) && engines.get(type).has(face)) sides.computeIfAbsent(direction, key -> new ArrayList<>()).addAll(engines.get(type).explain(face));
            }
            return sides.isEmpty() ? null : new Diagnosis(sides, List.of());
        }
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

    /** Nothing reports that a player becomes an operator or is none anymore, and routes remember who had access. */
    private void auditAccess(Port controller) {
        ControllerLink link = controllers.get(controller);
        if (link == null) return;
        int open = 0;
        if (link.mode() == ControllerMode.OUTPUT) for (Direction side : DIRECTIONS) if (link.connects(side) && isAllowed(link, side)) open |= 1 << side.get3DDataValue();
        Integer previous = openSides.put(controller, open);
        if (previous == null ? link.sides() != 0 : previous != open) router.invalidate(link.network());
    }

    private void auditController() {
        if (!controllerAudit.hasNext()) {
            controllerAudit = List.copyOf(controllers.ports()).iterator();
            openSides.keySet().retainAll(controllers.ports());
        }
        if (!controllerAudit.hasNext()) return;
        Port controller = controllerAudit.next();
        // Portals look after their own links.
        if (controller.type() == TransferType.ENTITY) return;
        auditAccess(controller);
        ServerLevel level = server.getLevel(controller.dimension());
        LevelChunk chunk = level == null ? null : level.getChunkSource().getChunkNow(controller.pos().getX() >> 4, controller.pos().getZ() >> 4);
        if (chunk != null && NetworkPort.modeOf(chunk.getBlockState(controller.pos()), controller.type()) == null) {
            controllers.unlink(controller);
            if (!(chunk.getBlockState(controller.pos()).getBlock() instanceof NetworkPort) && batteries.tier(controller.block()) == null) NodeIndex.remove(level, controller.pos());
        } else if (chunk != null && loaded(level, controller.pos())) {
            for (Direction direction : DIRECTIONS) recheck(level, controller.pos(), direction, controller.type());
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

    /** A side of a bus, or of one type of a controller. */
    private record End(Face face, TransferType type) {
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
