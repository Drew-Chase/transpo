package com.github.drewchase.fabric.transpo.network;

import com.github.drewchase.fabric.transpo.persistence.TransferHistory.Range;
import net.minecraft.core.BlockPos;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public final class NodePackets {
    /** The node of a graph that covers the whole network. */
    public static final int WHOLE_NETWORK = 0;

    private NodePackets() {
    }

    public enum NodeKind {
        INPUT, OUTPUT, BATTERY
    }

    /** One block linked to the network, or {@code count} joined batteries. The position is missing when this player may not know it. */
    public record NodeEntry(int id, String name, Optional<BlockPos> pos, String dimension, NodeKind kind, int tier, int count, boolean canRename, boolean here) {
    }

    /** {@code more} is how many nodes the list leaves out. */
    public record NodeList(UUID network, List<NodeEntry> nodes, int more) {
    }

    /** What each node of the last list moves, and what it stores, in the same order. */
    public record NodeValues(UUID network, List<Float> rates, List<Long> stored) {
    }

    /** What a graph is about. Without batteries, the input of a network is always its output. */
    public enum Measure {
        OUTPUT, INPUT, STORED
    }

    /** The values and the peak are amounts. The average is a rate like {@link ControllerPackets.NetworkRate}, but for what is stored an amount as well. */
    public record NodeGraph(UUID network, int node, Measure measure, Range range, List<Float> values, float average, float peak, long total) {
    }

    /** Asks for updates about a network: its nodes too if {@code list} is set. An empty network stops them. */
    public record Watch(Optional<UUID> network, boolean list, int node, Measure measure, Range range) {
    }

    /** An empty name takes the name away. */
    public record RenameNode(UUID network, int node, String name) {
    }
}
