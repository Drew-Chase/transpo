package com.github.drewchase.fabric.transpo.platform;

import com.github.drewchase.fabric.transpo.compat.ItemData;
import com.github.drewchase.fabric.transpo.storage.FluidKey;
import net.fabricmc.fabric.api.transfer.v1.client.fluid.FluidVariantRendering;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/** How a fluid is drawn in tanks and gauges. */
@ClientOnly
public final class FluidLook {
    private FluidLook() {
    }

    public static @Nullable TextureAtlasSprite sprite(FluidKey fluid) {
        //? if >=26.1 {
        /*return fluid.isBlank() ? null : model(fluid).stillMaterial().sprite();
        *///?} else
        return FluidVariantRendering.getSprite(FluidVariant.of(fluid.getFluid(), ItemData.raw(fluid.data())));
    }

    /** ARGB. Water takes the color of the biome at the position, if there is one. */
    public static int color(FluidKey fluid, @Nullable Level level, @Nullable BlockPos pos) {
        return FluidVariantRendering.getColor(FluidVariant.of(fluid.getFluid(), ItemData.raw(fluid.data())), /*? if >=26.1 {*//*(net.minecraft.client.multiplayer.ClientLevel) *//*?}*/level, pos);
    }
    //? if >=26.1 {

    /*private static net.minecraft.client.renderer.block.FluidModel model(FluidKey fluid) {
        return net.minecraft.client.Minecraft.getInstance().getModelManager().getFluidStateModelSet().get(fluid.getFluid().defaultFluidState());
    }
    *///?}
}
