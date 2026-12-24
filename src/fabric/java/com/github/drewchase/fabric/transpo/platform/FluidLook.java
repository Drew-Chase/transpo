package com.github.drewchase.fabric.transpo.platform;

import com.github.drewchase.fabric.transpo.compat.ItemData;
import com.github.drewchase.fabric.transpo.storage.FluidKey;
import net.fabricmc.fabric.api.transfer.v1.client.fluid.FluidVariantRendering;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import org.jetbrains.annotations.Nullable;

/** How a fluid is drawn in tanks and gauges. */
@ClientOnly
public final class FluidLook {
    private FluidLook() {
    }

    public static @Nullable TextureAtlasSprite sprite(FluidKey fluid) {
        return FluidVariantRendering.getSprite(FluidVariant.of(fluid.getFluid(), ItemData.raw(fluid.data())));
    }

    /** ARGB. Water takes the color of the biome at the position, if there is one. */
    public static int color(FluidKey fluid, @Nullable BlockAndTintGetter level, @Nullable BlockPos pos) {
        return FluidVariantRendering.getColor(FluidVariant.of(fluid.getFluid(), ItemData.raw(fluid.data())), level, pos);
    }
}
