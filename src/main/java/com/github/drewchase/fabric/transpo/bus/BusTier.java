package com.github.drewchase.fabric.transpo.bus;

import net.minecraft.ChatFormatting;

public enum BusTier {
    TIER_1(ChatFormatting.WHITE),
    TIER_2(ChatFormatting.GREEN),
    TIER_3(ChatFormatting.AQUA),
    TIER_4(ChatFormatting.LIGHT_PURPLE);

    private static final BusTier[] VALUES = values();

    private final ChatFormatting color;

    BusTier(ChatFormatting color) {
        this.color = color;
    }

    public ChatFormatting color() {
        return color;
    }

    public int level() {
        return ordinal() + 1;
    }

    public BusTier slowest(BusTier other) {
        return ordinal() <= other.ordinal() ? this : other;
    }

    public static BusTier byOrdinal(int ordinal) {
        return VALUES[Math.min(Math.max(ordinal, 0), VALUES.length - 1)];
    }
}
