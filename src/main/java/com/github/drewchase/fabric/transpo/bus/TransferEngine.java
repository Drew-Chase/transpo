package com.github.drewchase.fabric.transpo.bus;

import com.github.drewchase.fabric.transpo.compat.ChunkTicket;
import com.github.drewchase.fabric.transpo.config.Settings;
import com.github.drewchase.fabric.transpo.persistence.BatteryIndex;
import com.github.drewchase.fabric.transpo.persistence.ControllerIndex.Port;
import com.github.drewchase.fabric.transpo.persistence.TransferHistory;
import com.github.drewchase.fabric.transpo.persistence.TranspoNetworks;
import com.github.drewchase.fabric.transpo.storage.Moves;
import com.github.drewchase.fabric.transpo.storage.Storage;
import com.github.drewchase.fabric.transpo.storage.Transaction;
import com.github.drewchase.fabric.transpo.transfer.TransferOrder;
import com.google.common.collect.Iterables;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2LongLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2LongMap;
import it.unimi.dsi.fastutil.objects.Object2LongMaps;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.UUID;
import java.util.function.LongSupplier;

public final class TransferEngine<R> {
    private static final ChunkTicket TICKET = new ChunkTicket("transpo_transfer", 100);
    private static final int TICKET_REFRESH = 20;
    /** The longest pauses, as powers of two in ticks. The settings limit them further. */
    private static final int MAX_IDLE = 11;
    private static final int MAX_RETRIES = 10;
    private static final int LOADING_DELAY = 5;
    private static final long MEASURE = 1L << 40;
    /** Ticks after which to find out again whether two sides share their space. */
    private static final int COMPARE_AGAIN = 40;
    /** For how long to count on it that a side does not take something. */
    private static final int REFUSED_AGAIN = 1200;
    /** When a line that waits for its turn looks again at the latest. Meanwhile the others leave the place empty for it. */
    private static final int LOOK_AGAIN = 20;
    /** How much longer than until its next try a line counts as waiting. */
    private static final int WAIT_LONGER = 5;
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
    /** What each source sent lately. */
    private final Map<Face, Flow.Window> lines = new HashMap<>();
    private final PriorityQueue<Source> polls = new PriorityQueue<>(Comparator.comparingLong(source -> source.due));
    private final Map<UUID, Drain> drains = new HashMap<>();
    private final PriorityQueue<Drain> drainPolls = new PriorityQueue<>(Comparator.comparingLong(drain -> drain.due));
    private final Map<ResourceKey<Level>, Long2ObjectMap<List<Source>>> asleep = new HashMap<>();
    private final PriorityQueue<Arrival<R>> arrivals = new PriorityQueue<>(Comparator.comparingLong(arrival -> arrival.cargo.due));
    private final Map<ResourceKey<Level>, Long2ObjectMap<Target<R>>> targets = new HashMap<>();
    /** What waits in the buses because it found no room, by the side it came in through. */
    private final Map<Face, List<Cargo<R>>> returned = new HashMap<>();
    private final Set<Carrier> carriers = new ReferenceOpenHashSet<>();
    private final Map<Face, Endpoint<R>> endpoints = new HashMap<>();
    private long now;
    /** Set while a pipe of another mod waits for an answer, which may depend on what that same pipe takes elsewhere. */
    private boolean asking;
    /** What is being tried out or filled right now. A pipe that leads back into a line asks about it in the middle of that, and must not change it. */
    private @Nullable Target<R> busy;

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
        Carrier bus = Carrier.find(level, face.bus(), kind.type());
        if (bus != null && kind.instant() && !bus.held(kind).isEmpty()) reasons.add(new Reason("rest", 0));
        BusFilter filter = system.filter(face);
        long limit = kind.amount(source.tier);
        Buffer<R> buffer = filled(level, face);
        // Such a side only takes what a pipe brings, never what the block beside it holds.
        boolean receiving = buffer == null && bus != null && bus.isReceiving(face.side().getOpposite());
        Endpoint<R> from = receiving ? new Endpoint<>(() -> null) : buffer != null ? new Endpoint<>(() -> buffer) : endpoint(level, face);
        Object2LongMap<R> all = from.contents(limit, resource -> true);
        Object2LongMap<R> offered = filter == null ? all : from.contents(limit, resource -> kind.matches(filter, resource));
        if (receiving) reasons.add(new Reason("receiving", 0));
        else if (!system.allows(level, face, kind, FaceMode.PULL)) reasons.add(new Reason("no_storage", 0));
        else if (all.isEmpty()) reasons.add(new Reason("empty", 0));
        else if (offered.isEmpty()) reasons.add(new Reason("filtered", 0));
        List<RouteNode> ends = new ArrayList<>();
        collect(system.router().route(face, kind.type()), ends);
        List<BatteryIndex.Pool> pools = kind.instant() ? system.router().reached(face, kind.type()).keySet().stream().map(batteries::pool).filter(Objects::nonNull).toList() : List.of();
        List<BatteryIndex.Pool> near = pools.stream().filter(pool -> pool.supplies(face.dimension())).toList();
        boolean charging = Settings.BATTERIES.on() && near.stream().anyMatch(pool -> pool.getAmount() < pool.getCapacity());
        if (ends.isEmpty() && !charging) {
            if (pools.isEmpty()) reasons.add(new Reason("no_target", 0));
            else if (Settings.BATTERIES.on() && near.isEmpty()) reasons.add(new Reason("target_dimension", pools.size()));
            else reasons.add(new Reason("batteries_full", 0));
        }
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
        String obstacle = obstacle(source, from, end, offered);
        if (obstacle != null) return obstacle;
        ServerLevel level = system.server().getLevel(end.face.dimension());
        Target<R> target = target(end.face);
        // Without the others, because this only asks whether there is room.
        return accept(level, end.face, target, offered, system.filter(end.face), kind.amount(end.tier), source, hold(source, end), List.of()).isEmpty() ? "target_full" : null;
    }

    /** The same, except that it does not ask whether there is room. */
    private @Nullable String obstacle(Face source, ServerLevel from, RouteNode end, Object2LongMap<R> offered) {
        Face face = end.face;
        if (face.dimension() == source.dimension() && (face.pos().equals(source.pos()) || face.pos().equals(kind.partner(from, source.pos())))) return "target_same";
        if (face.dimension() != source.dimension() && !Settings.BETWEEN_DIMENSIONS.on()) return "target_dimension";
        ServerLevel level = system.server().getLevel(face.dimension());
        if (level == null) return "target_dimension";
        BusFilter filter = system.filter(face);
        if (filter != null && !anyMatch(filter, offered)) return "target_filtered";
        // The engine loads it when it has something to deliver.
        if (!BusSystem.loaded(level, face.pos())) return "target_not_loaded";
        return system.allows(level, face, kind, FaceMode.PUSH) ? null : "target_no_storage";
    }

    /**
     * How much of what a pipe of another mod brings may enter the bus: what some target would take now, besides what waits in the
     * buffer already. Without that, things that fit nowhere would block the way for everything after them.
     */
    long wanted(Face source, Buffer<R> buffer, R resource, long amount) {
        long tick = system.server().overworld().getGameTime();
        // A pipe that reaches this line on two sides would ask itself forever.
        if (asking || amount <= 0 || !kind.enabled() || buffer.refuses(resource, tick)) return 0;
        BusFilter filter = system.filter(source);
        if (filter != null && !kind.matches(filter, resource)) return 0;
        RouteNode route = system.router().route(source, kind.type());
        long wanted;
        int pause = Buffer.REFUSED_TICKS;
        if (kind.instant()) {
            long waiting = buffer.amount(resource);
            long room = roomNow(source, route, resource, waiting, amount);
            wanted = Math.min(amount, room - waiting);
            // Once something has room, the next tick may have more. A machine that is full can wait as long as it does for a cable that pulls.
            pause = room > 0 ? 1 : Settings.CABLE_IDLE_DELAY.asInt();
        } else {
            List<RouteNode> ends = new ArrayList<>();
            collect(route, ends);
            wanted = 0;
            asking = true;
            try {
                long waiting = buffer.amount(resource);
                for (int i = 0; i < ends.size() && wanted <= 0; i++) {
                    long room = room(source, ends.get(i), resource, waiting + amount);
                    wanted = Math.min(amount, room - waiting);
                    // There is a place, but only for what waits here already, or the target is only full until what is on its way has gone on.
                    if (room > 0 || !target(ends.get(i).face).isIdle()) pause = Math.min(pause, kind.interval(ends.get(i).tier));
                }
            } finally {
                asking = false;
            }
        }
        if (wanted <= 0) buffer.refuse(resource, tick + pause);
        return Math.max(0, wanted);
    }

    /** How much energy batteries and machines have room for together, up to what waits already and what comes. Anything more would only disappear in the buffer. */
    private long roomNow(Face source, RouteNode route, R resource, long waiting, long amount) {
        long most = waiting + amount;
        long room = 0;
        for (UUID network : system.router().reached(source, kind.type()).keySet()) {
            BatteryIndex.Pool pool = batteries.pool(network);
            if (pool == null || !pool.supplies(source.dimension())) continue;
            room += Math.max(0, pool.getCapacity() - pool.getAmount());
            if (room >= most) return most;
        }
        List<RouteNode> ends = new ArrayList<>();
        collect(route, ends);
        if (ends.isEmpty()) return room;
        ServerLevel from = system.server().getLevel(source.dimension());
        Object2LongMap<R> offered = new Object2LongLinkedOpenHashMap<>(1);
        offered.put(resource, amount);
        asking = true;
        // In one transaction, so a machine that several cables reach counts once.
        try (Transaction transaction = Transaction.openAnywhere()) {
            for (RouteNode end : ends) {
                String obstacle = obstacle(source, from, end, offered);
                // The engine only loads it for energy that is there, and only then it shows whether it has room.
                if ("target_not_loaded".equals(obstacle) && waiting == 0) return most;
                if (obstacle == null) room += endpoint(system.server().getLevel(end.face.dimension()), end.face).insert(resource, most - room, transaction);
                if (room >= most) return most;
            }
        } finally {
            asking = false;
        }
        return room;
    }

    /** How much of this a target would take now, also over several operations. */
    private long room(Face source, RouteNode end, R resource, long amount) {
        ServerLevel from = system.server().getLevel(source.dimension());
        Object2LongMap<R> offered = new Object2LongLinkedOpenHashMap<>(1);
        offered.put(resource, amount);
        String obstacle = obstacle(source, from, end, offered);
        if (obstacle != null) return obstacle.equals("target_not_loaded") ? amount : 0;
        ServerLevel level = system.server().getLevel(end.face.dimension());
        // Here as well, because a pipe brings nothing while the target seems full, so nothing would ever be sent and measured.
        return acceptOrSample(level, end, target(end.face), offered, system.filter(end.face), amount, source).getLong(resource);
    }

    /** What a pipe of another mod brought to this side, or null if there is nothing. */
    private @Nullable Buffer<R> filled(ServerLevel level, Face face) {
        Direction side = face.side().getOpposite();
        Carrier bus = Carrier.find(level, face.bus(), kind.type());
        return bus != null && bus.isFilled(side) ? bus.buffer(kind, side) : null;
    }

    /** Where a pipe of another mod takes goods from a side that pushes, or null while none does. */
    private @Nullable Buffer<R> outlet(ServerLevel level, Face face) {
        if (!system.hasAskers(now)) return null;
        Direction side = face.side().getOpposite();
        Carrier bus = Carrier.find(level, face.bus(), kind.type());
        if (bus == null || !bus.isTouched(side)) return null;
        Buffer<R> buffer = bus.buffer(kind, side);
        return buffer.isAsked(system.server().overworld().getGameTime()) && system.mode(level, face.bus(), side, kind.type()) == FaceMode.PUSH ? buffer : null;
    }

    /** Something came in, so the source does not wait out its pause. */
    void arrived(Face face) {
        Source source = sources.get(face);
        if (source == null || source.idle == 0) return;
        source.idle = 0;
        if (polls.remove(source)) schedule(source, 1);
    }

    /** One line of an explanation, and how many targets it is about. The key ends a translation key. */
    public record Reason(String key, int count) {
    }

    void attach(ServerLevel level, Carrier bus) {
        now = system.server().overworld().getGameTime();
        for (Cargo<R> cargo : bus.held(kind)) {
            if (cargo.queued) continue;
            enqueue(level, bus, cargo, (int) Math.max(0, Math.min(MAX_TRANSIT, cargo.due - now)));
        }
    }

    void detach(Carrier bus) {
        List<Cargo<R>> held = bus.held(kind);
        if (held.isEmpty()) return;
        arrivals.removeIf(arrival -> arrival.bus == bus);
        carriers.remove(bus);
        for (Cargo<R> cargo : held) {
            if (cargo.queued) release(bus, cargo);
            cargo.queued = false;
        }
    }

    void drop(ServerLevel level, Carrier bus) {
        detach(bus);
        List<Cargo<R>> held = bus.held(kind);
        for (Cargo<R> cargo : held) kind.drop(level, bus.pos(), cargo.resource, cargo.amount);
        for (Direction side : Direction.values()) {
            if (!bus.isFilled(side)) continue;
            Buffer<R> buffer = bus.buffer(kind, side);
            for (R resource : buffer.resources()) kind.drop(level, bus.pos(), resource, buffer.amount(resource));
        }
        clear(bus);
    }

    /** Deletes all that a bus or controller holds. */
    void clear(Carrier bus) {
        detach(bus);
        bus.held(kind).clear();
        for (Direction side : Direction.values()) if (bus.isFilled(side)) bus.buffer(kind, side).clear();
        bus.changed();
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

    boolean has(Face face) {
        return sources.containsKey(face);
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
            Set<Face> sending = new HashSet<>();
            for (Long2ObjectMap<Target<R>> level : targets.values()) {
                for (Target<R> target : level.values()) target.tidy(now, sending);
                level.values().removeIf(target -> target.forgettable(now));
            }
            lines.keySet().retainAll(sending);
        }
    }

    private void keepCarriersLoaded() {
        for (Iterator<Carrier> iterator = carriers.iterator(); iterator.hasNext(); ) {
            Carrier bus = iterator.next();
            boolean carrying = false;
            for (Cargo<R> cargo : bus.held(kind)) {
                if (cargo.target == null) continue;
                keepLoaded((ServerLevel) bus.level(), cargo.source(bus).pos());
                carrying = true;
                break;
            }
            if (carrying) keepLoaded((ServerLevel) bus.level(), bus.pos());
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
        // What each Output controller passed on already, because its cables carry that and what goes to other batteries together.
        Map<GlobalPos, Long> passed = new HashMap<>();
        List<RouteNode> outputs = pool.getAmount() > 0 ? system.router().storageRoute(drain.network).children : List.of();
        for (int i = 0; i < outputs.size() && pool.getAmount() > 0; i++) {
            RouteNode output = outputs.get(Math.floorMod(drain.cursor + i, outputs.size()));
            long limit = kind.amount(output.fastest());
            Dispatch dispatch = new Dispatch(null, null, storage.contents(limit, resource -> true), storage, limit);
            dispatch.pool = pool;
            walk(output, dispatch);
            moved += dispatch.moved;
            if (dispatch.moved > 0) passed.put(output.controller, dispatch.moved);
        }
        moved += chargeOthers(drain, pool, storage, passed);
        drain.cursor++;
        drain.idle = moved > 0 ? 0 : Math.min(drain.idle + 1, MAX_IDLE);
        schedule(drain, moved > 0 ? 1 : Math.min(Settings.CABLE_IDLE_DELAY.asInt(), 1 << drain.idle));
    }

    /** Puts what the consumers left into the batteries of the networks that the outputs of this one lead into. */
    private long chargeOthers(Drain drain, BatteryIndex.Pool pool, Endpoint<R> storage, Map<GlobalPos, Long> passed) {
        Map<UUID, RouteNode.Entrance> reached = system.router().reachedFromStorage(drain.network);
        if (reached.size() < 2 || pool.getAmount() <= 0) return 0;
        long moved = 0;
        List<UUID> others = new ArrayList<>(reached.keySet());
        for (int i = 0; i < others.size() && pool.getAmount() > 0; i++) {
            UUID network = others.get(Math.floorMod(drain.cursor + i, others.size()));
            BatteryIndex.Pool other = network.equals(drain.network) ? null : batteries.pool(network);
            if (other == null || other.getAmount() >= other.getCapacity()) continue;
            // Networks that lead into each other would pass the same energy around forever.
            if (system.router().reachedFromStorage(network).containsKey(drain.network)) continue;
            RouteNode.Entrance entrance = reached.get(network);
            List<RouteNode.Hop> way = entrance.path().controllers();
            GlobalPos output = way.get(0).controller();
            if (!pool.supplies(output.dimension()) || !other.supplies(way.get(way.size() - 1).controller().dimension())) continue;
            long limit = kind.amount(entrance.tier()) - passed.getOrDefault(output, 0L);
            Endpoint<R> target = kind.storage(other);
            if (limit <= 0 || target == null) continue;
            Dispatch dispatch = new Dispatch(null, null, storage.contents(limit, resource -> true), storage, limit);
            dispatch.pool = pool;
            if (!move(target, dispatch, null, limit, null)) continue;
            record(entrance.path(), dispatch.moved, true, true);
            passed.merge(output, dispatch.moved, Long::sum);
            moved += dispatch.moved;
        }
        return moved;
    }

    /** Puts what the consumers left into the batteries of the networks the source reaches. */
    private void charge(Dispatch dispatch, Map<UUID, RouteNode.Entrance> reached) {
        if (!Settings.BATTERIES.on()) return;
        for (Map.Entry<UUID, RouteNode.Entrance> entry : reached.entrySet()) {
            BusTier tier = entry.getValue().tier();
            if (dispatch.remaining <= 0 || dispatch.offered.isEmpty()) return;
            BatteryIndex.Pool pool = batteries.pool(entry.getKey());
            Endpoint<R> storage = pool == null || !pool.supplies(dispatch.origin.face.dimension()) ? null : kind.storage(pool);
            long before = dispatch.moved;
            if (storage == null || !move(storage, dispatch, null, Math.min(dispatch.remaining, kind.amount(tier)), null)) continue;
            record(entry.getValue().path(), dispatch.moved - before, false, true);
            if (dispatch.tier == null) dispatch.tier = tier;
        }
    }

    private boolean chargeable(Map<UUID, RouteNode.Entrance> reached) {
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
        if (!system.verify(level, source.face.bus(), kind.type())) return;
        Carrier bus = Carrier.find(level, source.face.bus(), kind.type());
        // A cable only holds energy that found no place. It takes no more before that is gone.
        if (kind.instant() && bus != null && !bus.held(kind).isEmpty()) {
            schedule(source, Settings.CABLE_IDLE_DELAY.asInt());
            return;
        }
        RouteNode route = system.router().route(source.face, kind.type());
        Map<UUID, RouteNode.Entrance> reached = system.router().reached(source.face, kind.type());
        boolean chargeable = kind.instant() && chargeable(reached);
        if (route.children.isEmpty() && !chargeable) {
            source.stalled = true;
            return;
        }
        long limit = kind.amount(source.tier);
        Direction side = source.face.side().getOpposite();
        Dispatch dispatch = null;
        // First what a pipe brought to this side, then what the bus takes out of the block there itself.
        if (bus != null && bus.isFilled(side)) {
            Buffer<R> buffer = bus.buffer(kind, side);
            dispatch = dispatch(source, level, behindReturned(bus, source.face, new Endpoint<>(() -> buffer)), route, limit, chargeable ? reached : null);
        }
        if ((bus == null || !bus.isReceiving(side)) && (dispatch == null || dispatch.moved == 0 || kind.instant() && dispatch.moved < limit)) {
            Dispatch before = dispatch;
            dispatch = dispatch(source, level, behindReturned(bus, source.face, endpoint(level, source.face)), route, before == null ? limit : limit - before.moved, chargeable ? reached : null);
            if (before != null) dispatch.again = Math.min(dispatch.again, before.again);
            if (before != null && before.moved > 0 && dispatch.moved == 0) dispatch = before;
        }
        if (dispatch != null && dispatch.moved > 0) {
            source.idle = 0;
            schedule(source, kind.interval(dispatch.tier));
        } else if (dispatch != null && dispatch.result == Result.LOADING) {
            schedule(source, LOADING_DELAY);
        } else {
            source.idle = Math.min(source.idle + 1, MAX_IDLE);
            int delay = Math.min((kind.hold(source.tier) == 0 ? Settings.CABLE_IDLE_DELAY : Settings.IDLE_DELAY).asInt(), Math.max(kind.interval(source.tier), 1 << source.idle));
            schedule(source, dispatch == null ? delay : (int) Math.min(delay, dispatch.again - now));
        }
    }

    /** A source with what came back to its side in front. Otherwise new goods would take every place that becomes free, and it would pile up in the bus. */
    private Endpoint<R> behindReturned(@Nullable Carrier bus, Face face, Endpoint<R> endpoint) {
        List<Cargo<R>> waiting = bus == null || returned.isEmpty() ? null : returned.get(face);
        return waiting == null ? endpoint : new Endpoint<>(() -> new Returned(bus, face, waiting, endpoint.source().get()));
    }

    /** Sends out what the endpoint has, to the targets and then to batteries. */
    private Dispatch dispatch(Source source, ServerLevel level, Endpoint<R> endpoint, RouteNode route, long limit, @Nullable Map<UUID, RouteNode.Entrance> batteries) {
        BusFilter filter = system.filter(source.face);
        Object2LongMap<R> contents = endpoint.contents(limit, resource -> filter == null || kind.matches(filter, resource));
        Dispatch dispatch = new Dispatch(source, kind.partner(level, source.face.pos()), contents, endpoint, limit);
        if (contents.isEmpty()) return dispatch;
        dispatch.result = walk(route, dispatch);
        if (batteries != null) charge(dispatch, batteries);
        return dispatch;
    }

    private Result walk(RouteNode node, Dispatch dispatch) {
        if (node.face != null) return dispatch(node, dispatch);
        Source origin = node.parent == null ? dispatch.origin : null;
        TransferOrder order = origin == null ? node.order : system.order(origin.face.dimension(), origin.face.bus());
        List<RouteNode> children = origin != null && order == TransferOrder.NEAREST_FIRST ? system.router().nearest(origin.face, kind.type()) : node.children;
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
            // Without a limit, only an empty offer says that everything is delivered.
            if (result == Result.LOADING || dispatch.remaining <= 0 || dispatch.offered.isEmpty()) return result;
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
        Object2LongMap<R> accepted = acceptOrSample(level, route, target, dispatch.offered, filter, limit, source);
        if (accepted.isEmpty()) {
            Target<R> other = partner(level, face);
            dispatch.again = Math.min(dispatch.again, Math.min(target.sampleOver(now), other == null ? Long.MAX_VALUE : other.sampleOver(now)));
            Flow<R> flow = target.flow(face, source);
            if (flow != null && flow.isWaiting(now)) dispatch.again = Math.min(dispatch.again, now + Math.max(LOOK_AGAIN, kind.interval(route.tier)));
            target.fail(now);
            return Result.REJECTED;
        }
        int hold = hold(source, route);
        boolean moved = false;
        for (Object2LongMap.Entry<R> entry : accepted.object2LongEntrySet()) {
            if (hold == 0) {
                // It arrives in the same tick, so it never has to wait in the bus.
                long amount = filling(level, face, entry.getKey(), () -> move(dispatch, endpoint(level, face), entry.getKey(), entry.getLongValue()));
                if (amount <= 0) continue;
                moved = true;
                if (source != null) {
                    Flow<R> flow = target.sent(face, source, entry.getKey(), amount, now);
                    flow.released(entry.getKey(), amount);
                    flow.arrived(entry.getKey(), amount, now);
                }
                delivered(route.path(), entry.getKey(), amount, false);
                continue;
            }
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
            long amount = move(dispatch, endpoint, resource, Math.min(limit, dispatch.offered.getLong(resource)));
            if (amount <= 0) continue;
            moved = true;
            limit -= amount;
            if (path != null) delivered(path, resource, amount, dispatch.pool != null);
        }
        return moved;
    }

    /** Moves one resource straight from the source to the target. Without an endpoint, a bus holds what is moved. */
    private long move(Dispatch dispatch, Endpoint<R> target, R resource, long amount) {
        long moved = dispatch.endpoint == null ? target.insert(resource, amount) : dispatch.endpoint.moveTo(target, resource, amount, rest -> keep(dispatch, resource, rest));
        if (moved > 0) dispatch.took(resource, moved);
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
        int hold = kind.hold(route.tier);
        return hold == 0 ? 0 : hold * system.router().length(source, route, kind.type());
    }

    private boolean anyMatch(BusFilter filter, Object2LongMap<R> offered) {
        for (R resource : offered.keySet()) if (kind.matches(filter, resource)) return true;
        return false;
    }

    private Object2LongMap<R> accept(ServerLevel level, Face face, Target<R> target, Object2LongMap<R> offered, @Nullable BusFilter filter, long limit, Face source, int hold, List<Flow<R>> place) {
        Object2LongMap<R> accepted = tryOut(level, face, target, offered, filter, limit, hold, Object2LongMaps.emptyMap(), Object2LongMaps.emptyMap());
        if (accepted.isEmpty()) {
            Buffer<R> outlet = target.isIdle() ? null : endpoint(level, face).outlet().get();
            return outlet != null && outlet.makeRoom() ? accept(level, face, target, offered, filter, limit, source, hold, place) : accepted;
        }
        Object2LongMap<R> shares = shares(level, face, target, accepted, limit, source, hold, place);
        boolean enough = true;
        for (Object2LongMap.Entry<R> share : shares.object2LongEntrySet()) enough &= share.getLongValue() >= accepted.getLong(share.getKey());
        if (enough) return accepted;
        // Without what is too much, there may be more of the rest.
        if (total(accepted) >= limit) shares = shares(level, face, target, offered, limit, source, hold, place);
        // The target has to confirm the smaller amounts as well, because some take only whole steps.
        return tryOut(level, face, target, offered, filter, limit, hold, shares, accepted);
    }

    /**
     * What a target would take, next to what is on its way there.
     *
     * @param shares the most of some resources
     * @param before what it would take without the shares. The rest of that stays free for the others, also from the next resource
     */
    private Object2LongMap<R> tryOut(ServerLevel level, Face face, Target<R> target, Object2LongMap<R> offered, @Nullable BusFilter filter, long limit, int hold, Object2LongMap<R> shares, Object2LongMap<R> before) {
        Object2LongLinkedOpenHashMap<R> accepted = null;
        Endpoint<R> endpoint = endpoint(level, face);
        Target<R> outer = busy;
        busy = target;
        try (Transaction transaction = Transaction.openAnywhere()) {
            reserve(level, face, target, hold, transaction);
            for (Object2LongMap.Entry<R> entry : offered.object2LongEntrySet()) {
                if (filter != null && !kind.matches(filter, entry.getKey())) continue;
                long most = Math.min(limit, entry.getLongValue());
                if (shares.containsKey(entry.getKey())) most = Math.min(most, shares.getLong(entry.getKey()));
                long inserted = most <= 0 ? 0 : endpoint.insert(entry.getKey(), most, transaction);
                long free = shares.containsKey(entry.getKey()) ? before.getLong(entry.getKey()) - inserted : 0;
                if (free > 0) endpoint.insert(entry.getKey(), free, transaction);
                if (inserted <= 0) continue;
                if (accepted == null) accepted = new Object2LongLinkedOpenHashMap<>();
                accepted.put(entry.getKey(), inserted);
                limit -= inserted;
                if (limit <= 0) break;
            }
        } finally {
            busy = outer;
        }
        return accepted == null ? Object2LongMaps.emptyMap() : accepted;
    }

    /** The other half of a double chest, if something is or was on its way there. */
    private @Nullable Target<R> partner(ServerLevel level, Face face) {
        BlockPos partner = kind.partner(level, face.pos());
        Long2ObjectMap<Target<R>> beside = partner == null ? null : targets.get(face.dimension());
        return beside == null ? null : beside.get(partner.asLong());
    }

    /** Where a pipe of another mod takes goods, the bus makes the room itself. It would look as if the target was emptied. */
    private boolean makesRoom(ServerLevel level, Face face) {
        Buffer<R> outlet = endpoint(level, face).outlet().get();
        return outlet != null && outlet.isTaken();
    }

    /** Keeps room for what is on its way to a target, except for what the target probably loses before the new goods arrive. */
    private void reserve(ServerLevel level, Face face, Target<R> target, int hold, Transaction transaction) {
        Target<R> other = partner(level, face);
        Target.Space<R> space = target.space(face);
        double rate = Math.max(space == null ? 0 : space.rate(), other == null ? 0 : other.rate());
        long credit = 0;
        if (rate > 0 && !makesRoom(level, face)) credit = (space == null ? new Target.Space<R>() : space).credit(other, rate, now, hold);
        if (space != null) credit = reserve(level, space, transaction, credit);
        if (other != null) for (Target.Space<R> beside : other.spaces) credit = reserve(level, beside, transaction, credit);
        // What the rest loses makes no room here. It is only kept in mind because that is not known for sure.
        for (Target.Space<R> beside : target.spaces) if (beside != space) reserve(level, beside, transaction, 0);
    }

    /** Returns what is left of the credit. */
    private long reserve(ServerLevel level, Target.Space<R> space, Transaction transaction, long credit) {
        for (Target.Side<R> side : space.sides) {
            if (side.isIdle()) continue;
            Endpoint<R> endpoint = endpoint(level, side.face);
            for (Object2LongMap.Entry<R> entry : side.amounts.object2LongEntrySet()) {
                // What always comes back gets room that is there now, or the others fill it again before these goods arrive.
                long covered = credit <= 0 ? 0 : Math.min(credit, Math.max(0, entry.getLongValue() - side.unsure(entry.getKey(), now)));
                credit -= covered;
                if (entry.getLongValue() > covered) endpoint.insert(entry.getKey(), entry.getLongValue() - covered, transaction);
            }
        }
        return credit;
    }

    /** What a target takes now. If that is not all, because it has to keep room for what is on its way, this measures how fast it is emptied. */
    private Object2LongMap<R> acceptOrSample(ServerLevel level, RouteNode end, Target<R> target, Object2LongMap<R> offered, @Nullable BusFilter filter, long limit, Face source) {
        Target<R> other = partner(level, end.face);
        int hold = hold(source, end);
        if (busy != null && (busy == target || busy == other)) return accept(level, end.face, target, offered, filter, limit, source, hold, place(target, other, end.face));
        Target<R> before = busy;
        busy = target;
        try {
            finishSamples(level, target);
            if (other != null) finishSamples(level, other);
            // Without hold time nothing is ever on its way, but others may still wait because of it.
            if (!target.isIdle() || target.isWaiting(now)) compare(level, target, target.sideOf(end.face), offered, filter);
            List<Flow<R>> place = place(target, other, end.face);
            Object2LongMap<R> accepted = accept(level, end.face, target, offered, filter, limit, source, hold, place);
            if (total(accepted) < Math.min(limit, total(offered))) sample(level, end.face, target, other, hold);
            if (!isAlone(source, place)) takeTurns(level, end, target, other, offered, filter, limit, source, accepted, place);
            return accepted;
        } finally {
            busy = before;
        }
    }

    /** Everything that fills the same place. */
    private List<Flow<R>> place(Target<R> target, @Nullable Target<R> other, Face face) {
        List<Flow<R>> place = target.place(face);
        if (other == null) return place;
        place = new ArrayList<>(place);
        other.addFlows(place);
        return place;
    }

    /** Whether no other source fills this place. One that comes in through two sides does not compete with itself. */
    private static <R> boolean isAlone(Face source, List<Flow<R>> place) {
        for (Flow<R> flow : place) if (!flow.source.equals(source)) return false;
        return true;
    }

    /**
     * While others wait for their turn and fall behind, a source may only have its part of a place: of the room now, and of what is taken out until
     * its goods arrive. The line with the longest way would otherwise claim every place before it is free, and the others would get none. Returns
     * how much more it may send, for everything that somebody waits with.
     */
    private Object2LongMap<R> shares(ServerLevel level, Face face, Target<R> target, Object2LongMap<R> offered, long limit, Face source, int hold, List<Flow<R>> place) {
        Target<R> other = partner(level, face);
        if (place.size() < 2 || !target.isWaiting(now) && (other == null || !other.isWaiting(now))) return Object2LongMaps.emptyMap();
        Object2LongMap<R> shares = null;
        List<Flow<R>> waiting = new ArrayList<>();
        for (Flow<R> flow : place) if (flow.source.equals(source)) flow.shortenRest(hold);
        boolean rests = isResting(place, source);
        for (Object2LongMap.Entry<R> entry : offered.object2LongEntrySet()) {
            R resource = entry.getKey();
            waiting.clear();
            if (rests && isWanted(level, place, source, resource)) {
                if (shares == null) shares = new Object2LongLinkedOpenHashMap<>();
                shares.put(resource, 0L);
                continue;
            }
            double sent = 0;
            for (Flow<R> flow : place) if (flow.source.equals(source)) sent += flow.lately(resource, now);
            if (sent <= 0) continue;
            for (Flow<R> flow : place) if (!flow.source.equals(source) && flow.isBehind(resource, sent, now) && wants(level, place, flow, resource)) waiting.add(flow);
            if (waiting.isEmpty()) continue;
            // With a short way, only what arrived before shows how much of the place is used.
            double past = Math.max(0, 1 - hold / (double) Flow.RECENT);
            // Those that do not wait leave the part together.
            double used = 0, recent = 0, lately = 0;
            for (Flow<R> flow : place) {
                Flow.Part part = flow.find(resource);
                if (part == null) continue;
                recent += part.recent(now);
                lately += part.lately(now);
                if (!waiting.contains(flow)) used += part.coming + part.recent(now) * past;
            }
            Target.Space<R> space = target.space(face);
            // Only what it surely loses. The rest would take the part away again that is left for the others.
            double rate = Math.max(space == null ? 0 : space.rate(), other == null ? 0 : other.rate()) / Target.Space.GROWTH;
            // Not measured yet. What came lately must have left as well.
            if (rate <= 0) rate = lately / Flow.LATELY;
            // More room than this would not change the result.
            double enough = (Math.min(limit, entry.getLongValue()) + used + 1) * (waiting.size() + 1);
            double all = room(level, face, resource, enough < MEASURE ? (long) enough + 1 : MEASURE) + recent * past + rate * hold;
            double share = all / (waiting.size() + 1);
            double rest = all;
            for (Flow<R> flow : waiting) rest -= Math.min(share, flow.find(resource).needs(Math.max(hold, Flow.RECENT)));
            if (shares == null) shares = new Object2LongLinkedOpenHashMap<>();
            // Rounded down, or this one would get every single place that becomes free.
            shares.put(resource, Math.max(0, (long) (rest - used)));
        }
        return shares == null ? Object2LongMaps.emptyMap() : shares;
    }

    /** Whether a source waits for a place with this and could use a part of it. */
    private boolean wants(ServerLevel level, List<Flow<R>> place, Flow<R> flow, R resource) {
        Flow.Part part = flow.find(resource);
        return part != null && part.isWaiting(now) && !isResting(place, flow.source) && !isTooSmall(level, flow, part, resource);
    }

    /** Whether any other source does. */
    private boolean isWanted(ServerLevel level, List<Flow<R>> place, Face source, R resource) {
        for (Flow<R> flow : place) if (!flow.source.equals(source) && wants(level, place, flow, resource)) return true;
        return false;
    }

    /** Whether a target that has room takes nothing of what a source waits with, because it only takes larger steps. */
    private boolean isTooSmall(ServerLevel level, Flow<R> flow, Flow.Part part, R resource) {
        boolean known = part.wasTooSmall(now);
        if (known ? !part.hasGrown() : !part.isUnchecked(now)) return known;
        if (room(level, flow.target, resource, part.wanted()) > 0) {
            part.fits(now);
            return false;
        }
        // If the target is full, this says nothing new.
        if (known || room(level, flow.target, resource) <= 0) return known;
        part.tooSmall(now);
        return true;
    }

    /** Whether a source leaves a place alone for now, on every side that it fills it from. */
    private boolean isResting(List<Flow<R>> place, Face source) {
        for (Flow<R> flow : place) if (flow.isResting(now) && flow.source.equals(source)) return true;
        return false;
    }

    /** A line that kept a whole place empty until its goods arrived must not do so all the time. */
    private void rest(ServerLevel level, Target<R> target, @Nullable Target<R> other, Cargo<R> cargo, Flow<R> own) {
        // It was loaded with the world, so nobody knows what happened meanwhile.
        if (cargo.way <= 0) return;
        List<Flow<R>> place = place(target, other, cargo.target);
        for (Flow<R> flow : place) {
            Flow.Part part = flow.find(cargo.resource);
            if (part != null && (part.arrivedSince(cargo.sent) || part.coming > 0 && !flow.source.equals(own.source))) return;
        }
        if (isWanted(level, place, own.source, cargo.resource) && room(level, cargo.target, cargo.resource, 1) <= 0) own.rest(cargo.way, now);
    }

    /** Remembers what a source could not send although others do, so that they leave it a part. */
    private void takeTurns(ServerLevel level, RouteNode end, Target<R> target, @Nullable Target<R> other, Object2LongMap<R> offered, @Nullable BusFilter filter, long limit, Face source, Object2LongMap<R> accepted, List<Flow<R>> place) {
        if (makesRoom(level, end.face)) return;
        Flow<R> own = target.flow(end.face, source);
        boolean done = total(accepted) >= limit;
        // A pipe may ask for more than the line can carry.
        long most = Math.min(limit, kind.amount(end.tier));
        int interval = kind.interval(end.tier);
        R refused = null;
        for (Object2LongMap.Entry<R> entry : offered.object2LongEntrySet()) {
            R resource = entry.getKey();
            if (filter != null && !kind.matches(filter, resource)) continue;
            long taken = accepted.getLong(resource);
            Flow.Part part = own == null ? null : own.find(resource);
            if (asking) {
                // This is only the question of a pipe, which may bring less or nothing.
                if (Flow.isPaused(place, source, now)) continue;
                if (taken > 0 && part != null) own.pause(place, now);
                if (taken > 0) continue;
            } else if (done || taken >= entry.getLongValue()) {
                if (part != null) part.served();
                continue;
            }
            Flow<R> sending = sending(target, other, end.face, resource, source, place);
            if (sending == null || taken == 0 && !takes(level, target.sideOf(end.face), resource, entry.getLongValue(), source, place)) continue;
            if (own == null) own = target.flowOf(end.face, source);
            long until = now + Math.max(Math.min(LOOK_AGAIN, Math.max(Settings.IDLE_DELAY.asInt(), Settings.CABLE_IDLE_DELAY.asInt())), interval) + WAIT_LONGER;
            // If the source has less than the line can carry, that is all it needs.
            own.waits(resource, now, until, Math.min(most, entry.getLongValue()), entry.getLongValue() < most ? 0 : most / (double) interval);
            target.waits(until);
            if (taken == 0) refused = resource;
        }
        if (refused == null || !own.isShutOut(now)) return;
        Flow<R> busiest = null;
        double sent = -1;
        for (Flow<R> flow : place) {
            Flow.Part part = flow.source.equals(source) ? null : flow.find(refused);
            if (part == null || !part.isSent(now) || part.lately(now) <= sent) continue;
            busiest = flow;
            sent = part.lately(now);
        }
        if (busiest != null && busiest.target.pos().equals(end.face.pos())) target.follow(target.sideOf(end.face), target.sideOf(busiest.target), now);
    }

    /** Another source that sends this to the same place, or null. */
    private @Nullable Flow<R> sending(Target<R> target, @Nullable Target<R> other, Face face, R resource, Face source, List<Flow<R>> place) {
        Flow<R> last = target.last(resource), beside = other == null ? null : other.last(resource);
        if (last == null && beside == null) return null;
        if (last != null && isSending(last, resource, source) && target.isSamePlace(face, last.target)) return last;
        if (beside != null && isSending(beside, resource, source)) return beside;
        for (Flow<R> flow : place) if (isSending(flow, resource, source)) return flow;
        return null;
    }

    private boolean isSending(Flow<R> flow, R resource, Face source) {
        if (flow.source.equals(source)) return false;
        Flow.Part part = flow.find(resource);
        return part != null && part.isSent(now);
    }

    /** Whether this side takes something at all that others bring to the same block. A side that takes none must not wait for it. */
    private boolean takes(ServerLevel level, Target.Side<R> side, R resource, long amount, Face source, List<Flow<R>> place) {
        if (side.amounts.containsKey(resource)) return true;
        Boolean known = side.takes(resource, now);
        if (known != null) return known;
        boolean takes = false;
        int again = Target.Side.TAKES_AGAIN;
        Face asked = null;
        for (Flow<R> flow : place) {
            if (flow.target.equals(asked) || !isSending(flow, resource, source)) continue;
            asked = flow.target;
            if (takes = side.isTogether(asked)) break;
            // If that one is full as well, it says nothing.
            if (takes = room(level, asked, resource, amount) <= 0) {
                again = COMPARE_AGAIN;
                break;
            }
        }
        if (!takes) {
            takes = room(level, side.face, resource, amount) > 0;
            if (!takes) again = REFUSED_AGAIN;
        }
        side.takes(resource, takes, now + again);
        return takes;
    }

    private void sample(ServerLevel level, Face face, Target<R> target, @Nullable Target<R> other, int hold) {
        Target.Space<R> space = target.space(face);
        if (space != null && space.sample() != null || other != null && other.isSampling()) return;
        Target.Side<R> side = space == null ? null : space.measurable(face);
        if (side == null && other != null) {
            for (Target.Space<R> beside : other.spaces) if (side == null && (side = beside.measurable(face)) != null) space = beside;
        }
        if (side == null || makesRoom(level, side.face)) return;
        R resource = side.most();
        space.startSample(side, resource, room(level, side.face, resource), now, hold, Math.max(target.lastArrival(), other == null ? 0 : other.lastArrival()));
    }

    /** Finds out whether goods for other sides take room from this one. A furnace has a slot for each, but a chest has the same for all. */
    private void compare(ServerLevel level, Target<R> target, Target.Side<R> asking, Object2LongMap<R> offered, @Nullable BusFilter filter) {
        if (now < asking.compareAt) return;
        List<Target.Side<R>> others = new ArrayList<>();
        for (Target.Space<R> space : target.spaces) {
            for (Target.Side<R> side : space.sides) if (side != asking && !side.isTogether(asking) && side.sending(now) != null) others.add(side);
        }
        if (others.isEmpty()) return;
        asking.compareAt = now + COMPARE_AGAIN;
        R resource = asking.isIdle() ? fitting(level, asking.face, offered, filter) : asking.most();
        if (resource == null) return;
        for (Target.Side<R> side : others) {
            R theirs = side.sending(now);
            long room = room(level, side.face, theirs);
            if (room <= 0) continue;
            try (Transaction transaction = Transaction.openAnywhere()) {
                if (endpoint(level, asking.face).insert(resource, MEASURE, transaction) <= 0) return;
                if (endpoint(level, side.face).insert(theirs, MEASURE, transaction) < room) target.together(asking, side, now);
                else target.apart(asking, side, now);
            }
        }
    }

    private @Nullable R fitting(ServerLevel level, Face face, Object2LongMap<R> offered, @Nullable BusFilter filter) {
        for (R resource : offered.keySet()) {
            if ((filter == null || kind.matches(filter, resource)) && room(level, face, resource) > 0) return resource;
        }
        return null;
    }

    private static <R> long total(Object2LongMap<R> amounts) {
        long total = 0;
        for (long amount : amounts.values()) total += amount;
        return total;
    }

    private void finishSamples(ServerLevel level, Target<R> target) {
        for (Target.Space<R> space : target.spaces) {
            if (space.sample() == null) continue;
            if (makesRoom(level, space.sampleSide().face)) space.cancelSample();
            else if (space.isSampleOver(now) && !target.justFilled(now)) space.finishSample(measured(level, space), now);
        }
    }

    /** The room for what is being measured. */
    private long measured(ServerLevel level, Target.Space<R> space) {
        return room(level, space.sampleSide().face, space.sample());
    }

    /** Puts something into a target. Measurements there have to know how much room that took, also if it is something else or another side. */
    private long filling(ServerLevel level, Face face, R resource, LongSupplier fill) {
        Target<R> target = target(face);
        Target<R> other = partner(level, face);
        Target<R> before = busy;
        busy = target;
        try {
            beforeFilling(level, target);
            if (other != null) beforeFilling(level, other);
            long inserted = fill.getAsLong();
            afterFilling(level, target, face, resource, inserted);
            if (other != null) afterFilling(level, other, face, resource, inserted);
            return inserted;
        } finally {
            busy = before;
        }
    }

    private void beforeFilling(ServerLevel level, Target<R> target) {
        for (Target.Space<R> space : target.spaces) if (space.sample() != null) space.before = measured(level, space);
    }

    private void afterFilling(ServerLevel level, Target<R> target, Face face, R resource, long inserted) {
        Target.Side<R> shared = null;
        for (Target.Space<R> space : target.spaces) {
            if (space.sample() == null) continue;
            long room = measured(level, space);
            Face measured = space.sampleSide().face;
            // Some targets pass on at once what they get, so their room stays the same.
            space.filled(measured.equals(face) && space.sample().equals(resource) ? inserted : space.before - room, room);
            if (room < space.before && measured.pos().equals(face.pos()) && measured.side() != face.side()) shared = space.sampleSide();
        }
        // Some blocks have a storage for each side, so only this shows that they lead to the same place.
        if (shared != null) target.together(target.sideOf(face), shared, now);
    }

    private long fill(ServerLevel level, Cargo<R> cargo) {
        long inserted = filling(level, cargo.target, cargo.resource, () -> endpoint(level, cargo.target).insert(cargo.resource, cargo.amount));
        Target<R> target = target(cargo.target);
        Target<R> other = partner(level, cargo.target);
        target.arrived(now);
        if (other != null) other.arrived(now);
        if (inserted > 0 && cargo.flow != null) {
            rest(level, target, other, cargo, cargo.flow);
            cargo.flow.arrived(cargo.resource, inserted, now);
        }
        if (inserted == cargo.amount) return inserted;
        if (cargo.flow != null) cargo.flow.returned(cargo.resource, cargo.amount - inserted, cargo.sent, now);
        cargo.flow = null;
        Target.Space<R> space = target.space(cargo.target);
        if (space != null) space.overfilled(cargo.sent, now);
        if (other != null) for (Target.Space<R> beside : other.spaces) beside.overfilled(cargo.sent, now);
        return inserted;
    }

    private long room(ServerLevel level, Face face, R resource) {
        return room(level, face, resource, MEASURE);
    }

    private long room(ServerLevel level, Face face, R resource, long most) {
        try (Transaction transaction = Transaction.openAnywhere()) {
            return endpoint(level, face).insert(resource, most, transaction);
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
        Carrier bus = Carrier.at(level, source.bus(), kind.type());
        cargo.sent = now;
        cargo.way = delay;
        enqueue(level, bus, cargo, delay);
        bus.held(kind).add(cargo);
        bus.changed();
    }

    private void enqueue(ServerLevel level, Carrier bus, Cargo<R> cargo, int delay) {
        cargo.due = now + delay;
        cargo.queued = true;
        arrivals.add(new Arrival<>(level, bus, cargo));
        if (cargo.target == null) {
            returned.computeIfAbsent(cargo.source(bus), key -> new ArrayList<>(1)).add(cargo);
            return;
        }
        target(cargo.target).reserve(cargo, cargo.source(bus), now);
        if (carriers.add(bus)) {
            keepLoaded(level, bus.pos());
            keepLoaded(level, cargo.source(bus).pos());
        }
    }

    private void release(Carrier bus, Cargo<R> cargo) {
        if (cargo.target != null) {
            target(cargo.target).release(cargo);
            return;
        }
        returned.computeIfPresent(cargo.source(bus), (face, waiting) -> {
            waiting.remove(cargo);
            return waiting.isEmpty() ? null : waiting;
        });
    }

    private void arrive(Arrival<R> arrival) {
        Cargo<R> cargo = arrival.cargo;
        Carrier bus = arrival.bus;
        // It was sent out again before this try.
        if (!cargo.queued) return;
        BlockPos pos = bus.pos();
        release(bus, cargo);
        if (arrival.level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) == null) {
            enqueue(arrival.level, bus, cargo, LOADING_DELAY);
            return;
        }
        Face source = cargo.source(bus);
        if (cargo.target != null && !reaches(source, cargo.target)) cargo.target = null;
        if (cargo.target != null) {
            ServerLevel level = system.server().getLevel(cargo.target.dimension());
            if (level != null && !BusSystem.loaded(level, cargo.target.pos())) {
                keepLoaded(level, cargo.target, target(cargo.target));
                enqueue(arrival.level, bus, cargo, LOADING_DELAY);
                return;
            }
            long inserted = level == null ? 0 : fill(level, cargo);
            cargo.target = null;
            cargo.amount -= inserted;
            if (inserted > 0) delivered(cargo.path, cargo.resource, inserted, false);
        }
        int delay = cargo.amount > 0 ? settle(arrival, source) : 0;
        if (cargo.amount > 0) {
            enqueue(arrival.level, bus, cargo, delay);
        } else {
            cargo.queued = false;
            bus.held(kind).remove(cargo);
        }
        bus.changed();
    }

    private boolean reaches(Face source, Face target) {
        boolean reaches = system.router().reaches(source, target, kind.type());
        if (!sources.containsKey(source)) system.router().remove(source, kind.type());
        return reaches;
    }

    private int settle(Arrival<R> arrival, Face source) {
        Cargo<R> cargo = arrival.cargo;
        if (BusSystem.loaded(arrival.level, source.pos())) {
            cargo.amount -= endpoint(arrival.level, source).insert(cargo.resource, cargo.amount);
        }
        Source origin = sources.get(source);
        if (cargo.amount > 0 && origin != null) {
            RouteNode route = system.router().route(source, kind.type());
            Result result = Result.MOVED;
            while (cargo.amount > 0 && result == Result.MOVED) {
                Dispatch dispatch = new Dispatch(origin, null, single(cargo), null, cargo.amount);
                result = walk(route, dispatch);
                cargo.amount -= dispatch.moved;
                if (kind.instant() && cargo.amount > 0) {
                    charge(dispatch, system.router().reached(source, kind.type()));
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

    /** Counts what moved for all networks and controllers on the way. The first network has no input if its batteries gave it, and the last no output if its batteries took it. */
    private void record(RouteNode.Path path, long amount, boolean fromBatteries, boolean toBatteries) {
        List<UUID> passed = path.networks();
        for (int i = 0; i < passed.size(); i++) {
            if (networks.network(passed.get(i)) == null) continue;
            if (i > 0 || !fromBatteries) history.recordInput(passed.get(i), amount);
            if (i < passed.size() - 1 || !toBatteries) history.recordOutput(passed.get(i), amount);
        }
        for (RouteNode.Hop hop : path.controllers()) {
            if (hop.network() != null && networks.network(hop.network()) != null) history.record(hop.network(), new Port(hop.controller(), kind.type()), amount);
        }
    }

    private void delivered(RouteNode.Path path, R resource, long amount, boolean fromBatteries) {
        record(path, amount, fromBatteries, false);
        for (RouteNode.Hop hop : path.controllers()) {
            GlobalPos controller = hop.controller();
            ServerLevel level = system.server().getLevel(controller.dimension());
            if (level != null && BusSystem.loaded(level, controller.pos())) kind.passed(level, controller.pos(), resource);
        }
    }

    private Endpoint<R> endpoint(ServerLevel level, Face face) {
        return endpoints.computeIfAbsent(face, key -> new Endpoint<>(kind.endpoint(level, key.pos(), key.side()).source(), () -> outlet(level, key)));
    }

    private Target<R> target(Face face) {
        return targets.computeIfAbsent(face.dimension(), key -> new Long2ObjectOpenHashMap<>()).computeIfAbsent(face.pos().asLong(), key -> new Target<>(lines));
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

    private record Arrival<R>(ServerLevel level, Carrier bus, Cargo<R> cargo) {
    }

    /**
     * What came back to a side, and then what its source has. It takes no part in transactions, so nothing leaves the bus while the engine only
     * tries something out.
     */
    private final class Returned implements Storage.Immediate<R> {
        private final Carrier bus;
        private final Face face;
        private final List<Cargo<R>> waiting;
        private final @Nullable Storage<R> source;

        private Returned(Carrier bus, Face face, List<Cargo<R>> waiting, @Nullable Storage<R> source) {
            this.bus = bus;
            this.face = face;
            this.waiting = waiting;
            this.source = source;
        }

        @Override
        public Iterable<? extends View<R>> views() {
            Iterable<View<R>> first = Iterables.transform(waiting, Waiting::new);
            return source == null || !source.supportsExtraction() ? first : Iterables.concat(first, source.views());
        }

        @Override
        public long insert(R resource, long maxAmount, Transaction transaction) {
            return source == null ? 0 : source.insert(resource, maxAmount, transaction);
        }

        @Override
        public long extract(R resource, long maxAmount, Transaction transaction) {
            long amount = 0;
            for (Cargo<R> cargo : waiting) if (cargo.resource.equals(resource)) amount += cargo.amount;
            return amount >= maxAmount || source == null ? Math.min(amount, maxAmount) : amount + source.extract(resource, maxAmount - amount, transaction);
        }

        @Override
        public long insertNow(R resource, long maxAmount) {
            return source == null ? 0 : Moves.insert(source, resource, maxAmount);
        }

        @Override
        public long extractNow(R resource, long maxAmount) {
            long taken = 0;
            for (Iterator<Cargo<R>> iterator = waiting.iterator(); iterator.hasNext() && taken < maxAmount; ) {
                Cargo<R> cargo = iterator.next();
                if (!cargo.resource.equals(resource)) continue;
                long amount = Math.min(cargo.amount, maxAmount - taken);
                taken += amount;
                cargo.amount -= amount;
                if (cargo.amount > 0) break;
                iterator.remove();
                cargo.queued = false;
                bus.held(kind).remove(cargo);
            }
            if (waiting.isEmpty()) returned.remove(face, waiting);
            if (taken > 0) bus.changed();
            return taken < maxAmount && source != null ? taken + Moves.extract(source, resource, maxAmount - taken) : taken;
        }
    }

    private record Waiting<R>(Cargo<R> cargo) implements Storage.View<R> {
        @Override
        public R getResource() {
            return cargo.resource;
        }

        @Override
        public long extract(R resource, long maxAmount, Transaction transaction) {
            return cargo.resource.equals(resource) ? Math.min(cargo.amount, maxAmount) : 0;
        }
    }

    private final class Dispatch {
        private final @Nullable Source origin;
        private final @Nullable BlockPos partner;
        private final Object2LongMap<R> offered;
        private final @Nullable Endpoint<R> endpoint;
        /** Set if batteries are the source. */
        private @Nullable BatteryIndex.Pool pool;
        private @Nullable BusTier tier;
        private Result result = Result.REJECTED;
        private long remaining;
        private long moved;
        /** When to look again at the latest, because a measurement at a full target ends then. */
        private long again = Long.MAX_VALUE;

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
