package com.github.drewchase.fabric.transpo.storage;

import org.jetbrains.annotations.Nullable;

import java.lang.ref.WeakReference;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Function;

/** Turns the handlers of other mods into our storages, and recognizes our own. */
abstract class WrappingLookup<S, H> implements BlockStorages.Lookup<S> {
    private final Function<H, S> wrap;
    /** Sides of a block often share a handler. They must share its wrapper too, which knows what was promised already. */
    private final Map<H, WeakReference<S>> wrappers = Collections.synchronizedMap(new WeakHashMap<>());

    WrappingLookup(Function<H, S> wrap) {
        this.wrap = wrap;
    }

    @SuppressWarnings("unchecked")
    final @Nullable S storage(@Nullable H handler) {
        if (handler == null) return null;
        if (handler instanceof Exposed<?> ours) return (S) ours.storage();
        WeakReference<S> known = wrappers.get(handler);
        S storage = known == null ? null : known.get();
        if (storage == null) wrappers.put(handler, new WeakReference<>(storage = wrap.apply(handler)));
        return storage;
    }
}
