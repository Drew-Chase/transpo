package com.github.drewchase.fabric.transpo.platform;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.MenuProvider;

/** Opens a menu that tells the client something. Its type comes from {@link Menus#withData}. */
public interface DataMenuProvider extends MenuProvider {
    void write(FriendlyByteBuf buffer);
    //? if neoforge && >=26.4 {

    /*@Override
    default void writeClientSideData(net.minecraft.world.inventory.AbstractContainerMenu menu, net.minecraft.network.RegistryFriendlyByteBuf buffer) {
        write(buffer);
    }
    *///?}
}
