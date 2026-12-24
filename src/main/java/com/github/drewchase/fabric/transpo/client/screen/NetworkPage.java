package com.github.drewchase.fabric.transpo.client.screen;

import com.github.drewchase.fabric.transpo.client.ui.BaseComponent;
import com.github.drewchase.fabric.transpo.client.ui.Canvas;
import com.github.drewchase.fabric.transpo.client.ui.Sizing;
import com.github.drewchase.fabric.transpo.client.ui.StackLayout;
import com.github.drewchase.fabric.transpo.client.ui.Surface;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.NetworkEntry;
import com.github.drewchase.fabric.transpo.network.NodePackets.Watch;
import com.github.drewchase.fabric.transpo.persistence.TransferHistory.Range;
import com.github.drewchase.fabric.transpo.transfer.TransferType;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** A tab about one network: its name, and the range its graph covers. */
@Environment(EnvType.CLIENT)
abstract class NetworkPage extends StackLayout {
    protected static final int LEFT = 8;
    protected static final int TOP = 28;
    private static final int RANGE_STEP = 24;

    protected final NetworkScreen<?> screen;
    protected final int panelWidth;
    protected final int panelHeight;
    protected @Nullable NetworkEntry network;
    protected Range range = Range.LIVE;

    protected NetworkPage(NetworkScreen<?> screen, int width, int height) {
        super(Sizing.fixed(width), Sizing.fixed(height));
        this.screen = screen;
        panelWidth = width;
        panelHeight = height;
        surface(Surface.PANEL);
        List<Component> labels = Arrays.stream(Range.values()).map(range -> NetworkText.of("range." + range.name().toLowerCase(Locale.ROOT))).toList();
        child(new Segments(rangeX(), 5, RANGE_STEP, labels, index -> {
            range = Range.values()[index];
            screen.watch();
        }));
    }

    protected final int rangeX() {
        return panelWidth - LEFT - RANGE_STEP * Range.values().length - 2;
    }

    /** Adds or removes a component. A page is changed before it is shown too, when its components have no parent yet. */
    protected final void toggle(BaseComponent component, boolean visible) {
        boolean present = children().contains(component);
        if (visible && !present) child(component);
        else if (!visible && present) removeChild(component);
    }

    abstract @Nullable Watch watch();

    protected abstract int titleWidth();

    protected abstract void drawPage(Canvas context, NetworkEntry network, int mouseX, int mouseY);

    @Override
    public void draw(Canvas context, int mouseX, int mouseY) {
        surface.draw(context, this);
        Widgets.divider(context, x + LEFT, y + 22, panelWidth - 2 * LEFT);
        if (network == null) {
            Component hint = NetworkText.of(screen.types().contains(TransferType.ENTITY) ? "page.no_destination" : "page.no_network");
            Widgets.text(context, hint, x + (panelWidth - Widgets.font().width(hint)) / 2, y + panelHeight / 2 - 4, Widgets.MUTED);
            return;
        }
        Widgets.swatch(context, network.color(), x + LEFT, y + 8);
        Widgets.text(context, Widgets.fit(network.name(), titleWidth()), x + LEFT + 12, y + 9, Widgets.TEXT);
        drawPage(context, network, mouseX - x, mouseY - y);
        drawChildren(context, mouseX, mouseY);
    }
}
