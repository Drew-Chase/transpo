package com.github.drewchase.fabric.transpo.item;

import com.github.drewchase.fabric.transpo.compat.ModBlockItem;
import com.github.drewchase.fabric.transpo.block.TransferBusBlock;
import com.github.drewchase.fabric.transpo.bus.BusSystem;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.NotNull;

public class TransferBusItem extends ModBlockItem {
    public TransferBusItem(Block block, Properties properties) {
        super(block, properties);
    }

    @Override
    protected boolean canPlace(@NotNull BlockPlaceContext context, @NotNull BlockState state) {
        return super.canPlace(context, state) && (!(context.getLevel() instanceof ServerLevel level) || BusSystem.mayConnect(level, context.getClickedPos(), ((TransferBusBlock) getBlock()).kind().type(), context.getPlayer()));
    }
}
