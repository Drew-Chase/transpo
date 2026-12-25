package com.github.drewchase.fabric.transpo.client.ui;

import com.github.drewchase.fabric.transpo.platform.ClientOnly;

/** A column that can be longer than its own height. Whoever uses it decides how far it is scrolled. */
@ClientOnly
public class ScrollPane extends FlowLayout {
    private int offset;

    public ScrollPane(int width, int height) {
        super(Sizing.fixed(width), Sizing.fixed(height), true);
    }

    public int offset() {
        return offset;
    }

    public void scrollTo(int offset) {
        if (this.offset == offset) return;
        this.offset = offset;
        changed();
    }

    /** The height of everything in it. */
    public int contentLength() {
        return contentHeight();
    }

    @Override
    protected void placeFlow() {
        y -= offset;
        super.placeFlow();
        y += offset;
    }
}
