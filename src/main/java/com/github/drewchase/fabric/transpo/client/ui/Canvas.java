package com.github.drewchase.fabric.transpo.client.ui;

import com.github.drewchase.fabric.transpo.platform.ClientOnly;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
//? if >=1.21.6 {
/*import net.minecraft.client.renderer.RenderPipelines;
*///?} elif >=1.21.2
/*import net.minecraft.client.renderer.RenderType;*/
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * Everything the screens and overlays draw goes through here, because drawing changes with almost every Minecraft
 * version. Colors of fills are ARGB. Text colors may leave the alpha out.
 */
@ClientOnly
public final class Canvas {
    private final GuiGraphics graphics;

    public Canvas(GuiGraphics graphics) {
        this.graphics = graphics;
    }

    public GuiGraphics graphics() {
        return graphics;
    }

    public int width() {
        return graphics.guiWidth();
    }

    public int height() {
        return graphics.guiHeight();
    }

    public void fill(int left, int top, int right, int bottom, int color) {
        graphics.fill(left, top, right, bottom, color);
    }

    /** From one color at the top to another at the bottom. */
    public void fillGradient(int left, int top, int right, int bottom, int from, int to) {
        graphics.fillGradient(left, top, right, bottom, from, to);
    }

    public void outline(int x, int y, int width, int height, int color) {
        fill(x, y, x + width, y + 1, color);
        fill(x, y + height - 1, x + width, y + height, color);
        fill(x, y + 1, x + 1, y + height - 1, color);
        fill(x + width - 1, y + 1, x + width, y + height - 1, color);
    }

    private static int opaque(int color) {
        return (color & 0xFC000000) == 0 ? color | 0xFF000000 : color;
    }

    public void drawString(Font font, String text, int x, int y, int color, boolean shadow) {
        graphics./*? if >=26.1 {*//*text*//*?} else {*/drawString/*?}*/(font, text, x, y, opaque(color), shadow);
    }

    public void drawString(Font font, Component text, int x, int y, int color, boolean shadow) {
        drawString(font, text.getVisualOrderText(), x, y, color, shadow);
    }

    public void drawString(Font font, FormattedCharSequence text, int x, int y, int color, boolean shadow) {
        graphics./*? if >=26.1 {*//*text*//*?} else {*/drawString/*?}*/(font, text, x, y, opaque(color), shadow);
    }

    /** Centered at x, with a shadow. */
    public void drawCenteredString(Font font, Component text, int x, int y, int color) {
        drawString(font, text, x - font.width(text) / 2, y, color, true);
    }

    public void blit(ResourceLocation texture, int x, int y, int u, int v, int width, int height, int textureWidth, int textureHeight) {
        blit(texture, x, y, width, height, u, v, width, height, textureWidth, textureHeight);
    }

    /** Draws a region of a texture at another size. */
    public void blit(ResourceLocation texture, int x, int y, int drawnWidth, int drawnHeight, int u, int v, int width, int height, int textureWidth, int textureHeight) {
        //? if >=1.21.2 {
        /*graphics.blit(RenderType::guiTextured, texture, x, y, u, v, drawnWidth, drawnHeight, width, height, textureWidth, textureHeight);
        *///?} else {
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        graphics.blit(texture, x, y, drawnWidth, drawnHeight, u, v, width, height, textureWidth, textureHeight);
        //?}
    }

    /** Draws a texture through a color, such as a gray one that takes another hue. */
    public void blitTinted(ResourceLocation texture, int x, int y, int u, int v, int width, int height, int textureWidth, int textureHeight, int color) {
        //? if >=1.21.2 {
        /*graphics.blit(RenderType::guiTextured, texture, x, y, u, v, width, height, width, height, textureWidth, textureHeight, 0xFF000000 | color);
        *///?} else {
        graphics.setColor((color >> 16 & 0xFF) / 255F, (color >> 8 & 0xFF) / 255F, (color & 0xFF) / 255F, 1);
        blit(texture, x, y, u, v, width, height, textureWidth, textureHeight);
        graphics.setColor(1, 1, 1, 1);
        //?}
    }

    /** Draws a block or fluid sprite, tinted. */
    public void sprite(TextureAtlasSprite sprite, int x, int y, int width, int height, int color) {
        //? if >=1.21.2 {
        /*graphics.blitSprite(RenderType::guiTextured, sprite, x, y, width, height, 0xFF000000 | color);
        *///?} else
        graphics.blit(x, y, 0, width, height, sprite, (color >> 16 & 0xFF) / 255F, (color >> 8 & 0xFF) / 255F, (color & 0xFF) / 255F, 1);
    }

    public void item(ItemStack stack, int x, int y) {
        graphics./*? if >=26.1 {*//*fakeItem*//*?} else {*/renderFakeItem/*?}*/(stack, x, y);
    }

    /** An item at another size than 16 pixels. */
    public void item(ItemStack stack, int x, int y, float scale) {
        //? if >=1.21.6 {
        /*graphics.pose().pushMatrix();
        graphics.pose().translate(x, y);
        graphics.pose().scale(scale, scale);
        graphics./^? if >=26.1 {^//^fakeItem^//^?} else {^/renderFakeItem/^?}^/(stack, 0, 0);
        graphics.pose().popMatrix();
        *///?} else {
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0);
        graphics.pose().scale(scale, scale, 1);
        graphics.renderFakeItem(stack, 0, 0);
        graphics.pose().popPose();
        //?}
    }

    public void tooltip(Font font, List<Component> lines, int mouseX, int mouseY) {
        graphics./*? if >=1.21.6 {*//*setComponentTooltipForNextFrame*//*?} else {*/renderComponentTooltip/*?}*/(font, lines, mouseX, mouseY);
    }

    /** Draws something in front of everything drawn before, items included. Nothing may follow that belongs behind it. */
    public void inFront(int depth, Runnable drawing) {
        //? if >=1.21.6 {
        /*graphics.nextStratum();
        drawing.run();
        *///?} else {
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, depth);
        drawing.run();
        graphics.pose().popPose();
        //?}
    }

    /** The same with a size instead of the far corner. */
    public void scissor(int x, int y, int width, int height) {
        enableScissor(x, y, x + width, y + height);
    }

    /** Limits drawing to an area, inside the area that is already set. */
    public void enableScissor(int left, int top, int right, int bottom) {
        graphics.enableScissor(left, top, right, bottom);
    }

    public void disableScissor() {
        graphics.disableScissor();
    }
}
