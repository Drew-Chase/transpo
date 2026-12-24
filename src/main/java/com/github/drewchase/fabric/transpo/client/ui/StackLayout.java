package com.github.drewchase.fabric.transpo.client.ui;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

/** Puts its children on top of each other. */
@Environment(EnvType.CLIENT)
public class StackLayout extends ParentComponent {
    public StackLayout(Sizing horizontal, Sizing vertical) {
        super(horizontal, vertical);
    }

    @Override
    protected int contentWidth() {
        int size = 0;
        for (BaseComponent child : children) if (!child.positioning().absolute()) size = Math.max(size, child.fullWidth());
        return size + padding.horizontal();
    }

    @Override
    protected int contentHeight() {
        int size = 0;
        for (BaseComponent child : children) if (!child.positioning().absolute()) size = Math.max(size, child.fullHeight());
        return size + padding.vertical();
    }

    @Override
    protected void placeFlow() {
        for (BaseComponent child : children) {
            if (child.positioning().absolute()) continue;
            child.place(x + padding.left() + child.margins().left() + horizontalAlignment.align(child.fullWidth(), width - padding.horizontal()),
                    y + padding.top() + child.margins().top() + verticalAlignment.align(child.fullHeight(), height - padding.vertical()));
        }
    }
}
