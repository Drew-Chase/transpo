package com.github.drewchase.fabric.transpo.client.screen;

import com.github.drewchase.fabric.transpo.bus.BusTier;
import com.github.drewchase.fabric.transpo.bus.EnergyTransferKind;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.NetworkEntry;
import com.github.drewchase.fabric.transpo.network.NodePackets;
import com.github.drewchase.fabric.transpo.network.NodePackets.NodeEntry;
import com.github.drewchase.fabric.transpo.network.NodePackets.NodeGraph;
import com.github.drewchase.fabric.transpo.network.NodePackets.NodeKind;
import com.github.drewchase.fabric.transpo.network.NodePackets.NodeList;
import com.github.drewchase.fabric.transpo.network.NodePackets.NodeValues;
import com.github.drewchase.fabric.transpo.network.NodePackets.RenameNode;
import com.github.drewchase.fabric.transpo.network.NodePackets.Watch;
import com.github.drewchase.fabric.transpo.persistence.BatteryIndex;
import com.github.drewchase.fabric.transpo.registry.TranspoRegistries;
import com.github.drewchase.fabric.transpo.transfer.ControllerMode;
import com.github.drewchase.fabric.transpo.transfer.Network;
import com.github.drewchase.fabric.transpo.transfer.TransferType;
import io.wispforest.owo.ui.base.BaseComponent;
import io.wispforest.owo.ui.component.ButtonComponent;
import io.wispforest.owo.ui.component.Components;
import io.wispforest.owo.ui.component.TextBoxComponent;
import io.wispforest.owo.ui.core.OwoUIDrawContext;
import io.wispforest.owo.ui.core.Positioning;
import io.wispforest.owo.ui.core.Sizing;
import io.wispforest.owo.ui.util.ScissorStack;
import io.wispforest.owo.ui.util.UISounds;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** Every block linked to a network. The selected one can be renamed and shows what it moved over time. */
@Environment(EnvType.CLIENT)
final class NodesPage extends NetworkPage {
    private static final int NARROW_LIST = 184;
    private static final int WIDE_LIST = 200;
    private static final int ROW_STEP = 23;
    private static final int SCROLL_STEP = 12;
    private static final int NAME_Y = 50;
    private static final int STATS_Y = 72;
    private static final int STAT_STEP = 10;
    private static final int GRAPH_Y = 124;

    private final Rows rows;
    private final int detailX;
    private final int detailWidth;
    private final GraphComponent graph;
    private final TextBoxComponent name;
    private final ButtonComponent rename;
    private List<NodeEntry> nodes = List.of();
    private List<Float> rates = List.of();
    private List<Long> stored = List.of();
    private @Nullable NodeGraph shown;
    private boolean loaded;
    private int more;
    private int selected = NodePackets.WHOLE_NETWORK;

    NodesPage(NetworkScreen<?> screen, int width, int height) {
        super(screen, width, height);
        int listWidth = width < 340 ? NARROW_LIST : WIDE_LIST;
        detailX = LEFT + listWidth + LEFT;
        detailWidth = width - LEFT - detailX;
        rows = new Rows(listWidth, height - TOP - LEFT);
        child(rows);
        graph = new GraphComponent(detailX, GRAPH_Y, detailWidth, height - GRAPH_Y - 6);
        name = Components.textBox(Sizing.fixed(detailWidth - 36));
        name.verticalSizing(Sizing.fixed(16));
        name.positioning(Positioning.absolute(detailX, NAME_Y));
        name.setMaxLength(Network.MAX_NAME_LENGTH);
        name.keyPress().subscribe((key, scanCode, modifiers) -> {
            if (key != GLFW.GLFW_KEY_ENTER && key != GLFW.GLFW_KEY_KP_ENTER) return false;
            rename();
            return true;
        });
        rename = Components.button(NetworkText.of("node.rename"), button -> rename());
        rename.sizing(Sizing.fixed(32), Sizing.fixed(18)).positioning(Positioning.absolute(detailX + detailWidth - 32, NAME_Y - 1));
        name.onChanged().subscribe(value -> updateRename());
    }

    void network(@Nullable NetworkEntry network) {
        if (network == null || this.network == null || !network.id().equals(this.network.id())) {
            nodes = List.of();
            rates = List.of();
            stored = List.of();
            loaded = false;
            more = 0;
            this.network = network;
            select(NodePackets.WHOLE_NETWORK);
            rows.scroll.content(0);
        }
        this.network = network;
    }

    void show(NodeList packet) {
        if (network == null || !packet.network().equals(network.id())) return;
        boolean first = !loaded;
        loaded = true;
        nodes = packet.nodes();
        more = packet.more();
        rates = List.of();
        stored = List.of();
        rows.scroll.content(nodes.size() * ROW_STEP + (more > 0 ? 12 : 0) - 1);
        if (selected() != null) updateRename();
        else select(nodes.stream().filter(NodeEntry::here).findFirst().or(() -> nodes.stream().findFirst()).map(NodeEntry::id).orElse(NodePackets.WHOLE_NETWORK));
        for (int i = 0; first && i < nodes.size(); i++) if (nodes.get(i).id() == selected) rows.scroll.reveal(i * ROW_STEP, ROW_STEP);
    }

    void show(NodeValues packet) {
        if (network == null || !packet.network().equals(network.id()) || packet.rates().size() != nodes.size()) return;
        rates = packet.rates();
        stored = packet.stored();
    }

    void show(NodeGraph packet) {
        if (network == null || !packet.network().equals(network.id()) || packet.node() != selected) return;
        shown = packet;
        graph.show(packet, network.type());
    }

    private @Nullable NodeEntry selected() {
        for (NodeEntry node : nodes) if (node.id() == selected) return node;
        return null;
    }

    private void select(int id) {
        selected = id;
        shown = null;
        NodeEntry node = selected();
        graph.show(null, network == null ? TransferType.ITEM : network.type());
        name.text(node == null ? "" : node.name());
        toggle(name, node != null && node.canRename());
        toggle(rename, node != null && node.canRename());
        toggle(graph, node != null && node.kind() != NodeKind.BATTERY);
        updateRename();
    }

    private void toggle(io.wispforest.owo.ui.core.Component component, boolean visible) {
        if (visible && !component.hasParent()) child(component);
        else if (!visible && component.hasParent()) removeChild(component);
    }

    private void updateRename() {
        NodeEntry node = selected();
        rename.active(node != null && !name.getValue().strip().equals(node.name()));
    }

    private void rename() {
        NodeEntry node = selected();
        if (node != null && network != null && rename.active()) screen.send(new RenameNode(network.id(), node.id(), name.getValue()));
    }

    @Override
    @Nullable Watch watch() {
        return network == null ? null : new Watch(Optional.of(network.id()), true, selected, false, range);
    }

    @Override
    protected int titleWidth() {
        return rangeX() - LEFT - 18;
    }

    private static String title(NodeEntry node) {
        if (!node.name().isEmpty()) return node.name();
        return node.pos().map(NodesPage::position).orElseGet(() -> NetworkText.of("node.unnamed").getString());
    }

    private static String position(BlockPos pos) {
        return pos.getX() + ", " + pos.getY() + ", " + pos.getZ();
    }

    private static String kind(NodeEntry node) {
        return NetworkText.of("node." + node.kind().name().toLowerCase(Locale.ROOT), node.tier()).getString();
    }

    private static int color(NodeEntry node) {
        return switch (node.kind()) {
            case INPUT -> ControllerMode.INPUT.color();
            case OUTPUT -> ControllerMode.OUTPUT.color();
            case BATTERY -> 0xA02818;
        };
    }

    private static ItemStack icon(NodeEntry node, TransferType type) {
        if (node.kind() == NodeKind.BATTERY) return new ItemStack(TranspoRegistries.NETWORK_BATTERIES.get(Math.max(0, node.tier() - 1)));
        return new ItemStack(switch (type) {
            case ITEM -> TranspoRegistries.ITEM_NETWORK_CONTROLLER_BLOCK;
            case FLUID -> TranspoRegistries.FLUID_NETWORK_CONTROLLER_BLOCK;
            case ENERGY -> TranspoRegistries.ENERGY_NETWORK_CONTROLLER_BLOCK;
        });
    }

    private long stored(NodeEntry node) {
        int index = nodes.indexOf(node);
        return index < stored.size() ? stored.get(index) : 0;
    }

    @Override
    protected void drawPage(OwoUIDrawContext context, NetworkEntry network, int mouseX, int mouseY) {
        NodeEntry node = selected();
        if (node == null) return;
        int left = x + detailX;
        Widgets.text(context, Widgets.fit(title(node), detailWidth), left, y + TOP, Widgets.TEXT);
        Widgets.text(context, Widgets.fit(kind(node), detailWidth), left, y + TOP + 10, color(node));
        stat(context, 0, "stat.world", NetworkText.world(node.dimension()));
        stat(context, 1, "stat.position", node.pos().map(NodesPage::position).orElseGet(() -> NetworkText.of("node.hidden").getString()));
        if (node.kind() == NodeKind.BATTERY) {
            long capacity = BatteryIndex.capacity(BusTier.byOrdinal(node.tier() - 1));
            stat(context, 2, "stat.stored", EnergyTransferKind.energy(stored(node)));
            stat(context, 3, "stat.capacity", EnergyTransferKind.energy(capacity));
            Widgets.energyBar(context, left, y + STATS_Y + 4 * STAT_STEP + 2, detailWidth, 12, stored(node), capacity);
        } else if (shown != null) {
            stat(context, 2, "stat.average", NetworkText.rate(network.type(), shown.average()));
            stat(context, 3, "stat.peak", NetworkText.rate(network.type(), shown.peak()));
            stat(context, 4, "stat.total", NetworkText.amount(network.type(), shown.total()));
        }
    }

    private void stat(OwoUIDrawContext context, int row, String key, String value) {
        String label = NetworkText.of(key).getString();
        int top = y + STATS_Y + row * STAT_STEP;
        Widgets.text(context, label, x + detailX, top, Widgets.MUTED);
        Widgets.textRight(context, Widgets.fit(value, detailWidth - Widgets.font().width(label) - 4), x + detailX + detailWidth, top, Widgets.TEXT);
    }

    /** The scrolling list of nodes. */
    private final class Rows extends BaseComponent {
        private static final int TRACK_WIDTH = 6;
        private static final int TITLE_X = 22;

        private final int listWidth;
        private final int listHeight;
        private final int right;
        private final ScrollBar scroll;

        private Rows(int width, int height) {
            listWidth = width;
            listHeight = height;
            right = width - 18;
            scroll = new ScrollBar(Widgets.SCROLL_THUMB, Widgets.SCROLL_THUMB_FULL, height - 4, height - 6);
            positioning(Positioning.absolute(LEFT, TOP));
            sizing(Sizing.fixed(width), Sizing.fixed(height));
        }

        @Override
        public void draw(OwoUIDrawContext context, int mouseX, int mouseY, float partialTicks, float delta) {
            Widgets.inset(context, x, y, listWidth, listHeight, 0xFF8B8B8B);
            if (loaded && nodes.isEmpty()) context.drawCenteredString(Widgets.font(), NetworkText.of("node.none"), x + (listWidth - 8) / 2, y + listHeight / 2 - 4, Widgets.LIGHT);
            int hovered = rowAt(mouseX - x, mouseY - y);
            int top = y + 3 - scroll.offset();
            ScissorStack.push(x + 2, y + 2, listWidth - 12, listHeight - 4, context.pose());
            for (int i = Math.max(0, scroll.offset() / ROW_STEP); i < nodes.size() && i * ROW_STEP <= scroll.offset() + listHeight; i++) drawRow(context, nodes.get(i), i, x + 3, top + i * ROW_STEP, i == hovered);
            if (more > 0) context.drawCenteredString(Widgets.font(), NetworkText.of("node.more", more), x + (listWidth - 8) / 2, top + nodes.size() * ROW_STEP + 1, Widgets.LIGHT);
            ScissorStack.pop();
            int track = x + listWidth - 8;
            context.fill(track, y + 2, track + TRACK_WIDTH, y + listHeight - 2, Widgets.TRACK);
            scroll.draw(context, track, y + 2);
        }

        private void drawRow(OwoUIDrawContext context, NodeEntry node, int index, int x, int y, boolean hovered) {
            boolean wide = listWidth == WIDE_LIST;
            if (node.id() == selected) Widgets.draw(context, wide ? Widgets.WIDE_ROW_SELECTED : Widgets.ROW_SELECTED, x - 1, y - 1);
            else if (wide) Widgets.draw(context, hovered ? Widgets.WIDE_ROW_HOVER : Widgets.WIDE_ROW, x, y);
            else Widgets.draw(context, hovered ? Widgets.ROW_HOVER : Widgets.ROW, x, y);
            TransferType type = network == null ? TransferType.ITEM : network.type();
            context.renderFakeItem(icon(node, type), x + 3, y + 3);
            String value = node.kind() == NodeKind.BATTERY ? EnergyTransferKind.energy(stored(node)) : NetworkText.rate(type, index < rates.size() ? rates.get(index) : 0);
            Widgets.textRight(context, value, x + right, y + 3, Widgets.MUTED);
            Widgets.text(context, Widgets.fit(title(node), right - TITLE_X - Widgets.font().width(value) - 4), x + TITLE_X, y + 3, Widgets.TEXT);
            String kind = kind(node);
            Widgets.text(context, kind, x + TITLE_X, y + 12, color(node));
            String where = " – " + (node.here() ? NetworkText.of("node.here").getString() : NetworkText.world(node.dimension()));
            Widgets.text(context, Widgets.fit(where, right - TITLE_X - Widgets.font().width(kind)), x + TITLE_X + Widgets.font().width(kind), y + 12, Widgets.MUTED);
        }

        private int rowAt(double mouseX, double mouseY) {
            if (mouseX < 3 || mouseX >= listWidth - 11 || mouseY < 2 || mouseY >= listHeight - 2) return -1;
            int row = (int) (mouseY - 3 + scroll.offset()) / ROW_STEP;
            return row < nodes.size() ? row : -1;
        }

        @Override
        public boolean onMouseDown(double mouseX, double mouseY, int button) {
            if (button != 0) return false;
            if (mouseX >= listWidth - 8) {
                scroll.grab(mouseY - 2);
                return true;
            }
            int row = rowAt(mouseX, mouseY);
            if (row < 0) return false;
            UISounds.playButtonSound();
            select(nodes.get(row).id());
            screen.watch();
            return true;
        }

        @Override
        public boolean onMouseDrag(double mouseX, double mouseY, double deltaX, double deltaY, int button) {
            return scroll.drag(mouseY - 2);
        }

        @Override
        public boolean onMouseUp(double mouseX, double mouseY, int button) {
            scroll.release();
            return true;
        }

        @Override
        public boolean onMouseScroll(double mouseX, double mouseY, double amount) {
            scroll.scrollTo(scroll.offset() - (int) Math.round(amount * SCROLL_STEP));
            return true;
        }

        @Override
        public boolean canFocus(FocusSource source) {
            return source == FocusSource.MOUSE_CLICK;
        }
    }
}
