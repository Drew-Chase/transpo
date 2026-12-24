package com.github.drewchase.fabric.transpo.storage;

import org.jetbrains.annotations.Nullable;

import java.util.function.Supplier;

/** One of our storages, as other mods see it. The storage is asked for every time, because it can change, as with joined tanks. */
interface Exposed<S> {
    Supplier<? extends @Nullable S> source();

    /** Null while the block shows nothing there. */
    default @Nullable S storage() {
        return source().get();
    }
}
