package com.github.drewchase.fabric.transpo.bus;

import net.minecraft.ChatFormatting;

public enum BusTier {
    TIER_1(1, 8, 20, ChatFormatting.WHITE),
    TIER_2(8, 8, 10, ChatFormatting.GREEN),
    TIER_3(64, 4, 5, ChatFormatting.AQUA),
    TIER_4(4096, 1, 1, ChatFormatting.LIGHT_PURPLE);

    private static final BusTier[] VALUES = values();

    private final int amount;
    private final int interval;
    private final int hold;
    private final ChatFormatting color;

    BusTier(int amount, int interval, int hold, ChatFormatting color) {
        this.amount = amount;
        this.interval = interval;
        this.hold = hold;
        this.color = color;
    }

    public int amount() {
        return amount;
    }

    public int interval() {
        return interval;
    }

    public int hold() {
        return hold;
    }

    public ChatFormatting color() {
        return color;
    }

    public int level() {
        return ordinal() + 1;
    }

    public double perSecond() {
        return amount * 20.0 / interval;
    }

    public double holdSeconds() {
        return hold / 20.0;
    }

    public BusTier slowest(BusTier other) {
        return ordinal() <= other.ordinal() ? this : other;
    }

    public static BusTier byOrdinal(int ordinal) {
        return VALUES[Math.min(Math.max(ordinal, 0), VALUES.length - 1)];
    }
}
