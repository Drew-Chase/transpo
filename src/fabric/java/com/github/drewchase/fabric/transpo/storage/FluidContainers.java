package com.github.drewchase.fabric.transpo.storage;

import net.fabricmc.fabric.api.transfer.v1.context.ContainerItemContext;
//? if >=1.19.2 {
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorageUtil;
//?} else {
/*import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariantAttributes;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageView;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
*///?}
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;

/** Buckets and other items that hold fluid, in the hand of a player. */
public final class FluidContainers {
    private FluidContainers() {
    }

    public static boolean isHeld(Player player, InteractionHand hand) {
        return context(player, hand).find(net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage.ITEM) != null;
    }

    private static ContainerItemContext context(Player player, InteractionHand hand) {
        //? if >=1.19.2 {
        return ContainerItemContext.forPlayerInteraction(player, hand);
        //?} else
        /*return player.getAbilities().instabuild ? ContainerItemContext.withInitial(player.getItemInHand(hand)) : ContainerItemContext.ofPlayerHand(player, hand);*/
    }
    //? if <1.19.2 {

    /*private static boolean move(Storage<FluidVariant> from, Storage<FluidVariant> to, Player player, boolean fill) {
        for (var views = FabricStorages.views(from); views.hasNext(); ) {
            StorageView<FluidVariant> view = views.next();
            FluidVariant fluid = view.getResource();
            long most;
            try (Transaction trial = Transaction.openOuter()) {
                most = view.extract(fluid, Long.MAX_VALUE, trial);
            }
            try (Transaction transfer = Transaction.openOuter()) {
                long moved = to.insert(fluid, most, transfer);
                if (moved == 0 || view.extract(fluid, moved, transfer) != moved) continue;
                transfer.commit();
            }
            player.playNotifySound(fill ? FluidVariantAttributes.getFillSound(fluid) : FluidVariantAttributes.getEmptySound(fluid), SoundSource.BLOCKS, 1, 1);
            return true;
        }
        return false;
    }
    *///?}

    /** Fills or empties the container, with its sound. */
    public static void use(FluidStorage storage, Player player, InteractionHand hand) {
        //? if >=1.19.2 {
        FluidStorageUtil.interactWithFluidStorage(FabricStorages.Fluids.expose(storage), player, hand);
        //?} else {
        /*ContainerItemContext held = context(player, hand);
        var container = held.find(net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage.ITEM);
        if (container == null) return;
        var tank = FabricStorages.Fluids.expose(storage);
        if (!move(tank, container, player, true) && !move(container, tank, player, false)) return;
        // Creative players keep what they hold and get the result next to it.
        ItemStack result = held.getItemVariant().toStack((int) held.getAmount());
        if (player.getAbilities().instabuild && !player.getInventory().contains(result)) player.getInventory().add(result);
        *///?}
    }
}
