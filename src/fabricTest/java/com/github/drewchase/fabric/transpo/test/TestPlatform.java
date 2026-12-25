package com.github.drewchase.fabric.transpo.test;

import com.mojang.authlib.GameProfile;
//? if >=1.19.4
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageView;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.material.Fluid;
import team.reborn.energy.api.EnergyStorage;

import java.util.function.Consumer;

/**
 * What the checks need from the loader. Its storage methods see our blocks as another mod does, through the loader's own
 * API. They return -1 if a side shows nothing. With {@code real} unset, nothing may change. Fluids are in 1/81,000 of a bucket.
 */
final class TestPlatform {
    private TestPlatform() {
    }

    static ServerPlayer player(ServerLevel level) {
        //? if >=1.19.4 {
        return FakePlayer.get(level);
        //?} else
        /*return player(level, new GameProfile(java.util.UUID.fromString("41C82C87-7AfB-4024-BA57-13D2C99CAE77"), "[Minecraft]"));*/
    }

    static ServerPlayer player(ServerLevel level, GameProfile profile) {
        //? if >=1.19.4 {
        return FakePlayer.get(level, profile);
        //?} else
        /*return new Game.Stranger(level, profile);*/
    }

    static boolean isLoaded(String mod) {
        return net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded(mod);
    }

    static void beforeTick(Runnable listener) {
        ServerTickEvents.START_SERVER_TICK.register(server -> listener.run());
    }

    /** With the new entity, after one arrived in another dimension. */
    static void changedDimension(Consumer<Entity> listener) {
        ServerEntityWorldChangeEvents.AFTER_ENTITY_CHANGE_WORLD.register((old, entity, from, to) -> listener.accept(entity));
    }

    static long insertEnergy(ServerLevel level, BlockPos pos, Direction side, long amount, boolean real) {
        EnergyStorage storage = EnergyStorage.SIDED.find(level, pos, side);
        if (storage == null) return -1;
        try (Transaction transaction = Transaction.openOuter()) {
            long moved = storage.insert(amount, transaction);
            if (real) transaction.commit();
            return moved;
        }
    }

    static long extractEnergy(ServerLevel level, BlockPos pos, Direction side, long amount, boolean real) {
        EnergyStorage storage = EnergyStorage.SIDED.find(level, pos, side);
        if (storage == null) return -1;
        try (Transaction transaction = Transaction.openOuter()) {
            long moved = storage.extract(amount, transaction);
            if (real) transaction.commit();
            return moved;
        }
    }

    static long energy(ServerLevel level, BlockPos pos, Direction side) {
        EnergyStorage storage = EnergyStorage.SIDED.find(level, pos, side);
        return storage == null ? -1 : storage.getAmount();
    }

    static long insertFluid(ServerLevel level, BlockPos pos, Direction side, Fluid fluid, long amount, boolean real) {
        Storage<FluidVariant> storage = FluidStorage.SIDED.find(level, pos, side);
        if (storage == null) return -1;
        try (Transaction transaction = Transaction.openOuter()) {
            long moved = storage.insert(FluidVariant.of(fluid), amount, transaction);
            if (real) transaction.commit();
            return moved;
        }
    }

    static long extractFluid(ServerLevel level, BlockPos pos, Direction side, Fluid fluid, long amount, boolean real) {
        Storage<FluidVariant> storage = FluidStorage.SIDED.find(level, pos, side);
        if (storage == null) return -1;
        try (Transaction transaction = Transaction.openOuter()) {
            long moved = storage.extract(FluidVariant.of(fluid), amount, transaction);
            if (real) transaction.commit();
            return moved;
        }
    }

    static long fluid(ServerLevel level, BlockPos pos, Direction side) {
        Storage<FluidVariant> storage = FluidStorage.SIDED.find(level, pos, side);
        if (storage == null) return -1;
        long amount = 0;
        //? if <1.19
        /*try (Transaction transaction = Transaction.openOuter()) {*/
        for (StorageView<FluidVariant> view : /*? if >=1.19 {*/storage/*?} else {*//*storage.iterable(transaction)*//*?}*/) amount += view.getAmount();
        /*? if <1.19 {*//*}*//*?}*/
        return amount;
    }

    static long extractItem(ServerLevel level, BlockPos pos, Direction side, Item item, long amount, boolean real) {
        Storage<ItemVariant> storage = ItemStorage.SIDED.find(level, pos, side);
        if (storage == null) return -1;
        try (Transaction transaction = Transaction.openOuter()) {
            long moved = storage.extract(ItemVariant.of(item), amount, transaction);
            if (real) transaction.commit();
            return moved;
        }
    }

    /** How many of these stacks find a place for a pipe that plans first and gives each slot to one of them, as Mekanism does. */
    static long plan(ServerLevel level, BlockPos pos, Direction side, Item... stacks) {
        Storage<ItemVariant> storage = ItemStorage.SIDED.find(level, pos, side);
        if (storage == null) return -1;
        long placed = 0;
        try (Transaction transaction = Transaction.openOuter()) {
            for (Item item : stacks) if (storage.insert(ItemVariant.of(item), item.getDefaultInstance().getMaxStackSize(), transaction) == item.getDefaultInstance().getMaxStackSize()) placed++;
        }
        return placed;
    }

    /** What a pipe gets that goes over all slots once and takes everything it finds. */
    static long takeAll(ServerLevel level, BlockPos pos, Direction side) {
        Storage<ItemVariant> storage = ItemStorage.SIDED.find(level, pos, side);
        if (storage == null) return -1;
        long taken = 0;
        try (Transaction transaction = Transaction.openOuter()) {
            for (StorageView<ItemVariant> view : /*? if >=1.19 {*/storage/*?} else {*//*storage.iterable(transaction)*//*?}*/) {
                if (!view.isResourceBlank()) taken += view.extract(view.getResource(), Long.MAX_VALUE, transaction);
            }
            transaction.commit();
        }
        return taken;
    }

    /** How much one slot promises for an item, without looking at those before it. */
    static long trySlot(ServerLevel level, BlockPos pos, Direction side, int slot, Item item, int amount) {
        return insertItem(level, pos, side, item, amount, false);
    }

    /** What a pipe gets of an item that plans from the last slot to the first, and then takes its plan in two steps from each. Another item counts as -1000. */
    static long takePlanned(ServerLevel level, BlockPos pos, Direction side, Item item) {
        Storage<ItemVariant> storage = ItemStorage.SIDED.find(level, pos, side);
        if (storage == null) return -1;
        long taken = 0;
        try (Transaction transaction = Transaction.openOuter()) {
            for (StorageView<ItemVariant> view : /*? if >=1.19 {*/storage/*?} else {*//*storage.iterable(transaction)*//*?}*/) {
                if (!view.getResource().isOf(item)) continue;
                taken += view.extract(ItemVariant.of(item), 1, transaction);
                taken += view.extract(ItemVariant.of(item), Long.MAX_VALUE, transaction);
            }
            transaction.commit();
        }
        return taken;
    }

    /** Tries out more than fits, piece by piece, and then does it for real. */
    static long tryAndInsert(ServerLevel level, BlockPos pos, Direction side, Item item, int amount) {
        Storage<ItemVariant> storage = ItemStorage.SIDED.find(level, pos, side);
        if (storage == null) return -1;
        try (Transaction transaction = Transaction.openOuter()) {
            long left = amount;
            for (int i = 0; i < 9 && left > 0; i++) left -= storage.insert(ItemVariant.of(item), left, transaction);
        }
        return insertItem(level, pos, side, item, amount, true);
    }

    static long items(ServerLevel level, BlockPos pos, Direction side) {
        Storage<ItemVariant> storage = ItemStorage.SIDED.find(level, pos, side);
        if (storage == null) return -1;
        long amount = 0;
        //? if <1.19
        /*try (Transaction transaction = Transaction.openOuter()) {*/
        for (StorageView<ItemVariant> view : /*? if >=1.19 {*/storage/*?} else {*//*storage.iterable(transaction)*//*?}*/) amount += view.getAmount();
        /*? if <1.19 {*//*}*//*?}*/
        return amount;
    }

    static long insertItem(ServerLevel level, BlockPos pos, Direction side, Item item, long amount, boolean real) {
        Storage<ItemVariant> storage = ItemStorage.SIDED.find(level, pos, side);
        if (storage == null) return -1;
        try (Transaction transaction = Transaction.openOuter()) {
            long moved = storage.insert(ItemVariant.of(item), amount, transaction);
            if (real) transaction.commit();
            return moved;
        }
    }
}
