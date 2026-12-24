package com.github.drewchase.fabric.transpo.compat;
//? if >=1.20.5 {

/*import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import com.mojang.serialization.DynamicOps;
import org.jetbrains.annotations.Nullable;

import java.util.function.Supplier;

/^* Remembers the registries while something is saved or loaded. The data of items refers to them, but few of our methods need to know. *^/
public final class DataScope {
    private static final ThreadLocal<HolderLookup.@Nullable Provider> REGISTRIES = new ThreadLocal<>();

    private DataScope() {
    }

    public static <T> T get(HolderLookup.Provider registries, Supplier<T> action) {
        HolderLookup.Provider outer = REGISTRIES.get();
        REGISTRIES.set(registries);
        try {
            return action.get();
        } finally {
            if (outer == null) REGISTRIES.remove();
            else REGISTRIES.set(outer);
        }
    }

    public static void run(HolderLookup.Provider registries, Runnable action) {
        get(registries, () -> {
            action.run();
            return null;
        });
    }

    static DynamicOps<Tag> ops() {
        HolderLookup.Provider registries = REGISTRIES.get();
        return registries == null ? NbtOps.INSTANCE : registries.createSerializationContext(NbtOps.INSTANCE);
    }
}
*///?}
