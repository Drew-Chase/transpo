package com.github.drewchase.fabric.transpo.persistence;

import com.github.drewchase.fabric.transpo.compat.StackData;
import com.github.drewchase.fabric.transpo.compat.ModSavedData;
import com.github.drewchase.fabric.transpo.persistence.ControllerIndex.Port;
import com.github.drewchase.fabric.transpo.transfer.Network;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
//? if >=1.20.5 {
/*import net.minecraft.util.StringUtil;
*///?} else
import net.minecraft.SharedConstants;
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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.NotNull;

import java.util.HashMap;
import java.util.Map;

/**
 * The names of nodes, which are the blocks linked to a network. A name belongs to the block, so it goes when the block
 * does, and unloaded nodes have theirs too.
 */
public class NodeIndex extends ModSavedData {
    private static final String TAG = "NodeName";

    private final Map<GlobalPos, String> names = new HashMap<>();
    /** What clients call a node, because not everyone may see its position. Not saved. */
    private final Object2IntMap<Port> ids = new Object2IntOpenHashMap<>();
    private int nextId = 1;

    public static NodeIndex get(MinecraftServer server) {
        return ModSavedData.of(server.overworld(), NodeIndex::load, NodeIndex::new, "transpo_nodes");
    }

    /** Empty for a node without a name. */
    public String name(GlobalPos pos) {
        return names.getOrDefault(pos, "");
    }

    public void rename(GlobalPos pos, String name) {
        String cleaned = /*? if >=1.20.5 {*//*StringUtil*//*?} else {*/SharedConstants/*?}*/.filterText(name).strip();
        if (cleaned.length() > Network.MAX_NAME_LENGTH) cleaned = cleaned.substring(0, Network.MAX_NAME_LENGTH).strip();
        if (cleaned.isEmpty()) names.remove(pos);
        else names.put(pos, cleaned);
        setDirty();
    }

    /** The name of joined batteries, which all of them have. */
    public String name(BatteryIndex.Group group) {
        for (GlobalPos pos : group.members()) if (!name(pos).isEmpty()) return name(pos);
        return "";
    }

    /** Gives joined batteries one name: the one given, or the one that some of them have. */
    public void unify(BatteryIndex.Group group, String name) {
        String shared = name.isEmpty() ? name(group) : name;
        if (!shared.isEmpty()) rename(group, shared);
    }

    public void rename(BatteryIndex.Group group, String name) {
        group.members().forEach(pos -> rename(pos, name));
    }

    public int id(Port port) {
        int id = ids.getInt(port);
        if (id != 0) return id;
        ids.put(port, nextId);
        return nextId++;
    }

    /** Names a block that was just placed after its item: the name from an anvil, or the one it had before. */
    public static void place(ServerLevel level, BlockPos pos, ItemStack stack) {
        CompoundTag tag = StackData.block(stack);
        String name = StackData.named(stack) ? stack.getHoverName().getString() : tag == null ? "" : tag.getString(TAG);
        if (!name.isEmpty()) get(level.getServer()).rename(ControllerIndex.key(level, pos), name);
    }

    /** Writes the name for the item the block drops. */
    public static void write(Level level, BlockPos pos, CompoundTag tag) {
        if (!(level instanceof ServerLevel server)) return;
        String name = get(server.getServer()).name(ControllerIndex.key(server, pos));
        if (!name.isEmpty()) tag.putString(TAG, name);
    }

    public static void remove(ServerLevel level, BlockPos pos) {
        NodeIndex index = get(level.getServer());
        if (index.names.remove(ControllerIndex.key(level, pos)) != null) index.setDirty();
    }

    public static String nameOf(CompoundTag tag) {
        return tag.getString(TAG);
    }

    @Override
    public @NotNull CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        names.forEach((pos, name) -> {
            CompoundTag entry = new CompoundTag();
            entry.putString("dimension", pos.dimension().location().toString());
            entry.putLong("pos", pos.pos().asLong());
            entry.putString("name", name);
            list.add(entry);
        });
        tag.putInt("DataVersion", 1);
        tag.put("nodes", list);
        return tag;
    }

    private static NodeIndex load(CompoundTag tag) {
        NodeIndex index = new NodeIndex();
        for (Tag element : tag.getList("nodes", Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag) element;
            ResourceLocation dimension = ResourceLocation.tryParse(entry.getString("dimension"));
            if (dimension != null) index.names.put(GlobalPos.of(ResourceKey.create(Registries.DIMENSION, dimension), BlockPos.of(entry.getLong("pos"))), entry.getString("name"));
        }
        return index;
    }
}
