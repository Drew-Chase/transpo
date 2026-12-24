package com.github.drewchase.fabric.transpo.compat;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;

/** Small methods that not every version of Minecraft has. */
public final class Vanilla {
    private Vanilla() {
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
