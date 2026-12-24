package com.github.drewchase.fabric.transpo.storage;
//? if neoforge && >=1.21.9 {

/*import com.github.drewchase.fabric.transpo.compat.ItemData;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.ResourceHandlerUtil;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.resource.Resource;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/^* Turns NeoForge's storages with transactions into ours, and ours into NeoForge's. Older versions use {@link HandlerItems} and the like. ^/
final class ResourceStorages {
    private ResourceStorages() {
    }

    private static int whole(long amount) {
        return (int) Math.min(amount, Integer.MAX_VALUE);
    }

    /^* How a key of ours reads as a resource of NeoForge's, and how much of ours one of its units is. ^/
    private interface Conversion<K, T extends Resource> {
        T resource(K key);

        K key(T resource);

        long unit();
    }

    private enum Items implements Conversion<ItemKey, ItemResource> {
        INSTANCE;

        @Override
        public ItemResource resource(ItemKey key) {
            return ItemResource.of(key.getItem(), ItemData.raw(key.data()));
        }

        @Override
        public ItemKey key(ItemResource resource) {
            return ItemKey.of(resource.getItem(), ItemData.of(resource.getComponentsPatch()));
        }

        @Override
        public long unit() {
            return 1;
        }
    }

    private enum Fluids implements Conversion<FluidKey, FluidResource> {
        INSTANCE;

        @Override
        public FluidResource resource(FluidKey key) {
            return FluidResource.of(key.getFluid(), ItemData.raw(key.data()));
        }

        @Override
        public FluidKey key(FluidResource resource) {
            return FluidKey.of(resource.getFluid(), ItemData.of(resource.getComponentsPatch()));
        }

        @Override
        public long unit() {
            return FluidUnits.UNIT;
        }
    }

    static Storage<ItemKey> items(ResourceHandler<ItemResource> handler) {
        return new Wrapped<>(handler, Items.INSTANCE);
    }

    static Storage<FluidKey> fluids(ResourceHandler<FluidResource> handler) {
        return new Wrapped<>(handler, Fluids.INSTANCE);
    }

    private record Wrapped<K, T extends Resource>(ResourceHandler<T> handler, Conversion<K, T> conversion) implements Storage<K> {
        /^* Fills up existing stacks first, as a hopper does. ^/
        @Override
        public long insert(K key, long maxAmount, Transaction transaction) {
            T resource = conversion.resource(key);
            int amount = whole(maxAmount / conversion.unit());
            return resource.isEmpty() || amount <= 0 ? 0 : ResourceHandlerUtil.insertStacking(handler, resource, amount, transaction.context()) * conversion.unit();
        }

        @Override
        public long extract(K key, long maxAmount, Transaction transaction) {
            T resource = conversion.resource(key);
            int amount = whole(maxAmount / conversion.unit());
            return resource.isEmpty() || amount <= 0 ? 0 : handler.extract(resource, amount, transaction.context()) * conversion.unit();
        }

        @Override
        public Iterable<View<K>> views() {
            List<View<K>> views = new ArrayList<>();
            for (int slot = 0; slot < handler.size(); slot++) {
                T resource = handler.getResource(slot);
                if (!resource.isEmpty() && handler.getAmountAsLong(slot) > 0) views.add(new Slot<>(this, slot, conversion.key(resource)));
            }
            return views;
        }
    }

    private record Slot<K, T extends Resource>(Wrapped<K, T> storage, int slot, K key) implements Storage.View<K> {
        @Override
        public K getResource() {
            return key;
        }

        @Override
        public long extract(K key, long maxAmount, Transaction transaction) {
            T resource = storage.conversion.resource(key);
            int amount = whole(maxAmount / storage.conversion.unit());
            return resource.isEmpty() || amount <= 0 ? 0 : storage.handler.extract(slot, resource, amount, transaction.context()) * storage.conversion.unit();
        }
    }

    /^* NeoForge no longer says whether a machine gives or takes energy, so this tries it out. ^/
    record WrappedEnergy(EnergyHandler handler) implements EnergyStorage {
        /^* Always, because some storages give energy without showing an amount. ^/
        @Override
        public Iterable<EnergyStorage> views() {
            return List.of(this);
        }

        @Override
        public boolean supportsInsertion() {
            try (Transaction transaction = Transaction.openAnywhere()) {
                if (handler.insert(Integer.MAX_VALUE, transaction.context()) > 0) return true;
                // Perhaps it is only full.
                if (handler.extract(Integer.MAX_VALUE, transaction.context()) > 0) return handler.insert(Integer.MAX_VALUE, transaction.context()) > 0;
                return getAmount() > 0 && getAmount() >= getCapacity();
            }
        }

        @Override
        public boolean supportsExtraction() {
            try (Transaction transaction = Transaction.openAnywhere()) {
                if (handler.extract(Integer.MAX_VALUE, transaction.context()) > 0) return true;
                // Perhaps it is only empty.
                if (handler.insert(Integer.MAX_VALUE, transaction.context()) > 0) return handler.extract(Integer.MAX_VALUE, transaction.context()) > 0;
                return getAmount() <= 0;
            }
        }

        @Override
        public long insert(long maxAmount, Transaction transaction) {
            return maxAmount <= 0 ? 0 : handler.insert(whole(maxAmount), transaction.context());
        }

        @Override
        public long extract(long maxAmount, Transaction transaction) {
            return maxAmount <= 0 ? 0 : handler.extract(whole(maxAmount), transaction.context());
        }

        @Override
        public long getAmount() {
            return handler.getAmountAsLong();
        }

        @Override
        public long getCapacity() {
            return handler.getCapacityAsLong();
        }
    }

    /^* For storages that only take items, such as the void generator. They look like one slot that is always empty. ^/
    record ExposedItems(Supplier<? extends @Nullable Storage<ItemKey>> source) implements ResourceHandler<ItemResource>, Exposed<Storage<ItemKey>> {
        @Override
        public int size() {
            return 1;
        }

        @Override
        public ItemResource getResource(int slot) {
            return ItemResource.EMPTY;
        }

        @Override
        public long getAmountAsLong(int slot) {
            return 0;
        }

        @Override
        public long getCapacityAsLong(int slot, ItemResource resource) {
            return resource.isEmpty() ? 64 : resource.getMaxStackSize();
        }

        @Override
        public boolean isValid(int slot, ItemResource resource) {
            return true;
        }

        @Override
        public int insert(int slot, ItemResource resource, int amount, TransactionContext transaction) {
            Storage<ItemKey> storage = storage();
            return storage == null || resource.isEmpty() || amount <= 0 ? 0 : (int) storage.insert(Items.INSTANCE.key(resource), amount, Transaction.of(transaction));
        }

        @Override
        public int extract(int slot, ItemResource resource, int amount, TransactionContext transaction) {
            return 0;
        }
    }

    /^* One of our tanks. Others only see and move whole thousandths of a bucket. ^/
    record ExposedFluids(Supplier<? extends @Nullable Storage<FluidKey>> source) implements ResourceHandler<FluidResource>, Exposed<Storage<FluidKey>> {
        private @Nullable FluidStorage tank() {
            return (FluidStorage) storage();
        }

        @Override
        public int size() {
            return 1;
        }

        @Override
        public FluidResource getResource(int index) {
            FluidStorage tank = tank();
            return tank == null || tank.getAmount() < FluidUnits.UNIT ? FluidResource.EMPTY : Fluids.INSTANCE.resource(tank.getResource());
        }

        @Override
        public long getAmountAsLong(int index) {
            FluidStorage tank = tank();
            return tank == null || tank.isEmpty() ? 0 : tank.getAmount() / FluidUnits.UNIT;
        }

        @Override
        public long getCapacityAsLong(int index, FluidResource resource) {
            FluidStorage tank = tank();
            return tank == null ? 0 : tank.getCapacity() / FluidUnits.UNIT;
        }

        @Override
        public boolean isValid(int index, FluidResource resource) {
            return true;
        }

        @Override
        public int insert(int index, FluidResource resource, int amount, TransactionContext transaction) {
            return move(resource, amount, transaction, true);
        }

        @Override
        public int extract(int index, FluidResource resource, int amount, TransactionContext transaction) {
            return move(resource, amount, transaction, false);
        }

        private int move(FluidResource resource, int amount, TransactionContext transaction, boolean in) {
            FluidStorage tank = tank();
            if (tank == null || resource.isEmpty() || amount <= 0) return 0;
            FluidKey fluid = Fluids.INSTANCE.key(resource);
            int possible = attempt(tank, fluid, amount, transaction, in, false);
            return possible <= 0 ? 0 : attempt(tank, fluid, possible, transaction, in, true);
        }

        private static int attempt(FluidStorage tank, FluidKey fluid, int amount, TransactionContext outer, boolean in, boolean commit) {
            try (Transaction transaction = Transaction.openIn(outer)) {
                long wanted = amount * FluidUnits.UNIT;
                long moved = in ? tank.insert(fluid, wanted, transaction) : tank.extract(fluid, wanted, transaction);
                if (commit) transaction.commit();
                return FluidUnits.units(moved);
            }
        }
    }

    record ExposedEnergy(Supplier<? extends @Nullable EnergyStorage> source) implements EnergyHandler, Exposed<EnergyStorage> {
        @Override
        public long getAmountAsLong() {
            EnergyStorage storage = storage();
            return storage == null ? 0 : storage.getAmount();
        }

        @Override
        public long getCapacityAsLong() {
            EnergyStorage storage = storage();
            return storage == null ? 0 : storage.getCapacity();
        }

        @Override
        public int insert(int amount, TransactionContext transaction) {
            EnergyStorage storage = storage();
            return storage == null || amount <= 0 ? 0 : (int) storage.insert(amount, Transaction.of(transaction));
        }

        @Override
        public int extract(int amount, TransactionContext transaction) {
            EnergyStorage storage = storage();
            return storage == null || amount <= 0 ? 0 : (int) storage.extract(amount, Transaction.of(transaction));
        }
    }
}
*///?}
