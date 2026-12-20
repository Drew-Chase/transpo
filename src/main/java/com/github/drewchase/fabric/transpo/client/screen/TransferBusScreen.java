package com.github.drewchase.fabric.transpo.client.screen;

import com.github.drewchase.fabric.transpo.Transpo;
import com.github.drewchase.fabric.transpo.block.TransferBusBlock;
import com.github.drewchase.fabric.transpo.bus.FaceMode;
import com.github.drewchase.fabric.transpo.menu.TransferBusMenu;
import com.github.drewchase.fabric.transpo.transfer.Sprite;
import com.github.drewchase.fabric.transpo.transfer.TransferOrder;
import io.wispforest.owo.ui.base.BaseOwoHandledScreen;
import io.wispforest.owo.ui.component.ButtonComponent;
import io.wispforest.owo.ui.component.Components;
import io.wispforest.owo.ui.component.ItemComponent;
import io.wispforest.owo.ui.component.LabelComponent;
import io.wispforest.owo.ui.container.Containers;
import io.wispforest.owo.ui.container.FlowLayout;
import io.wispforest.owo.ui.core.Color;
import io.wispforest.owo.ui.core.HorizontalAlignment;
import io.wispforest.owo.ui.core.Insets;
import io.wispforest.owo.ui.core.OwoUIAdapter;
import io.wispforest.owo.ui.core.Positioning;
import io.wispforest.owo.ui.core.Sizing;
import io.wispforest.owo.ui.core.Surface;
import io.wispforest.owo.ui.core.VerticalAlignment;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.NotNull;

import java.util.EnumMap;
import java.util.Map;

@Environment(EnvType.CLIENT)
public class TransferBusScreen extends BaseOwoHandledScreen<FlowLayout, TransferBusMenu> {
    private static final ResourceLocation WIDGETS = Transpo.id("textures/gui/widgets.png");
    private static final int WIDGETS_WIDTH = 256;
    private static final int WIDGETS_HEIGHT = 303;
    private static final Sprite PULL_SEGMENT = new Sprite(187, 218, 26, 14);
    private static final Sprite PUSH_SEGMENT = new Sprite(215, 218, 26, 14);
    private static final int PANEL_WIDTH = 236;
    private static final int LIST_WIDTH = PANEL_WIDTH - 16;
    private static final int ROW_WIDTH = LIST_WIDTH - 6;
    private static final int ROW_HEIGHT = 22;
    private static final int SEGMENT_WIDTH = 26;
    private static final int CONTROL_WIDTH = SEGMENT_WIDTH * 3 + 2;
    private static final int TEXT_WIDTH = ROW_WIDTH - 22 - CONTROL_WIDTH - 6;
    private static final int TITLE_COLOR = 0x404040;
    private static final int MUTED_COLOR = 0x6B6B6B;

    private OrderButton orderButton;
    private final Map<Direction, Row> rows = new EnumMap<>(Direction.class);

    public TransferBusScreen(TransferBusMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    @Override
    protected @NotNull OwoUIAdapter<FlowLayout> createAdapter() {
        return OwoUIAdapter.create(this, Containers::verticalFlow);
    }

    @Override
    protected void build(FlowLayout root) {
        rows.clear();
        FlowLayout list = Containers.verticalFlow(Sizing.fixed(LIST_WIDTH), Sizing.content());
        list.gap(1).surface(Surface.PANEL_INSET).padding(Insets.of(3));
        for (Direction side : Direction.values()) {
            Row row = new Row(side);
            rows.put(side, row);
            list.child(row.layout);
        }
        FlowLayout panel = Containers.verticalFlow(Sizing.fixed(PANEL_WIDTH), Sizing.content());
        panel.gap(5).surface(Surface.PANEL).padding(Insets.of(8));
        panel.child(Components.label(title).color(Color.ofRgb(TITLE_COLOR)));
        panel.child(Components.label(Component.translatable("screen.transpo.transfer_bus.hint")).color(Color.ofRgb(MUTED_COLOR)));
        panel.child(list);
        ButtonComponent order = Components.button(Component.empty(), pressed -> {
        });
        order.sizing(Sizing.fixed(18), Sizing.fixed(18)).positioning(Positioning.absolute(LIST_WIDTH - 18, 0));
        orderButton = new OrderButton(order, this::send);
        panel.child(order);
        root.surface(Surface.VANILLA_TRANSLUCENT)
                .horizontalAlignment(HorizontalAlignment.CENTER)
                .verticalAlignment(VerticalAlignment.CENTER);
        root.child(panel);
        update();
    }

    @Override
    protected void containerTick() {
        update();
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
    }

    private void update() {
        rows.values().forEach(Row::update);
        orderButton.select(menu.order());
    }

    private void send(Direction side, FaceMode mode) {
        send(TransferBusMenu.buttonId(side, mode));
    }

    private void send(TransferOrder order) {
        send(TransferBusMenu.buttonId(order));
    }

    private void send(int button) {
        if (minecraft == null || minecraft.gameMode == null) return;
        minecraft.gameMode.handleInventoryButtonClick(menu.containerId, button);
    }

    private final class Row {
        private final Direction side;
        private final FlowLayout layout = Containers.horizontalFlow(Sizing.fixed(ROW_WIDTH), Sizing.fixed(ROW_HEIGHT));
        private final ItemComponent icon = Components.item(ItemStack.EMPTY);
        private final LabelComponent name = Components.label(Component.empty());
        private final LabelComponent detail = Components.label(Component.empty());
        private final LabelComponent info = Components.label(Component.empty());
        private final FlowLayout control = Containers.horizontalFlow(Sizing.fixed(CONTROL_WIDTH), Sizing.fixed(16));
        private final Map<FaceMode, ButtonComponent> buttons = new EnumMap<>(FaceMode.class);
        private TransferBusMenu.Connection connection;
        private BlockState state;

        private Row(Direction side) {
            this.side = side;
            layout.surface((graphics, component) -> drawRow(graphics, component.x(), component.y(), component.width(), component.height()));
            icon.positioning(Positioning.absolute(3, 3));
            name.color(Color.ofRgb(TITLE_COLOR)).positioning(Positioning.absolute(22, 3));
            detail.color(Color.ofRgb(MUTED_COLOR)).positioning(Positioning.absolute(22, 12));
            name.text(Component.translatable("screen.transpo.transfer_bus.side." + side.getSerializedName()));
            info.color(Color.ofRgb(MUTED_COLOR));
            control.positioning(Positioning.absolute(ROW_WIDTH - CONTROL_WIDTH - 3, 3));
            control.surface(Surface.flat(0xFF6E6E6E).and(Surface.outline(0xFF373737))).padding(Insets.of(1));
            for (FaceMode mode : FaceMode.values()) {
                ButtonComponent button = Components.button(Component.empty(), pressed -> send(side, mode));
                button.sizing(Sizing.fixed(SEGMENT_WIDTH), Sizing.fixed(14));
                button.renderer((graphics, component, delta) -> drawSegment(graphics, component, mode));
                button.tooltip(mode.description());
                buttons.put(mode, button);
                control.child(button);
            }
            layout.child(icon).child(name).child(detail);
        }

        private void update() {
            BlockState current = minecraft.level.getBlockState(menu.pos().relative(side));
            TransferBusMenu.Connection next = menu.connection(side);
            buttons.forEach((mode, button) -> button.active(menu.allows(side, mode)));
            if (next == connection && current == state) return;
            connection = next;
            state = current;
            boolean empty = next == TransferBusMenu.Connection.EMPTY;
            ItemStack stack = new ItemStack(current.getBlock());
            Component block = Component.translatable(empty ? "screen.transpo.transfer_bus.empty" : current.getBlock().getDescriptionId());
            icon.stack(empty ? ItemStack.EMPTY : stack);
            detail.text(Component.literal(fit(block, next == TransferBusMenu.Connection.INVENTORY ? TEXT_WIDTH : ROW_WIDTH - 26)));
            name.color(Color.ofRgb(empty ? MUTED_COLOR : TITLE_COLOR));
            layout.removeChild(control);
            layout.removeChild(info);
            if (next == TransferBusMenu.Connection.INVENTORY) {
                layout.child(control);
            } else if (!empty) {
                info.text(current.getBlock() instanceof TransferBusBlock bus
                        ? Component.translatable("screen.transpo.transfer_bus.bus", bus.tier().level())
                        : Component.translatable("screen.transpo.transfer_bus.controller"));
                info.positioning(Positioning.absolute(ROW_WIDTH - 4 - font.width(info.text()), 3));
                layout.child(info);
            }
        }

        private String fit(Component text, int width) {
            String value = text.getString();
            return font.width(value) <= width ? value : font.plainSubstrByWidth(value, width - font.width("...")) + "...";
        }

        private void drawRow(GuiGraphics graphics, int x, int y, int width, int height) {
            boolean empty = connection == TransferBusMenu.Connection.EMPTY;
            graphics.fill(x, y, x + width, y + height, empty ? 0xFF9A9A9A : 0xFFC6C6C6);
            if (empty) return;
            graphics.fill(x, y, x + width, y + 1, 0xFFFFFFFF);
            graphics.fill(x, y, x + 1, y + height, 0xFFFFFFFF);
            graphics.fill(x, y + height - 1, x + width, y + height, 0xFF555555);
            graphics.fill(x + width - 1, y, x + width, y + height, 0xFF555555);
        }

        private void drawSegment(GuiGraphics graphics, ButtonComponent button, FaceMode mode) {
            boolean selected = menu.mode(side) == mode;
            int x = button.getX();
            int y = button.getY();
            if (selected && mode == FaceMode.IGNORE) {
                graphics.fill(x, y, x + button.width(), y + button.height(), 0xFF8B8B8B);
            } else if (selected) {
                Sprite sprite = mode == FaceMode.PULL ? PULL_SEGMENT : PUSH_SEGMENT;
                graphics.blit(WIDGETS, x, y, sprite.u(), sprite.v(), sprite.width(), sprite.height(), WIDGETS_WIDTH, WIDGETS_HEIGHT);
            }
            int color = !button.active() ? 0x9A9A9A : selected || button.isHovered() ? 0xFFFFFF : 0xC8C8C8;
            Component text = mode.displayName();
            graphics.drawString(font, text, x + (button.width() - font.width(text) + 1) / 2, y + 3, color, selected);
        }
    }
}
