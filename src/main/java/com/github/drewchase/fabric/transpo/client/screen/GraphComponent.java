package com.github.drewchase.fabric.transpo.client.screen;

import com.github.drewchase.fabric.transpo.bus.EnergyTransferKind;
import com.github.drewchase.fabric.transpo.bus.TransferKind;
import com.github.drewchase.fabric.transpo.client.ui.BaseComponent;
import com.github.drewchase.fabric.transpo.client.ui.Canvas;
import com.github.drewchase.fabric.transpo.client.ui.Positioning;
import com.github.drewchase.fabric.transpo.client.ui.Sizing;
import com.github.drewchase.fabric.transpo.network.NodePackets.Measure;
import com.github.drewchase.fabric.transpo.network.NodePackets.NodeGraph;
import com.github.drewchase.fabric.transpo.persistence.TransferHistory.Range;
import com.github.drewchase.fabric.transpo.persistence.TransferHistory;
import com.github.drewchase.fabric.transpo.platform.ClientOnly;
import com.github.drewchase.fabric.transpo.transfer.TransferType;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;

/** An amount over time. The newest point is on the right, and a graph younger than its range starts further right. */
@ClientOnly
final class GraphComponent extends BaseComponent {
    private static final int BACKGROUND = 0xFF1E1E22;
    private static final int GRID = 0xFF303036;
    private static final int AXIS_HEIGHT = 10;

    private @Nullable NodeGraph graph;
    private TransferType type = TransferType.ITEM;
    private long capacity;

    GraphComponent(int x, int y, int width, int height) {
        positioning(Positioning.absolute(x, y));
        sizing(Sizing.fixed(width), Sizing.fixed(height));
    }

    void show(@Nullable NodeGraph graph, TransferType type) {
        this.graph = graph;
        this.type = type;
    }

    /** What the network can store now, which is the top of the graph of what it stored. */
    void capacity(long capacity) {
        this.capacity = capacity;
    }

    private double top() {
        // It may have held more before batteries were taken away.
        if (graph.measure() == Measure.STORED && capacity > 0) return Math.max(capacity, graph.peak());
        // In whole buckets, which are many droplets each.
        long unit = type == TransferType.FLUID ? TransferKind.unit(type) : 1;
        return Math.max(type == TransferType.FLUID ? 0 : 1, scale((double) graph.peak() / unit)) * unit;
    }

    static String average(NodeGraph graph, TransferType type) {
        return graph.measure() == Measure.STORED ? EnergyTransferKind.energy((long) graph.average()) : NetworkText.rate(type, graph.average());
    }

    private static int color(TransferType type) {
        return switch (type) {
            case ITEM -> 0x4FD1C5;
            case FLUID -> 0x5B8CFF;
            case ENERGY -> 0xFF5A40;
            case ENTITY -> 0xB060E0;
        };
    }

    /** The next 1, 2, 2.5 or 5 followed by zeros, so the scale stays still while values change a little. */
    private static double scale(double peak) {
        if (peak <= 0) return 1;
        double power = Math.pow(10, Math.floor(Math.log10(peak)));
        double digits = peak / power;
        return power * (digits <= 1 ? 1 : digits <= 2 ? 2 : digits <= 2.5 ? 2.5 : digits <= 5 ? 5 : 10);
    }

    @Override
    public void draw(Canvas context, int mouseX, int mouseY) {
        int bottom = y + height - AXIS_HEIGHT;
        Widgets.inset(context, x, y, width, height - AXIS_HEIGHT, BACKGROUND);
        for (int i = 1; i < 4; i++) context.fill(x + 1, y + (bottom - y) * i / 4, x + width - 1, y + (bottom - y) * i / 4 + 1, GRID);
        Font font = Widgets.font();
        Range range = graph == null ? Range.LIVE : graph.range();
        Widgets.text(context, NetworkText.of("graph.start." + range.name().toLowerCase(Locale.ROOT)), x, bottom + 2, Widgets.MUTED);
        Widgets.textRight(context, NetworkText.of("graph.now").getString(), x + width, bottom + 2, Widgets.MUTED);
        List<Float> values = graph == null ? List.of() : graph.values();
        if (values.isEmpty() || graph.peak() <= 0) {
            Component empty = NetworkText.of(graph == null ? "graph.loading" : graph.measure() == Measure.STORED ? "graph.empty.stored" : "graph.empty");
            context.drawString(font, empty, x + (width - font.width(empty)) / 2, y + (bottom - y) / 2 - 4, 0x8A8A94, false);
            return;
        }
        double top = top();
        int inner = width - 2;
        int tall = bottom - y - 3;
        int color = color(type);
        int hovered = hovered(mouseX - x, mouseY - y);
        int previous = -1;
        for (int column = 0; column < inner; column++) {
            int point = point(column);
            if (point < 0) continue;
            int level = bottom - 2 - (int) Math.round(values.get(point) / top * (tall - 1));
            context.fill(x + 1 + column, level + 1, x + 2 + column, bottom - 1, (point == hovered ? 0x90000000 : 0x50000000) | color);
            // The line also covers the step from the point before.
            int from = previous < 0 ? level : Math.min(previous, level);
            int to = previous < 0 ? level : Math.max(previous, level);
            context.fill(x + 1 + column, from, x + 2 + column, to + 1, 0xFF000000 | (point == hovered ? 0xFFFFFF : color));
            previous = level;
        }
        context.drawString(font, NetworkText.amount(type, (long) top), x + 3, y + 3, 0xB8B8C0, true);
    }

    /** The point drawn at this column, or -1 before the graph began. */
    private int point(int column) {
        int missing = TransferHistory.POINTS - graph.values().size();
        return Math.max(-1, column * TransferHistory.POINTS / (width - 2) - missing);
    }

    private int hovered(int mouseX, int mouseY) {
        if (graph == null || graph.values().isEmpty() || mouseX < 1 || mouseX >= width - 1 || mouseY < 0 || mouseY >= height - AXIS_HEIGHT) return -1;
        return point(mouseX - 1);
    }

    @Override
    public void drawTooltip(Canvas context, int mouseX, int mouseY) {
        int point = hovered(mouseX - x, mouseY - y);
        if (point < 0 || graph.peak() <= 0) return;
        int seconds = (graph.values().size() - 1 - point) * graph.range().step() / 20;
        Component time = seconds == 0 ? NetworkText.of("graph.now") : NetworkText.of("ago", span(seconds));
        context.tooltip(Widgets.font(), List.of(Component.literal(NetworkText.amount(type, graph.values().get(point).longValue())), time.copy().withStyle(ChatFormatting.GRAY)), mouseX, mouseY);
    }

    private static String span(int seconds) {
        if (seconds < 60) return seconds + "s";
        if (seconds < 3600) return seconds % 60 == 0 ? seconds / 60 + "m" : seconds / 60 + "m " + seconds % 60 + "s";
        return seconds / 60 % 60 == 0 ? seconds / 3600 + "h" : seconds / 3600 + "h " + seconds / 60 % 60 + "m";
    }
}
