package com.github.drewchase.fabric.transpo.client;

import com.github.drewchase.fabric.transpo.client.render.ConversionHologram;
import com.github.drewchase.fabric.transpo.client.render.ItemNetworkControllerRenderer;
import com.github.drewchase.fabric.transpo.client.screen.FilterScreen;
import com.github.drewchase.fabric.transpo.client.screen.ItemNetworkControllerScreen;
import com.github.drewchase.fabric.transpo.client.screen.TransferBusScreen;
import com.github.drewchase.fabric.transpo.registry.TranspoRegistries;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;

/**
 * Client entrypoint. Binds menu types to their screens and block entity types to their renderers.
 */
@Environment(EnvType.CLIENT)
public class TranspoClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        MenuScreens.register(TranspoRegistries.ITEM_NETWORK_CONTROLLER_MENU, ItemNetworkControllerScreen::new);
        MenuScreens.register(TranspoRegistries.TRANSFER_BUS_MENU, TransferBusScreen::new);
        BlockEntityRenderers.register(TranspoRegistries.ITEM_NETWORK_CONTROLLER_BLOCK_ENTITY, ItemNetworkControllerRenderer::new);
        MenuScreens.register(TranspoRegistries.FILTER_MENU, FilterScreen::new);
        ControllerClientNetworking.register();
        BusClientNetworking.register();
        ConversionHologram.register();
    }
}
