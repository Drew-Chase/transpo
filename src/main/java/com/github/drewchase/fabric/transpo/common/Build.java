package com.github.drewchase.fabric.transpo.common;

import org.jetbrains.annotations.Nullable;

/** Transpo for one loader and one or more versions of Minecraft. */
public interface Build {
    /** Creates and registers everything. The context is what the loader gave to the mod, such as its event bus. */
    void start(@Nullable Object context);

    /** After that on a client, where the loader starts clients separately. */
    default void startClient() {
    }

    /** The settings screen, which leads back to the given one. Both are objects, because this must not name a class of the game. */
    Object configScreen(Object parent);
}
