package com.github.drewchase.fabric.transpo.portal;

import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.fabricmc.fabric.api.transfer.v1.transaction.base.SnapshotParticipant;
import team.reborn.energy.api.EnergyStorage;

import java.util.function.LongSupplier;

/** The buffer of a power module. Everything around it can fill it, at a limited rate, but only trips empty it. */
public final class PortalEnergy extends SnapshotParticipant<PortalEnergy.State> implements EnergyStorage {
    public static final long CAPACITY = 100_000;
    /** Per tick, from all sides together. */
    public static final long MAX_INPUT = 512;

    private final LongSupplier time;
    private final Runnable onChange;
    private State state = new State(0, 0, Long.MIN_VALUE);

    public PortalEnergy(LongSupplier time, Runnable onChange) {
        this.time = time;
        this.onChange = onChange;
    }

    public void load(long amount) {
        state = new State(Math.max(0, Math.min(CAPACITY, amount)), 0, Long.MIN_VALUE);
    }

    @Override
    public long insert(long maxAmount, TransactionContext transaction) {
        long now = time.getAsLong();
        long received = state.tick == now ? state.received : 0;
        long inserted = Math.min(maxAmount, Math.min(MAX_INPUT - received, CAPACITY - state.amount));
        if (inserted <= 0) return 0;
        updateSnapshots(transaction);
        state = new State(state.amount + inserted, received + inserted, now);
        return inserted;
    }

    @Override
    public boolean supportsExtraction() {
        return false;
    }

    @Override
    public long extract(long maxAmount, TransactionContext transaction) {
        return 0;
    }

    long spend(long maxAmount, TransactionContext transaction) {
        long spent = Math.min(maxAmount, state.amount);
        if (spent <= 0) return 0;
        updateSnapshots(transaction);
        state = new State(state.amount - spent, state.received, state.tick);
        return spent;
    }

    @Override
    public long getAmount() {
        return state.amount;
    }

    @Override
    public long getCapacity() {
        return CAPACITY;
    }

    @Override
    protected State createSnapshot() {
        return state;
    }

    @Override
    protected void readSnapshot(State snapshot) {
        state = snapshot;
    }

    @Override
    protected void onFinalCommit() {
        onChange.run();
    }

    protected record State(long amount, long received, long tick) {
    }
}
