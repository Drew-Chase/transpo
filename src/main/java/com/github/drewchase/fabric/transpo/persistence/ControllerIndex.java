package com.github.drewchase.fabric.transpo.persistence;

import com.github.drewchase.fabric.transpo.transfer.ControllerLink;
import com.github.drewchase.fabric.transpo.transfer.ControllerMode;
import com.github.drewchase.fabric.transpo.transfer.Network;
import com.github.drewchase.fabric.transpo.transfer.TransferOrder;
import com.mojang.authlib.GameProfile;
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
import net.minecraft.world.level.saveddata.SavedData;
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

public class ControllerIndex extends SavedData {
    private final Map<GlobalPos, ControllerLink> links = new HashMap<>();
    private final Map<UUID, Set<GlobalPos>> byNetwork = new HashMap<>();
    private BiConsumer<GlobalPos, UUID> listener = (pos, network) -> {
    };

    public static ControllerIndex get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(ControllerIndex::load, ControllerIndex::new, "transpo_controllers");
    }

    public static GlobalPos key(ServerLevel level, BlockPos pos) {
        return GlobalPos.of(level.dimension(), pos.immutable());
    }

    public @Nullable ControllerLink get(GlobalPos pos) {
        return links.get(pos);
    }

    public void setListener(BiConsumer<GlobalPos, UUID> listener) {
        this.listener = listener;
    }

    public Set<GlobalPos> positions() {
        return Collections.unmodifiableSet(links.keySet());
    }

    public Set<GlobalPos> controllers(UUID network) {
        return Collections.unmodifiableSet(byNetwork.getOrDefault(network, Set.of()));
    }

    public int count(UUID network, ControllerMode mode) {
        int count = 0;
        for (GlobalPos pos : controllers(network)) {
            if (links.get(pos).mode() == mode) count++;
        }
        return count;
    }

    public void link(GlobalPos pos, ControllerLink link) {
        unlink(pos);
        put(pos, link);
        changed(pos, link.network());
    }

    public void unlink(GlobalPos pos) {
        ControllerLink removed = links.remove(pos);
        if (removed == null) return;
        Set<GlobalPos> positions = byNetwork.get(removed.network());
        positions.remove(pos);
        if (positions.isEmpty()) byNetwork.remove(removed.network());
        changed(pos, removed.network());
    }

    public void setMode(GlobalPos pos, ControllerMode mode) {
        ControllerLink link = links.get(pos);
        if (link == null || link.mode() == mode) return;
        links.put(pos, link.withMode(mode));
        changed(pos, link.network());
    }

    public void setOrder(GlobalPos pos, TransferOrder order) {
        ControllerLink link = links.get(pos);
        if (link == null || link.order() == order) return;
        links.put(pos, link.withOrder(order));
        changed(pos, link.network());
    }

    public void unlinkAll(UUID network) {
        List.copyOf(controllers(network)).forEach(this::unlink);
    }

    public void unlinkRevoked(MinecraftServer server, Network network) {
        for (GlobalPos pos : List.copyOf(controllers(network.getId()))) {
            if (revoked(server, network, links.get(pos).linkedBy())) unlink(pos);
        }
    }

    /** Whether the player who made a link may no longer use the network. */
    static boolean revoked(MinecraftServer server, Network network, UUID linkedBy) {
        if (network.allows(linkedBy)) return false;
        ServerPlayer player = server.getPlayerList().getPlayer(linkedBy);
        return player != null ? !network.canLink(player) : !server.getPlayerList().isOp(new GameProfile(linkedBy, "unknown"));
    }

    private void put(GlobalPos pos, ControllerLink link) {
        links.put(pos, link);
        byNetwork.computeIfAbsent(link.network(), id -> new LinkedHashSet<>()).add(pos);
    }

    private void changed(GlobalPos pos, UUID network) {
        setDirty();
        listener.accept(pos, network);
    }

    @Override
    public @NotNull CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        links.forEach((pos, link) -> {
            CompoundTag entry = new CompoundTag();
            entry.putString("dimension", pos.dimension().location().toString());
            entry.putLong("pos", pos.pos().asLong());
            entry.putUUID("network", link.network());
            entry.putUUID("linkedBy", link.linkedBy());
            entry.putString("mode", link.mode().getSerializedName());
            entry.putString("order", link.order().getId());
            list.add(entry);
        });
        tag.putInt("DataVersion", 1);
        tag.put("controllers", list);
        return tag;
    }

    public static ControllerIndex load(CompoundTag tag) {
        ControllerIndex index = new ControllerIndex();
        for (Tag element : tag.getList("controllers", Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag) element;
            ResourceLocation dimension = ResourceLocation.tryParse(entry.getString("dimension"));
            ControllerMode mode = ControllerMode.fromId(entry.getString("mode"));
            TransferOrder order = TransferOrder.fromId(entry.getString("order"));
            if (dimension == null || mode == null || order == null || !entry.hasUUID("network") || !entry.hasUUID("linkedBy")) continue;
            GlobalPos pos = GlobalPos.of(ResourceKey.create(Registries.DIMENSION, dimension), BlockPos.of(entry.getLong("pos")));
            index.put(pos, new ControllerLink(entry.getUUID("network"), entry.getUUID("linkedBy"), mode, order));
        }
        return index;
    }
}
