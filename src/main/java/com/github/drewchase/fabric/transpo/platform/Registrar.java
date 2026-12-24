package com.github.drewchase.fabric.transpo.platform;

import com.github.drewchase.fabric.transpo.Transpo;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.minecraft.core.Registry;
import net.minecraft.world.item.CreativeModeTab;

/** Puts our content into the registries of the game. */
public final class Registrar {
    private Registrar() {
    }

    public static <T, R extends T> R register(Registry<T> registry, String path, R value) {
        return Registry.register(registry, Transpo.id(path), value);
    }

    public static CreativeModeTab.Builder tab() {
        return FabricItemGroup.builder();
    }
}
