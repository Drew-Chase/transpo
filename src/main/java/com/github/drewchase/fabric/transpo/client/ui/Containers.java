package com.github.drewchase.fabric.transpo.client.ui;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

@Environment(EnvType.CLIENT)
public final class Containers {
    private Containers() {
    }

    public static FlowLayout verticalFlow(Sizing horizontal, Sizing vertical) {
        return new FlowLayout(horizontal, vertical, true);
    }

    public static FlowLayout horizontalFlow(Sizing horizontal, Sizing vertical) {
        return new FlowLayout(horizontal, vertical, false);
    }
}
