package com.github.drewchase.fabric.transpo.storage;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;

/** An item with its data, without a count. Never changes, so it works as a key. */
public final class ItemKey {
    public static final ItemKey BLANK = new ItemKey(Items.AIR, null);

    private final Item item;
    private final @Nullable CompoundTag data;
    private final int hash;

    private ItemKey(Item item, @Nullable CompoundTag data) {
        this.item = item;
        this.data = data;
        hash = 31 * item.hashCode() + Objects.hashCode(data);
    }

    /** The data must not change afterwards. */
    static ItemKey of(Item item, @Nullable CompoundTag data) {
        return item == Items.AIR ? BLANK : new ItemKey(item, data);
    }

    public static ItemKey of(Item item) {
        return of(item, null);
    }

    public static ItemKey of(ItemStack stack) {
        return stack.isEmpty() ? BLANK : of(stack.getItem(), stack.getTag() == null ? null : stack.getTag().copy());
    }

    public Item getItem() {
        return item;
    }

    public @Nullable CompoundTag data() {
        return data;
    }

    public boolean isBlank() {
        return this == BLANK;
    }

    /** Whether a stack consists of this. */
    public boolean matches(ItemStack stack) {
        return !stack.isEmpty() && stack.getItem() == item && Objects.equals(stack.getTag(), data);
    }

    public ItemStack toStack(int count) {
        if (isBlank()) return ItemStack.EMPTY;
        ItemStack stack = new ItemStack(item, count);
        if (data != null) stack.setTag(data.copy());
        return stack;
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putString("item", BuiltInRegistries.ITEM.getKey(item).toString());
        if (data != null) tag.put("tag", data.copy());
        return tag;
    }

    /** Blank if the item no longer exists. */
    public static ItemKey load(CompoundTag tag) {
        ResourceLocation id = ResourceLocation.tryParse(tag.getString("item"));
        return id == null ? BLANK : of(BuiltInRegistries.ITEM.get(id), tag.contains("tag") ? tag.getCompound("tag").copy() : null);
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof ItemKey key && hash == key.hash && item == key.item && Objects.equals(data, key.data);
    }

    @Override
    public int hashCode() {
        return hash;
    }

    @Override
    public String toString() {
        return item + (data == null ? "" : data.toString());
    }
}
