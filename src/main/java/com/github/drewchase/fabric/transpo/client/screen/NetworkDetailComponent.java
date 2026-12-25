package com.github.drewchase.fabric.transpo.client.screen;

import com.github.drewchase.fabric.transpo.bus.EnergyTransferKind;
import com.github.drewchase.fabric.transpo.client.ui.BaseComponent;
import com.github.drewchase.fabric.transpo.client.ui.Canvas;
import com.github.drewchase.fabric.transpo.client.ui.Positioning;
import com.github.drewchase.fabric.transpo.client.ui.Sizing;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.NetworkEntry;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.NetworkRate;
import com.github.drewchase.fabric.transpo.network.PortalPackets.Destination;
import com.github.drewchase.fabric.transpo.network.PortalPackets.PortalPeer;
import com.github.drewchase.fabric.transpo.platform.ClientOnly;
import com.github.drewchase.fabric.transpo.transfer.ControllerMode;
import com.github.drewchase.fabric.transpo.transfer.TransferType;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.List;

@ClientOnly
public final class NetworkDetailComponent extends BaseComponent {
    private static final int LEFT = 205;
    private static final int RIGHT = 312;
    private static final int WIDTH = RIGHT - LEFT;
    private static final int STATS_Y = 112;
    private static final int STAT_STEP = 11;
    private static final int ENERGY_STAT_STEP = 9;
    private static final int BAR_Y = 158;
    private static final int BAR_HEIGHT = 5;

    private List<FormattedCharSequence> noSelection = Widgets.font().split(NetworkText.of("no_selection"), 80);
    private boolean unaffordable;
    private final String[] labels = {text("stat.world"), text("stat.inputs"), text("stat.outputs"), text("stat.rate")};
    private final String[] values = new String[labels.length];
    private final String storedLabel = text("stat.stored");

    private @Nullable NetworkEntry network;
    private ItemStack icon = ItemStack.EMPTY;
    private String status = "";
    private String access = "";
    private String name = "";
    private String owner = "";
    private String footer = "";
    private String lastTransfer = "";
    private @Nullable NetworkRate battery;
    private String stored = "";
    private int statusColor;
    private int footerColor;

    public NetworkDetailComponent noSelection(Component text) {
        noSelection = Widgets.font().split(text, 80);
        return this;
    }

    public NetworkDetailComponent(int x, int y) {
        positioning(Positioning.absolute(x, y));
        sizing(Sizing.fixed(320), Sizing.fixed(208));
    }

    /** {@code linked} is null where nothing can be linked. */
    public void show(@Nullable NetworkEntry network, @Nullable Boolean linked, float rate, ControllerMode mode, @Nullable NetworkRate battery) {
        this.network = network;
        this.battery = battery;
        if (battery == null) {
            stored = text("stored.none");
        } else {
            stored = EnergyTransferKind.energy(battery.stored()).replace(" E", "") + " / " + EnergyTransferKind.energy(battery.capacity()).replace(" E", "");
            if (Widgets.font().width(stored) > WIDTH - Widgets.font().width(storedLabel) - 4) stored = EnergyTransferKind.energy(battery.stored());
        }
        if (network == null) return;
        icon = NetworkText.icon(network);
        status = linked == null ? NetworkText.name(network.type()).getString() : text(linked ? "linked" : "not_linked");
        statusColor = linked != null && linked ? mode.color() : linked == null ? Widgets.TEXT : Widgets.MUTED;
        access = text(network.isPublic() ? "public" : "private");
        name = Widgets.fit(network.name(), WIDTH);
        owner = Widgets.fit(NetworkText.of("owner", network.owner()).getString(), WIDTH);
        values[0] = Widgets.fit(NetworkText.world(network), WIDTH - Widgets.font().width(labels[0]) - 4);
        values[1] = Integer.toString(network.inputs());
        values[2] = Integer.toString(network.outputs());
        values[3] = NetworkText.rate(network.type(), rate);
    }

    /** Replaces what {@link #show} said about inputs, outputs and rate with what counts for a portal. */
    public void destination(NetworkEntry network, @Nullable Destination destination, boolean exit, long energy) {
        int cost = destination == null ? -1 : destination.cost();
        unaffordable = cost > energy;
        if (exit) status = EntityPortalScreen.text("exit").getString();
        String[] names = {"exit", "entrances", "cost"};
        for (int i = 0; i < names.length; i++) labels[i + 1] = EntityPortalScreen.text(names[i]).getString();
        values[1] = network.outputs() == 0 ? EntityPortalScreen.text("none").getString() : destination == null || destination.exit().isEmpty() ? NetworkText.of("node.hidden").getString() : destination.exit().get().toShortString();
        values[2] = Integer.toString(network.inputs());
        values[3] = cost < 0 ? "-" : EnergyTransferKind.energy(cost);
    }

    /** After {@link #destination}, for a portal that leads to a picked one. */
    public void picked(@Nullable PortalPeer peer, int portals, long energy) {
        unaffordable = peer != null && peer.cost() > energy;
        labels[1] = EntityPortalScreen.text("leads_to").getString();
        labels[2] = EntityPortalScreen.text("portals").getString();
        values[0] = peer == null ? "-" : Widgets.fit(NetworkText.world(peer.node().dimension()), WIDTH - Widgets.font().width(labels[0]) - 4);
        values[1] = peer == null ? EntityPortalScreen.text("none").getString() : Widgets.fit(NodesPage.title(peer.node()), WIDTH - Widgets.font().width(labels[1]) - 4);
        values[2] = Integer.toString(portals);
        values[3] = peer == null ? "-" : EnergyTransferKind.energy(peer.cost());
    }

    public void footer(Component footer, int color, int secondsSinceTransfer) {
        footer(footer, color, secondsSinceTransfer < 0 ? Component.empty() : Component.literal(NetworkText.lastTransfer(secondsSinceTransfer)));
    }

    public void footer(Component footer, int color, Component right) {
        footerColor = color;
        lastTransfer = right.getString();
        this.footer = Widgets.fit(footer.getString(), RIGHT - 8 - Widgets.font().width(lastTransfer) - 6);
    }

    @Override
    public void draw(Canvas context, int mouseX, int mouseY) {
        Widgets.text(context, footer, x + 8, y + 195, footerColor);
        Widgets.textRight(context, lastTransfer, x + RIGHT, y + 195, Widgets.MUTED);
        if (network == null) drawNoSelection(context);
        else drawNetwork(context, network);
    }

    private void drawNoSelection(Canvas context) {
        Font font = Widgets.font();
        for (int i = 0; i < noSelection.size(); i++) {
            FormattedCharSequence line = noSelection.get(i);
            context.drawString(font, line, x + 258 - font.width(line) / 2, y + 96 + 10 * i, Widgets.MUTED, false);
        }
    }

    private void drawNetwork(Canvas context, NetworkEntry network) {
        Widgets.draw(context, Widgets.DETAIL_SLOT, x + LEFT, y + 44);
        context.item(icon, x + LEFT + 2, y + 46, 2);

        Widgets.text(context, status, x + 246, y + 48, statusColor);
        if (!network.isPublic()) Widgets.draw(context, Widgets.LOCK_DETAIL, x + 246, y + 59);
        Widgets.text(context, access, x + (network.isPublic() ? 246 : 253), y + 59, Widgets.MUTED);
        Widgets.text(context, name, x + LEFT, y + 85, Widgets.TEXT);
        Widgets.text(context, owner, x + LEFT, y + 95, Widgets.MUTED);
        Widgets.draw(context, Widgets.DETAIL_DIVIDER, x + LEFT, y + 107);
        boolean energy = network.type() == TransferType.ENERGY;
        for (int i = 0; i < labels.length; i++) {
            int rowY = y + STATS_Y + i * (energy ? ENERGY_STAT_STEP : STAT_STEP);
            Widgets.text(context, labels[i], x + LEFT, rowY, Widgets.MUTED);
            Widgets.textRight(context, values[i], x + RIGHT, rowY, unaffordable && i == values.length - 1 ? Widgets.ERROR : Widgets.TEXT);
        }
        if (!energy) return;
        int rowY = y + STATS_Y + labels.length * ENERGY_STAT_STEP;
        Widgets.text(context, storedLabel, x + LEFT, rowY, Widgets.MUTED);
        Widgets.textRight(context, stored, x + RIGHT, rowY, battery == null ? Widgets.MUTED : Widgets.TEXT);
        if (battery != null) Widgets.energyBar(context, x + LEFT, y + BAR_Y, WIDTH, BAR_HEIGHT, battery.stored(), battery.capacity());
    }

    private static String text(String key) {
        return NetworkText.of(key).getString();
    }
}
