package com.github.drewchase.fabric.transpo.transfer;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class NetworkStats {
    private static final int WINDOW_SECONDS = 5;
    private static final int TICKS_PER_SECOND = 20;

    private final Map<UUID, Window> windows = new HashMap<>();

    public void record(UUID network, long amount, int tick) {
        Window window = windows.computeIfAbsent(network, id -> new Window());
        window.advance(tick);
        window.buckets[Math.floorMod(window.second, WINDOW_SECONDS)] += amount;
        window.lastTick = tick;
    }

    public double rate(UUID network, int tick) {
        Window window = windows.get(network);
        if (window == null) return 0;
        window.advance(tick);
        long total = 0;
        for (long bucket : window.buckets) total += bucket;
        total -= window.buckets[window.second % WINDOW_SECONDS];
        return (double) total / (WINDOW_SECONDS - 1);
    }

    public int ticksSinceTransfer(UUID network, int tick) {
        Window window = windows.get(network);
        return window == null ? -1 : tick - window.lastTick;
    }

    public void remove(UUID network) {
        windows.remove(network);
    }

    private static final class Window {
        private final long[] buckets = new long[WINDOW_SECONDS];
        private int second;
        private int lastTick;

        private void advance(int tick) {
            int now = tick / TICKS_PER_SECOND;
            if (now - second >= WINDOW_SECONDS) {
                Arrays.fill(buckets, 0);
            } else {
                for (int s = second + 1; s <= now; s++) buckets[s % WINDOW_SECONDS] = 0;
            }
            second = now;
        }
    }
}
