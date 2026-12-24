package com.github.drewchase.fabric.transpo.storage;

import com.github.drewchase.fabric.transpo.compat.ItemData;
import net.minecraft.nbt.CompoundTag;
//? if forge && >=1.20.5 {
/*import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.CustomData;
*///?}
import net.minecraftforge.fluids.FluidStack;

/** The loader's stacks of fluid. They count in thousandths of a bucket. */
final class FluidUnits {
    static final long UNIT = FluidStorage.BUCKET / 1000;

    private FluidUnits() {
    }

    static int units(long amount) {
        return (int) Math.min(amount / UNIT, Integer.MAX_VALUE);
    }

    @SuppressWarnings("deprecation")
    static FluidStack stack(FluidKey fluid, int amount) {
        //? if neoforge && >=1.20.5 {
        /*return new FluidStack(fluid.getFluid().builtInRegistryHolder(), amount, ItemData.raw(fluid.data()));
        *///?} elif >=1.20.5 {
        /*// Fluids still carry NBT on Forge. As a component, it is custom data.
        //? if >=26.1 {
        /^CustomData data = ItemData.raw(fluid.data()).get(net.minecraft.core.component.DataComponentMap.EMPTY, DataComponents.CUSTOM_DATA);
        ^///?} else
        CustomData data = (Object) ItemData.raw(fluid.data()).get(DataComponents.CUSTOM_DATA) instanceof java.util.Optional<?> custom ? (CustomData) custom.orElse(null) : null;
        return new FluidStack(fluid.getFluid(), amount, data == null ? null : data.copyTag());
        *///?} else {
        CompoundTag data = ItemData.raw(fluid.data());
        return new FluidStack(fluid.getFluid(), amount, data == null ? null : data.copy());
        //?}
    }

    static FluidKey key(FluidStack stack) {
        if (stack.isEmpty()) return FluidKey.BLANK;
        //? if neoforge && >=1.20.5 {
        /*return FluidKey.of(stack.getFluid(), ItemData.of(stack.getComponentsPatch()));
        *///?} elif >=1.20.5 {
        /*CompoundTag data = stack.getTag();
        return FluidKey.of(stack.getFluid(), data == null ? null : ItemData.of(DataComponentPatch.builder().set(DataComponents.CUSTOM_DATA, CustomData.of(data)).build()));
        *///?} else
        return FluidKey.of(stack.getFluid(), ItemData.of(stack.getTag()));
    }
}
