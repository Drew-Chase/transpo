package com.github.drewchase.fabric.transpo.client.ui;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.List;

/** Text, which wraps at a fixed width or at its maximum width. */
@Environment(EnvType.CLIENT)
public class LabelComponent extends BaseComponent {
    private final Font font = Minecraft.getInstance().font;
    private Component text;
    private List<FormattedCharSequence> lines = List.of();
    private int color = 0xFFFFFF;
    private int maxWidth = Integer.MAX_VALUE;
    private int lineHeight = 9;
    private boolean shadow;
    private HorizontalAlignment textAlignment = HorizontalAlignment.LEFT;

    LabelComponent(Component text) {
        this.text = text;
    }

    public LabelComponent text(Component text) {
        this.text = text;
        changed();
        return this;
    }

    public Component text() {
        return text;
    }

    public LabelComponent color(int color) {
        this.color = color;
        return this;
    }

    public LabelComponent shadow(boolean shadow) {
        this.shadow = shadow;
        return this;
    }

    public LabelComponent maxWidth(int maxWidth) {
        this.maxWidth = maxWidth;
        changed();
        return this;
    }

    public LabelComponent lineHeight(int lineHeight) {
        this.lineHeight = lineHeight;
        changed();
        return this;
    }

    public LabelComponent horizontalTextAlignment(HorizontalAlignment alignment) {
        textAlignment = alignment;
        return this;
    }

    @Override
    void measure() {
        lines = font.split(text, horizontalSizing().fitsContent() ? maxWidth : horizontalSizing().size());
        super.measure();
    }

    @Override
    protected int contentWidth() {
        int widest = 0;
        for (FormattedCharSequence line : lines) widest = Math.max(widest, font.width(line));
        return widest;
    }

    @Override
    protected int contentHeight() {
        return lines.size() * (lineHeight + 2) - 2;
    }

    @Override
    public void draw(Canvas canvas, int mouseX, int mouseY) {
        for (int i = 0; i < lines.size(); i++) {
            FormattedCharSequence line = lines.get(i);
            int left = switch (textAlignment) {
                case LEFT -> 0;
                case CENTER -> (width - font.width(line)) / 2;
                case RIGHT -> width - font.width(line);
            };
            canvas.drawString(font, line, x + left, y + i * (lineHeight + 2) + lineHeight - 9, color, shadow);
        }
    }
}
