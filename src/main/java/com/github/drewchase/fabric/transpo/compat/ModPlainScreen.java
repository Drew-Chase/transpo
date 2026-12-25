package com.github.drewchase.fabric.transpo.compat;

import com.github.drewchase.fabric.transpo.client.ui.Canvas;
import com.github.drewchase.fabric.transpo.platform.ClientOnly;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
//? if >=1.21.9 {
/*import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
*///?}
//? if <1.20
/*import com.mojang.blaze3d.vertex.PoseStack;*/

/** A screen without a menu behind it, which also opens outside of a world. Input has the methods of 1.20.1, see {@link ModBlock}. */
@ClientOnly
public abstract class ModPlainScreen extends Screen {
    protected ModPlainScreen(Component title) {
        super(title);
    }

    /** Draws everything in front of the background. */
    protected abstract void draw(Canvas canvas, int mouseX, int mouseY);

    protected abstract boolean pressed(int key, int scanCode, int modifiers);

    protected abstract boolean typed(char character, int modifiers);

    protected abstract boolean clicked(double mouseX, double mouseY, int button);

    protected abstract boolean released(double mouseX, double mouseY, int button);

    protected abstract boolean dragged(double mouseX, double mouseY, int button, double deltaX, double deltaY);

    protected abstract boolean scrolled(double mouseX, double mouseY, double amount);

    //? if >=26.4 {
    /*@Override
    public final void extractRenderState(GuiGraphics graphics) {
        super.extractRenderState(graphics);
        draw(new Canvas(graphics), graphics.mouseX(), graphics.mouseY());
    }
    *///?} elif >=26.1 {
    /*@Override
    public final void extractRenderState(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.extractRenderState(graphics, mouseX, mouseY, delta);
        draw(new Canvas(graphics), mouseX, mouseY);
    }
    *///?} elif >=1.20 {
    @Override
    public final void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        // Newer versions do this themselves.
        //? if <1.20.2
        renderBackground(graphics);
        super.render(graphics, mouseX, mouseY, delta);
        draw(new Canvas(graphics), mouseX, mouseY);
    }
    //?} else {
    /*@Override
    public final void render(PoseStack pose, int mouseX, int mouseY, float delta) {
        renderBackground(pose);
        super.render(pose, mouseX, mouseY, delta);
        draw(new Canvas(new GuiGraphics(pose)), mouseX, mouseY);
    }
    *///?}

    //? if >=1.21.9 {
    /*@Override
    public final boolean keyPressed(KeyEvent event) {
        return pressed(event.key(), event./^? if >=26.3 {^//^keycode^//^?} else {^/scancode/^?}^/(), event.modifiers()) || super.keyPressed(event);
    }

    /^* Our text boxes only take what fits into one char. ^/
    @Override
    public final boolean charTyped(CharacterEvent event) {
        return Character.isBmpCodePoint(event.codepoint()) && typed((char) event.codepoint(), /^? if >=26.1 {^//^0^//^?} else {^/event.modifiers()/^?}^/) || super.charTyped(event);
    }

    @Override
    public final boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        return clicked(event.x(), event.y(), event.button()) || super.mouseClicked(event, doubled);
    }

    @Override
    public final boolean mouseReleased(MouseButtonEvent event) {
        return released(event.x(), event.y(), event.button()) || super.mouseReleased(event);
    }

    @Override
    public final boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
        return dragged(event.x(), event.y(), event.button(), deltaX, deltaY) || super.mouseDragged(event, deltaX, deltaY);
    }
    *///?} else {
    @Override
    public final boolean keyPressed(int key, int scanCode, int modifiers) {
        return pressed(key, scanCode, modifiers) || super.keyPressed(key, scanCode, modifiers);
    }

    @Override
    public final boolean charTyped(char character, int modifiers) {
        return typed(character, modifiers) || super.charTyped(character, modifiers);
    }

    @Override
    public final boolean mouseClicked(double mouseX, double mouseY, int button) {
        return clicked(mouseX, mouseY, button) || super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public final boolean mouseReleased(double mouseX, double mouseY, int button) {
        return released(mouseX, mouseY, button) || super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public final boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        return dragged(mouseX, mouseY, button, deltaX, deltaY) || super.mouseDragged(mouseX, mouseY, button, deltaX, deltaY);
    }
    //?}

    @Override
    //? if >=1.20.2 {
    /*public final boolean mouseScrolled(double mouseX, double mouseY, double sideways, double amount) {
        return scrolled(mouseX, mouseY, amount) || super.mouseScrolled(mouseX, mouseY, sideways, amount);
    *///?} else {
    public final boolean mouseScrolled(double mouseX, double mouseY, double amount) {
        return scrolled(mouseX, mouseY, amount) || super.mouseScrolled(mouseX, mouseY, amount);
    //?}
    }
}
