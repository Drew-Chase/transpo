package com.github.drewchase.fabric.transpo.storage;

import net.minecraft.network.chat.Component;
import net.minecraftforge.fluids.FluidStack;
//? if neoforge && >=26.4 {
//?} elif >=1.19 {
import net.minecraftforge.fluids.FluidType;
//?} else
/*import net.minecraftforge.fluids.FluidAttributes;*/

/** What fluids are like, as their mods describe them to the loader. */
public final class FluidTraits {
    private FluidTraits() {
    }

    //? if neoforge && >=26.4 {
    /*public static FluidStack bucket(FluidKey fluid) {
        return FluidUnits.stack(fluid, 1000);
    }

    public static Component name(FluidKey fluid) {
        return fluid.getFluid().getDescription(bucket(fluid));
    }

    /^* Gases collect at the top of a tank. ^/
    public static boolean isGas(FluidKey fluid) {
        return fluid.getFluid().builtInRegistryHolder().is(net.neoforged.neoforge.common.Tags.Fluids.GASEOUS);
    }

    public static boolean glows(FluidKey fluid) {
        return fluid.getFluid().getLightEmission() > 0;
    }
    *///?} else {
    private static /*? if >=1.19 {*/FluidType/*?} else {*//*FluidAttributes*//*?}*/ type(FluidKey fluid) {
        return fluid.getFluid()./*? if >=1.19 {*/getFluidType/*?} else {*//*getAttributes*//*?}*/();
    }

    public static FluidStack bucket(FluidKey fluid) {
        return FluidUnits.stack(fluid, /*? if >=1.19 {*/FluidType/*?} else {*//*FluidAttributes*//*?}*/.BUCKET_VOLUME);
    }

    public static Component name(FluidKey fluid) {
        return type(fluid)./*? if >=1.19 {*/getDescription/*?} else {*//*getDisplayName*//*?}*/(bucket(fluid));
    }

    /** Gases collect at the top of a tank. */
    public static boolean isGas(FluidKey fluid) {
        return type(fluid).isLighterThanAir();
    }

    public static boolean glows(FluidKey fluid) {
        return type(fluid)./*? if >=1.19 {*/getLightLevel/*?} else {*//*getLuminosity*//*?}*/(bucket(fluid)) > 0;
    }
    //?}
}
