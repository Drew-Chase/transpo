package com.github.drewchase.fabric.transpo.block.entity;

import com.github.drewchase.fabric.transpo.block.TransferBusBlock;
import com.github.drewchase.fabric.transpo.block.VoidGeneratorBlock;
import com.github.drewchase.fabric.transpo.registry.TranspoRegistries;
import net.fabricmc.fabric.api.lookup.v1.block.BlockApiCache;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageView;
import net.fabricmc.fabric.api.transfer.v1.storage.base.InsertionOnlyStorage;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import team.reborn.energy.api.EnergyStorage;
import team.reborn.energy.api.EnergyStorageUtil;
import team.reborn.energy.api.base.LimitingEnergyStorage;
import team.reborn.energy.api.base.SimpleEnergyStorage;

import java.util.Collections;
import java.util.Iterator;

public class VoidGeneratorBlockEntity extends BlockEntity {
    private static final int SECOND = 20;
    private static final Direction[] DIRECTIONS = Direction.values();

    private final SimpleEnergyStorage energy = new SimpleEnergyStorage(VoidGeneratorBlock.CAPACITY, Long.MAX_VALUE, Long.MAX_VALUE) {
        @Override
        protected void onFinalCommit() {
            setChanged();
            if (amount > last) made += amount - last;
            else sent += last - amount;
            last = amount;
        }
    };
    private final EnergyStorage output = new LimitingEnergyStorage(energy, 0, Long.MAX_VALUE);
    private final Storage<ItemVariant> input = new Input();
    @SuppressWarnings("unchecked")
    private final BlockApiCache<EnergyStorage, Direction>[] outputs = new BlockApiCache[DIRECTIONS.length];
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

    public Storage<ItemVariant> items(Direction side) {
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
        itemsPerSecond = (int) (made / VoidGeneratorBlock.ENERGY_PER_ITEM);
        energyPerTick = (int) ((sent + SECOND - 1) / SECOND);
        made = sent = 0;
        if (state.getValue(VoidGeneratorBlock.LIT) != itemsPerSecond > 0) level.setBlock(pos, state.setValue(VoidGeneratorBlock.LIT, itemsPerSecond > 0), Block.UPDATE_CLIENTS);
    }

    private void push(ServerLevel level, BlockPos pos) {
        for (Direction direction : DIRECTIONS) {
            if (energy.amount <= 0) return;
            BlockPos target = pos.relative(direction);
            if (level.getBlockState(target).getBlock() instanceof TransferBusBlock) continue;
            BlockApiCache<EnergyStorage, Direction> cache = outputs[direction.ordinal()];
            if (cache == null) cache = outputs[direction.ordinal()] = BlockApiCache.create(EnergyStorage.SIDED, level, target);
            EnergyStorage found = cache.find(direction.getOpposite());
            if (found != null && found.supportsInsertion()) EnergyStorageUtil.move(energy, found, Long.MAX_VALUE, null);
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
        energy.amount = last = Math.max(0, Math.min(energy.capacity, tag.getLong("Energy")));
    }

    /** Takes only as many items as there is room for their energy, so none are destroyed for nothing. */
    private final class Input implements InsertionOnlyStorage<ItemVariant> {
        @Override
        public long insert(ItemVariant resource, long maxAmount, TransactionContext transaction) {
            long items = Math.min(maxAmount, (energy.capacity - energy.amount) / VoidGeneratorBlock.ENERGY_PER_ITEM);
            if (resource.isBlank() || items <= 0) return 0;
            return energy.insert(items * VoidGeneratorBlock.ENERGY_PER_ITEM, transaction) / VoidGeneratorBlock.ENERGY_PER_ITEM;
        }

        @Override
        public Iterator<StorageView<ItemVariant>> iterator() {
            return Collections.emptyIterator();
        }
    }
}
