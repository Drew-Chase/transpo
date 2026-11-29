package com.github.drewchase.fabric.transpo.menu;

import com.github.drewchase.fabric.transpo.registry.TranspoRegistries;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;

public class ItemNetworkControllerMenu extends AbstractContainerMenu {
    public ItemNetworkControllerMenu(int syncId) {
        super(TranspoRegistries.ITEM_NETWORK_CONTROLLER_MENU, syncId);
    }

    @Override
    public @NotNull ItemStack quickMoveStack(Player player, int i) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        return true;
    }
}
