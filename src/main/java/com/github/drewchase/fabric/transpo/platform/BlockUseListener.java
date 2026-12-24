package com.github.drewchase.fabric.transpo.platform;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;

@FunctionalInterface
public interface BlockUseListener {
    /** Anything but {@link InteractionResult#PASS} replaces what the block and the item do. */
    InteractionResult use(Player player, Level level, InteractionHand hand, BlockHitResult hit);
}
