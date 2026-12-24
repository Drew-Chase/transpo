package com.github.drewchase.fabric.transpo.client.screen;

import com.github.drewchase.fabric.transpo.client.screen.dialog.ControllerDialog;
import com.github.drewchase.fabric.transpo.client.screen.dialog.DialogStack;
import com.github.drewchase.fabric.transpo.client.ui.Canvas;
import com.github.drewchase.fabric.transpo.client.ui.FlowLayout;
import com.github.drewchase.fabric.transpo.client.ui.HorizontalAlignment;
import com.github.drewchase.fabric.transpo.client.ui.Surface;
import com.github.drewchase.fabric.transpo.client.ui.TextBoxComponent;
import com.github.drewchase.fabric.transpo.client.ui.UiRoot;
import com.github.drewchase.fabric.transpo.client.ui.VerticalAlignment;
import com.github.drewchase.fabric.transpo.compat.ModScreen;
import com.github.drewchase.fabric.transpo.platform.ClientOnly;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;

/** A screen without item slots, made of components, with dialogs on top. Input goes to the open dialog first. */
@ClientOnly
public abstract class PanelScreen<M extends AbstractContainerMenu> extends ModScreen<M> {
    protected final DialogStack dialogs = new DialogStack();
    private UiRoot ui;

    protected PanelScreen(M menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    protected PanelScreen(M menu, Inventory inventory, Component title, int panelWidth, int panelHeight) {
        super(menu, inventory, title, panelWidth, panelHeight);
    }

    /** Adds the components. Called once, when the screen opens. */
    protected abstract void build(FlowLayout root);

    @Override
    protected void init() {
        super.init();
        if (ui == null) {
            ui = new UiRoot(width, height);
            // Newer versions dim the world themselves.
            //? if <1.20.2
            ui.content().surface(Surface.VANILLA_TRANSLUCENT);
            ui.content().alignment(HorizontalAlignment.CENTER, VerticalAlignment.CENTER);
            build(ui.content());
        }
        ui.resize(width, height);
        dialogs.resize(width, height);
    }

    public void open(ControllerDialog dialog) {
        dialogs.open(dialog);
    }

    public void closeDialog() {
        dialogs.close();
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        boolean covered = !dialogs.isEmpty();
        super.render(graphics, covered ? -1 : mouseX, covered ? -1 : mouseY, delta);
        dialogs.draw(new Canvas(graphics), mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float delta, int mouseX, int mouseY) {
        Canvas canvas = new Canvas(graphics);
        ui.draw(canvas, mouseX, mouseY);
        ui.drawTooltip(canvas, mouseX, mouseY);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (dialogs.keyPressed(key, scanCode, modifiers)) return true;
        if (key == InputConstants.KEY_ESCAPE) return super.keyPressed(key, scanCode, modifiers);
        // While typing, the inventory key is a letter and must not close the screen.
        return ui.keyPressed(key, scanCode, modifiers) || ui.focused() instanceof TextBoxComponent || super.keyPressed(key, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char character, int modifiers) {
        return dialogs.charTyped(character, modifiers) || ui.charTyped(character, modifiers);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        return dialogs.mouseClicked(mouseX, mouseY, button) || ui.mouseClicked(mouseX, mouseY, button) || super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        return dialogs.mouseReleased(mouseX, mouseY, button) || ui.mouseReleased(mouseX, mouseY, button) || super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        return dialogs.mouseDragged(mouseX, mouseY, button, deltaX, deltaY) || ui.mouseDragged(mouseX, mouseY, button, deltaX, deltaY)
                || super.mouseDragged(mouseX, mouseY, button, deltaX, deltaY);
    }

    @Override
    //? if >=1.20.2 {
    /*public boolean mouseScrolled(double mouseX, double mouseY, double sideways, double amount) {
        return dialogs.mouseScrolled(mouseX, mouseY, amount) || ui.mouseScrolled(mouseX, mouseY, amount) || super.mouseScrolled(mouseX, mouseY, sideways, amount);
    *///?} else {
    public boolean mouseScrolled(double mouseX, double mouseY, double amount) {
        return dialogs.mouseScrolled(mouseX, mouseY, amount) || ui.mouseScrolled(mouseX, mouseY, amount) || super.mouseScrolled(mouseX, mouseY, amount);
    //?}
    }
}
