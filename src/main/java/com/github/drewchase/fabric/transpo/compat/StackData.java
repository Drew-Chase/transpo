package com.github.drewchase.fabric.transpo.compat;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntityType;
import org.jetbrains.annotations.Nullable;
//? if >=1.20.5 {
/*import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.item.component.CustomData;
*///?}

/** Our data on item stacks. */
public final class StackData {
    private StackData() {
    }

    /** What the block of an item will hold once it is placed. Must not be changed. */
    public static @Nullable CompoundTag block(ItemStack stack) {
        //? if >=1.20.5 {
        /*var data = stack.get(DataComponents.BLOCK_ENTITY_DATA);
        return data == null ? null : data./^? if >=1.21.9 {^//^copyTagWithoutId^//^?} else {^/copyTag/^?}^/();
        *///?} else
        return BlockItem.getBlockEntityData(stack);
    }

    /** Sets what the block of an item will hold once it is placed, in the same form as a dropped one, so that both stack. */
    public static void setBlock(ItemStack stack, BlockEntityType<?> type, CompoundTag tag) {
        //? if >=1.20.5 {
        /*tag.putString("id", String.valueOf(net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(type)));
        stack.set(DataComponents.BLOCK_ENTITY_DATA, /^? if >=1.21.9 {^//^net.minecraft.world.item.component.TypedEntityData.of(type, tag)^//^?} else {^/CustomData.of(tag)/^?}^/);
        *///?} else
        stack.addTagElement("BlockEntityTag", tag);
    }

    /** The value of a block state property that the item keeps, or nothing. */
    public static String property(ItemStack stack, String name) {
        //? if >=1.20.5 {
        /*return stack.getOrDefault(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY).properties().getOrDefault(name, "");
        *///?} else {
        CompoundTag state = stack.getTagElement(BlockItem.BLOCK_STATE_TAG);
        return state == null ? "" : state.getString(name);
        //?}
    }

    /** A copy of the data that belongs to the item itself. */
    public static CompoundTag custom(ItemStack stack) {
        //? if >=1.20.5 {
        /*return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        *///?} else
        return stack.getTag() == null ? new CompoundTag() : stack.getTag().copy();
    }

    public static void setCustom(ItemStack stack, CompoundTag tag) {
        //? if >=1.20.5 {
        /*CustomData.set(DataComponents.CUSTOM_DATA, stack, tag);
        *///?} else
        stack.setTag(tag.isEmpty() ? null : tag);
    }

    /** Whether a player named the item. */
    public static boolean named(ItemStack stack) {
        //? if >=1.20.5 {
        /*return stack.has(DataComponents.CUSTOM_NAME);
        *///?} else
        return stack.hasCustomHoverName();
    }

    /** Moves everything one stack holds to another item. */
    public static void copy(ItemStack from, ItemStack to) {
        //? if >=1.20.5 {
        /*to.applyComponents(from.getComponentsPatch());
        *///?} else
        if (from.getTag() != null) to.setTag(from.getTag().copy());
    }
}
