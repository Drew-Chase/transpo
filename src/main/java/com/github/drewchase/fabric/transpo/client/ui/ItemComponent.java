package com.github.drewchase.fabric.transpo.client.ui;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.world.item.ItemStack;

@Environment(EnvType.CLIENT)
public class ItemComponent extends BaseComponent {
    private ItemStack stack;

    ItemComponent(ItemStack stack) {
        this.stack = stack;
        sizing(Sizing.fixed(16), Sizing.fixed(16));
    }

    public ItemComponent stack(ItemStack stack) {
        this.stack = stack;
        return this;
    }

    @Override
    public void draw(Canvas canvas, int mouseX, int mouseY) {
        canvas.item(stack, x, y);
    }
}
