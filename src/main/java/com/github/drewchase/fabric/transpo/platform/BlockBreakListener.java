package com.github.drewchase.fabric.transpo.platform;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;

@FunctionalInterface
public interface BlockBreakListener {
    boolean allows(ServerLevel level, Player player, BlockPos pos, BlockState state);
}
