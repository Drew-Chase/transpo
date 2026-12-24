package com.github.drewchase.fabric.transpo.storage;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;

/** Where {@link BlockStorages} finds the storages of this loader. */
final class StorageLookups {
    private StorageLookups() {
    }

    static BlockStorages.Lookup<Storage<ItemKey>> items() {
        return new FabricLookup<>(ItemStorage.SIDED, FabricStorages.Items::wrap, FabricStorages.Items::expose);
    }

    static BlockStorages.Lookup<Storage<FluidKey>> fluids() {
        return new FabricLookup<>(net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage.SIDED, FabricStorages.Fluids::wrap, FabricStorages.Fluids::expose);
    }

    static BlockStorages.Lookup<EnergyStorage> energy() {
        return new FabricLookup<>(team.reborn.energy.api.EnergyStorage.SIDED, FabricStorages.WrappedEnergy::wrap, FabricStorages.ExposedEnergy::expose);
    }

    /** Fabric asks the block again. */
    static void changed(Level level, BlockPos pos) {
    }
}
