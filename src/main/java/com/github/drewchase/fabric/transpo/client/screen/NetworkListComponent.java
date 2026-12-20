package com.github.drewchase.fabric.transpo.client.screen;

import com.github.drewchase.fabric.transpo.network.ControllerPackets.NetworkEntry;
import com.github.drewchase.fabric.transpo.transfer.ControllerMode;
import io.wispforest.owo.ui.base.BaseComponent;
import io.wispforest.owo.ui.core.OwoUIDrawContext;
import io.wispforest.owo.ui.core.Positioning;
import io.wispforest.owo.ui.core.Sizing;
import io.wispforest.owo.ui.util.ScissorStack;
import io.wispforest.owo.ui.util.UISounds;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

@Environment(EnvType.CLIENT)
public final class NetworkListComponent extends BaseComponent {
    private static final int CONTENT_X = 3;
    private static final int CONTENT_Y = 3;
    private static final int CONTENT_WIDTH = 170;
    private static final int CONTENT_HEIGHT = 112;
    private static final int TRACK_X = 176;
    private static final int TRACK_Y = 2;
    private static final int TRACK_WIDTH = 6;
    private static final int TRACK_HEIGHT = 114;
    private static final int HEADER_STEP = 13;
    private static final int ROW_STEP = 23;
    private static final int SCROLL_STEP = 12;
    private static final int TITLE_X = 22;
    private static final int RIGHT = 166;

    private final Consumer<UUID> onSelect;
    private final ScrollBar scroll = new ScrollBar(Widgets.SCROLL_THUMB, Widgets.SCROLL_THUMB_FULL, TRACK_HEIGHT, CONTENT_HEIGHT);
    private final EnumSet<DyeColor> collapsed = EnumSet.noneOf(DyeColor.class);
    private final List<Row> rows = new ArrayList<>();
    private final Component linkedText = NetworkText.of("linked");
    private final Component noMatches = NetworkText.of("no_matches");

    private List<NetworkEntry> networks = List.of();
    private Map<UUID, Float> rates = Map.of();
    private @Nullable UUID linked;
    private @Nullable UUID selected;
    private ControllerMode mode = ControllerMode.INPUT;
    private String search = "";
    private @Nullable Row hovered;

    public NetworkListComponent(Consumer<UUID> onSelect) {
        this.onSelect = onSelect;
        positioning(Positioning.absolute(8, 66));
        sizing(Sizing.fixed(184), Sizing.fixed(118));
    }

    public void networks(List<NetworkEntry> networks, @Nullable UUID linked) {
        this.networks = new ArrayList<>(networks);
        this.networks.sort(Comparator.comparing(NetworkEntry::color).thenComparing(NetworkEntry::name, String.CASE_INSENSITIVE_ORDER).thenComparing(NetworkEntry::id));
        this.linked = linked;
        rebuild();
    }

    public void rates(Map<UUID, Float> rates) {
        this.rates = rates;
        rebuild();
    }

    public void search(String search) {
        this.search = search.strip().toLowerCase(Locale.ROOT);
        rebuild();
    }

    public void mode(ControllerMode mode) {
        this.mode = mode;
    }

    public void select(@Nullable UUID network) {
        selected = network;
    }

    public void reveal(NetworkEntry network) {
        if (collapsed.remove(network.color())) rebuild();
        for (Row row : rows) {
            if (row.network == network) scroll.reveal(row.y, ROW_STEP);
        }
    }

    private void rebuild() {
        Map<DyeColor, List<NetworkEntry>> groups = new EnumMap<>(DyeColor.class);
        for (NetworkEntry network : networks) {
            if (search.isEmpty() || network.name().toLowerCase(Locale.ROOT).contains(search)) {
                groups.computeIfAbsent(network.color(), color -> new ArrayList<>()).add(network);
            }
        }
        rows.clear();
        hovered = null;
        int y = 0;
        for (Map.Entry<DyeColor, List<NetworkEntry>> group : groups.entrySet()) {
            rows.add(header(y, group.getKey(), group.getValue()));
            y += HEADER_STEP;
            if (!isOpen(group.getKey())) continue;
            for (NetworkEntry network : group.getValue()) {
                rows.add(row(y, network));
                y += ROW_STEP;
            }
        }
        scroll.content(y - 1);
    }

    private boolean isOpen(DyeColor color) {
        return !search.isEmpty() || !collapsed.contains(color);
    }

    private Row header(int y, DyeColor color, List<NetworkEntry> group) {
        boolean holdsLinked = !isOpen(color) && group.stream().anyMatch(network -> network.id().equals(linked));
        String title = Component.translatable("color.minecraft." + color.getName()).getString();
        return new Row(y, null, color, title, Widgets.font().width(title), Integer.toString(group.size()), "", ItemStack.EMPTY, holdsLinked);
    }

    private Row row(int y, NetworkEntry network) {
        Font font = Widgets.font();
        boolean isLinked = network.id().equals(linked);
        String right = isLinked ? "" : NetworkText.rate(rates.getOrDefault(network.id(), 0f));
        int rightWidth = isLinked ? Widgets.chip(mode).width() : font.width(right);
        int titleWidth = RIGHT - 4 - TITLE_X - rightWidth - (network.isPublic() ? 0 : 8);
        String title = Widgets.fit(network.name(), titleWidth);
        String subtitle = network.worlds() == 0 ? NetworkText.of("row.unused").getString() : NetworkText.of("row.subtitle", NetworkText.world(network), network.inputs(), network.outputs()).getString();
        return new Row(y, network, network.color(), title, font.width(title), right, Widgets.fit(subtitle, RIGHT - TITLE_X), NetworkText.icon(network), isLinked);
    }

    @Override
    public void draw(OwoUIDrawContext context, int mouseX, int mouseY, float partialTicks, float delta) {
        hovered = rowAt(mouseX - x, mouseY - y);
        if (rows.isEmpty()) {
            context.drawCenteredString(Widgets.font(), noMatches, x + 92, y + 50, Widgets.LIGHT);
        }
        int left = x + CONTENT_X;
        int top = y + CONTENT_Y - scroll.offset();
        ScissorStack.push(left - 1, y + TRACK_Y, CONTENT_WIDTH + 2, TRACK_HEIGHT, context.pose());
        for (Row row : rows) {
            if (row.y + ROW_STEP < scroll.offset()) continue;
            if (row.y > scroll.offset() + CONTENT_HEIGHT) break;
            if (row.network == null) drawHeader(context, row, left, top + row.y);
            else drawRow(context, row, left, top + row.y);
        }
        ScissorStack.pop();
        context.fill(x + TRACK_X, y + TRACK_Y, x + TRACK_X + TRACK_WIDTH, y + TRACK_Y + TRACK_HEIGHT, Widgets.TRACK);
        scroll.draw(context, x + TRACK_X, y + TRACK_Y);
    }

    private void drawHeader(OwoUIDrawContext context, Row row, int x, int y) {
        Font font = Widgets.font();
        if (isOpen(row.color)) Widgets.draw(context, Widgets.CHEVRON_OPEN, x + 2, y + 4);
        else Widgets.draw(context, Widgets.CHEVRON_CLOSED, x + 3, y + 3);
        Widgets.swatch(context, row.color, x + 10, y + 2);
        context.drawString(font, row.title, x + TITLE_X, y + 2, Widgets.WHITE, true);
        context.drawString(font, row.right, x + RIGHT - font.width(row.right), y + 2, Widgets.LIGHT, true);
        if (row.linked) Widgets.draw(context, Widgets.dot(mode), x + TITLE_X + row.titleWidth + 4, y + 4);
    }

    private void drawRow(OwoUIDrawContext context, Row row, int x, int y) {
        if (row.network.id().equals(selected)) Widgets.draw(context, Widgets.ROW_SELECTED, x - 1, y - 1);
        else Widgets.draw(context, row == hovered ? Widgets.ROW_HOVER : Widgets.ROW, x, y);
        context.renderFakeItem(row.icon, x + 3, y + 3);
        Widgets.text(context, row.title, x + TITLE_X, y + 3, Widgets.TEXT);
        Widgets.text(context, row.subtitle, x + TITLE_X, y + 12, Widgets.MUTED);
        if (!row.network.isPublic()) Widgets.draw(context, Widgets.LOCK, x + TITLE_X + row.titleWidth + 3, y + 4);
        if (row.linked) {
            int chipX = x + RIGHT - Widgets.chip(mode).width();
            Widgets.draw(context, Widgets.chip(mode), chipX, y + 3);
            context.drawString(Widgets.font(), linkedText, chipX + 4, y + 4, Widgets.WHITE, true);
        } else {
            Widgets.textRight(context, row.right, x + RIGHT, y + 3, Widgets.MUTED);
        }
    }

    @Override
    public void drawTooltip(OwoUIDrawContext context, int mouseX, int mouseY, float partialTicks, float delta) {
        if (hovered == null || hovered.network == null) return;
        NetworkEntry network = hovered.network;
        List<Component> lines = new ArrayList<>();
        lines.add(Component.literal(network.name()));
        lines.add((network.worlds() == 0 ? NetworkText.of("tooltip.owner", network.owner()) : NetworkText.of("tooltip.world", NetworkText.world(network), network.owner())).copy().withStyle(ChatFormatting.GRAY));
        lines.add(NetworkText.of("tooltip.links", network.inputs(), network.outputs()).copy().withStyle(ChatFormatting.GRAY));
        lines.add(NetworkText.of("tooltip.rate", NetworkText.rate(rates.getOrDefault(network.id(), 0f))).copy().withStyle(ChatFormatting.GRAY));
        lines.add(NetworkText.of("tooltip.prompt").copy().withStyle(ChatFormatting.YELLOW));
        context.renderComponentTooltip(Widgets.font(), lines, mouseX, mouseY);
    }

    private @Nullable Row rowAt(double mouseX, double mouseY) {
        if (mouseX < CONTENT_X || mouseX >= CONTENT_X + CONTENT_WIDTH || mouseY < TRACK_Y || mouseY >= TRACK_Y + TRACK_HEIGHT) return null;
        double contentY = mouseY - CONTENT_Y + scroll.offset();
        for (Row row : rows) {
            if (contentY >= row.y && contentY < row.y + (row.network == null ? HEADER_STEP : ROW_STEP) - 1) return row;
        }
        return null;
    }

    @Override
    public boolean onMouseDown(double mouseX, double mouseY, int button) {
        if (button != 0) return false;
        if (mouseX >= TRACK_X) {
            scroll.grab(mouseY - TRACK_Y);
            return true;
        }
        Row row = rowAt(mouseX, mouseY);
        if (row == null) return false;
        UISounds.playButtonSound();
        if (row.network != null) {
            onSelect.accept(row.network.id());
        } else if (search.isEmpty()) {
            if (!collapsed.remove(row.color)) collapsed.add(row.color);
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
    public boolean canFocus(FocusSource source) {
        return source == FocusSource.MOUSE_CLICK;
    }

    private record Row(int y, @Nullable NetworkEntry network, DyeColor color, String title, int titleWidth, String right, String subtitle, ItemStack icon, boolean linked) {
    }
}
