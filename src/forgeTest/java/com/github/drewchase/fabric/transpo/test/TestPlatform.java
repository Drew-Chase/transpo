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
//? if neoforge && >=1.21.9 {
/*import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
*///?} else {
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.items.ItemHandlerHelper;
//?}
import net.minecraftforge.fml.ModList;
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

    static boolean isLoaded(String mod) {
        return ModList./*? if !(forge && >=26.1) {*/get()./*?}*/isLoaded(mod);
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

    //? if neoforge && >=1.21.9 {
    /*private static long moved(boolean real, ToLongFunction<Transaction> move) {
        try (Transaction transaction = Transaction.open(null)) {
            long moved = move.applyAsLong(transaction);
            if (real) transaction.commit();
            return moved;
        }
    }

    static long insertEnergy(ServerLevel level, BlockPos pos, Direction side, long amount, boolean real) {
        return ask(Capabilities.Energy.BLOCK, level, pos, side, energy -> moved(real, transaction -> energy.insert(amount(amount), transaction)));
    }

    static long extractEnergy(ServerLevel level, BlockPos pos, Direction side, long amount, boolean real) {
        return ask(Capabilities.Energy.BLOCK, level, pos, side, energy -> moved(real, transaction -> energy.extract(amount(amount), transaction)));
    }

    static long energy(ServerLevel level, BlockPos pos, Direction side) {
        return ask(Capabilities.Energy.BLOCK, level, pos, side, EnergyHandler::getAmountAsLong);
    }

    static long insertFluid(ServerLevel level, BlockPos pos, Direction side, Fluid fluid, long amount, boolean real) {
        return ask(Capabilities.Fluid.BLOCK, level, pos, side, tank -> moved(real, transaction -> (long) tank.insert(FluidResource.of(fluid), amount(amount / UNIT), transaction) * UNIT));
    }

    static long extractFluid(ServerLevel level, BlockPos pos, Direction side, Fluid fluid, long amount, boolean real) {
        return ask(Capabilities.Fluid.BLOCK, level, pos, side, tank -> moved(real, transaction -> (long) tank.extract(FluidResource.of(fluid), amount(amount / UNIT), transaction) * UNIT));
    }

    static long fluid(ServerLevel level, BlockPos pos, Direction side) {
        return ask(Capabilities.Fluid.BLOCK, level, pos, side, tank -> java.util.stream.IntStream.range(0, tank.size()).mapToLong(tank::getAmountAsLong).sum() * UNIT);
    }

    static long insertItem(ServerLevel level, BlockPos pos, Direction side, Item item, long amount, boolean real) {
        return ask(Capabilities.Item.BLOCK, level, pos, side, items -> moved(real, transaction -> items.insert(ItemResource.of(item), amount(amount), transaction)));
    }

    static long extractItem(ServerLevel level, BlockPos pos, Direction side, Item item, long amount, boolean real) {
        return ask(Capabilities.Item.BLOCK, level, pos, side, items -> moved(real, transaction -> items.extract(ItemResource.of(item), amount(amount), transaction)));
    }

    /^* How many of these stacks find a place for a pipe that plans first and gives each slot to one of them, as Mekanism does. *^/
    static long plan(ServerLevel level, BlockPos pos, Direction side, Item... stacks) {
        return ask(Capabilities.Item.BLOCK, level, pos, side, items -> {
            java.util.Set<Integer> taken = new java.util.HashSet<>();
            long placed = 0;
            for (Item item : stacks) {
                int size = item.getDefaultInstance().getMaxStackSize();
                for (int slot = 0; slot < items.size(); slot++) {
                    int place = slot;
                    if (taken.contains(slot) || !items.isValid(slot, ItemResource.of(item)) || moved(false, transaction -> items.insert(place, ItemResource.of(item), size, transaction)) < size) continue;
                    taken.add(slot);
                    placed++;
                    break;
                }
            }
            return placed;
        });
    }

    /^* What a pipe gets that goes over all slots once and takes everything it finds. ^/
    static long takeAll(ServerLevel level, BlockPos pos, Direction side) {
        return ask(Capabilities.Item.BLOCK, level, pos, side, items -> {
            long taken = 0;
            int slots = items.size();
            for (int slot = 0; slot < slots; slot++) {
                int place = slot;
                ItemResource item = items.getResource(slot);
                // Tried first, as NeoForge's own loops do.
                if (!item.isEmpty() && moved(false, transaction -> items.extract(place, item, Integer.MAX_VALUE, transaction)) > 0) taken += moved(true, transaction -> items.extract(place, item, Integer.MAX_VALUE, transaction));
            }
            return taken;
        });
    }

    /^* How much one slot promises for an item, without looking at those before it. ^/
    static long trySlot(ServerLevel level, BlockPos pos, Direction side, int slot, Item item, int amount) {
        return ask(Capabilities.Item.BLOCK, level, pos, side, items -> moved(false, transaction -> items.insert(slot, ItemResource.of(item), amount, transaction)));
    }

    /^* What a pipe gets of an item that plans from the last slot to the first, and then takes its plan in two steps from each. Another item counts as -1000. ^/
    static long takePlanned(ServerLevel level, BlockPos pos, Direction side, Item item) {
        return ask(Capabilities.Item.BLOCK, level, pos, side, items -> {
            java.util.Map<Integer, Integer> plan = new java.util.LinkedHashMap<>();
            for (int slot = items.size() - 1; slot >= 0; slot--) if (items.getResource(slot).is(item)) plan.put(slot, items.getAmountAsInt(slot));
            // All of it together, or nothing.
            return moved(true, transaction -> {
                long taken = 0;
                for (java.util.Map.Entry<Integer, Integer> entry : plan.entrySet()) {
                    taken += items.extract(entry.getKey(), ItemResource.of(item), 1, transaction);
                    taken += items.extract(entry.getKey(), ItemResource.of(item), entry.getValue() - 1, transaction);
                }
                return taken;
            });
        });
    }

    /^* Tries out more than fits, piece by piece, and then does it for real. ^/
    static long tryAndInsert(ServerLevel level, BlockPos pos, Direction side, Item item, int amount) {
        ask(Capabilities.Item.BLOCK, level, pos, side, items -> moved(false, transaction -> {
            int left = amount;
            for (int slot = 0; slot < items.size() && left > 0; slot++) left -= items.insert(slot, ItemResource.of(item), left, transaction);
            return amount - left;
        }));
        return insertItem(level, pos, side, item, amount, true);
    }

    static long items(ServerLevel level, BlockPos pos, Direction side) {
        return ask(Capabilities.Item.BLOCK, level, pos, side, items -> java.util.stream.IntStream.range(0, items.size()).mapToLong(items::getAmountAsLong).sum());
    }
    *///?} else {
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
        return ask(/*? if neoforge && >=1.20.3 {*//*Capabilities.FluidHandler.BLOCK*//*?} else {*/ForgeCapabilities.FLUID_HANDLER/*?}*/, level, pos, side, tank -> java.util.stream.IntStream.range(0, tank.getTanks()).mapToLong(slot -> tank.getFluidInTank(slot).getAmount()).sum() * UNIT);
    }

    static long insertItem(ServerLevel level, BlockPos pos, Direction side, Item item, long amount, boolean real) {
        return ask(/*? if neoforge && >=1.20.3 {*//*Capabilities.ItemHandler.BLOCK*//*?} else {*/ForgeCapabilities.ITEM_HANDLER/*?}*/, level, pos, side, items -> amount - ItemHandlerHelper.insertItemStacked(items, new ItemStack(item, amount(amount)), !real).getCount());
    }

    static long extractItem(ServerLevel level, BlockPos pos, Direction side, Item item, long amount, boolean real) {
        return ask(/*? if neoforge && >=1.20.3 {*//*Capabilities.ItemHandler.BLOCK*//*?} else {*/ForgeCapabilities.ITEM_HANDLER/*?}*/, level, pos, side, items -> {
            long left = amount;
            for (int slot = 0; slot < items.getSlots() && left > 0; slot++) {
                if (items.getStackInSlot(slot).is(item)) left -= items.extractItem(slot, amount(left), !real).getCount();
            }
            return amount - left;
        });
    }

    /** How many of these stacks find a place for a pipe that plans first and gives each slot to one of them, as Mekanism does. */
    static long plan(ServerLevel level, BlockPos pos, Direction side, Item... stacks) {
        return ask(/*? if neoforge && >=1.20.3 {*//*Capabilities.ItemHandler.BLOCK*//*?} else {*/ForgeCapabilities.ITEM_HANDLER/*?}*/, level, pos, side, items -> {
            java.util.Set<Integer> taken = new java.util.HashSet<>();
            long placed = 0;
            for (Item item : stacks) {
                int size = item.getDefaultInstance().getMaxStackSize();
                for (int slot = 0; slot < items.getSlots(); slot++) {
                    int place = slot;
                    if (taken.contains(slot) || !items.isItemValid(slot, new ItemStack(item, size)) || !items.insertItem(place, new ItemStack(item, size), true).isEmpty()) continue;
                    taken.add(slot);
                    placed++;
                    break;
                }
            }
            return placed;
        });
    }

    /** What a pipe gets that goes over all slots once and takes everything it finds. */
    static long takeAll(ServerLevel level, BlockPos pos, Direction side) {
        return ask(/*? if neoforge && >=1.20.3 {*//*Capabilities.ItemHandler.BLOCK*//*?} else {*/ForgeCapabilities.ITEM_HANDLER/*?}*/, level, pos, side, items -> {
            long taken = 0;
            int slots = items.getSlots();
            for (int slot = 0; slot < slots; slot++) taken += items.extractItem(slot, Integer.MAX_VALUE, false).getCount();
            return taken;
        });
    }

    /** How much one slot promises for an item, without looking at those before it. */
    static long trySlot(ServerLevel level, BlockPos pos, Direction side, int slot, Item item, int amount) {
        return ask(/*? if neoforge && >=1.20.3 {*//*Capabilities.ItemHandler.BLOCK*//*?} else {*/ForgeCapabilities.ITEM_HANDLER/*?}*/, level, pos, side, items -> amount - items.insertItem(slot, new ItemStack(item, amount), true).getCount());
    }

    /** What a pipe gets of an item that plans from the last slot to the first, and then takes its plan in two steps from each. Another item counts as -1000. */
    static long takePlanned(ServerLevel level, BlockPos pos, Direction side, Item item) {
        return ask(/*? if neoforge && >=1.20.3 {*//*Capabilities.ItemHandler.BLOCK*//*?} else {*/ForgeCapabilities.ITEM_HANDLER/*?}*/, level, pos, side, items -> {
            java.util.Map<Integer, Integer> plan = new java.util.LinkedHashMap<>();
            for (int slot = items.getSlots() - 1; slot >= 0; slot--) {
                ItemStack stack = items.extractItem(slot, Integer.MAX_VALUE, true);
                if (stack.is(item)) plan.put(slot, stack.getCount());
            }
            long taken = 0;
            for (java.util.Map.Entry<Integer, Integer> entry : plan.entrySet()) {
                for (int amount : new int[]{1, entry.getValue() - 1}) {
                    ItemStack stack = items.extractItem(entry.getKey(), amount, false);
                    taken += stack.is(item) ? stack.getCount() : -1000L * stack.getCount();
                }
            }
            return taken;
        });
    }

    /** Tries out more than fits, piece by piece, and then does it for real. */
    static long tryAndInsert(ServerLevel level, BlockPos pos, Direction side, Item item, int amount) {
        insertItem(level, pos, side, item, amount, false);
        return insertItem(level, pos, side, item, amount, true);
    }

    static long items(ServerLevel level, BlockPos pos, Direction side) {
        return ask(/*? if neoforge && >=1.20.3 {*//*Capabilities.ItemHandler.BLOCK*//*?} else {*/ForgeCapabilities.ITEM_HANDLER/*?}*/, level, pos, side, items -> java.util.stream.IntStream.range(0, items.getSlots()).mapToLong(slot -> items.getStackInSlot(slot).getCount()).sum());
    }
    //?}
}
