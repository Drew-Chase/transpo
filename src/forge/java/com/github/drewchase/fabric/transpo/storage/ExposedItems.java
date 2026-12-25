package com.github.drewchase.fabric.transpo.storage;
//? if !(neoforge && >=1.21.9) {

import com.github.drewchase.fabric.transpo.storage.Slots.Part;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.IItemHandler;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.Supplier;

/** One of our storages for items. The first slots are always empty and take everything. If it has {@link Slots}, more follow with what can be taken out. */
record ExposedItems(Supplier<? extends @Nullable Storage<ItemKey>> source) implements IItemHandler, Exposed<Storage<ItemKey>> {
    /** What can be taken out. */
    private List<Part<ItemKey>> parts() {
        return storage() instanceof Slots<ItemKey> slots ? slots.parts() : List.of();
    }

    private @Nullable Part<ItemKey> part(int slot) {
        if (slot < Slots.INPUTS) return null;
        List<Part<ItemKey>> parts = parts();
        // A part that was emptied keeps its slot for a while.
        return slot - Slots.INPUTS < parts.size() && parts.get(slot - Slots.INPUTS).amount() > 0 ? parts.get(slot - Slots.INPUTS) : null;
    }

    @Override
    public int getSlots() {
        return Slots.INPUTS + parts().size();
    }

    @Override
    public @NotNull ItemStack getStackInSlot(int slot) {
        Part<ItemKey> part = part(slot);
        return part == null ? ItemStack.EMPTY : part.resource().toStack((int) part.amount());
    }

    @Override
    public @NotNull ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
        Storage<ItemKey> storage = storage();
        if (storage == null || slot < 0 || slot >= Slots.INPUTS || stack.isEmpty()) return stack;
        int size = stack.getMaxStackSize();
        ItemKey item = ItemKey.of(stack);
        Slots<ItemKey> slots = simulate && storage instanceof Slots<ItemKey> found ? found : null;
        // Whoever only tries may add up all slots, so each of them leaves room for those before it.
        long before = !simulate ? 0 : slots == null ? (long) slot * size : slots.promised(item, slot, size);
        try (Transaction transaction = Transaction.openAnywhere()) {
            int inserted = (int) (storage.insert(item, before + Math.min(stack.getCount(), size), transaction) - before);
            if (!simulate) transaction.commit();
            else if (slots != null) slots.promise(item, slot, Math.max(0, inserted));
            if (inserted <= 0) return stack;
            ItemStack rest = stack.copy();
            rest.shrink(inserted);
            return rest;
        }
    }

    @Override
    public @NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {
        Part<ItemKey> part = part(slot);
        if (part == null || amount <= 0 || !(storage() instanceof Slots<ItemKey> slots)) return ItemStack.EMPTY;
        ItemKey item = part.resource();
        long wanted = Math.min(amount, part.amount());
        if (simulate) return item.toStack((int) wanted);
        try (Transaction transaction = Transaction.openAnywhere()) {
            int taken = (int) slots.extractPart(slot - Slots.INPUTS, wanted, transaction);
            transaction.commit();
            return taken <= 0 ? ItemStack.EMPTY : item.toStack(taken);
        }
    }

    @Override
    public int getSlotLimit(int slot) {
        return 64;
    }

    @Override
    public boolean isItemValid(int slot, @NotNull ItemStack stack) {
        return slot < Slots.INPUTS;
    }
}
//?}
