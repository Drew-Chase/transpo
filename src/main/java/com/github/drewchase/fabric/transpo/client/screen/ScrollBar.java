package com.github.drewchase.fabric.transpo.client.screen;

import com.github.drewchase.fabric.transpo.compat.Vanilla;
import com.github.drewchase.fabric.transpo.client.ui.Canvas;
import com.github.drewchase.fabric.transpo.platform.ClientOnly;
import com.github.drewchase.fabric.transpo.transfer.Sprite;

@ClientOnly
public final class ScrollBar {
    private static final int MIN_THUMB = 16;

    private final Sprite thumb;
    private final Sprite fullThumb;
    private final int track;
    private final int view;
    private int offset;
    private int max;
    private double grab;
    private boolean dragging;

    public ScrollBar(Sprite thumb, Sprite fullThumb, int track, int view) {
        this.thumb = thumb;
        this.fullThumb = fullThumb;
        this.track = track;
        this.view = view;
    }

    public int offset() {
        return offset;
    }

    public void content(int size) {
        max = Math.max(0, size - view);
        scrollTo(offset);
    }

    public void scrollTo(int offset) {
        this.offset = Vanilla.clamp(offset, 0, max);
    }

    public void reveal(int start, int size) {
        if (start < offset) scrollTo(start);
        else if (start + size > offset + view) scrollTo(start + size - view);
    }

    public void grab(double y) {
        double inThumb = y - thumbY();
        dragging = true;
        grab = inThumb >= 0 && inThumb < thumbHeight() ? inThumb : thumbHeight() / 2.0;
        drag(y);
    }

    public boolean drag(double y) {
        if (!dragging) return false;
        if (max > 0) scrollTo((int) Math.round((y - grab) * max / (track - thumbHeight())));
        return true;
    }

    public void release() {
        dragging = false;
    }

    public void draw(Canvas context, int x, int y) {
        Widgets.drawStretched(context, max == 0 ? fullThumb : thumb, x, y + thumbY(), thumbHeight());
    }

    private int thumbHeight() {
        return max == 0 ? track : Math.max(MIN_THUMB, track * view / (view + max));
    }

    private int thumbY() {
        return max == 0 ? 0 : (track - thumbHeight()) * offset / max;
    }
}
