package com.github.drewchase.fabric.transpo.storage;
//? if !(neoforge && >=1.20.3) {

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.WorldlyContainerHolder;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.wrapper.SidedInvWrapper;
import org.jetbrains.annotations.Nullable;

final class ItemLookup extends HandlerLookup<Storage<ItemKey>, IItemHandler> {
    ItemLookup() {
        super("items", ForgeCapabilities.ITEM_HANDLER, HandlerItems::new, ExposedItems::new);
    }

    /** Both halves of a double chest hold the same items, but each has its own handler. One of them answers for both. */
    @Override
    BlockPos owner(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof ChestBlock) || state.getValue(ChestBlock.TYPE) != ChestType.LEFT) return pos;
        BlockPos other = pos.relative(ChestBlock.getConnectedDirection(state));
        return level.isLoaded(other) && level.getBlockState(other).is(state.getBlock()) ? other : pos;
    }

    /** The composter. */
    @Override
    @Nullable IItemHandler withoutBlockEntity(Level level, BlockPos pos, @Nullable Direction side) {
        BlockState state = level.getBlockState(pos);
        if (side == null || !(state.getBlock() instanceof WorldlyContainerHolder holder)) return null;
        return new SidedInvWrapper(holder.getContainer(state, level, pos), side);
    }
}
//?}
