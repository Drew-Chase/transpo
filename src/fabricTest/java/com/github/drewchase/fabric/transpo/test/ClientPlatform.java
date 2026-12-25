package com.github.drewchase.fabric.transpo.test;

import com.github.drewchase.fabric.transpo.Transpo;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screens.Screen;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Method;

/** What the client checks need from the loader. */
final class ClientPlatform {
    private ClientPlatform() {
    }

    /** Whether there is a list of mods with a button for settings. On Fabric, Mod Menu adds it. */
    static boolean hasModList() {
        return FabricLoader.getInstance().isModLoaded("modmenu");
    }

    /** Opens the settings the way the list of mods does. */
    static @Nullable Screen settings(@Nullable Screen parent) {
        // Its classes name those of the game differently in every version, so they cannot be used directly.
        try {
            for (Method method : Class.forName("com.terraformersmc.modmenu.ModMenu").getMethods()) {
                if (method.getName().equals("getConfigScreen")) return (Screen) method.invoke(null, Transpo.MOD_ID, parent);
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        throw new IllegalStateException("Mod Menu has no getConfigScreen");
    }
}
