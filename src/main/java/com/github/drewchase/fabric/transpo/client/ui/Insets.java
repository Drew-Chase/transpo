package com.github.drewchase.fabric.transpo.client.ui;

public record Insets(int top, int bottom, int left, int right) {
    static final Insets NONE = of(0);

    public static Insets of(int size) {
        return new Insets(size, size, size, size);
    }

    public static Insets top(int size) {
        return new Insets(size, 0, 0, 0);
    }

    int horizontal() {
        return left + right;
    }

    int vertical() {
        return top + bottom;
    }
}
