package com.github.drewchase.fabric.transpo.client.ui;

import com.github.drewchase.fabric.transpo.platform.ClientOnly;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

import org.jetbrains.annotations.Nullable;

import java.util.function.Consumer;

/** A text field: Minecraft's own one, one pixel inside this component because it draws its border outside itself. */
@ClientOnly
public class TextBoxComponent extends BaseComponent {
    private static final int HEIGHT = 16;

    private final EditBox box = new EditBox(Minecraft.getInstance().font, 0, 0, 0, HEIGHT, Component.empty());
    private @Nullable Runnable onEnter;
    //? if <1.19.4
    /*private @Nullable Component hint;*/
    private long lastTick = Util.getMillis();

    protected TextBoxComponent(Sizing horizontal) {
        sizing(horizontal, Sizing.fixed(HEIGHT));
        margins(Insets.of(1));
    }

    public void onChanged(Consumer<String> listener) {
        box.setResponder(listener);
    }

    public void onEnter(Runnable onEnter) {
        this.onEnter = onEnter;
    }

    public void setHint(Component hint) {
        //? if >=1.19.4 {
        box.setHint(hint);
        //?} else
        /*this.hint = hint;*/
    }

    public void setMaxLength(int length) {
        box.setMaxLength(length);
    }

    public void setEditable(boolean editable) {
        box.setEditable(editable);
    }

    /** Without alpha, like all text colors here. */
    public void setTextColor(int color) {
        box.setTextColor(0xFF000000 | color);
    }

    public void text(String text) {
        box.setValue(text);
        box.moveCursorToStart(/*? if >=1.20.2 {*//*false*//*?}*/);
    }

    public void moveCursorToEnd() {
        box.moveCursorToEnd(/*? if >=1.20.2 {*//*false*//*?}*/);
    }

    public String getValue() {
        return box.getValue();
    }

    public boolean isFocused() {
        return box.isFocused();
    }

    @Override
    void place(int x, int y) {
        super.place(x, y);
        //? if >=1.19.3 {
        box.setX(x);
        box.setY(y);
        //?} else {
        /*box.x = x;
        box.y = y;
        *///?}
        box.setWidth(width);
    }

    @Override
    public void draw(Canvas canvas, int mouseX, int mouseY) {
        // The blinking cursor counts ticks.
        //? if <1.20.2
        for (long now = Util.getMillis(); now - lastTick >= 50; lastTick += 50) box.tick();
        box./*? if >=26.1 {*//*extractRenderState*//*?} else {*/render/*?}*/(canvas.graphics()/*? if <1.20 {*//*.pose()*//*?}*//*? if <26.4 {*/, mouseX, mouseY, 0/*?}*/);
        //? if <1.19.4
        /*if (hint != null && !box.isFocused() && box.getValue().isEmpty()) canvas.drawString(Minecraft.getInstance().font, hint, x + 4, y + (HEIGHT - 8) / 2, 0xE0E0E0, true);*/
    }

    @Override
    public boolean onMouseDown(double mouseX, double mouseY, int button) {
        return box.mouseClicked(/*? if >=1.21.9 {*//*new net.minecraft.client.input.MouseButtonEvent(x + mouseX, y + mouseY, new net.minecraft.client.input.MouseButtonInfo(button, 0)), false*//*?} else {*/x + mouseX, y + mouseY, button/*?}*/);
    }

    @Override
    public boolean onKeyPress(int key, int scanCode, int modifiers) {
        if (onEnter != null && (key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER)) {
            onEnter.run();
            return true;
        }
        return box.keyPressed(/*? if >=1.21.9 {*//*new net.minecraft.client.input.KeyEvent(key, scanCode, modifiers/^? if >=26.4 {^//^, false^//^?}^/)*//*?} else {*/key, scanCode, modifiers/*?}*/);
    }

    @Override
    public boolean onCharTyped(char character, int modifiers) {
        //? if >=26.1 {
        /*return box.charTyped(new net.minecraft.client.input.CharacterEvent(character));
        *///?} elif >=1.21.9 {
        /*return box.charTyped(new net.minecraft.client.input.CharacterEvent(character, modifiers));
        *///?} else
        return box.charTyped(character, modifiers);
    }

    @Override
    public boolean canFocus() {
        return true;
    }

    @Override
    protected boolean isTabStop() {
        return true;
    }

    @Override
    protected void onFocus(boolean focused) {
        box./*? if >=1.19.4 {*/setFocused/*?} else {*//*setFocus*//*?}*/(focused);
    }
}
