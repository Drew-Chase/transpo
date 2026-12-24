package com.github.drewchase.fabric.transpo.client.ui;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

/** What a layout draws behind its children. */
@Environment(EnvType.CLIENT)
@FunctionalInterface
public interface Surface {
    Surface NONE = (canvas, component) -> {
    };
    /** The raised panel of vanilla container screens. */
    Surface PANEL = (canvas, component) -> {
        int x = component.x(), y = component.y();
        int right = x + component.width(), bottom = y + component.height();
        int black = 0xFF000000, light = 0xFFFFFFFF, face = 0xFFC6C6C6, dark = 0xFF555555;
        canvas.fill(x + 2, y, right - 3, y + 1, black);
        canvas.fill(x + 3, bottom - 1, right - 2, bottom, black);
        canvas.fill(x, y + 2, x + 1, bottom - 3, black);
        canvas.fill(right - 1, y + 3, right, bottom - 2, black);
        canvas.fill(x + 1, y + 1, x + 2, y + 2, black);
        canvas.fill(right - 3, y + 1, right - 2, y + 2, black);
        canvas.fill(right - 2, y + 2, right - 1, y + 3, black);
        canvas.fill(x + 1, bottom - 3, x + 2, bottom - 2, black);
        canvas.fill(x + 2, bottom - 2, x + 3, bottom - 1, black);
        canvas.fill(right - 2, bottom - 2, right - 1, bottom - 1, black);
        canvas.fill(x + 3, y + 3, right - 3, bottom - 3, face);
        canvas.fill(x + 2, y + 1, right - 3, y + 3, light);
        canvas.fill(x + 1, y + 2, x + 3, bottom - 3, light);
        canvas.fill(x + 3, y + 3, x + 4, y + 4, light);
        canvas.fill(right - 3, y + 2, right - 2, y + 3, face);
        canvas.fill(x + 2, bottom - 3, x + 3, bottom - 2, face);
        canvas.fill(right - 3, y + 3, right - 1, bottom - 2, dark);
        canvas.fill(x + 3, bottom - 3, right - 1, bottom - 1, dark);
        canvas.fill(right - 4, bottom - 4, right - 3, bottom - 3, dark);
        canvas.fill(right - 2, bottom - 2, right - 1, bottom - 1, black);
    };
    /** The sunken area behind a list. */
    Surface PANEL_INSET = (canvas, component) -> {
        int x = component.x(), y = component.y();
        int right = x + component.width(), bottom = y + component.height();
        canvas.fill(x, y, right, bottom, 0xFF555555);
        canvas.fill(x, y, right - 1, bottom - 1, 0xFF000000);
        canvas.fill(x + 1, y + 1, right, bottom, 0xFFFFFFFF);
        canvas.fill(x + 1, y + 1, right - 1, bottom - 1, 0xFF373737);
    };
    /** Darkens the world behind a screen. */
    Surface VANILLA_TRANSLUCENT = (canvas, component) ->
            canvas.fillGradient(component.x(), component.y(), component.x() + component.width(), component.y() + component.height(), 0xC0101010, 0xD0101010);

    void draw(Canvas canvas, BaseComponent component);

    default Surface and(Surface next) {
        return (canvas, component) -> {
            draw(canvas, component);
            next.draw(canvas, component);
        };
    }

    static Surface flat(int color) {
        return (canvas, component) -> canvas.fill(component.x(), component.y(), component.x() + component.width(), component.y() + component.height(), color);
    }

    static Surface outline(int color) {
        return (canvas, component) -> canvas.outline(component.x(), component.y(), component.width(), component.height(), color);
    }
}
