package com.github.drewchase.fabric.transpo.storage;
//? if !(neoforge && >=1.21.9) {

import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.IItemHandler;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.function.Supplier;

/** For storages that only take items, such as the void generator. They look like one slot that is always empty. */
record ExposedItems(Supplier<? extends @Nullable Storage<ItemKey>> source) implements IItemHandler, Exposed<Storage<ItemKey>> {
    @Override
    public int getSlots() {
        return 1;
    }

    @Override
    public @NotNull ItemStack getStackInSlot(int slot) {
        return ItemStack.EMPTY;
    }

    @Override
    public @NotNull ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
        Storage<ItemKey> storage = storage();
        if (storage == null || stack.isEmpty()) return stack;
        try (Transaction transaction = Transaction.openAnywhere()) {
            int inserted = (int) storage.insert(ItemKey.of(stack), stack.getCount(), transaction);
            if (!simulate) transaction.commit();
            if (inserted <= 0) return stack;
            ItemStack rest = stack.copy();
            rest.shrink(inserted);
            return rest;
        }
    }

    @Override
    public @NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {
        return ItemStack.EMPTY;
    }

    @Override
    public int getSlotLimit(int slot) {
        return 64;
    }

    @Override
    public boolean isItemValid(int slot, @NotNull ItemStack stack) {
        return true;
    }
}
//?}
