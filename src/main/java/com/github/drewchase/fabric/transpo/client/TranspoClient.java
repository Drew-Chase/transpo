package com.github.drewchase.fabric.transpo.client;

import com.github.drewchase.fabric.transpo.platform.PacketTransport;
import com.github.drewchase.fabric.transpo.block.EntityPortalBlock;
import com.github.drewchase.fabric.transpo.client.render.ConversionHologram;
import com.github.drewchase.fabric.transpo.client.render.NetworkControllerRenderer;
import com.github.drewchase.fabric.transpo.client.render.PortalWaitEffect;
import com.github.drewchase.fabric.transpo.client.render.PumpAreaRenderer;
import com.github.drewchase.fabric.transpo.client.render.BusEndRenderer;
import com.github.drewchase.fabric.transpo.client.render.TankRenderer;
import com.github.drewchase.fabric.transpo.client.screen.EntityPortalScreen;
import com.github.drewchase.fabric.transpo.client.screen.FilterScreen;
import com.github.drewchase.fabric.transpo.client.screen.NetworkControllerScreen;
import com.github.drewchase.fabric.transpo.client.screen.NetworkScreen;
import com.github.drewchase.fabric.transpo.client.screen.PumpScreen;
import com.github.drewchase.fabric.transpo.client.screen.TransferBusScreen;
import com.github.drewchase.fabric.transpo.client.screen.UniversalControllerScreen;
import com.github.drewchase.fabric.transpo.client.screen.VoidGeneratorScreen;
import com.github.drewchase.fabric.transpo.menu.NetworkControllerMenu;
import com.github.drewchase.fabric.transpo.registry.TranspoRegistries;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.rendering.v1.ColorProviderRegistry;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.level.block.Block;

/**
 * Client entrypoint. Binds menu types to their screens and block entity types to their renderers.
 */
@Environment(EnvType.CLIENT)
public class TranspoClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        MenuScreens.register(TranspoRegistries.NETWORK_CONTROLLER_MENU, TranspoClient::networkScreen);
        MenuScreens.register(TranspoRegistries.ENTITY_PORTAL_MENU, EntityPortalScreen::new);
        MenuScreens.register(TranspoRegistries.TRANSFER_BUS_MENU, TransferBusScreen::new);
        BlockEntityRenderers.register(TranspoRegistries.NETWORK_CONTROLLER_BLOCK_ENTITY, NetworkControllerRenderer::new);
        MenuScreens.register(TranspoRegistries.FILTER_MENU, FilterScreen::new);
        MenuScreens.register(TranspoRegistries.PUMP_MENU, PumpScreen::new);
        MenuScreens.register(TranspoRegistries.VOID_GENERATOR_MENU, VoidGeneratorScreen::new);
        PacketTransport.Client.register();
        ControllerClientNetworking.register();
        BusClientNetworking.register();
        ConversionHologram.register();
        PumpAreaRenderer.register();
        PortalWaitEffect.register();
        BlockEntityRenderers.register(TranspoRegistries.TANK_BLOCK_ENTITY, TankRenderer::new);
        BlockEntityRenderers.register(TranspoRegistries.TRANSFER_BUS_BLOCK_ENTITY, BusEndRenderer::new);
        BlockRenderLayerMap.INSTANCE.putBlocks(RenderType.translucent(), TranspoRegistries.TANKS.toArray(Block[]::new));
        BlockRenderLayerMap.INSTANCE.putBlock(TranspoRegistries.ENTITY_PORTAL, RenderType.translucent());
        ColorProviderRegistry.BLOCK.register((state, level, pos, tintIndex) -> EntityPortalBlock.tint(state), TranspoRegistries.ENTITY_PORTAL);
    }

    private static NetworkScreen<NetworkControllerMenu> networkScreen(NetworkControllerMenu menu, Inventory inventory, Component title) {
        return menu.types().size() == 1 ? new NetworkControllerScreen(menu, inventory, title) : new UniversalControllerScreen(menu, inventory, title);
    }
}
