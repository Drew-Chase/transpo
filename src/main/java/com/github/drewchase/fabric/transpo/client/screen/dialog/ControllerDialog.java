package com.github.drewchase.fabric.transpo.client.screen.dialog;

import com.github.drewchase.fabric.transpo.Transpo;
import com.github.drewchase.fabric.transpo.client.screen.Widgets;
import com.github.drewchase.fabric.transpo.client.ui.ButtonComponent;
import com.github.drewchase.fabric.transpo.client.ui.Canvas;
import com.github.drewchase.fabric.transpo.client.ui.Components;
import com.github.drewchase.fabric.transpo.client.ui.Positioning;
import com.github.drewchase.fabric.transpo.client.ui.Sizing;
import com.github.drewchase.fabric.transpo.client.ui.StackLayout;
import com.github.drewchase.fabric.transpo.client.ui.Surface;
import com.github.drewchase.fabric.transpo.client.ui.TextBoxComponent;
import com.github.drewchase.fabric.transpo.client.ui.UiRoot;
import com.github.drewchase.fabric.transpo.platform.ClientOnly;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

@ClientOnly
public abstract class ControllerDialog extends StackLayout {
    protected static final int LEFT = 8;

    private final String title;

    protected ControllerDialog(Surface surface, int width, int height, Component title) {
        super(Sizing.fixed(width), Sizing.fixed(height));
        this.title = Widgets.fit(title.getString(), width - 2 * LEFT);
        surface(surface);
    }

    protected static Surface shell(String name, int width, int height) {
        ResourceLocation texture = Transpo.id("textures/gui/dialog/" + name + ".png");
        return (context, component) -> context.blit(texture, component.x(), component.y(), 0, 0, width, height, width, height);
    }

    protected abstract void drawContent(Canvas context, int mouseX, int mouseY);

    protected boolean clicked(double mouseX, double mouseY) {
        return false;
    }

    protected List<Component> tooltipAt(int mouseX, int mouseY) {
        return List.of();
    }

    public void opened() {
    }

    public void submit() {
    }

    public boolean isStale() {
        return false;
    }

    protected ButtonComponent addButton(Component text, int x, int y, int width, int height, Runnable onPress) {
        ButtonComponent button = Components.button(text, pressed -> onPress.run());
        button.sizing(Sizing.fixed(width), Sizing.fixed(height));
        button.positioning(Positioning.absolute(x, y));
        child(button);
        return button;
    }

    protected TextBoxComponent addTextBox(int x, int y, int width, int maxLength) {
        TextBoxComponent box = Components.textBox(Sizing.fixed(width - 2));
        box.verticalSizing(Sizing.fixed(16));
        box.positioning(Positioning.absolute(x, y));
        box.setMaxLength(maxLength);
        child(box);
        return box;
    }

    protected void focus(TextBoxComponent box) {
        UiRoot root = root();
        if (root != null) root.focus(box);
    }

    protected static boolean isInside(double mouseX, double mouseY, int x, int y, int width, int height) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }

    @Override
    public void draw(Canvas context, int mouseX, int mouseY) {
        surface.draw(context, this);
        Widgets.text(context, title, x + LEFT, y + 9, Widgets.TEXT);
        drawContent(context, mouseX - x, mouseY - y);
        drawChildren(context, mouseX, mouseY);
    }

    @Override
    public void drawTooltip(Canvas context, int mouseX, int mouseY) {
        super.drawTooltip(context, mouseX, mouseY);
        List<Component> lines = tooltipAt(mouseX - x, mouseY - y);
        if (!lines.isEmpty()) context.tooltip(Widgets.font(), lines, mouseX, mouseY);
    }

    @Override
    public boolean onMouseDown(double mouseX, double mouseY, int button) {
        return super.onMouseDown(mouseX, mouseY, button) || button == InputConstants.MOUSE_BUTTON_LEFT && clicked(mouseX, mouseY);
    }

    @Override
    public boolean canFocus() {
        return true;
    }
}
