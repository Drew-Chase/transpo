package com.github.drewchase.fabric.transpo.persistence;

import com.github.drewchase.fabric.transpo.compat.ModSavedData;
import com.github.drewchase.fabric.transpo.platform.Travel;
import com.github.drewchase.fabric.transpo.portal.Portal;
import com.github.drewchase.fabric.transpo.portal.PortalShape;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Every portal controller, the blocks each finished portal is made of, and where travelers came from. Travel reads only this,
 * so it works while the other end is unloaded.
 */
public class PortalIndex extends ModSavedData {
    /** Players always find their way back. Of everything else, only the latest ones do. */
    public static final int MAX_ENTITY_RETURNS = 4096;

    private final Map<GlobalPos, Portal> portals = new LinkedHashMap<>();
    private final Map<ResourceKey<Level>, Long2ObjectMap<Portal>> cells = new HashMap<>();
    private final Map<Visit, GlobalPos> playerReturns = new HashMap<>();
    private final Map<Visit, GlobalPos> entityReturns = new LinkedHashMap<>();

    public static PortalIndex get(MinecraftServer server) {
        return ModSavedData.of(server.overworld().getDataStorage(), PortalIndex::load, PortalIndex::new, "transpo_portals");
    }

    public Collection<Portal> all() {
        return Collections.unmodifiableCollection(portals.values());
    }

    public @Nullable Portal portal(GlobalPos controller) {
        return portals.get(controller);
    }

    /** The finished portal this block belongs to, as a part of its frame or as its surface. */
    public @Nullable Portal at(ResourceKey<Level> dimension, BlockPos pos) {
        Long2ObjectMap<Portal> blocks = cells.get(dimension);
        return blocks == null ? null : blocks.get(pos.asLong());
    }

    public Portal place(GlobalPos controller) {
        setDirty();
        return portals.computeIfAbsent(controller, Portal::new);
    }

    /** Forgets a portal, which must not have a shape anymore. */
    public void remove(Portal portal) {
        portals.remove(portal.controller());
        playerReturns.entrySet().removeIf(entry -> entry.getKey().exit().equals(portal.controller()) || entry.getValue().equals(portal.controller()));
        entityReturns.entrySet().removeIf(entry -> entry.getKey().exit().equals(portal.controller()) || entry.getValue().equals(portal.controller()));
        setDirty();
    }

    public void setShape(Portal portal, @Nullable PortalShape shape) {
        if (portal.shape() != null) {
            Long2ObjectMap<Portal> blocks = cells.get(portal.controller().dimension());
            for (BlockPos pos : blocks(portal.shape())) blocks.remove(pos.asLong(), portal);
        }
        portal.setShape(shape);
        if (shape != null) index(portal);
        // Portals side by side share a part of their frames, which now belongs to the other one.
        else for (Portal other : portals.values()) if (other.shape() != null && other.controller().dimension() == portal.controller().dimension()) index(other);
        setDirty();
    }

    private void index(Portal portal) {
        Long2ObjectMap<Portal> blocks = cells.computeIfAbsent(portal.controller().dimension(), key -> new Long2ObjectOpenHashMap<>());
        for (BlockPos pos : blocks(portal.shape())) blocks.putIfAbsent(pos.asLong(), portal);
    }

    private static List<BlockPos> blocks(PortalShape shape) {
        List<BlockPos> blocks = new ArrayList<>(shape.opening());
        blocks.addAll(shape.frame());
        return blocks;
    }

    public void remember(Entity traveler, GlobalPos exit, GlobalPos entrance) {
        Visit visit = new Visit(traveler.getUUID(), exit);
        if (traveler instanceof Player) {
            playerReturns.put(visit, entrance);
        } else {
            // Taken out first, so it counts as the latest again.
            entityReturns.remove(visit);
            entityReturns.put(visit, entrance);
            if (entityReturns.size() > MAX_ENTITY_RETURNS) entityReturns.remove(entityReturns.keySet().iterator().next());
        }
        setDirty();
    }

    public @Nullable GlobalPos entranceOf(Entity traveler, GlobalPos exit) {
        return (traveler instanceof Player ? playerReturns : entityReturns).get(new Visit(traveler.getUUID(), exit));
    }

    @Override
    public @NotNull CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        portals.forEach((controller, portal) -> {
            CompoundTag entry = portal.save();
            write(entry, "", controller);
            list.add(entry);
        });
        tag.putInt("DataVersion", 1);
        tag.put("portals", list);
        tag.put("players", save(playerReturns));
        tag.put("entities", save(entityReturns));
        return tag;
    }

    private static ListTag save(Map<Visit, GlobalPos> returns) {
        ListTag list = new ListTag();
        returns.forEach((visit, entrance) -> {
            CompoundTag entry = new CompoundTag();
            entry.putUUID("traveler", visit.traveler());
            write(entry, "exit_", visit.exit());
            write(entry, "entrance_", entrance);
            list.add(entry);
        });
        return list;
    }

    private static void write(CompoundTag tag, String prefix, GlobalPos pos) {
        tag.putString(prefix + "dimension", pos.dimension().location().toString());
        tag.putLong(prefix + "pos", pos.pos().asLong());
    }

    private static @Nullable GlobalPos read(CompoundTag tag, String prefix) {
        ResourceLocation dimension = ResourceLocation.tryParse(tag.getString(prefix + "dimension"));
        return dimension == null ? null : GlobalPos.of(ResourceKey.create(Registries.DIMENSION, dimension), BlockPos.of(tag.getLong(prefix + "pos")));
    }

    private static PortalIndex load(CompoundTag tag) {
        PortalIndex index = new PortalIndex();
        for (Tag element : tag.getList("portals", Tag.TAG_COMPOUND)) {
            GlobalPos controller = read((CompoundTag) element, "");
            if (controller == null) continue;
            Portal portal = Portal.load(controller, (CompoundTag) element);
            index.portals.put(controller, portal);
            if (portal.shape() != null) index.index(portal);
        }
        load(tag.getList("players", Tag.TAG_COMPOUND), index.playerReturns);
        load(tag.getList("entities", Tag.TAG_COMPOUND), index.entityReturns);
        return index;
    }

    private static void load(ListTag list, Map<Visit, GlobalPos> returns) {
        for (Tag element : list) {
            CompoundTag entry = (CompoundTag) element;
            GlobalPos exit = read(entry, "exit_");
            GlobalPos entrance = read(entry, "entrance_");
            if (exit != null && entrance != null && entry.hasUUID("traveler")) returns.put(new Visit(entry.getUUID("traveler"), exit), entrance);
        }
    }

    private record Visit(UUID traveler, GlobalPos exit) {
    }
}
