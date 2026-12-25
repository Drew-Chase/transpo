package com.github.drewchase.fabric.transpo.menu;

import com.github.drewchase.fabric.transpo.compat.ModSlot;
import com.github.drewchase.fabric.transpo.compat.Vanilla;
import com.github.drewchase.fabric.transpo.block.entity.VoidGeneratorBlockEntity;
import com.github.drewchase.fabric.transpo.registry.TranspoRegistries;
import com.github.drewchase.fabric.transpo.storage.ItemKey;
import com.github.drewchase.fabric.transpo.storage.Moves;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** One slot that feeds the generator by hand. What does not fit stays in the slot and goes back to the player on close. */
public class VoidGeneratorMenu extends AbstractContainerMenu {
    public static final int SLOT_X = 44;
    public static final int SLOT_Y = 35;
    private static final int VALUES = 3;

    private final @Nullable VoidGeneratorBlockEntity generator;
    private final SimpleContainer feed = new SimpleContainer(1);
    private final ContainerData data;

    public VoidGeneratorMenu(int syncId, Inventory inventory) {
        this(syncId, inventory, null);
    }

    public VoidGeneratorMenu(int syncId, Inventory inventory, @Nullable VoidGeneratorBlockEntity generator) {
        super(TranspoRegistries.VOID_GENERATOR_MENU, syncId);
        this.generator = generator;
        addSlot(new ModSlot(feed, 0, SLOT_X, SLOT_Y));
        for (int i = 0; i < 27; i++) addSlot(new ModSlot(inventory, i + 9, 8 + i % 9 * 18, 84 + i / 9 * 18));
        for (int i = 0; i < 9; i++) addSlot(new ModSlot(inventory, i, 8 + i * 18, 142));
        data = generator == null ? new SimpleContainerData(VALUES * 2) : new ServerData(generator);
        addDataSlots(data);
    }

    public int energy() {
        return value(0);
    }

    public int itemsPerSecond() {
        return value(1);
    }

    public int energyPerTick() {
        return value(2);
    }

    /** Data slots only carry 16 bits, so every value takes two. */
    private int value(int index) {
        return data.get(index * 2) & 0xFFFF | data.get(index * 2 + 1) << 16;
    }

    @Override
    public void broadcastChanges() {
        ItemStack stack = feed.getItem(0);
        if (generator != null && !stack.isEmpty()) {
            stack.shrink((int) Moves.insert(generator.items(null), ItemKey.of(stack), stack.getCount()));
            feed.setChanged();
        }
        super.broadcastChanges();
    }

    @Override
    public @NotNull ItemStack quickMoveStack(@NotNull Player player, int index) {
        Slot slot = slots.get(index);
        ItemStack stack = slot.getItem();
        if (stack.isEmpty()) return ItemStack.EMPTY;
        ItemStack moved = stack.copy();
        if (index == 0 ? !moveItemStackTo(stack, 1, slots.size(), true) : !moveItemStackTo(stack, 0, 1, false)) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot./*? if >=1.19.4 {*/setByPlayer/*?} else {*//*set*//*?}*/(ItemStack.EMPTY);
        else slot.setChanged();
        return moved;
    }

    @Override
    public void removed(@NotNull Player player) {
        super.removed(player);
        if (!player.level().isClientSide()) clearContainer(player, feed);
    }

    @Override
    public boolean stillValid(@NotNull Player player) {
        return generator == null || Vanilla.inReach(generator, player);
    }

    private record ServerData(VoidGeneratorBlockEntity generator) implements ContainerData {
        @Override
        public int get(int index) {
            int value = switch (index / 2) {
                case 0 -> (int) Math.min(Integer.MAX_VALUE, generator.energyAmount());
                case 1 -> generator.itemsPerSecond();
                default -> generator.energyPerTick();
            };
            return index % 2 == 0 ? value & 0xFFFF : value >>> 16;
        }

        @Override
        public void set(int index, int value) {
        }

        @Override
        public int getCount() {
            return VALUES * 2;
        }
    }
}
