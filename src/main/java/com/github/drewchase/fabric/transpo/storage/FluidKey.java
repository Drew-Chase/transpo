package com.github.drewchase.fabric.transpo.storage;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;

/** A fluid with its data, without an amount. Never changes, so it works as a key. */
public final class FluidKey {
    public static final FluidKey BLANK = new FluidKey(Fluids.EMPTY, null);

    private final Fluid fluid;
    private final @Nullable CompoundTag data;

    private FluidKey(Fluid fluid, @Nullable CompoundTag data) {
        this.fluid = fluid;
        this.data = data;
    }

    /** The data must not change afterwards. */
    static FluidKey of(Fluid fluid, @Nullable CompoundTag data) {
        return fluid == Fluids.EMPTY ? BLANK : new FluidKey(fluid, data);
    }

    public static FluidKey of(Fluid fluid) {
        return of(fluid, null);
    }

    public Fluid getFluid() {
        return fluid;
    }

    public @Nullable CompoundTag data() {
        return data;
    }

    public boolean isBlank() {
        return this == BLANK;
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putString("fluid", BuiltInRegistries.FLUID.getKey(fluid).toString());
        if (data != null) tag.put("tag", data.copy());
        return tag;
    }

    /** Blank if the fluid no longer exists. */
    public static FluidKey load(CompoundTag tag) {
        ResourceLocation id = ResourceLocation.tryParse(tag.getString("fluid"));
        return id == null ? BLANK : of(BuiltInRegistries.FLUID.get(id), tag.contains("tag") ? tag.getCompound("tag").copy() : null);
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof FluidKey key && fluid == key.fluid && Objects.equals(data, key.data);
    }

    @Override
    public int hashCode() {
        return 31 * fluid.hashCode() + Objects.hashCode(data);
    }

    @Override
    public String toString() {
        return BuiltInRegistries.FLUID.getKey(fluid) + (data == null ? "" : data.toString());
    }
}
