package com.github.drewchase.fabric.transpo.menu;

import com.github.drewchase.fabric.transpo.compat.ModSlot;
import com.github.drewchase.fabric.transpo.compat.Vanilla;
import com.github.drewchase.fabric.transpo.item.FilterMeshItem;
import com.github.drewchase.fabric.transpo.registry.TranspoRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

public class FilterMenu extends AbstractContainerMenu {
    public static final int SIZE = 27;

    private final InteractionHand hand;
    private final Inventory inventory;
    private final SimpleContainer entries = new SimpleContainer(SIZE);
    private final DataSlot blocking = DataSlot.standalone();

    public FilterMenu(int syncId, Inventory inventory, InteractionHand hand) {
        super(TranspoRegistries.FILTER_MENU, syncId);
        this.hand = hand;
        this.inventory = inventory;
        ItemStack mesh = inventory.player.getItemInHand(hand);
        List<Item> items = FilterMeshItem.items(mesh);
        for (int i = 0; i < Math.min(SIZE, items.size()); i++) entries.setItem(i, new ItemStack(items.get(i)));
        blocking.set(FilterMeshItem.allows(mesh) ? 0 : 1);
        addDataSlot(blocking);
        for (int i = 0; i < SIZE; i++) addSlot(new EntrySlot(entries, i, 8 + i % 9 * 18, 18 + i / 9 * 18));
        for (int i = 0; i < 27; i++) addSlot(new ModSlot(inventory, i + 9, 8 + i % 9 * 18, 85 + i / 9 * 18));
        for (int i = 0; i < 9; i++) addSlot(new ModSlot(inventory, i, 8 + i * 18, 143));
    }

    public boolean allow() {
        return blocking.get() == 0;
    }

    private void set(int slot, ItemStack stack) {
        for (int i = 0; i < entries.getContainerSize(); i++) if (!stack.isEmpty() && entries.getItem(i).is(stack.getItem())) return;
        entries.setItem(slot, stack.isEmpty() ? ItemStack.EMPTY : new ItemStack(stack.getItem()));
        save();
    }

    private void save() {
        if (inventory.player.level().isClientSide()) return;
        ItemStack mesh = inventory.player.getItemInHand(hand);
        if (!(mesh.getItem() instanceof FilterMeshItem)) return;
        List<Item> items = new ArrayList<>();
        for (int i = 0; i < SIZE; i++) if (!entries.getItem(i).isEmpty()) items.add(entries.getItem(i).getItem());
        FilterMeshItem.write(mesh, allow(), items);
    }

    private boolean holdsMesh(Slot slot) {
        return hand == InteractionHand.MAIN_HAND && slot.container == inventory && slot.getContainerSlot() == Vanilla.selected(inventory);
    }

    @Override
    public void clicked(int slot, int button, @NotNull ClickType type, @NotNull Player player) {
        if (slot >= 0 && slot < SIZE) {
            if (type == ClickType.SWAP) set(slot, inventory.getItem(button));
            else if (type == ClickType.THROW || type == ClickType.QUICK_MOVE) set(slot, ItemStack.EMPTY);
            else if (type == ClickType.PICKUP) set(slot, getCarried());
            return;
        }
        if (slot >= 0 && slot < slots.size() && holdsMesh(slots.get(slot))) return;
        if (type == ClickType.SWAP && button == (hand == InteractionHand.MAIN_HAND ? Vanilla.selected(inventory) : Inventory.SLOT_OFFHAND)) return;
        super.clicked(slot, button, type, player);
    }

    @Override
    public boolean clickMenuButton(@NotNull Player player, int id) {
        if (id != 0 && id != 1) return false;
        blocking.set(id);
        save();
        return true;
    }

    @Override
    public @NotNull ItemStack quickMoveStack(@NotNull Player player, int slot) {
        ItemStack stack = slots.get(slot).getItem();
        for (int i = 0; i < SIZE && !stack.isEmpty(); i++) {
            if (!entries.getItem(i).isEmpty()) continue;
            set(i, stack);
            break;
        }
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(@NotNull Player player) {
        return player.getItemInHand(hand).getItem() instanceof FilterMeshItem;
    }

    private static final class EntrySlot extends ModSlot {
        private EntrySlot(SimpleContainer container, int index, int x, int y) {
            super(container, index, x, y);
        }

        @Override
        public boolean mayPlace(@NotNull ItemStack stack) {
            return false;
        }

        @Override
        public boolean mayPickup(@NotNull Player player) {
            return false;
        }
    }
}
