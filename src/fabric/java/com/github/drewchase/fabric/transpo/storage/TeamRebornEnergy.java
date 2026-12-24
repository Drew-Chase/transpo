package com.github.drewchase.fabric.transpo.storage;

import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;

import java.util.List;

/**
 * The energy that mods on Fabric agree on. Those mods bring its API along, so without one of them it may be missing, and
 * nothing outside this class may touch it.
 */
final class TeamRebornEnergy {
    static final String MOD_ID = "team_reborn_energy";

    private TeamRebornEnergy() {
    }

    static BlockStorages.Lookup<EnergyStorage> lookup() {
        return new FabricLookup<>(team.reborn.energy.api.EnergyStorage.SIDED, WrappedEnergy::wrap, ExposedEnergy::expose);
    }

    record WrappedEnergy(team.reborn.energy.api.EnergyStorage storage) implements EnergyStorage {
        static EnergyStorage wrap(team.reborn.energy.api.EnergyStorage storage) {
            return storage instanceof ExposedEnergy ours ? ours.storage : new WrappedEnergy(storage);
        }

        /** Always, because some storages give energy without showing an amount. */
        @Override
        public Iterable<EnergyStorage> views() {
            return List.of(this);
        }

        @Override
        public boolean supportsInsertion() {
            return storage.supportsInsertion();
        }

        @Override
        public boolean supportsExtraction() {
            return storage.supportsExtraction();
        }

        @Override
        public long insert(long maxAmount, Transaction transaction) {
            return storage.insert(maxAmount, transaction.context());
        }

        @Override
        public long extract(long maxAmount, Transaction transaction) {
            return storage.extract(maxAmount, transaction.context());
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

    record ExposedEnergy(EnergyStorage storage) implements team.reborn.energy.api.EnergyStorage {
        static team.reborn.energy.api.EnergyStorage expose(EnergyStorage storage) {
            return storage instanceof WrappedEnergy theirs ? theirs.storage : new ExposedEnergy(storage);
        }

        @Override
        public boolean supportsInsertion() {
            return storage.supportsInsertion();
        }

        @Override
        public boolean supportsExtraction() {
            return storage.supportsExtraction();
        }

        @Override
        public long insert(long maxAmount, TransactionContext transaction) {
            return storage.insert(maxAmount, Transaction.of(transaction));
        }

        @Override
        public long extract(long maxAmount, TransactionContext transaction) {
            return storage.extract(maxAmount, Transaction.of(transaction));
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
