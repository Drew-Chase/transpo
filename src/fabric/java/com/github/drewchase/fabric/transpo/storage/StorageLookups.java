package com.github.drewchase.fabric.transpo.storage;

import com.github.drewchase.fabric.transpo.Transpo;
import net.fabricmc.fabric.api.lookup.v1.block.BlockApiLookup;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;

import java.util.function.Function;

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
        if (FabricLoader.getInstance().isModLoaded(TeamRebornEnergy.MOD_ID)) return TeamRebornEnergy.lookup();
        // No other mod has energy then, but ours still connect to each other.
        return new FabricLookup<>(BlockApiLookup.get(Transpo.id("energy"), EnergyStorage.class, Direction.class), Function.identity(), Function.identity());
    }

    /** Fabric asks the block again. */
    static void changed(Level level, BlockPos pos) {
    }
}
