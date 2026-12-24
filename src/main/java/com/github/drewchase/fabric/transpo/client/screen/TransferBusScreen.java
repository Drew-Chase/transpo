package com.github.drewchase.fabric.transpo.client.screen;

import com.github.drewchase.fabric.transpo.Transpo;
import com.github.drewchase.fabric.transpo.block.TransferBusBlock;
import com.github.drewchase.fabric.transpo.bus.FaceMode;
import com.github.drewchase.fabric.transpo.bus.ItemTransferKind;
import com.github.drewchase.fabric.transpo.bus.TransferKind;
import com.github.drewchase.fabric.transpo.client.screen.dialog.BusAccessDialog;
import com.github.drewchase.fabric.transpo.client.screen.dialog.ControllerDialog;
import com.github.drewchase.fabric.transpo.client.screen.dialog.DialogStack;
import com.github.drewchase.fabric.transpo.client.screen.dialog.MemberActions;
import com.github.drewchase.fabric.transpo.client.screen.dialog.MembersDialog;
import com.github.drewchase.fabric.transpo.client.ui.ButtonComponent;
import com.github.drewchase.fabric.transpo.client.ui.Canvas;
import com.github.drewchase.fabric.transpo.client.ui.Components;
import com.github.drewchase.fabric.transpo.client.ui.Containers;
import com.github.drewchase.fabric.transpo.client.ui.FlowLayout;
import com.github.drewchase.fabric.transpo.client.ui.HorizontalAlignment;
import com.github.drewchase.fabric.transpo.client.ui.Insets;
import com.github.drewchase.fabric.transpo.client.ui.ItemComponent;
import com.github.drewchase.fabric.transpo.client.ui.LabelComponent;
import com.github.drewchase.fabric.transpo.client.ui.Positioning;
import com.github.drewchase.fabric.transpo.client.ui.Sizing;
import com.github.drewchase.fabric.transpo.client.ui.Surface;
import com.github.drewchase.fabric.transpo.client.ui.VerticalAlignment;
import com.github.drewchase.fabric.transpo.menu.TransferBusMenu;
import com.github.drewchase.fabric.transpo.network.BusPackets.*;
import com.github.drewchase.fabric.transpo.network.Packets;
import com.github.drewchase.fabric.transpo.transfer.Sprite;
import com.github.drewchase.fabric.transpo.transfer.TransferOrder;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Environment(EnvType.CLIENT)
public class TransferBusScreen extends PanelScreen<TransferBusMenu> {
    private static final ResourceLocation WIDGETS = Transpo.id("textures/gui/widgets.png");
    private static final int WIDGETS_WIDTH = 256;
    private static final int WIDGETS_HEIGHT = 303;
    private static final Sprite PULL_SEGMENT = new Sprite(187, 218, 26, 14);
    private static final Sprite PUSH_SEGMENT = new Sprite(215, 218, 26, 14);
    private static final BusState UNKNOWN = new BusState(new BusAccess("", "", true, false, List.of()), false, true, List.of(), 0, List.of());
    private static final UUID MEMBERS = new UUID(0, 0);
    private static final int PANEL_WIDTH = 236;
    private static final int LIST_WIDTH = PANEL_WIDTH - 16;
    private static final int ROW_WIDTH = LIST_WIDTH - 6;
    private static final int ROW_HEIGHT = 22;
    private static final int SEGMENT_WIDTH = 26;
    private static final int CONTROL_WIDTH = SEGMENT_WIDTH * 3 + 2;
    private static final int TEXT_WIDTH = ROW_WIDTH - 22 - CONTROL_WIDTH - 6;
    private static final int TITLE_COLOR = 0x404040;
    private static final int MUTED_COLOR = 0x6B6B6B;

    private final LabelComponent filterLabel = Components.label(Component.empty());
    private final LabelComponent heldLabel = Components.label(Component.empty());
    private ButtonComponent accessButton;
    private ButtonComponent removeFilter;
    private BusState state = UNKNOWN;
    private OrderButton orderButton;
    private final Map<Direction, Row> rows = new EnumMap<>(Direction.class);

    public TransferBusScreen(TransferBusMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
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
        panel.child(Components.label(title).color(TITLE_COLOR));
        panel.child(Components.label(Component.translatable("screen.transpo.transfer_bus.hint")).color(MUTED_COLOR));
        panel.child(list);
        ButtonComponent order = Components.button(Component.empty(), pressed -> {
        });
        order.sizing(Sizing.fixed(18), Sizing.fixed(18)).positioning(Positioning.absolute(LIST_WIDTH - 18, 0));
        orderButton = new OrderButton(order, this::send);
        panel.child(order);
        accessButton = Components.button(Component.empty(), pressed -> open(new BusAccessDialog(this)));
        accessButton.sizing(Sizing.fixed(18), Sizing.fixed(18)).positioning(Positioning.absolute(LIST_WIDTH - 38, 0));
        accessButton.renderer((graphics, button) -> {
            ButtonComponent.Renderer.VANILLA.draw(graphics, button);
            Widgets.draw(graphics, state.access().isPublic() ? Widgets.LOCK_INACTIVE : Widgets.LOCK, button.x() + 7, button.y() + 6);
        });
        panel.child(accessButton);
        FlowLayout status = Containers.horizontalFlow(Sizing.fixed(LIST_WIDTH), Sizing.fixed(22));
        filterLabel.color(TITLE_COLOR).positioning(Positioning.absolute(0, 1));
        heldLabel.color(MUTED_COLOR).positioning(Positioning.absolute(0, 12));
        removeFilter = Components.button(Component.translatable("screen.transpo.transfer_bus.filter.remove"), pressed -> send(new RemoveBusFilter()));
        removeFilter.sizing(Sizing.fixed(54), Sizing.fixed(18)).positioning(Positioning.absolute(LIST_WIDTH - 54, 2));
        status.child(filterLabel).child(heldLabel).child(removeFilter);
        // Energy has no filters and never waits in a cable.
        if (kind().filterable() || !kind().instant()) panel.child(status);
        show(state);
        root.child(panel);
        update();
    }

    @Override
    protected void init() {
        super.init();
        send(new RequestBusState());
    }

    public void show(BusState next) {
        state = next;
        boolean isPublic = next.access().isPublic();
        accessButton.tooltip(Component.translatable("screen.transpo.transfer_bus.access.tooltip", NetworkText.of(isPublic ? "public" : "private")));
        List<Component> items = new ArrayList<>();
        for (int id : next.filtered()) items.add(BuiltInRegistries.ITEM.byId(id).getDescription());
        String mode = next.allow() ? "allow" : "block";
        Component filter = !next.hasFilter() ? Component.translatable("screen.transpo.transfer_bus.filter.none")
                : items.isEmpty() ? Component.translatable("screen.transpo.transfer_bus.filter.empty")
                : Component.translatable("screen.transpo.transfer_bus.filter." + mode, items.size());
        filterLabel.text(filter);
        if (items.isEmpty()) items.add(Component.translatable("item.transpo.filter_mesh.attach"));
        filterLabel.tooltip(items);
        removeFilter.active(next.hasFilter());
        long waiting = 0;
        List<Component> held = new ArrayList<>();
        for (HeldItem item : next.waiting()) {
            waiting += item.amount();
            held.add(Component.literal(kind().format(item.amount()) + " ").append(BuiltInRegistries.ITEM.byId(item.item()).getDescription()));
        }
        heldLabel.text(Component.translatable(waiting > 0 ? "screen.transpo.transfer_bus.held.waiting" : "screen.transpo.transfer_bus.held", kind().format(next.moving()), kind().format(waiting)));
        heldLabel.color(waiting > 0 ? Widgets.ERROR : MUTED_COLOR);
        held.add(0, Component.translatable(waiting > 0 ? "screen.transpo.transfer_bus.held.waiting.desc" : "screen.transpo.transfer_bus.held.desc"));
        heldLabel.tooltip(held);
        dialogs.each(BusAccessDialog.class, BusAccessDialog::update);
        dialogs.each(MembersDialog.class, dialog -> dialog.show(MEMBERS, next.access().members()));
        dialogs.closeStale();
    }

    public void show(BusMemberResult packet) {
        dialogs.each(MembersDialog.class, dialog -> dialog.show(MEMBERS, packet.name(), packet.result()));
    }

    private TransferKind<?> kind() {
        return minecraft != null && minecraft.level != null && minecraft.level.getBlockState(menu.pos()).getBlock() instanceof TransferBusBlock bus ? bus.kind() : ItemTransferKind.INSTANCE;
    }

    public BusAccess access() {
        return state.access();
    }

    public <R extends Record> void send(R packet) {
        Packets.sendToServer(packet);
    }

    public MemberActions memberActions() {
        return new MemberActions() {
            @Override
            public UUID list() {
                return MEMBERS;
            }

            @Override
            public boolean editable() {
                return access().canEdit();
            }

            @Override
            public void request() {
                send(new RequestBusState());
            }

            @Override
            public void add(String name) {
                send(new AddBusMember(name));
            }

            @Override
            public void remove(UUID player) {
                send(new RemoveBusMember(player));
            }

            @Override
            public void close() {
                closeDialog();
            }
        };
    }

    @Override
    protected void containerTick() {
        update();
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
        private boolean configurable;

        private Row(Direction side) {
            this.side = side;
            layout.surface((graphics, component) -> drawRow(graphics, component.x(), component.y(), component.width(), component.height()));
            icon.positioning(Positioning.absolute(3, 3));
            name.color(TITLE_COLOR).positioning(Positioning.absolute(22, 3));
            detail.color(MUTED_COLOR).positioning(Positioning.absolute(22, 12));
            name.text(Component.translatable("screen.transpo.transfer_bus.side." + side.getSerializedName()));
            info.color(MUTED_COLOR);
            control.positioning(Positioning.absolute(ROW_WIDTH - CONTROL_WIDTH - 3, 3));
            control.surface(Surface.flat(0xFF6E6E6E).and(Surface.outline(0xFF373737))).padding(Insets.of(1));
            for (FaceMode mode : FaceMode.values()) {
                ButtonComponent button = Components.button(Component.empty(), pressed -> send(side, mode));
                button.sizing(Sizing.fixed(SEGMENT_WIDTH), Sizing.fixed(14));
                button.renderer((graphics, component) -> drawSegment(graphics, component, mode));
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
            boolean controls = next == TransferBusMenu.Connection.INVENTORY || menu.mode(side) != FaceMode.IGNORE;
            if (next == connection && current == state && controls == configurable) return;
            configurable = controls;
            connection = next;
            state = current;
            boolean empty = next == TransferBusMenu.Connection.EMPTY;
            ItemStack stack = new ItemStack(current.getBlock());
            Component block = Component.translatable(empty ? "screen.transpo.transfer_bus.empty" : current.getBlock().getDescriptionId());
            icon.stack(empty ? ItemStack.EMPTY : stack);
            detail.text(Component.literal(fit(block, controls ? TEXT_WIDTH : ROW_WIDTH - 26)));
            name.color(empty ? MUTED_COLOR : TITLE_COLOR);
            layout.removeChild(control);
            layout.removeChild(info);
            if (controls) {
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

        private void drawRow(Canvas graphics, int x, int y, int width, int height) {
            boolean empty = connection == TransferBusMenu.Connection.EMPTY;
            graphics.fill(x, y, x + width, y + height, empty ? 0xFF9A9A9A : 0xFFC6C6C6);
            if (empty) return;
            graphics.fill(x, y, x + width, y + 1, 0xFFFFFFFF);
            graphics.fill(x, y, x + 1, y + height, 0xFFFFFFFF);
            graphics.fill(x, y + height - 1, x + width, y + height, 0xFF555555);
            graphics.fill(x + width - 1, y, x + width, y + height, 0xFF555555);
        }

        private void drawSegment(Canvas graphics, ButtonComponent button, FaceMode mode) {
            boolean selected = menu.mode(side) == mode;
            int x = button.x();
            int y = button.y();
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
