package com.github.drewchase.fabric.transpo.storage;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import org.jetbrains.annotations.Nullable;

import java.util.function.BiFunction;

/** Finds the storages that blocks show on their sides, and registers those of our blocks for everyone else. */
public final class BlockStorages {
    public static final Lookup<Storage<ItemKey>> ITEMS = StorageLookups.items();
    public static final Lookup<Storage<FluidKey>> FLUIDS = StorageLookups.fluids();
    public static final Lookup<EnergyStorage> ENERGY = StorageLookups.energy();

    private BlockStorages() {
    }

    /** Call this when a block shows its storages on other sides than before. */
    public static void changed(Level level, BlockPos pos) {
        StorageLookups.changed(level, pos);
    }

    public interface Lookup<S> {
        @Nullable S find(Level level, BlockPos pos, @Nullable Direction side);

        /** Remembers the block entity of one position, for places that are asked often. */
        Cache<S> cache(ServerLevel level, BlockPos pos);

        <B extends BlockEntity> void register(BlockEntityType<B> type, BiFunction<B, @Nullable Direction, @Nullable S> storage);

        /** For blocks without a block entity. */
        void register(Block block, Place<S> storage);
    }

    /** What a block shows on a side. */
    @FunctionalInterface
    public interface Place<S> {
        @Nullable S find(Level level, BlockPos pos, @Nullable Direction side);
    }

    @FunctionalInterface
    public interface Cache<S> {
        @Nullable S find(@Nullable Direction side);
    }
}
