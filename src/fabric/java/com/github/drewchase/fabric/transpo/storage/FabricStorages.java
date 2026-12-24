package com.github.drewchase.fabric.transpo.storage;

import com.github.drewchase.fabric.transpo.compat.ItemData;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageUtil;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageView;
import net.fabricmc.fabric.api.transfer.v1.storage.TransferVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.base.SingleSlotStorage;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;

import java.util.Collections;
import java.util.Iterator;
import java.util.List;

/** Turns Fabric's storages into ours, and ours into Fabric's. Going there and back gives the original again. */
final class FabricStorages {
    private FabricStorages() {
    }

    /** How a key of ours reads as a variant of Fabric's. Amounts are the same on both sides. */
    private interface Conversion<R, V extends TransferVariant<?>> {
        V variant(R key);

        R key(V variant);

        default long insert(net.fabricmc.fabric.api.transfer.v1.storage.Storage<V> storage, V variant, long maxAmount, TransactionContext transaction) {
            return storage.insert(variant, maxAmount, transaction);
        }
    }

    enum Items implements Conversion<ItemKey, ItemVariant> {
        INSTANCE;

        static Storage<ItemKey> wrap(net.fabricmc.fabric.api.transfer.v1.storage.Storage<ItemVariant> storage) {
            return FabricStorages.wrap(storage, INSTANCE);
        }

        static net.fabricmc.fabric.api.transfer.v1.storage.Storage<ItemVariant> expose(Storage<ItemKey> storage) {
            return FabricStorages.expose(storage, INSTANCE);
        }

        @Override
        public ItemVariant variant(ItemKey key) {
            return ItemVariant.of(key.getItem(), ItemData.raw(key.data()));
        }

        @Override
        public ItemKey key(ItemVariant variant) {
            return ItemKey.of(variant.getItem(), ItemData.of(variant./*? if >=26.1 {*//*getComponentsPatch*//*?} elif >=1.20.5 {*//*getComponents*//*?} else {*/getNbt/*?}*/()));
        }

        /** Fills up existing stacks first, as a hopper does. */
        @Override
        public long insert(net.fabricmc.fabric.api.transfer.v1.storage.Storage<ItemVariant> storage, ItemVariant variant, long maxAmount, TransactionContext transaction) {
            //? if >=1.19.4 {
            return StorageUtil.tryInsertStacking(storage, variant, maxAmount, transaction);
            //?} else
            /*return storage instanceof net.fabricmc.fabric.api.transfer.v1.item.InventoryStorage slots ? StorageUtil.insertStacking(slots.getSlots(), variant, maxAmount, transaction) : storage.insert(variant, maxAmount, transaction);*/
        }
    }

    enum Fluids implements Conversion<FluidKey, FluidVariant> {
        INSTANCE;

        static Storage<FluidKey> wrap(net.fabricmc.fabric.api.transfer.v1.storage.Storage<FluidVariant> storage) {
            return FabricStorages.wrap(storage, INSTANCE);
        }

        static net.fabricmc.fabric.api.transfer.v1.storage.Storage<FluidVariant> expose(Storage<FluidKey> storage) {
            return FabricStorages.expose(storage, INSTANCE);
        }

        @Override
        public FluidVariant variant(FluidKey key) {
            return FluidVariant.of(key.getFluid(), ItemData.raw(key.data()));
        }

        @Override
        public FluidKey key(FluidVariant variant) {
            return FluidKey.of(variant.getFluid(), ItemData.of(variant./*? if >=26.1 {*//*getComponentsPatch*//*?} elif >=1.20.5 {*//*getComponents*//*?} else {*/getNbt/*?}*/()));
        }
    }

    @SuppressWarnings("unchecked")
    private static <R, V extends TransferVariant<?>> Storage<R> wrap(net.fabricmc.fabric.api.transfer.v1.storage.Storage<V> storage, Conversion<R, V> conversion) {
        if (storage instanceof Exposed<?, ?> ours) return (Storage<R>) ours.storage;
        if (storage instanceof ExposedTank ours) return (Storage<R>) ours.storage;
        return new Wrapped<>(storage, conversion);
    }

    @SuppressWarnings("unchecked")
    private static <R, V extends TransferVariant<?>> net.fabricmc.fabric.api.transfer.v1.storage.Storage<V> expose(Storage<R> storage, Conversion<R, V> conversion) {
        if (storage instanceof FluidStorage tank) return (net.fabricmc.fabric.api.transfer.v1.storage.Storage<V>) new ExposedTank(tank);
        return new Exposed<>(storage, conversion);
    }

    private record Wrapped<R, V extends TransferVariant<?>>(net.fabricmc.fabric.api.transfer.v1.storage.Storage<V> storage, Conversion<R, V> conversion) implements Storage<R> {
        @Override
        public boolean supportsInsertion() {
            return storage.supportsInsertion();
        }

        @Override
        public boolean supportsExtraction() {
            return storage.supportsExtraction();
        }

        @Override
        public long insert(R resource, long maxAmount, Transaction transaction) {
            return conversion.insert(storage, conversion.variant(resource), maxAmount, transaction.context());
        }

        @Override
        public long extract(R resource, long maxAmount, Transaction transaction) {
            return storage.extract(conversion.variant(resource), maxAmount, transaction.context());
        }

        @Override
        public Iterable<View<R>> views() {
            return () -> {
                Iterator<StorageView<V>> views = FabricStorages.views(storage);
                return new Iterator<>() {
                    @Override
                    public boolean hasNext() {
                        return views.hasNext();
                    }

                    @Override
                    public View<R> next() {
                        return new WrappedView<>(views.next(), conversion);
                    }
                };
            };
        }
    }

    /** The views that hold something. */
    static <V extends TransferVariant<?>> Iterator<StorageView<V>> views(net.fabricmc.fabric.api.transfer.v1.storage.Storage<V> storage) {
        //? if >=1.19.4 {
        return storage.nonEmptyIterator();
        //?} else {
        /*List<StorageView<V>> views = new java.util.ArrayList<>();
        //? if >=1.19 {
        /^for (StorageView<V> view : storage) if (!view.isResourceBlank() && view.getAmount() > 0) views.add(view);
        ^///?} else {
        // The iterator ends with its transaction, but the views stay valid.
        TransactionContext current = net.fabricmc.fabric.api.transfer.v1.transaction.Transaction.getCurrentUnsafe();
        try (var transaction = net.fabricmc.fabric.api.transfer.v1.transaction.Transaction.openNested(current)) {
            for (StorageView<V> view : storage.iterable(transaction)) if (!view.isResourceBlank() && view.getAmount() > 0) views.add(view);
        }
        //?}
        return views.iterator();
        *///?}
    }

    private record WrappedView<R, V extends TransferVariant<?>>(StorageView<V> view, Conversion<R, V> conversion) implements Storage.View<R> {
        @Override
        public R getResource() {
            return conversion.key(view.getResource());
        }

        @Override
        public long extract(R resource, long maxAmount, Transaction transaction) {
            return view.extract(conversion.variant(resource), maxAmount, transaction.context());
        }
    }

    /** One of our storages without contents to show, such as the input of the void generator. */
    private record Exposed<R, V extends TransferVariant<?>>(Storage<R> storage, Conversion<R, V> conversion) implements net.fabricmc.fabric.api.transfer.v1.storage.Storage<V> {
        @Override
        public boolean supportsInsertion() {
            return storage.supportsInsertion();
        }

        @Override
        public boolean supportsExtraction() {
            return storage.supportsExtraction();
        }

        @Override
        public long insert(V resource, long maxAmount, TransactionContext transaction) {
            return storage.insert(conversion.key(resource), maxAmount, Transaction.of(transaction));
        }

        @Override
        public long extract(V resource, long maxAmount, TransactionContext transaction) {
            return storage.extract(conversion.key(resource), maxAmount, Transaction.of(transaction));
        }

        @Override
        public Iterator<StorageView<V>> iterator(/*? if <1.19 {*//*TransactionContext transaction*//*?}*/) {
            return Collections.emptyIterator();
        }
    }

    private record ExposedTank(FluidStorage storage) implements SingleSlotStorage<FluidVariant> {
        @Override
        public boolean supportsInsertion() {
            return storage.supportsInsertion();
        }

        @Override
        public boolean supportsExtraction() {
            return storage.supportsExtraction();
        }

        @Override
        public long insert(FluidVariant resource, long maxAmount, TransactionContext transaction) {
            return storage.insert(Fluids.INSTANCE.key(resource), maxAmount, Transaction.of(transaction));
        }

        @Override
        public long extract(FluidVariant resource, long maxAmount, TransactionContext transaction) {
            return storage.extract(Fluids.INSTANCE.key(resource), maxAmount, Transaction.of(transaction));
        }

        @Override
        public boolean isResourceBlank() {
            return storage.isEmpty();
        }

        @Override
        public FluidVariant getResource() {
            return Fluids.INSTANCE.variant(storage.getResource());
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
