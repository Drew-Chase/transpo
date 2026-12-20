package com.github.drewchase.fabric.transpo.client.screen.dialog;

import com.github.drewchase.fabric.transpo.Transpo;
import com.github.drewchase.fabric.transpo.client.screen.ItemNetworkControllerScreen;
import com.github.drewchase.fabric.transpo.client.screen.Widgets;
import io.wispforest.owo.ui.component.ButtonComponent;
import io.wispforest.owo.ui.component.Components;
import io.wispforest.owo.ui.component.TextBoxComponent;
import io.wispforest.owo.ui.container.StackLayout;
import io.wispforest.owo.ui.core.OwoUIDrawContext;
import io.wispforest.owo.ui.core.Positioning;
import io.wispforest.owo.ui.core.Sizing;
import io.wispforest.owo.ui.core.Surface;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

@Environment(EnvType.CLIENT)
public abstract class ControllerDialog extends StackLayout {
    protected static final int LEFT = 8;

    protected final ItemNetworkControllerScreen screen;
    private final String title;

    protected ControllerDialog(ItemNetworkControllerScreen screen, Surface surface, int width, int height, Component title) {
        super(Sizing.fixed(width), Sizing.fixed(height));
        this.screen = screen;
        this.title = Widgets.fit(title.getString(), width - 2 * LEFT);
        surface(surface);
    }

    protected static Surface shell(String name, int width, int height) {
        ResourceLocation texture = Transpo.id("textures/gui/dialog/" + name + ".png");
        return (context, component) -> context.blit(texture, component.x(), component.y(), 0, 0, width, height, width, height);
    }

    protected abstract void drawContent(OwoUIDrawContext context, int mouseX, int mouseY);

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
        focusHandler().focus(box, FocusSource.MOUSE_CLICK);
    }

    protected static boolean isInside(double mouseX, double mouseY, int x, int y, int width, int height) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }

    @Override
    public void draw(OwoUIDrawContext context, int mouseX, int mouseY, float partialTicks, float delta) {
        surface.draw(context, this);
        Widgets.text(context, title, x + LEFT, y + 9, Widgets.TEXT);
        drawContent(context, mouseX - x, mouseY - y);
        drawChildren(context, mouseX, mouseY, partialTicks, delta, children);
    }

    @Override
    public void drawTooltip(OwoUIDrawContext context, int mouseX, int mouseY, float partialTicks, float delta) {
        super.drawTooltip(context, mouseX, mouseY, partialTicks, delta);
        List<Component> lines = tooltipAt(mouseX - x, mouseY - y);
        if (!lines.isEmpty()) context.renderComponentTooltip(Widgets.font(), lines, mouseX, mouseY);
    }

    @Override
    public boolean onMouseDown(double mouseX, double mouseY, int button) {
        return super.onMouseDown(mouseX, mouseY, button) || button == 0 && clicked(mouseX, mouseY);
    }

    @Override
    public boolean canFocus(FocusSource source) {
        return source == FocusSource.MOUSE_CLICK;
    }
}
