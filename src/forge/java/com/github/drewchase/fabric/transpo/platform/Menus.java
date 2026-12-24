package com.github.drewchase.fabric.transpo.platform;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
//? if >=1.19.4
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraftforge.common.extensions.IForgeMenuType;
//? if <1.20.2 || (neoforge && <1.20.4)
import net.minecraftforge.network.NetworkHooks;

import java.util.function.BiFunction;

/** Menus, and those that tell the client something when they open. */
public final class Menus {
    private Menus() {
    }

    public static <M extends AbstractContainerMenu> MenuType<M> withData(DataMenuReader<M> client) {
        return IForgeMenuType.create(client::create);
    }

    public static <M extends AbstractContainerMenu> MenuType<M> plain(BiFunction<Integer, Inventory, M> client) {
        return new MenuType<>(client::apply/*? if >=1.19.4 {*/, FeatureFlags.VANILLA_SET/*?}*/);
    }

    /** Does nothing on a client, which hears from the server. */
    public static void open(Player player, DataMenuProvider provider) {
        if (player instanceof ServerPlayer server && !Players.isFake(player)) {
            //? if neoforge && >=26.4 {
            /*server.openMenu(provider);
            *///?} elif >=1.20.4 || (forge && >=1.20.2) {
            /*server.openMenu(provider, provider::write);
            *///?} else
            NetworkHooks.openScreen(server, provider, provider::write);
        }
    }
}
