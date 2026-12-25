package com.github.drewchase.fabric.transpo.bus;

import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/**
 * What one source sends to one side of a block. If several fill the same place, this is how they take turns: whoever could not send because
 * others were first counts as waiting, and those that got much more meanwhile leave it a part. As long as nobody falls behind like that,
 * nothing of this has an effect.
 */
final class Flow<R> {
    /**
     * For how many ticks something counts after it arrived. A line without hold time never has anything on its way, so without this it would
     * seem to use nothing.
     */
    static final int RECENT = 20;
    /** The ticks over which to compare who sent how much. Long enough for a machine that takes something only now and then. */
    static final int LATELY = 400;
    /** Whoever sent less than this part of what another did, and of what it could carry, has fallen behind. */
    private static final double BEHIND = 1 / 2.0;
    /** How long it has to take part before it can fall behind. One that only just began has naturally sent nothing yet. */
    private static final int NEW = 200;
    /** After how many ticks without sending or waiting it begins anew. */
    private static final int GONE = 100;
    /** For how long others may wait for a place after something arrived there. */
    private static final int REMEMBERED = 1200;
    /** After how many ticks without sending anything, or of sending what always comes back, it is shut out. */
    private static final int SHUT_OUT = 200;
    /** How many times as long as its way a line leaves a place alone that it kept empty until its goods arrived. */
    private static final int REST = 5;
    /** For how long an offer that is too small for the target does not count, unless it gets larger, and when to find out again. */
    private static final int TOO_SMALL = 1200;
    private static final int CHECK_AGAIN = 40;
    private static final int FIRST_PAUSE = 100;
    private static final int LONGEST_PAUSE = 1200;

    final Face source;
    /** The side of the block that it goes to. */
    final Face target;
    /** All that the source sends, also to other blocks, because one that is busy there has not fallen behind here. */
    private final Window line;
    private final Map<R, Part> parts = new HashMap<>();
    private long activeSince;
    private long activeAt = Long.MIN_VALUE / 2;
    /** Until when it waits for anything at all, and since when it does so without sending anything, or -1. */
    private long waitsUntil;
    private long waitsSince = -1;
    private long sentAt = Long.MIN_VALUE / 2;
    /** Since when and for how long the questions of a pipe do not count, unless it brings something. */
    private long pausedAt = Long.MIN_VALUE / 2;
    private int pause;
    /** Since when and until when it leaves the place alone. */
    private long restsFrom;
    private long restsUntil;

    Flow(Face source, Face target, Window line) {
        this.source = source;
        this.target = target;
        this.line = line;
    }

    static Window line() {
        return new Window(LATELY);
    }

    /** It is on its way now. */
    void sent(R resource, long amount, long now) {
        Part part = part(resource);
        part.coming += amount;
        part.lately.add(amount, now);
        line.add(amount, now);
        active(now);
        waitsSince = -1;
        sentAt = now;
    }

    /** It is not on its way anymore. */
    void released(R resource, long amount) {
        Part part = parts.get(resource);
        if (part != null) part.coming -= amount;
    }

    void arrived(R resource, long amount, long now) {
        Part part = part(resource);
        part.recent.add(amount, now);
        part.arrivedAt = now;
        part.failsSince = -1;
    }

    /** It was only stopped, such as to wait for a chunk, and is on its way again. */
    void resumed(R resource, long amount) {
        part(resource).coming += amount;
    }

    /** It found no room, so it does not count as sent. */
    void returned(R resource, long amount, long sent, long now) {
        Part part = part(resource);
        part.lately.remove(amount, sent, now);
        if (part.failsSince < 0) part.failsSince = now;
        line.remove(amount, sent, now);
    }

    /** How much it sent of this lately. Never more than of everything, although that counts from another tick on, or two could be behind each other. */
    double lately(R resource, long now) {
        Part part = parts.get(resource);
        return part == null ? 0 : Math.min(part.lately.sum(now), line.sum(now));
    }

    /** Something that it sent not long ago, or null. */
    @Nullable R sending(long now) {
        for (Map.Entry<R, Part> entry : parts.entrySet()) if (entry.getValue().isSent(now)) return entry.getKey();
        return null;
    }

    /** What it does with one resource, or null if nothing. */
    @Nullable Part find(R resource) {
        return parts.get(resource);
    }

    /**
     * It could not send all it wanted.
     *
     * @param amount  what it wanted to send at once
     * @param perTick how much more it could send if there was always room, or 0 if its source has no more
     */
    void waits(R resource, long now, long until, long amount, double perTick) {
        active(now);
        if (waitsSince < 0 || waitsUntil <= now) waitsSince = now;
        waitsUntil = until;
        Part part = part(resource);
        part.waitsUntil = until;
        part.wanted = amount;
        part.perTick = perTick;
    }

    /** Whether it waits to send this, although it sent much less than another that sends the same. */
    boolean isBehind(R resource, double other, long now) {
        if (waitsUntil <= now || now - activeSince < NEW) return false;
        Part part = parts.get(resource);
        if (part == null || !part.isWaiting(now)) return false;
        return line.sum(now) < BEHIND * (part.perTick > 0 ? Math.min(other, part.perTick * LATELY) : other);
    }

    boolean isWaiting(long now) {
        return waitsUntil > now;
    }

    /**
     * While its goods were on their way, nothing else could go to the place. Doing that all the time would keep the place empty. It rests with
     * all it has, because two that only rest with one thing each could go on waiting for each other.
     */
    void rest(int way, long now) {
        restsFrom = now;
        restsUntil = now + (long) way * REST;
    }

    /** Its line may have been upgraded or built anew since. */
    void shortenRest(int way) {
        restsUntil = Math.min(restsUntil, restsFrom + (long) way * REST);
    }

    boolean isResting(long now) {
        return restsUntil > now;
    }

    /**
     * A pipe that asked has its turn now. Some only ask, so its next questions do not count until it brings something, or for a while. That gets
     * longer each time. Which side of the place got the questions and the goods makes no difference.
     */
    void pause(Iterable<Flow<R>> place, long now) {
        long sent = lastSent(place, source);
        int before = 0;
        for (Flow<R> flow : place) if (flow.source.equals(source) && flow.pausedAt >= sent) before = Math.max(before, flow.pause);
        pausedAt = now;
        pause = before == 0 ? FIRST_PAUSE : Math.min(LONGEST_PAUSE, before * 2);
    }

    private boolean isPaused(long now) {
        return now - pausedAt < pause;
    }

    /** Whether a pipe had its turn at this place, and brought nothing since. */
    static <R> boolean isPaused(Iterable<Flow<R>> place, Face source, long now) {
        long sent = lastSent(place, source);
        // What it asked in the same tick came after the goods, because the engine moves them at the end of a tick.
        for (Flow<R> flow : place) if (flow.isPaused(now) && flow.pausedAt >= sent && flow.source.equals(source)) return true;
        return false;
    }

    private static <R> long lastSent(Iterable<Flow<R>> place, Face source) {
        long sent = Long.MIN_VALUE;
        for (Flow<R> flow : place) if (flow.source.equals(source)) sent = Math.max(sent, flow.sentAt);
        return sent;
    }

    /** Whether it has been waiting for long and never got a turn. */
    boolean isShutOut(long now) {
        return waitsUntil > now && waitsSince >= 0 && now - waitsSince >= SHUT_OUT;
    }

    private void active(long now) {
        if (now - Math.max(activeAt, waitsUntil) > GONE) activeSince = now;
        activeAt = now;
    }

    /** Forgets what is over. Returns whether nothing is left. */
    boolean tidy(long now) {
        parts.values().removeIf(part -> !part.isSent(now) && !part.isWaiting(now));
        return parts.isEmpty() && !isPaused(now) && !isResting(now);
    }

    private Part part(R resource) {
        return parts.computeIfAbsent(resource, key -> new Part());
    }

    static final class Part {
        /** How much is on its way. */
        long coming;
        /** Since when all of it came back, because there was no room when it arrived, or -1. */
        private long failsSince = -1;
        private final Window recent = new Window(RECENT);
        private final Window lately = new Window(LATELY);
        private long arrivedAt = Long.MIN_VALUE / 2;
        private long waitsUntil;
        private long wanted;
        private double perTick;
        private long checkAt;
        private long tooSmall;
        private long tooSmallUntil;

        /** How much arrived in the last {@link #RECENT} ticks, about. */
        double recent(long now) {
            return recent.sum(now);
        }

        /** How much it sent in the last {@link #LATELY} ticks, about. */
        double lately(long now) {
            return lately.sum(now);
        }

        /** Whether nothing of it has found room for a while. */
        boolean isFailing(long now) {
            return failsSince >= 0 && now - failsSince >= SHUT_OUT;
        }

        boolean arrivedSince(long tick) {
            return arrivedAt >= tick;
        }

        long wanted() {
            return wanted;
        }

        /** Whether to find out if the target takes so little at all. */
        boolean isUnchecked(long now) {
            return now >= checkAt;
        }

        /** Whether it was too little for the target the last time. It can be more now. */
        boolean wasTooSmall(long now) {
            return tooSmallUntil > now;
        }

        boolean hasGrown() {
            return wanted > tooSmall;
        }

        void tooSmall(long now) {
            tooSmall = wanted;
            tooSmallUntil = now + TOO_SMALL;
        }

        void fits(long now) {
            tooSmallUntil = 0;
            checkAt = now + CHECK_AGAIN;
        }

        /** Whether this is sent here now, or was not long ago. */
        boolean isSent(long now) {
            return coming > 0 || now - arrivedAt < REMEMBERED;
        }

        boolean isWaiting(long now) {
            return waitsUntil > now;
        }

        void served() {
            waitsUntil = 0;
        }

        /** The most that it can use in so many ticks. The others need not leave it more. */
        double needs(int ticks) {
            return wanted + perTick * ticks;
        }
    }

    /** Adds up what came in the last ticks, without remembering each of them. */
    static final class Window {
        private final int length;
        /** What came since this tick, and in the same time before it. */
        private long since;
        private long current;
        private long before;

        private Window(int length) {
            this.length = length;
        }

        private void add(long amount, long now) {
            roll(now);
            current += amount;
        }

        /** Takes back what was added before, unless it does not count anymore. */
        private void remove(long amount, long added, long now) {
            roll(now);
            if (added >= since) current = Math.max(0, current - amount);
            else if (added >= since - length) before = Math.max(0, before - amount);
        }

        private double sum(long now) {
            roll(now);
            return current + before * (1 - (now - since) / (double) length);
        }

        private void roll(long now) {
            if (now - since < length) return;
            boolean next = now - since < 2L * length;
            before = next ? current : 0;
            since = next ? since + length : now;
            current = 0;
        }
    }
}
