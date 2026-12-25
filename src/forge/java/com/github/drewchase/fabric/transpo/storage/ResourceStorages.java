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
        /^* Some pipes only show a handler without slots, so that others see where they connect. ^/
        @Override
        public boolean supportsInsertion() {
            return handler.size() > 0;
        }

        @Override
        public boolean supportsExtraction() {
            return handler.size() > 0;
        }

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

    /^*
     * One of our storages. The first slots are always empty and take everything. If it has {@link Slots}, more follow with what can
     * be taken out. Others only see and move whole units.
     ^/
    private interface ExposedSlots<K, T extends Resource> extends ResourceHandler<T>, Exposed<Storage<K>> {
        Conversion<K, T> conversion();

        T empty();

        /^* How many slots take something. ^/
        default int inputs() {
            return 1;
        }

        private Slots.@Nullable Part<K> part(int slot) {
            if (slot < inputs() || !(storage() instanceof Slots<K> slots)) return null;
            List<Slots.Part<K>> parts = slots.parts();
            // A part that was emptied keeps its slot for a while.
            return slot - inputs() < parts.size() && parts.get(slot - inputs()).amount() > 0 ? parts.get(slot - inputs()) : null;
        }

        @Override
        default int size() {
            return storage() instanceof Slots<K> slots ? inputs() + slots.parts().size() : inputs();
        }

        @Override
        default T getResource(int slot) {
            Slots.Part<K> part = part(slot);
            return part == null || part.amount() < conversion().unit() ? empty() : conversion().resource(part.resource());
        }

        @Override
        default long getAmountAsLong(int slot) {
            Slots.Part<K> part = part(slot);
            return part == null ? 0 : part.amount() / conversion().unit();
        }

        @Override
        default long getCapacityAsLong(int slot, T resource) {
            return storage() instanceof Slots<K> slots ? slots.capacity() / conversion().unit() : 0;
        }

        @Override
        default boolean isValid(int slot, T resource) {
            return slot < inputs();
        }

        @Override
        default int insert(int slot, T resource, int amount, TransactionContext transaction) {
            return slot < 0 || slot >= inputs() ? 0 : move(resource, amount, transaction, true);
        }

        @Override
        default int extract(int slot, T resource, int amount, TransactionContext transaction) {
            Slots.Part<K> part = part(slot);
            if (part == null || resource.isEmpty() || amount <= 0 || !part.resource().equals(conversion().key(resource))) return 0;
            if (conversion().unit() == 1 && storage() instanceof Slots<K> slots) {
                try (Transaction inner = Transaction.openIn(transaction)) {
                    long taken = slots.extractPart(slot - inputs(), amount, inner);
                    inner.commit();
                    return whole(taken);
                }
            }
            return move(resource, whole(Math.min(amount, part.amount() / conversion().unit())), transaction, false);
        }

        /^* All at once, whatever slots it is in. ^/
        @Override
        default int insert(T resource, int amount, TransactionContext transaction) {
            return move(resource, amount, transaction, true);
        }

        @Override
        default int extract(T resource, int amount, TransactionContext transaction) {
            return move(resource, amount, transaction, false);
        }

        /^* Tries it out first, so nothing smaller than a unit is moved. ^/
        default int move(T resource, int amount, TransactionContext transaction, boolean in) {
            Storage<K> storage = storage();
            if (storage == null || resource.isEmpty() || amount <= 0) return 0;
            K key = conversion().key(resource);
            if (conversion().unit() == 1) return attempt(storage, key, amount, transaction, in, true);
            int possible = attempt(storage, key, amount, transaction, in, false);
            return possible <= 0 ? 0 : attempt(storage, key, possible, transaction, in, true);
        }

        private int attempt(Storage<K> storage, K key, int amount, TransactionContext outer, boolean in, boolean commit) {
            try (Transaction transaction = Transaction.openIn(outer)) {
                long wanted = amount * conversion().unit();
                long moved = in ? storage.insert(key, wanted, transaction) : storage.extract(key, wanted, transaction);
                if (commit) transaction.commit();
                return whole(moved / conversion().unit());
            }
        }
    }

    record ExposedItems(Supplier<? extends @Nullable Storage<ItemKey>> source) implements ExposedSlots<ItemKey, ItemResource> {
        @Override
        public Conversion<ItemKey, ItemResource> conversion() {
            return Items.INSTANCE;
        }

        @Override
        public ItemResource empty() {
            return ItemResource.EMPTY;
        }

        @Override
        public int inputs() {
            return Slots.INPUTS;
        }

        @Override
        public int insert(int slot, ItemResource resource, int amount, TransactionContext transaction) {
            return ExposedSlots.super.insert(slot, resource, resource.isEmpty() ? 0 : Math.min(amount, resource.getMaxStackSize()), transaction);
        }

        @Override
        public long getCapacityAsLong(int slot, ItemResource resource) {
            return resource.isEmpty() ? 64 : resource.getMaxStackSize();
        }
    }

    record ExposedFluids(Supplier<? extends @Nullable Storage<FluidKey>> source) implements ExposedSlots<FluidKey, FluidResource> {
        @Override
        public Conversion<FluidKey, FluidResource> conversion() {
            return Fluids.INSTANCE;
        }

        @Override
        public FluidResource empty() {
            return FluidResource.EMPTY;
        }

        private @Nullable FluidStorage tank() {
            return storage() instanceof FluidStorage tank ? tank : null;
        }

        @Override
        public FluidResource getResource(int index) {
            FluidStorage tank = tank();
            return tank == null ? ExposedSlots.super.getResource(index) : tank.getAmount() < FluidUnits.UNIT ? FluidResource.EMPTY : Fluids.INSTANCE.resource(tank.getResource());
        }

        @Override
        public long getAmountAsLong(int index) {
            FluidStorage tank = tank();
            return tank == null ? ExposedSlots.super.getAmountAsLong(index) : tank.isEmpty() ? 0 : tank.getAmount() / FluidUnits.UNIT;
        }

        @Override
        public long getCapacityAsLong(int index, FluidResource resource) {
            FluidStorage tank = tank();
            return tank == null ? ExposedSlots.super.getCapacityAsLong(index, resource) : tank.getCapacity() / FluidUnits.UNIT;
        }

        @Override
        public int extract(int index, FluidResource resource, int amount, TransactionContext transaction) {
            return tank() == null ? ExposedSlots.super.extract(index, resource, amount, transaction) : move(resource, amount, transaction, false);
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
