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
    public static final Lookup<Storage<ItemKey>> ITEMS = new FabricLookup<>(net.fabricmc.fabric.api.transfer.v1.item.ItemStorage.SIDED, FabricStorages.Items::wrap, FabricStorages.Items::expose);
    public static final Lookup<Storage<FluidKey>> FLUIDS = new FabricLookup<>(net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage.SIDED, FabricStorages.Fluids::wrap, FabricStorages.Fluids::expose);
    public static final Lookup<EnergyStorage> ENERGY = new FabricLookup<>(team.reborn.energy.api.EnergyStorage.SIDED, FabricStorages.WrappedEnergy::wrap, FabricStorages.ExposedEnergy::expose);

    private BlockStorages() {
    }

    public interface Lookup<S> {
        @Nullable S find(Level level, BlockPos pos, @Nullable Direction side);

        /** Remembers the block entity of one position, for places that are asked often. */
        Cache<S> cache(ServerLevel level, BlockPos pos);

        <B extends BlockEntity> void register(BlockEntityType<B> type, BiFunction<B, @Nullable Direction, @Nullable S> storage);

        /** For blocks without a block entity. */
        void register(Block block, BiFunction<Level, BlockPos, @Nullable S> storage);
    }

    @FunctionalInterface
    public interface Cache<S> {
        @Nullable S find(@Nullable Direction side);
    }
}
