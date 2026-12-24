package com.github.drewchase.fabric.transpo.compat;

import net.minecraft.world.Container;
//? if >=26.4
/*import net.minecraft.world.entity.player.Inventory;*/
import net.minecraft.world.inventory.Slot;

/** A slot of our menus. Since 26.4 it says what part of the menu it belongs to. */
public class ModSlot extends Slot {
    public ModSlot(Container container, int index, int x, int y) {
        super(container, index, x, y/*? if >=26.4 {*//*, !(container instanceof Inventory) ? Section.CONTAINER : index < 9 ? Section.HOTBAR : Section.INVENTORY*//*?}*/);
    }
}
