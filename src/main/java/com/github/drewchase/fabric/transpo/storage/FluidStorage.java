package com.github.drewchase.fabric.transpo.storage;

import java.util.List;

/** A storage for one fluid at a time. */
public interface FluidStorage extends Storage<FluidKey>, Storage.View<FluidKey> {
    /** Amounts of fluid are counted in these, which every loader's unit divides without a rest. */
    long BUCKET = 81_000;

    long getAmount();

    long getCapacity();

    default boolean isEmpty() {
        return getAmount() <= 0 || getResource().isBlank();
    }

    @Override
    default Iterable<FluidStorage> views() {
        return isEmpty() ? List.of() : List.of(this);
    }

    /** The same storage, but it only gives fluid. */
    default FluidStorage extractOnly() {
        return new ExtractOnly(this);
    }

    record ExtractOnly(FluidStorage storage) implements FluidStorage {
        @Override
        public boolean supportsInsertion() {
            return false;
        }

        @Override
        public long insert(FluidKey fluid, long maxAmount, Transaction transaction) {
            return 0;
        }

        @Override
        public long extract(FluidKey fluid, long maxAmount, Transaction transaction) {
            return storage.extract(fluid, maxAmount, transaction);
        }

        @Override
        public FluidKey getResource() {
            return storage.getResource();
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
