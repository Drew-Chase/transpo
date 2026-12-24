package com.github.drewchase.fabric.transpo.compat;

//? if >=1.20.5
/*import com.github.drewchase.fabric.transpo.Transpo;*/
import com.mojang.serialization.Dynamic;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.util.datafix.fixes.References;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
//? if >=1.20.5 {
/*import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntityType;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
*///?}

/**
 * Items in our own data. Minecraft only updates what it knows of when a world moves to a newer version, so items carry the
 * version that wrote them and go through its updates here.
 */
public final class SavedItems {
    /** 1.20.1, the only version that wrote items without their version. */
    private static final int FIRST = 3465;
    private static final String VERSION = "version";

    private SavedItems() {
    }

    private static int current() {
        return SharedConstants.getCurrentVersion()./*? if >=1.21.6 {*//*dataVersion().version*//*?} else {*/getDataVersion().getVersion/*?}*/();
    }

    public static void stamp(CompoundTag tag) {
        tag.putInt(VERSION, current());
    }

    private static int version(CompoundTag tag) {
        return tag.contains(VERSION) ? tag.getInt(VERSION) : FIRST;
    }

    public static CompoundTag save(ItemStack stack) {
        //? if >=1.20.5 {
        /*CompoundTag tag = stack.isEmpty() ? new CompoundTag() : (CompoundTag) ItemStack.CODEC.encodeStart(DataScope.ops(), stack).getOrThrow();
        *///?} else
        CompoundTag tag = stack.save(new CompoundTag());
        stamp(tag);
        return tag;
    }

    /** Empty if the item no longer exists. */
    public static ItemStack load(CompoundTag tag) {
        CompoundTag updated = update(tag, version(tag));
        //? if >=1.20.5 {
        /*return ItemStack.CODEC.parse(DataScope.ops(), updated).resultOrPartial(problem -> Transpo.LOGGER.warn("Item with unknown data: {}", problem)).orElse(ItemStack.EMPTY);
        *///?} else
        return ItemStack.of(updated);
    }

    //? if >=1.20.5 {

    /*private static @Nullable Map<String, String> blockEntities;

    /^* Minecraft's table of the block entity that belongs to each block item, with our blocks added. *^/
    public static Map<String, String> withOurBlocks(Map<String, String> vanilla) {
        if (blockEntities != null) return blockEntities;
        Map<String, String> all = new HashMap<>(vanilla);
        for (Block block : BuiltInRegistries.BLOCK) {
            ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
            if (!id.getNamespace().equals(Transpo.MOD_ID) || !(block instanceof EntityBlock)) continue;
            // Creating a block entity to ask it would fail, because items do not work yet when 26.1 updates a singleplayer world.
            for (BlockEntityType<?> type : BuiltInRegistries.BLOCK_ENTITY_TYPE) {
                if (type.isValid(block.defaultBlockState())) all.put(id.toString(), String.valueOf(BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(type)));
            }
        }
        // Some updates run before the blocks exist.
        return all.size() == vanilla.size() ? vanilla : (blockEntities = Map.copyOf(all));
    }
    *///?}

    private static CompoundTag update(CompoundTag stack, int version) {
        if (version >= current()) return stack;
        return (CompoundTag) DataFixers.getDataFixer().update(References.ITEM_STACK, new Dynamic<Tag>(NbtOps.INSTANCE, stack), version, current()).getValue();
    }

    /** Updates the ID and data of an item that is saved without a count: {@code item}, and {@code tag} or {@code components}. */
    public static CompoundTag updateKey(CompoundTag tag) {
        int version = version(tag);
        if (version >= current()) return tag;
        CompoundTag stack = new CompoundTag();
        stack.putString("id", tag.getString("item"));
        // The name of the count and its type changed together with the switch to components.
        if (version < 3820) stack.putByte("Count", (byte) 1);
        else stack.putInt("count", 1);
        for (String key : new String[]{"tag", "components"}) if (tag.contains(key)) stack.put(key, tag.get(key).copy());
        stack = update(stack, version);
        CompoundTag updated = new CompoundTag();
        updated.putString("item", stack.getString("id"));
        for (String key : new String[]{"tag", "components"}) if (stack.contains(key)) updated.put(key, stack.get(key));
        return updated;
    }

    /** The item with this ID, also if Minecraft has renamed it since. Air if there is none. */
    public static Item item(String name) {
        ResourceLocation id = ResourceLocation.tryParse(name);
        if (id == null) return Items.AIR;
        if (BuiltInRegistries.ITEM.containsKey(id)) return BuiltInRegistries.ITEM.get(id);
        Tag renamed = DataFixers.getDataFixer().update(References.ITEM_NAME, new Dynamic<Tag>(NbtOps.INSTANCE, StringTag.valueOf(id.toString())), FIRST, current()).getValue();
        id = ResourceLocation.tryParse(Vanilla.text(renamed));
        return id == null ? Items.AIR : BuiltInRegistries.ITEM.get(id);
    }
}
