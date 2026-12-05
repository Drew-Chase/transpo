package com.github.drewchase.fabric.transpo.client.screen;

import com.github.drewchase.fabric.transpo.Transpo;
import com.github.drewchase.fabric.transpo.menu.ItemNetworkControllerMenu;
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

import java.util.ArrayList;
import java.util.List;

@Environment(EnvType.CLIENT)
public class ItemNetworkControllerScreen extends BaseUIModelHandledScreen<FlowLayout, ItemNetworkControllerMenu> {

    private static final int widgetSheetWidth = 256;
    private static final int widgetsSheetHeight = 303;
    private static final ResourceLocation WIDGETS = Transpo.id("textures/gui/widgets.png");

    private static final int MODE_INPUT_COLOR = 0x2350A8;
    private static final int MODE_OUTPUT_COLOR = 0xA35A0E;
    private static final int TOGGLE_ACTIVE_TEXT = 0xFFFFFF;
    private static final int TOGGLE_INACTIVE_TEXT = 0xC8C8C8;
    private static final int TOGGLE_TEXT_OFFSET = 8;

    // Client-only for now: resets when the screen reopens. The real mode will live on the block.
    private boolean inputMode = true;
    private TransferOrder selectedOrder = TransferOrder.ROUND_ROBIN;

    private FlowLayout modeLine;
    private TextureComponent modeLineArrow;
    private LabelComponent modeLineLabel;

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

        input.renderer(toggleSegmentRenderer(true));
        output.renderer(toggleSegmentRenderer(false));
        input.onPress(b -> setInputMode(true));
        output.onPress(b -> setInputMode(false));

        updateModeLine();
    }

    private ButtonComponent.Renderer toggleSegmentRenderer(boolean inputSide) {
        Component text = Component.translatable(inputSide
                ? "screen.transpo.item_network_controller.input"
                : "screen.transpo.item_network_controller.output");

        return (context, button, delta) -> {
            boolean active = inputMode == inputSide;

            if (active) {
                int segmentU = inputSide ? 0 : 54; // mode_input_active / mode_output_active
                context.blit(WIDGETS, button.getX() - 1, button.getY(), segmentU, 218, 52, 16, widgetSheetWidth, widgetsSheetHeight);
            }

            int arrowU, arrowV, arrowWidth, arrowHeight;
            if (active) {
                arrowU = inputSide ? 250 : 0;   // arrow_in_white / arrow_out_white
                arrowV = inputSide ? 277 : 287;
                arrowWidth = 6;
                arrowHeight = 8;
            } else {
                arrowU = inputSide ? 33 : 40;   // arrow_in_inactive / arrow_out_inactive
                arrowV = 287;
                arrowWidth = 5;
                arrowHeight = 7;
            }

            Font font = Minecraft.getInstance().font;
            int groupWidth = TOGGLE_TEXT_OFFSET + font.width(text);
            int arrowX = button.getX() + (button.width() - groupWidth + 2) / 2;
            int y = button.getY() + 4;

            context.blit(WIDGETS, arrowX, y, arrowU, arrowV, arrowWidth, arrowHeight, widgetSheetWidth, widgetsSheetHeight);
            context.drawString(font, text, arrowX + TOGGLE_TEXT_OFFSET, y,
                    active ? TOGGLE_ACTIVE_TEXT : TOGGLE_INACTIVE_TEXT, true);
        };
    }

    private void setInputMode(boolean inputMode) {
        if (this.inputMode == inputMode) return;
        this.inputMode = inputMode;
        updateModeLine();
    }

    private void updateModeLine() {
        int arrowU = inputMode ? 47 : 54; // arrow_in_text / arrow_out_text
        TextureComponent arrow = Components.texture(WIDGETS, arrowU, 287, 5, 7, widgetSheetWidth, widgetsSheetHeight);
        arrow.id("mode-line-arrow");
        modeLine.removeChild(modeLineArrow);
        modeLine.child(0, arrow);
        modeLineArrow = arrow;

        modeLineLabel.text(Component.translatable(inputMode
                ? "screen.transpo.item_network_controller.input.desc"
                : "screen.transpo.item_network_controller.output.desc"));
        modeLineLabel.color(Color.ofRgb(inputMode ? MODE_INPUT_COLOR : MODE_OUTPUT_COLOR));
    }

    private void buildTransferOrderButton(FlowLayout rootComponent) {
        ButtonComponent order = rootComponent.childById(ButtonComponent.class, "transfer-order");
        assert order != null;
        order.renderer((context, button, delta) -> {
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

        setSelectedOrder(selectedOrder, order);
        order.mouseDown().subscribe((mouseX, mouseY, mouseButtonId) -> {
            if (mouseButtonId == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
                UISounds.playButtonSound();
                setSelectedOrder(selectedOrder.next(), order);
                return true;
            } else if (mouseButtonId == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
                UISounds.playButtonSound();
                setSelectedOrder(selectedOrder.previous(), order);
                return true;
            } else if (mouseButtonId == GLFW.GLFW_MOUSE_BUTTON_MIDDLE) {
                UISounds.playButtonSound();
                setSelectedOrder(TransferOrder.ROUND_ROBIN, order);
                return true;
            }
            return false;
        });
    }

    private void setSelectedOrder(TransferOrder order, ButtonComponent button) {
        this.selectedOrder = order;
        button.tooltip(buildTransferOrderTooltip());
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
}
