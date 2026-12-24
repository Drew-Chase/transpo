package com.github.drewchase.fabric.transpo.platform;

import net.minecraftforge.fml.ModList;

/** What the loader knows about the installed mods. */
public final class Mods {
    private Mods() {
    }

    /** The name of the mod an ID belongs to, or the ID if there is none. */
    public static String name(String id) {
        return ModList./*? if !(forge && >=26.1) {*/get()./*?}*/getModContainerById(id).map(mod -> mod.getModInfo().getDisplayName()).orElse(id);
    }
}
