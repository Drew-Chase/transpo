package com.github.drewchase.fabric.transpo.client.ui;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** The top of a component tree: fills the screen, passes input on, and knows which component has the focus. */
@Environment(EnvType.CLIENT)
public final class UiRoot {
    private static final int TAB = 258;
    private static final int SHIFT = 1;

    private final FlowLayout content;
    private @Nullable BaseComponent focused;
    /** The outline around the focused component shows only for keyboard users. */
    private boolean highlight;

    public UiRoot(int width, int height) {
        content = Containers.verticalFlow(Sizing.fixed(width), Sizing.fixed(height));
        content.root = this;
    }

    public FlowLayout content() {
        return content;
    }

    public void resize(int width, int height) {
        content.sizing(Sizing.fixed(width), Sizing.fixed(height));
    }

    void layout() {
        content.measure();
        content.place(0, 0);
    }

    public @Nullable BaseComponent focused() {
        return focused;
    }

    public void focus(@Nullable BaseComponent component) {
        focus(component, false);
    }

    private void focus(@Nullable BaseComponent component, boolean byKeyboard) {
        highlight = byKeyboard;
        if (component == focused) return;
        if (focused != null) focused.onFocus(false);
        focused = component;
        if (focused != null) focused.onFocus(true);
    }

    boolean isHighlighted(BaseComponent component) {
        return highlight && component == focused;
    }

    /** Takes the focus from a component that is gone. */
    void removed(BaseComponent component) {
        for (BaseComponent current = focused; current != null; current = current.parent) if (current == component) focus(null);
        if (focused != null && focused.root() != this) focus(null);
    }

    public void draw(Canvas canvas, int mouseX, int mouseY) {
        content.draw(canvas, mouseX, mouseY);
    }

    /** After everything else, so tooltips cover it. */
    public void drawTooltip(Canvas canvas, int mouseX, int mouseY) {
        content.drawTooltip(canvas, mouseX, mouseY);
    }

    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        BaseComponent target = content.at(mouseX, mouseY);
        focus(target != null && target.canFocus() ? target : null);
        return content.onMouseDown(mouseX, mouseY, button);
    }

    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        return focused != null && focused.onMouseUp(mouseX - focused.x, mouseY - focused.y, button);
    }

    public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        return focused != null && focused.onMouseDrag(mouseX - focused.x, mouseY - focused.y, deltaX, deltaY, button);
    }

    public boolean mouseScrolled(double mouseX, double mouseY, double amount) {
        return content.onMouseScroll(mouseX, mouseY, amount);
    }

    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (key == TAB) return cycle((modifiers & SHIFT) == 0 ? 1 : -1);
        return focused != null && focused.onKeyPress(key, scanCode, modifiers);
    }

    private boolean cycle(int step) {
        List<BaseComponent> stops = new ArrayList<>();
        content.visit(component -> {
            if (component.isTabStop()) stops.add(component);
        });
        if (stops.isEmpty()) return false;
        int current = stops.indexOf(focused);
        focus(stops.get(current < 0 ? step > 0 ? 0 : stops.size() - 1 : Math.floorMod(current + step, stops.size())), true);
        return true;
    }

    public boolean charTyped(char character, int modifiers) {
        return focused != null && focused.onCharTyped(character, modifiers);
    }
}
