package com.github.drewchase.fabric.transpo.storage;

import net.minecraftforge.common.capabilities.ForgeCapabilities;

/** Where {@link BlockStorages} finds the storages of this loader. */
final class StorageLookups {
    private StorageLookups() {
    }

    static BlockStorages.Lookup<Storage<ItemKey>> items() {
        return new ItemLookup();
    }

    static BlockStorages.Lookup<Storage<FluidKey>> fluids() {
        return new HandlerLookup<>("fluids", ForgeCapabilities.FLUID_HANDLER, HandlerFluids::new, ExposedFluids::new);
    }

    static BlockStorages.Lookup<EnergyStorage> energy() {
        return new HandlerLookup<>("energy", ForgeCapabilities.ENERGY, HandlerEnergy::new, ExposedEnergy::new);
    }
}
