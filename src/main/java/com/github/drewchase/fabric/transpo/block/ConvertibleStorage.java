package com.github.drewchase.fabric.transpo.block;

import com.github.drewchase.fabric.transpo.config.Settings;
import com.github.drewchase.fabric.transpo.platform.Events;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** A tank or battery. It keeps what it holds when its tier changes, so it only becomes smaller if that still fits. */
public interface ConvertibleStorage extends ConvertibleBlock {
    boolean canConvert(ServerLevel level, BlockPos pos, Player player);

    /** All blocks joined to this one that are loaded, with itself. */
    List<BlockPos> joined(ServerLevel level, BlockPos pos);

    /** Those of the blocks whose contents still fit after they changed. */
    List<BlockPos> fitting(ServerLevel level, List<BlockPos> blocks, ConvertibleStorage target);

    /** Changes the blocks, which all have this tier, and returns how many it could. */
    int replace(ServerLevel level, List<BlockPos> blocks, ConvertibleStorage target);

    /** Changes one block, or everything joined to it, the nearest first. Returns how many changed, or -1 if they hold too much for the new tier. */
    default int convert(ServerLevel level, BlockPos origin, ConvertibleStorage target, boolean all, int available, Player player) {
        List<BlockPos> blocks = new ArrayList<>(all ? joined(level, origin) : List.of(origin));
        blocks.sort(Comparator.comparingDouble(pos -> pos.distSqr(origin)));
        int most = Math.min(available, Settings.UPGRADE_BLOCKS.asInt());
        List<BlockPos> chosen = new ArrayList<>();
        for (BlockPos pos : blocks) {
            if (chosen.size() >= most) break;
            if (level.mayInteract(player, pos) && Events.mayBreak(level, player, pos, level.getBlockState(pos))) chosen.add(pos);
        }
        if (chosen.isEmpty()) return 0;
        List<BlockPos> fitting = fitting(level, chosen, target);
        return fitting.isEmpty() ? -1 : replace(level, fitting, target);
    }

    default Block block() {
        return (Block) this;
    }
}
