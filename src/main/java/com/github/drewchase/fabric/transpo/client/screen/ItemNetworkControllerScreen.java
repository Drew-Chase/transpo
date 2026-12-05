package com.github.drewchase.fabric.transpo.client.screen;

import com.github.drewchase.fabric.transpo.Transpo;
import com.github.drewchase.fabric.transpo.menu.ItemNetworkControllerMenu;
import io.wispforest.owo.ui.base.BaseUIModelHandledScreen;
import io.wispforest.owo.ui.component.ButtonComponent;
import io.wispforest.owo.ui.component.Components;
import io.wispforest.owo.ui.component.LabelComponent;
import io.wispforest.owo.ui.component.TextureComponent;
import io.wispforest.owo.ui.container.FlowLayout;
import io.wispforest.owo.ui.core.Color;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

import java.util.List;

enum TransferOrder {
    RoundRobin,
    FillFirst,
    NearestFirst,
    Random
}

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

        input.renderer(toggleSegmentRenderer(true));
        output.renderer(toggleSegmentRenderer(false));
        input.onPress(b -> setInputMode(true));
        output.onPress(b -> setInputMode(false));

        updateModeLine();
    }

    /**
     * Draws one half of the Input/Output toggle. The track is part of the panel texture, so an
     * inactive half draws only its arrow and text. Nothing vanilla is drawn underneath.
     */
    private ButtonComponent.Renderer toggleSegmentRenderer(boolean inputSide) {
        Component text = Component.translatable(inputSide
                ? "screen.transpo.item_network_controller.input"
                : "screen.transpo.item_network_controller.output");

        return (context, button, delta) -> {
            boolean active = inputMode == inputSide;

            // Active segment: 52 x 16 sprite on a 50-wide button, so it starts 1 px to the left
            if (active) {
                int segmentU = inputSide ? 0 : 54; // mode_input_active / mode_output_active
                context.blit(WIDGETS, button.getX() - 1, button.getY(), segmentU, 218, 52, 16, widgetSheetWidth, widgetsSheetHeight);
            }

            // Arrow: the white arrows are 6 x 8 (with shadow), the inactive ones 5 x 7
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

            // The text always starts 8 px after the arrow (3 px gap after the visible arrow).
            // Center arrow + text as one group, rounding the same way the reference does.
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
        // The toggle renderers read inputMode every frame. The mode line is made of normal
        // components, so it has to be updated here.
        updateModeLine();
    }

    private void updateModeLine() {
        // A texture component's u/v can't change after it is built, so swap in a new one.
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
            int u = button.isHovered() ? 52 : 38;
            int v = 277;
            int x = button.getX() + 3;
            int y = button.getY() + 5;
            int textureRegionWidth = 12;
            int textureRegionHeight = 8;
            context.blit(WIDGETS, x, y, u, v, textureRegionWidth, textureRegionHeight, widgetSheetWidth, widgetsSheetHeight);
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
