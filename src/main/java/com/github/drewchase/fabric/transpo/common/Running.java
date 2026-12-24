package com.github.drewchase.fabric.transpo.common;

import java.lang.reflect.Method;

/** The loader and the version of Minecraft that are running. Found by name, because each loader only has its own classes. */
final class Running {
    static final String LOADER;
    static final String MINECRAFT;

    /** In two parts, because the build translates the full names from one loader to the other. */
    private static final String NEOFORGE = "net.neoforged" + ".fml.loading.FMLLoader", FORGE = "net.minecraftforge" + ".fml.loading.FMLLoader";

    static {
        String loader, minecraft;
        try {
            if (exists(NEOFORGE)) {
                loader = "neoforge";
                minecraft = forge(Class.forName(NEOFORGE));
            } else if (exists(FORGE)) {
                loader = "forge";
                minecraft = forge(Class.forName(FORGE));
            } else {
                loader = "fabric";
                minecraft = fabric();
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Transpo cannot tell which version of Minecraft is running", e);
        }
        LOADER = loader;
        MINECRAFT = minecraft;
    }

    private Running() {
    }

    private static boolean exists(String name) {
        try {
            Class.forName(name, false, Running.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException e) {
            return false;
        }
    }

    private static String forge(Class<?> loader) throws ReflectiveOperationException {
        Object versions;
        try {
            versions = loader.getMethod("versionInfo").invoke(null);
        } catch (NoSuchMethodException e) {
            // NeoForge from 1.21.9 on.
            versions = loader.getMethod("getVersionInfo").invoke(loader.getMethod("getCurrent").invoke(null));
        }
        return (String) versions.getClass().getMethod("mcVersion").invoke(versions);
    }

    private static String fabric() throws ReflectiveOperationException {
        Class<?> type = Class.forName("net.fabricmc.loader.api.FabricLoader");
        Object mod = type.getMethod("getModContainer", String.class).invoke(type.getMethod("getInstance").invoke(null), "minecraft");
        Object container = ((java.util.Optional<?>) mod).orElseThrow();
        Object metadata = call("net.fabricmc.loader.api.ModContainer", "getMetadata", container);
        Object version = call("net.fabricmc.loader.api.metadata.ModMetadata", "getVersion", metadata);
        return (String) call("net.fabricmc.loader.api.Version", "getFriendlyString", version);
    }

    /** Through the public type, because the classes behind it are not public. */
    private static Object call(String type, String name, Object target) throws ReflectiveOperationException {
        Method method = Class.forName(type).getMethod(name);
        return method.invoke(target);
    }
}
