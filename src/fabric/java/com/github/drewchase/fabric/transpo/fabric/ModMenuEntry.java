package com.github.drewchase.fabric.transpo.fabric;

import com.github.drewchase.fabric.transpo.common.Builds;
import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;

/**
 * Adds the settings to Mod Menu, which is the only one to ask for this class. The factory is made at runtime, because its
 * method has a class of the game in it, which is not called the same in every version.
 */
public final class ModMenuEntry implements ModMenuApi {
    @Override
    @SuppressWarnings("rawtypes")
    public ConfigScreenFactory getModConfigScreenFactory() {
        InvocationHandler handler = (proxy, method, arguments) -> switch (method.getName()) {
            case "create" -> Builds.current().configScreen(arguments[0]);
            case "equals" -> proxy == arguments[0];
            case "hashCode" -> System.identityHashCode(proxy);
            default -> "Transpo settings";
        };
        return (ConfigScreenFactory) Proxy.newProxyInstance(ModMenuEntry.class.getClassLoader(), new Class<?>[]{ConfigScreenFactory.class}, handler);
    }
}
