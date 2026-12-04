package com.github.drewchase.fabric.transpo.client.screen;

import com.github.drewchase.fabric.transpo.Transpo;
import com.github.drewchase.fabric.transpo.menu.ItemNetworkControllerMenu;
import io.wispforest.owo.ui.base.BaseUIModelHandledScreen;
import io.wispforest.owo.ui.component.ButtonComponent;
import io.wispforest.owo.ui.container.FlowLayout;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

import java.util.List;

enum TransferOrder{
    RoundRobin,
    FillFirst,
    NearestFirst,
    Random
}

@Environment(EnvType.CLIENT)
public class ItemNetworkControllerScreen extends BaseUIModelHandledScreen<FlowLayout, ItemNetworkControllerMenu> {
    private static final ResourceLocation WIDGETS = Transpo.id("textures/gui/widgets.png");

    public ItemNetworkControllerScreen(ItemNetworkControllerMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, FlowLayout.class, Transpo.id("item_network_controller"));
    }

    @Override
    protected void build(FlowLayout rootComponent) {
        buildTransferOrderButton(rootComponent);
        buildInputOutputToggle(rootComponent);
    }

    private void buildInputOutputToggle(FlowLayout rootComponent){
        ButtonComponent input = rootComponent.childById(ButtonComponent.class, "input-toggle");
        assert input != null;
        input.renderer((context, button, delta)->{});
    }

    private void buildTransferOrderButton(FlowLayout rootComponent){
        ButtonComponent order = rootComponent.childById(ButtonComponent.class, "transfer-order");
        assert order != null;
        order.renderer((context, button, delta) -> {
            ButtonComponent.Renderer.VANILLA.draw(context, button, delta);
            int u = button.isHovered() ? 52 : 38;
            int v = 277;
            int x = button.getX()+3;
            int y = button.getY()+5;
            int textureRegionWidth = 12;
            int textureRegionHeight = 8;
            int textureWidth = 256;
            int textureHeight = 303;
            context.blit(WIDGETS, x, y, u, v, textureRegionWidth, textureRegionHeight, textureWidth, textureHeight);
        });
        order.tooltip(List.of(
                Component.translatable("screen.transpo.transfer_order.title"),
                Component.literal("   ").append(Component.translatable("screen.transpo.transfer_order.round_robin.name").withStyle(ChatFormatting.GRAY)),
                Component.literal("> ").append(Component.translatable("screen.transpo.transfer_order.fill_first.name")).withStyle(ChatFormatting.YELLOW),
                Component.literal("   ").append(Component.translatable("screen.transpo.transfer_order.nearest_first.name").withStyle(ChatFormatting.GRAY)),
                Component.literal("   ").append(Component.translatable("screen.transpo.transfer_order.random.name").withStyle(ChatFormatting.GRAY)),
                Component.translatable("screen.transpo.transfer_order.fill_first.desc").withStyle(ChatFormatting.AQUA),
                Component.translatable("screen.transpo.transfer_order.prompt.left").withStyle(style -> style.withColor(0x7A7A7A)),
                Component.translatable("screen.transpo.transfer_order.prompt.right").withStyle(style -> style.withColor(0x7A7A7A))
        ));
    }

    @Override
    protected void renderLabels(GuiGraphics guiGraphics, int mouseX, int mouseY) {

    }
}
