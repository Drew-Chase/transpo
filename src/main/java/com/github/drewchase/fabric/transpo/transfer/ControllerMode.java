package com.github.drewchase.fabric.transpo.transfer;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.StringRepresentable;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;

public enum ControllerMode implements StringRepresentable {
    INPUT("input", 0x2350A8, 0xFFFFFF, 0xC8C8C8, new Sprite(0, 218, 52, 16), new Sprite(250, 277, 6, 8), new Sprite(33, 287, 5, 7), new Sprite(47, 287, 5, 7)),
    OUTPUT("output", 0xA35A0E, 0xFFFFFF, 0xC8C8C8, new Sprite(54, 218, 52, 16), new Sprite(0, 287, 6, 8), new Sprite(40, 287, 5, 7), new Sprite(54, 287, 5, 7));

    private final String id;
    private final int color;
    private final int activeTextColor;
    private final int inactiveTextColor;
    private final Sprite background;
    private final Sprite activeArrow;
    private final Sprite inactiveArrow;
    private final Sprite coloredArrow;


    ControllerMode(String id, int color, int activeTextColor, int inactiveTextColor, Sprite background, Sprite activeArrow, Sprite inactiveArrow, Sprite coloredArrow) {
        this.id = id;
        this.color = color;
        this.activeTextColor = activeTextColor;
        this.inactiveTextColor = inactiveTextColor;
        this.background = background;
        this.activeArrow = activeArrow;
        this.inactiveArrow = inactiveArrow;
        this.coloredArrow = coloredArrow;
    }

    public static @Nullable ControllerMode fromId(String id) {
        return Arrays.stream(values()).filter(m -> m.id.equals(id)).findFirst().orElse(null);
    }


    public String nameKey() {
        return String.format("screen.transpo.item_network_controller.%s", id);
    }

    public String descKey() {
        return String.format("screen.transpo.item_network_controller.%s.desc", id);
    }

    public MutableComponent displayName() {
        return Component.translatable(nameKey());
    }

    public MutableComponent desc() {
        return Component.translatable(descKey());
    }

    public int color() {
        return this.color;
    }

    public int activeTextColor(ControllerMode compared) {
        return this.equals(compared) ? this.activeTextColor : this.inactiveTextColor;
    }

    public Sprite background() {
        return this.background;
    }

    public Sprite activeArrow() {
        return this.activeArrow;
    }

    public Sprite inactiveArrow() {
        return this.inactiveArrow;
    }

    public Sprite coloredArrow() {
        return this.coloredArrow;
    }

    public Sprite arrow(ControllerMode compared) {
        return compared.equals(this) ? activeArrow() : inactiveArrow();
    }

    public static @Nullable ControllerMode fromOrdinal(int ordinal) {
        if (ordinal < 0 || ordinal >= values().length) return null;
        return values()[ordinal];
    }


    @Override
    public @NotNull String getSerializedName() {
        return id;
    }
}
