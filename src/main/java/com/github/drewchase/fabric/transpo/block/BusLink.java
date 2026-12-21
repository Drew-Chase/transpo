package com.github.drewchase.fabric.transpo.block;

import net.minecraft.util.StringRepresentable;
import org.jetbrains.annotations.NotNull;

/**
 * What a bus side visually joins: nothing, another bus (smooth pipe), or an endpoint whose flare shows the side's mode.
 * A side set to off beside a storage draws nothing, but it keeps the hub showing (no straight run), so the bus reads
 * as configurable.
 * Controller sides show the way cargo flows: an Input controller takes from the line (push), an Output one feeds it (pull).
 */
public enum BusLink implements StringRepresentable {
    NONE("none"),
    PIPE("pipe"),
    OFF("off"),
    PULL("pull"),
    PUSH("push");

    private final String name;

    BusLink(String name) {
        this.name = name;
    }

    @Override
    public @NotNull String getSerializedName() {
        return name;
    }
}
