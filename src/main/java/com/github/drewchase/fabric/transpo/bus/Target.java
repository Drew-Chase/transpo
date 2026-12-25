package com.github.drewchase.fabric.transpo.bus;

import it.unimi.dsi.fastutil.longs.Long2LongAVLTreeMap;
import it.unimi.dsi.fastutil.longs.Long2LongMap;
import it.unimi.dsi.fastutil.objects.Object2LongMap;
import it.unimi.dsi.fastutil.objects.Object2LongLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2LongOpenHashMap;
import net.minecraft.core.Direction;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** A block that lines bring something to. It keeps room for what is on its way, and knows how fast something else empties it. */
final class Target<R> {
    private static final int MAX_BACKOFF = 1200;

    final List<Space<R>> spaces = new ArrayList<>(1);
    long retryAt;
    long loadBy;
    long ticketAt;
    private int failures;
    private long arrivedAt;
    /** What each source sends altogether, shared by all targets. */
    private final Map<Face, Flow.Window> lines;
    /** Who sent something here last, so that nobody has to look through all flows for it. */
    private final Map<R, Flow<R>> last = new HashMap<>();
    /** Until when anyone waits here. */
    private long waitsUntil;

    Target(Map<Face, Flow.Window> lines) {
        this.lines = lines;
    }

    void reserve(Cargo<R> cargo, Face source, long now) {
        Side<R> side = sideOf(cargo.target);
        side.amounts.addTo(cargo.resource, cargo.amount);
        side.arrivals.addTo(cargo.due, cargo.amount);
        if (cargo.flow != null && cargo.flow == side.flows.get(source)) {
            cargo.flow.resumed(cargo.resource, cargo.amount);
            return;
        }
        cargo.flow = sent(cargo.target, source, cargo.resource, cargo.amount, now);
    }

    void release(Cargo<R> cargo) {
        if (cargo.flow != null) cargo.flow.released(cargo.resource, cargo.amount);
        Side<R> side = side(cargo.target);
        if (side == null) return;
        if (side.amounts.addTo(cargo.resource, -cargo.amount) <= cargo.amount) side.amounts.removeLong(cargo.resource);
        if (side.arrivals.addTo(cargo.due, -cargo.amount) <= cargo.amount) side.arrivals.remove(cargo.due);
    }

    @Nullable Side<R> side(Face face) {
        for (Space<R> space : spaces) for (Side<R> side : space.sides) if (side.face.side() == face.side()) return side;
        return null;
    }

    /** Sides share their space until it is known that they do not. */
    Side<R> sideOf(Face face) {
        Side<R> side = side(face);
        if (side != null) return side;
        if (spaces.isEmpty()) spaces.add(new Space<>());
        side = new Side<>(face, spaces.get(0));
        side.space.sides.add(side);
        return side;
    }

    /** The space that a side leads to, or null if nothing ever went to this block. */
    @Nullable Space<R> space(Face face) {
        Side<R> side = side(face);
        return side != null ? side.space : spaces.isEmpty() ? null : spaces.get(0);
    }

    /** Goods for one of these sides take no room from the other. */
    void apart(Side<R> side, Side<R> other, long now) {
        if (side.space != other.space) return;
        // It may still share with the rest.
        for (Side<R> beside : side.space.sides) if (side.together.contains(beside.face.side())) return;
        move(side, new Space<>(), now);
    }

    /** Goods for one of these sides take room from the other. A block does not change that, so it is never asked again. */
    void together(Side<R> side, Side<R> other, long now) {
        side.together.add(other.face.side());
        other.together.add(side.face.side());
        // They were compared while one of them was full.
        side.taking.clear();
        other.taking.clear();
        forgetPlaces();
        if (side.space != other.space) move(side, other.space, now);
    }

    /** Remembers that a source sends something to one side. */
    Flow<R> sent(Face face, Face source, R resource, long amount, long now) {
        Flow<R> flow = flowOf(face, source);
        flow.sent(resource, amount, now);
        sideOf(face).takes(resource, true, now + Side.TAKES_AGAIN);
        last.put(resource, flow);
        return flow;
    }

    Flow<R> flowOf(Face face, Face source) {
        Side<R> side = sideOf(face);
        Flow<R> flow = side.flows.get(source);
        if (flow != null) return flow;
        flow = new Flow<>(source, face, lines.computeIfAbsent(source, key -> Flow.line()));
        side.flows.put(source, flow);
        forgetPlaces();
        return flow;
    }

    /** Everything that is sent to the place that this side leads to, also through other sides. */
    List<Flow<R>> place(Face face) {
        Side<R> own = side(face);
        if (own != null && own.place != null) return own.place;
        Space<R> space = own != null ? own.space : spaces.isEmpty() ? null : spaces.get(0);
        List<Flow<R>> flows = new ArrayList<>();
        for (Space<R> each : spaces) for (Side<R> side : each.sides) if (each == space || side.together.contains(face.side())) flows.addAll(side.flows.values());
        if (own != null) own.place = flows;
        return flows;
    }

    /** Whether something for this side takes room from the other one, as far as that is known. */
    boolean isSamePlace(Face face, Face other) {
        Side<R> side = side(other);
        return side != null && (side.space == space(face) || side.together.contains(face.side()));
    }

    /** Everything that is sent to this block. */
    void addFlows(List<Flow<R>> flows) {
        for (Space<R> space : spaces) for (Side<R> side : space.sides) flows.addAll(side.flows.values());
    }

    private void forgetPlaces() {
        for (Space<R> space : spaces) for (Side<R> side : space.sides) side.place = null;
    }

    @Nullable Flow<R> last(R resource) {
        return last.get(resource);
    }

    void waits(long until) {
        waitsUntil = Math.max(waitsUntil, until);
    }

    boolean isWaiting(long now) {
        return waitsUntil > now;
    }

    /**
     * Counts a side to the space of another one that it shares with. It can be left behind when that one moves on to a third side. Then it takes
     * all that goes to the others for goods that never make room, and may get nothing. Only for that case, because two slots that count as one
     * space also get only as much as one of them.
     */
    void follow(Side<R> side, Side<R> other, long now) {
        if (side.space != other.space && side.isTogether(other)) move(side, other.space, now);
    }

    @Nullable Flow<R> flow(Face face, Face source) {
        Side<R> side = side(face);
        return side == null ? null : side.flows.get(source);
    }

    /** Forgets what is over, and adds those that still send or wait. */
    void tidy(long now, Set<Face> sources) {
        last.entrySet().removeIf(entry -> {
            Flow.Part part = entry.getValue().find(entry.getKey());
            return part == null || !part.isSent(now);
        });
        for (Space<R> space : spaces) for (Side<R> side : space.sides) {
            side.flows.values().removeIf(flow -> flow.tidy(now));
            side.taking.values().removeIf(until -> Math.abs(until) <= now);
            sources.addAll(side.flows.keySet());
        }
        forgetPlaces();
    }

    private void move(Side<R> side, Space<R> to, long now) {
        Space<R> from = side.space;
        from.sides.remove(side);
        if (from.sampleSide == side) from.cancelSample();
        if (from.sides.isEmpty()) spaces.remove(from);
        if (to.sides.isEmpty()) {
            spaces.add(to);
            to.distrusted = now;
        }
        to.sides.add(side);
        side.space = to;
        forgetPlaces();
    }

    /** Whether nothing is on its way here. */
    boolean isIdle() {
        for (Space<R> space : spaces) if (!space.isIdle()) return false;
        return true;
    }

    boolean forgettable(long now) {
        if (!isIdle() || now <= retryAt + MAX_BACKOFF) return false;
        // Fast lines never have anything on their way, but others may still wait because of them.
        for (Space<R> space : spaces) for (Side<R> side : space.sides) if (!side.flows.isEmpty()) return false;
        return true;
    }

    void fail(long now) {
        if (now < retryAt) return;
        retryAt = now + Math.min(MAX_BACKOFF, 20L << Math.min(failures++, 6));
    }

    void succeeded() {
        failures = 0;
        retryAt = 0;
    }

    void arrived(long now) {
        arrivedAt = now;
    }

    /** Whether the last of it only came now, so nothing had the time to empty the target. */
    boolean justFilled(long now) {
        return arrivedAt == now && isIdle();
    }

    /** What the fastest of its spaces probably loses per tick. */
    double rate() {
        double rate = 0;
        for (Space<R> space : spaces) rate = Math.max(rate, space.rate());
        return rate;
    }

    /** When it is worth to look again, because a measurement is over by then. */
    long sampleOver(long now) {
        long over = Long.MAX_VALUE;
        for (Space<R> space : spaces) if (space.sample != null) over = Math.min(over, Math.max(now + 1, space.sampleEnd));
        return over;
    }

    boolean isSampling() {
        for (Space<R> space : spaces) if (space.sample != null) return true;
        return false;
    }

    long lastArrival() {
        long last = 0;
        for (Space<R> space : spaces) last = Math.max(last, space.lastArrival());
        return last;
    }

    /** What is on its way to one side of the block. */
    static final class Side<R> {
        /** For how long to count on it that a side takes something. */
        static final int TAKES_AGAIN = 200;

        final Face face;
        final Object2LongLinkedOpenHashMap<R> amounts = new Object2LongLinkedOpenHashMap<>();
        /** How much of it arrives when. */
        private final Long2LongAVLTreeMap arrivals = new Long2LongAVLTreeMap();
        private final Set<Direction> together = EnumSet.noneOf(Direction.class);
        /** What each source sends here. */
        private final Map<Face, Flow<R>> flows = new LinkedHashMap<>(2);
        /** Everything that fills the same place, or null if that has to be collected again. */
        private @Nullable List<Flow<R>> place;
        /** What the block takes from this side, or what it does not although it does from another. The tick until which that counts, negative if it does not. */
        private final Object2LongOpenHashMap<R> taking = new Object2LongOpenHashMap<>();
        private Space<R> space;
        /** When to find out again which other sides share its space. */
        long compareAt;

        private Side(Face face, Space<R> space) {
            this.face = face;
            this.space = space;
        }

        boolean isIdle() {
            return amounts.isEmpty();
        }

        /** Whether the block takes this from here, as far as that is known. */
        @Nullable Boolean takes(R resource, long now) {
            long until = taking.getLong(resource);
            return Math.abs(until) <= now ? null : until > 0;
        }

        void takes(R resource, boolean takes, long until) {
            taking.put(resource, takes ? until : -until);
        }

        boolean isTogether(Side<R> other) {
            return together.contains(other.face.side());
        }

        /** Whether it is this side, or one of the same block that takes the same room. */
        boolean isTogether(Face other) {
            return other.equals(face) || other.pos().equals(face.pos()) && together.contains(other.side());
        }

        /** What goes to this side, or did not long ago, or null. */
        @Nullable R sending(long now) {
            if (!isIdle()) return most();
            for (Flow<R> flow : flows.values()) {
                R resource = flow.sending(now);
                if (resource != null) return resource;
            }
            return null;
        }

        /** What most of the goods on their way are, or null if there are none. */
        @Nullable R most() {
            R most = null;
            for (Object2LongMap.Entry<R> entry : amounts.object2LongEntrySet()) {
                if (most == null || entry.getLongValue() > amounts.getLong(most)) most = entry.getKey();
            }
            return most;
        }

        /** How much is on its way from sources that never find room anymore. */
        long unsure(R resource, long now) {
            long amount = 0;
            for (Flow<R> flow : flows.values()) {
                Flow.Part part = flow.find(resource);
                if (part != null && part.isFailing(now)) amount += part.coming;
            }
            return amount;
        }

        private long total() {
            long total = 0;
            for (long amount : amounts.values()) total += amount;
            return total;
        }
    }

    /** Room that one or more sides fill, such as a slot of a machine or a whole chest, and how fast something else empties it. */
    static final class Space<R> {
        /** Many targets are emptied in steps, about which a shorter measurement says nothing. */
        private static final int MIN_SAMPLE = 20;
        private static final double TRUST_STEP = 1 / 32.0;
        /** How much more than what it was seen to take it gets, if there was always room for more. */
        static final double GROWTH = 1.25;

        final List<Side<R>> sides = new ArrayList<>(1);
        /** What it loses per tick as far as it was measured, and how much of that to count on. */
        private double rate;
        private double trust = 1;
        private long distrusted;
        /** What is being measured, or null. */
        private @Nullable R sample;
        private @Nullable Side<R> sampleSide;
        private long sampleStart;
        private long sampleEnd;
        /** The room when the measurement began, what arrivals took of it since, and the least that was left. */
        private long room;
        private long filled;
        private long least;
        /** The room right before something arrives. */
        long before;

        boolean isIdle() {
            for (Side<R> side : sides) if (!side.isIdle()) return false;
            return true;
        }

        double rate() {
            return rate * trust;
        }

        @Nullable R sample() {
            return sample;
        }

        @Nullable Side<R> sampleSide() {
            return sampleSide;
        }

        boolean isSampleOver(long now) {
            return sample != null && now >= sampleEnd;
        }

        private long lastArrival() {
            long last = 0;
            for (Side<R> side : sides) if (!side.arrivals.isEmpty()) last = Math.max(last, side.arrivals.lastLongKey());
            return last;
        }

        /** What to measure: most of what goes to this side, or to the fullest one if nothing does. Null if nothing is on its way. */
        @Nullable Side<R> measurable(Face face) {
            Side<R> most = null;
            for (Side<R> side : sides) {
                if (side.isIdle()) continue;
                if (side.face.equals(face)) return side;
                if (most == null || side.total() > most.total()) most = side;
            }
            return most;
        }

        /**
         * Lasts until everything that is on its way now has arrived, and one tick more, or the last of it would seem to stay. A shorter time
         * would say nothing about the time that it is used for.
         */
        void startSample(Side<R> side, R resource, long room, long now, int hold, long lastArrival) {
            this.sampleSide = side;
            this.sample = resource;
            this.room = room;
            this.sampleStart = now;
            this.sampleEnd = Math.max(now + Math.max(hold, MIN_SAMPLE), lastArrival) + 1;
            this.filled = 0;
            this.least = Long.MAX_VALUE;
        }

        void finishSample(long room, long now) {
            double taken = Math.max(0, filled - (this.room - room)) / (double) Math.max(1, now - sampleStart);
            // If it never was full, this only says how much came, and not how much it could take.
            boolean hadRoom = room >= this.room || least > 0;
            rate = hadRoom && taken > 0 ? Math.max(rate, taken * GROWTH) : taken;
            trust = Math.min(1, trust + TRUST_STEP);
            cancelSample();
        }

        void cancelSample() {
            sample = null;
            sampleSide = null;
        }

        /** Something arrived and took this much of the measured room, of which the rest is left. */
        void filled(long amount, long room) {
            filled += amount;
            least = Math.min(least, room);
        }

        /** Not everything that arrived found a place. */
        void overfilled(long sent, long now) {
            // It left before the last time this happened, so it says nothing new.
            if (sent <= distrusted) return;
            distrusted = now;
            // It is emptied more slowly, or not evenly. Without this, some of the goods would turn back again and again.
            trust /= 2;
        }

        /**
         * How much of what is on its way needs no room now, because the space will have lost enough when it arrives. An empty space loses
         * nothing, so up to the arrival of the new goods this follows what will lie there. After that, the new goods can be what it loses.
         *
         * @param other the other half of a double chest, which shares the room
         * @param rate  what they lose per tick
         * @param hold  how long the new goods take
         */
        long credit(@Nullable Target<R> other, double rate, long now, int hold) {
            if (rate <= 0) return 0;
            Arrivals arrivals = new Arrivals();
            for (Side<R> side : sides) arrivals.add(side.arrivals);
            if (other != null) for (Space<R> space : other.spaces) for (Side<R> side : space.sides) arrivals.add(side.arrivals);
            long arrival = now + hold;
            long time = now;
            long sum = 0;
            double lying = 0;
            double most = 0;
            for (Long2LongMap.Entry entry = arrivals.next(); entry != null; entry = arrivals.next()) {
                long due = Math.max(now, entry.getLongKey());
                if (due > arrival && time <= arrival) {
                    lying = Math.max(0, lying - rate * (arrival - time));
                    time = arrival;
                    most = lying;
                }
                lying -= rate * (due - time);
                if (due <= arrival) lying = Math.max(0, lying);
                lying += entry.getLongValue();
                time = due;
                sum += entry.getLongValue();
                if (due > arrival) most = Math.max(most, lying);
            }
            if (time <= arrival) most = Math.max(0, lying - rate * (arrival - time));
            return Math.max(0, Math.round(sum - most));
        }
    }

    /** Goes through what arrives on several sides in the order of time. */
    private static final class Arrivals {
        private final List<Iterator<Long2LongMap.Entry>> sides = new ArrayList<>(2);
        private final List<Long2LongMap.Entry> heads = new ArrayList<>(2);

        void add(Long2LongAVLTreeMap arrivals) {
            if (arrivals.isEmpty()) return;
            Iterator<Long2LongMap.Entry> side = arrivals.long2LongEntrySet().iterator();
            sides.add(side);
            heads.add(side.next());
        }

        @Nullable Long2LongMap.Entry next() {
            int first = -1;
            for (int i = 0; i < heads.size(); i++) {
                Long2LongMap.Entry head = heads.get(i);
                if (head != null && (first < 0 || head.getLongKey() < heads.get(first).getLongKey())) first = i;
            }
            if (first < 0) return null;
            return heads.set(first, sides.get(first).hasNext() ? sides.get(first).next() : null);
        }
    }
}
