package com.github.drewchase.fabric.transpo.compat;

import com.github.drewchase.fabric.transpo.platform.ClientOnly;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
//? if <1.20
/*import com.mojang.blaze3d.vertex.PoseStack;*/

/** The screen ours extend, with the methods of 1.20.1, see {@link ModBlock}. */
@ClientOnly
public abstract class ModScreen<M extends AbstractContainerMenu> extends AbstractContainerScreen<M> {
    protected ModScreen(M menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }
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
