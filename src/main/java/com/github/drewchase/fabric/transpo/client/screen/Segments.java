package com.github.drewchase.fabric.transpo.client.screen;

import com.github.drewchase.fabric.transpo.client.ui.BaseComponent;
import com.github.drewchase.fabric.transpo.client.ui.Canvas;
import com.github.drewchase.fabric.transpo.client.ui.Positioning;
import com.github.drewchase.fabric.transpo.client.ui.Sizing;
import com.github.drewchase.fabric.transpo.client.ui.UISounds;
import com.github.drewchase.fabric.transpo.platform.ClientOnly;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.function.IntConsumer;

/** A row of options of which one is on. */
@ClientOnly
final class Segments extends BaseComponent {
    static final int HEIGHT = 14;

    private List<Component> labels;
    private final int step;
    private final IntConsumer onSelect;
    private int selected;

    Segments(int x, int y, int step, List<Component> labels, IntConsumer onSelect) {
        this.labels = labels;
        this.step = step;
        this.onSelect = onSelect;
        positioning(Positioning.absolute(x, y));
        sizing(Sizing.fixed(step * labels.size() + 2), Sizing.fixed(HEIGHT));
    }

    /** Offers other options, the first of which is on if the one before is not there anymore. */
    void options(int x, List<Component> labels) {
        this.labels = labels;
        if (selected >= labels.size()) selected = 0;
        positioning(Positioning.absolute(x, 5));
        sizing(Sizing.fixed(step * labels.size() + 2), Sizing.fixed(HEIGHT));
    }

    void select(int index) {
        selected = index;
    }

    int selected() {
        return selected;
    }

    @Override
    public void draw(Canvas context, int mouseX, int mouseY) {
        Widgets.inset(context, x, y, width, HEIGHT, Widgets.TRACK);
        for (int i = 0; i < labels.size(); i++) {
            int left = x + 1 + i * step;
            if (i == selected) {
                context.fill(left, y + 1, left + step, y + HEIGHT - 1, 0xFF000000);
                context.fill(left + 1, y + 2, left + step - 1, y + HEIGHT - 2, 0xFFFFFFFF);
                context.fill(left + 2, y + 3, left + step - 1, y + HEIGHT - 2, 0xFF7E7E7E);
                context.fill(left + 2, y + 3, left + step - 2, y + HEIGHT - 3, 0xFFA8A8A8);
            }
            Component label = labels.get(i);
            context.drawString(Widgets.font(), label, left + (step - Widgets.font().width(label) + 1) / 2, y + 3, i == selected ? Widgets.WHITE : Widgets.INACTIVE, true);
        }
    }

    @Override
    public boolean onMouseDown(double mouseX, double mouseY, int button) {
        int index = (int) (mouseX - 1) / step;
        if (button != InputConstants.MOUSE_BUTTON_LEFT || index < 0 || index >= labels.size()) return false;
        UISounds.playButtonSound();
        selected = index;
        onSelect.accept(index);
        return true;
    }
}
