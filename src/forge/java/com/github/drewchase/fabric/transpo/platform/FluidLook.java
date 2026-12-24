package com.github.drewchase.fabric.transpo.platform;

import com.github.drewchase.fabric.transpo.storage.FluidKey;
import com.github.drewchase.fabric.transpo.storage.FluidTraits;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.BlockAndTintGetter;
//? if >=1.19
import net.minecraftforge.client.extensions.common.IClientFluidTypeExtensions;
import net.minecraftforge.fluids.FluidStack;
import org.jetbrains.annotations.Nullable;

/** How a fluid is drawn in tanks and gauges. */
@ClientOnly
public final class FluidLook {
    private FluidLook() {
    }

    public static @Nullable TextureAtlasSprite sprite(FluidKey fluid) {
        if (fluid.isBlank()) return null;
        ResourceLocation texture = /*? if >=1.19 {*/IClientFluidTypeExtensions.of(fluid.getFluid())/*?} else {*//*fluid.getFluid().getAttributes()*//*?}*/.getStillTexture(stack(fluid));
        return texture == null ? null : Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(texture);
    }

    /** ARGB. Water takes the color of the biome at the position, if there is one. */
    public static int color(FluidKey fluid, @Nullable BlockAndTintGetter level, @Nullable BlockPos pos) {
        //? if >=1.19 {
        IClientFluidTypeExtensions look = IClientFluidTypeExtensions.of(fluid.getFluid());
        return level == null || pos == null ? look.getTintColor(stack(fluid)) : look.getTintColor(fluid.getFluid().defaultFluidState(), level, pos);
        //?} else {
        /*var look = fluid.getFluid().getAttributes();
        return level == null || pos == null ? look.getColor(stack(fluid)) : look.getColor(level, pos);
        *///?}
    }

    private static FluidStack stack(FluidKey fluid) {
        return FluidTraits.bucket(fluid);
    }
}
