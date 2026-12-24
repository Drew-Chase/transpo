package com.github.drewchase.fabric.transpo.client.ui;

/** Where a component goes: in the flow of its parent, or at a point inside the parent's padding. */
public record Positioning(boolean absolute, int x, int y) {
    static final Positioning LAYOUT = new Positioning(false, 0, 0);

    public static Positioning absolute(int x, int y) {
        return new Positioning(true, x, y);
    }
}
