package com.github.drewchase.fabric.transpo.network;

import com.github.drewchase.fabric.transpo.menu.EntityPortalMenu;
import com.github.drewchase.fabric.transpo.network.ControllerNetworking.Viewer;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.MemberResult;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.NetworkEntry;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.NetworkMember;
import com.github.drewchase.fabric.transpo.network.NodeNetworking.Node;
import com.github.drewchase.fabric.transpo.network.PortalPackets.AddPortalMember;
import com.github.drewchase.fabric.transpo.network.PortalPackets.AllowAllTypes;
import com.github.drewchase.fabric.transpo.network.PortalPackets.AllowType;
import com.github.drewchase.fabric.transpo.network.PortalPackets.Destination;
import com.github.drewchase.fabric.transpo.network.PortalPackets.Destinations;
import com.github.drewchase.fabric.transpo.network.PortalPackets.LastTrip;
import com.github.drewchase.fabric.transpo.network.PortalPackets.PickPortal;
import com.github.drewchase.fabric.transpo.network.PortalPackets.PortalAccess;
import com.github.drewchase.fabric.transpo.network.PortalPackets.PortalMemberResult;
import com.github.drewchase.fabric.transpo.network.PortalPackets.PortalPeer;
import com.github.drewchase.fabric.transpo.network.PortalPackets.PortalPeers;
import com.github.drewchase.fabric.transpo.network.PortalPackets.PortalState;
import com.github.drewchase.fabric.transpo.network.PortalPackets.PortalTrip;
import com.github.drewchase.fabric.transpo.network.PortalPackets.PortalWait;
import com.github.drewchase.fabric.transpo.network.PortalPackets.PowerState;
import com.github.drewchase.fabric.transpo.network.PortalPackets.RemovePortalMember;
import com.github.drewchase.fabric.transpo.network.PortalPackets.RenamePortal;
import com.github.drewchase.fabric.transpo.network.PortalPackets.SetAllowed;
import com.github.drewchase.fabric.transpo.network.PortalPackets.SetPortalColor;
import com.github.drewchase.fabric.transpo.network.PortalPackets.SetPortalPublic;
import com.github.drewchase.fabric.transpo.network.PortalPackets.SetPortalTimes;
import com.github.drewchase.fabric.transpo.network.PortalPackets.SetRouting;
import com.github.drewchase.fabric.transpo.persistence.NodeIndex;
import com.github.drewchase.fabric.transpo.persistence.PortalIndex;
import com.github.drewchase.fabric.transpo.persistence.TransferHistory;
import com.github.drewchase.fabric.transpo.persistence.TransferHistory.Graph;
import com.github.drewchase.fabric.transpo.persistence.TransferHistory.Range;
import com.github.drewchase.fabric.transpo.persistence.TransferHistory.Series;
import com.github.drewchase.fabric.transpo.persistence.TranspoNetworks;
import com.github.drewchase.fabric.transpo.portal.Portal;
import com.github.drewchase.fabric.transpo.portal.PortalPower;
import com.github.drewchase.fabric.transpo.portal.PortalSystem;
import com.github.drewchase.fabric.transpo.portal.Routing;
import com.github.drewchase.fabric.transpo.transfer.Access;
import com.github.drewchase.fabric.transpo.transfer.ControllerLink;
import com.github.drewchase.fabric.transpo.transfer.ControllerMode;
import com.github.drewchase.fabric.transpo.transfer.Network;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.UnaryOperator;

/** The part of the portal screen that networks do not cover. Uses the channel of the network screens. */
public final class PortalNetworking {
    private static final int MAX_PEERS = 512;
    private static final Comparator<Node> BY_NAME = Comparator.comparing((Node node) -> node.name().isEmpty()).thenComparing(Node::name, String.CASE_INSENSITIVE_ORDER);

    private PortalNetworking() {
    }

    static void register() {
        ControllerNetworking.CHANNEL.registerClientboundDeferred(PortalState.class);
        ControllerNetworking.CHANNEL.registerClientboundDeferred(Destinations.class);
        ControllerNetworking.CHANNEL.registerClientboundDeferred(PortalMemberResult.class);
        handle(SetPortalColor.class, (packet, portal) -> portal.setColor(packet.color().orElse(null)));
        ControllerNetworking.CHANNEL.registerClientboundDeferred(PortalPeers.class);
        ControllerNetworking.CHANNEL.registerClientboundDeferred(PortalWait.class);
        ControllerNetworking.CHANNEL.registerClientboundDeferred(PortalTrip.class);
        handle(SetRouting.class, (packet, portal) -> portal.setRouting(packet.routing()));
        handle(SetPortalTimes.class, (packet, portal) -> portal.setTimes(packet.delay(), packet.cooldown()));
        ControllerNetworking.handle(RenamePortal.class, PortalNetworking::rename);
        ControllerNetworking.handle(PickPortal.class, PortalNetworking::pick);
        handle(SetAllowed.class, (packet, portal) -> portal.setAllowed(packet.allowed()));
        handle(AllowType.class, (packet, portal) -> {
            if (!BuiltInRegistries.ENTITY_TYPE.containsKey(packet.type())) return;
            if (packet.allowed()) portal.blocked().remove(packet.type());
            else portal.blocked().add(packet.type());
        });
        handle(AllowAllTypes.class, (packet, portal) -> {
            if (packet.allowed()) portal.blocked().clear();
            else portal.blocked().addAll(BuiltInRegistries.ENTITY_TYPE.keySet());
        });
        ControllerNetworking.handle(SetPortalPublic.class, (packet, viewer) -> editAccess(viewer, access -> access.withPublic(packet.isPublic())));
        ControllerNetworking.handle(RemovePortalMember.class, (packet, viewer) -> editAccess(viewer, access -> access.withoutMember(packet.player())));
        ControllerNetworking.handle(AddPortalMember.class, PortalNetworking::addMember);
    }

    /** Settings that everyone with access to the portal may change. A menu is only valid for them. */
    private static <R extends Record> void handle(Class<R> type, BiConsumer<R, Portal> handler) {
        ControllerNetworking.handle(type, (packet, viewer) -> {
            Portal portal = portal(viewer);
            if (portal == null) return;
            handler.accept(packet, portal);
            PortalSystem.get(viewer.player().server).changed(portal);
            ControllerNetworking.sync(viewer.player().server);
        });
    }

    private static @Nullable Portal portal(Viewer viewer) {
        return viewer.menu() instanceof EntityPortalMenu menu ? menu.portal() : null;
    }

    private static boolean editAccess(Viewer viewer, UnaryOperator<Access> edit) {
        Portal portal = portal(viewer);
        if (portal == null || portal.access() != null && !portal.access().canEdit(viewer.player())) return false;
        portal.setAccess(edit.apply(portal.access() == null ? Access.of(viewer.player()) : portal.access()));
        PortalSystem.get(viewer.player().server).changed(portal);
        ControllerNetworking.sync(viewer.player().server);
        return true;
    }

    private static void addMember(AddPortalMember packet, Viewer viewer) {
        String name = packet.name().trim();
        if (viewer.menu().lookingUpPlayer) {
            ControllerNetworking.CHANNEL.serverHandle(viewer.player()).send(new PortalMemberResult(name, MemberResult.BUSY));
            return;
        }
        viewer.menu().lookingUpPlayer = true;
        PlayerLookup.find(viewer.player().server, name, profile -> {
            viewer.menu().lookingUpPlayer = false;
            Viewer current = Viewer.of(viewer.player());
            if (current == null || current.menu() != viewer.menu()) return;
            MemberResult result = profile == null ? MemberResult.NOT_FOUND : addMember(current, profile);
            ControllerNetworking.CHANNEL.serverHandle(viewer.player()).send(new PortalMemberResult(profile == null ? name : profile.getName(), result));
        });
    }

    private static MemberResult addMember(Viewer viewer, GameProfile profile) {
        Portal portal = portal(viewer);
        Access access = portal == null ? null : portal.access();
        if (access != null && access.owner().equals(profile.getId())) return MemberResult.OWNER;
        if (access != null && access.members().containsKey(profile.getId())) return MemberResult.ALREADY_ADDED;
        if (access != null && access.members().size() >= Network.MAX_MEMBERS) return MemberResult.FULL;
        return editAccess(viewer, current -> current.withMember(profile.getId(), profile.getName())) ? MemberResult.ADDED : MemberResult.NOT_FOUND;
    }

    static void send(Viewer viewer, boolean force) {
        if (!(viewer.menu() instanceof EntityPortalMenu menu) || menu.portal() == null || menu.portal().shape() == null) return;
        ServerPlayer player = viewer.player();
        PortalSystem system = PortalSystem.get(player.server);
        PortalState state = state(system, menu.portal(), player);
        if (force || !state.equals(menu.sentState)) ControllerNetworking.CHANNEL.serverHandle(player).send(state);
        menu.sentState = state;
        Destinations destinations = destinations(system, menu.portal(), viewer);
        if (force || !destinations.equals(menu.sentDestinations)) ControllerNetworking.CHANNEL.serverHandle(player).send(destinations);
        menu.sentDestinations = destinations;
        PortalPeers peers = new PortalPeers(peers(system, menu.portal(), viewer));
        if (force || !peers.equals(menu.sentPeers)) ControllerNetworking.CHANNEL.serverHandle(player).send(peers);
        menu.sentPeers = peers;
    }

    private static PortalState state(PortalSystem system, Portal portal, ServerPlayer player) {
        List<Integer> blocked = new ArrayList<>();
        for (ResourceLocation type : portal.blocked()) BuiltInRegistries.ENTITY_TYPE.getOptional(type).ifPresent(entity -> blocked.add(BuiltInRegistries.ENTITY_TYPE.getId(entity)));
        Access access = portal.access();
        boolean canEdit = access == null || access.canEdit(player);
        List<NetworkMember> members = new ArrayList<>();
        if (access != null && canEdit) access.members().forEach((id, name) -> members.add(new NetworkMember(id, name)));
        ServerLevel level = system.level(portal);
        PortalPower power = PortalPower.of(level, portal.shape());
        Network network = power.network() == null ? null : TranspoNetworks.get(player.server).network(power.network());
        Graph day = TransferHistory.get(player.server).graph(series(player, portal), Range.DAY);
        Portal.Trip last = portal.lastTrip();
        return new PortalState(NodeIndex.get(player.server).name(portal.controller()), system.color(portal), portal.isColorChosen(), portal.routing(), portal.delay(), portal.cooldown(), portal.allowed(), blocked,
                new PortalAccess(access == null ? "" : access.ownerName(), access == null || access.isPublic(), canEdit, members),
                new PowerState(power.stored(), power.capacity(), power.module() != null, power.state(), network != null && network.canLink(player) ? network.getName() : ""),
                cost(system, portal),
                Optional.ofNullable(last).map(trip -> new LastTrip(trip.traveler(), trip.time(), trip.arrival())),
                day.total());
    }

    /** Only for players who may use the destination, like its nodes. */
    private static List<Node> peerNodes(Portal portal, Viewer viewer) {
        MinecraftServer server = viewer.player().server;
        ControllerLink link = PortalSystem.get(server).link(portal);
        Network network = link == null ? null : viewer.usable(link.network());
        if (network == null) return List.of();
        return NodeNetworking.nodes(server, network).stream().filter(node -> !node.port().block().equals(portal.controller()) && PortalIndex.get(server).portal(node.port().block()) != null).sorted(BY_NAME).toList();
    }

    private static List<PortalPeer> peers(PortalSystem system, Portal portal, Viewer viewer) {
        List<Node> nodes = peerNodes(portal, viewer);
        if (nodes.isEmpty()) return List.of();
        MinecraftServer server = viewer.player().server;
        Network network = system.destination(portal);
        Portal picked = system.picked(portal);
        List<PortalPeer> peers = new ArrayList<>();
        for (Node node : nodes) {
            Portal other = PortalIndex.get(server).portal(node.port().block());
            // The picked one is always listed, so the screen can tell where the portal leads.
            if (peers.size() < MAX_PEERS || other == picked) peers.add(new PortalPeer(NodeNetworking.entry(node, network, viewer), system.color(other), PortalSystem.cost(portal, other), other.shape() != null, other == picked));
        }
        return peers;
    }

    /** The name is the one of the node, so it shows wherever the portal is listed. */
    private static void rename(RenamePortal packet, Viewer viewer) {
        Portal portal = portal(viewer);
        if (portal == null) return;
        NodeIndex.get(viewer.player().server).rename(portal.controller(), packet.name());
        ControllerNetworking.sync(viewer.player().server);
    }

    private static void pick(PickPortal packet, Viewer viewer) {
        Portal portal = portal(viewer);
        if (portal == null) return;
        for (Node node : peerNodes(portal, viewer)) {
            if (node.id() != packet.node()) continue;
            portal.setTarget(node.port().block());
            PortalSystem.get(viewer.player().server).changed(portal);
            ControllerNetworking.sync(viewer.player().server);
            return;
        }
    }

    private static @Nullable Series series(ServerPlayer player, Portal portal) {
        Network destination = PortalSystem.get(player.server).destination(portal);
        return destination == null ? null : TransferHistory.get(player.server).moved(destination.getId(), PortalSystem.port(portal));
    }

    /** What the next trip from here takes: to the exit, or back to the farthest entrance. Zero if it leads nowhere. */
    private static int cost(PortalSystem system, Portal portal) {
        ControllerLink link = system.link(portal);
        if (link == null) return 0;
        if (portal.routing() == Routing.PICKED) {
            Portal picked = system.picked(portal);
            return picked == null ? 0 : PortalSystem.cost(portal, picked);
        }
        if (link.mode() == ControllerMode.OUTPUT) return system.entrances(link.network()).stream().mapToInt(entrance -> PortalSystem.cost(portal, entrance)).max().orElse(0);
        Portal exit = system.exit(link.network());
        return exit == null ? 0 : PortalSystem.cost(portal, exit);
    }

    private static Destinations destinations(PortalSystem system, Portal portal, Viewer viewer) {
        ServerPlayer player = viewer.player();
        List<Destination> destinations = new ArrayList<>();
        for (NetworkEntry entry : viewer.menu().sentList == null ? List.<NetworkEntry>of() : viewer.menu().sentList.networks()) {
            Network network = viewer.usable(entry.id());
            Portal exit = network == null ? null : system.exit(entry.id());
            boolean trusted = exit != null && (exit == portal || network.isMember(player.getUUID()) || player.hasPermissions(2));
            int cost = exit == null ? -1 : exit == portal ? cost(system, portal) : PortalSystem.cost(portal, exit);
            destinations.add(new Destination(entry.id(), trusted ? Optional.of(exit.controller().pos()) : Optional.empty(), cost));
        }
        return new Destinations(destinations);
    }
}
