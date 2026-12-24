package com.github.drewchase.fabric.transpo.client.ui;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

/** Puts its children one after the other, in a row or a column. */
@Environment(EnvType.CLIENT)
public class FlowLayout extends ParentComponent {
    private final boolean vertical;
    private int gap;

    protected FlowLayout(Sizing horizontal, Sizing vertical, boolean column) {
        super(horizontal, vertical);
        this.vertical = column;
    }

    public FlowLayout gap(int gap) {
        this.gap = gap;
        changed();
        return this;
    }

    @Override
    public FlowLayout child(BaseComponent child) {
        super.child(child);
        return this;
    }

    /** The length of the children in the direction of the flow. */
    private int length() {
        int length = 0;
        for (BaseComponent child : children) {
            if (!child.positioning().absolute()) length += (vertical ? child.fullHeight() : child.fullWidth()) + gap;
        }
        return length - gap;
    }

    private int breadth() {
        int breadth = 0;
        for (BaseComponent child : children) {
            if (!child.positioning().absolute()) breadth = Math.max(breadth, vertical ? child.fullWidth() : child.fullHeight());
        }
        return breadth;
    }

    @Override
    protected int contentWidth() {
        return padding.horizontal() + (vertical ? breadth() : length());
    }

    @Override
    protected int contentHeight() {
        return padding.vertical() + (vertical ? length() : breadth());
    }

    @Override
    protected void placeFlow() {
        int innerWidth = width - padding.horizontal();
        int innerHeight = height - padding.vertical();
        int free = (vertical ? innerHeight : innerWidth) - length();
        int position = switch (vertical ? verticalAlignment.ordinal() : horizontalAlignment.ordinal()) {
            case 0 -> 0;
            case 1 -> free / 2;
            default -> free;
        };
        for (BaseComponent child : children) {
            if (child.positioning().absolute()) continue;
            int left = vertical ? horizontalAlignment.align(child.fullWidth(), innerWidth) : position;
            int top = vertical ? position : verticalAlignment.align(child.fullHeight(), innerHeight);
            child.place(x + padding.left() + child.margins().left() + left, y + padding.top() + child.margins().top() + top);
            position += (vertical ? child.fullHeight() : child.fullWidth()) + gap;
        }
    }
}
