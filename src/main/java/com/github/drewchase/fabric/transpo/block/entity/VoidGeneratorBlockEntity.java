package com.github.drewchase.fabric.transpo.block.entity;

import com.github.drewchase.fabric.transpo.compat.ModBlockEntity;
import com.github.drewchase.fabric.transpo.block.TransferBusBlock;
import com.github.drewchase.fabric.transpo.block.VoidGeneratorBlock;
import com.github.drewchase.fabric.transpo.config.Settings;
import com.github.drewchase.fabric.transpo.registry.TranspoRegistries;
import com.github.drewchase.fabric.transpo.storage.BlockStorages;
import com.github.drewchase.fabric.transpo.storage.Energy;
import com.github.drewchase.fabric.transpo.storage.EnergyStorage;
import com.github.drewchase.fabric.transpo.storage.ItemKey;
import com.github.drewchase.fabric.transpo.storage.Moves;
import com.github.drewchase.fabric.transpo.storage.SimpleEnergyStorage;
import com.github.drewchase.fabric.transpo.storage.Storage;
import com.github.drewchase.fabric.transpo.storage.Transaction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

public class VoidGeneratorBlockEntity extends ModBlockEntity {
    private static final int SECOND = 20;
    private static final Direction[] DIRECTIONS = Direction.values();

    private final SimpleEnergyStorage energy = new SimpleEnergyStorage(VoidGeneratorBlock::capacity, Long.MAX_VALUE, Long.MAX_VALUE) {
        @Override
        protected void onFinalCommit() {
            setChanged();
            if (amount > last) made += amount - last;
            else sent += last - amount;
            last = amount;
        }
    };
    private final EnergyStorage output = energy.extractOnly();
    private final Storage<ItemKey> input = new Input();
    @SuppressWarnings("unchecked")
    private final BlockStorages.Cache<EnergyStorage>[] outputs = new BlockStorages.Cache[DIRECTIONS.length];
    private long last;
    private long made;
    private long sent;
    private int age;
    private int itemsPerSecond;
    private int energyPerTick;

    public VoidGeneratorBlockEntity(BlockPos pos, BlockState state) {
        super(TranspoRegistries.VOID_GENERATOR_BLOCK_ENTITY, pos, state);
    }

    public EnergyStorage energy(Direction side) {
        return output;
    }

    public Storage<ItemKey> items(Direction side) {
        return input;
    }

    public long energyAmount() {
        return energy.amount;
    }

    public int itemsPerSecond() {
        return itemsPerSecond;
    }

    /** Energy sent out per tick, over the last second. */
    public int energyPerTick() {
        return energyPerTick;
    }

    public void tick(ServerLevel level, BlockPos pos, BlockState state) {
        if (energy.amount > 0) push(level, pos);
        if (++age < SECOND) return;
        age = 0;
        itemsPerSecond = (int) (made / Settings.GENERATOR_ENERGY.get());
        energyPerTick = (int) ((sent + SECOND - 1) / SECOND);
        made = sent = 0;
        if (state.getValue(VoidGeneratorBlock.LIT) != itemsPerSecond > 0) level.setBlock(pos, state.setValue(VoidGeneratorBlock.LIT, itemsPerSecond > 0), Block.UPDATE_CLIENTS);
    }

    private void push(ServerLevel level, BlockPos pos) {
        for (Direction direction : DIRECTIONS) {
            if (energy.amount <= 0) return;
            BlockPos target = pos.relative(direction);
            if (level.getBlockState(target).getBlock() instanceof TransferBusBlock) continue;
            BlockStorages.Cache<EnergyStorage> cache = outputs[direction.ordinal()];
            if (cache == null) cache = outputs[direction.ordinal()] = BlockStorages.ENERGY.cache(level, target);
            EnergyStorage found = cache.find(direction.getOpposite());
            if (found != null && found.supportsInsertion()) Moves.move(energy, found, Energy.E, energy.amount, energy::putBack);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        if (energy.amount > 0) tag.putLong("Energy", energy.amount);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        energy.amount = last = Math.max(0, tag.getLong("Energy"));
    }

    /** Takes only as many items as there is room for their energy, so none are destroyed for nothing. */
    private final class Input implements Storage<ItemKey> {
        @Override
        public boolean supportsExtraction() {
            return false;
        }

        @Override
        public long insert(ItemKey resource, long maxAmount, Transaction transaction) {
            long worth = Settings.GENERATOR_ENERGY.get();
            long items = Math.min(maxAmount, (energy.getCapacity() - energy.amount) / worth);
            if (resource.isBlank() || items <= 0 || !Settings.VOID_GENERATOR.on()) return 0;
            return energy.insert(items * worth, transaction) / worth;
        }

        @Override
        public long extract(ItemKey resource, long maxAmount, Transaction transaction) {
            return 0;
        }
    }
}
