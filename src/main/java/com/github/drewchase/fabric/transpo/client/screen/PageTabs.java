package com.github.drewchase.fabric.transpo.client.screen;

import com.github.drewchase.fabric.transpo.client.screen.NetworkScreen.Page;
import com.github.drewchase.fabric.transpo.client.ui.BaseComponent;
import com.github.drewchase.fabric.transpo.client.ui.Canvas;
import com.github.drewchase.fabric.transpo.client.ui.Sizing;
import com.github.drewchase.fabric.transpo.client.ui.UISounds;
import com.github.drewchase.fabric.transpo.platform.ClientOnly;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.network.chat.Component;

import java.util.Locale;
import java.util.function.Consumer;

/** The tabs on the top edge of a network screen. The open one runs into the panel below it. */
@ClientOnly
final class PageTabs extends BaseComponent {
    static final int HEIGHT = 17;
    private static final int PADDING = 6;
    private static final int GAP = 2;

    private final Component[] labels = new Component[Page.values().length];
    private final int[] widths = new int[labels.length];
    private final Consumer<Page> onSelect;
    private Page open = Page.NETWORKS;

    PageTabs(Consumer<Page> onSelect, boolean destinations) {
        this.onSelect = onSelect;
        int width = 0;
        for (Page page : Page.values()) {
            int i = page.ordinal();
            labels[i] = NetworkText.of(destinations && page == Page.NETWORKS ? "tab.destinations" : "tab." + page.name().toLowerCase(Locale.ROOT));
            widths[i] = Widgets.font().width(labels[i]) + 2 * PADDING;
            width += widths[i] + GAP;
        }
        sizing(Sizing.fixed(width), Sizing.fixed(HEIGHT));
    }

    void select(Page page) {
        open = page;
    }

    @Override
    public void draw(Canvas context, int mouseX, int mouseY) {
        int left = x;
        for (Page page : Page.values()) {
            int i = page.ordinal();
            boolean active = page == open;
            int top = active ? y : y + 2;
            int bottom = active ? y + HEIGHT : y + HEIGHT - 3;
            int right = left + widths[i];
            int face = active ? 0xFFC6C6C6 : tabAt(mouseX - x, mouseY - y) == page ? 0xFFA8A8A8 : 0xFF949494;
            context.fill(left + 1, top, right - 1, top + 1, 0xFF000000);
            context.fill(left, top + 1, left + 1, bottom - (active ? 2 : 0), 0xFF000000);
            context.fill(right - 1, top + 1, right, bottom - (active ? 2 : 0), 0xFF000000);
            context.fill(left + 1, top + 1, right - 1, bottom, face);
            context.fill(left + 1, top + 1, right - 2, top + 2, active ? 0xFFFFFFFF : 0xFFC6C6C6);
            context.fill(left + 1, top + 1, left + 2, bottom, active ? 0xFFFFFFFF : 0xFFC6C6C6);
            context.fill(right - 2, top + 2, right - 1, bottom - (active ? 1 : 0), 0xFF555555);
            Widgets.text(context, labels[i], left + PADDING, top + 4, active ? Widgets.TEXT : 0x303030);
            left = right + GAP;
        }
    }

    private Page tabAt(double mouseX, double mouseY) {
        if (mouseY < 0 || mouseY >= HEIGHT - 3) return null;
        int left = 0;
        for (Page page : Page.values()) {
            if (mouseX >= left && mouseX < left + widths[page.ordinal()]) return page;
            left += widths[page.ordinal()] + GAP;
        }
        return null;
    }

    @Override
    public boolean onMouseDown(double mouseX, double mouseY, int button) {
        Page page = tabAt(mouseX, mouseY);
        if (button != InputConstants.MOUSE_BUTTON_LEFT || page == null || page == open) return false;
        UISounds.playButtonSound();
        onSelect.accept(page);
        return true;
    }
}
