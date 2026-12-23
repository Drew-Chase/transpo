package com.github.drewchase.fabric.transpo.client.screen;

import com.github.drewchase.fabric.transpo.bus.EnergyTransferKind;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.NetworkEntry;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.NetworkRate;
import com.github.drewchase.fabric.transpo.transfer.ControllerMode;
import com.mojang.blaze3d.vertex.PoseStack;
import io.wispforest.owo.ui.base.BaseComponent;
import io.wispforest.owo.ui.core.OwoUIDrawContext;
import io.wispforest.owo.ui.core.Positioning;
import io.wispforest.owo.ui.core.Sizing;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.List;

@Environment(EnvType.CLIENT)
public final class NetworkDetailComponent extends BaseComponent {
    private static final int LEFT = 205;
    private static final int RIGHT = 312;
    private static final int WIDTH = RIGHT - LEFT;
    private static final int STATS_Y = 112;
    private static final int STAT_STEP = 11;
    private static final int BATTERY_STAT_STEP = 9;
    private static final int BAR_Y = 149;
    private static final int BAR_HEIGHT = 12;

    private final List<FormattedCharSequence> noSelection = Widgets.font().split(NetworkText.of("no_selection"), 80);
    private final String[] labels = {text("stat.world"), text("stat.inputs"), text("stat.outputs"), text("stat.rate")};
    private final String[] values = new String[labels.length];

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

    public NetworkDetailComponent() {
        positioning(Positioning.absolute(0, 0));
        sizing(Sizing.fixed(320), Sizing.fixed(208));
    }

    public void show(@Nullable NetworkEntry network, boolean linked, float rate, ControllerMode mode, @Nullable NetworkRate battery) {
        this.network = network;
        this.battery = battery;
        if (battery != null) stored = EnergyTransferKind.energy(battery.stored()).replace(" E", "") + " / " + EnergyTransferKind.energy(battery.capacity());
        if (network == null) return;
        icon = NetworkText.icon(network);
        status = text(linked ? "linked" : "not_linked");
        statusColor = linked ? mode.color() : Widgets.MUTED;
        access = text(network.isPublic() ? "public" : "private");
        name = Widgets.fit(network.name(), WIDTH);
        owner = Widgets.fit(NetworkText.of("owner", network.owner()).getString(), WIDTH);
        values[0] = Widgets.fit(NetworkText.world(network), WIDTH - Widgets.font().width(labels[0]) - 4);
        values[1] = Integer.toString(network.inputs());
        values[2] = Integer.toString(network.outputs());
        values[3] = NetworkText.rate(rate);
    }

    public void footer(Component footer, int color, int secondsSinceTransfer) {
        footerColor = color;
        lastTransfer = secondsSinceTransfer < 0 ? "" : NetworkText.lastTransfer(secondsSinceTransfer);
        this.footer = Widgets.fit(footer.getString(), RIGHT - 8 - Widgets.font().width(lastTransfer) - 6);
    }

    @Override
    public void draw(OwoUIDrawContext context, int mouseX, int mouseY, float partialTicks, float delta) {
        Widgets.text(context, footer, x + 8, y + 195, footerColor);
        Widgets.textRight(context, lastTransfer, x + RIGHT, y + 195, Widgets.MUTED);
        if (network == null) drawNoSelection(context);
        else drawNetwork(context, network);
    }

    private void drawNoSelection(OwoUIDrawContext context) {
        Font font = Widgets.font();
        for (int i = 0; i < noSelection.size(); i++) {
            FormattedCharSequence line = noSelection.get(i);
            context.drawString(font, line, x + 258 - font.width(line) / 2, y + 96 + 10 * i, Widgets.MUTED, false);
        }
    }

    private void drawNetwork(OwoUIDrawContext context, NetworkEntry network) {
        Widgets.draw(context, Widgets.DETAIL_SLOT, x + LEFT, y + 44);
        PoseStack pose = context.pose();
        pose.pushPose();
        pose.translate(x + LEFT + 2, y + 46, 0);
        pose.scale(2, 2, 1);
        context.renderFakeItem(icon, 0, 0);
        pose.popPose();

        Widgets.text(context, status, x + 246, y + 48, statusColor);
        if (!network.isPublic()) Widgets.draw(context, Widgets.LOCK_DETAIL, x + 246, y + 59);
        Widgets.text(context, access, x + (network.isPublic() ? 246 : 253), y + 59, Widgets.MUTED);
        Widgets.text(context, name, x + LEFT, y + 85, Widgets.TEXT);
        Widgets.text(context, owner, x + LEFT, y + 95, Widgets.MUTED);
        Widgets.draw(context, Widgets.DETAIL_DIVIDER, x + LEFT, y + 107);
        for (int i = 0; i < labels.length; i++) {
            int rowY = y + STATS_Y + i * (battery == null ? STAT_STEP : BATTERY_STAT_STEP);
            Widgets.text(context, labels[i], x + LEFT, rowY, Widgets.MUTED);
            Widgets.textRight(context, values[i], x + RIGHT, rowY, Widgets.TEXT);
        }
        if (battery != null) drawBattery(context, battery);
    }

    private void drawBattery(OwoUIDrawContext context, NetworkRate battery) {
        int left = x + LEFT, top = y + BAR_Y, right = x + RIGHT, bottom = top + BAR_HEIGHT;
        int filled = (int) Math.round(Math.min(1, (double) battery.stored() / battery.capacity()) * (WIDTH - 2));
        if (battery.stored() > 0) filled = Math.max(1, filled);
        context.fill(left, top, right, bottom, 0xFF373737);
        context.fill(left + 1, top + 1, right, bottom, 0xFFFFFFFF);
        context.fill(left + 1, top + 1, right - 1, bottom - 1, 0xFF1E1E22);
        context.fillGradient(left + 1, top + 1, left + 1 + filled, bottom - 1, 0xFFD8321C, 0xFF8E0F05);
        context.drawString(Widgets.font(), stored, left + (WIDTH - Widgets.font().width(stored)) / 2, top + 2, 0xFFFFFF, true);
    }

    private static String text(String key) {
        return NetworkText.of(key).getString();
    }
}
