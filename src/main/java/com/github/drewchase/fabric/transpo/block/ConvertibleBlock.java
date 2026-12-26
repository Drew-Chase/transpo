package com.github.drewchase.fabric.transpo.block;

import com.github.drewchase.fabric.transpo.bus.BusTier;
import com.github.drewchase.fabric.transpo.compat.StackData;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

/** A block that a player changes to another tier in place, by sneaking and using the item of that tier on it. */
public interface ConvertibleBlock {
    BusTier tier();

    /** What the texts call it. */
    String family();

    /** Whether the other block is the same one of another tier. */
    boolean convertsTo(Block other);

    /** How many of an item a player can use up for this. One that holds something is not used, or that would be gone. */
    static int available(Inventory inventory, Item item) {
        int count = 0;
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) if (isEmpty(inventory.getItem(slot), item)) count += inventory.getItem(slot).getCount();
        return count;
    }

    static boolean isEmpty(ItemStack stack, Item item) {
        return stack.is(item) && StackData.block(stack) == null;
    }
}
