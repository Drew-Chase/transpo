package com.github.drewchase.fabric.transpo.transfer;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import org.jetbrains.annotations.Nullable;

public enum TransferOrder {
    ROUND_ROBIN("round_robin", new Sprite(185, 265, 12, 9), new Sprite(199, 265, 12, 9), new Sprite(213, 265, 12, 9), 0x4FD1C5),
    FILL_FIRST("fill_first", new Sprite(38, 277, 12, 8), new Sprite(52, 277, 12, 8), new Sprite(66, 277, 12, 8), 0x8CD867),
    NEAREST_FIRST("nearest_first", new Sprite(107, 265, 12, 10), new Sprite(121, 265, 12, 10), new Sprite(135, 265, 12, 10), 0xB99CFF),
    RANDOM("random", new Sprite(149, 265, 10, 10), new Sprite(161, 265, 10, 10), new Sprite(173, 265, 10, 10), 0xF28CC0);
    private final String id;
    private final Sprite icon, hoverIcon, disabledIcon;
    private final int color;

    TransferOrder(String id, Sprite icon, Sprite hoverIcon, Sprite disabledIcon, int color) {
        this.id = id;
        this.icon = icon;
        this.hoverIcon = hoverIcon;
        this.disabledIcon = disabledIcon;
        this.color = color;
    }

    public String getId() {
        return id;
    }

    public Sprite getIcon() {
        return icon;
    }

    public Sprite getHoverIcon() {
        return hoverIcon;
    }

    public Sprite getDisabledIcon() {
        return disabledIcon;
    }

    public TransferOrder next() {
        return values()[(ordinal() + 1) % values().length];
    }

    public TransferOrder previous() {
        return values()[Math.floorMod(ordinal() - 1, values().length)];
    }

    public String nameKey() {
        return "screen.transpo.transfer_order.%s.name".formatted(getId());
    }

    public String descKey() {
        return "screen.transpo.transfer_order.%s.desc".formatted(getId());
    }

    public MutableComponent displayName() {
        return Component.translatable(nameKey());
    }

    public int color() {
        return this.color;
    }

    public MutableComponent description() {
        return Component.translatable(descKey());
    }

    public static TransferOrder fromId(String id) {
        for (TransferOrder order : values()) {
            if (order.getId().equals(id)) {
                return order;
            }
        }
        return null;
    }

    public static @Nullable TransferOrder fromOrdinal(int ordinal) {
        if (ordinal < 0 || ordinal >= values().length) return null;
        return values()[ordinal];
    }
}
