package com.github.drewchase.fabric.transpo.storage;

import java.util.List;

/** Stores energy (E). One E is one unit of Team Reborn Energy, and one FE on Forge and NeoForge. */
public interface EnergyStorage extends Storage<Energy>, Storage.View<Energy> {
    long insert(long maxAmount, Transaction transaction);

    long extract(long maxAmount, Transaction transaction);

    long getAmount();

    long getCapacity();

    @Override
    default long insert(Energy energy, long maxAmount, Transaction transaction) {
        return insert(maxAmount, transaction);
    }

    @Override
    default long extract(Energy energy, long maxAmount, Transaction transaction) {
        return extract(maxAmount, transaction);
    }

    @Override
    default Energy getResource() {
        return Energy.E;
    }

    @Override
    default Iterable<EnergyStorage> views() {
        return getAmount() > 0 ? List.of(this) : List.of();
    }

    /** The same storage, but it only takes energy. */
    default EnergyStorage insertOnly() {
        return new OneWay(this, true);
    }

    /** The same storage, but it only gives energy. */
    default EnergyStorage extractOnly() {
        return new OneWay(this, false);
    }

    record OneWay(EnergyStorage storage, boolean in) implements EnergyStorage {
        @Override
        public boolean supportsInsertion() {
            return in && storage.supportsInsertion();
        }

        @Override
        public boolean supportsExtraction() {
            return !in && storage.supportsExtraction();
        }

        @Override
        public long insert(long maxAmount, Transaction transaction) {
            return in ? storage.insert(maxAmount, transaction) : 0;
        }

        @Override
        public long extract(long maxAmount, Transaction transaction) {
            return in ? 0 : storage.extract(maxAmount, transaction);
        }

        @Override
        public long getAmount() {
            return storage.getAmount();
        }

        @Override
        public long getCapacity() {
            return storage.getCapacity();
        }
    }
}
