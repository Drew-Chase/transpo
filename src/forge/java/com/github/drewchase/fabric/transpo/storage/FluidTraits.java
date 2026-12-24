package com.github.drewchase.fabric.transpo.storage;

import net.minecraft.network.chat.Component;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidType;

/** What fluids are like, as their mods describe them to the loader. */
public final class FluidTraits {
    private FluidTraits() {
    }

    private static FluidType type(FluidKey fluid) {
        return fluid.getFluid().getFluidType();
    }

    public static FluidStack bucket(FluidKey fluid) {
        return HandlerFluids.stack(fluid, FluidType.BUCKET_VOLUME);
    }

    public static Component name(FluidKey fluid) {
        return type(fluid).getDescription(bucket(fluid));
    }

    /** Gases collect at the top of a tank. */
    public static boolean isGas(FluidKey fluid) {
        return type(fluid).isLighterThanAir();
    }

    public static boolean glows(FluidKey fluid) {
        return type(fluid).getLightLevel(bucket(fluid)) > 0;
    }
}
