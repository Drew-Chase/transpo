package com.github.drewchase.fabric.transpo.platform;

import com.github.drewchase.fabric.transpo.client.render.Vertices;
import com.github.drewchase.fabric.transpo.storage.FluidKey;
import com.github.drewchase.fabric.transpo.storage.FluidTraits;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
//? if >=1.19 && <26.1
import net.minecraftforge.client.extensions.common.IClientFluidTypeExtensions;
import net.minecraftforge.fluids.FluidStack;
import org.jetbrains.annotations.Nullable;

/** How a fluid is drawn in tanks and gauges. */
@ClientOnly
public final class FluidLook {
    private FluidLook() {
    }

    public static @Nullable TextureAtlasSprite sprite(FluidKey fluid) {
        //? if >=26.1 {
        /*return fluid.isBlank() ? null : model(fluid).stillMaterial().sprite();
        *///?} else {
        if (fluid.isBlank()) return null;
        ResourceLocation texture = /*? if >=1.19 {*/IClientFluidTypeExtensions.of(fluid.getFluid())/*?} else {*//*fluid.getFluid().getAttributes()*//*?}*/.getStillTexture(stack(fluid));
        return texture == null ? null : Vertices.sprite(texture);
        //?}
    }

    /** ARGB. Water takes the color of the biome at the position, if there is one. */
    public static int color(FluidKey fluid, @Nullable Level level, @Nullable BlockPos pos) {
        //? if >=26.1 {
        /*var tint = model(fluid)./^? if neoforge {^//^fluidTintSource^//^?} else {^/tintSource/^?}^/();
        if (tint == null) return -1;
        var state = fluid.getFluid().defaultFluidState();
        if (level != null && pos != null) return tint.colorInWorld(/^? if neoforge {^//^state, ^//^?}^/state.createLegacyBlock(), (net.minecraft.client.multiplayer.ClientLevel) level, pos);
        return tint./^? if neoforge {^//^colorAsStack(stack(fluid))^//^?} else {^/color(state.createLegacyBlock())/^?}^/;
        *///?} elif >=1.19 {
        IClientFluidTypeExtensions look = IClientFluidTypeExtensions.of(fluid.getFluid());
        return level == null || pos == null ? look.getTintColor(stack(fluid)) : look.getTintColor(fluid.getFluid().defaultFluidState(), level, pos);
        //?} else {
        /*var look = fluid.getFluid().getAttributes();
        return level == null || pos == null ? look.getColor(stack(fluid)) : look.getColor(level, pos);
        *///?}
    }
    //? if >=26.1 {

    /*private static net.minecraft.client.renderer.block.FluidModel model(FluidKey fluid) {
        return net.minecraft.client.Minecraft.getInstance().getModelManager().getFluidStateModelSet().get(fluid.getFluid().defaultFluidState());
    }
    *///?}

    private static FluidStack stack(FluidKey fluid) {
        return FluidTraits.bucket(fluid);
    }
}
