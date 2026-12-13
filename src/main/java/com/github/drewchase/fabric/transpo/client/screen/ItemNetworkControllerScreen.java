package com.github.drewchase.fabric.transpo.client.screen;

import com.github.drewchase.fabric.transpo.Transpo;
import com.github.drewchase.fabric.transpo.menu.ItemNetworkControllerMenu;
import com.github.drewchase.fabric.transpo.transfer.ControllerMode;
import com.github.drewchase.fabric.transpo.transfer.Sprite;
import com.github.drewchase.fabric.transpo.transfer.TransferOrder;
import io.wispforest.owo.ui.base.BaseUIModelHandledScreen;
import io.wispforest.owo.ui.component.ButtonComponent;
import io.wispforest.owo.ui.component.Components;
import io.wispforest.owo.ui.component.LabelComponent;
import io.wispforest.owo.ui.component.TextureComponent;
import io.wispforest.owo.ui.container.FlowLayout;
import io.wispforest.owo.ui.core.Color;
import io.wispforest.owo.ui.util.UISounds;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import org.lwjgl.glfw.GLFW;

import static com.github.drewchase.fabric.transpo.menu.ItemNetworkControllerMenu.ORDER_BUTTON_OFFSET;

import java.util.ArrayList;
import java.util.List;

@Environment(EnvType.CLIENT)
public class ItemNetworkControllerScreen extends BaseUIModelHandledScreen<FlowLayout, ItemNetworkControllerMenu> {

    private static final int widgetSheetWidth = 256;
    private static final int widgetsSheetHeight = 303;
    private static final ResourceLocation WIDGETS = Transpo.id("textures/gui/widgets.png");

    private static final int TOGGLE_TEXT_OFFSET = 8;

    private ControllerMode mode = ControllerMode.INPUT;
    private TransferOrder selectedOrder = TransferOrder.ROUND_ROBIN;

    private FlowLayout modeLine;
    private TextureComponent modeLineArrow;
    private LabelComponent modeLineLabel;
    private ButtonComponent orderButton;

    public ItemNetworkControllerScreen(ItemNetworkControllerMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, FlowLayout.class, Transpo.id("item_network_controller"));
    }

    @Override
    protected void build(FlowLayout rootComponent) {
        buildTransferOrderButton(rootComponent);
        buildInputOutputToggle(rootComponent);
    }

    private void buildInputOutputToggle(FlowLayout rootComponent) {
        ButtonComponent input = rootComponent.childById(ButtonComponent.class, "input-toggle");
        ButtonComponent output = rootComponent.childById(ButtonComponent.class, "output-toggle");
        modeLine = rootComponent.childById(FlowLayout.class, "mode-line");
        modeLineArrow = rootComponent.childById(TextureComponent.class, "mode-line-arrow");
        modeLineLabel = rootComponent.childById(LabelComponent.class, "mode-line-label");

        assert input != null;
        assert output != null;

        input.renderer(toggleSegmentRenderer(ControllerMode.INPUT));
        output.renderer(toggleSegmentRenderer(ControllerMode.OUTPUT));
        input.onPress(b -> sendMode(ControllerMode.INPUT));
        output.onPress(b -> sendMode(ControllerMode.OUTPUT));

        updateModeLine();
    }

    private ButtonComponent.Renderer toggleSegmentRenderer(ControllerMode side) {

        return (context, button, delta) -> {

            if (mode.equals(side)) {
                Sprite background = side.background();
                context.blit(WIDGETS, button.getX() - 1, button.getY(), background.u(), background.v(), background.width(), background.height(), widgetSheetWidth, widgetsSheetHeight);
            }

            Sprite arrow = side.arrow(mode);

            Font font = Minecraft.getInstance().font;
            Component name = side.displayName();
            int groupWidth = TOGGLE_TEXT_OFFSET + font.width(name);
            int arrowX = button.getX() + (button.width() - groupWidth + 2) / 2;
            int y = button.getY() + 4;

            context.blit(WIDGETS, arrowX, y, arrow.u(), arrow.v(), arrow.width(), arrow.height(), widgetSheetWidth, widgetsSheetHeight);
            context.drawString(font, name, arrowX + TOGGLE_TEXT_OFFSET, y, mode.activeTextColor(side), true);
        };
    }

    private void applyMode(ControllerMode newMode) {
        if (this.mode.equals(newMode)) return;
        this.mode = newMode;
        updateModeLine();
    }

    private void sendMode(ControllerMode mode) {
        if (minecraft == null || minecraft.gameMode == null) return;
        minecraft.gameMode.handleInventoryButtonClick(menu.containerId, mode.ordinal());
    }

    private void sendOrder(TransferOrder order) {
        if (minecraft == null || minecraft.gameMode == null) return;
        minecraft.gameMode.handleInventoryButtonClick(menu.containerId, order.ordinal() + ORDER_BUTTON_OFFSET);
    }


    private void updateModeLine() {
        Sprite arrowSprite = mode.coloredArrow();
        TextureComponent arrow = Components.texture(WIDGETS, arrowSprite.u(), arrowSprite.v(), arrowSprite.width(), arrowSprite.height(), widgetSheetWidth, widgetsSheetHeight);
        arrow.id("mode-line-arrow");
        modeLine.removeChild(modeLineArrow);
        modeLine.child(0, arrow);
        modeLineArrow = arrow;

        modeLineLabel.text(mode.desc());
        modeLineLabel.color(Color.ofRgb(mode.color()));
    }

    private void buildTransferOrderButton(FlowLayout rootComponent) {
        orderButton = rootComponent.childById(ButtonComponent.class, "transfer-order");
        assert orderButton != null;
        orderButton.renderer((context, button, delta) -> {
            ButtonComponent.Renderer.VANILLA.draw(context, button, delta);
            Sprite sprite = selectedOrder.getIcon();
            if (!button.isActive()) sprite = selectedOrder.getDisabledIcon();
            else if (button.isHovered()) sprite = selectedOrder.getHoverIcon();

            context.blit(
                    WIDGETS,
                    button.getX() + (button.width() - sprite.width()) / 2,
                    button.getY() + (button.height() - sprite.height()) / 2,
                    sprite.u(),
                    sprite.v(),
                    sprite.width(),
                    sprite.height(),
                    widgetSheetWidth,
                    widgetsSheetHeight
            );
        });

        orderButton.tooltip(buildTransferOrderTooltip());
        orderButton.onPress(button -> sendOrder(selectedOrder.next()));
        orderButton.mouseDown().subscribe((mouseX, mouseY, mouseButtonId) -> {
            if (mouseButtonId == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
                UISounds.playButtonSound();
                sendOrder(selectedOrder.previous());
                return true;
            } else if (mouseButtonId == GLFW.GLFW_MOUSE_BUTTON_MIDDLE) {
                UISounds.playButtonSound();
                sendOrder(TransferOrder.ROUND_ROBIN);
                return true;
            }
            return false;
        });
    }

    private void setSelectedOrder(TransferOrder order) {
        if (this.selectedOrder.equals(order))return;
        this.selectedOrder = order;
        orderButton.tooltip(buildTransferOrderTooltip());
    }

    private List<Component> buildTransferOrderTooltip() {
        ArrayList<Component> tooltip = new ArrayList<>();
        tooltip.add(Component.translatable("screen.transpo.transfer_order.title"));
        for (TransferOrder order : TransferOrder.values()) {
            if (order == selectedOrder) {
                tooltip.add(Component.literal("> ").append(order.displayName()).withStyle(ChatFormatting.YELLOW));
            } else {
                tooltip.add(Component.literal("   ").append(order.displayName()).withStyle(ChatFormatting.GRAY));
            }
        }
        tooltip.add(selectedOrder.description().withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.translatable("screen.transpo.transfer_order.prompt.middle").withStyle(style -> style.withColor(0x7A7A7A)));
        tooltip.add(Component.translatable("screen.transpo.transfer_order.prompt.left").withStyle(style -> style.withColor(0x7A7A7A)));
        tooltip.add(Component.translatable("screen.transpo.transfer_order.prompt.right").withStyle(style -> style.withColor(0x7A7A7A)));
        return tooltip;
    }

    @Override
    protected void renderLabels(GuiGraphics guiGraphics, int mouseX, int mouseY) {

    }

    @Override
    protected void containerTick() {
        applyMode(menu.getMode());
        setSelectedOrder(menu.getOrder());
    }
}
