package com.github.drewchase.fabric.transpo.client.screen;

import com.github.drewchase.fabric.transpo.Transpo;
import com.github.drewchase.fabric.transpo.transfer.ControllerMode;
import com.github.drewchase.fabric.transpo.transfer.Sprite;
import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;

@Environment(EnvType.CLIENT)
public final class Widgets {
    public static final ResourceLocation SHEET = Transpo.id("textures/gui/widgets.png");
    public static final int SHEET_WIDTH = 256;
    public static final int SHEET_HEIGHT = 303;

    public static final int TEXT = 0x404040;
    public static final int MUTED = 0x6B6B6B;
    public static final int WHITE = 0xFFFFFF;
    public static final int LIGHT = 0xE0E0E0;
    public static final int INACTIVE = 0xC8C8C8;
    public static final int ERROR = 0xA02020;
    public static final int TRACK = 0xFF6E6E6E;

    public static final Sprite ROW = new Sprite(0, 150, 170, 22);
    public static final Sprite ROW_HOVER = new Sprite(0, 174, 170, 22);
    public static final Sprite ROW_SELECTED = new Sprite(0, 76, 172, 24);
    public static final Sprite WIDE_ROW = new Sprite(0, 102, 186, 22);
    public static final Sprite WIDE_ROW_HOVER = new Sprite(0, 126, 186, 22);
    public static final Sprite WIDE_ROW_SELECTED = new Sprite(0, 50, 188, 24);
    public static final Sprite SMALL_INPUT = new Sprite(187, 218, 26, 14);
    public static final Sprite SMALL_OUTPUT = new Sprite(215, 218, 26, 14);
    public static final Sprite TYPE_ACTIVE = new Sprite(20, 198, 70, 16);
    public static final Sprite CHEVRON_OPEN = new Sprite(46, 297, 5, 3);
    public static final Sprite CHEVRON_CLOSED = new Sprite(21, 297, 3, 5);
    public static final Sprite LOCK = new Sprite(0, 297, 5, 6);
    public static final Sprite LOCK_DETAIL = new Sprite(7, 297, 5, 6);
    public static final Sprite LOCK_INACTIVE = new Sprite(14, 297, 5, 6);
    public static final Sprite DETAIL_DIVIDER = new Sprite(53, 297, 107, 2);
    public static final Sprite DETAIL_SLOT = new Sprite(122, 0, 36, 36);
    public static final Sprite SCROLL_THUMB = new Sprite(154, 218, 6, 16);
    public static final Sprite SCROLL_THUMB_FULL = new Sprite(162, 218, 6, 16);
    public static final Sprite SCROLL_THUMB_WIDE = new Sprite(144, 218, 8, 16);
    public static final Sprite SEARCH = new Sprite(61, 287, 5, 7);
    public static final Sprite BROWSE = new Sprite(16, 287, 6, 8);
    public static final Sprite BROWSE_HOVER = new Sprite(8, 287, 6, 8);
    public static final Sprite SLOT_HOVER = new Sprite(108, 218, 16, 16);
    public static final Sprite SLOT_SELECTED = new Sprite(224, 174, 20, 20);
    public static final Sprite SWATCH_SELECTED = new Sprite(170, 218, 15, 15);
    public static final Sprite ACCESS_ACTIVE = new Sprite(156, 198, 61, 16);
    public static final Sprite CROSS = new Sprite(118, 287, 6, 6);

    public static final Sprite SEGMENT_ACTIVE = new Sprite(92, 198, 62, 16);
    public static final Sprite ENERGY_FILL = new Sprite(0, 251, 128, 12);
    public static final Sprite BOLT = new Sprite(68, 287, 5, 7);
    public static final Sprite BOLT_LOW = new Sprite(75, 287, 5, 7);
    public static final Sprite WARNING = new Sprite(24, 287, 7, 7);
    public static final Sprite CHIP_EXIT = new Sprite(80, 265, 25, 10);

    private static final Sprite CHIP_INPUT = new Sprite(0, 265, 38, 10);
    private static final Sprite CHIP_OUTPUT = new Sprite(40, 265, 38, 10);
    private static final Sprite DOT_INPUT = new Sprite(34, 297, 4, 4);
    private static final Sprite DOT_OUTPUT = new Sprite(40, 297, 4, 4);

    private Widgets() {
    }

    public static Sprite chip(ControllerMode mode) {
        return mode == ControllerMode.INPUT ? CHIP_INPUT : CHIP_OUTPUT;
    }

    public static Sprite dot(ControllerMode mode) {
        return mode == ControllerMode.INPUT ? DOT_INPUT : DOT_OUTPUT;
    }

    public static void swatch(GuiGraphics context, DyeColor color, int x, int y) {
        blit(context, 90 + 10 * color.ordinal(), 277, 8, 8, x, y, 8);
    }

    /** An item at half size, for headers. */
    public static void smallItem(GuiGraphics context, ItemStack stack, int x, int y) {
        context.pose().pushPose();
        context.pose().translate(x, y, 0);
        context.pose().scale(0.5F, 0.5F, 1);
        context.renderFakeItem(stack, 0, 0);
        context.pose().popPose();
    }

    /** The line under a title. */
    public static void divider(GuiGraphics context, int x, int y, int width) {
        context.fill(x, y, x + width, y + 1, 0xFF8B8B8B);
        context.fill(x, y + 1, x + width, y + 2, 0xFFFFFFFF);
    }

    /** A sunken area, such as the one behind a list. */
    public static void inset(GuiGraphics context, int x, int y, int width, int height, int color) {
        context.fill(x, y, x + width, y + height, 0xFF373737);
        context.fill(x + 1, y + 1, x + width, y + height, 0xFFFFFFFF);
        context.fill(x + 1, y + 1, x + width - 1, y + height - 1, color);
    }

    /** A sunken bar that fills from the left with energy. */
    public static void energyBar(GuiGraphics context, int left, int top, int width, int height, long stored, long capacity) {
        int bottom = top + height;
        int filled = (int) Math.round(Math.min(1, (double) stored / Math.max(1, capacity)) * (width - 2));
        if (stored > 0) filled = Math.max(1, filled);
        inset(context, left, top, width, height, 0xFF1E1E22);
        context.fillGradient(left + 1, top + 1, left + 1 + filled, bottom - 1, 0xFFD8321C, 0xFF8E0F05);
    }

    public static void draw(GuiGraphics context, Sprite sprite, int x, int y) {
        blit(context, sprite.u(), sprite.v(), sprite.width(), sprite.height(), x, y, sprite.height());
    }

    /** The left part of a sprite, for bars that fill. */
    public static void drawPart(GuiGraphics context, Sprite sprite, int x, int y, int width) {
        if (width > 0) blit(context, sprite.u(), sprite.v(), width, sprite.height(), x, y, sprite.height());
    }

    public static void drawStretched(GuiGraphics context, Sprite sprite, int x, int y, int height) {
        blit(context, sprite.u(), sprite.v(), sprite.width(), 2, x, y, 2);
        blit(context, sprite.u(), sprite.v() + 2, sprite.width(), sprite.height() - 4, x, y + 2, height - 4);
        blit(context, sprite.u(), sprite.v() + sprite.height() - 2, sprite.width(), 2, x, y + height - 2, 2);
    }

    public static void text(GuiGraphics context, Component text, int x, int y, int color) {
        context.drawString(font(), text, x, y, color, false);
    }

    public static void text(GuiGraphics context, String text, int x, int y, int color) {
        context.drawString(font(), text, x, y, color, false);
    }

    public static void textRight(GuiGraphics context, String text, int right, int y, int color) {
        text(context, text, right - font().width(text), y, color);
    }

    public static String fit(String text, int width) {
        Font font = font();
        return font.width(text) <= width ? text : font.plainSubstrByWidth(text, width - font.width("...")) + "...";
    }

    public static Font font() {
        return Minecraft.getInstance().font;
    }

    private static void blit(GuiGraphics context, int u, int v, int width, int height, int x, int y, int drawnHeight) {
        RenderSystem.enableBlend();
        context.blit(SHEET, x, y, width, drawnHeight, u, v, width, height, SHEET_WIDTH, SHEET_HEIGHT);
    }
}
