package com.github.drewchase.fabric.transpo.compat;

import net.minecraft.core.Direction;
import net.minecraft.world.item.Item;
import net.minecraft.network.chat.Component;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionResult;
//? if <1.21.2
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;

/** Small methods that not every version of Minecraft has. */
public final class Vanilla {
    private Vanilla() {
    }

    /** What a click that worked returns. */
    public static InteractionResult success(boolean client) {
        //? if >=1.21.2 {
        /*return client ? InteractionResult.SUCCESS : InteractionResult.CONSUME;
        *///?} else
        return InteractionResult.sidedSuccess(client);
    }

    /** What using an item in the air returns if it worked. */
    public static /*? if >=1.21.2 {*//*InteractionResult*//*?} else {*/InteractionResultHolder<ItemStack>/*?}*/ used(ItemStack stack, boolean client) {
        //? if >=1.21.2 {
        /*return success(client);
        *///?} else
        return InteractionResultHolder.sidedSuccess(stack, client);
    }

    /** The direction that comes closest to this one. */
    public static Direction nearest(double x, double y, double z) {
        return Direction./*? if >=1.21.2 {*//*getApproximateNearest*//*?} else {*/getNearest/*?}*/(x, y, z);
    }

    /** The name of an item, without what a stack of it adds. */
    public static Component name(Item item) {
        return item./*? if >=1.21.2 {*//*getName*//*?} else {*/getDescription/*?}*/();
    }

    public static BlockPos blockAt(Vec3 point) {
        return new BlockPos(Mth.floor(point.x), Mth.floor(point.y), Mth.floor(point.z));
    }

    public static ItemStack single(ItemStack stack) {
        ItemStack copy = stack.copy();
        copy.setCount(1);
        return copy;
    }

    /** The translation key of something from another mod or a data pack, such as dimension.minecraft.the_nether. */
    public static String key(String kind, ResourceLocation id) {
        return kind + "." + id.getNamespace() + "." + id.getPath().replace('/', '.');
    }

    /** Whether the block entity still exists, close enough to a player who has its menu open. */
    public static boolean inReach(BlockEntity blockEntity, Player player) {
        Level level = blockEntity.getLevel();
        BlockPos pos = blockEntity.getBlockPos();
        return level != null && level.getBlockEntity(pos) == blockEntity && player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= 64;
    }
}
