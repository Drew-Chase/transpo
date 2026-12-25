package com.github.drewchase.fabric.transpo.transfer;

import com.github.drewchase.fabric.transpo.compat.Vanilla;
import com.github.drewchase.fabric.transpo.config.Settings;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

public class Network {
    public static final int MAX_NAME_LENGTH = 32;

    private final UUID id;
    private UUID owner;
    private String ownerName;
    private final TransferType type;
    private final Map<UUID, String> members = new LinkedHashMap<>();
    private String name;
    private Item icon;
    private DyeColor color;
    private boolean isPublic;

    private Network(UUID id, UUID owner, String ownerName, TransferType type, String name, Item icon, DyeColor color, boolean isPublic) {
        this.id = id;
        this.owner = owner;
        this.ownerName = ownerName;
        this.type = type;
        set(name, icon, color, isPublic);
    }

    public static Network create(Player owner, TransferType type, String name, Item icon, DyeColor color, boolean isPublic) {
        return new Network(UUID.randomUUID(), owner.getUUID(), owner.getScoreboardName(), type, name, icon, color, isPublic);
    }

    public void set(String name, Item icon, DyeColor color, boolean isPublic) {
        this.name = name.length() > MAX_NAME_LENGTH ? name.substring(0, MAX_NAME_LENGTH) : name;
        this.icon = icon == Items.AIR ? Items.ENDER_PEARL : icon;
        this.color = color;
        this.isPublic = isPublic;
    }

    public boolean addMember(UUID player, String playerName) {
        if (player.equals(owner) || members.size() >= Settings.NETWORK_PLAYERS.get()) return false;
        return members.putIfAbsent(player, playerName) == null;
    }

    /** The former owner becomes a member, so nothing they linked is lost, even if there are more members than allowed then. */
    public void setOwner(UUID player, String playerName) {
        members.remove(player);
        members.put(owner, ownerName);
        owner = player;
        ownerName = playerName;
    }

    public boolean removeMember(UUID player) {
        return members.remove(player) != null;
    }

    public boolean allows(UUID player) {
        return isPublic || isMember(player);
    }

    /** Whether the player belongs to the network, which being public does not make everyone. */
    public boolean isMember(UUID player) {
        return owner.equals(player) || members.containsKey(player);
    }

    public boolean canLink(Player player) {
        return allows(player.getUUID()) || Vanilla.operator(player);
    }

    public boolean canEdit(Player player) {
        return owner.equals(player.getUUID()) || Vanilla.operator(player);
    }

    public UUID getId() {
        return id;
    }

    public UUID getOwner() {
        return owner;
    }

    public String getOwnerName() {
        return ownerName;
    }

    public TransferType getType() {
        return type;
    }

    public String getName() {
        return name;
    }

    public Item getIcon() {
        return icon;
    }

    public DyeColor getColor() {
        return color;
    }

    public boolean isPublic() {
        return isPublic;
    }

    public Map<UUID, String> getMembers() {
        return Collections.unmodifiableMap(members);
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putUUID("id", id);
        tag.putUUID("owner", owner);
        tag.putString("ownerName", ownerName);
        tag.putString("type", type.id());
        tag.putString("name", name);
        tag.putString("icon", BuiltInRegistries.ITEM.getKey(icon).toString());
        tag.putString("color", color.getName());
        tag.putBoolean("public", isPublic);
        ListTag memberList = new ListTag();
        members.forEach((memberId, memberName) -> {
            CompoundTag member = new CompoundTag();
            member.putUUID("id", memberId);
            member.putString("name", memberName);
            memberList.add(member);
        });
        tag.put("members", memberList);
        return tag;
    }

    public static @Nullable Network load(CompoundTag tag) {
        if (!tag.hasUUID("id") || tag.getString("name").isEmpty() || !tag.hasUUID("owner")) return null;
        ResourceLocation iconId = ResourceLocation.tryParse(tag.getString("icon"));
        Network network = new Network(
                tag.getUUID("id"),
                tag.getUUID("owner"),
                tag.getString("ownerName"),
                TransferType.fromId(tag.getString("type")),
                tag.getString("name"),
                iconId == null ? Items.AIR : BuiltInRegistries.ITEM.get(iconId),
                DyeColor.byName(tag.getString("color"), DyeColor.WHITE),
                !tag.contains("public") || tag.getBoolean("public")
        );
        for (Tag entry : tag.getList("members", Tag.TAG_COMPOUND)) {
            CompoundTag member = (CompoundTag) entry;
            if (member.hasUUID("id")) network.members.put(member.getUUID("id"), member.getString("name"));
        }
        return network;
    }
}
