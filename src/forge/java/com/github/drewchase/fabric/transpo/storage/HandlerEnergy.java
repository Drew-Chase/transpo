package com.github.drewchase.fabric.transpo.storage;
//? if !(neoforge && >=1.21.9) {

import net.minecraftforge.energy.IEnergyStorage;

import java.util.List;

/** The energy of a machine of another mod. One FE is one E. See {@link HandlerItems}. */
final class HandlerEnergy extends SnapshotParticipant<HandlerEnergy.Promises> implements EnergyStorage, Storage.Immediate<Energy> {
    private final IEnergyStorage handler;
    private Promises promises = new Promises(0, 0);

    HandlerEnergy(IEnergyStorage handler) {
        this.handler = handler;
    }

    record Promises(int in, int out) {
    }

    private static int clamp(long amount) {
        return (int) Math.min(amount, Integer.MAX_VALUE);
    }

    @Override
    public boolean supportsInsertion() {
        return handler.canReceive();
    }

    @Override
    public boolean supportsExtraction() {
        return handler.canExtract();
    }

    @Override
    public long insert(long maxAmount, Transaction transaction) {
        int promised = promises.in;
        int in = handler.receiveEnergy(clamp(promised + maxAmount), true);
        if (in <= promised) return 0;
        updateSnapshots(transaction);
        promises = new Promises(in, promises.out);
        return in - promised;
    }

    @Override
    public long extract(long maxAmount, Transaction transaction) {
        int promised = promises.out;
        int out = handler.extractEnergy(clamp(promised + maxAmount), true);
        if (out <= promised) return 0;
        updateSnapshots(transaction);
        promises = new Promises(promises.in, out);
        return out - promised;
    }

    @Override
    public long insertNow(Energy energy, long maxAmount) {
        return handler.receiveEnergy(clamp(maxAmount), false);
    }

    @Override
    public long extractNow(Energy energy, long maxAmount) {
        return handler.extractEnergy(clamp(maxAmount), false);
    }

    /** Always, because some storages give energy without showing an amount. */
    @Override
    public Iterable<EnergyStorage> views() {
        return List.of(this);
    }

    @Override
    public long getAmount() {
        return handler.getEnergyStored();
    }

    @Override
    public long getCapacity() {
        return handler.getMaxEnergyStored();
    }

    @Override
    protected Promises createSnapshot() {
        return promises;
    }

    @Override
    protected void readSnapshot(Promises snapshot) {
        promises = snapshot;
    }

    @Override
    protected void onFinalCommit() {
        promises = new Promises(0, 0);
        throw new IllegalStateException("Changes to storages of other mods must go through Moves");
    }
}
//?}
