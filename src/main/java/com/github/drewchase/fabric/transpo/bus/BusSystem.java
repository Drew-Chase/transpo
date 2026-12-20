package com.github.drewchase.fabric.transpo.bus;

import com.github.drewchase.fabric.transpo.block.TransferBusBlock;
import com.github.drewchase.fabric.transpo.block.entity.TransferBusBlockEntity;
import com.github.drewchase.fabric.transpo.persistence.ControllerIndex;
import com.github.drewchase.fabric.transpo.persistence.TranspoNetworks;
import com.github.drewchase.fabric.transpo.transfer.ControllerLink;
import com.github.drewchase.fabric.transpo.transfer.TransferOrder;
import com.github.drewchase.fabric.transpo.transfer.TransferType;
import it.unimi.dsi.fastutil.longs.LongArrays;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerBlockEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerWorldEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.storage.DimensionDataStorage;
import org.jetbrains.annotations.Nullable;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class BusSystem {
    private static final List<TransferKind<?>> KINDS = List.of(ItemTransferKind.INSTANCE);
    private static final Direction[] DIRECTIONS = Direction.values();
    private static final long TICK_BUDGET_NANOS = 10_000_000;
    private static final int AUDITS_PER_TICK = 32;

    private static @Nullable BusSystem instance;

    private final MinecraftServer server;
    private final ControllerIndex controllers;
    private final Map<ResourceKey<Level>, BusGraph> graphs = new HashMap<>();
    private final Map<ResourceKey<Level>, Audit> audits = new HashMap<>();
    private final Map<TransferType, TransferEngine<?>> engines = new EnumMap<>(TransferType.class);
    private final BusRouter router;

    private BusSystem(MinecraftServer server) {
        this.server = server;
        this.controllers = ControllerIndex.get(server);
        TranspoNetworks networks = TranspoNetworks.get(server);
        DimensionDataStorage storage = server.overworld().getDataStorage();
        for (ServerLevel level : server.getAllLevels()) loadGraph(level);
        router = storage.computeIfAbsent(tag -> {
            BusRouter loaded = createRouter(networks);
            loaded.load(tag);
            return loaded;
        }, () -> createRouter(networks), "transpo_routes");
        for (TransferKind<?> kind : KINDS) engines.put(kind.type(), new TransferEngine<>(this, kind, networks));
        controllers.setListener(this::controllerChanged);
        for (ServerLevel level : server.getAllLevels()) addSources(level);
    }

    private BusRouter createRouter(TranspoNetworks networks) {
        return new BusRouter(graphs, controllers, networks, (type, face) -> engines.get(type).wake(face));
    }

    public static void register() {
        ServerLifecycleEvents.SERVER_STARTED.register(BusSystem::get);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> instance = null);
        ServerTickEvents.END_SERVER_TICK.register(server -> get(server).tick());
        ServerWorldEvents.LOAD.register((server, level) -> {
            if (instance != null && instance.server == server) instance.attach(level);
        });
        ServerWorldEvents.UNLOAD.register((server, level) -> {
            if (instance != null && instance.server == server && server.isRunning()) instance.detach(level);
        });
        ServerBlockEntityEvents.BLOCK_ENTITY_LOAD.register((blockEntity, level) -> {
            if (blockEntity instanceof TransferBusBlockEntity bus && !bus.held(bus.kind()).isEmpty()) get(level.getServer()).engine(bus).attach(level, bus);
        });
        ServerBlockEntityEvents.BLOCK_ENTITY_UNLOAD.register((blockEntity, level) -> {
            if (blockEntity instanceof TransferBusBlockEntity bus && instance != null && instance.server == level.getServer()) instance.engine(bus).detach(bus);
        });
        ServerChunkEvents.CHUNK_LOAD.register((level, chunk) -> {
            if (instance != null && instance.server == level.getServer()) {
                for (TransferEngine<?> engine : instance.engines.values()) engine.chunkLoaded(level, chunk.getPos().toLong());
            }
        });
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
        BusGraph graph = level.getDataStorage().computeIfAbsent(BusGraph::load, BusGraph::new, "transpo_buses");
        graph.setListener(line -> router.invalidate(line));
        graphs.put(level.dimension(), graph);
        for (GlobalPos controller : controllers.positions()) {
            if (controller.dimension() != level.dimension()) continue;
            for (Direction direction : DIRECTIONS) graph.setController(controller.pos().relative(direction).asLong(), true);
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
        if (graph.node(key) != 0) return;
        Set<UUID> touched = touchedNetworks(level.dimension(), pos);
        graph.place(key, block.kind().type(), block.tier(), !touched.isEmpty());
        touched.forEach(router::invalidate);
    }

    public void remove(ServerLevel level, BlockPos pos) {
        if (level.getBlockEntity(pos) instanceof TransferBusBlockEntity bus) engine(bus).drop(level, bus);
        BusGraph graph = graph(level);
        long key = pos.asLong();
        if (graph.node(key) == 0) return;
        removeSources(level, graph, key);
        graph.remove(key);
    }

    private void removeSources(ServerLevel level, BusGraph graph, long pos) {
        int node = graph.node(pos);
        for (Direction direction : DIRECTIONS) {
            if (BusGraph.mode(node, direction) == FaceMode.PULL) removeSource(BusGraph.type(node), Face.ofBus(level.dimension(), BlockPos.of(pos), direction));
        }
    }

    private void removeSource(TransferType type, Face source) {
        engines.get(type).remove(source);
        router.remove(source);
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
    }

    public TransferOrder order(ResourceKey<Level> dimension, BlockPos pos) {
        BusGraph graph = graphs.get(dimension);
        return graph == null ? TransferOrder.ROUND_ROBIN : BusGraph.order(graph.node(pos.asLong()));
    }

    public void setOrder(ServerLevel level, BlockPos pos, TransferOrder order) {
        graph(level).setOrder(pos.asLong(), order);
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

    private Set<UUID> touchedNetworks(ResourceKey<Level> dimension, BlockPos pos) {
        Set<UUID> touched = new HashSet<>();
        for (Direction direction : DIRECTIONS) {
            ControllerLink link = controllers.get(GlobalPos.of(dimension, pos.relative(direction)));
            if (link != null) touched.add(link.network());
        }
        return touched;
    }

    private void controllerChanged(GlobalPos controller, UUID network) {
        BusGraph graph = graphs.get(controller.dimension());
        if (graph != null) {
            for (Direction direction : DIRECTIONS) {
                BlockPos bus = controller.pos().relative(direction);
                BusGraph.Line line = graph.lineAt(bus.asLong());
                if (line == null) continue;
                graph.setController(bus.asLong(), !touchedNetworks(controller.dimension(), bus).isEmpty());
                graph.changed(line);
            }
        }
        router.invalidate(network);
    }

    private void tick() {
        long now = server.overworld().getGameTime();
        long deadline = System.nanoTime() + TICK_BUDGET_NANOS;
        for (TransferEngine<?> engine : engines.values()) engine.tick(now, deadline);
        for (ServerLevel level : server.getAllLevels()) audits.computeIfAbsent(level.dimension(), key -> new Audit()).advance(this, level);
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
                if (system.graph(level).node(positions[next]) != 0) system.verify(level, BlockPos.of(positions[next]));
            }
        }
    }
}
