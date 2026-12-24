package com.github.drewchase.fabric.transpo.compat;

import net.minecraft.world.item.DyeColor;

public final class Dyes {
    /** In the order of the dyes, with the values that Minecraft had up to 26.3. Newer versions keep them in the textures only. */
    private static final int[] COLORS = {
            0xF9FFFE, 0xF9801D, 0xC74EBD, 0x3AB3DA, 0xFED83D, 0x80C71F, 0xF38BAA, 0x474F52,
            0x9D9D97, 0x169C9C, 0x8932B8, 0x3C44AA, 0x835432, 0x5E7C16, 0xB02E26, 0x1D1D21
    };

    private Dyes() {
    }

    /** The RGB color that sheep, beds and banners have. */
    public static int color(DyeColor dye) {
        return COLORS[dye.ordinal()];
    }
}
