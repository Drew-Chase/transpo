package com.github.drewchase.fabric.transpo.block;

import net.minecraft.core.Direction;
import net.minecraft.util.StringRepresentable;
import org.jetbrains.annotations.NotNull;

/** The axis of a straight bus-to-bus run through a bus, which then draws a smooth pipe instead of its hub. */
public enum BusRun implements StringRepresentable {
    NONE("none"),
    X("x"),
    Y("y"),
    Z("z");

    private final String name;

    BusRun(String name) {
        this.name = name;
    }

    public static BusRun of(Direction.Axis axis) {
        return switch (axis) {
            case X -> X;
            case Y -> Y;
            case Z -> Z;
        };
    }

    @Override
    public @NotNull String getSerializedName() {
        return name;
    }
}
