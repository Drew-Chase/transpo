package com.github.drewchase.fabric.transpo.test;

import com.github.drewchase.fabric.transpo.Transpo;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
//? if >=1.19 && (forge || <1.20.5)
import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.fml.ModList;
import org.jetbrains.annotations.Nullable;

/** What the client checks need from the loader. */
final class ClientPlatform {
    private ClientPlatform() {
    }

    static boolean hasModList() {
        return true;
    }

    /** Opens the settings the way the list of mods does. */
    static @Nullable Screen settings(@Nullable Screen parent) {
        var mod = ModList./*? if !(forge && >=26.1) {*/get()./*?}*/getModContainerById(Transpo.MOD_ID).orElseThrow();
        //? if neoforge && >=1.21 {
        /*return net.neoforged.neoforge.client.gui.IConfigScreenFactory.getForMod(mod.getModInfo()).orElseThrow().createScreen(mod, parent);
        *///?} elif neoforge && >=1.20.5 {
        /*return net.neoforged.neoforge.client.gui.IConfigScreenFactory.getForMod(mod.getModInfo()).orElseThrow().createScreen(Minecraft.getInstance(), parent);
        *///?} elif <1.19 {
        /*return net.minecraftforge.client.ConfigGuiHandler.getGuiFactoryFor(mod.getModInfo()).orElseThrow().apply(Minecraft.getInstance(), parent);
        *///?} else
        return ConfigScreenHandler.getScreenFactoryFor(mod.getModInfo()).orElseThrow().apply(Minecraft.getInstance(), parent);
    }
}
