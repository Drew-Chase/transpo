package com.github.drewchase.fabric.transpo.platform;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;

/** Creates a menu on the client, from what its {@link DataMenuProvider} wrote. */
@FunctionalInterface
public interface DataMenuReader<M extends AbstractContainerMenu> {
    M create(int id, Inventory inventory, FriendlyByteBuf buffer);
}
