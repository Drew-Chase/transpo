package com.github.drewchase.fabric.transpo.platform;

import net.fabricmc.loader.api.FabricLoader;

/** What the loader knows about the installed mods. */
public final class Mods {
    private Mods() {
    }

    /** The name of the mod an ID belongs to, or the ID if there is none. */
    public static String name(String id) {
        return FabricLoader.getInstance().getModContainer(id).map(mod -> mod.getMetadata().getName()).orElse(id);
    }
}
