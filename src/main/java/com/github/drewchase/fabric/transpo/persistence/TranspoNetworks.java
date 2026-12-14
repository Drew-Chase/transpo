package com.github.drewchase.fabric.transpo.persistence;

import com.github.drewchase.fabric.transpo.transfer.Network;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.NotNull;

import java.util.*;

public class TranspoNetworks extends SavedData {
    private final Map<UUID, Network> networks = new HashMap<>();

    public Network createNetwork(String name, UUID owner) {
        Network network = Network.create(name, owner);
        networks.put(network.getId(), network);
        setDirty();
        return network;
    }

    @Override
    public @NotNull CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        for (Network network : networks.values()) {
            list.add(network.save());
        }
        CompoundTag value = new CompoundTag();
        value.putInt("DataVersion", 1);
        value.put("networks", list);
        return value;
    }

    public static TranspoNetworks load(CompoundTag tag) {
        ListTag list = tag.getList("networks", Tag.TAG_COMPOUND);
        TranspoNetworks networks = new TranspoNetworks();
        for (Tag networkTag : list) {
            Network network = Network.load((CompoundTag) networkTag);
            if (network != null) networks.networks.put(network.getId(), network);
        }
        return networks;
    }

    public void rename(UUID id, String name) {
        Network network = networks.get(id);
        if (network != null) {
            network.setName(name);
            setDirty();
        }
    }

    public Collection<Network> all() {
        return Collections.unmodifiableCollection(networks.values());
    }
    public int size(){
        return networks.size();
    }

    public static TranspoNetworks get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(TranspoNetworks::load, TranspoNetworks::new, "transpo_networks");
    }
}
