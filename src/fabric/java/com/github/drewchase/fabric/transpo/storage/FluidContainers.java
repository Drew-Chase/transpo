package com.github.drewchase.fabric.transpo.storage;

import net.fabricmc.fabric.api.transfer.v1.context.ContainerItemContext;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariantAttributes;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageView;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Buckets and other items that hold fluid, in the hand of a player. Fabric's FluidStorageUtil does the same, but newer
 * versions play its sound to everyone except that player, unless the client moves the fluid as well.
 */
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

    private static boolean move(Storage<FluidVariant> from, Storage<FluidVariant> to, Player player, SoundEvent bottle, boolean fill) {
        for (var views = FabricStorages.views(from); views.hasNext(); ) {
            StorageView<FluidVariant> view = views.next();
            FluidVariant fluid = view.getResource();
            if (fluid.isBlank()) continue;
            long most;
            try (Transaction trial = Transaction.openOuter()) {
                most = view.extract(fluid, Long.MAX_VALUE, trial);
            }
            if (most <= 0) continue;
            try (Transaction transfer = Transaction.openOuter()) {
                long moved = to.insert(fluid, most, transfer);
                if (moved == 0 || view.extract(fluid, moved, transfer) != moved) continue;
                transfer.commit();
            }
            SoundEvent sound = bottle != null ? bottle : fill ? FluidVariantAttributes.getFillSound(fluid) : FluidVariantAttributes.getEmptySound(fluid);
            player./*? if >=1.20 {*/level()/*?} else {*//*level*//*?}*/.playSound(null, player.getX(), player.getY() + 0.5, player.getZ(), sound, SoundSource.BLOCKS, 1, 1);
            return true;
        }
        return false;
    }

    /** Fills or empties the container, with its sound. */
    public static void use(FluidStorage storage, Player player, InteractionHand hand) {
        ContainerItemContext held = context(player, hand);
        ItemStack before = player.getItemInHand(hand);
        SoundEvent bottle = before.is(Items.GLASS_BOTTLE) ? SoundEvents.BOTTLE_FILL : before.is(Items.POTION) ? SoundEvents.BOTTLE_EMPTY : null;
        var container = held.find(net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage.ITEM);
        if (container == null) return;
        var tank = FabricStorages.Fluids.expose(storage);
        if (!move(tank, container, player, bottle, true) && !move(container, tank, player, bottle, false)) return;
        //? if <1.19.2 {
        /*// Creative players keep what they hold and get the result next to it.
        ItemStack result = held.getItemVariant().toStack((int) held.getAmount());
        if (player.getAbilities().instabuild && !player.getInventory().contains(result)) player.getInventory().add(result);
        *///?}
    }
}
