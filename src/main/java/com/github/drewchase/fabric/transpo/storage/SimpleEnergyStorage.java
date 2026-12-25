package com.github.drewchase.fabric.transpo.storage;

import java.util.function.LongSupplier;

/** An energy buffer with limits per operation. */
public class SimpleEnergyStorage extends SnapshotParticipant<Long> implements EnergyStorage {
    private final LongSupplier capacity;
    public final long maxInsert;
    public final long maxExtract;
    public long amount;

    public SimpleEnergyStorage(long capacity, long maxInsert, long maxExtract) {
        this(() -> capacity, maxInsert, maxExtract);
    }

    /** With a capacity that can change. What is stored stays, also if it becomes more than that. */
    public SimpleEnergyStorage(LongSupplier capacity, long maxInsert, long maxExtract) {
        this.capacity = capacity;
        this.maxInsert = maxInsert;
        this.maxExtract = maxExtract;
    }

    @Override
    public boolean supportsInsertion() {
        return maxInsert > 0;
    }

    @Override
    public boolean supportsExtraction() {
        return maxExtract > 0;
    }

    @Override
    public long insert(long maxAmount, Transaction transaction) {
        long inserted = Math.min(maxInsert, Math.min(maxAmount, getCapacity() - amount));
        if (inserted <= 0) return 0;
        updateSnapshots(transaction);
        amount += inserted;
        return inserted;
    }

    @Override
    public long extract(long maxAmount, Transaction transaction) {
        long extracted = Math.min(maxExtract, Math.min(maxAmount, amount));
        if (extracted <= 0) return 0;
        updateSnapshots(transaction);
        amount -= extracted;
        return extracted;
    }

    /** Takes back what a machine refused after all, also above the capacity. */
    public void putBack(long rest) {
        amount += rest;
        onFinalCommit();
    }

    @Override
    public long getAmount() {
        return amount;
    }

    @Override
    public long getCapacity() {
        return capacity.getAsLong();
    }

    @Override
    protected Long createSnapshot() {
        return amount;
    }

    @Override
    protected void readSnapshot(Long snapshot) {
        amount = snapshot;
    }
}
