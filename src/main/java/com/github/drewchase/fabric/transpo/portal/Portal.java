package com.github.drewchase.fabric.transpo.portal;

import com.github.drewchase.fabric.transpo.compat.Vanilla;
import com.github.drewchase.fabric.transpo.config.Settings;
import com.github.drewchase.fabric.transpo.transfer.Access;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashSet;
import java.util.Set;

/** What is saved about one portal controller. It stays when the frame breaks, and moves into the item with the block. */
public final class Portal {
    /** What a portal looks like until it is linked or gets a color. */
    public static final DyeColor DEFAULT_COLOR = DyeColor.PURPLE;


    private final GlobalPos controller;
    private final Set<ResourceLocation> blocked = new LinkedHashSet<>();
    private @Nullable PortalShape shape;
    private @Nullable DyeColor color;
    private boolean colorChosen;
    private Allowed allowed = Allowed.BOTH;
    private Routing routing = Routing.SHARED;
    private @Nullable GlobalPos target;
    private int delay = Settings.PORTAL_DELAY.asInt();
    private int cooldown = Settings.PORTAL_COOLDOWN.asInt();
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

    /** What stands for this portal, on the surface of those that lead here. Null until {@link PortalSystem#color} gives it one. */
    public @Nullable DyeColor color() {
        return color;
    }

    /** Sets what a player chose. Null lets the game choose. */
    public void setColor(@Nullable DyeColor color) {
        this.color = color;
        colorChosen = color != null;
    }

    void assignColor(DyeColor color) {
        this.color = color;
        colorChosen = false;
    }

    public boolean isColorChosen() {
        return colorChosen;
    }

    public Allowed allowed() {
        return allowed;
    }

    public void setAllowed(Allowed allowed) {
        this.allowed = allowed;
    }

    public Routing routing() {
        return routing;
    }

    public void setRouting(Routing routing) {
        this.routing = routing;
    }

    /** The controller of the portal picked for {@link Routing#PICKED}. It may be gone: {@link PortalSystem#picked} knows. */
    public @Nullable GlobalPos target() {
        return target;
    }

    public void setTarget(@Nullable GlobalPos target) {
        this.target = target;
    }

    /** The seconds travelers stay in this portal before it takes them. */
    public int delay() {
        return Math.min(delay, Settings.PORTAL_MAX_DELAY.asInt());
    }

    /** The seconds until any portal takes someone again who used this one. */
    public int cooldown() {
        return Math.min(cooldown, Settings.PORTAL_MAX_COOLDOWN.asInt());
    }

    public void setTimes(int delay, int cooldown) {
        this.delay = Vanilla.clamp(delay, 0, Settings.PORTAL_MAX_DELAY.asInt());
        this.cooldown = Vanilla.clamp(cooldown, 0, Settings.PORTAL_MAX_COOLDOWN.asInt());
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
        if (color != null) {
            tag.putString("color", color.getName());
            tag.putBoolean("colorChosen", colorChosen);
        }
        tag.putString("allowed", allowed.id());
        tag.putString("routing", routing.id());
        if (target != null) {
            tag.putString("targetWorld", target.dimension().location().toString());
            tag.putLong("target", target.pos().asLong());
        }
        tag.putInt("delay", delay);
        tag.putInt("cooldown", cooldown);
        ListTag types = new ListTag();
        for (ResourceLocation type : blocked) types.add(StringTag.valueOf(type.toString()));
        tag.put("blocked", types);
        if (access != null) tag.put("access", access.save());
        return tag;
    }

    public void loadSettings(CompoundTag tag) {
        color = tag.contains("color") ? DyeColor.byName(tag.getString("color"), null) : null;
        colorChosen = color != null && (!tag.contains("colorChosen") || tag.getBoolean("colorChosen"));
        allowed = Allowed.fromId(tag.getString("allowed"));
        routing = Routing.fromId(tag.getString("routing"));
        ResourceLocation world = tag.contains("target") ? ResourceLocation.tryParse(tag.getString("targetWorld")) : null;
        target = world == null ? null : GlobalPos.of(ResourceKey.create(Registries.DIMENSION, world), BlockPos.of(tag.getLong("target")));
        // Not limited here, so a higher limit brings back what a player chose.
        delay = Math.max(0, tag.contains("delay") ? tag.getInt("delay") : Settings.PORTAL_DELAY.asInt());
        cooldown = Math.max(0, tag.contains("cooldown") ? tag.getInt("cooldown") : Settings.PORTAL_COOLDOWN.asInt());
        blocked.clear();
        for (Tag element : tag.getList("blocked", Tag.TAG_STRING)) {
            ResourceLocation type = ResourceLocation.tryParse(Vanilla.text(element));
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
