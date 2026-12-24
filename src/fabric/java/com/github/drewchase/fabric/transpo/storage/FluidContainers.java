package com.github.drewchase.fabric.transpo.storage;

import net.fabricmc.fabric.api.transfer.v1.context.ContainerItemContext;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorageUtil;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;

/** Buckets and other items that hold fluid, in the hand of a player. */
public final class FluidContainers {
    private FluidContainers() {
    }

    public static boolean isHeld(Player player, InteractionHand hand) {
        return ContainerItemContext.forPlayerInteraction(player, hand).find(net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage.ITEM) != null;
    }

    /** Fills or empties the container, with its sound. */
    public static void use(FluidStorage storage, Player player, InteractionHand hand) {
        FluidStorageUtil.interactWithFluidStorage(FabricStorages.Fluids.expose(storage), player, hand);
    }
}
