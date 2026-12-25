package com.github.drewchase.fabric.transpo.client.screen;

import com.github.drewchase.fabric.transpo.bus.EnergyTransferKind;
import com.github.drewchase.fabric.transpo.client.ui.BaseComponent;
import com.github.drewchase.fabric.transpo.client.ui.Canvas;
import com.github.drewchase.fabric.transpo.client.ui.Positioning;
import com.github.drewchase.fabric.transpo.client.ui.Sizing;
import com.github.drewchase.fabric.transpo.client.ui.UISounds;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.NetworkEntry;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.NetworkRate;
import com.github.drewchase.fabric.transpo.network.NodePackets.NodeEntry;
import com.github.drewchase.fabric.transpo.network.PortalPackets.Destination;
import com.github.drewchase.fabric.transpo.network.PortalPackets.PortalPeer;
import com.github.drewchase.fabric.transpo.platform.ClientOnly;
import com.github.drewchase.fabric.transpo.transfer.ControllerMode;
import com.github.drewchase.fabric.transpo.transfer.Sprite;
import com.github.drewchase.fabric.transpo.transfer.TransferType;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntConsumer;

@ClientOnly
public final class NetworkListComponent extends BaseComponent {
    private static final int CONTENT_X = 3;
    private static final int CONTENT_Y = 3;
    private static final int TRACK_Y = 2;
    private static final int TRACK_WIDTH = 6;
    private static final int HEADER_STEP = 13;
    private static final int ROW_STEP = 23;
    private static final int PEER_STEP = 13;
    private static final int SCROLL_STEP = 12;
    private static final int TITLE_X = 22;
    private static final int PICKED = 0xFF3B62B8;
    private static final int PEER_HOVER = 0x40FFFFFF;
    private static final int CLOSED = 0xFF9090;

    private final Consumer<UUID> onSelect;
    private final Function<NetworkEntry, List<Component>> prompts;
    private final boolean byType;
    private final boolean portal;
    private Map<UUID, Destination> destinations = Map.of();
    private List<PortalPeer> peers = List.of();
    private IntConsumer onPick = node -> {
    };
    private final int contentWidth;
    private final int contentHeight;
    private final int right;
    private final ScrollBar scroll;
    private final Set<Enum<?>> collapsed = new HashSet<>();
    private @Nullable Consumer<UUID> onEdit;
    private @Nullable TransferType only;
    private final List<Row> rows = new ArrayList<>();
    private final Component linkedText = NetworkText.of("linked");
    private final Component exitText = EntityPortalScreen.text("exit");
    private final Component noMatches;

    private List<NetworkEntry> networks = List.of();
    private Map<UUID, Float> rates = Map.of();
    private Map<UUID, NetworkRate> batteries = Map.of();
    private final Set<UUID> linked = new HashSet<>();
    private final Map<TransferType, ControllerMode> modes = new EnumMap<>(TransferType.class);
    private @Nullable UUID selected;
    private String search = "";
    private @Nullable Row hovered;

    private NetworkListComponent(boolean byType, boolean portal, int y, int width, int height, Consumer<UUID> onSelect, Function<NetworkEntry, List<Component>> prompts) {
        this.byType = byType;
        this.portal = portal;
        noMatches = portal ? EntityPortalScreen.text("no_matches") : NetworkText.of("no_matches");
        this.onSelect = onSelect;
        this.prompts = prompts;
        contentWidth = width - 14;
        contentHeight = height - 6;
        right = contentWidth - 4;
        scroll = new ScrollBar(Widgets.SCROLL_THUMB, Widgets.SCROLL_THUMB_FULL, height - 4, contentHeight);
        positioning(Positioning.absolute(8, y));
        sizing(Sizing.fixed(width), Sizing.fixed(height));
    }

    /** The list of a screen for one type, grouped by color. */
    public static NetworkListComponent byColor(Consumer<UUID> onSelect, Function<NetworkEntry, List<Component>> prompts) {
        return new NetworkListComponent(false, false, 66, 184, 118, onSelect, prompts);
    }

    /** The wider list of a screen for several types, grouped by type. */
    public static NetworkListComponent byType(Consumer<UUID> onSelect, Function<NetworkEntry, List<Component>> prompts) {
        return new NetworkListComponent(true, false, 49, 200, 130, onSelect, prompts);
    }

    /** The list of a portal, which shows what a trip to each destination costs. */
    public static NetworkListComponent destinations(int y, Consumer<UUID> onSelect, Function<NetworkEntry, List<Component>> prompts) {
        return new NetworkListComponent(false, true, y, 184, 118, onSelect, prompts);
    }

    public void destinations(Map<UUID, Destination> destinations) {
        this.destinations = destinations;
        rebuild();
    }

    /** The portals to pick from, listed below the linked destination. */
    public void peers(List<PortalPeer> peers) {
        this.peers = peers;
        rebuild();
    }

    /** Runs with the node ID of a portal that is clicked. */
    public NetworkListComponent onPick(IntConsumer onPick) {
        this.onPick = onPick;
        return this;
    }

    /** Runs when a network is right-clicked. */
    public NetworkListComponent onEdit(Consumer<UUID> onEdit) {
        this.onEdit = onEdit;
        return this;
    }

    /** Shows one type only, or all of them. */
    public void only(@Nullable TransferType type) {
        only = type;
        rebuild();
    }

    /** How many networks the search and the filter leave. */
    public int shown() {
        return (int) networks.stream().filter(this::matches).count();
    }

    private boolean matches(NetworkEntry network) {
        return (only == null || network.type() == only) && (isFound(network.name()) || linked.contains(network.id()) && peers.stream().anyMatch(this::matches));
    }

    private boolean matches(PortalPeer peer) {
        return isFound(NodesPage.title(peer.node()));
    }

    private boolean isFound(String text) {
        return search.isEmpty() || text.toLowerCase(Locale.ROOT).contains(search);
    }

    private Enum<?> group(NetworkEntry network) {
        return byType ? network.type() : network.color();
    }

    private ControllerMode mode(TransferType type) {
        return modes.getOrDefault(type, ControllerMode.INPUT);
    }

    public void networks(List<NetworkEntry> networks, Map<TransferType, NetworkScreen.ChannelState> channels) {
        this.networks = new ArrayList<>(networks);
        this.networks.sort(Comparator.comparing((NetworkEntry network) -> group(network).ordinal()).thenComparing(NetworkEntry::color).thenComparing(NetworkEntry::name, String.CASE_INSENSITIVE_ORDER).thenComparing(NetworkEntry::id));
        linked.clear();
        channels.values().forEach(channel -> {
            if (channel.linked() != null) linked.add(channel.linked().id());
        });
        rebuild();
    }

    public void rates(Map<UUID, Float> rates, Map<UUID, NetworkRate> batteries) {
        this.rates = rates;
        this.batteries = batteries;
        rebuild();
    }

    public void search(String search) {
        this.search = search.strip().toLowerCase(Locale.ROOT);
        rebuild();
    }

    public void mode(TransferType type, ControllerMode mode) {
        modes.put(type, mode);
    }

    public void select(@Nullable UUID network) {
        selected = network;
    }

    public void reveal(NetworkEntry network) {
        if (collapsed.remove(group(network))) rebuild();
        for (Row row : rows) {
            if (row.network == network && row.peer == null) scroll.reveal(row.y, Math.min(contentHeight, ROW_STEP + (linked.contains(network.id()) ? peers.size() * PEER_STEP : 0)));
        }
    }

    private void rebuild() {
        Map<Enum<?>, List<NetworkEntry>> groups = new LinkedHashMap<>();
        for (NetworkEntry network : networks) {
            if (matches(network)) groups.computeIfAbsent(group(network), key -> new ArrayList<>()).add(network);
        }
        rows.clear();
        hovered = null;
        int y = 0;
        for (Map.Entry<Enum<?>, List<NetworkEntry>> group : groups.entrySet()) {
            rows.add(header(y, group.getKey(), group.getValue()));
            y += HEADER_STEP;
            if (!isOpen(group.getKey())) continue;
            for (NetworkEntry network : group.getValue()) {
                rows.add(row(y, network));
                y += ROW_STEP;
                if (!linked.contains(network.id())) continue;
                for (PortalPeer peer : peers) {
                    if (!matches(peer) && !isFound(network.name())) continue;
                    rows.add(row(y, network, peer));
                    y += PEER_STEP;
                }
            }
        }
        scroll.content(y - 1);
    }

    private boolean isOpen(Enum<?> group) {
        return !search.isEmpty() || !collapsed.contains(group);
    }

    private Row header(int y, Enum<?> key, List<NetworkEntry> group) {
        boolean holdsLinked = !isOpen(key) && group.stream().anyMatch(network -> linked.contains(network.id()));
        String title = (key instanceof DyeColor color ? Component.translatable("color.minecraft." + color.getName()) : NetworkText.name((TransferType) key)).getString();
        return new Row(y, null, key, title, Widgets.font().width(title), Integer.toString(group.size()), "", "", ItemStack.EMPTY, holdsLinked, null);
    }

    private Row row(int y, NetworkEntry network, PortalPeer peer) {
        String cost = peer.open() ? EnergyTransferKind.energy(peer.cost()) : EntityPortalScreen.text("closed").getString();
        String title = Widgets.fit(NodesPage.title(peer.node()), right - 4 - TITLE_X - Widgets.font().width(cost));
        return new Row(y, network, group(network), title, Widgets.font().width(title), cost, "", "", ItemStack.EMPTY, false, peer);
    }

    private Row row(int y, NetworkEntry network) {
        Font font = Widgets.font();
        boolean isLinked = linked.contains(network.id());
        String right = isLinked ? "" : portal ? cost(network) : NetworkText.rate(network.type(), rates.getOrDefault(network.id(), 0f));
        int rightWidth = isLinked ? chip(network).width() : font.width(right);
        int titleWidth = this.right - 4 - TITLE_X - rightWidth - (network.isPublic() ? 0 : 8) - (byType ? 11 : 0);
        String title = Widgets.fit(network.name(), titleWidth);
        String subtitle = portal ? EntityPortalScreen.text(network.inputs() == 1 ? "row.one" : "row", network.outputs() == 0 ? EntityPortalScreen.text("no_exit") : NetworkText.world(network), network.inputs()).getString()
                : network.worlds() == 0 ? NetworkText.of("row.unused").getString() : NetworkText.of("row.subtitle", NetworkText.world(network), network.inputs(), network.outputs()).getString();
        NetworkRate battery = batteries.get(network.id());
        String stored = battery == null ? "" : EnergyTransferKind.energy(battery.stored());
        int subtitleWidth = this.right - TITLE_X - (stored.isEmpty() ? 0 : font.width(stored) + 4);
        return new Row(y, network, group(network), title, font.width(title), right, Widgets.fit(subtitle, subtitleWidth), stored, NetworkText.icon(network), isLinked, null);
    }

    private String cost(NetworkEntry network) {
        Destination destination = destinations.get(network.id());
        return destination == null || destination.cost() < 0 ? "" : EnergyTransferKind.energy(destination.cost());
    }

    private Sprite chip(NetworkEntry network) {
        ControllerMode mode = mode(network.type());
        return portal && mode == ControllerMode.OUTPUT ? Widgets.CHIP_EXIT : Widgets.chip(mode);
    }

    @Override
    public void draw(Canvas context, int mouseX, int mouseY) {
        hovered = rowAt(mouseX - x, mouseY - y);
        if (rows.isEmpty()) {
            context.drawCenteredString(Widgets.font(), noMatches, x + width / 2, y + 50, Widgets.LIGHT);
        }
        int left = x + CONTENT_X;
        int top = y + CONTENT_Y - scroll.offset();
        context.scissor(left - 1, y + TRACK_Y, contentWidth + 2, height - 4);
        for (Row row : rows) {
            if (row.y + ROW_STEP < scroll.offset()) continue;
            if (row.y > scroll.offset() + contentHeight) break;
            if (row.network == null) drawHeader(context, row, left, top + row.y);
            else if (row.peer != null) drawPeer(context, row, row.peer, left, top + row.y);
            else drawRow(context, row, left, top + row.y);
        }
        context.disableScissor();
        int trackX = x + width - 8;
        context.fill(trackX, y + TRACK_Y, trackX + TRACK_WIDTH, y + height - 2, Widgets.TRACK);
        scroll.draw(context, trackX, y + TRACK_Y);
    }

    private void drawHeader(Canvas context, Row row, int x, int y) {
        Font font = Widgets.font();
        if (isOpen(row.group)) Widgets.draw(context, Widgets.CHEVRON_OPEN, x + 2, y + 4);
        else Widgets.draw(context, Widgets.CHEVRON_CLOSED, x + 3, y + 3);
        if (row.group instanceof DyeColor color) Widgets.swatch(context, color, x + 10, y + 2);
        else Widgets.smallItem(context, NetworkText.icon((TransferType) row.group), x + 10, y + 2);
        context.drawString(font, row.title, x + TITLE_X, y + 2, Widgets.WHITE, true);
        context.drawString(font, row.right, x + right - font.width(row.right), y + 2, Widgets.LIGHT, true);
        if (row.linked) Widgets.draw(context, Widgets.dot(row.group instanceof TransferType type ? mode(type) : modes.values().stream().findFirst().orElse(ControllerMode.INPUT)), x + TITLE_X + row.titleWidth + 4, y + 4);
    }

    private void drawPeer(Canvas context, Row row, PortalPeer peer, int x, int y) {
        if (peer.picked()) context.fill(x, y, x + contentWidth, y + PEER_STEP - 1, PICKED);
        else if (row == hovered) context.fill(x, y, x + contentWidth, y + PEER_STEP - 1, PEER_HOVER);
        Widgets.swatch(context, peer.color(), x + 10, y + 2);
        context.drawString(Widgets.font(), row.title, x + TITLE_X, y + 2, Widgets.WHITE, true);
        context.drawString(Widgets.font(), row.right, x + right - Widgets.font().width(row.right), y + 2, peer.open() ? Widgets.LIGHT : CLOSED, true);
    }

    private void drawRow(Canvas context, Row row, int x, int y) {
        if (row.network.id().equals(selected)) Widgets.draw(context, byType ? Widgets.WIDE_ROW_SELECTED : Widgets.ROW_SELECTED, x - 1, y - 1);
        else if (byType) Widgets.draw(context, row == hovered ? Widgets.WIDE_ROW_HOVER : Widgets.WIDE_ROW, x, y);
        else Widgets.draw(context, row == hovered ? Widgets.ROW_HOVER : Widgets.ROW, x, y);
        context.item(row.icon, x + 3, y + 3);
        Widgets.text(context, row.title, x + TITLE_X, y + 3, Widgets.TEXT);
        Widgets.text(context, row.subtitle, x + TITLE_X, y + 12, Widgets.MUTED);
        Widgets.textRight(context, row.stored, x + right, y + 12, Widgets.MUTED);
        if (!row.network.isPublic()) Widgets.draw(context, Widgets.LOCK, x + TITLE_X + row.titleWidth + 3, y + 4);
        if (byType) Widgets.swatch(context, row.network.color(), x + TITLE_X + row.titleWidth + (row.network.isPublic() ? 3 : 11), y + 3);
        if (row.linked) {
            Sprite chip = chip(row.network);
            int chipX = x + right - chip.width();
            Widgets.draw(context, chip, chipX, y + 1);
            context.drawString(Widgets.font(), chip == Widgets.CHIP_EXIT ? exitText : linkedText, chipX + 4, y + 2, Widgets.WHITE, true);
        } else {
            Widgets.textRight(context, row.right, x + right, y + 3, Widgets.MUTED);
        }
    }

    @Override
    public void drawTooltip(Canvas context, int mouseX, int mouseY) {
        if (hovered == null || hovered.network == null) return;
        NetworkEntry network = hovered.network;
        List<Component> lines = new ArrayList<>();
        if (hovered.peer != null) {
            NodeEntry node = hovered.peer.node();
            lines.add(Component.literal(NodesPage.title(node)));
            String world = NetworkText.world(node.dimension());
            lines.add(Component.literal(node.pos().map(pos -> world + ", " + NodesPage.position(pos)).orElse(world)).withStyle(ChatFormatting.GRAY));
            lines.add(EntityPortalScreen.text("footer.cost", EnergyTransferKind.energy(hovered.peer.cost())).copy().withStyle(ChatFormatting.GRAY));
            if (!hovered.peer.open()) lines.add(EntityPortalScreen.text("status.closed").copy().withStyle(ChatFormatting.RED));
            lines.add(EntityPortalScreen.text(hovered.peer.picked() ? "peer.picked" : "peer.pick").copy().withStyle(ChatFormatting.YELLOW));
            context.tooltip(Widgets.font(), lines, mouseX, mouseY);
            return;
        }
        lines.add(Component.literal(network.name()));
        lines.add((network.worlds() == 0 ? NetworkText.of("tooltip.owner", network.owner()) : NetworkText.of("tooltip.world", NetworkText.world(network), network.owner())).copy().withStyle(ChatFormatting.GRAY));
        if (portal) {
            lines.add(EntityPortalScreen.text(network.inputs() == 1 ? "tooltip.entrances.one" : "tooltip.entrances", network.inputs()).copy().withStyle(ChatFormatting.GRAY));
            String cost = cost(network);
            lines.add((cost.isEmpty() ? EntityPortalScreen.text("no_exit") : EntityPortalScreen.text("footer.cost", cost)).copy().withStyle(cost.isEmpty() ? ChatFormatting.RED : ChatFormatting.GRAY));
        } else {
            lines.add(NetworkText.of("tooltip.links", network.inputs(), network.outputs()).copy().withStyle(ChatFormatting.GRAY));
            lines.add(NetworkText.of("tooltip.rate", NetworkText.rate(network.type(), rates.getOrDefault(network.id(), 0f))).copy().withStyle(ChatFormatting.GRAY));
            if (batteries.containsKey(network.id())) lines.add(NetworkText.stored(batteries.get(network.id())));
        }
        for (Component prompt : prompts.apply(network)) lines.add(prompt.copy().withStyle(ChatFormatting.YELLOW));
        context.tooltip(Widgets.font(), lines, mouseX, mouseY);
    }

    private @Nullable Row rowAt(double mouseX, double mouseY) {
        if (mouseX < CONTENT_X || mouseX >= CONTENT_X + contentWidth || mouseY < TRACK_Y || mouseY >= height - 2) return null;
        double contentY = mouseY - CONTENT_Y + scroll.offset();
        for (Row row : rows) {
            if (contentY >= row.y && contentY < row.y + (row.network == null ? HEADER_STEP : row.peer != null ? PEER_STEP : ROW_STEP) - 1) return row;
        }
        return null;
    }

    @Override
    public boolean onMouseDown(double mouseX, double mouseY, int button) {
        if (button == InputConstants.MOUSE_BUTTON_RIGHT && onEdit != null) {
            Row row = rowAt(mouseX, mouseY);
            if (row == null || row.network == null) return false;
            UISounds.playButtonSound();
            onEdit.accept(row.network.id());
            return true;
        }
        if (button != InputConstants.MOUSE_BUTTON_LEFT) return false;
        if (mouseX >= width - 8) {
            scroll.grab(mouseY - TRACK_Y);
            return true;
        }
        Row row = rowAt(mouseX, mouseY);
        if (row == null) return false;
        UISounds.playButtonSound();
        if (row.network != null) {
            onSelect.accept(row.network.id());
            if (row.peer != null) onPick.accept(row.peer.node().id());
        } else if (search.isEmpty()) {
            if (!collapsed.remove(row.group)) collapsed.add(row.group);
            rebuild();
        }
        return true;
    }

    @Override
    public boolean onMouseDrag(double mouseX, double mouseY, double deltaX, double deltaY, int button) {
        return scroll.drag(mouseY - TRACK_Y);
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
    public boolean canFocus() {
        return true;
    }

    private record Row(int y, @Nullable NetworkEntry network, Enum<?> group, String title, int titleWidth, String right, String subtitle, String stored, ItemStack icon, boolean linked, @Nullable PortalPeer peer) {
    }
}
