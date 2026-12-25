package com.github.drewchase.fabric.transpo.block.entity;

import com.github.drewchase.fabric.transpo.compat.ModBlockEntity;
import com.github.drewchase.fabric.transpo.block.PumpBlock;
import com.github.drewchase.fabric.transpo.block.TransferBusBlock;
import com.github.drewchase.fabric.transpo.config.Settings;
import com.github.drewchase.fabric.transpo.registry.TranspoRegistries;
import com.github.drewchase.fabric.transpo.storage.BlockStorages;
import com.github.drewchase.fabric.transpo.storage.Energy;
import com.github.drewchase.fabric.transpo.storage.EnergyStorage;
import com.github.drewchase.fabric.transpo.storage.FluidKey;
import com.github.drewchase.fabric.transpo.storage.FluidStorage;
import com.github.drewchase.fabric.transpo.storage.Moves;
import com.github.drewchase.fabric.transpo.storage.SimpleEnergyStorage;
import com.github.drewchase.fabric.transpo.storage.SimpleFluidStorage;
import com.github.drewchase.fabric.transpo.storage.Storage;
import com.github.drewchase.fabric.transpo.storage.Transaction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.BucketPickup;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.material.FluidState;
import org.jetbrains.annotations.Nullable;

public class PumpBlockEntity extends ModBlockEntity {
    private static final int IDLE_TICKS = 40;
    private static final Direction[] DIRECTIONS = Direction.values();

    private final SimpleFluidStorage storage = new SimpleFluidStorage() {
        @Override
        public long getCapacity() {
            return ((PumpBlock) getBlockState().getBlock()).buffer();
        }

        @Override
        protected void onFinalCommit() {
            setChanged();
        }
    };
    private final FluidStorage exposed = storage.extractOnly();
    private final SimpleEnergyStorage energy;
    private final EnergyStorage energyInput;
    @SuppressWarnings("unchecked")
    private final BlockStorages.Cache<Storage<FluidKey>>[] outputs = new BlockStorages.Cache[DIRECTIONS.length];
    private final BlockPos.MutableBlockPos cursorPos = new BlockPos.MutableBlockPos();
    private int cursor;
    private int cooldown;
    private int sleep;
    private boolean found;
    private Status status = Status.IDLE;

    public PumpBlockEntity(BlockPos pos, BlockState state) {
        super(TranspoRegistries.PUMP_BLOCK_ENTITY, pos, state);
        energy = new SimpleEnergyStorage(((PumpBlock) state.getBlock())::energyCapacity, Long.MAX_VALUE, Long.MAX_VALUE) {
            @Override
            protected void onFinalCommit() {
                setChanged();
            }
        };
        energyInput = energy.insertOnly();
    }

    /** What buses, cables and machines see: no side may drain the energy, and the nozzle takes nothing. */
    public @Nullable EnergyStorage energy(@Nullable Direction side) {
        return side != null && side == getBlockState().getValue(PumpBlock.FACING) ? null : energyInput;
    }

    public FluidKey fluid() {
        return storage.fluid;
    }

    public long amount() {
        return storage.amount;
    }

    public long energyAmount() {
        return energy.amount;
    }

    public Status status() {
        if (!Settings.PUMPS.on()) return Status.DISABLED;
        return energy.amount < Settings.PUMP_ENERGY.get() ? Status.NO_POWER : status;
    }

    public @Nullable FluidStorage storage(@Nullable Direction side) {
        return side != null && side == getBlockState().getValue(PumpBlock.FACING) ? null : exposed;
    }

    public void tick(ServerLevel level, BlockPos pos, BlockState state) {
        PumpBlock block = (PumpBlock) state.getBlock();
        if (++cooldown < block.interval()) return;
        cooldown = 0;
        Direction facing = state.getValue(PumpBlock.FACING);
        if (sleep > 0) sleep -= block.interval();
        else if (Settings.PUMPS.on()) pump(level, pos, facing, block);
        if (!storage.isEmpty()) push(level, pos, facing);
    }

    private void push(ServerLevel level, BlockPos pos, Direction facing) {
        for (Direction direction : DIRECTIONS) {
            if (direction == facing || storage.amount <= 0) continue;
            BlockPos target = pos.relative(direction);
            if (level.getBlockState(target).getBlock() instanceof TransferBusBlock) continue;
            BlockStorages.Cache<Storage<FluidKey>> cache = outputs[direction.ordinal()];
            if (cache == null) cache = outputs[direction.ordinal()] = BlockStorages.FLUIDS.cache(level, target);
            Storage<FluidKey> found = cache.find(direction.getOpposite());
            FluidKey fluid = storage.fluid;
            if (found != null && found.supportsInsertion()) Moves.move(storage, found, fluid, storage.amount, rest -> storage.putBack(fluid, rest));
        }
    }

    private void pump(ServerLevel level, BlockPos pos, Direction facing, PumpBlock block) {
        long cost = Settings.PUMP_ENERGY.get();
        if (energy.amount < cost) return;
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
                if (storage.insert(FluidKey.of(fluid.getType()), FluidStorage.BUCKET, transaction) != FluidStorage.BUCKET) {
                    cursor--;
                    status = Status.FULL;
                    return;
                }
                if (energy.extract(cost, transaction) != cost) {
                    cursor--;
                    return;
                }
                //? if >=1.20.2 {
                /*if (pickup.pickupBlock(null, level, cursorPos, state).isEmpty()) continue;
                *///?} else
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
        storage.save(tag);
        if (energy.amount > 0) tag.putLong("Energy", energy.amount);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        storage.load(tag);
        energy.amount = Math.max(0, tag.getLong("Energy"));
    }

    public enum Status {
        IDLE, WORKING, FULL, NO_POWER, DISABLED
    }
}
