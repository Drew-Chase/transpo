package com.github.drewchase.fabric.transpo.compat;
//? if <1.19.3 {

/*import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/^* The keys of registries by the names they have since 1.19.3. *^/
public final class Registries {
    public static final ResourceKey<Registry<Level>> DIMENSION = Registry.DIMENSION_REGISTRY;
    public static final ResourceKey<Registry<EntityType<?>>> ENTITY_TYPE = Registry.ENTITY_TYPE_REGISTRY;

    private Registries() {
    }
}
*///?}
