package com.github.drewchase.fabric.transpo.persistence;

import com.github.drewchase.fabric.transpo.transfer.Network;
import com.github.drewchase.fabric.transpo.transfer.NetworkStats;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class TranspoNetworks extends SavedData {
    private final Map<UUID, Network> networks = new HashMap<>();
    private final NetworkStats stats = new NetworkStats();

    public static TranspoNetworks get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(TranspoNetworks::load, TranspoNetworks::new, "transpo_networks");
    }

    public @Nullable Network network(UUID id) {
        return networks.get(id);
    }

    public Collection<Network> all() {
        return Collections.unmodifiableCollection(networks.values());
    }

    public int size() {
        return networks.size();
    }

    public NetworkStats stats() {
        return stats;
    }

    public void add(Network network) {
        networks.put(network.getId(), network);
        setDirty();
    }

    public void update(MinecraftServer server, Network network, String name, Item icon, DyeColor color, boolean isPublic) {
        network.set(name, icon, color, isPublic);
        unlinkRevoked(server, network);
        setDirty();
    }

    public void delete(MinecraftServer server, Network network) {
        ControllerIndex.get(server).unlinkAll(network.getId());
        BatteryIndex.get(server).unlinkAll(network.getId());
        networks.remove(network.getId());
        stats.remove(network.getId());
        setDirty();
    }

    public boolean addMember(Network network, UUID player, String name) {
        boolean added = network.addMember(player, name);
        if (added) setDirty();
        return added;
    }

    public void removeMember(MinecraftServer server, Network network, UUID player) {
        if (!network.removeMember(player)) return;
        unlinkRevoked(server, network);
        setDirty();
    }

    private static void unlinkRevoked(MinecraftServer server, Network network) {
        ControllerIndex.get(server).unlinkRevoked(server, network);
        BatteryIndex.get(server).unlinkRevoked(server, network);
    }

    @Override
    public @NotNull CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        for (Network network : networks.values()) {
            list.add(network.save());
        }
        tag.putInt("DataVersion", 2);
        tag.put("networks", list);
        return tag;
    }

    public static TranspoNetworks load(CompoundTag tag) {
        TranspoNetworks networks = new TranspoNetworks();
        for (Tag networkTag : tag.getList("networks", Tag.TAG_COMPOUND)) {
            Network network = Network.load((CompoundTag) networkTag);
            if (network != null) networks.networks.put(network.getId(), network);
        }
        return networks;
    }
}
