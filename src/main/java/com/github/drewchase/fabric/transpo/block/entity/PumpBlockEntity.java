package com.github.drewchase.fabric.transpo.block.entity;

import com.github.drewchase.fabric.transpo.block.PumpBlock;
import com.github.drewchase.fabric.transpo.block.TransferBusBlock;
import com.github.drewchase.fabric.transpo.registry.TranspoRegistries;
import net.fabricmc.fabric.api.lookup.v1.block.BlockApiCache;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageUtil;
import net.fabricmc.fabric.api.transfer.v1.storage.base.FilteringStorage;
import net.fabricmc.fabric.api.transfer.v1.storage.base.SingleVariantStorage;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.BucketPickup;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.material.FluidState;
import org.jetbrains.annotations.Nullable;
import team.reborn.energy.api.EnergyStorage;
import team.reborn.energy.api.base.LimitingEnergyStorage;
import team.reborn.energy.api.base.SimpleEnergyStorage;

public class PumpBlockEntity extends BlockEntity {
    private static final int IDLE_TICKS = 40;
    private static final Direction[] DIRECTIONS = Direction.values();

    private final SingleVariantStorage<FluidVariant> storage = new SingleVariantStorage<>() {
        @Override
        protected FluidVariant getBlankVariant() {
            return FluidVariant.blank();
        }

        @Override
        protected long getCapacity(FluidVariant variant) {
            return ((PumpBlock) getBlockState().getBlock()).buffer();
        }

        @Override
        protected void onFinalCommit() {
            setChanged();
        }
    };
    private final Storage<FluidVariant> exposed = FilteringStorage.extractOnlyOf(storage);
    private final SimpleEnergyStorage energy;
    private final EnergyStorage energyInput;
    @SuppressWarnings("unchecked")
    private final BlockApiCache<Storage<FluidVariant>, Direction>[] outputs = new BlockApiCache[DIRECTIONS.length];
    private final BlockPos.MutableBlockPos cursorPos = new BlockPos.MutableBlockPos();
    private int cursor;
    private int cooldown;
    private int sleep;
    private boolean found;
    private Status status = Status.IDLE;

    public PumpBlockEntity(BlockPos pos, BlockState state) {
        super(TranspoRegistries.PUMP_BLOCK_ENTITY, pos, state);
        energy = new SimpleEnergyStorage(((PumpBlock) state.getBlock()).energyCapacity(), Long.MAX_VALUE, Long.MAX_VALUE) {
            @Override
            protected void onFinalCommit() {
                setChanged();
            }
        };
        energyInput = new LimitingEnergyStorage(energy, Long.MAX_VALUE, 0);
    }

    /** What buses, cables and machines see: no side may drain the energy, and the nozzle takes nothing. */
    public @Nullable EnergyStorage energy(@Nullable Direction side) {
        return side != null && side == getBlockState().getValue(PumpBlock.FACING) ? null : energyInput;
    }

    public FluidVariant fluid() {
        return storage.variant;
    }

    public long amount() {
        return storage.amount;
    }

    public long energyAmount() {
        return energy.amount;
    }

    public Status status() {
        return energy.amount < PumpBlock.ENERGY_PER_BUCKET ? Status.NO_POWER : status;
    }

    public @Nullable Storage<FluidVariant> storage(@Nullable Direction side) {
        return side != null && side == getBlockState().getValue(PumpBlock.FACING) ? null : exposed;
    }

    public void tick(ServerLevel level, BlockPos pos, BlockState state) {
        PumpBlock block = (PumpBlock) state.getBlock();
        if (++cooldown < block.interval()) return;
        cooldown = 0;
        Direction facing = state.getValue(PumpBlock.FACING);
        if (sleep > 0) sleep -= block.interval();
        else pump(level, pos, facing, block);
        if (!storage.isResourceBlank()) push(level, pos, facing);
    }

    private void push(ServerLevel level, BlockPos pos, Direction facing) {
        for (Direction direction : DIRECTIONS) {
            if (direction == facing || storage.amount <= 0) continue;
            BlockPos target = pos.relative(direction);
            if (level.getBlockState(target).getBlock() instanceof TransferBusBlock) continue;
            BlockApiCache<Storage<FluidVariant>, Direction> cache = outputs[direction.ordinal()];
            if (cache == null) cache = outputs[direction.ordinal()] = BlockApiCache.create(FluidStorage.SIDED, level, target);
            Storage<FluidVariant> found = cache.find(direction.getOpposite());
            if (found != null) StorageUtil.move(storage, found, variant -> true, Long.MAX_VALUE, null);
        }
    }

    private void pump(ServerLevel level, BlockPos pos, Direction facing, PumpBlock block) {
        if (energy.amount < PumpBlock.ENERGY_PER_BUCKET) return;
        int radius = block.radius();
        int side = 2 * radius + 1;
        int layer = side * side;
        int total = layer * block.depth();
        Direction across = facing.getAxis() == Direction.Axis.X ? Direction.UP : Direction.EAST;
        Direction along = facing.getAxis() == Direction.Axis.Z ? Direction.UP : Direction.SOUTH;
        int taken = 0;
        for (int budget = block.scan(); budget > 0 && taken < block.blocks(); budget--) {
            if (cursor >= total) {
                cursor = 0;
                if (!found) {
                    sleep = IDLE_TICKS;
                    status = Status.IDLE;
                    return;
                }
                found = false;
            }
            int index = cursor++;
            int inLayer = index % layer;
            cursorPos.set(pos).move(facing, index / layer + 1).move(across, inLayer % side - radius).move(along, inLayer / side - radius);
            if (level.isOutsideBuildHeight(cursorPos)) continue;
            LevelChunk chunk = level.getChunkSource().getChunkNow(cursorPos.getX() >> 4, cursorPos.getZ() >> 4);
            if (chunk == null) continue;
            FluidState fluid = chunk.getFluidState(cursorPos);
            if (!fluid.isSource()) continue;
            BlockState state = chunk.getBlockState(cursorPos);
            if (!(state.getBlock() instanceof BucketPickup pickup)) continue;
            try (Transaction transaction = Transaction.openOuter()) {
                if (storage.insert(FluidVariant.of(fluid.getType()), FluidConstants.BUCKET, transaction) != FluidConstants.BUCKET) {
                    cursor--;
                    status = Status.FULL;
                    return;
                }
                if (energy.extract(PumpBlock.ENERGY_PER_BUCKET, transaction) != PumpBlock.ENERGY_PER_BUCKET) {
                    cursor--;
                    return;
                }
                if (pickup.pickupBlock(level, cursorPos, state).isEmpty()) continue;
                transaction.commit();
            }
            taken++;
            found = true;
            status = Status.WORKING;
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        TankBlockEntity.save(storage, tag);
        if (energy.amount > 0) tag.putLong("Energy", energy.amount);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        TankBlockEntity.load(storage, tag);
        energy.amount = Math.max(0, Math.min(energy.capacity, tag.getLong("Energy")));
    }

    public enum Status {
        IDLE, WORKING, FULL, NO_POWER
    }
}
