package com.github.drewchase.fabric.transpo.storage;

import com.github.drewchase.fabric.transpo.compat.SavedItems;
import com.github.drewchase.fabric.transpo.compat.ItemData;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;

/** An item with its data, without a count. Never changes, so it works as a key. */
public final class ItemKey {
    public static final ItemKey BLANK = new ItemKey(Items.AIR, null);

    private final Item item;
    private final @Nullable ItemData data;
    private final int hash;

    private ItemKey(Item item, @Nullable ItemData data) {
        this.item = item;
        this.data = data;
        hash = 31 * item.hashCode() + Objects.hashCode(data);
    }

    static ItemKey of(Item item, @Nullable ItemData data) {
        return item == Items.AIR ? BLANK : new ItemKey(item, data);
    }

    public static ItemKey of(Item item) {
        return of(item, null);
    }

    public static ItemKey of(ItemStack stack) {
        return stack.isEmpty() ? BLANK : of(stack.getItem(), ItemData.of(stack));
    }

    public Item getItem() {
        return item;
    }

    public @Nullable ItemData data() {
        return data;
    }

    public boolean isBlank() {
        return this == BLANK;
    }

    /** Whether a stack consists of this. */
    public boolean matches(ItemStack stack) {
        return !stack.isEmpty() && stack.getItem() == item && ItemData.matches(data, stack);
    }

    public ItemStack toStack(int count) {
        if (isBlank()) return ItemStack.EMPTY;
        ItemStack stack = new ItemStack(item, count);
        if (data != null) data.apply(stack);
        return stack;
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putString("item", BuiltInRegistries.ITEM.getKey(item).toString());
        if (data != null) data.save(tag);
        SavedItems.stamp(tag);
        return tag;
    }

    /** Blank if the item no longer exists. */
    public static ItemKey load(CompoundTag tag) {
        CompoundTag updated = SavedItems.updateKey(tag);
        return of(SavedItems.item(updated.getString("item")), ItemData.load(updated));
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
