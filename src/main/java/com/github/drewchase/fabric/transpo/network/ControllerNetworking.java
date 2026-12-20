package com.github.drewchase.fabric.transpo.network;

import com.github.drewchase.fabric.transpo.Transpo;
import com.github.drewchase.fabric.transpo.block.ItemNetworkControllerBlock;
import com.github.drewchase.fabric.transpo.block.entity.ItemNetworkControllerBlockEntity;
import com.github.drewchase.fabric.transpo.menu.ItemNetworkControllerMenu;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.*;
import com.github.drewchase.fabric.transpo.persistence.ControllerIndex;
import com.github.drewchase.fabric.transpo.persistence.TranspoNetworks;
import com.github.drewchase.fabric.transpo.transfer.ControllerLink;
import com.github.drewchase.fabric.transpo.transfer.ControllerMode;
import com.github.drewchase.fabric.transpo.transfer.Network;
import com.github.drewchase.fabric.transpo.transfer.TransferType;
import io.wispforest.owo.network.OwoNetChannel;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.SharedConstants;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.GameProfileCache;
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
import java.util.regex.Pattern;

public final class ControllerNetworking {
    public static final OwoNetChannel CHANNEL = OwoNetChannel.create(Transpo.id("controller"));

    private static final int REFRESH_TICKS = 20;
    private static final int MAX_LISTED = 2048;
    private static final Pattern PLAYER_NAME = Pattern.compile("[!-~]{1,16}");

    private ControllerNetworking() {
    }

    public static void register() {
        CHANNEL.registerClientboundDeferred(NetworkList.class);
        CHANNEL.registerClientboundDeferred(NetworkRates.class);
        CHANNEL.registerClientboundDeferred(NetworkCreated.class);
        CHANNEL.registerClientboundDeferred(NetworkMembers.class);
        CHANNEL.registerClientboundDeferred(MemberAdded.class);

        handle(RequestList.class, (packet, viewer) -> viewer.send(true));
        handle(CreateNetwork.class, ControllerNetworking::create);
        handle(UpdateNetwork.class, ControllerNetworking::update);
        handle(DeleteNetwork.class, ControllerNetworking::delete);
        handle(LinkNetwork.class, ControllerNetworking::link);
        handle(UnlinkNetwork.class, ControllerNetworking::unlink);
        handle(RequestMembers.class, ControllerNetworking::requestMembers);
        handle(AddMember.class, ControllerNetworking::addMember);
        handle(RemoveMember.class, ControllerNetworking::removeMember);

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % REFRESH_TICKS == 0) sync(server);
        });
    }

    public static void sync(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            Viewer viewer = Viewer.of(player);
            if (viewer != null) viewer.send(false);
        }
    }

    private static <R extends Record> void handle(Class<R> type, BiConsumer<R, Viewer> handler) {
        CHANNEL.registerServerbound(type, (packet, access) -> {
            Viewer viewer = Viewer.of(access.player());
            if (viewer != null) handler.accept(packet, viewer);
        });
    }

    private static void create(CreateNetwork packet, Viewer viewer) {
        String name = cleanName(packet.name());
        Item icon = icon(packet.icon());
        DyeColor color = color(packet.color());
        if (name == null || icon == null || color == null) return;
        Network network = Network.create(viewer.player, TransferType.ITEM, name, icon, color, packet.isPublic());
        viewer.networks().add(network);
        sync(viewer.player.server);
        CHANNEL.serverHandle(viewer.player).send(new NetworkCreated(network.getId()));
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
        viewer.menu.access().execute((level, pos) -> {
            if (viewer.controls(level.getBlockEntity(pos) instanceof ItemNetworkControllerBlockEntity controller ? controller : null)) {
                ItemNetworkControllerBlock.link((ServerLevel) level, pos, network, viewer.player);
            }
        });
        sync(viewer.player.server);
    }

    private static void unlink(UnlinkNetwork packet, Viewer viewer) {
        viewer.menu.access().execute((level, pos) -> {
            if (viewer.controls(level.getBlockEntity(pos) instanceof ItemNetworkControllerBlockEntity controller ? controller : null)) {
                ControllerIndex.get(viewer.player.server).unlink(ControllerIndex.key((ServerLevel) level, pos));
            }
        });
        sync(viewer.player.server);
    }

    private static void requestMembers(RequestMembers packet, Viewer viewer) {
        Network network = viewer.editable(packet.network());
        if (network != null) CHANNEL.serverHandle(viewer.player).send(members(network));
    }

    private static void addMember(AddMember packet, Viewer viewer) {
        Network network = viewer.editable(packet.network());
        if (network == null) return;
        MinecraftServer server = viewer.player.server;
        String name = packet.name().trim();
        if (!PLAYER_NAME.matcher(name).matches()) {
            viewer.memberResult(network, name, MemberResult.NOT_FOUND);
            return;
        }
        ServerPlayer online = server.getPlayerList().getPlayerByName(name);
        if (online != null) {
            addMember(viewer, network, online.getUUID(), online.getGameProfile().getName());
            return;
        }
        GameProfileCache profiles = server.getProfileCache();
        if (profiles == null || viewer.menu.lookingUpPlayer) {
            viewer.memberResult(network, name, profiles == null ? MemberResult.NOT_FOUND : MemberResult.BUSY);
            return;
        }
        viewer.menu.lookingUpPlayer = true;
        UUID networkId = network.getId();
        profiles.getAsync(name, profile -> server.execute(() -> {
            viewer.menu.lookingUpPlayer = false;
            Viewer current = Viewer.of(viewer.player);
            if (current == null || current.menu != viewer.menu) return;
            Network target = current.editable(networkId);
            if (target == null) return;
            if (profile == null || profile.isEmpty()) {
                current.memberResult(target, name, MemberResult.NOT_FOUND);
            } else {
                addMember(current, target, profile.get().getId(), profile.get().getName());
            }
        }));
    }

    private static void addMember(Viewer viewer, Network network, UUID player, String name) {
        MemberResult result;
        if (network.getOwner().equals(player)) result = MemberResult.OWNER;
        else if (network.getMembers().containsKey(player)) result = MemberResult.ALREADY_ADDED;
        else result = viewer.networks().addMember(network, player, name) ? MemberResult.ADDED : MemberResult.FULL;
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

    private static void syncMembers(MinecraftServer server, Network network) {
        NetworkMembers members = members(network);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (player.containerMenu instanceof ItemNetworkControllerMenu && network.canEdit(player)) CHANNEL.serverHandle(player).send(members);
        }
    }

    private static NetworkMembers members(Network network) {
        List<NetworkMember> members = new ArrayList<>(network.getMembers().size());
        network.getMembers().forEach((id, name) -> members.add(new NetworkMember(id, name)));
        return new NetworkMembers(network.getId(), members);
    }

    private static @Nullable String cleanName(String name) {
        String cleaned = SharedConstants.filterText(name).strip();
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

    private record Viewer(ServerPlayer player, ItemNetworkControllerMenu menu) {
        static @Nullable Viewer of(ServerPlayer player) {
            return !player.hasDisconnected() && player.containerMenu instanceof ItemNetworkControllerMenu menu && menu.stillValid(player) ? new Viewer(player, menu) : null;
        }

        TranspoNetworks networks() {
            return TranspoNetworks.get(player.server);
        }

        @Nullable Network network(UUID id) {
            Network network = networks().network(id);
            return network != null && network.getType() == TransferType.ITEM ? network : null;
        }

        @Nullable Network editable(UUID id) {
            Network network = network(id);
            return network != null && network.canEdit(player) ? network : null;
        }

        boolean controls(@Nullable ItemNetworkControllerBlockEntity controller) {
            if (controller == null) return false;
            Network current = controller.getNetwork();
            return current == null || current.canLink(player);
        }

        void memberResult(Network network, String name, MemberResult result) {
            CHANNEL.serverHandle(player).send(new MemberAdded(network.getId(), name, result));
        }

        void send(boolean force) {
            NetworkList list = list();
            if (force || !list.equals(menu.sentList)) {
                menu.sentList = list;
                CHANNEL.serverHandle(player).send(list);
            }
            NetworkRates rates = rates(list);
            if (force || !rates.equals(menu.sentRates)) {
                menu.sentRates = rates;
                CHANNEL.serverHandle(player).send(rates);
            }
        }

        private NetworkList list() {
            ControllerIndex index = ControllerIndex.get(player.server);
            ControllerLink link = menu.access().evaluate((level, pos) -> Optional.ofNullable(index.get(ControllerIndex.key((ServerLevel) level, pos)))).flatMap(found -> found).orElse(null);
            Network linked = link == null ? null : network(link.network());
            boolean restricted = linked != null && !linked.canLink(player);
            if (restricted) linked = null;
            List<NetworkEntry> entries = new ArrayList<>();
            if (linked != null) entries.add(entry(linked, index));
            for (Network network : networks().all()) {
                if (entries.size() >= MAX_LISTED) break;
                if (network != linked && network.getType() == TransferType.ITEM && network.canLink(player)) entries.add(entry(network, index));
            }
            return new NetworkList(entries, Optional.ofNullable(linked).map(Network::getId), restricted);
        }

        private NetworkEntry entry(Network network, ControllerIndex index) {
            int inputs = 0;
            int outputs = 0;
            Set<ResourceKey<Level>> worlds = new HashSet<>();
            for (GlobalPos pos : index.controllers(network.getId())) {
                worlds.add(pos.dimension());
                if (index.get(pos).mode() == ControllerMode.INPUT) inputs++;
                else outputs++;
            }
            String dimension = worlds.size() == 1 ? worlds.iterator().next().location().toString() : "";
            return new NetworkEntry(network.getId(), network.getName(), BuiltInRegistries.ITEM.getId(network.getIcon()), network.getColor(), network.isPublic(), network.getOwnerName(), network.canEdit(player), dimension, worlds.size(), inputs, outputs);
        }

        private NetworkRates rates(NetworkList list) {
            int tick = player.server.getTickCount();
            TranspoNetworks networks = networks();
            List<NetworkRate> rates = new ArrayList<>();
            for (NetworkEntry entry : list.networks()) {
                float rate = (float) networks.stats().rate(entry.id(), tick);
                if (rate > 0) rates.add(new NetworkRate(entry.id(), rate));
            }
            int since = list.linked().map(id -> networks.stats().ticksSinceTransfer(id, tick)).orElse(-1);
            return new NetworkRates(rates, since < 0 ? -1 : since / 20);
        }
    }
}
