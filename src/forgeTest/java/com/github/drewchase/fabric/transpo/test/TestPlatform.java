package com.github.drewchase.fabric.transpo.test;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluid;
import net.minecraftforge.common.MinecraftForge;
//? if neoforge || <1.20.2
import net.minecraftforge.common.util.FakePlayerFactory;
//? if neoforge && >=1.20.5 {
/*import net.neoforged.neoforge.event.tick.ServerTickEvent;
*///?} else
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
//? if !(forge && >=1.21.6)
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.items.ItemHandlerHelper;
import org.jetbrains.annotations.Nullable;
//? if neoforge && >=1.20.3 {
/*import net.neoforged.neoforge.capabilities.BlockCapability;
import net.neoforged.neoforge.capabilities.Capabilities;
*///?} else {
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
//?}

import java.util.function.Consumer;
import java.util.function.ToLongFunction;

/**
 * What the checks need from the loader. Its storage methods see our blocks as another mod does, through the loader's own
 * API. They return -1 if a side shows nothing. With {@code real} unset, nothing may change. Fluids are in 1/81,000 of a bucket.
 */
final class TestPlatform {
    private static final int UNIT = 81;

    private TestPlatform() {
    }

    static ServerPlayer player(ServerLevel level) {
        //? if neoforge || <1.20.2 {
        return FakePlayerFactory.getMinecraft(level);
        //?} else
        /*return player(level, new GameProfile(java.util.UUID.fromString("41C82C87-7AfB-4024-BA57-13D2C99CAE77"), "[Minecraft]"));*/
    }

    static ServerPlayer player(ServerLevel level, GameProfile profile) {
        //? if neoforge || <1.20.2 {
        return FakePlayerFactory.get(level, profile);
        //?} else
        /*return new Game.Stranger(level, profile);*/
    }

    static void beforeTick(Runnable listener) {
        //? if neoforge && >=1.20.5 {
        /*NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, ServerTickEvent.Pre.class, event -> listener.run());
        *///?} elif forge && >=1.21.6 {
        /*TickEvent.ServerTickEvent.Pre.BUS.addListener(event -> listener.run());
        *///?} else {
        MinecraftForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, TickEvent.ServerTickEvent.class, event -> {
            if (event.phase == TickEvent.Phase.START) listener.run();
        });
        //?}
    }

    /** With the new entity, after one arrived in another dimension. */
    static void changedDimension(Consumer<Entity> listener) {
        /*? if forge && >=1.21.6 {*//*EntityJoinLevelEvent.BUS.addListener(*//*?} else {*/MinecraftForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, EntityJoinLevelEvent.class, /*?}*/event -> {
            if (event.getLevel() instanceof ServerLevel level && level.dimension() != Level.OVERWORLD) listener.accept(event.getEntity());
        });
    }

    //? if neoforge && >=1.20.3 {
    /*private static <H> long ask(BlockCapability<H, @Nullable Direction> capability, ServerLevel level, BlockPos pos, @Nullable Direction side, ToLongFunction<H> question) {
        H handler = level.getCapability(capability, pos, side);
        return handler == null ? -1 : question.applyAsLong(handler);
    }
    *///?} else {
    private static <H> long ask(Capability<H> capability, ServerLevel level, BlockPos pos, @Nullable Direction side, ToLongFunction<H> question) {
        BlockEntity blockEntity = level.getBlockEntity(pos);
        H handler = blockEntity == null ? null : blockEntity.getCapability(capability, side).orElse(null);
        return handler == null ? -1 : question.applyAsLong(handler);
    }
    //?}

    private static int amount(long amount) {
        return (int) Math.min(amount, Integer.MAX_VALUE);
    }

    private static IFluidHandler.FluidAction action(boolean real) {
        return real ? IFluidHandler.FluidAction.EXECUTE : IFluidHandler.FluidAction.SIMULATE;
    }

    static long insertEnergy(ServerLevel level, BlockPos pos, Direction side, long amount, boolean real) {
        return ask(/*? if neoforge && >=1.20.3 {*//*Capabilities.EnergyStorage.BLOCK*//*?} else {*/ForgeCapabilities.ENERGY/*?}*/, level, pos, side, energy -> energy.receiveEnergy(amount(amount), !real));
    }

    static long extractEnergy(ServerLevel level, BlockPos pos, Direction side, long amount, boolean real) {
        return ask(/*? if neoforge && >=1.20.3 {*//*Capabilities.EnergyStorage.BLOCK*//*?} else {*/ForgeCapabilities.ENERGY/*?}*/, level, pos, side, energy -> energy.extractEnergy(amount(amount), !real));
    }

    static long energy(ServerLevel level, BlockPos pos, Direction side) {
        return ask(/*? if neoforge && >=1.20.3 {*//*Capabilities.EnergyStorage.BLOCK*//*?} else {*/ForgeCapabilities.ENERGY/*?}*/, level, pos, side, energy -> energy.getEnergyStored());
    }

    static long insertFluid(ServerLevel level, BlockPos pos, Direction side, Fluid fluid, long amount, boolean real) {
        return ask(/*? if neoforge && >=1.20.3 {*//*Capabilities.FluidHandler.BLOCK*//*?} else {*/ForgeCapabilities.FLUID_HANDLER/*?}*/, level, pos, side, tank -> (long) tank.fill(new FluidStack(fluid, amount(amount / UNIT)), action(real)) * UNIT);
    }

    static long extractFluid(ServerLevel level, BlockPos pos, Direction side, Fluid fluid, long amount, boolean real) {
        return ask(/*? if neoforge && >=1.20.3 {*//*Capabilities.FluidHandler.BLOCK*//*?} else {*/ForgeCapabilities.FLUID_HANDLER/*?}*/, level, pos, side, tank -> (long) tank.drain(new FluidStack(fluid, amount(amount / UNIT)), action(real)).getAmount() * UNIT);
    }

    static long fluid(ServerLevel level, BlockPos pos, Direction side) {
        return ask(/*? if neoforge && >=1.20.3 {*//*Capabilities.FluidHandler.BLOCK*//*?} else {*/ForgeCapabilities.FLUID_HANDLER/*?}*/, level, pos, side, tank -> (long) tank.getFluidInTank(0).getAmount() * UNIT);
    }

    static long insertItem(ServerLevel level, BlockPos pos, Direction side, Item item, long amount, boolean real) {
        return ask(/*? if neoforge && >=1.20.3 {*//*Capabilities.ItemHandler.BLOCK*//*?} else {*/ForgeCapabilities.ITEM_HANDLER/*?}*/, level, pos, side, items -> amount - ItemHandlerHelper.insertItemStacked(items, new ItemStack(item, amount(amount)), !real).getCount());
    }
}
