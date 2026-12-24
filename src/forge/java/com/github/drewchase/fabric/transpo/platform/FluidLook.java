package com.github.drewchase.fabric.transpo.platform;

import com.github.drewchase.fabric.transpo.storage.FluidKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraftforge.client.extensions.common.IClientFluidTypeExtensions;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidType;
import org.jetbrains.annotations.Nullable;

/** How a fluid is drawn in tanks and gauges. */
@ClientOnly
public final class FluidLook {
    private FluidLook() {
    }

    public static @Nullable TextureAtlasSprite sprite(FluidKey fluid) {
        if (fluid.isBlank()) return null;
        ResourceLocation texture = IClientFluidTypeExtensions.of(fluid.getFluid()).getStillTexture(stack(fluid));
        return texture == null ? null : Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(texture);
    }

    /** ARGB. Water takes the color of the biome at the position, if there is one. */
    public static int color(FluidKey fluid, @Nullable BlockAndTintGetter level, @Nullable BlockPos pos) {
        IClientFluidTypeExtensions look = IClientFluidTypeExtensions.of(fluid.getFluid());
        return level == null || pos == null ? look.getTintColor(stack(fluid)) : look.getTintColor(fluid.getFluid().defaultFluidState(), level, pos);
    }

    private static FluidStack stack(FluidKey fluid) {
        return new FluidStack(fluid.getFluid(), FluidType.BUCKET_VOLUME, fluid.data());
    }
}
