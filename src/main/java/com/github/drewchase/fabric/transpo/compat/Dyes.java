package com.github.drewchase.fabric.transpo.compat;

import net.minecraft.world.item.DyeColor;

public final class Dyes {
    private Dyes() {
    }

    /** The RGB color that sheep, beds and banners have. */
    public static int color(DyeColor dye) {
        //? if >=1.21 {
        /*return dye.getTextureDiffuseColor() & 0xFFFFFF;
        *///?} else {
        float[] parts = dye.getTextureDiffuseColors();
        return Math.round(parts[0] * 255) << 16 | Math.round(parts[1] * 255) << 8 | Math.round(parts[2] * 255);
        //?}
    }
}
