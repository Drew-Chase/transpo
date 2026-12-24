package com.github.drewchase.fabric.transpo.client.screen;

import com.github.drewchase.fabric.transpo.client.ui.BaseComponent;
import com.github.drewchase.fabric.transpo.client.ui.Canvas;
import com.github.drewchase.fabric.transpo.client.ui.Positioning;
import com.github.drewchase.fabric.transpo.client.ui.UiRoot;
import com.github.drewchase.fabric.transpo.compat.ModScreen;
import com.github.drewchase.fabric.transpo.platform.ClientOnly;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;

/** A screen with item slots, on a background that comes from vanilla textures. */
@ClientOnly
public abstract class SlotScreen<M extends AbstractContainerMenu> extends ModScreen<M> {
    private UiRoot ui;

    protected SlotScreen(M menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    protected SlotScreen(M menu, Inventory inventory, Component title, int panelWidth, int panelHeight) {
        super(menu, inventory, title, panelWidth, panelHeight);
    }

    /** Draws what is behind the slots. */
    protected abstract void drawBackground(Canvas canvas);

    /** Draws above everything else, such as tooltips. */
    protected void drawForeground(Canvas canvas, int mouseX, int mouseY) {
    }

    /** Adds a component at a point of the panel. Call this in {@link #init}. */
    protected final void add(BaseComponent component, int x, int y) {
        ui.content().child(component.positioning(Positioning.absolute(leftPos + x, topPos + y)));
    }

    @Override
    protected void init() {
        super.init();
        ui = new UiRoot(width, height);
        ui.resize(width, height);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        // Newer versions do this themselves.
        //? if <1.20.2
        renderBackground(graphics);
        super.render(graphics, mouseX, mouseY, delta);
        //? if <26.1
        renderTooltip(graphics, mouseX, mouseY);
        Canvas canvas = new Canvas(graphics);
        ui.drawTooltip(canvas, mouseX, mouseY);
        drawForeground(canvas, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float delta, int mouseX, int mouseY) {
        Canvas canvas = new Canvas(graphics);
        drawBackground(canvas);
        ui.draw(canvas, mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        return ui.mouseClicked(mouseX, mouseY, button) || super.mouseClicked(mouseX, mouseY, button);
    }
}
