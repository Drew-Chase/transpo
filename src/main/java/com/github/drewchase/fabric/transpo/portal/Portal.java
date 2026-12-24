package com.github.drewchase.fabric.transpo.portal;

import com.github.drewchase.fabric.transpo.transfer.Access;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashSet;
import java.util.Set;

/** What is saved about one portal controller. It stays when the frame breaks, and moves into the item with the block. */
public final class Portal {
    /** What an unlinked portal without a color of its own looks like. */
    public static final DyeColor DEFAULT_COLOR = DyeColor.PURPLE;

    private final GlobalPos controller;
    private final Set<ResourceLocation> blocked = new LinkedHashSet<>();
    private @Nullable PortalShape shape;
    private @Nullable DyeColor color;
    private Allowed allowed = Allowed.BOTH;
    private @Nullable Access access;
    private @Nullable Trip lastTrip;
    /** The color its surface was last painted in. Not saved. */
    @Nullable DyeColor painted;

    public Portal(GlobalPos controller) {
        this.controller = controller;
    }

    public GlobalPos controller() {
        return controller;
    }

    /** Null while the frame is not complete. Set through {@link com.github.drewchase.fabric.transpo.persistence.PortalIndex}. */
    public @Nullable PortalShape shape() {
        return shape;
    }

    public void setShape(@Nullable PortalShape shape) {
        this.shape = shape;
    }

    /** Null to follow the color of the destination. */
    public @Nullable DyeColor color() {
        return color;
    }

    public void setColor(@Nullable DyeColor color) {
        this.color = color;
    }

    public Allowed allowed() {
        return allowed;
    }

    public void setAllowed(Allowed allowed) {
        this.allowed = allowed;
    }

    public Set<ResourceLocation> blocked() {
        return blocked;
    }

    /** Null for a portal no player placed, which anyone may change. */
    public @Nullable Access access() {
        return access;
    }

    public void setAccess(@Nullable Access access) {
        this.access = access;
    }

    public boolean canUse(Player player) {
        return access == null || access.allows(player);
    }

    public @Nullable Trip lastTrip() {
        return lastTrip;
    }

    public void setLastTrip(Trip trip) {
        lastTrip = trip;
    }

    public boolean admits(Entity entity) {
        if (entity instanceof Player) return allowed != Allowed.ENTITIES;
        return allowed != Allowed.PLAYERS && !blocked.contains(BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()));
    }

    /** The settings, for the save and for the item. */
    public CompoundTag saveSettings() {
        CompoundTag tag = new CompoundTag();
        if (color != null) tag.putString("color", color.getName());
        tag.putString("allowed", allowed.id());
        ListTag types = new ListTag();
        for (ResourceLocation type : blocked) types.add(StringTag.valueOf(type.toString()));
        tag.put("blocked", types);
        if (access != null) tag.put("access", access.save());
        return tag;
    }

    public void loadSettings(CompoundTag tag) {
        color = tag.contains("color") ? DyeColor.byName(tag.getString("color"), null) : null;
        allowed = Allowed.fromId(tag.getString("allowed"));
        blocked.clear();
        for (Tag element : tag.getList("blocked", Tag.TAG_STRING)) {
            ResourceLocation type = ResourceLocation.tryParse(element.getAsString());
            if (type != null) blocked.add(type);
        }
        access = Access.load(tag.getCompound("access"));
    }

    public CompoundTag save() {
        CompoundTag tag = saveSettings();
        if (shape != null) tag.put("shape", shape.save());
        if (lastTrip != null) {
            tag.putString("lastTraveler", lastTrip.traveler());
            tag.putLong("lastTime", lastTrip.time());
            tag.putBoolean("lastArrival", lastTrip.arrival());
        }
        return tag;
    }

    public static Portal load(GlobalPos controller, CompoundTag tag) {
        Portal portal = new Portal(controller);
        portal.loadSettings(tag);
        if (tag.contains("shape")) portal.shape = PortalShape.load(tag.getCompound("shape"), controller.pos());
        if (tag.contains("lastTraveler")) portal.lastTrip = new Trip(tag.getString("lastTraveler"), tag.getLong("lastTime"), tag.getBoolean("lastArrival"));
        return portal;
    }

    /** The last one to pass, and the game time it did. */
    public record Trip(String traveler, long time, boolean arrival) {
    }
}
