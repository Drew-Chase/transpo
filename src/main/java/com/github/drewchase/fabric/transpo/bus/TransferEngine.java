package com.github.drewchase.fabric.transpo.bus;

import com.github.drewchase.fabric.transpo.compat.ChunkTicket;
import com.github.drewchase.fabric.transpo.block.entity.TransferBusBlockEntity;
import com.github.drewchase.fabric.transpo.config.Settings;
import com.github.drewchase.fabric.transpo.persistence.BatteryIndex;
import com.github.drewchase.fabric.transpo.persistence.ControllerIndex.Port;
import com.github.drewchase.fabric.transpo.persistence.TransferHistory;
import com.github.drewchase.fabric.transpo.persistence.TranspoNetworks;
import com.github.drewchase.fabric.transpo.storage.Moves;
import com.github.drewchase.fabric.transpo.storage.Transaction;
import com.github.drewchase.fabric.transpo.transfer.TransferOrder;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2LongLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2LongMap;
import it.unimi.dsi.fastutil.objects.Object2LongMaps;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.UUID;

public final class TransferEngine<R> {
    private static final ChunkTicket TICKET = new ChunkTicket("transpo_transfer", 100);
    private static final int TICKET_REFRESH = 20;
    /** The longest pauses, as powers of two in ticks. The settings limit them further. */
    private static final int MAX_IDLE = 11;
    private static final int MAX_RETRIES = 10;
    private static final int LOADING_DELAY = 5;
    private static final long MEASURE = 1L << 40;
    private static final int MAX_TRANSIT = 72000;
    private static final int UPKEEP_INTERVAL = 1200;
    private static final int CARRIER_INTERVAL = 40;
    private static final int SLEEP_CHECK_INTERVAL = 20;

    private final BusSystem system;
    private final TransferKind<R> kind;
    private final TranspoNetworks networks;
    private final TransferHistory history;
    private final BatteryIndex batteries;
    private final RandomSource random = RandomSource.create();
    private final Map<Face, Source> sources = new HashMap<>();
    private final PriorityQueue<Source> polls = new PriorityQueue<>(Comparator.comparingLong(source -> source.due));
    private final Map<UUID, Drain> drains = new HashMap<>();
    private final PriorityQueue<Drain> drainPolls = new PriorityQueue<>(Comparator.comparingLong(drain -> drain.due));
    private final Map<ResourceKey<Level>, Long2ObjectMap<List<Source>>> asleep = new HashMap<>();
    private final PriorityQueue<Arrival<R>> arrivals = new PriorityQueue<>(Comparator.comparingLong(arrival -> arrival.cargo.due));
    private final Map<ResourceKey<Level>, Long2ObjectMap<Target<R>>> targets = new HashMap<>();
    private final Set<TransferBusBlockEntity> carriers = new ReferenceOpenHashSet<>();
    private final Map<Face, Endpoint<R>> endpoints = new HashMap<>();
    private long now;

    TransferEngine(BusSystem system, TransferKind<R> kind, TranspoNetworks networks, BatteryIndex batteries) {
        this.system = system;
        this.kind = kind;
        this.networks = networks;
        this.history = TransferHistory.get(system.server());
        this.batteries = batteries;
        this.now = system.server().overworld().getGameTime();
    }

    public int inFlight() {
        return arrivals.size();
    }

    /** Adds the sources, those asleep, those that lead nowhere, and the cargo. */
    void count(int[] counts) {
        counts[0] += sources.size();
        for (Long2ObjectMap<List<Source>> chunks : asleep.values()) for (List<Source> chunk : chunks.values()) counts[1] += chunk.size();
        for (Source source : sources.values()) if (source.stalled) counts[2]++;
        counts[3] += arrivals.size();
    }

    /** Tries out what the next poll of a source would do, without moving anything. */
    List<Reason> explain(Face face) {
        List<Reason> reasons = new ArrayList<>();
        Source source = sources.get(face);
        ServerLevel level = system.server().getLevel(face.dimension());
        if (!kind.enabled()) reasons.add(new Reason("off", 0));
        if (source == null || level == null || !level.shouldTickBlocksAt(ChunkPos.asLong(face.pos())) || !BusSystem.loaded(level, face.pos())) {
            reasons.add(new Reason("not_loaded", 0));
            return reasons;
        }
        if (level.getBlockEntity(face.bus()) instanceof TransferBusBlockEntity bus && kind.instant() && !bus.held(kind).isEmpty()) reasons.add(new Reason("rest", 0));
        BusFilter filter = system.filter(face);
        long limit = kind.amount(source.tier);
        Object2LongMap<R> all = endpoint(level, face).contents(limit, resource -> true);
        Object2LongMap<R> offered = filter == null ? all : endpoint(level, face).contents(limit, resource -> kind.matches(filter, resource));
        if (!kind.supports(level, face.pos(), face.side(), FaceMode.PULL)) reasons.add(new Reason("no_storage", 0));
        else if (all.isEmpty()) reasons.add(new Reason("empty", 0));
        else if (offered.isEmpty()) reasons.add(new Reason("filtered", 0));
        List<RouteNode> ends = new ArrayList<>();
        collect(system.router().route(face), ends);
        boolean charging = kind.instant() && Settings.BATTERIES.on() && system.router().reached(face).keySet().stream().map(batteries::pool).anyMatch(pool -> pool != null && pool.getAmount() < pool.getCapacity() && pool.supplies(face.dimension()));
        if (ends.isEmpty() && !charging) reasons.add(new Reason(chargeable(system.router().reached(face)) ? "batteries_full" : "no_target", 0));
        Map<String, Integer> problems = new LinkedHashMap<>();
        int open = charging ? 1 : 0;
        if (!offered.isEmpty()) for (RouteNode end : ends) {
            String problem = problem(face, level, end, offered);
            if (problem == null) open++;
            else problems.merge(problem, 1, Integer::sum);
        }
        problems.forEach((problem, count) -> reasons.add(new Reason(problem, count)));
        if (open > 0 && kind.enabled() && !offered.isEmpty()) reasons.add(new Reason("ready", open));
        return reasons;
    }

    private static void collect(RouteNode node, List<RouteNode> ends) {
        if (node.face != null) ends.add(node);
        for (RouteNode child : node.children) collect(child, ends);
    }

    /** Why a target takes nothing of this, or null if it does. */
    private @Nullable String problem(Face source, ServerLevel from, RouteNode end, Object2LongMap<R> offered) {
        Face face = end.face;
        if (face.dimension() == source.dimension() && (face.pos().equals(source.pos()) || face.pos().equals(kind.partner(from, source.pos())))) return "target_same";
        if (face.dimension() != source.dimension() && !Settings.BETWEEN_DIMENSIONS.on()) return "target_dimension";
        ServerLevel level = system.server().getLevel(face.dimension());
        if (level == null) return "target_dimension";
        BusFilter filter = system.filter(face);
        if (filter != null && !anyMatch(filter, offered)) return "target_filtered";
        // The engine loads it when it has something to deliver.
        if (!BusSystem.loaded(level, face.pos())) return "target_not_loaded";
        if (!kind.supports(level, face.pos(), face.side(), FaceMode.PUSH)) return "target_no_storage";
        return accept(level, face, target(face), offered, filter, kind.amount(end.tier)).isEmpty() ? "target_full" : null;
    }

    /** One line of an explanation, and how many targets it is about. The key ends a translation key. */
    public record Reason(String key, int count) {
    }

    void attach(ServerLevel level, TransferBusBlockEntity bus) {
        now = system.server().overworld().getGameTime();
        for (Cargo<R> cargo : bus.held(kind)) {
            if (cargo.queued) continue;
            if (cargo.target != null) target(cargo.target).reserve(cargo.target, cargo.resource, cargo.amount);
            enqueue(level, bus, cargo, (int) Math.max(0, Math.min(MAX_TRANSIT, cargo.due - now)));
        }
    }

    void detach(TransferBusBlockEntity bus) {
        List<Cargo<R>> held = bus.held(kind);
        if (held.isEmpty()) return;
        arrivals.removeIf(arrival -> arrival.bus == bus);
        carriers.remove(bus);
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

    /** Starts supplying a network from its batteries. The drain ends by itself when the last battery leaves. */
    void drain(UUID network) {
        if (batteries.pool(network) == null || drains.containsKey(network)) return;
        Drain drain = new Drain(network);
        drains.put(network, drain);
        schedule(drain, 1);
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

    private void wake(ServerLevel level, long chunk) {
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
        // After the sources, so batteries only supply what the sources could not.
        while (!drainPolls.isEmpty() && drainPolls.peek().due <= now) {
            poll(drainPolls.poll());
            if (System.nanoTime() > deadline) break;
        }
        if (now % SLEEP_CHECK_INTERVAL == 0) wakeLoaded();
        if (now % CARRIER_INTERVAL == 0) keepCarriersLoaded();
        if (now % UPKEEP_INTERVAL == 0) {
            endpoints.clear();
            for (Long2ObjectMap<Target<R>> level : targets.values()) level.values().removeIf(target -> target.forgettable(now));
        }
    }

    private void keepCarriersLoaded() {
        for (Iterator<TransferBusBlockEntity> iterator = carriers.iterator(); iterator.hasNext(); ) {
            TransferBusBlockEntity bus = iterator.next();
            boolean carrying = false;
            for (Cargo<R> cargo : bus.held(kind)) {
                if (cargo.target == null) continue;
                keepLoaded((ServerLevel) bus.getLevel(), cargo.source(bus).pos());
                carrying = true;
                break;
            }
            if (carrying) keepLoaded((ServerLevel) bus.getLevel(), bus.getBlockPos());
            else iterator.remove();
        }
    }

    private void wakeLoaded() {
        for (Map.Entry<ResourceKey<Level>, Long2ObjectMap<List<Source>>> entry : asleep.entrySet()) {
            ServerLevel level = system.server().getLevel(entry.getKey());
            if (level == null) continue;
            for (long chunk : entry.getValue().keySet().toLongArray()) {
                if (level.shouldTickBlocksAt(chunk)) wake(level, chunk);
            }
        }
    }

    private void schedule(Source source, int delay) {
        source.due = now + delay;
        polls.add(source);
    }

    private void schedule(Drain drain, int delay) {
        drain.due = now + delay;
        drainPolls.add(drain);
    }

    private void poll(Drain drain) {
        BatteryIndex.Pool pool = batteries.pool(drain.network);
        Endpoint<R> storage = pool == null ? null : kind.storage(pool);
        if (storage == null) {
            drains.remove(drain.network);
            return;
        }
        if (!kind.enabled() || !Settings.BATTERIES.on()) {
            schedule(drain, Settings.CABLE_IDLE_DELAY.asInt());
            return;
        }
        long moved = 0;
        List<RouteNode> outputs = pool.getAmount() > 0 ? system.router().storageRoute(drain.network).children : List.of();
        for (int i = 0; i < outputs.size() && pool.getAmount() > 0; i++) {
            RouteNode output = outputs.get(Math.floorMod(drain.cursor + i, outputs.size()));
            long limit = kind.amount(output.fastest());
            Dispatch dispatch = new Dispatch(null, null, storage.contents(limit, resource -> true), storage, limit);
            dispatch.pool = pool;
            walk(output, dispatch);
            moved += dispatch.moved;
        }
        drain.cursor++;
        drain.idle = moved > 0 ? 0 : Math.min(drain.idle + 1, MAX_IDLE);
        schedule(drain, moved > 0 ? 1 : Math.min(Settings.CABLE_IDLE_DELAY.asInt(), 1 << drain.idle));
    }

    /** Puts what the consumers left into the batteries of the networks the source reaches. */
    private void charge(Dispatch dispatch, Map<UUID, BusTier> reached) {
        if (!Settings.BATTERIES.on()) return;
        for (Map.Entry<UUID, BusTier> entry : reached.entrySet()) {
            if (dispatch.remaining <= 0 || dispatch.offered.isEmpty()) return;
            BatteryIndex.Pool pool = batteries.pool(entry.getKey());
            Endpoint<R> storage = pool == null || !pool.supplies(dispatch.origin.face.dimension()) ? null : kind.storage(pool);
            if (storage == null || !move(storage, dispatch, null, Math.min(dispatch.remaining, kind.amount(entry.getValue())), null)) continue;
            if (dispatch.tier == null) dispatch.tier = entry.getValue();
        }
    }

    private boolean chargeable(Map<UUID, BusTier> reached) {
        for (UUID network : reached.keySet()) if (batteries.pool(network) != null) return true;
        return false;
    }

    private void poll(Source source) {
        ServerLevel level = system.server().getLevel(source.face.dimension());
        BlockPos pos = source.face.pos();
        if (level == null || !level.shouldTickBlocksAt(ChunkPos.asLong(pos))) {
            asleep.computeIfAbsent(source.face.dimension(), key -> new Long2ObjectOpenHashMap<>())
                    .computeIfAbsent(ChunkPos.asLong(pos), key -> new ArrayList<>()).add(source);
            return;
        }
        if (!kind.enabled() || !BusSystem.loaded(level, pos)) {
            schedule(source, Settings.IDLE_DELAY.asInt());
            return;
        }
        if (!system.verify(level, source.face.bus())) return;
        // A cable only holds energy that found no place. It takes no more before that is gone.
        if (kind.instant() && level.getBlockEntity(source.face.bus()) instanceof TransferBusBlockEntity bus && !bus.held(kind).isEmpty()) {
            schedule(source, Settings.CABLE_IDLE_DELAY.asInt());
            return;
        }
        RouteNode route = system.router().route(source.face);
        Map<UUID, BusTier> reached = system.router().reached(source.face);
        boolean chargeable = kind.instant() && chargeable(reached);
        if (route.children.isEmpty() && !chargeable) {
            source.stalled = true;
            return;
        }
        Endpoint<R> endpoint = endpoint(level, source.face);
        BusFilter filter = system.filter(source.face);
        long limit = kind.amount(source.tier);
        Object2LongMap<R> contents = endpoint.contents(limit, resource -> filter == null || kind.matches(filter, resource));
        Result result = Result.REJECTED;
        Dispatch dispatch = null;
        if (!contents.isEmpty()) {
            dispatch = new Dispatch(source, kind.partner(level, pos), contents, endpoint, limit);
            result = walk(route, dispatch);
            if (chargeable) charge(dispatch, reached);
        }
        if (dispatch != null && dispatch.moved > 0) {
            source.idle = 0;
            schedule(source, kind.interval(dispatch.tier));
        } else if (result == Result.LOADING) {
            schedule(source, LOADING_DELAY);
        } else {
            source.idle = Math.min(source.idle + 1, MAX_IDLE);
            schedule(source, Math.min((kind.instant() ? Settings.CABLE_IDLE_DELAY : Settings.IDLE_DELAY).asInt(), Math.max(kind.interval(source.tier), 1 << source.idle)));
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
        long moved = dispatch.moved;
        for (int i = 0; i < count; i++) {
            int index = (start + i) % count;
            Result result = walk(children.get(index), dispatch);
            if (result == Result.MOVED) {
                if (origin == null) node.cursor = index + 1;
                else origin.cursor = index + 1;
            }
            if (result == Result.LOADING || dispatch.remaining <= 0) return result;
        }
        return dispatch.moved > moved ? Result.MOVED : Result.REJECTED;
    }

    private Result dispatch(RouteNode route, Dispatch dispatch) {
        Face face = route.face;
        // Null when a network's batteries are the source.
        Face source = dispatch.origin == null ? null : dispatch.origin.face;
        if (source != null && face.dimension() == source.dimension() && (face.pos().equals(source.pos()) || face.pos().equals(dispatch.partner))) return Result.REJECTED;
        if (source != null && face.dimension() != source.dimension() && !Settings.BETWEEN_DIMENSIONS.on()) return Result.REJECTED;
        if (dispatch.pool != null && !dispatch.pool.supplies(face.dimension())) return Result.REJECTED;
        // One operation shares one hold time, so it fills one tier. Instant kinds have no hold time.
        if (!kind.instant() && dispatch.tier != null && dispatch.tier != route.tier) return Result.REJECTED;
        ServerLevel level = system.server().getLevel(face.dimension());
        if (level == null) return Result.REJECTED;
        BusFilter filter = system.filter(face);
        if (filter != null && !anyMatch(filter, dispatch.offered)) return Result.REJECTED;
        Target<R> target = target(face);
        // Batteries never load a chunk: a machine there does not tick, and nothing on their side would ever unload it.
        if (!BusSystem.loaded(level, face.pos())) return source == null ? Result.REJECTED : load(level, face, target);
        target.loadBy = 0;
        long limit = dispatch.endpoint == null ? dispatch.remaining : Math.min(dispatch.remaining, kind.amount(route.tier));
        if (kind.instant()) return deliver(level, face, target, route, dispatch, filter, limit);
        R sampled = target.finishedSample(now);
        if (sampled != null) target.finishSample(room(level, face, sampled));
        Object2LongMap<R> accepted = accept(level, face, target, dispatch.offered, filter, limit);
        if (accepted.isEmpty()) {
            if (!target.pending.isEmpty() && !target.sampling()) sample(level, face, target, dispatch.offered, filter, hold(source, route));
            target.fail(now);
            return Result.REJECTED;
        }
        int hold = hold(source, route);
        boolean moved = false;
        for (Object2LongMap.Entry<R> entry : accepted.object2LongEntrySet()) {
            long amount = dispatch.endpoint == null ? entry.getLongValue() : dispatch.endpoint.extract(entry.getKey(), entry.getLongValue());
            if (amount <= 0) continue;
            moved = true;
            dispatch.took(entry.getKey(), amount);
            send(source, new Cargo<>(entry.getKey(), amount, source.side().getOpposite(), face, route.path()), hold);
        }
        if (!moved) {
            target.fail(now);
            return Result.REJECTED;
        }
        target.succeeded();
        dispatch.tier = route.tier;
        keepLoaded(level, face, target);
        return Result.MOVED;
    }

    /** Moves straight from the source to the target. Both sides change together or not at all. */
    private Result deliver(ServerLevel level, Face face, Target<R> target, RouteNode route, Dispatch dispatch, @Nullable BusFilter filter, long limit) {
        if (!move(endpoint(level, face), dispatch, filter, limit, route.path())) {
            target.fail(now);
            return Result.REJECTED;
        }
        target.succeeded();
        dispatch.tier = route.tier;
        if (dispatch.origin != null) keepLoaded(level, face, target);
        return Result.MOVED;
    }

    /** Moves up to {@code limit} into an endpoint, and counts it as delivered if there is a path. */
    private boolean move(Endpoint<R> endpoint, Dispatch dispatch, @Nullable BusFilter filter, long limit, @Nullable RouteNode.Path path) {
        boolean moved = false;
        for (R resource : List.copyOf(dispatch.offered.keySet())) {
            if (limit <= 0) break;
            if (filter != null && !kind.matches(filter, resource)) continue;
            long wanted = Math.min(limit, dispatch.offered.getLong(resource));
            // Without an endpoint, a bus holds what is moved.
            long amount = dispatch.endpoint == null ? endpoint.insert(resource, wanted) : dispatch.endpoint.moveTo(endpoint, resource, wanted, rest -> keep(dispatch, resource, rest));
            if (amount <= 0) continue;
            moved = true;
            limit -= amount;
            dispatch.took(resource, amount);
            if (path != null) delivered(path, resource, amount);
        }
        return moved;
    }

    /** Puts what neither the source nor the target took into the bus, which tries again until something takes it. */
    private void keep(Dispatch dispatch, R resource, long amount) {
        dispatch.lost(resource, amount);
        if (dispatch.pool != null) {
            dispatch.pool.putBack(amount);
            return;
        }
        Face source = dispatch.origin.face;
        send(source, new Cargo<>(resource, amount, source.side().getOpposite(), null, RouteNode.Path.NONE), 1);
    }

    private int hold(Face source, RouteNode route) {
        return kind.hold(route.tier) * system.router().length(source, route);
    }

    private boolean anyMatch(BusFilter filter, Object2LongMap<R> offered) {
        for (R resource : offered.keySet()) if (kind.matches(filter, resource)) return true;
        return false;
    }

    private Object2LongMap<R> accept(ServerLevel level, Face face, Target<R> target, Object2LongMap<R> offered, @Nullable BusFilter filter, long limit) {
        Object2LongLinkedOpenHashMap<R> accepted = null;
        Endpoint<R> endpoint = endpoint(level, face);
        try (Transaction transaction = Transaction.openOuter()) {
            reserve(level, target, transaction);
            BlockPos partner = kind.partner(level, face.pos());
            Target<R> other = partner == null ? null : targets.get(face.dimension()).get(partner.asLong());
            if (other != null) reserve(level, other, transaction);
            for (Object2LongMap.Entry<R> entry : offered.object2LongEntrySet()) {
                if (filter != null && !kind.matches(filter, entry.getKey())) continue;
                long inserted = endpoint.insert(entry.getKey(), Math.min(limit, entry.getLongValue()), transaction);
                if (inserted <= 0) continue;
                if (accepted == null) accepted = new Object2LongLinkedOpenHashMap<>();
                accepted.put(entry.getKey(), inserted);
                limit -= inserted;
                if (limit <= 0) break;
            }
        }
        return accepted == null ? Object2LongMaps.emptyMap() : accepted;
    }

    private void reserve(ServerLevel level, Target<R> target, Transaction transaction) {
        long credit = target.credit;
        for (Target.Pending<R> side : target.pending) {
            Endpoint<R> endpoint = endpoint(level, side.face());
            for (Object2LongMap.Entry<R> entry : side.amounts().object2LongEntrySet()) {
                long covered = Math.min(credit, entry.getLongValue());
                credit -= covered;
                if (entry.getLongValue() > covered) endpoint.insert(entry.getKey(), entry.getLongValue() - covered, transaction);
            }
        }
    }

    private void sample(ServerLevel level, Face face, Target<R> target, Object2LongMap<R> offered, @Nullable BusFilter filter, int hold) {
        for (R resource : offered.keySet()) {
            if (filter != null && !kind.matches(filter, resource)) continue;
            target.startSample(resource, room(level, face, resource), now + hold);
            return;
        }
    }

    private long room(ServerLevel level, Face face, R resource) {
        try (Transaction transaction = Transaction.openOuter()) {
            return endpoint(level, face).insert(resource, MEASURE, transaction);
        }
    }

    private Result load(ServerLevel level, Face face, Target<R> target) {
        if (now < target.retryAt) return Result.REJECTED;
        int timeout = Settings.LOADING_TIMEOUT.asInt();
        if (target.loadBy == 0 || now > target.loadBy + timeout) target.loadBy = now + timeout;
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
        keepLoaded(level, face.pos());
    }

    private static void keepLoaded(ServerLevel level, BlockPos pos) {
        int x = pos.getX() >> 4;
        int z = pos.getZ() >> 4;
        ticket(level, x, z);
        if ((pos.getX() & 15) == 0) ticket(level, x - 1, z);
        if ((pos.getX() & 15) == 15) ticket(level, x + 1, z);
        if ((pos.getZ() & 15) == 0) ticket(level, x, z - 1);
        if ((pos.getZ() & 15) == 15) ticket(level, x, z + 1);
    }

    private static void ticket(ServerLevel level, int x, int z) {
        TICKET.load(level, new ChunkPos(x, z), 0);
    }

    private void send(Face source, Cargo<R> cargo, int delay) {
        ServerLevel level = system.server().getLevel(source.dimension());
        BlockPos pos = source.bus();
        TransferBusBlockEntity bus = level.getBlockEntity(pos) instanceof TransferBusBlockEntity existing ? existing : new TransferBusBlockEntity(pos, level.getBlockState(pos));
        if (bus.getLevel() == null) level.setBlockEntity(bus);
        if (cargo.target != null) target(cargo.target).reserve(cargo.target, cargo.resource, cargo.amount);
        enqueue(level, bus, cargo, delay);
        bus.held(kind).add(cargo);
        bus.heldChanged();
    }

    private void enqueue(ServerLevel level, TransferBusBlockEntity bus, Cargo<R> cargo, int delay) {
        cargo.due = now + delay;
        cargo.queued = true;
        arrivals.add(new Arrival<>(level, bus, cargo));
        if (cargo.target != null && carriers.add(bus)) {
            keepLoaded(level, bus.getBlockPos());
            keepLoaded(level, cargo.source(bus).pos());
        }
    }

    private void release(Cargo<R> cargo) {
        target(cargo.target).release(cargo.target, cargo.resource, cargo.amount);
    }

    private void arrive(Arrival<R> arrival) {
        Cargo<R> cargo = arrival.cargo;
        TransferBusBlockEntity bus = arrival.bus;
        BlockPos pos = bus.getBlockPos();
        if (arrival.level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) == null) {
            enqueue(arrival.level, bus, cargo, LOADING_DELAY);
            return;
        }
        Face source = cargo.source(bus);
        if (cargo.target != null && !reaches(source, cargo.target)) {
            release(cargo);
            cargo.target = null;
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
            target(cargo.target).arrived(cargo.resource, inserted, inserted == cargo.amount);
            cargo.target = null;
            cargo.amount -= inserted;
            if (inserted > 0) delivered(cargo.path, cargo.resource, inserted);
        }
        int delay = cargo.amount > 0 ? settle(arrival, source) : 0;
        if (cargo.amount > 0) {
            enqueue(arrival.level, bus, cargo, delay);
        } else {
            cargo.queued = false;
            bus.held(kind).remove(cargo);
        }
        bus.heldChanged();
    }

    private boolean reaches(Face source, Face target) {
        boolean reaches = system.router().reaches(source, target);
        if (!sources.containsKey(source)) system.router().remove(source);
        return reaches;
    }

    private int settle(Arrival<R> arrival, Face source) {
        Cargo<R> cargo = arrival.cargo;
        if (BusSystem.loaded(arrival.level, source.pos())) {
            cargo.amount -= endpoint(arrival.level, source).insert(cargo.resource, cargo.amount);
        }
        Source origin = sources.get(source);
        if (cargo.amount > 0 && origin != null) {
            RouteNode route = system.router().route(source);
            Result result = Result.MOVED;
            while (cargo.amount > 0 && result == Result.MOVED) {
                Dispatch dispatch = new Dispatch(origin, null, single(cargo), null, cargo.amount);
                result = walk(route, dispatch);
                cargo.amount -= dispatch.moved;
                if (kind.instant() && cargo.amount > 0) {
                    charge(dispatch, system.router().reached(source));
                    cargo.amount = dispatch.remaining;
                }
            }
            if (result == Result.LOADING) return LOADING_DELAY;
        }
        if (kind.instant()) return Math.min(Settings.CABLE_IDLE_DELAY.asInt(), 1 << Math.min(cargo.retries++, MAX_RETRIES));
        return Math.min(Settings.RETRY_DELAY.asInt(), 20 << Math.min(cargo.retries++, MAX_RETRIES));
    }

    private static <R> Object2LongMap<R> single(Cargo<R> cargo) {
        Object2LongMap<R> offered = new Object2LongLinkedOpenHashMap<>(1);
        offered.put(cargo.resource, cargo.amount);
        return offered;
    }

    private void delivered(RouteNode.Path path, R resource, long amount) {
        for (UUID network : path.networks()) {
            if (networks.network(network) != null) history.record(network, amount);
        }
        for (RouteNode.Hop hop : path.controllers()) {
            GlobalPos controller = hop.controller();
            if (hop.network() != null && networks.network(hop.network()) != null) history.record(hop.network(), new Port(controller, kind.type()), amount);
            ServerLevel level = system.server().getLevel(controller.dimension());
            if (level != null && BusSystem.loaded(level, controller.pos())) kind.passed(level, controller.pos(), resource);
        }
    }

    private Endpoint<R> endpoint(ServerLevel level, Face face) {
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

    /** Supplies the outputs of one network from its batteries. */
    private static final class Drain {
        private final UUID network;
        private long due;
        private int idle;
        private int cursor;

        private Drain(UUID network) {
            this.network = network;
        }
    }

    private record Arrival<R>(ServerLevel level, TransferBusBlockEntity bus, Cargo<R> cargo) {
    }

    private final class Dispatch {
        private final @Nullable Source origin;
        private final @Nullable BlockPos partner;
        private final Object2LongMap<R> offered;
        private final @Nullable Endpoint<R> endpoint;
        /** Set if batteries are the source. */
        private @Nullable BatteryIndex.Pool pool;
        private @Nullable BusTier tier;
        private long remaining;
        private long moved;

        private Dispatch(@Nullable Source origin, @Nullable BlockPos partner, Object2LongMap<R> offered, @Nullable Endpoint<R> endpoint, long limit) {
            this.remaining = limit;
            this.origin = origin;
            this.partner = partner;
            this.offered = offered;
            this.endpoint = endpoint;
        }

        private void took(R resource, long amount) {
            moved += amount;
            remaining -= amount;
            lost(resource, amount);
        }

        /** The source has this much less to offer, but it did not arrive. */
        private void lost(R resource, long amount) {
            if (offered.put(resource, offered.getLong(resource) - amount) <= amount) offered.removeLong(resource);
        }
    }
}
