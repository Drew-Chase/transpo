package com.github.drewchase.fabric.transpo.persistence;

import com.github.drewchase.fabric.transpo.compat.ModSavedData;
import com.github.drewchase.fabric.transpo.transfer.ControllerLink;
import com.github.drewchase.fabric.transpo.transfer.ControllerMode;
import com.github.drewchase.fabric.transpo.transfer.Network;
import com.github.drewchase.fabric.transpo.transfer.TransferOrder;
import com.github.drewchase.fabric.transpo.transfer.TransferType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;

public class ControllerIndex extends ModSavedData {
    private final Map<Port, ControllerLink> links = new HashMap<>();
    private final Map<UUID, Set<Port>> byNetwork = new HashMap<>();
    private BiConsumer<Port, UUID> listener = (pos, network) -> {
    };

    public static ControllerIndex get(MinecraftServer server) {
        return ModSavedData.of(server.overworld(), tag -> load(server, tag), ControllerIndex::new, "transpo_controllers");
    }

    public static GlobalPos key(ServerLevel level, BlockPos pos) {
        return GlobalPos.of(level.dimension(), pos.immutable());
    }

    public @Nullable ControllerLink get(Port port) {
        return links.get(port);
    }

    public void setListener(BiConsumer<Port, UUID> listener) {
        this.listener = listener;
    }

    public Set<Port> ports() {
        return Collections.unmodifiableSet(links.keySet());
    }

    public Set<Port> controllers(UUID network) {
        return Collections.unmodifiableSet(byNetwork.getOrDefault(network, Set.of()));
    }

    public int count(UUID network, ControllerMode mode) {
        int count = 0;
        for (Port port : controllers(network)) {
            if (links.get(port).mode() == mode) count++;
        }
        return count;
    }

    public void link(Port port, ControllerLink link) {
        unlink(port);
        put(port, link);
        changed(port, link.network());
    }

    public void unlink(Port port) {
        ControllerLink removed = links.remove(port);
        if (removed == null) return;
        Set<Port> ports = byNetwork.get(removed.network());
        ports.remove(port);
        if (ports.isEmpty()) byNetwork.remove(removed.network());
        changed(port, removed.network());
    }

    public void setMode(Port port, ControllerMode mode) {
        ControllerLink link = links.get(port);
        if (link == null || link.mode() == mode) return;
        links.put(port, link.withMode(mode));
        changed(port, link.network());
    }

    public void setOrder(Port port, TransferOrder order) {
        ControllerLink link = links.get(port);
        if (link == null || link.order() == order) return;
        links.put(port, link.withOrder(order));
        changed(port, link.network());
    }

    /** Whether a pipe of another mod is connected to a side. */
    public void setConnected(Port port, Direction side, boolean connected) {
        ControllerLink link = links.get(port);
        if (link == null || link.connects(side) == connected) return;
        links.put(port, link.withSide(side, connected));
        changed(port, link.network());
    }

    /** Remembers who connected a pipe of another mod to a side, or forgets it with null. A new link starts without any. */
    public void setOpener(Port port, Direction side, @Nullable UUID player) {
        ControllerLink link = links.get(port);
        if (link == null || Objects.equals(link.openers().get(side), player)) return;
        links.put(port, link.withOpener(side, player));
        changed(port, link.network());
    }

    public void unlinkAll(UUID network) {
        List.copyOf(controllers(network)).forEach(this::unlink);
    }

    public void unlinkRevoked(MinecraftServer server, Network network) {
        for (Port port : List.copyOf(controllers(network.getId()))) {
            if (revoked(server, network, links.get(port).linkedBy())) unlink(port);
            // Pipes of other mods connect by themselves only while the network is public.
            else changed(port, network.getId());
        }
    }

    private static Map<Direction, UUID> openers(ListTag list) {
        Map<Direction, UUID> openers = new EnumMap<>(Direction.class);
        for (Tag element : list) {
            CompoundTag opener = (CompoundTag) element;
            if (opener.hasUUID("player")) openers.put(Direction.from3DDataValue(opener.getByte("side")), opener.getUUID("player"));
        }
        return openers;
    }

    /** Someone got access, so pipes of other mods that they connected may work again. */
    public void accessChanged(UUID network) {
        for (Port port : List.copyOf(controllers(network))) changed(port, network);
    }

    /** Whether the player who made a link, or connected something to it, may no longer use the network. */
    public static boolean revoked(MinecraftServer server, Network network, UUID linkedBy) {
        if (network.allows(linkedBy)) return false;
        ServerPlayer player = server.getPlayerList().getPlayer(linkedBy);
        return player != null ? !network.canLink(player) : !server.getPlayerList().isOp(new /*? if >=1.21.9 {*//*net.minecraft.server.players.NameAndId*//*?} else {*/com.mojang.authlib.GameProfile/*?}*/(linkedBy, "unknown"));
    }

    private void put(Port port, ControllerLink link) {
        links.put(port, link);
        byNetwork.computeIfAbsent(link.network(), id -> new LinkedHashSet<>()).add(port);
    }

    private void changed(Port port, UUID network) {
        setDirty();
        listener.accept(port, network);
    }

    @Override
    public @NotNull CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        links.forEach((port, link) -> {
            CompoundTag entry = new CompoundTag();
            entry.putString("dimension", port.dimension().location().toString());
            entry.putLong("pos", port.pos().asLong());
            entry.putString("type", port.type().id());
            entry.putUUID("network", link.network());
            entry.putUUID("linkedBy", link.linkedBy());
            entry.putString("mode", link.mode().getSerializedName());
            entry.putString("order", link.order().getId());
            if (link.sides() != 0) entry.putInt("sides", link.sides());
            ListTag openers = new ListTag();
            link.openers().forEach((side, player) -> {
                CompoundTag opener = new CompoundTag();
                opener.putByte("side", (byte) side.get3DDataValue());
                opener.putUUID("player", player);
                openers.add(opener);
            });
            if (!openers.isEmpty()) entry.put("openers", openers);
            list.add(entry);
        });
        tag.putInt("DataVersion", 2);
        tag.put("controllers", list);
        return tag;
    }

    /** Links saved before one block could hold several have no type, so they take the one of their network. */
    private static ControllerIndex load(MinecraftServer server, CompoundTag tag) {
        TranspoNetworks networks = TranspoNetworks.get(server);
        ControllerIndex index = new ControllerIndex();
        for (Tag element : tag.getList("controllers", Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag) element;
            ResourceLocation dimension = ResourceLocation.tryParse(entry.getString("dimension"));
            ControllerMode mode = ControllerMode.fromId(entry.getString("mode"));
            TransferOrder order = TransferOrder.fromId(entry.getString("order"));
            if (dimension == null || mode == null || order == null || !entry.hasUUID("network") || !entry.hasUUID("linkedBy")) continue;
            Network network = networks.network(entry.getUUID("network"));
            if (network == null) continue;
            GlobalPos pos = GlobalPos.of(ResourceKey.create(Registries.DIMENSION, dimension), BlockPos.of(entry.getLong("pos")));
            index.put(new Port(pos, network.getType()), new ControllerLink(entry.getUUID("network"), entry.getUUID("linkedBy"), mode, order, entry.getInt("sides"), openers(entry.getList("openers", Tag.TAG_COMPOUND))));
        }
        return index;
    }

    /** One type of one block. A universal controller has a port for each type it carries. */
    public record Port(GlobalPos block, TransferType type) {
        public static Port of(ServerLevel level, BlockPos pos, TransferType type) {
            return new Port(key(level, pos), type);
        }

        public ResourceKey<Level> dimension() {
            return block.dimension();
        }

        public BlockPos pos() {
            return block.pos();
        }
    }
}
