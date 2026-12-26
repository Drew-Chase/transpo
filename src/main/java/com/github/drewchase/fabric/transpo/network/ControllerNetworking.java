package com.github.drewchase.fabric.transpo.network;

import com.github.drewchase.fabric.transpo.block.entity.NetworkBatteryBlockEntity;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.BatteryState;
import com.github.drewchase.fabric.transpo.block.entity.NetworkLinked;
import com.github.drewchase.fabric.transpo.bus.TransferKind;
import com.github.drewchase.fabric.transpo.menu.EntityPortalMenu;
import com.github.drewchase.fabric.transpo.menu.NetworkControllerMenu;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.*;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.AddMember;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.Channel;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.CreateNetwork;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.DeleteNetwork;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.LinkNetwork;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.MemberAdded;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.MemberResult;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.NetworkCreated;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.NetworkEntry;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.NetworkList;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.NetworkMember;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.NetworkMembers;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.NetworkRate;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.NetworkRates;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.RemoveMember;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.RequestList;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.RequestMembers;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.UnlinkNetwork;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.UpdateNetwork;
import com.github.drewchase.fabric.transpo.persistence.BatteryIndex;
import com.github.drewchase.fabric.transpo.persistence.ControllerIndex.Port;
import com.github.drewchase.fabric.transpo.persistence.ControllerIndex;
import com.github.drewchase.fabric.transpo.persistence.TransferHistory;
import com.github.drewchase.fabric.transpo.persistence.TranspoNetworks;
import com.github.drewchase.fabric.transpo.platform.Events;
import com.github.drewchase.fabric.transpo.transfer.ControllerMode;
import com.github.drewchase.fabric.transpo.transfer.Network;
import com.github.drewchase.fabric.transpo.transfer.TransferType;
//? if >=1.20.5 {
/*import net.minecraft.util.StringUtil;
*///?} else
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;

public final class ControllerNetworking {

    private static final int REFRESH_TICKS = 20;
    private static final int MAX_LISTED = 2048;

    private ControllerNetworking() {
    }

    public static void register() {
        Packets.toClient(NetworkList.class);
        Packets.toClient(NetworkRates.class);
        Packets.toClient(NetworkCreated.class);
        Packets.toClient(NetworkMembers.class);
        Packets.toClient(MemberAdded.class);
        Packets.toClient(BatteryState.class);

        handle(RequestList.class, (packet, viewer) -> {
            viewer.send(true);
            PortalNetworking.send(viewer, true);
        });
        handle(CreateNetwork.class, ControllerNetworking::create);
        handle(UpdateNetwork.class, ControllerNetworking::update);
        handle(DeleteNetwork.class, ControllerNetworking::delete);
        handle(LinkNetwork.class, ControllerNetworking::link);
        handle(UnlinkNetwork.class, ControllerNetworking::unlink);
        handle(RequestMembers.class, ControllerNetworking::requestMembers);
        handle(AddMember.class, ControllerNetworking::addMember);
        handle(RemoveMember.class, ControllerNetworking::removeMember);

        NodeNetworking.register();
        PortalNetworking.register();

        Events.serverTick(server -> {
            TransferHistory.get(server).tick(server);
            if (server.getTickCount() % REFRESH_TICKS == 0) sync(server);
        });
    }

    public static void sync(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            Viewer viewer = Viewer.of(player);
            if (viewer == null) continue;
            viewer.send(false);
            NodeNetworking.send(viewer, false);
            PortalNetworking.send(viewer, false);
        }
    }

    static <R extends Record> void handle(Class<R> type, BiConsumer<R, Viewer> handler) {
        Packets.toServer(type, (packet, player) -> {
            Viewer viewer = Viewer.of(player);
            if (viewer != null) handler.accept(packet, viewer);
        });
    }

    private static void create(CreateNetwork packet, Viewer viewer) {
        String name = cleanName(packet.name());
        Item icon = icon(packet.icon());
        DyeColor color = color(packet.color());
        if (name == null || icon == null || color == null || !viewer.menu.types().contains(packet.type())) return;
        Network network = Network.create(viewer.player, packet.type(), name, icon, color, packet.isPublic());
        viewer.networks().add(network);
        // The portal a destination is made at becomes its exit.
        if (viewer.menu instanceof EntityPortalMenu menu && menu.controls(packet.type(), viewer.player) && menu.target() != null) menu.target().link(network, viewer.player);
        sync(viewer.player.server);
        Packets.send(viewer.player, new NetworkCreated(network.getId()));
    }

    private static void update(UpdateNetwork packet, Viewer viewer) {
        Network network = viewer.editable(packet.id());
        String name = cleanName(packet.name());
        Item icon = icon(packet.icon());
        DyeColor color = color(packet.color());
        if (network == null || name == null || icon == null || color == null) return;
        viewer.networks().update(viewer.player.server, network, name, icon, color, packet.isPublic());
        sync(viewer.player.server);
    }

    private static void delete(DeleteNetwork packet, Viewer viewer) {
        Network network = viewer.editable(packet.id());
        if (network == null) return;
        viewer.networks().delete(viewer.player.server, network);
        sync(viewer.player.server);
    }

    private static void link(LinkNetwork packet, Viewer viewer) {
        Network network = viewer.network(packet.id());
        if (network == null || !network.canLink(viewer.player)) return;
        NetworkLinked target = viewer.menu.target();
        if (target != null && viewer.menu.controls(network.getType(), viewer.player)) target.link(network, viewer.player);
        sync(viewer.player.server);
    }

    private static void unlink(UnlinkNetwork packet, Viewer viewer) {
        NetworkLinked target = viewer.menu.target();
        if (target != null && viewer.menu.controls(packet.type(), viewer.player)) target.unlink(packet.type());
        sync(viewer.player.server);
    }

    private static void requestMembers(RequestMembers packet, Viewer viewer) {
        Network network = viewer.editable(packet.network());
        if (network != null) Packets.send(viewer.player, members(network));
    }

    private static void addMember(AddMember packet, Viewer viewer) {
        Network network = viewer.editable(packet.network());
        if (network == null) return;
        MinecraftServer server = viewer.player.server;
        String name = packet.name().trim();
        if (viewer.menu.lookingUpPlayer) {
            viewer.memberResult(network, name, MemberResult.BUSY);
            return;
        }
        viewer.menu.lookingUpPlayer = true;
        UUID networkId = network.getId();
        PlayerLookup.find(server, name, profile -> {
            viewer.menu.lookingUpPlayer = false;
            Viewer current = Viewer.of(viewer.player);
            if (current == null || current.menu != viewer.menu) return;
            Network target = current.editable(networkId);
            if (target == null) return;
            if (profile == null) current.memberResult(target, name, MemberResult.NOT_FOUND);
            else addMember(current, target, profile.id(), profile.name());
        });
    }

    private static void addMember(Viewer viewer, Network network, UUID player, String name) {
        MemberResult result;
        if (network.getOwner().equals(player)) result = MemberResult.OWNER;
        else if (network.getMembers().containsKey(player)) result = MemberResult.ALREADY_ADDED;
        else result = viewer.networks().addMember(viewer.player.server, network, player, name) ? MemberResult.ADDED : MemberResult.FULL;
        viewer.memberResult(network, name, result);
        if (result != MemberResult.ADDED) return;
        sync(viewer.player.server);
        syncMembers(viewer.player.server, network);
    }

    private static void removeMember(RemoveMember packet, Viewer viewer) {
        Network network = viewer.editable(packet.network());
        if (network == null) return;
        viewer.networks().removeMember(viewer.player.server, network, packet.player());
        sync(viewer.player.server);
        syncMembers(viewer.player.server, network);
    }

    public static void syncMembers(MinecraftServer server, Network network) {
        NetworkMembers members = members(network);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (player.containerMenu instanceof NetworkControllerMenu && network.canEdit(player)) Packets.send(player, members);
        }
    }

    private static NetworkMembers members(Network network) {
        List<NetworkMember> members = new ArrayList<>(network.getMembers().size());
        network.getMembers().forEach((id, name) -> members.add(new NetworkMember(id, name)));
        return new NetworkMembers(network.getId(), members);
    }

    public static @Nullable String cleanName(String name) {
        String cleaned = /*? if >=1.20.5 {*//*StringUtil*//*?} else {*/SharedConstants/*?}*/.filterText(name).strip();
        if (cleaned.length() > Network.MAX_NAME_LENGTH) cleaned = cleaned.substring(0, Network.MAX_NAME_LENGTH).strip();
        return cleaned.isEmpty() ? null : cleaned;
    }

    private static @Nullable Item icon(ResourceLocation id) {
        Item item = BuiltInRegistries.ITEM.getOptional(id).orElse(Items.AIR);
        return item == Items.AIR ? null : item;
    }

    private static @Nullable DyeColor color(int ordinal) {
        return ordinal < 0 || ordinal >= DyeColor.values().length ? null : DyeColor.byId(ordinal);
    }

    record Viewer(ServerPlayer player, NetworkControllerMenu menu) {
        static @Nullable Viewer of(ServerPlayer player) {
            return !player.hasDisconnected() && player.containerMenu instanceof NetworkControllerMenu menu && menu.stillValid(player) ? new Viewer(player, menu) : null;
        }

        TranspoNetworks networks() {
            return TranspoNetworks.get(player.server);
        }

        @Nullable Network network(UUID id) {
            Network network = networks().network(id);
            return network != null && menu.types().contains(network.getType()) ? network : null;
        }

        /** A network this player may look into. */
        @Nullable Network usable(UUID id) {
            Network network = network(id);
            return network != null && network.canLink(player) ? network : null;
        }

        @Nullable Network editable(UUID id) {
            Network network = network(id);
            return network != null && network.canEdit(player) ? network : null;
        }

        void memberResult(Network network, String name, MemberResult result) {
            Packets.send(player, new MemberAdded(network.getId(), name, result));
        }

        void send(boolean force) {
            NetworkList list = list();
            if (force || !list.equals(menu.sentList)) {
                menu.sentList = list;
                Packets.send(player, list);
            }
            NetworkRates rates = rates(list);
            if (force || !rates.equals(menu.sentRates)) {
                menu.sentRates = rates;
                Packets.send(player, rates);
            }
            if (!(menu.target() instanceof NetworkBatteryBlockEntity battery)) return;
            BatteryIndex.Group group = battery.group();
            BatteryState state = new BatteryState(group.size(), group.energy(), group.capacity());
            if (force || !state.equals(menu.sentBattery)) {
                menu.sentBattery = state;
                Packets.send(player, state);
            }
        }

        private NetworkList list() {
            ControllerIndex index = ControllerIndex.get(player.server);
            List<NetworkEntry> entries = new ArrayList<>();
            List<Channel> channels = new ArrayList<>();
            Set<Network> linked = new HashSet<>();
            for (TransferType type : menu.types()) {
                Network network = menu.linked(type);
                boolean restricted = network != null && !network.canLink(player);
                channels.add(new Channel(Optional.ofNullable(restricted ? null : network).map(Network::getId), restricted));
                if (network != null && !restricted && linked.add(network)) entries.add(entry(network, index));
            }
            for (Network network : networks().all()) {
                if (entries.size() >= MAX_LISTED) break;
                if (!linked.contains(network) && menu.types().contains(network.getType()) && network.canLink(player)) entries.add(entry(network, index));
            }
            return new NetworkList(entries, channels);
        }

        private NetworkEntry entry(Network network, ControllerIndex index) {
            int inputs = 0;
            int outputs = 0;
            Set<ResourceKey<Level>> worlds = new HashSet<>();
            for (Port port : index.controllers(network.getId())) {
                // A destination is where its exit is.
                if (network.getType() != TransferType.ENTITY || index.get(port).mode() == ControllerMode.OUTPUT) worlds.add(port.dimension());
                if (index.get(port).mode() == ControllerMode.INPUT) inputs++;
                else outputs++;
            }
            String dimension = worlds.size() == 1 ? worlds.iterator().next().location().toString() : "";
            return new NetworkEntry(network.getId(), network.getType(), network.getName(), BuiltInRegistries.ITEM.getId(network.getIcon()), network.getColor(), network.isPublic(), network.getOwnerName(), network.canEdit(player), dimension, worlds.size(), inputs, outputs);
        }

        private NetworkRates rates(NetworkList list) {
            TransferHistory history = TransferHistory.get(player.server);
            List<NetworkRate> rates = new ArrayList<>();
            for (NetworkEntry entry : list.networks()) {
                float rate = (float) (history.rate(entry.id()) / TransferKind.unit(entry.type()));
                BatteryIndex.Pool batteries = BatteryIndex.get(player.server).pool(entry.id());
                if (rate > 0 || batteries != null) rates.add(new NetworkRate(entry.id(), rate, batteries == null ? 0 : batteries.getAmount(), batteries == null ? 0 : batteries.getCapacity()));
            }
            List<Integer> seconds = new ArrayList<>();
            for (Channel channel : list.channels()) {
                int since = channel.linked().map(history::ticksSinceTransfer).orElse(-1);
                seconds.add(since < 0 ? -1 : since / 20);
            }
            return new NetworkRates(rates, seconds);
        }
    }
}
