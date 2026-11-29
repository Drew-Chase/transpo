package com.github.drewchase.fabric.transpo.client.screen;

import com.github.drewchase.fabric.transpo.Transpo;
import com.github.drewchase.fabric.transpo.menu.ItemNetworkControllerMenu;
import io.wispforest.owo.ui.base.BaseUIModelHandledScreen;
import io.wispforest.owo.ui.container.FlowLayout;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

@Environment(EnvType.CLIENT)
public class ItemNetworkControllerScreen extends BaseUIModelHandledScreen<FlowLayout, ItemNetworkControllerMenu> {
    public ItemNetworkControllerScreen(ItemNetworkControllerMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, FlowLayout.class, Transpo.id("item_network_controller"));
    }

    @Override
    protected void build(FlowLayout rootComponent) {
    }

    @Override
    protected void renderLabels(GuiGraphics guiGraphics, int mouseX, int mouseY) {

    }
}
