package com.github.drewchase.fabric.transpo.bus;

import com.github.drewchase.fabric.transpo.block.entity.TransferBusBlockEntity;
import com.github.drewchase.fabric.transpo.persistence.TranspoNetworks;
import com.github.drewchase.fabric.transpo.transfer.TransferOrder;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2LongMap;
import it.unimi.dsi.fastutil.objects.Object2LongMaps;
import it.unimi.dsi.fastutil.objects.Object2LongOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.UUID;

public final class TransferEngine<R> {
    private static final TicketType<ChunkPos> TICKET = TicketType.create("transpo_transfer", Comparator.comparingLong(ChunkPos::toLong), 100);
    private static final int TICKET_REFRESH = 20;
    private static final int MAX_IDLE_DELAY = 20;
    private static final int LOADING_DELAY = 5;
    private static final int LOADING_TIMEOUT = 200;
    private static final int MAX_BACKOFF = 1200;
    private static final int MAX_HELD_DELAY = 100;
    private static final int MAX_TRANSIT = 72000;
    private static final int UPKEEP_INTERVAL = 1200;
    private static final int SLEEP_CHECK_INTERVAL = 100;

    private final BusSystem system;
    private final TransferKind<R> kind;
    private final TranspoNetworks networks;
    private final RandomSource random = RandomSource.create();
    private final Map<Face, Source> sources = new HashMap<>();
    private final PriorityQueue<Source> polls = new PriorityQueue<>(Comparator.comparingLong(source -> source.due));
    private final Map<ResourceKey<Level>, Long2ObjectMap<List<Source>>> asleep = new HashMap<>();
    private final PriorityQueue<Arrival<R>> arrivals = new PriorityQueue<>(Comparator.comparingLong(arrival -> arrival.cargo.due));
    private final Map<ResourceKey<Level>, Long2ObjectMap<Target<R>>> targets = new HashMap<>();
    private final Map<Face, TransferKind.Endpoint<R>> endpoints = new HashMap<>();
    private long now;

    TransferEngine(BusSystem system, TransferKind<R> kind, TranspoNetworks networks) {
        this.system = system;
        this.kind = kind;
        this.networks = networks;
        this.now = system.server().overworld().getGameTime();
    }

    public int inFlight() {
        return arrivals.size();
    }

    void attach(ServerLevel level, TransferBusBlockEntity bus) {
        now = system.server().overworld().getGameTime();
        for (Cargo<R> cargo : bus.held(kind)) {
            if (cargo.queued) continue;
            if (cargo.target != null) target(cargo.target).pending.addTo(cargo.resource, cargo.amount);
            enqueue(level, bus, cargo, (int) Math.max(0, Math.min(MAX_TRANSIT, cargo.due - now)));
        }
    }

    void detach(TransferBusBlockEntity bus) {
        List<Cargo<R>> held = bus.held(kind);
        if (held.isEmpty()) return;
        arrivals.removeIf(arrival -> arrival.bus == bus);
        for (Cargo<R> cargo : held) {
            if (cargo.queued && cargo.target != null) release(cargo);
            cargo.queued = false;
        }
    }

    void drop(ServerLevel level, TransferBusBlockEntity bus) {
        detach(bus);
        List<Cargo<R>> held = bus.held(kind);
        for (Cargo<R> cargo : held) kind.drop(level, bus.getBlockPos(), cargo.resource, cargo.amount);
        held.clear();
        bus.heldChanged();
    }

    void add(Face face, BusTier tier) {
        Source source = new Source(face, tier);
        Source previous = sources.put(face, source);
        if (previous != null) previous.removed = true;
        schedule(source, 1);
    }

    void remove(Face face) {
        Source source = sources.remove(face);
        if (source != null) source.removed = true;
    }

    void wake(Face face) {
        Source source = sources.get(face);
        if (source == null) return;
        source.idle = 0;
        if (source.stalled) {
            source.stalled = false;
            schedule(source, 1);
        }
    }

    void chunkLoaded(ServerLevel level, long chunk) {
        Long2ObjectMap<List<Source>> chunks = asleep.get(level.dimension());
        List<Source> waking = chunks == null ? null : chunks.remove(chunk);
        if (waking != null) for (Source source : waking) schedule(source, 2);
    }

    void forgetEndpoints() {
        endpoints.clear();
    }

    void tick(long now, long deadline) {
        this.now = now;
        while (!arrivals.isEmpty() && arrivals.peek().cargo.due <= now) {
            arrive(arrivals.poll());
            if (System.nanoTime() > deadline) break;
        }
        while (!polls.isEmpty() && polls.peek().due <= now) {
            Source source = polls.poll();
            if (!source.removed) poll(source);
            if (System.nanoTime() > deadline) break;
        }
        if (now % SLEEP_CHECK_INTERVAL == 0) wakeLoaded();
        if (now % UPKEEP_INTERVAL == 0) {
            endpoints.clear();
            for (Long2ObjectMap<Target<R>> level : targets.values()) level.values().removeIf(target -> target.pending.isEmpty() && now > target.retryAt + MAX_BACKOFF);
        }
    }

    private void wakeLoaded() {
        for (Map.Entry<ResourceKey<Level>, Long2ObjectMap<List<Source>>> entry : asleep.entrySet()) {
            ServerLevel level = system.server().getLevel(entry.getKey());
            if (level == null) continue;
            for (long chunk : entry.getValue().keySet().toLongArray()) {
                if (level.getChunkSource().getChunkNow(ChunkPos.getX(chunk), ChunkPos.getZ(chunk)) != null) chunkLoaded(level, chunk);
            }
        }
    }

    private void schedule(Source source, int delay) {
        source.due = now + delay;
        polls.add(source);
    }

    private void poll(Source source) {
        ServerLevel level = system.server().getLevel(source.face.dimension());
        BlockPos pos = source.face.pos();
        if (level == null || level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) == null) {
            asleep.computeIfAbsent(source.face.dimension(), key -> new Long2ObjectOpenHashMap<>())
                    .computeIfAbsent(ChunkPos.asLong(pos), key -> new ArrayList<>()).add(source);
            return;
        }
        if (!BusSystem.loaded(level, pos)) {
            schedule(source, MAX_IDLE_DELAY);
            return;
        }
        if (!system.verify(level, source.face.bus())) return;
        RouteNode route = system.router().route(source.face);
        if (route.children.isEmpty()) {
            source.stalled = true;
            return;
        }
        TransferKind.Endpoint<R> endpoint = endpoint(level, source.face);
        Object2LongMap<R> contents = endpoint.contents(source.tier.amount());
        Result result = Result.REJECTED;
        Dispatch dispatch = null;
        if (!contents.isEmpty()) {
            dispatch = new Dispatch(source, kind.partner(level, pos), contents, endpoint);
            result = walk(route, dispatch);
        }
        if (result == Result.MOVED) {
            source.idle = 0;
            schedule(source, dispatch.tier.interval());
        } else if (result == Result.LOADING) {
            schedule(source, LOADING_DELAY);
        } else {
            source.idle = Math.min(source.idle + 1, 5);
            schedule(source, Math.min(MAX_IDLE_DELAY, Math.max(source.tier.interval(), 1 << source.idle)));
        }
    }

    private Result walk(RouteNode node, Dispatch dispatch) {
        if (node.face != null) return dispatch(node, dispatch);
        Source origin = node.parent == null ? dispatch.origin : null;
        TransferOrder order = origin == null ? node.order : system.order(origin.face.dimension(), origin.face.bus());
        List<RouteNode> children = origin != null && order == TransferOrder.NEAREST_FIRST ? system.router().nearest(origin.face) : node.children;
        int count = children.size();
        int start = count == 0 ? 0 : switch (order) {
            case ROUND_ROBIN -> Math.floorMod(origin == null ? node.cursor : origin.cursor, count);
            case RANDOM -> random.nextInt(count);
            case FILL_FIRST, NEAREST_FIRST -> 0;
        };
        for (int i = 0; i < count; i++) {
            int index = (start + i) % count;
            Result result = walk(children.get(index), dispatch);
            if (result == Result.MOVED) {
                if (origin == null) node.cursor = index + 1;
                else origin.cursor = index + 1;
            }
            if (result != Result.REJECTED) return result;
        }
        return Result.REJECTED;
    }

    private Result dispatch(RouteNode route, Dispatch dispatch) {
        Face face = route.face;
        Face source = dispatch.origin.face;
        if (face.dimension() == source.dimension() && (face.pos().equals(source.pos()) || face.pos().equals(dispatch.partner))) return Result.REJECTED;
        ServerLevel level = system.server().getLevel(face.dimension());
        if (level == null) return Result.REJECTED;
        Target<R> target = target(face);
        if (!BusSystem.loaded(level, face.pos())) return load(level, face, target);
        target.loadBy = 0;
        long limit = dispatch.endpoint == null ? Long.MAX_VALUE : route.tier.amount();
        Object2LongMap<R> accepted = endpoint(level, face).accept(dispatch.offered, reserved(level, face, target), limit);
        if (accepted.isEmpty()) {
            target.fail(now);
            return Result.REJECTED;
        }
        int hold = route.tier.hold() * system.router().length(source, route);
        boolean moved = false;
        for (Object2LongMap.Entry<R> entry : accepted.object2LongEntrySet()) {
            long amount = dispatch.endpoint == null ? entry.getLongValue() : dispatch.endpoint.extract(entry.getKey(), entry.getLongValue());
            if (amount <= 0) continue;
            moved = true;
            dispatch.moved += amount;
            send(source, new Cargo<>(entry.getKey(), amount, source.side().getOpposite(), face, route.path()), hold);
        }
        if (!moved) {
            target.fail(now);
            return Result.REJECTED;
        }
        target.failures = 0;
        target.retryAt = 0;
        dispatch.tier = route.tier;
        keepLoaded(level, face, target);
        return Result.MOVED;
    }

    private Result load(ServerLevel level, Face face, Target<R> target) {
        if (now < target.retryAt) return Result.REJECTED;
        if (target.loadBy == 0 || now > target.loadBy + LOADING_TIMEOUT) target.loadBy = now + LOADING_TIMEOUT;
        if (now > target.loadBy) {
            target.loadBy = 0;
            target.fail(now);
            return Result.REJECTED;
        }
        keepLoaded(level, face, target);
        return Result.LOADING;
    }

    private void keepLoaded(ServerLevel level, Face face, Target<R> target) {
        if (now < target.ticketAt + TICKET_REFRESH && target.ticketAt != 0) return;
        target.ticketAt = now;
        ChunkPos chunk = new ChunkPos(face.pos());
        level.getChunkSource().addRegionTicket(TICKET, chunk, 1, chunk);
    }

    private @Nullable Object2LongMap<R> reserved(ServerLevel level, Face face, Target<R> target) {
        BlockPos partner = kind.partner(level, face.pos());
        Target<R> other = partner == null ? null : targets.get(face.dimension()).get(partner.asLong());
        if (other == null || other.pending.isEmpty()) return target.pending.isEmpty() ? null : target.pending;
        if (target.pending.isEmpty()) return other.pending;
        Object2LongOpenHashMap<R> reserved = new Object2LongOpenHashMap<>(target.pending);
        for (Object2LongMap.Entry<R> entry : other.pending.object2LongEntrySet()) reserved.addTo(entry.getKey(), entry.getLongValue());
        return reserved;
    }

    private void send(Face source, Cargo<R> cargo, int delay) {
        ServerLevel level = system.server().getLevel(source.dimension());
        BlockPos pos = source.bus();
        TransferBusBlockEntity bus = level.getBlockEntity(pos) instanceof TransferBusBlockEntity existing ? existing : new TransferBusBlockEntity(pos, level.getBlockState(pos));
        if (bus.getLevel() == null) level.setBlockEntity(bus);
        target(cargo.target).pending.addTo(cargo.resource, cargo.amount);
        enqueue(level, bus, cargo, delay);
        bus.held(kind).add(cargo);
        bus.heldChanged();
    }

    private void enqueue(ServerLevel level, TransferBusBlockEntity bus, Cargo<R> cargo, int delay) {
        cargo.due = now + delay;
        cargo.queued = true;
        arrivals.add(new Arrival<>(level, bus, cargo));
    }

    private void release(Cargo<R> cargo) {
        Object2LongOpenHashMap<R> pending = target(cargo.target).pending;
        if (pending.addTo(cargo.resource, -cargo.amount) <= cargo.amount) pending.removeLong(cargo.resource);
    }

    private void arrive(Arrival<R> arrival) {
        Cargo<R> cargo = arrival.cargo;
        TransferBusBlockEntity bus = arrival.bus;
        BlockPos pos = bus.getBlockPos();
        if (arrival.level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) == null) {
            enqueue(arrival.level, bus, cargo, LOADING_DELAY);
            return;
        }
        if (cargo.target != null) {
            ServerLevel level = system.server().getLevel(cargo.target.dimension());
            if (level != null && !BusSystem.loaded(level, cargo.target.pos())) {
                keepLoaded(level, cargo.target, target(cargo.target));
                enqueue(arrival.level, bus, cargo, LOADING_DELAY);
                return;
            }
            release(cargo);
            long inserted = level == null ? 0 : endpoint(level, cargo.target).insert(cargo.resource, cargo.amount);
            cargo.target = null;
            cargo.amount -= inserted;
            if (inserted > 0) delivered(cargo, inserted);
        }
        int delay = cargo.amount > 0 ? settle(arrival) : 0;
        if (cargo.amount > 0) {
            enqueue(arrival.level, bus, cargo, delay);
        } else {
            cargo.queued = false;
            bus.held(kind).remove(cargo);
        }
        bus.heldChanged();
    }

    private int settle(Arrival<R> arrival) {
        Cargo<R> cargo = arrival.cargo;
        Face source = Face.ofBus(arrival.level.dimension(), arrival.bus.getBlockPos(), cargo.side);
        if (BusSystem.loaded(arrival.level, source.pos())) {
            cargo.amount -= endpoint(arrival.level, source).insert(cargo.resource, cargo.amount);
        }
        Source origin = sources.get(source);
        if (cargo.amount > 0 && origin != null) {
            RouteNode route = system.router().route(source);
            Result result = Result.MOVED;
            while (cargo.amount > 0 && result == Result.MOVED) {
                Dispatch dispatch = new Dispatch(origin, null, Object2LongMaps.singleton(cargo.resource, cargo.amount), null);
                result = walk(route, dispatch);
                cargo.amount -= dispatch.moved;
            }
            if (result == Result.LOADING) return LOADING_DELAY;
        }
        return Math.min(MAX_HELD_DELAY, 20 << Math.min(cargo.retries++, 3));
    }

    private void delivered(Cargo<R> cargo, long amount) {
        int tick = system.server().getTickCount();
        for (UUID network : cargo.path.networks()) {
            if (networks.network(network) != null) networks.stats().record(network, amount, tick);
        }
        for (GlobalPos controller : cargo.path.controllers()) {
            ServerLevel level = system.server().getLevel(controller.dimension());
            if (level != null && BusSystem.loaded(level, controller.pos())) kind.passed(level, controller.pos(), cargo.resource);
        }
    }

    private TransferKind.Endpoint<R> endpoint(ServerLevel level, Face face) {
        return endpoints.computeIfAbsent(face, key -> kind.endpoint(level, key.pos(), key.side()));
    }

    private Target<R> target(Face face) {
        return targets.computeIfAbsent(face.dimension(), key -> new Long2ObjectOpenHashMap<>()).computeIfAbsent(face.pos().asLong(), key -> new Target<>());
    }

    private enum Result {
        MOVED, LOADING, REJECTED
    }

    private static final class Source {
        private final Face face;
        private final BusTier tier;
        private long due;
        private int idle;
        private int cursor;
        private boolean stalled;
        private boolean removed;

        private Source(Face face, BusTier tier) {
            this.face = face;
            this.tier = tier;
        }
    }

    private static final class Target<R> {
        private final Object2LongOpenHashMap<R> pending = new Object2LongOpenHashMap<>();
        private int failures;
        private long retryAt;
        private long loadBy;
        private long ticketAt;

        private void fail(long now) {
            if (now < retryAt) return;
            retryAt = now + Math.min(MAX_BACKOFF, 20L << Math.min(failures++, 6));
        }
    }

    private record Arrival<R>(ServerLevel level, TransferBusBlockEntity bus, Cargo<R> cargo) {
    }

    private final class Dispatch {
        private final Source origin;
        private final @Nullable BlockPos partner;
        private final Object2LongMap<R> offered;
        private final @Nullable TransferKind.Endpoint<R> endpoint;
        private BusTier tier = BusTier.TIER_1;
        private long moved;

        private Dispatch(Source origin, @Nullable BlockPos partner, Object2LongMap<R> offered, @Nullable TransferKind.Endpoint<R> endpoint) {
            this.origin = origin;
            this.partner = partner;
            this.offered = offered;
            this.endpoint = endpoint;
        }
    }
}
