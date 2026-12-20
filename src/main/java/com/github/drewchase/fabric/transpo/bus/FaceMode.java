package com.github.drewchase.fabric.transpo.bus;

import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

public enum FaceMode {
    IGNORE("ignore"),
    PULL("pull"),
    PUSH("push");

    private static final FaceMode[] VALUES = values();

    private final String id;

    FaceMode(String id) {
        this.id = id;
    }

    public MutableComponent displayName() {
        return Component.translatable("screen.transpo.transfer_bus.mode." + id);
    }

    public MutableComponent description() {
        return Component.translatable("screen.transpo.transfer_bus.mode." + id + ".desc");
    }

    public static @Nullable FaceMode fromOrdinal(int ordinal) {
        return ordinal < 0 || ordinal >= VALUES.length ? null : VALUES[ordinal];
    }
}
