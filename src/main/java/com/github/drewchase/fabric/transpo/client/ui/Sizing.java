package com.github.drewchase.fabric.transpo.client.ui;

/** A fixed size in pixels, or as large as the content. */
public record Sizing(boolean fitsContent, int size) {
    private static final Sizing CONTENT = new Sizing(true, 0);

    public static Sizing fixed(int size) {
        return new Sizing(false, size);
    }

    public static Sizing content() {
        return CONTENT;
    }
}
