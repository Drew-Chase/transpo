package com.github.drewchase.fabric.transpo.storage;

import net.fabricmc.fabric.api.lookup.v1.block.BlockApiCache;
import net.fabricmc.fabric.api.lookup.v1.block.BlockApiLookup;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import org.jetbrains.annotations.Nullable;

import java.util.function.BiFunction;
import java.util.function.Function;

/** One of Fabric's lookups, with its storages turned into ours and back. */
record FabricLookup<S, F>(BlockApiLookup<F, @Nullable Direction> lookup, Function<F, S> wrap, Function<S, F> expose) implements BlockStorages.Lookup<S> {
    private @Nullable S wrapped(@Nullable F storage) {
        return storage == null ? null : wrap.apply(storage);
    }

    private @Nullable F exposed(@Nullable S storage) {
        return storage == null ? null : expose.apply(storage);
    }

    @Override
    public @Nullable S find(Level level, BlockPos pos, @Nullable Direction side) {
        return wrapped(lookup.find(level, pos, side));
    }

    @Override
    public BlockStorages.Cache<S> cache(ServerLevel level, BlockPos pos) {
        BlockApiCache<F, @Nullable Direction> cache = BlockApiCache.create(lookup, level, pos);
        return side -> wrapped(cache.find(side));
    }

    @Override
    public <B extends BlockEntity> void register(BlockEntityType<B> type, BiFunction<B, @Nullable Direction, @Nullable S> storage) {
        lookup.registerForBlockEntity((blockEntity, side) -> exposed(storage.apply(blockEntity, side)), type);
    }

    @Override
    public void register(Block block, BiFunction<Level, BlockPos, @Nullable S> storage) {
        lookup.registerForBlocks((level, pos, state, blockEntity, side) -> exposed(storage.apply(level, pos)), block);
    }
}
