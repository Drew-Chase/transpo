package com.github.drewchase.fabric.transpo.network;

import com.github.drewchase.fabric.transpo.bus.TransferKind;
import com.github.drewchase.fabric.transpo.menu.NetworkControllerMenu;
import com.github.drewchase.fabric.transpo.network.ControllerNetworking.Viewer;
import com.github.drewchase.fabric.transpo.network.NodePackets.NodeEntry;
import com.github.drewchase.fabric.transpo.network.NodePackets.NodeGraph;
import com.github.drewchase.fabric.transpo.network.NodePackets.NodeKind;
import com.github.drewchase.fabric.transpo.network.NodePackets.NodeList;
import com.github.drewchase.fabric.transpo.network.NodePackets.NodeValues;
import com.github.drewchase.fabric.transpo.network.NodePackets.RenameNode;
import com.github.drewchase.fabric.transpo.network.NodePackets.Watch;
import com.github.drewchase.fabric.transpo.persistence.BatteryIndex;
import com.github.drewchase.fabric.transpo.persistence.ControllerIndex;
import com.github.drewchase.fabric.transpo.persistence.ControllerIndex.Port;
import com.github.drewchase.fabric.transpo.persistence.NodeIndex;
import com.github.drewchase.fabric.transpo.persistence.TransferHistory;
import com.github.drewchase.fabric.transpo.persistence.TransferHistory.Graph;
import com.github.drewchase.fabric.transpo.persistence.TransferHistory.Series;
import com.github.drewchase.fabric.transpo.transfer.ControllerLink;
import com.github.drewchase.fabric.transpo.transfer.ControllerMode;
import com.github.drewchase.fabric.transpo.transfer.Network;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** The Nodes and Statistics tabs. Only players who watch a network get its nodes and graphs. */
public final class NodeNetworking {
    private static final int MAX_LISTED = 512;
    private static final Comparator<Node> ORDER = Comparator.comparing(Node::kind)
            .thenComparing(node -> node.name().isEmpty())
            .thenComparing(Node::name, String.CASE_INSENSITIVE_ORDER)
            .thenComparing(node -> node.port().dimension().location())
            .thenComparing(node -> node.port().pos());

    private NodeNetworking() {
    }

    static void register() {
        ControllerNetworking.CHANNEL.registerClientboundDeferred(NodeList.class);
        ControllerNetworking.CHANNEL.registerClientboundDeferred(NodeValues.class);
        ControllerNetworking.CHANNEL.registerClientboundDeferred(NodeGraph.class);
        ControllerNetworking.handle(Watch.class, NodeNetworking::watch);
        ControllerNetworking.handle(RenameNode.class, NodeNetworking::rename);
    }

    private static void watch(Watch packet, Viewer viewer) {
        NetworkControllerMenu menu = viewer.menu();
        menu.watch = packet.network().isPresent() ? packet : null;
        send(viewer, true);
    }

    private static void rename(RenameNode packet, Viewer viewer) {
        Network network = viewer.usable(packet.network());
        if (network == null) return;
        for (Node node : nodes(viewer.player().server, network)) {
            if (node.id() != packet.node() || !canRename(node, network, viewer.player())) continue;
            NodeIndex.get(viewer.player().server).rename(node.port().block(), packet.name());
            ControllerNetworking.sync(viewer.player().server);
            return;
        }
    }

    static void send(Viewer viewer, boolean force) {
        NetworkControllerMenu menu = viewer.menu();
        Watch watch = menu.watch;
        Network network = watch == null || watch.network().isEmpty() ? null : viewer.usable(watch.network().get());
        if (network == null) {
            menu.sentNodes = null;
            return;
        }
        MinecraftServer server = viewer.player().server;
        TransferHistory history = TransferHistory.get(server);
        double unit = TransferKind.of(network.getType()).unit();
        List<Node> nodes = watch.list() || watch.node() != NodePackets.WHOLE_NETWORK ? nodes(server, network) : List.of();
        if (watch.list()) {
            List<Node> shown = nodes.subList(0, Math.min(nodes.size(), MAX_LISTED));
            NodeList list = new NodeList(network.getId(), shown.stream().map(node -> entry(node, network, viewer)).toList(), nodes.size() - shown.size());
            if (force || !list.equals(menu.sentNodes)) ControllerNetworking.CHANNEL.serverHandle(viewer.player()).send(list);
            menu.sentNodes = list;
            BatteryIndex batteries = BatteryIndex.get(server);
            List<Float> rates = new ArrayList<>(shown.size());
            List<Long> stored = new ArrayList<>(shown.size());
            for (Node node : shown) {
                rates.add((float) (history.rate(history.moved(network.getId(), node.port())) / unit));
                stored.add(node.kind() == NodeKind.BATTERY ? batteries.energy(node.port().block()) : 0);
            }
            ControllerNetworking.CHANNEL.serverHandle(viewer.player()).send(new NodeValues(network.getId(), rates, stored));
        }
        Series series;
        if (watch.node() == NodePackets.WHOLE_NETWORK) {
            series = watch.stored() ? history.stored(network.getId()) : history.moved(network.getId());
        } else {
            Port port = nodes.stream().filter(node -> node.id() == watch.node()).map(Node::port).findFirst().orElse(null);
            series = port == null ? null : history.moved(network.getId(), port);
        }
        ControllerNetworking.CHANNEL.serverHandle(viewer.player()).send(graph(watch, network.getId(), history.graph(series, watch.range()), watch.stored() ? 1 : 20 / unit));
    }

    private static NodeGraph graph(Watch watch, UUID network, Graph graph, double scale) {
        List<Float> values = new ArrayList<>(graph.values().length);
        for (double value : graph.values()) values.add((float) (value * scale));
        return new NodeGraph(network, watch.node(), watch.stored(), watch.range(), values, (float) (graph.average() * scale), (float) (graph.peak() * scale), graph.total());
    }

    private static List<Node> nodes(MinecraftServer server, Network network) {
        NodeIndex index = NodeIndex.get(server);
        ControllerIndex controllers = ControllerIndex.get(server);
        BatteryIndex batteries = BatteryIndex.get(server);
        List<Node> nodes = new ArrayList<>();
        for (Port port : controllers.controllers(network.getId())) {
            ControllerLink link = controllers.get(port);
            nodes.add(new Node(index.id(port), port, index.name(port.block()), link.mode() == ControllerMode.INPUT ? NodeKind.INPUT : NodeKind.OUTPUT, link.linkedBy(), 0));
        }
        for (GlobalPos pos : batteries.members(network.getId())) {
            Port port = new Port(pos, network.getType());
            nodes.add(new Node(index.id(port), port, index.name(pos), NodeKind.BATTERY, batteries.linkedBy(pos), batteries.tier(pos).level()));
        }
        nodes.sort(ORDER);
        return nodes;
    }

    /** On a public network anyone can look, so only its members, and whoever placed the node, learn where it is. */
    private static NodeEntry entry(Node node, Network network, Viewer viewer) {
        ServerPlayer player = viewer.player();
        boolean trusted = network.isMember(player.getUUID()) || player.hasPermissions(2) || player.getUUID().equals(node.linkedBy());
        boolean here = viewer.menu().target() instanceof BlockEntity block && block.getLevel() != null
                && block.getBlockPos().equals(node.port().pos()) && block.getLevel().dimension() == node.port().dimension();
        return new NodeEntry(node.id(), node.name(), trusted || here ? Optional.of(node.port().pos()) : Optional.empty(), node.port().dimension().location().toString(), node.kind(), node.tier(), canRename(node, network, player), here);
    }

    private static boolean canRename(Node node, Network network, ServerPlayer player) {
        return network.canEdit(player) || player.getUUID().equals(node.linkedBy());
    }

    private record Node(int id, Port port, String name, NodeKind kind, @Nullable UUID linkedBy, int tier) {
    }
}
