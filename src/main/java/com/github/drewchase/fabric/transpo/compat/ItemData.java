package com.github.drewchase.fabric.transpo.compat;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
//? if >=1.20.5 {
/*import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.CustomData;
*///?}

import java.util.Objects;

/** What tells an item or a fluid apart from others of its kind: NBT up to 1.20.4, components after that. Never changes. */
public final class ItemData {
    //? if >=1.20.5 {
    /*private final DataComponentPatch raw;

    private ItemData(DataComponentPatch raw) {
        this.raw = raw;
    }

    public static @Nullable ItemData of(DataComponentPatch raw) {
        return raw.isEmpty() ? null : new ItemData(raw);
    }

    public static @Nullable ItemData of(ItemStack stack) {
        return of(stack.getComponentsPatch());
    }

    public static DataComponentPatch raw(@Nullable ItemData data) {
        return data == null ? DataComponentPatch.EMPTY : data.raw;
    }

    public static boolean matches(@Nullable ItemData data, ItemStack stack) {
        return raw(data).equals(stack.getComponentsPatch());
    }

    public void apply(ItemStack stack) {
        stack.applyComponents(raw);
    }

    public void save(CompoundTag tag) {
        tag.put("components", DataComponentPatch.CODEC.encodeStart(DataScope.ops(), raw).getOrThrow());
    }

    /^* Data of a version before 1.20.5 becomes custom data, unless the caller has already moved it to components. *^/
    public static @Nullable ItemData load(CompoundTag tag) {
        if (tag.contains("components")) return of(DataComponentPatch.CODEC.parse(DataScope.ops(), tag.get("components")).result().orElse(DataComponentPatch.EMPTY));
        return tag.contains("tag") ? of(DataComponentPatch.builder().set(DataComponents.CUSTOM_DATA, CustomData.of(tag.getCompound("tag"))).build()) : null;
    }
    *///?} else {
    private final CompoundTag raw;

    private ItemData(CompoundTag raw) {
        this.raw = raw;
    }

    /** Copies the tag, because others may change theirs. */
    public static @Nullable ItemData of(@Nullable CompoundTag raw) {
        return raw == null ? null : new ItemData(raw.copy());
    }

    public static @Nullable ItemData of(ItemStack stack) {
        return of(stack.getTag());
    }

    /** Must not be changed. */
    public static @Nullable CompoundTag raw(@Nullable ItemData data) {
        return data == null ? null : data.raw;
    }

    public static boolean matches(@Nullable ItemData data, ItemStack stack) {
        return Objects.equals(stack.getTag(), raw(data));
    }

    public void apply(ItemStack stack) {
        stack.setTag(raw.copy());
    }

    public void save(CompoundTag tag) {
        tag.put("tag", raw.copy());
    }

    public static @Nullable ItemData load(CompoundTag tag) {
        return tag.contains("tag") ? of(tag.getCompound("tag")) : null;
    }
    //?}

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof ItemData data && raw.equals(data.raw);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(raw);
    }

    @Override
    public String toString() {
        return raw.toString();
    }
}
