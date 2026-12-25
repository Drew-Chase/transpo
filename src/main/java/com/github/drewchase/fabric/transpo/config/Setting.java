package com.github.drewchase.fabric.transpo.config;

import org.jetbrains.annotations.Nullable;

/**
 * One value a player can change: a whole number within a range, or a switch, which is 0 or 1. All of them are listed in
 * {@link Settings}. Reading one is as cheap as reading a field, so hot code can do it every time.
 */
public final class Setting {
    private static final String TIER = "tier_";

    private final String key;
    private final boolean toggle;
    private final boolean local;
    private final long least;
    private final long most;
    private final long fallback;
    /** What the config file of this computer says. */
    private volatile long own;
    /** What counts now: the value of the server while connected to one, otherwise {@link #own}. */
    private volatile long active;

    Setting(String key, boolean toggle, boolean local, long least, long most, long fallback) {
        this.key = key;
        this.toggle = toggle;
        this.local = local;
        this.least = least;
        this.most = most;
        this.fallback = fallback;
        own = active = fallback;
    }

    public long get() {
        return active;
    }

    public int asInt() {
        return (int) active;
    }

    /** For switches. */
    public boolean on() {
        return active != 0;
    }

    long own() {
        return own;
    }

    void setOwn(long value) {
        own = value;
    }

    void setActive(long value) {
        active = value;
    }

    /** Such as item_buses.tier_1.amount, which is also its place in the file. */
    public String key() {
        return key;
    }

    public boolean isSwitch() {
        return toggle;
    }

    /** Whether it only changes what this player sees, so a server has no say in it. */
    public boolean isLocal() {
        return local;
    }

    public long least() {
        return least;
    }

    public long most() {
        return most;
    }

    public long fallback() {
        return fallback;
    }

    public boolean allows(long value) {
        return value >= least && value <= most;
    }

    public long clamp(long value) {
        return Math.max(least, Math.min(most, value));
    }

    public String group() {
        return key.substring(0, key.indexOf('.'));
    }

    /** From 1 to 4, or 0 if it counts for all tiers. */
    public int tier() {
        int start = key.indexOf('.') + 1;
        return key.startsWith(TIER, start) ? key.charAt(start + TIER.length()) - '0' : 0;
    }

    /** The translation key of its name. Add .info for the explanation. The tiers share one. */
    public String text() {
        return "config.transpo." + group() + "." + key.substring(key.lastIndexOf('.') + 1);
    }

    /** How a value reads in commands and in the file. */
    public String format(long value) {
        return toggle ? Boolean.toString(value != 0) : Long.toString(value);
    }

    /** The value a text stands for, or null if it is none. It can still be out of range. */
    public @Nullable Long parse(String text) {
        String cleaned = text.strip();
        if (toggle) return cleaned.equalsIgnoreCase("true") ? (Long) 1L : cleaned.equalsIgnoreCase("false") ? (Long) 0L : null;
        try {
            return Long.parseLong(cleaned.replace("_", "").replace(",", ""));
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
