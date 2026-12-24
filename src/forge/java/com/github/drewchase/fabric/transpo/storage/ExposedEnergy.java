package com.github.drewchase.fabric.transpo.storage;
//? if !(neoforge && >=1.21.9) {

import net.minecraftforge.energy.IEnergyStorage;
import org.jetbrains.annotations.Nullable;

import java.util.function.Supplier;

/** The energy of one of our blocks. Forge counts in ints, so larger amounts show as the largest one. */
record ExposedEnergy(Supplier<? extends @Nullable EnergyStorage> source) implements IEnergyStorage, Exposed<EnergyStorage> {
    @Override
    public int receiveEnergy(int maxAmount, boolean simulate) {
        EnergyStorage storage = storage();
        if (storage == null || maxAmount <= 0) return 0;
        try (Transaction transaction = Transaction.openAnywhere()) {
            long moved = storage.insert(maxAmount, transaction);
            if (!simulate) transaction.commit();
            return (int) moved;
        }
    }

    @Override
    public int extractEnergy(int maxAmount, boolean simulate) {
        EnergyStorage storage = storage();
        if (storage == null || maxAmount <= 0) return 0;
        try (Transaction transaction = Transaction.openAnywhere()) {
            long moved = storage.extract(maxAmount, transaction);
            if (!simulate) transaction.commit();
            return (int) moved;
        }
    }

    @Override
    public int getEnergyStored() {
        EnergyStorage storage = storage();
        return storage == null ? 0 : (int) Math.min(storage.getAmount(), Integer.MAX_VALUE);
    }

    @Override
    public int getMaxEnergyStored() {
        EnergyStorage storage = storage();
        return storage == null ? 0 : (int) Math.min(storage.getCapacity(), Integer.MAX_VALUE);
    }

    @Override
    public boolean canExtract() {
        EnergyStorage storage = storage();
        return storage != null && storage.supportsExtraction();
    }

    @Override
    public boolean canReceive() {
        EnergyStorage storage = storage();
        return storage != null && storage.supportsInsertion();
    }
}
//?}
