package com.github.drewchase.fabric.transpo.client;

import com.github.drewchase.fabric.transpo.block.EntityPortalBlock;
import com.github.drewchase.fabric.transpo.client.render.BusEndRenderer;
import com.github.drewchase.fabric.transpo.client.render.ConversionHologram;
import com.github.drewchase.fabric.transpo.client.render.NetworkControllerRenderer;
import com.github.drewchase.fabric.transpo.client.render.PortalWaitEffect;
import com.github.drewchase.fabric.transpo.client.render.PumpAreaRenderer;
import com.github.drewchase.fabric.transpo.client.render.TankRenderer;
import com.github.drewchase.fabric.transpo.client.screen.EntityPortalScreen;
import com.github.drewchase.fabric.transpo.client.screen.FilterScreen;
import com.github.drewchase.fabric.transpo.client.screen.NetworkControllerScreen;
import com.github.drewchase.fabric.transpo.client.screen.NetworkScreen;
import com.github.drewchase.fabric.transpo.client.screen.DebugScreen;
import com.github.drewchase.fabric.transpo.client.screen.PumpScreen;
import com.github.drewchase.fabric.transpo.client.screen.TransferBusScreen;
import com.github.drewchase.fabric.transpo.client.screen.UniversalControllerScreen;
import com.github.drewchase.fabric.transpo.client.screen.VoidGeneratorScreen;
import com.github.drewchase.fabric.transpo.menu.NetworkControllerMenu;
import com.github.drewchase.fabric.transpo.platform.ClientOnly;
import com.github.drewchase.fabric.transpo.platform.ClientSetup;
import com.github.drewchase.fabric.transpo.platform.PacketTransport;
import com.github.drewchase.fabric.transpo.registry.TranspoRegistries;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

import java.util.List;

/**
 * Everything that only a client does. Binds menu types to their screens and block entity types to their renderers.
 */
@ClientOnly
public final class TranspoClient {
    private TranspoClient() {
    }

    public static void start() {
        ClientSetup.screen(TranspoRegistries.NETWORK_CONTROLLER_MENU, TranspoClient::networkScreen);
        ClientSetup.screen(TranspoRegistries.ENTITY_PORTAL_MENU, EntityPortalScreen::new);
        ClientSetup.screen(TranspoRegistries.TRANSFER_BUS_MENU, TransferBusScreen::new);
        ClientSetup.renderer(TranspoRegistries.NETWORK_CONTROLLER_BLOCK_ENTITY, NetworkControllerRenderer::new);
        ClientSetup.screen(TranspoRegistries.FILTER_MENU, FilterScreen::new);
        ClientSetup.screen(TranspoRegistries.PUMP_MENU, PumpScreen::new);
        ClientSetup.screen(TranspoRegistries.DEBUG_MENU, DebugScreen::new);
        ClientSetup.screen(TranspoRegistries.VOID_GENERATOR_MENU, VoidGeneratorScreen::new);
        PacketTransport.Client.register();
        ControllerClientNetworking.register();
        BusClientNetworking.register();
        ClientConfig.register();
        ConversionHologram.register();
        PumpAreaRenderer.register();
        PortalWaitEffect.register();
        ClientSetup.renderer(TranspoRegistries.TANK_BLOCK_ENTITY, TankRenderer::new);
        ClientSetup.renderer(TranspoRegistries.TRANSFER_BUS_BLOCK_ENTITY, BusEndRenderer::new);
        ClientSetup.translucent(TranspoRegistries.TANKS);
        ClientSetup.translucent(List.of(TranspoRegistries.ENTITY_PORTAL));
        ClientSetup.tint(TranspoRegistries.ENTITY_PORTAL, EntityPortalBlock::tint);
    }

    private static NetworkScreen<NetworkControllerMenu> networkScreen(NetworkControllerMenu menu, Inventory inventory, Component title) {
        return menu.types().size() == 1 ? new NetworkControllerScreen(menu, inventory, title) : new UniversalControllerScreen(menu, inventory, title);
    }
}
