package com.github.drewchase.fabric.transpo.compat;

import com.github.drewchase.fabric.transpo.platform.ClientOnly;
//? if >=26.1
/*import net.minecraft.client.gui.GuiGraphics;*/
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
//? if >=1.21.9 {
/*import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
*///?}
//? if <1.20
/*import com.mojang.blaze3d.vertex.PoseStack;*/

/** The screen ours extend, with the methods of 1.20.1, see {@link ModBlock}. */
@ClientOnly
public abstract class ModScreen<M extends AbstractContainerMenu> extends AbstractContainerScreen<M> {
    protected ModScreen(M menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    /** With a panel of another size than 176 x 166. */
    protected ModScreen(M menu, Inventory inventory, Component title, int panelWidth, int panelHeight) {
        //? if >=26.1 {
        /*super(menu, inventory, title, panelWidth, panelHeight);
        *///?} else {
        super(menu, inventory, title);
        imageWidth = panelWidth;
        imageHeight = panelHeight;
        //?}
    }
    //? if >=26.1 {

    /*protected abstract void renderBg(GuiGraphics graphics, float delta, int mouseX, int mouseY);

    /^* Draws the tooltip of the slot under the mouse, too. ^/
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.extractRenderState(graphics/^? if <26.4 {^/, mouseX, mouseY, delta/^?}^/);
    }

    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        super.extractLabels(graphics/^? if <26.4 {^/, mouseX, mouseY/^?}^/);
    }
    //? if >=26.4 {

    /^@Override
    public final void extractRenderState(GuiGraphics graphics) {
        render(graphics, graphics.mouseX(), graphics.mouseY(), graphics.partialTicks());
    }

    @Override
    public final void extractBackground(GuiGraphics graphics) {
        super.extractBackground(graphics);
        renderBg(graphics, graphics.partialTicks(), graphics.mouseX(), graphics.mouseY());
    }

    @Override
    protected final void extractLabels(GuiGraphics graphics) {
        renderLabels(graphics, graphics.mouseX(), graphics.mouseY());
    }
    ^///?} else {

    @Override
    public final void extractRenderState(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        render(graphics, mouseX, mouseY, delta);
    }

    @Override
    public final void extractBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.extractBackground(graphics, mouseX, mouseY, delta);
        renderBg(graphics, delta, mouseX, mouseY);
    }

    @Override
    protected final void extractLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        renderLabels(graphics, mouseX, mouseY);
    }
    //?}
    *///?}
    //? if >=1.21.9 {

    /*private MouseButtonEvent mouse = new MouseButtonEvent(0, 0, new MouseButtonInfo(0, 0));
    private boolean doubled;

    public boolean keyPressed(int key, int scanCode, int modifiers) {
        return super.keyPressed(new KeyEvent(key, scanCode, modifiers/^? if >=26.4 {^//^, false^//^?}^/));
    }

    public boolean charTyped(char character, int modifiers) {
        return super.charTyped(new CharacterEvent(character/^? if <26.1 {^/, modifiers/^?}^/));
    }

    private MouseButtonEvent at(double mouseX, double mouseY, int button) {
        return new MouseButtonEvent(mouseX, mouseY, new MouseButtonInfo(button, mouse.modifiers()));
    }

    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        return super.mouseClicked(at(mouseX, mouseY, button), doubled);
    }

    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        return super.mouseReleased(at(mouseX, mouseY, button));
    }

    public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        return super.mouseDragged(at(mouseX, mouseY, button), deltaX, deltaY);
    }

    @Override
    public final boolean keyPressed(KeyEvent event) {
        return keyPressed(event.key(), event./^? if >=26.3 {^//^keycode^//^?} else {^/scancode/^?}^/(), event.modifiers());
    }

    /^* Our text boxes only take what fits into one char. ^/
    @Override
    public final boolean charTyped(CharacterEvent event) {
        return Character.isBmpCodePoint(event.codepoint()) && charTyped((char) event.codepoint(), /^? if >=26.1 {^//^0^//^?} else {^/event.modifiers()/^?}^/);
    }

    @Override
    public final boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        mouse = event;
        this.doubled = doubled;
        return mouseClicked(event.x(), event.y(), event.button());
    }

    @Override
    public final boolean mouseReleased(MouseButtonEvent event) {
        mouse = event;
        return mouseReleased(event.x(), event.y(), event.button());
    }

    @Override
    public final boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
        mouse = event;
        return mouseDragged(event.x(), event.y(), event.button(), deltaX, deltaY);
    }
    *///?}
    //? if <1.20 {

    /*protected abstract void renderBg(GuiGraphics graphics, float delta, int mouseX, int mouseY);

    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.render(graphics.pose(), mouseX, mouseY, delta);
    }

    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderLabels(graphics.pose(), mouseX, mouseY);
    }

    protected void renderBackground(GuiGraphics graphics) {
        super.renderBackground(graphics.pose());
    }

    protected void renderTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderTooltip(graphics.pose(), mouseX, mouseY);
    }

    @Override
    public final void render(PoseStack pose, int mouseX, int mouseY, float delta) {
        render(new GuiGraphics(pose), mouseX, mouseY, delta);
    }

    @Override
    protected final void renderBg(PoseStack pose, float delta, int mouseX, int mouseY) {
        renderBg(new GuiGraphics(pose), delta, mouseX, mouseY);
    }

    @Override
    protected final void renderLabels(PoseStack pose, int mouseX, int mouseY) {
        renderLabels(new GuiGraphics(pose), mouseX, mouseY);
    }
    *///?}
}
