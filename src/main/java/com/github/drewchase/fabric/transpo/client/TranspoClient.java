package com.github.drewchase.fabric.transpo.client;

import com.github.drewchase.fabric.transpo.client.screen.ItemNetworkControllerScreen;
import com.github.drewchase.fabric.transpo.registry.TranspoRegistries;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.screens.MenuScreens;

/**
 * Client entrypoint. Binds menu types to their screens.
 */
@Environment(EnvType.CLIENT)
public class TranspoClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        MenuScreens.register(TranspoRegistries.ITEM_NETWORK_CONTROLLER_MENU, ItemNetworkControllerScreen::new);
    }
}
