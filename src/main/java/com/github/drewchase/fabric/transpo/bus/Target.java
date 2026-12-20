package com.github.drewchase.fabric.transpo.bus;

import it.unimi.dsi.fastutil.objects.Object2LongOpenHashMap;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

final class Target<R> {
    private static final int MAX_BACKOFF = 1200;

    final List<Pending<R>> pending = new ArrayList<>(1);
    long retryAt;
    long loadBy;
    long ticketAt;
    long credit;
    private int failures;
    private @Nullable R sample;
    private long sampleEnd;
    private long room;
    private long arrived;

    void reserve(Face face, R resource, long amount) {
        Pending<R> side = side(face);
        if (side == null) {
            side = new Pending<>(face, new Object2LongOpenHashMap<>());
            pending.add(side);
        }
        side.amounts.addTo(resource, amount);
    }

    void release(Face face, R resource, long amount) {
        Pending<R> side = side(face);
        if (side == null) return;
        if (side.amounts.addTo(resource, -amount) <= amount) side.amounts.removeLong(resource);
        if (side.amounts.isEmpty()) pending.remove(side);
    }

    private @Nullable Pending<R> side(Face face) {
        for (Pending<R> side : pending) if (side.face.side() == face.side()) return side;
        return null;
    }

    boolean forgettable(long now) {
        return pending.isEmpty() && now > retryAt + MAX_BACKOFF;
    }

    void fail(long now) {
        if (now < retryAt) return;
        retryAt = now + Math.min(MAX_BACKOFF, 20L << Math.min(failures++, 6));
    }

    void succeeded() {
        failures = 0;
        retryAt = 0;
    }

    boolean sampling() {
        return sample != null;
    }

    @Nullable R finishedSample(long now) {
        return now >= sampleEnd ? sample : null;
    }

    void startSample(R resource, long room, long end) {
        this.sample = resource;
        this.room = room;
        this.sampleEnd = end;
        this.arrived = 0;
    }

    void finishSample(long room) {
        credit = pending.isEmpty() ? 0 : Math.max(0, arrived - (this.room - room));
        sample = null;
    }

    void arrived(R resource, long inserted, boolean complete) {
        if (!complete) {
            credit = 0;
            sample = null;
        } else if (resource.equals(sample)) {
            arrived += inserted;
        }
    }

    record Pending<R>(Face face, Object2LongOpenHashMap<R> amounts) {
    }
}
