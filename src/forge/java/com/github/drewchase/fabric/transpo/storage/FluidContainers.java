package com.github.drewchase.fabric.transpo.storage;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MobBucketItem;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
//? if !neoforge || <26.3
import net.minecraftforge.fluids.FluidUtil;

/**
 * Buckets and other items that hold fluid, in the hand of a player. Buckets are handled here, because Forge no longer says
 * what an item holds since 1.20.5, and Minecraft would pour out what we do not take.
 */
public final class FluidContainers {
    private FluidContainers() {
    }

    public static boolean isHeld(Player player, InteractionHand hand) {
        return isBucket(player, hand) || isContainer(player, hand);
    }

    private static boolean isBucket(Player player, InteractionHand hand) {
        Item item = player.getItemInHand(hand).getItem();
        // Mods can make buckets that hold something else, and say so. A bucket with a fish in it is not for tanks.
        return item.getClass() == BucketItem.class || item instanceof BucketItem && !(item instanceof MobBucketItem) && !isContainer(player, hand);
    }

    private static boolean isContainer(Player player, InteractionHand hand) {
        //? if neoforge && >=26.3 {
        /*return net.neoforged.neoforge.transfer.access.ItemAccess.forPlayerInteraction(player, hand).getCapability(net.neoforged.neoforge.capabilities.Capabilities.Fluid.ITEM) != null;
        *///?} else
        return FluidUtil.getFluidHandler(player.getItemInHand(hand)).isPresent();
    }

    /** Fills or empties the container, with its sound. */
    public static void use(FluidStorage storage, Player player, InteractionHand hand) {
        if (isBucket(player, hand)) {
            useBucket(storage, player, hand);
            return;
        }
        //? if neoforge && >=1.21.9 {
        /*net.neoforged.neoforge.transfer.fluid.FluidUtil.interactWithFluidHandler(player, hand, player.blockPosition(), new ResourceStorages.ExposedFluids(() -> storage)/^? if >=26.3 {^//^, null^//^?}^/);
        *///?} else
        FluidUtil.interactWithFluidHandler(player, hand, new ExposedFluids(() -> storage));
    }

    private static void useBucket(FluidStorage storage, Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        Fluid content = content((BucketItem) held.getItem());
        boolean fill = content == Fluids.EMPTY;
        FluidKey fluid = fill ? storage.getResource() : FluidKey.of(content);
        if (fluid.isBlank()) return;
        ItemStack result = fill ? FluidTraits.filledBucket(fluid) : new ItemStack(Items.BUCKET);
        if (result.isEmpty()) return;
        try (Transaction transaction = Transaction.openOuter()) {
            long moved = fill ? storage.extract(fluid, FluidStorage.BUCKET, transaction) : storage.insert(fluid, FluidStorage.BUCKET, transaction);
            if (moved != FluidStorage.BUCKET) return;
            transaction.commit();
        }
        // Creative players keep a full bucket, and get one next to the empty one they hold.
        if (fill || !player.getAbilities().instabuild) player.setItemInHand(hand, ItemUtils.createFilledResult(held, player, result));
        SoundEvent sound = FluidTraits.bucketSound(fluid, fill);
        if (sound == null) sound = fill ? SoundEvents.BUCKET_FILL : fluid.getFluid() == Fluids.LAVA ? SoundEvents.BUCKET_EMPTY_LAVA : SoundEvents.BUCKET_EMPTY;
        player./*? if >=1.20 {*/level()/*?} else {*//*level*//*?}*/.playSound(null, player.getX(), player.getY() + 0.5, player.getZ(), sound, SoundSource.BLOCKS, 1, 1);
    }

    private static Fluid content(BucketItem bucket) {
        return bucket./*? if forge || <1.20.6 {*/getFluid()/*?} elif >=1.21.9 {*//*getContent()*//*?} else {*//*content*//*?}*/;
    }
}
