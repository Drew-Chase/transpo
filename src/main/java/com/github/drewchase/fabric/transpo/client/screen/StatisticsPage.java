package com.github.drewchase.fabric.transpo.client.screen;

import com.github.drewchase.fabric.transpo.bus.EnergyTransferKind;
import com.github.drewchase.fabric.transpo.client.ui.Canvas;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.NetworkEntry;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.NetworkRate;
import com.github.drewchase.fabric.transpo.network.NodePackets.Measure;
import com.github.drewchase.fabric.transpo.network.NodePackets.NodeGraph;
import com.github.drewchase.fabric.transpo.network.NodePackets.Watch;
import com.github.drewchase.fabric.transpo.network.NodePackets;
import com.github.drewchase.fabric.transpo.platform.ClientOnly;
import com.github.drewchase.fabric.transpo.transfer.TransferType;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** One large graph for a whole network. */
@ClientOnly
final class StatisticsPage extends NetworkPage {
    private static final int SWITCH_STEP = 38;
    /** In the order of the switch. */
    private static final List<Measure> MEASURES = List.of(Measure.INPUT, Measure.OUTPUT, Measure.STORED);
    private static final int STATS_HEIGHT = 30;

    private final GraphComponent graph;
    private final Segments source;
    private @Nullable NodeGraph shown;
    /** How many of the measures there are. Only energy can stay in a network, so for all else the input is the output. */
    private int offered;

    StatisticsPage(NetworkScreen<?> screen, int width, int height) {
        super(screen, width, height);
        graph = new GraphComponent(LEFT, TOP, width - 2 * LEFT, height - TOP - STATS_HEIGHT);
        child(graph);
        source = new Segments(0, 5, SWITCH_STEP, List.of(), index -> screen.watch());
    }

    void network(@Nullable NetworkEntry network, @Nullable NetworkRate battery) {
        if (network == null || this.network == null || !network.id().equals(this.network.id())) {
            shown = null;
            graph.show(null, network == null ? screen.defaultType() : network.type());
        }
        this.network = network;
        graph.capacity(battery == null ? 0 : battery.capacity());
        int measures = network == null || network.type() != TransferType.ENERGY ? 0 : battery == null ? 2 : 3;
        if (measures != offered) source.options(switchX(measures), MEASURES.subList(0, measures).stream().map(measure -> NetworkText.of("graph." + measure.name().toLowerCase(Locale.ROOT))).toList());
        offered = measures;
        toggle(source, measures > 0);
    }

    private int switchX(int measures) {
        return measures == 0 ? rangeX() : rangeX() - measures * SWITCH_STEP - 6;
    }

    void show(NodeGraph packet) {
        if (network == null || !packet.network().equals(network.id()) || packet.node() != NodePackets.WHOLE_NETWORK) return;
        shown = packet;
        graph.show(packet, network.type());
    }

    @Override
    @Nullable Watch watch() {
        return network == null ? null : new Watch(Optional.of(network.id()), false, NodePackets.WHOLE_NETWORK, offered == 0 ? Measure.OUTPUT : MEASURES.get(source.selected()), range);
    }

    @Override
    protected int titleWidth() {
        return switchX(offered) - LEFT - 18;
    }

    @Override
    protected void drawPage(Canvas context, NetworkEntry network, int mouseX, int mouseY) {
        if (shown == null) return;
        boolean stored = shown.measure() == Measure.STORED;
        String[] keys = {"stat.average", stored ? "stat.peak" : "stat.highest", stored ? "stat.stored" : "stat.total"};
        long last = stored && !shown.values().isEmpty() ? shown.values().get(shown.values().size() - 1).longValue() : 0;
        String[] values = {
                GraphComponent.average(shown, network.type()),
                NetworkText.amount(network.type(), (long) shown.peak()),
                stored ? EnergyTransferKind.energy(last) : NetworkText.amount(network.type(), shown.total())
        };
        int column = (panelWidth - 2 * LEFT) / keys.length;
        for (int i = 0; i < keys.length; i++) {
            Widgets.text(context, NetworkText.of(keys[i]), x + LEFT + i * column, y + panelHeight - 27, Widgets.MUTED);
            Widgets.text(context, values[i], x + LEFT + i * column, y + panelHeight - 17, Widgets.TEXT);
        }
    }
}
