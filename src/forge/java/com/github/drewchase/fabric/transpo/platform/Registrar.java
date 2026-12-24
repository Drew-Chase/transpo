package com.github.drewchase.fabric.transpo.platform;

import com.github.drewchase.fabric.transpo.Transpo;
import com.github.drewchase.fabric.transpo.client.TranspoClient;
import com.github.drewchase.fabric.transpo.registry.TranspoRegistries;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.registries.RegisterEvent;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Puts our content into the registries of the game. Forge opens all of them before it asks for the content of the first
 * one, so everything is created then, and each registry gets its part when it is asked for.
 */
public final class Registrar {
    private static final Map<ResourceKey<?>, Map<ResourceLocation, Object>> WAITING = new HashMap<>();
    private static boolean started;

    private Registrar() {
    }

    public static <T, R extends T> R register(Registry<T> registry, String path, R value) {
        WAITING.computeIfAbsent(registry.key(), key -> new LinkedHashMap<>()).put(Transpo.id(path), value);
        return value;
    }

    public static CreativeModeTab.Builder tab() {
        return CreativeModeTab.builder();
    }

    static void fill(RegisterEvent event) {
        if (!started) {
            started = true;
            TranspoRegistries.register();
            if (FMLEnvironment.dist == Dist.CLIENT) TranspoClient.start();
        }
        Map<ResourceLocation, Object> content = WAITING.remove(event.getRegistryKey());
        if (content != null) content.forEach((id, value) -> add(event, id, value));
    }

    @SuppressWarnings("unchecked")
    private static <T> void add(RegisterEvent event, ResourceLocation id, Object value) {
        event.register((ResourceKey<? extends Registry<T>>) event.getRegistryKey(), id, () -> (T) value);
    }
}
