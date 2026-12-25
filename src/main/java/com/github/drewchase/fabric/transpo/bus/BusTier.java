package com.github.drewchase.fabric.transpo.bus;

import net.minecraft.ChatFormatting;

import java.util.List;

public enum BusTier {
    TIER_1(ChatFormatting.WHITE),
    TIER_2(ChatFormatting.GREEN),
    TIER_3(ChatFormatting.AQUA),
    TIER_4(ChatFormatting.LIGHT_PURPLE),
    /** Only buses, cables and their core have it. */
    TIER_5(ChatFormatting.GOLD);

    /** The tiers of tanks, pumps and batteries. */
    public static final List<BusTier> OF_MACHINES = List.of(TIER_1, TIER_2, TIER_3, TIER_4);
    public static final BusTier FASTEST = TIER_5;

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
