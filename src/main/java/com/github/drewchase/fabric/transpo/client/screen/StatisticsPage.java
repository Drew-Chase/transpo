package com.github.drewchase.fabric.transpo.client.screen;

import com.github.drewchase.fabric.transpo.bus.EnergyTransferKind;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.NetworkEntry;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.NetworkRate;
import com.github.drewchase.fabric.transpo.network.NodePackets;
import com.github.drewchase.fabric.transpo.network.NodePackets.NodeGraph;
import com.github.drewchase.fabric.transpo.network.NodePackets.Watch;
import io.wispforest.owo.ui.core.OwoUIDrawContext;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Optional;

/** One large graph for a whole network. */
@Environment(EnvType.CLIENT)
final class StatisticsPage extends NetworkPage {
    private static final int SWITCH_STEP = 42;
    private static final int STATS_HEIGHT = 30;

    private final GraphComponent graph;
    private final Segments source;
    private @Nullable NodeGraph shown;
    private boolean stored;
    private boolean hasBatteries;

    StatisticsPage(NetworkScreen<?> screen, int width, int height) {
        super(screen, width, height);
        graph = new GraphComponent(LEFT, TOP, width - 2 * LEFT, height - TOP - STATS_HEIGHT);
        child(graph);
        source = new Segments(rangeX() - 2 * SWITCH_STEP - 6, 5, SWITCH_STEP, List.of(NetworkText.of("graph.moved"), NetworkText.of("graph.stored")), index -> {
            stored = index == 1;
            screen.watch();
        });
    }

    void network(@Nullable NetworkEntry network, @Nullable NetworkRate battery) {
        if (network == null || this.network == null || !network.id().equals(this.network.id())) {
            shown = null;
            graph.show(null, network == null ? screen.defaultType() : network.type());
        }
        this.network = network;
        hasBatteries = battery != null;
        if (hasBatteries && !source.hasParent()) child(source);
        else if (!hasBatteries && source.hasParent()) removeChild(source);
    }

    void show(NodeGraph packet) {
        if (network == null || !packet.network().equals(network.id()) || packet.node() != NodePackets.WHOLE_NETWORK) return;
        shown = packet;
        graph.show(packet, network.type());
    }

    @Override
    @Nullable Watch watch() {
        return network == null ? null : new Watch(Optional.of(network.id()), false, NodePackets.WHOLE_NETWORK, stored && hasBatteries, range);
    }

    @Override
    protected int titleWidth() {
        return (hasBatteries ? rangeX() - 2 * SWITCH_STEP - 6 : rangeX()) - LEFT - 18;
    }

    @Override
    protected void drawPage(OwoUIDrawContext context, NetworkEntry network, int mouseX, int mouseY) {
        if (shown == null) return;
        String[] keys = {"stat.average", "stat.peak", shown.stored() ? "stat.stored" : "stat.total"};
        long last = shown.stored() && !shown.values().isEmpty() ? shown.values().get(shown.values().size() - 1).longValue() : 0;
        String[] values = {
                GraphComponent.value(shown, network.type(), shown.average()),
                GraphComponent.value(shown, network.type(), shown.peak()),
                shown.stored() ? EnergyTransferKind.energy(last) : NetworkText.amount(network.type(), shown.total())
        };
        int column = (panelWidth - 2 * LEFT) / keys.length;
        for (int i = 0; i < keys.length; i++) {
            Widgets.text(context, NetworkText.of(keys[i]), x + LEFT + i * column, y + panelHeight - 27, Widgets.MUTED);
            Widgets.text(context, values[i], x + LEFT + i * column, y + panelHeight - 17, Widgets.TEXT);
        }
    }
}
