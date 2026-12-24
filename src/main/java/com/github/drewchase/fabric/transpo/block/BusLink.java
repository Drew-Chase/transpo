package com.github.drewchase.fabric.transpo.block;

import net.minecraft.util.StringRepresentable;
import org.jetbrains.annotations.NotNull;

/**
 * What a bus side visually joins: nothing, another bus (smooth pipe), or an endpoint, which is a storage or a controller.
 * Whether an endpoint is pulled, pushed or off is not part of the block state, because that would mean 31,250 states per
 * bus. The block entity holds it.
 */
public enum BusLink implements StringRepresentable {
    NONE("none"),
    PIPE("pipe"),
    END("end");

    private final String name;

    BusLink(String name) {
        this.name = name;
    }

    @Override
    public @NotNull String getSerializedName() {
        return name;
    }
}
