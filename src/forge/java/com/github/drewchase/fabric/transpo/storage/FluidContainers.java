package com.github.drewchase.fabric.transpo.storage;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
//? if !neoforge || <26.3
import net.minecraftforge.fluids.FluidUtil;

/** Buckets and other items that hold fluid, in the hand of a player. */
public final class FluidContainers {
    private FluidContainers() {
    }

    public static boolean isHeld(Player player, InteractionHand hand) {
        //? if neoforge && >=26.3 {
        /*return net.neoforged.neoforge.transfer.access.ItemAccess.forPlayerInteraction(player, hand).getCapability(net.neoforged.neoforge.capabilities.Capabilities.Fluid.ITEM) != null;
        *///?} else
        return FluidUtil.getFluidHandler(player.getItemInHand(hand)).isPresent();
    }

    /** Fills or empties the container, with its sound. */
    public static void use(FluidStorage storage, Player player, InteractionHand hand) {
        //? if neoforge && >=1.21.9 {
        /*net.neoforged.neoforge.transfer.fluid.FluidUtil.interactWithFluidHandler(player, hand, player.blockPosition(), new ResourceStorages.ExposedFluids(() -> storage)/^? if >=26.3 {^//^, null^//^?}^/);
        *///?} else
        FluidUtil.interactWithFluidHandler(player, hand, new ExposedFluids(() -> storage));
    }
}
