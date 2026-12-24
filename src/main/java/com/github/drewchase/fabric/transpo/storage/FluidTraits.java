package com.github.drewchase.fabric.transpo.storage;

import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariantAttributes;
import net.minecraft.network.chat.Component;

/** What fluids are like, as their mods describe them to the loader. */
public final class FluidTraits {
    private FluidTraits() {
    }

    public static Component name(FluidKey fluid) {
        return FluidVariantAttributes.getName(FabricStorages.Fluids.INSTANCE.variant(fluid));
    }

    /** Gases collect at the top of a tank. */
    public static boolean isGas(FluidKey fluid) {
        return FluidVariantAttributes.isLighterThanAir(FabricStorages.Fluids.INSTANCE.variant(fluid));
    }

    public static boolean glows(FluidKey fluid) {
        return FluidVariantAttributes.getLuminance(FabricStorages.Fluids.INSTANCE.variant(fluid)) > 0;
    }
}
