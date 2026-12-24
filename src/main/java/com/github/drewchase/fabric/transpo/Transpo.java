package com.github.drewchase.fabric.transpo;

import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class Transpo {
    public static final String MOD_ID = "transpo";

    // This logger is used to write text to the console and the log file.
    // It is considered best practice to use your mod id as the logger's name.
    // That way, it's clear which mod wrote info, warnings, and errors.
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    private Transpo() {
    }

    public static ResourceLocation id(String path) {
        return id(MOD_ID, path);
    }

    /** An ID of Minecraft itself. */
    public static ResourceLocation vanilla(String path) {
        return id("minecraft", path);
    }

    private static ResourceLocation id(String namespace, String path) {
        //? if >=1.21 {
        /*return ResourceLocation.fromNamespaceAndPath(namespace, path);
        *///?} else
        return new ResourceLocation(namespace, path);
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
