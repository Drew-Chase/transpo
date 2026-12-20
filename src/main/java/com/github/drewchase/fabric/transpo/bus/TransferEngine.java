package com.github.drewchase.fabric.transpo.bus;

import com.github.drewchase.fabric.transpo.persistence.TranspoNetworks;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2LongMap;
import it.unimi.dsi.fastutil.objects.Object2LongMaps;
import it.unimi.dsi.fastutil.objects.Object2LongOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.UUID;

public final class TransferEngine<R> extends SavedData {
    private static final TicketType<ChunkPos> TICKET = TicketType.create("transpo_transfer", Comparator.comparingLong(ChunkPos::toLong), 100);
    private static final int TICKET_REFRESH = 20;
    private static final int MAX_IDLE_DELAY = 20;
    private static final int LOADING_DELAY = 5;
    private static final int LOADING_TIMEOUT = 200;
    private static final int MAX_BACKOFF = 1200;
    private static final int MAX_HOPS = 3;
    private static final int UPKEEP_INTERVAL = 1200;
    private static final int SLEEP_CHECK_INTERVAL = 100;

    private final BusSystem system;
    private final TransferKind<R> kind;
    private final TranspoNetworks networks;
    private final RandomSource random = RandomSource.create();
    private final Map<Face, Source> sources = new HashMap<>();
    private final PriorityQueue<Source> polls = new PriorityQueue<>(Comparator.comparingLong(source -> source.due));
    private final Map<ResourceKey<Level>, Long2ObjectMap<List<Source>>> asleep = new HashMap<>();
    private final PriorityQueue<Cargo<R>> arrivals = new PriorityQueue<>(Comparator.comparingLong(cargo -> cargo.due));
    private final Map<ResourceKey<Level>, Long2ObjectMap<Target<R>>> targets = new HashMap<>();
    private final Map<Face, TransferKind.Endpoint<R>> endpoints = new HashMap<>();
    private final ListTag unreadable = new ListTag();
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
        while (!arrivals.isEmpty() && arrivals.peek().due <= now) {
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
            dispatch = new Dispatch(source.face, kind.partner(level, pos), contents, endpoint, 0);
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
        int count = node.children.size();
        int start = count == 0 ? 0 : switch (node.order) {
            case ROUND_ROBIN -> Math.floorMod(node.cursor, count);
            case RANDOM -> random.nextInt(count);
            case FILL_FIRST, NEAREST_FIRST -> 0;
        };
        for (int i = 0; i < count; i++) {
            int index = (start + i) % count;
            Result result = walk(node.children.get(index), dispatch);
            if (result == Result.MOVED) node.cursor = index + 1;
            if (result != Result.REJECTED) return result;
        }
        return Result.REJECTED;
    }

    private Result dispatch(RouteNode route, Dispatch dispatch) {
        Face face = route.face;
        Face source = dispatch.source;
        if (face.dimension() == source.dimension() && (face.pos().equals(source.pos()) || face.pos().equals(dispatch.partner))) return Result.REJECTED;
        ServerLevel level = system.server().getLevel(face.dimension());
        if (level == null) return Result.REJECTED;
        Target<R> target = target(face);
        if (!BusSystem.loaded(level, face.pos())) return load(level, face, target);
        target.loadBy = 0;
        long limit = dispatch.endpoint == null ? Long.MAX_VALUE : route.tier.amount();
        Object2LongMap<R> accepted = endpoint(level, face).accept(dispatch.offered, reserved(level, face, target), limit);
        boolean moved = false;
        for (Object2LongMap.Entry<R> entry : accepted.object2LongEntrySet()) {
            long amount = dispatch.endpoint == null ? entry.getLongValue() : dispatch.endpoint.extract(entry.getKey(), entry.getLongValue());
            if (amount <= 0) continue;
            moved = true;
            dispatch.moved += amount;
            send(new Cargo<>(entry.getKey(), amount, source, face, route.path(), dispatch.hops), route.tier.hold());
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

    private void send(Cargo<R> cargo, int delay) {
        cargo.due = now + delay;
        target(cargo.target).pending.addTo(cargo.resource, cargo.amount);
        arrivals.add(cargo);
        setDirty();
    }

    private void release(Cargo<R> cargo) {
        Object2LongOpenHashMap<R> pending = target(cargo.target).pending;
        if (pending.addTo(cargo.resource, -cargo.amount) <= cargo.amount) pending.removeLong(cargo.resource);
        setDirty();
    }

    private void arrive(Cargo<R> cargo) {
        release(cargo);
        ServerLevel level = system.server().getLevel(cargo.target.dimension());
        if (level == null) {
            hold(cargo);
            return;
        }
        if (!BusSystem.loaded(level, cargo.target.pos())) {
            keepLoaded(level, cargo.target, target(cargo.target));
            send(cargo, LOADING_DELAY);
            return;
        }
        long inserted = endpoint(level, cargo.target).insert(cargo.resource, cargo.amount);
        if (inserted > 0) {
            cargo.amount -= inserted;
            delivered(cargo, inserted);
        }
        if (cargo.amount > 0) settle(cargo);
    }

    private void settle(Cargo<R> cargo) {
        if (cargo.hops < MAX_HOPS && sources.containsKey(cargo.source)) {
            RouteNode route = system.router().route(cargo.source);
            Result result = Result.MOVED;
            while (cargo.amount > 0 && result == Result.MOVED) {
                Dispatch dispatch = new Dispatch(cargo.source, null, Object2LongMaps.singleton(cargo.resource, cargo.amount), null, cargo.hops + 1);
                result = walk(route, dispatch);
                cargo.amount -= dispatch.moved;
            }
            if (cargo.amount <= 0) return;
            if (result == Result.LOADING) {
                send(cargo, LOADING_DELAY);
                return;
            }
        }
        ServerLevel level = system.server().getLevel(cargo.source.dimension());
        if (level != null && BusSystem.loaded(level, cargo.source.pos())) {
            TransferKind.Endpoint<R> origin = endpoint(level, cargo.source);
            if (origin.exists()) {
                cargo.amount -= origin.insert(cargo.resource, cargo.amount);
            } else {
                kind.drop(level, cargo.source.bus(), cargo.resource, cargo.amount);
                cargo.amount = 0;
            }
        }
        if (cargo.amount > 0) hold(cargo);
    }

    private void hold(Cargo<R> cargo) {
        cargo.hops = 0;
        send(cargo, Math.min(MAX_BACKOFF, 20 << Math.min(cargo.retries++, 6)));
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

    @Override
    public @NotNull CompoundTag save(CompoundTag tag) {
        ListTag list = unreadable.copy();
        for (Cargo<R> cargo : arrivals) {
            CompoundTag entry = new CompoundTag();
            entry.put("resource", kind.save(cargo.resource));
            entry.putLong("amount", cargo.amount);
            entry.putLong("due", cargo.due);
            entry.putInt("hops", cargo.hops);
            entry.putInt("retries", cargo.retries);
            entry.put("source", cargo.source.save());
            entry.put("target", cargo.target.save());
            ListTag networkList = new ListTag();
            for (UUID network : cargo.path.networks()) networkList.add(NbtUtils.createUUID(network));
            ListTag controllerList = new ListTag();
            for (GlobalPos controller : cargo.path.controllers()) controllerList.add(Face.savePos(controller));
            entry.put("networks", networkList);
            entry.put("controllers", controllerList);
            list.add(entry);
        }
        tag.putInt("DataVersion", 1);
        tag.put("cargo", list);
        return tag;
    }

    void load(CompoundTag tag) {
        for (Tag element : tag.getList("cargo", Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag) element;
            R resource = kind.load(entry.getCompound("resource"));
            Face source = Face.load(entry.getCompound("source"));
            Face target = Face.load(entry.getCompound("target"));
            if (resource == null || source == null || target == null) {
                unreadable.add(entry);
                continue;
            }
            List<UUID> networkList = new ArrayList<>();
            for (Tag network : entry.getList("networks", Tag.TAG_INT_ARRAY)) networkList.add(NbtUtils.loadUUID(network));
            List<GlobalPos> controllerList = new ArrayList<>();
            for (Tag controller : entry.getList("controllers", Tag.TAG_COMPOUND)) {
                GlobalPos pos = Face.loadPos((CompoundTag) controller);
                if (pos != null) controllerList.add(pos);
            }
            Cargo<R> cargo = new Cargo<>(resource, entry.getLong("amount"), source, target, new RouteNode.Path(networkList, controllerList), entry.getInt("hops"));
            cargo.retries = entry.getInt("retries");
            send(cargo, (int) Math.max(0, Math.min(MAX_BACKOFF, entry.getLong("due") - now)));
        }
    }

    private enum Result {
        MOVED, LOADING, REJECTED
    }

    private static final class Source {
        private final Face face;
        private final BusTier tier;
        private long due;
        private int idle;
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

    private static final class Cargo<R> {
        private final R resource;
        private final Face source;
        private final Face target;
        private final RouteNode.Path path;
        private long amount;
        private long due;
        private int hops;
        private int retries;

        private Cargo(R resource, long amount, Face source, Face target, RouteNode.Path path, int hops) {
            this.resource = resource;
            this.amount = amount;
            this.source = source;
            this.target = target;
            this.path = path;
            this.hops = hops;
        }
    }

    private final class Dispatch {
        private final Face source;
        private final @Nullable BlockPos partner;
        private final Object2LongMap<R> offered;
        private final @Nullable TransferKind.Endpoint<R> endpoint;
        private final int hops;
        private BusTier tier = BusTier.TIER_1;
        private long moved;

        private Dispatch(Face source, @Nullable BlockPos partner, Object2LongMap<R> offered, @Nullable TransferKind.Endpoint<R> endpoint, int hops) {
            this.source = source;
            this.partner = partner;
            this.offered = offered;
            this.endpoint = endpoint;
            this.hops = hops;
        }
    }
}
