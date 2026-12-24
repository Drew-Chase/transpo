package com.github.drewchase.fabric.transpo.client.ui;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

/** A filled rectangle. */
@Environment(EnvType.CLIENT)
public class BoxComponent extends BaseComponent {
    private final int color;

    BoxComponent(Sizing horizontal, Sizing vertical, int color) {
        this.color = color;
        sizing(horizontal, vertical);
    }

    @Override
    public void draw(Canvas canvas, int mouseX, int mouseY) {
        canvas.fill(x, y, x + width, y + height, color);
    }
}
