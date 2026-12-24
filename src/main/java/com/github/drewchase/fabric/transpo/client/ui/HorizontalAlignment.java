package com.github.drewchase.fabric.transpo.client.ui;

public enum HorizontalAlignment {
    LEFT, CENTER, RIGHT;

    int align(int size, int space) {
        return switch (this) {
            case LEFT -> 0;
            case CENTER -> space / 2 - size / 2;
            case RIGHT -> space - size;
        };
    }
}
