package com.github.drewchase.fabric.transpo.storage;
//? if !(neoforge && >=1.21.9) {

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.IItemHandler;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The inventory of another mod or of the game. In a transaction it only notes what it promised in each slot, and asks for that
 * together with the next amount, so two promises never count the same room twice.
 */
final class HandlerItems extends SnapshotParticipant<Int2ObjectMap<HandlerItems.Promise>> implements Storage.Immediate<ItemKey> {
    private final IItemHandler handler;
    private Int2ObjectMap<Promise> promises = new Int2ObjectOpenHashMap<>();

    HandlerItems(IItemHandler handler) {
        this.handler = handler;
    }

    record Promise(ItemKey item, int in, int out) {
    }

    /** Some pipes only show a handler without slots, so that others see where they connect. */
    @Override
    public boolean supportsInsertion() {
        return handler.getSlots() > 0;
    }

    @Override
    public boolean supportsExtraction() {
        return handler.getSlots() > 0;
    }

    @Override
    public long insert(ItemKey item, long maxAmount, Transaction transaction) {
        return insert(item, maxAmount, transaction, true);
    }

    @Override
    public long insertNow(ItemKey item, long maxAmount) {
        return insert(item, maxAmount, null, false);
    }

    /** Fills up existing stacks first, as a hopper does. */
    private long insert(ItemKey item, long maxAmount, @Nullable Transaction transaction, boolean simulate) {
        if (item.isBlank() || maxAmount <= 0) return 0;
        long left = maxAmount;
        int slots = handler.getSlots();
        for (int pass = 0; pass < 2 && left > 0; pass++) {
            for (int slot = 0; slot < slots && left > 0; slot++) {
                ItemStack there = handler.getStackInSlot(slot);
                Promise promise = promises.get(slot);
                if (!there.isEmpty() && !item.matches(there) || promise != null && !promise.item.equals(item)) continue;
                boolean started = !there.isEmpty() || promise != null;
                if (started != (pass == 0)) continue;
                left -= simulate ? promise(slot, item, left, transaction) : put(slot, item, left);
            }
        }
        return maxAmount - left;
    }

    private int put(int slot, ItemKey item, long amount) {
        int count = (int) Math.min(amount, Integer.MAX_VALUE);
        return count - handler.insertItem(slot, item.toStack(count), false).getCount();
    }

    private int promise(int slot, ItemKey item, long amount, Transaction transaction) {
        Promise promise = promises.getOrDefault(slot, new Promise(item, 0, 0));
        int total = (int) Math.min(promise.in + amount, Integer.MAX_VALUE);
        int in = total - handler.insertItem(slot, item.toStack(total), true).getCount();
        if (in <= promise.in) return 0;
        updateSnapshots(transaction);
        promises.put(slot, new Promise(item, in, promise.out));
        return in - promise.in;
    }

    @Override
    public long extract(ItemKey item, long maxAmount, Transaction transaction) {
        long left = maxAmount;
        for (int slot = 0; slot < handler.getSlots() && left > 0; slot++) left -= extract(slot, item, left, transaction);
        return maxAmount - left;
    }

    private long extract(int slot, ItemKey item, long amount, Transaction transaction) {
        ItemStack there = handler.getStackInSlot(slot);
        Promise promise = promises.getOrDefault(slot, new Promise(item, 0, 0));
        if (there.isEmpty() || !item.matches(there) || !promise.item.equals(item)) return 0;
        int total = (int) Math.min(promise.out + amount, there.getCount());
        ItemStack taken = total <= 0 ? ItemStack.EMPTY : handler.extractItem(slot, total, true);
        if (taken.isEmpty() || !item.matches(taken)) return 0;
        // One call gives a stack at most, but there can be more of them.
        int out = taken.getCount() >= taken.getMaxStackSize() ? total : taken.getCount();
        if (out <= promise.out) return 0;
        updateSnapshots(transaction);
        promises.put(slot, new Promise(item, promise.in, out));
        return out - promise.out;
    }

    @Override
    public long extractNow(ItemKey item, long maxAmount) {
        long left = maxAmount;
        for (int slot = 0; slot < handler.getSlots() && left > 0; slot++) {
            while (left > 0 && item.matches(handler.getStackInSlot(slot))) {
                int taken = handler.extractItem(slot, (int) Math.min(left, Integer.MAX_VALUE), false).getCount();
                if (taken <= 0) break;
                left -= taken;
            }
        }
        return maxAmount - left;
    }

    @Override
    public Iterable<Storage.View<ItemKey>> views() {
        List<Storage.View<ItemKey>> views = new ArrayList<>();
        for (int slot = 0; slot < handler.getSlots(); slot++) {
            ItemStack stack = handler.getStackInSlot(slot);
            if (!stack.isEmpty()) views.add(new Slot(this, slot, ItemKey.of(stack)));
        }
        return views;
    }

    private record Slot(HandlerItems inventory, int slot, ItemKey item) implements Storage.View<ItemKey> {
        @Override
        public ItemKey getResource() {
            return item;
        }

        @Override
        public long extract(ItemKey item, long maxAmount, Transaction transaction) {
            return inventory.extract(slot, item, maxAmount, transaction);
        }
    }

    @Override
    protected Int2ObjectMap<Promise> createSnapshot() {
        return new Int2ObjectOpenHashMap<>(promises);
    }

    @Override
    protected void readSnapshot(Int2ObjectMap<Promise> snapshot) {
        promises = snapshot;
    }

    @Override
    protected void onFinalCommit() {
        promises = new Int2ObjectOpenHashMap<>();
        throw new IllegalStateException("Changes to storages of other mods must go through Moves");
    }
}
//?}
