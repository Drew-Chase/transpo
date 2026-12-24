package com.github.drewchase.fabric.transpo.client.ui;

public enum VerticalAlignment {
    TOP, CENTER, BOTTOM;

    int align(int size, int space) {
        return switch (this) {
            case TOP -> 0;
            case CENTER -> space / 2 - size / 2;
            case BOTTOM -> space - size;
        };
    }
}
