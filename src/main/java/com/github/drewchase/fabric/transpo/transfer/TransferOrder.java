package com.github.drewchase.fabric.transpo.transfer;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

public enum TransferOrder {
    ROUND_ROBIN("round_robin", new Sprite(185, 265, 12, 9), new Sprite(199, 265, 12, 9), new Sprite(213, 265, 12, 9)),
    FILL_FIRST("fill_first", new Sprite(38, 277, 12, 8), new Sprite(52, 277, 12, 8), new Sprite(66, 277, 12, 8)),
    NEAREST_FIRST("nearest_first", new Sprite(107, 265, 12, 10), new Sprite(121, 265, 12, 10), new Sprite(135, 265, 12, 10)),
    RANDOM("random", new Sprite(149, 265, 10, 10), new Sprite(161, 265, 10, 10), new Sprite(173, 265, 10, 10));
    private final String id;
    private final Sprite icon, hoverIcon, disabledIcon;

    TransferOrder(String id, Sprite icon, Sprite hoverIcon, Sprite disabledIcon) {
        this.id = id;
        this.icon = icon;
        this.hoverIcon = hoverIcon;
        this.disabledIcon = disabledIcon;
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

    public String nameKey(){
        return "screen.transpo.transfer_order.%s.name".formatted(getId());
    }
    public String descKey(){
        return "screen.transpo.transfer_order.%s.desc".formatted(getId());
    }
    public MutableComponent displayName() {
        return Component.translatable(nameKey());
    }
    public MutableComponent description() {
        return Component.translatable(descKey());
    }
}
