package com.github.drewchase.fabric.transpo.persistence;

import com.github.drewchase.fabric.transpo.compat.ModSavedData;
import com.github.drewchase.fabric.transpo.transfer.ControllerLink;
import com.github.drewchase.fabric.transpo.transfer.ControllerMode;
import com.github.drewchase.fabric.transpo.transfer.Network;
import com.github.drewchase.fabric.transpo.transfer.TransferOrder;
import com.github.drewchase.fabric.transpo.transfer.TransferType;
import net.minecraft.core.BlockPos;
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
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;

public class ControllerIndex extends ModSavedData {
    private final Map<Port, ControllerLink> links = new HashMap<>();
    private final Map<UUID, Set<Port>> byNetwork = new HashMap<>();
    private BiConsumer<Port, UUID> listener = (pos, network) -> {
    };

    public static ControllerIndex get(MinecraftServer server) {
        return ModSavedData.of(server.overworld().getDataStorage(), tag -> load(server, tag), ControllerIndex::new, "transpo_controllers");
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

    public void unlinkAll(UUID network) {
        List.copyOf(controllers(network)).forEach(this::unlink);
    }

    public void unlinkRevoked(MinecraftServer server, Network network) {
        for (Port port : List.copyOf(controllers(network.getId()))) {
            if (revoked(server, network, links.get(port).linkedBy())) unlink(port);
        }
    }

    /** Whether the player who made a link may no longer use the network. */
    static boolean revoked(MinecraftServer server, Network network, UUID linkedBy) {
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
            index.put(new Port(pos, network.getType()), new ControllerLink(entry.getUUID("network"), entry.getUUID("linkedBy"), mode, order));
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
