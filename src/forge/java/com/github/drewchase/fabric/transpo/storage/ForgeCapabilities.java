package com.github.drewchase.fabric.transpo.storage;
//? if forge && <1.19.2 {

/*import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;

/^* Forge's capabilities by the names they have since 1.19.2. ^/
public final class ForgeCapabilities {
    public static final Capability<IItemHandler> ITEM_HANDLER = CapabilityItemHandler.ITEM_HANDLER_CAPABILITY;
    public static final Capability<IFluidHandler> FLUID_HANDLER = CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY;
    public static final Capability<IEnergyStorage> ENERGY = CapabilityEnergy.ENERGY;

    private ForgeCapabilities() {
    }
}
*///?} elif neoforge && <1.20.3 {
/*import net.minecraftforge.common.capabilities.Capability;
import net.neoforged.neoforge.common.capabilities.Capabilities;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.items.IItemHandler;

/^* NeoForge's capabilities by the names they have on Forge. ^/
public final class ForgeCapabilities {
    public static final Capability<IItemHandler> ITEM_HANDLER = Capabilities.ITEM_HANDLER;
    public static final Capability<IFluidHandler> FLUID_HANDLER = Capabilities.FLUID_HANDLER;
    public static final Capability<IEnergyStorage> ENERGY = Capabilities.ENERGY;

    private ForgeCapabilities() {
    }
}
*///?}
