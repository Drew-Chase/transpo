package com.github.drewchase.fabric.transpo.transfer;

import com.github.drewchase.fabric.transpo.compat.Vanilla;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

public record Access(UUID owner, String ownerName, boolean isPublic, Map<UUID, String> members) {
    public static Access of(Player owner) {
        return new Access(owner.getUUID(), owner.getScoreboardName(), true, Map.of());
    }

    public boolean allows(Player player) {
        return isPublic || members.containsKey(player.getUUID()) || canEdit(player);
    }

    public boolean canEdit(Player player) {
        return owner.equals(player.getUUID()) || Vanilla.operator(player);
    }

    public Access withPublic(boolean isPublic) {
        return new Access(owner, ownerName, isPublic, members);
    }

    public Access withMember(UUID player, String name) {
        Map<UUID, String> added = new LinkedHashMap<>(members);
        added.put(player, name);
        return new Access(owner, ownerName, isPublic, added);
    }

    public Access withoutMember(UUID player) {
        Map<UUID, String> remaining = new LinkedHashMap<>(members);
        remaining.remove(player);
        return new Access(owner, ownerName, isPublic, remaining);
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putUUID("owner", owner);
        tag.putString("ownerName", ownerName);
        tag.putBoolean("public", isPublic);
        ListTag list = new ListTag();
        members.forEach((id, name) -> {
            CompoundTag member = new CompoundTag();
            member.putUUID("id", id);
            member.putString("name", name);
            list.add(member);
        });
        tag.put("members", list);
        return tag;
    }

    public static @Nullable Access load(CompoundTag tag) {
        if (!tag.hasUUID("owner")) return null;
        Map<UUID, String> members = new LinkedHashMap<>();
        for (Tag element : tag.getList("members", Tag.TAG_COMPOUND)) {
            CompoundTag member = (CompoundTag) element;
            if (member.hasUUID("id")) members.put(member.getUUID("id"), member.getString("name"));
        }
        return new Access(tag.getUUID("owner"), tag.getString("ownerName"), tag.getBoolean("public"), members);
    }
}
