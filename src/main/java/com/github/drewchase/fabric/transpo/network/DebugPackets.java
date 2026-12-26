package com.github.drewchase.fabric.transpo.network;

import net.minecraft.core.BlockPos;

import java.util.List;

public final class DebugPackets {
    private DebugPackets() {
    }

    /** What a debug block does, for the player looking at its screen: energy, items and fluid. */
    public record DebugState(BlockPos pos, List<DebugRow> rows) {
    }

    /** Fluid is in thousandths of a bucket. The resource is a number in its registry, or 0 for anything. */
    public record DebugRow(int mode, long amount, int resource, long rate, long total) {
    }

    public record SetDebugRow(BlockPos pos, int channel, int mode, long amount, int resource) {
    }
}
