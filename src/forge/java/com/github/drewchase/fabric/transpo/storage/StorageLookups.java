package com.github.drewchase.fabric.transpo.storage;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
//? if neoforge && >=1.20.3 {
/*import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
*///?} else
import net.minecraftforge.common.capabilities.ForgeCapabilities;

/** Where {@link BlockStorages} finds the storages of this loader. */
public final class StorageLookups {
    private StorageLookups() {
    }
    //? if neoforge && >=1.20.3 {

    /*public static void listen(IEventBus bus) {
        bus.addListener((RegisterCapabilitiesEvent event) -> CapabilityLookup.SOURCES.forEach(source -> source.accept(event)));
    }

    //? if >=1.21.9 {
    /^static BlockStorages.Lookup<Storage<ItemKey>> items() {
        return new CapabilityLookup<>(Capabilities.Item.BLOCK, ResourceStorages::items, ResourceStorages.ExposedItems::new);
    }

    static BlockStorages.Lookup<Storage<FluidKey>> fluids() {
        return new CapabilityLookup<>(Capabilities.Fluid.BLOCK, ResourceStorages::fluids, ResourceStorages.ExposedFluids::new);
    }

    static BlockStorages.Lookup<EnergyStorage> energy() {
        return new CapabilityLookup<>(Capabilities.Energy.BLOCK, ResourceStorages.WrappedEnergy::new, ResourceStorages.ExposedEnergy::new);
    }
    ^///?} else {
    static BlockStorages.Lookup<Storage<ItemKey>> items() {
        return new CapabilityLookup<>(Capabilities.ItemHandler.BLOCK, HandlerItems::new, ExposedItems::new);
    }

    static BlockStorages.Lookup<Storage<FluidKey>> fluids() {
        return new CapabilityLookup<>(Capabilities.FluidHandler.BLOCK, HandlerFluids::new, ExposedFluids::new);
    }

    static BlockStorages.Lookup<EnergyStorage> energy() {
        return new CapabilityLookup<>(Capabilities.EnergyStorage.BLOCK, HandlerEnergy::new, ExposedEnergy::new);
    }
    //?}

    static void changed(Level level, BlockPos pos) {
        level.invalidateCapabilities(pos);
    }
    *///?} else {

    static BlockStorages.Lookup<Storage<ItemKey>> items() {
        return new ItemLookup();
    }

    static BlockStorages.Lookup<Storage<FluidKey>> fluids() {
        return new HandlerLookup<>("fluids", ForgeCapabilities.FLUID_HANDLER, HandlerFluids::new, ExposedFluids::new);
    }

    static BlockStorages.Lookup<EnergyStorage> energy() {
        return new HandlerLookup<>("energy", ForgeCapabilities.ENERGY, HandlerEnergy::new, ExposedEnergy::new);
    }

    /** Forge asks the block entity again. */
    static void changed(Level level, BlockPos pos) {
    }
    //?}
}
