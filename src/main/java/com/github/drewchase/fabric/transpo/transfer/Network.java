package com.github.drewchase.fabric.transpo.transfer;

import com.github.drewchase.fabric.transpo.persistence.TranspoNetworks;
import net.minecraft.nbt.CompoundTag;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

public class Network {
    public static final int MAX_NAME_LENGTH = 32;
    private final UUID id;
    private String name;
    private final UUID owner;

    protected Network(UUID id, String name, UUID owner) {
        this.id = id;
        this.setName(name);
        this.owner = owner;
    }

    public static Network create(String name, UUID owner) {
        return new Network(UUID.randomUUID(), name, owner);
    }

    public UUID getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public UUID getOwner() {
        return owner;
    }

    /**
     * This saves the name of the network in memory only, use {@link TranspoNetworks#rename(UUID, String)} to save the name to disk.
     * @param name The new name of the network.
     */
    public void setName(String name) {
        if (name.length() > MAX_NAME_LENGTH) name = name.substring(0, MAX_NAME_LENGTH);
        this.name = name;
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putUUID("id", id);
        tag.putString("name", name);
        tag.putUUID("owner", owner);
        return tag;
    }

    public static @Nullable Network load(CompoundTag tag) {
        if (tag != null && tag.hasUUID("id") && tag.contains("name", CompoundTag.TAG_STRING) && tag.hasUUID("owner"))
            return new Network(tag.getUUID("id"), tag.getString("name"), tag.getUUID("owner"));
        return null;
    }

}
