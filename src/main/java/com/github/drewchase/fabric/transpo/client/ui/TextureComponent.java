package com.github.drewchase.fabric.transpo.client.ui;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.resources.ResourceLocation;

@Environment(EnvType.CLIENT)
public class TextureComponent extends BaseComponent {
    private final ResourceLocation texture;
    private final int u;
    private final int v;
    private final int textureWidth;
    private final int textureHeight;

    TextureComponent(ResourceLocation texture, int u, int v, int width, int height, int textureWidth, int textureHeight) {
        this.texture = texture;
        this.u = u;
        this.v = v;
        this.textureWidth = textureWidth;
        this.textureHeight = textureHeight;
        sizing(Sizing.fixed(width), Sizing.fixed(height));
    }

    @Override
    public void draw(Canvas canvas, int mouseX, int mouseY) {
        canvas.blit(texture, x, y, u, v, width, height, textureWidth, textureHeight);
    }
}
