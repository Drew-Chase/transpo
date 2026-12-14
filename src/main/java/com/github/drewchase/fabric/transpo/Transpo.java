package com.github.drewchase.fabric.transpo;

import com.github.drewchase.fabric.transpo.registry.TranspoRegistries;
import net.fabricmc.api.ModInitializer;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class Transpo implements ModInitializer {
    public static final String MOD_ID = "transpo";

    // This logger is used to write text to the console and the log file.
    // It is considered best practice to use your mod id as the logger's name.
    // That way, it's clear which mod wrote info, warnings, and errors.
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitialize() {
        TranspoRegistries.register();

    }

    public static ResourceLocation id(String path) {
        return new ResourceLocation(MOD_ID, path);
    }
    public static void debug(String msg, Object... args)
    {
        LOGGER.debug(msg, args);
    }

    public static void info(String msg, Object... args)
    {
        LOGGER.info(msg, args);
    }

    public static void warn(String msg, Object... args)
    {
        LOGGER.warn(msg, args);
    }

    public static void error(String msg, Object... args)
    {
        LOGGER.error(msg, args);
    }
    
}
