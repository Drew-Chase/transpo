package com.github.drewchase.fabric.transpo.test;

import com.github.drewchase.fabric.transpo.block.TransferBusBlock;
import com.github.drewchase.fabric.transpo.block.entity.TankBlockEntity;
import com.github.drewchase.fabric.transpo.block.entity.TransferBusBlockEntity;
import com.github.drewchase.fabric.transpo.bus.BusSystem;
import com.github.drewchase.fabric.transpo.bus.BusTier;
import com.github.drewchase.fabric.transpo.bus.Cargo;
import com.github.drewchase.fabric.transpo.bus.EnergyTransferKind;
import com.github.drewchase.fabric.transpo.bus.FaceMode;
import com.github.drewchase.fabric.transpo.bus.FluidTransferKind;
import com.github.drewchase.fabric.transpo.bus.ItemTransferKind;
import com.github.drewchase.fabric.transpo.bus.TransferKind;
import com.github.drewchase.fabric.transpo.registry.TranspoRegistries;
import com.github.drewchase.fabric.transpo.storage.BlockStorages;
import com.github.drewchase.fabric.transpo.storage.Energy;
import com.github.drewchase.fabric.transpo.storage.FluidKey;
import com.github.drewchase.fabric.transpo.storage.FluidStorage;
import com.github.drewchase.fabric.transpo.storage.ItemKey;
import com.github.drewchase.fabric.transpo.storage.Moves;
import com.github.drewchase.fabric.transpo.storage.SimpleEnergyStorage;
import com.github.drewchase.fabric.transpo.storage.SimpleFluidStorage;
import com.github.drewchase.fabric.transpo.storage.SnapshotParticipant;
import com.github.drewchase.fabric.transpo.storage.Storage;
import com.github.drewchase.fabric.transpo.storage.Transaction;
import com.github.drewchase.fabric.transpo.transfer.Access;
import com.github.drewchase.fabric.transpo.transfer.ControllerMode;
import com.github.drewchase.fabric.transpo.transfer.Network;
import com.github.drewchase.fabric.transpo.transfer.TransferType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.Container;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;

/**
 * Pipes and cables of other mods next to ours. An enchanting table stands in for the pipe: a block with a block entity that shows no
 * storage itself. What it would do, the checks do through the loader's API, as such a pipe does every few ticks.
 */
final class PipeTests extends TestRig {
    private static final long BUCKET = FluidStorage.BUCKET;
    private static final long MUCH = 1L << 40;
    /** Every line lies along the x-axis, with the pipe in the west. */
    private static final Direction PIPE = Direction.WEST;
    private static BlockPos kept;
    /** A bus that holds what its furnace did not take back. */
    private static BlockPos returned;

    private PipeTests() {
    }

    static void build() {
        pushItems();
        pushMixed();
        nowhereToGo();
        takeItems();
        pushFluid();
        takeFluid();
        pushEnergy();
        takeEnergy();
        switchedOff();
        strangers();
        twoNetworks();
        laterPrivate();
        nothingThere();
        pipeGone();
        chestForPipe();
        chestTooSmall();
        rebuilt();
        manyKinds();
        noStacks();
        allAtOnce();
        littleRoom();
        fair();
        fairFluids();
        planned();
        lastPlace();
        wholeStep();
        picky();
        pickyAmongMany();
        longLine();
        emptied(true, false);
        emptied(false, true);
        behindOthers();
        beside(0, false, "a short line next to a long one");
        beside(4, false, "tier 5 next to a slow line");
        beside(0, true, "a line into the other half of a chest");
        besideRefused();
        sharedSlot(false);
        sharedSlot(true);
        twoSlots();
        turns();
        turnsAtOneLine(3, 4, 10, 1);
        turnsAtOneLine(3, 3, 1, 1);
        turnsInDoubleChest(true);
        turnsInDoubleChest(false);
        turnsBesideStorage();
        turnsForSeveralGoods(false);
        turnsForSeveralGoods(true);
        turnsBesideTwo();
        turnsForSingleItems(false);
        turnsForSingleItems(true);
        turnsAfterLoading();
        alwaysTooLate();
        cameBack();
        cameBackToFurnaces();
        cameBackToPipe();
        cameBackInPart();
        for (Meanwhile meanwhile : Meanwhile.values()) keepsWhatCameBack(meanwhile);
        asksOnTwoSides();
        turnsForFluids();
        wholeBuckets();
        tooLittle(4, 1, 20, 22, false);
        tooLittle(2, 6, 20, 9, false);
        tooLittle(4, 1, 5, 90, true);
        slowNextToFast();
        neverInHere();
        onlyAsks();
        pipeWaits();
        passedOn();
        for (int i = 0; i < 32; i++) leadsBack(i);
        afterStop();
        reloaded();
        inBursts(false);
        inBursts(true);
        otherBlock();
        converted();
        hopper();
        noLoop();
        keep();
    }

    /** A pipe, three buses and room for what goes behind them. Returns the bus next to the pipe. */
    private static BlockPos line(Block bus) {
        BlockPos pipe = next();
        w.setBlockAndUpdate(pipe, Blocks.ENCHANTING_TABLE.defaultBlockState());
        line(w, pipe.east(), bus, bus, bus);
        return pipe.east();
    }

    private static BlockPos end(BlockPos first) {
        return first.east(3);
    }

    private static void chest(BlockPos pos, Item item, int count) {
        w.setBlockAndUpdate(pos, Blocks.CHEST.defaultBlockState());
        for (int i = 0; i * 64 < count; i++) ((Container) w.getBlockEntity(pos)).setItem(i, new ItemStack(item, Math.min(64, count - i * 64)));
    }

    private static int count(BlockPos chest, Item item) {
        return ((Container) w.getBlockEntity(chest)).countItem(item);
    }

    private static TankBlockEntity tank(BlockPos pos, long amount) {
        w.setBlockAndUpdate(pos, TranspoRegistries.TANKS.get(1).defaultBlockState());
        TankBlockEntity tank = (TankBlockEntity) w.getBlockEntity(pos);
        if (amount > 0) Moves.insert(tank.group(), FluidKey.of(Fluids.WATER), amount);
        return tank;
    }

    private static FaceMode mode(BlockPos bus) {
        return BusSystem.get(server).mode(w, bus, PIPE);
    }

    private static <R> long waiting(BlockPos bus, TransferKind<R> kind, R resource) {
        return w.getBlockEntity(bus) instanceof TransferBusBlockEntity entity ? entity.carrier().buffer(kind, PIPE).amount(resource) : 0;
    }

    private static <R> long carried(BlockPos first, TransferKind<R> kind, R resource) {
        long sum = 0;
        for (int i = 0; i < 3; i++) {
            if (!(w.getBlockEntity(first.east(i)) instanceof TransferBusBlockEntity bus)) continue;
            for (var cargo : bus.carrier().held(kind)) if (cargo.resource().equals(resource)) sum += cargo.amount();
        }
        return sum;
    }

    /** Once in so many ticks. */
    private static void step(int ticks, Runnable action) {
        for (int i = ticks; i < 900; i += ticks) at(i, action);
    }

    private static void every(int from, int to, Runnable action) {
        for (int i = from; i < to; i++) at(i, action);
    }

    private static void pushItems() {
        BlockPos bus = line(TranspoRegistries.ITEM_TRANSFER_BUSES.get(3));
        chest(end(bus), Items.STICK, 0);
        long[] pushed = new long[1];
        eq("pipe: a line without a target takes nothing", 0, TestPlatform.insertItem(w, bus, PIPE, Items.DIRT, 10, true));
        at(1, () -> mode(w, bus.east(2), Direction.EAST, FaceMode.PUSH));
        at(30, () -> {
            eq("pipe: trying puts nothing in", 10, TestPlatform.insertItem(w, bus, PIPE, Items.DIRT, 10, false));
            eq("pipe: and leaves nothing", 0, waiting(bus, ItemTransferKind.INSTANCE, ItemKey.of(new ItemStack(Items.DIRT))));
            check("pipe: nobody set the side", mode(bus) == FaceMode.IGNORE, mode(bus));
            pushed[0] += TestPlatform.insertItem(w, bus, PIPE, Items.DIRT, 10, true);
            eq("pipe: a bus takes items", 10, pushed[0]);
        });
        at(32, () -> check("pipe: the side receives by itself", mode(bus) == FaceMode.PULL && w.getBlockEntity(bus) instanceof TransferBusBlockEntity entity && entity.carrier().isReceiving(PIPE), mode(bus)));
        every(40, 140, () -> pushed[0] += TestPlatform.insertItem(w, bus, PIPE, Items.DIRT, 4, true));
        at(300, () -> {
            check("pipe: items keep flowing", pushed[0] >= 250, pushed[0]);
            eq("pipe: every item arrives", pushed[0], count(end(bus), Items.DIRT));
        });
    }

    /** Something without a place must not stop what comes after it. */
    private static void pushMixed() {
        BlockPos bus = line(TranspoRegistries.ITEM_TRANSFER_BUSES.get(3));
        BlockPos furnace = end(bus);
        w.setBlockAndUpdate(furnace, Blocks.FURNACE.defaultBlockState());
        // From the side, a furnace only takes fuel.
        mode(w, bus.east(2), Direction.EAST, FaceMode.PUSH);
        long[] pushed = new long[2];
        every(30, 130, () -> {
            pushed[0] += TestPlatform.insertItem(w, bus, PIPE, Items.DIAMOND, 1, true);
            pushed[1] += TestPlatform.insertItem(w, bus, PIPE, Items.COAL, 1, true);
        });
        at(260, () -> {
            eq("pipe: what fits nowhere stays out", 0, pushed[0]);
            eq("pipe: a full target ends it", 64, pushed[1]);
            eq("pipe: the furnace is full", 64, count(furnace, Items.COAL));
        });
    }

    private static void nowhereToGo() {
        BlockPos bus = line(TranspoRegistries.ITEM_TRANSFER_BUSES.get(0));
        chest(end(bus), Items.STICK, 27 * 64);
        mode(w, bus.east(2), Direction.EAST, FaceMode.PUSH);
        at(30, () -> eq("pipe: full chest, nothing goes in", 0, TestPlatform.insertItem(w, bus, PIPE, Items.STICK, 64, true)));
        at(31, () -> ((Container) w.getBlockEntity(end(bus))).setItem(0, ItemStack.EMPTY));
        at(80, () -> check("pipe: with room again", TestPlatform.insertItem(w, bus, PIPE, Items.STICK, 64, true) > 0, ""));
    }

    private static void takeItems() {
        BlockPos bus = line(TranspoRegistries.ITEM_TRANSFER_BUSES.get(3));
        chest(end(bus), Items.APPLE, 1000);
        mode(w, bus.east(2), Direction.EAST, FaceMode.PULL);
        long[] taken = new long[1];
        ItemKey apple = ItemKey.of(new ItemStack(Items.APPLE));
        at(20, () -> {
            eq("pipe: only a side that pushes gives something", 0, TestPlatform.extractItem(w, bus, PIPE, Items.APPLE, 64, true));
            check("pipe: the side can push once a pipe asked", BusSystem.get(server).allows(w, bus, PIPE, ItemTransferKind.INSTANCE, FaceMode.PUSH), "");
            BusSystem.get(server).choose(w, bus, PIPE, FaceMode.PUSH);
        });
        at(60, () -> {
            eq("pipe: nothing leaves the chest before a pipe asks", 1000, count(end(bus), Items.APPLE));
            eq("pipe: a side that pushes takes nothing", 0, TestPlatform.insertItem(w, bus, PIPE, Items.APPLE, 1, true));
        });
        every(61, 260, () -> {
            long shown = TestPlatform.items(w, bus, PIPE);
            long there = waiting(bus, ItemTransferKind.INSTANCE, apple);
            if (shown != there) check("pipe: sees what there is", false, shown + " of " + there);
            eqQuiet("pipe: trying takes nothing", there, waiting(bus, ItemTransferKind.INSTANCE, apple));
            taken[0] += TestPlatform.extractItem(w, bus, PIPE, Items.APPLE, 64, true);
        });
        at(300, () -> {
            check("pipe: takes items out of a line", taken[0] >= 300, taken[0]);
            eq("pipe: no item is lost or doubled", 1000, taken[0] + count(end(bus), Items.APPLE) + carried(bus, ItemTransferKind.INSTANCE, apple) + waiting(bus, ItemTransferKind.INSTANCE, apple));
        });
        // The pipe is gone, so what waited for it stays until something else takes it.
        at(310, () -> chest(bus.relative(PIPE), Items.STICK, 0));
        at(700, () -> {
            eq("pipe: a chest in its place gets the rest", 0, waiting(bus, ItemTransferKind.INSTANCE, apple));
            eq("pipe: and still nothing is lost", 1000, taken[0] + count(end(bus), Items.APPLE) + count(bus.relative(PIPE), Items.APPLE) + carried(bus, ItemTransferKind.INSTANCE, apple));
        });
    }

    private static void eqQuiet(String name, long want, long got) {
        if (want != got) eq(name, want, got);
    }

    private static void pushFluid() {
        BlockPos bus = line(TranspoRegistries.FLUID_TRANSFER_BUSES.get(3));
        TankBlockEntity tank = tank(end(bus), 0);
        mode(w, bus.east(2), Direction.EAST, FaceMode.PUSH);
        long[] pushed = new long[1];
        at(20, () -> {
            check("pipe: a bus takes fluid", TestPlatform.insertFluid(w, bus, PIPE, Fluids.WATER, BUCKET, false) == BUCKET, "");
            eq("pipe: trying leaves no fluid", 0, waiting(bus, FluidTransferKind.INSTANCE, FluidKey.of(Fluids.WATER)));
        });
        every(21, 121, () -> pushed[0] += TestPlatform.insertFluid(w, bus, PIPE, Fluids.WATER, BUCKET / 4, true));
        at(260, () -> {
            check("pipe: fluid keeps flowing", pushed[0] >= 20 * BUCKET, pushed[0] / BUCKET);
            eq("pipe: every drop arrives", pushed[0], tank.group().getAmount());
            eq("pipe: a second fluid has no place", 0, TestPlatform.insertFluid(w, bus, PIPE, Fluids.LAVA, BUCKET, true));
        });
    }

    private static void takeFluid() {
        BlockPos bus = line(TranspoRegistries.FLUID_TRANSFER_BUSES.get(3));
        TankBlockEntity tank = tank(end(bus), 100 * BUCKET);
        mode(w, bus.east(2), Direction.EAST, FaceMode.PULL);
        mode(w, bus, PIPE, FaceMode.PUSH);
        long[] taken = new long[1];
        FluidKey water = FluidKey.of(Fluids.WATER);
        every(20, 220, () -> {
            eqQuiet("pipe: sees the fluid there is", waiting(bus, FluidTransferKind.INSTANCE, water), TestPlatform.fluid(w, bus, PIPE));
            taken[0] += TestPlatform.extractFluid(w, bus, PIPE, Fluids.WATER, BUCKET, true);
        });
        at(260, () -> {
            check("pipe: takes fluid out of a line", taken[0] >= 20 * BUCKET, taken[0] / BUCKET);
            eq("pipe: no fluid is lost or doubled", 100 * BUCKET, taken[0] + tank.group().getAmount() + carried(bus, FluidTransferKind.INSTANCE, water) + waiting(bus, FluidTransferKind.INSTANCE, water));
        });
    }

    private static void pushEnergy() {
        BlockPos bus = line(cable(1));
        SimpleEnergyStorage machine = cell(w, end(bus), 0, MUCH, true, false);
        mode(w, bus.east(2), Direction.EAST, FaceMode.PUSH);
        long rate = EnergyTransferKind.INSTANCE.amount(BusTier.TIER_1);
        long[] pushed = new long[1];
        at(20, () -> {
            eq("pipe: a cable takes one second of energy", 20 * rate, TestPlatform.insertEnergy(w, bus, PIPE, MUCH, false));
            eq("pipe: trying leaves no energy", 0, waiting(bus, EnergyTransferKind.INSTANCE, Energy.E));
        });
        every(21, 121, () -> pushed[0] += TestPlatform.insertEnergy(w, bus, PIPE, 2 * rate, true));
        at(120, () -> check("pipe: the cable keeps its rate", machine.amount >= 95 * rate && machine.amount <= 100 * rate, machine.amount));
        at(200, () -> {
            eq("pipe: all energy arrives", pushed[0], machine.amount);
            eq("pipe: none waits", 0, waiting(bus, EnergyTransferKind.INSTANCE, Energy.E));
        });
    }

    private static void takeEnergy() {
        BlockPos bus = line(cable(1));
        SimpleEnergyStorage source = cell(w, end(bus), 1_000_000, MUCH, false, true);
        mode(w, bus.east(2), Direction.EAST, FaceMode.PULL);
        mode(w, bus, PIPE, FaceMode.PUSH);
        long rate = EnergyTransferKind.INSTANCE.amount(BusTier.TIER_1);
        long[] taken = new long[1];
        at(10, () -> eq("pipe: no energy leaves before something asks", 1_000_000, source.amount));
        every(20, 220, () -> taken[0] += TestPlatform.extractEnergy(w, bus, PIPE, MUCH, true));
        at(230, () -> {
            check("pipe: takes energy at the rate of the cable", taken[0] >= 190 * rate && taken[0] <= 201 * rate, taken[0]);
            eq("pipe: no energy is lost or made", 1_000_000, taken[0] + source.amount + waiting(bus, EnergyTransferKind.INSTANCE, Energy.E));
        });
    }

    private static void switchedOff() {
        BlockPos bus = line(TranspoRegistries.ITEM_TRANSFER_BUSES.get(3));
        chest(end(bus), Items.STICK, 0);
        mode(w, bus.east(2), Direction.EAST, FaceMode.PUSH);
        at(20, () -> {
            BusSystem.get(server).choose(w, bus, PIPE, FaceMode.IGNORE);
            eq("pipe: a side that a player switched off shows nothing", -1, TestPlatform.insertItem(w, bus, PIPE, Items.DIRT, 1, true));
        });
        at(40, () -> {
            check("pipe: and stays off", mode(bus) == FaceMode.IGNORE, mode(bus));
            BusSystem.get(server).choose(w, bus, PIPE, FaceMode.PULL);
            eq("pipe: until the player sets it again", 1, TestPlatform.insertItem(w, bus, PIPE, Items.DIRT, 1, true));
        });
    }

    /** A pipe that anyone could place must not be a way into a private line. */
    private static void strangers() {
        BlockPos bus = line(TranspoRegistries.ITEM_TRANSFER_BUSES.get(3));
        chest(end(bus), Items.STICK, 0);
        mode(w, bus.east(2), Direction.EAST, FaceMode.PUSH);
        for (int i = 0; i < 3; i++) BusSystem.get(server).graph(w).setAccess(bus.east(i).asLong(), Access.of(player).withPublic(false));
        at(20, () -> {
            eq("pipe: a private line takes nothing by itself", 0, TestPlatform.insertItem(w, bus, PIPE, Items.DIRT, 1, true));
            BusSystem.get(server).choose(w, bus, PIPE, FaceMode.PULL);
        });
        at(60, () -> eq("pipe: but where a member set it", 1, TestPlatform.insertItem(w, bus, PIPE, Items.DIRT, 1, true)));
    }

    private static void pipeGone() {
        BlockPos bus = line(TranspoRegistries.ITEM_TRANSFER_BUSES.get(3));
        chest(end(bus), Items.STICK, 0);
        mode(w, bus.east(2), Direction.EAST, FaceMode.PUSH);
        at(20, () -> TestPlatform.insertItem(w, bus, PIPE, Items.DIRT, 5, true));
        at(25, () -> {
            check("pipe: receives", mode(bus) == FaceMode.PULL, mode(bus));
            w.removeBlock(bus.relative(PIPE), false);
        });
        at(100, () -> {
            check("pipe: forgets a pipe that is gone", mode(bus) == FaceMode.IGNORE, mode(bus));
            eq("pipe: after what it brought", 5, count(end(bus), Items.DIRT));
            chest(bus.relative(PIPE), Items.DIAMOND, 64);
        });
        at(160, () -> eq("pipe: so a chest there keeps its items", 64, count(bus.relative(PIPE), Items.DIAMOND)));
    }

    /** One of them is private, and that must not depend on which of them the line knows first. */
    private static void twoNetworks() {
        for (int i = 0; i < 2; i++) {
            boolean firstPublic = i == 0;
            BlockPos bus = line(TranspoRegistries.ITEM_TRANSFER_BUSES.get(3));
            Network open = net(TransferType.ITEM), closed = net(TransferType.ITEM);
            closed.set("closed", Items.REDSTONE, DyeColor.RED, false);
            controller(w, bus.east().above(), TranspoRegistries.ITEM_NETWORK_CONTROLLER_BLOCK, ControllerMode.INPUT, firstPublic ? open : closed);
            controller(w, bus.east(2).above(), TranspoRegistries.ITEM_NETWORK_CONTROLLER_BLOCK, ControllerMode.INPUT, firstPublic ? closed : open);
            chest(end(bus), Items.STICK, 0);
            mode(w, bus.east(2), Direction.EAST, FaceMode.PUSH);
            at(20, () -> eq("pipe: a line with one private network takes nothing by itself", 0, TestPlatform.insertItem(w, bus, PIPE, Items.DIRT, 1, true)));
        }
    }

    /** No player set the side, so it does not stay open when the line becomes private. */
    private static void laterPrivate() {
        BlockPos bus = line(TranspoRegistries.ITEM_TRANSFER_BUSES.get(3));
        chest(end(bus), Items.STICK, 0);
        mode(w, bus.east(2), Direction.EAST, FaceMode.PUSH);
        at(20, () -> eq("pipe: a public line takes items", 5, TestPlatform.insertItem(w, bus, PIPE, Items.DIRT, 5, true)));
        at(25, () -> {
            check("pipe: and receives", mode(bus) == FaceMode.PULL, mode(bus));
            for (int i = 0; i < 3; i++) BusSystem.get(server).graph(w).setAccess(bus.east(i).asLong(), Access.of(player).withPublic(false));
        });
        at(90, () -> eq("pipe: but not once it is private", 0, TestPlatform.insertItem(w, bus, PIPE, Items.DIRT, 5, true)));
    }

    /** Some mods name a side that they are not at. Nobody would find what they put in there. */
    private static void nothingThere() {
        BlockPos bus = line(TranspoRegistries.ITEM_TRANSFER_BUSES.get(3));
        chest(end(bus), Items.STICK, 0);
        mode(w, bus.east(2), Direction.EAST, FaceMode.PUSH);
        at(20, () -> {
            check("pipe: a side with nothing beside it takes nothing", TestPlatform.insertItem(w, bus.east(), Direction.UP, Items.DIRT, 5, true) <= 0, "");
            eq("pipe: one with a pipe does", 5, TestPlatform.insertItem(w, bus, PIPE, Items.DIRT, 5, true));
        });
    }

    /** While goods are still on their way, the player removes the pipe, or swaps it for a chest. */
    private static void chestForPipe() {
        chestForPipe(false, false, false);
        chestForPipe(true, false, false);
        chestForPipe(true, true, false);
        chestForPipe(true, false, true);
    }

    private static void chestForPipe(boolean swap, boolean water, boolean atOnce) {
        BlockPos bus = line(TranspoRegistries.ITEM_TRANSFER_BUSES.get(0));
        chest(end(bus), Items.STICK, 0);
        mode(w, bus.east(2), Direction.EAST, FaceMode.PUSH);
        ItemKey brick = ItemKey.of(new ItemStack(Items.BRICK));
        at(20, () -> eq("pipe: brings bricks", 5, TestPlatform.insertItem(w, bus, PIPE, Items.BRICK, 5, true)));
        once(() -> carried(bus, ItemTransferKind.INSTANCE, brick) == 5, 100, () -> {
            eq("pipe: they are on their way", 5, carried(bus, ItemTransferKind.INSTANCE, brick));
            // A waterlogged pipe leaves water behind.
            if (atOnce) chest(bus.relative(PIPE), Items.DIAMOND, 64);
            else if (water) w.setBlockAndUpdate(bus.relative(PIPE), Blocks.WATER.defaultBlockState());
            else w.removeBlock(bus.relative(PIPE), false);
            if (swap && !atOnce) at(now + 2, () -> chest(bus.relative(PIPE), Items.DIAMOND, 64));
            // The target fills up, and another one is there instead.
            chest(end(bus), Items.STICK, 27 * 64);
            chest(bus.east(2).above(), Items.STICK, 0);
            mode(w, bus.east(2), Direction.UP, FaceMode.PUSH);
        });
        at(600, () -> {
            if (swap) {
                // As always, goods without a place go back to where they came from.
                eq("pipe: nothing it brought is lost", 5, count(bus.east(2).above(), Items.BRICK) + count(bus.relative(PIPE), Items.BRICK));
                eq("pipe: the chest in its place keeps its items", 64, count(bus.relative(PIPE), Items.DIAMOND));
            } else {
                eq("pipe: what it brought last still arrives", 5, count(bus.east(2).above(), Items.BRICK));
            }
            check("pipe: and the side is unset again", mode(bus) == FaceMode.IGNORE && w.getBlockEntity(bus) instanceof TransferBusBlockEntity entity && !entity.carrier().isReceiving(PIPE), mode(bus));
        });
    }

    /** What waited for a pipe goes into the chest in its place, also later, when that has room. */
    private static void chestTooSmall() {
        BlockPos bus = line(TranspoRegistries.ITEM_TRANSFER_BUSES.get(3));
        chest(end(bus), Items.APPLE, 640);
        mode(w, bus.east(2), Direction.EAST, FaceMode.PULL);
        ItemKey apple = ItemKey.of(new ItemStack(Items.APPLE));
        BlockPos chest = bus.relative(PIPE);
        at(20, () -> {
            TestPlatform.extractItem(w, bus, PIPE, Items.APPLE, 1, false);
            BusSystem.get(server).choose(w, bus, PIPE, FaceMode.PUSH);
        });
        every(21, 100, () -> TestPlatform.extractItem(w, bus, PIPE, Items.APPLE, 1, false));
        long[] waited = new long[1];
        at(100, () -> {
            waited[0] = waiting(bus, ItemTransferKind.INSTANCE, apple);
            check("pipe: apples wait for it", waited[0] >= 100, waited[0]);
            chest(end(bus), Items.STICK, 0);
            chest(chest, Items.STICK, 27 * 64);
        });
        at(160, () -> {
            check("pipe: a full chest gets none of them", waiting(bus, ItemTransferKind.INSTANCE, apple) >= waited[0] && count(chest, Items.APPLE) == 0, waiting(bus, ItemTransferKind.INSTANCE, apple));
            ((Container) w.getBlockEntity(chest)).clearContent();
        });
        once(() -> now > 160 && waiting(bus, ItemTransferKind.INSTANCE, apple) == 0, 1200, () -> {
            eq("pipe: with room it gets all", 0, waiting(bus, ItemTransferKind.INSTANCE, apple));
            check("pipe: and nothing is lost", count(chest, Items.APPLE) >= waited[0], count(chest, Items.APPLE) + " of " + waited[0]);
        });
    }

    /** What a pipe asked an old bus must not lead a new one at its place anywhere. */
    private static void rebuilt() {
        BlockPos pipe = next();
        BlockPos bus = pipe.east();
        Block block = TranspoRegistries.ITEM_TRANSFER_BUSES.get(3);
        w.setBlockAndUpdate(pipe, Blocks.ENCHANTING_TABLE.defaultBlockState());
        line(w, bus, block, block, block);
        chest(end(bus), Items.STICK, 27 * 64);
        mode(w, bus.east(2), Direction.EAST, FaceMode.PUSH);
        at(20, () -> eq("pipe: the old line is full", 0, TestPlatform.insertItem(w, bus, PIPE, Items.DIRT, 5, true)));
        at(25, () -> {
            w.removeBlock(bus, false);
            w.removeBlock(bus.east(), false);
            ((Container) w.getBlockEntity(end(bus))).clearContent();
            for (int i = 0; i < 3; i++) w.setBlockAndUpdate(bus.south(i), block.defaultBlockState());
            chest(bus.south(3), Items.STICK, 0);
            mode(w, bus.south(2), Direction.SOUTH, FaceMode.PUSH);
        });
        at(60, () -> eq("pipe: the new line takes items", 5, TestPlatform.insertItem(w, bus, PIPE, Items.DIRT, 5, true)));
        at(200, () -> {
            eq("pipe: which stay on the new line", 5, count(bus.south(3), Items.DIRT));
            eq("pipe: and do not reach the old one", 0, count(end(bus), Items.DIRT));
        });
    }

    /** Several things on their way at once, from pipes that plan ahead and give every slot to one of them. */
    private static void manyKinds() {
        for (int tier = 0; tier < 5; tier++) {
            BlockPos bus = line(TranspoRegistries.ITEM_TRANSFER_BUSES.get(tier));
            String name = "pipe: tier " + (tier + 1);
            boolean small = tier < 3;
            chest(end(bus), Items.STICK, 0);
            mode(w, bus.east(2), Direction.EAST, FaceMode.PUSH);
            at(20, () -> {
                eq(name + " has a place for several kinds", 4, TestPlatform.plan(w, bus, PIPE, Items.COBBLESTONE, Items.GOLD_INGOT, Items.ENDER_PEARL, Items.IRON_SWORD));
                long tried = TestPlatform.insertItem(w, bus, PIPE, Items.COBBLESTONE, 100_000, false);
                long real = TestPlatform.insertItem(w, bus, PIPE, Items.COBBLESTONE, 100_000, true);
                eq(name + " promises what it takes", real, tried);
                check(name + " takes several stacks", real >= 8 * 64, real);
                // The higher tiers hold more than the chest.
                if (small) {
                    eq(name + " takes ten stacks", 640, real + fill(bus, Items.COBBLESTONE));
                    eq(name + " still takes something else", 64, TestPlatform.insertItem(w, bus, PIPE, Items.GOLD_INGOT, 64, true));
                }
            });
        }
    }

    /** Some loaders show nine slots, so one call does not always bring all that fits. */
    private static long fill(BlockPos bus, Item item) {
        long all = 0;
        for (int i = 0; i < 20; i++) all += TestPlatform.insertItem(w, bus, PIPE, item, 1000, true);
        return all;
    }

    /** Pipes look at every stack, so things that do not stack must not fill the bus with thousands of them. */
    private static void noStacks() {
        BlockPos bus = line(TranspoRegistries.ITEM_TRANSFER_BUSES.get(3));
        Direction[] sides = {Direction.EAST, Direction.UP, Direction.SOUTH};
        // A side takes no more of a kind than one chest has room for.
        Item[] kinds = {Items.SADDLE, Items.IRON_HORSE_ARMOR, Items.GOLDEN_HORSE_ARMOR};
        for (Direction side : sides) {
            chest(bus.east(2).relative(side), Items.STICK, 0);
            mode(w, bus.east(2), side, FaceMode.PUSH);
        }
        long[] taken = new long[1];
        at(20, () -> {
            for (int i = 0; i < 10; i++) for (Item item : kinds) taken[0] += TestPlatform.insertItem(w, bus, PIPE, item, 50, true);
            // Each kind has one place of its own.
            long more = TestPlatform.insertItem(w, bus, PIPE, Items.DIAMOND_HORSE_ARMOR, 1, true);
            eq("pipe: something else still finds a place", 1, more);
            taken[0] += more;
            check("pipe: a bus takes some 64 stacks of one", taken[0] >= 64 && taken[0] <= 72, taken[0]);
            long there = waiting(bus, ItemTransferKind.INSTANCE, ItemKey.of(new ItemStack(Items.DIAMOND_HORSE_ARMOR)));
            for (Item item : kinds) there += waiting(bus, ItemTransferKind.INSTANCE, ItemKey.of(new ItemStack(item)));
            eq("pipe: and holds them", taken[0], there);
        });
        at(300, () -> {
            int there = 0;
            for (Direction side : sides) {
                there += count(bus.east(2).relative(side), Items.DIAMOND_HORSE_ARMOR);
                for (Item item : kinds) there += count(bus.east(2).relative(side), item);
            }
            eq("pipe: all of them arrive", taken[0], there);
        });
    }

    /** A pipe that brings more of one thing than the line takes must not hold up what another one brings. */
    private static void fair() {
        BlockPos bus = line(TranspoRegistries.ITEM_TRANSFER_BUSES.get(0));
        chest(end(bus), Items.STICK, 0);
        mode(w, bus.east(2), Direction.EAST, FaceMode.PUSH);
        every(1, 200, () -> TestPlatform.insertItem(w, bus, PIPE, Items.COBBLESTONE, 64, true));
        at(60, () -> eq("pipe: gold gets in behind the cobblestone", 4, TestPlatform.insertItem(w, bus, PIPE, Items.GOLD_INGOT, 4, true)));
        at(200, () -> eq("pipe: gold does not wait until the cobblestone is gone", 4, ((Container) w.getBlockEntity(end(bus))).countItem(Items.GOLD_INGOT)));
    }

    /** The same for fluids, which have no slots. */
    private static void fairFluids() {
        BlockPos bus = line(TranspoRegistries.FLUID_TRANSFER_BUSES.get(0));
        TankBlockEntity water = tank(end(bus), 0), lava = tank(bus.east(2).above(), 0);
        // Now only lava fits in there.
        Moves.insert(lava.group(), FluidKey.of(Fluids.LAVA), BUCKET);
        mode(w, bus.east(2), Direction.EAST, FaceMode.PUSH);
        mode(w, bus.east(2), Direction.UP, FaceMode.PUSH);
        every(1, 300, () -> {
            TestPlatform.insertFluid(w, bus, PIPE, Fluids.WATER, 2 * BUCKET, true);
            TestPlatform.insertFluid(w, bus, PIPE, Fluids.LAVA, 2 * BUCKET, true);
        });
        at(300, () -> {
            check("pipe: water flows", water.group().getAmount() >= 5 * BUCKET, water.group().getAmount());
            check("pipe: and lava gets its turn as well", lava.group().getAmount() > 2 * BUCKET, lava.group().getAmount());
        });
    }

    /** The slots are known for long when a pipe takes something at last. What it planned has to be there. */
    private static void planned() {
        BlockPos bus = line(TranspoRegistries.ITEM_TRANSFER_BUSES.get(3));
        chest(end(bus), Items.APPLE, 74);
        for (int i = 2; i < 4; i++) ((Container) w.getBlockEntity(end(bus))).setItem(i, new ItemStack(Items.BRICK, i == 2 ? 64 : 10));
        mode(w, bus.east(2), Direction.EAST, FaceMode.PULL);
        mode(w, bus, PIPE, FaceMode.PUSH);
        ItemKey apple = ItemKey.of(new ItemStack(Items.APPLE)), brick = ItemKey.of(new ItemStack(Items.BRICK));
        every(20, 100, () -> TestPlatform.items(w, bus, PIPE));
        at(100, () -> {
            eq("pipe: two things wait", 148, TestPlatform.items(w, bus, PIPE));
            eq("pipe: gets what it planned", 74, TestPlatform.takePlanned(w, bus, PIPE, Items.APPLE));
            eq("pipe: all of that is gone", 0, waiting(bus, ItemTransferKind.INSTANCE, apple));
            eq("pipe: and nothing else", 74, waiting(bus, ItemTransferKind.INSTANCE, brick));
        });
        at(105, () -> eq("pipe: later it gets the rest", 74, TestPlatform.takePlanned(w, bus, PIPE, Items.BRICK)));
    }

    /** Trying it out must not change what happens then. */
    private static void lastPlace() {
        BlockPos bus = line(TranspoRegistries.ITEM_TRANSFER_BUSES.get(3));
        chest(end(bus), Items.STICK, 26 * 64);
        ((Container) w.getBlockEntity(end(bus))).setItem(26, new ItemStack(Items.COBBLESTONE, 28));
        mode(w, bus.east(2), Direction.EAST, FaceMode.PUSH);
        at(20, () -> eq("pipe: gets into the last place after trying", 36, TestPlatform.tryAndInsert(w, bus, PIPE, Items.COBBLESTONE, 64)));
    }

    /** A pipe with a filter takes only one of two things out of a line. The other one must not fill up the whole side. */
    private static void picky() {
        BlockPos bus = line(TranspoRegistries.ITEM_TRANSFER_BUSES.get(2));
        chest(end(bus), Items.COBBLESTONE, 26 * 64);
        ((Container) w.getBlockEntity(end(bus))).setItem(26, new ItemStack(Items.GOLD_INGOT, 64));
        mode(w, bus.east(2), Direction.EAST, FaceMode.PULL);
        mode(w, bus, PIPE, FaceMode.PUSH);
        long[] gold = new long[1];
        every(5, 400, () -> gold[0] += Math.max(0, TestPlatform.extractItem(w, bus, PIPE, Items.GOLD_INGOT, 64, true)));
        at(400, () -> {
            eq("pipe: a filter for gold gets all of it", 64, gold[0]);
            check("pipe: while the cobblestone waits", waiting(bus, ItemTransferKind.INSTANCE, ItemKey.of(new ItemStack(Items.COBBLESTONE))) >= 256, waiting(bus, ItemTransferKind.INSTANCE, ItemKey.of(new ItemStack(Items.COBBLESTONE))));
        });

        BlockPos fluids = line(TranspoRegistries.FLUID_TRANSFER_BUSES.get(2));
        tank(end(fluids), 500 * BUCKET);
        TankBlockEntity later = tank(fluids.east(2).above(), 0);
        // By then the water had time to fill the side.
        at(150, () -> Moves.insert(later.group(), FluidKey.of(Fluids.LAVA), 10 * BUCKET));
        mode(w, fluids.east(2), Direction.EAST, FaceMode.PULL);
        mode(w, fluids.east(2), Direction.UP, FaceMode.PULL);
        mode(w, fluids, PIPE, FaceMode.PUSH);
        long[] lava = new long[1];
        every(5, 400, () -> lava[0] += Math.max(0, TestPlatform.extractFluid(w, fluids, PIPE, Fluids.LAVA, 10 * BUCKET, true)));
        at(400, () -> eq("pipe: a filter for lava gets all of it", 10 * BUCKET, lava[0]));
    }

    /** The same with many things that the pipe does not want. */
    private static void pickyAmongMany() {
        Item[] others = {Items.COBBLESTONE, Items.DIRT, Items.GRAVEL, Items.SAND, Items.ANDESITE};
        // The slower tiers would need minutes until every place is taken.
        for (int tier = 2; tier < 4; tier++) {
            BlockPos bus = line(TranspoRegistries.ITEM_TRANSFER_BUSES.get(tier));
            chest(end(bus), Items.STICK, 0);
            Container chest = (Container) w.getBlockEntity(end(bus));
            mode(w, bus.east(2), Direction.EAST, FaceMode.PULL);
            mode(w, bus, PIPE, FaceMode.PUSH);
            long[] gold = new long[1];
            every(5, 800, () -> {
                // They never run out.
                for (int i = 0; i < 25; i++) chest.setItem(i, new ItemStack(others[i % 5], 64));
                gold[0] += Math.max(0, TestPlatform.extractItem(w, bus, PIPE, Items.GOLD_INGOT, 64, true));
            });
            String name = "pipe: tier " + (tier + 1) + ": gold gets past everything else";
            at(600, () -> {
                eq(name + ", before there is any", 0, gold[0]);
                chest.setItem(26, new ItemStack(Items.GOLD_INGOT, 16));
            });
            at(800, () -> eq(name, 16, gold[0]));
        }
    }

    /** On a long line much more is on its way than a side holds at first. Pipes at both ends still get what the line can carry. */
    private static void longLine() {
        BlockPos fluids = longLine(TranspoRegistries.FLUID_TRANSFER_BUSES.get(0), 5), items = longLine(TranspoRegistries.ITEM_TRANSFER_BUSES.get(2), 12);
        long[] water = new long[1], stone = new long[1];
        every(5, 900, () -> {
            TestPlatform.insertFluid(w, fluids, PIPE, Fluids.WATER, 10 * BUCKET, true);
            TestPlatform.insertItem(w, items, PIPE, Items.COBBLESTONE, 64, true);
            water[0] += Math.max(0, TestPlatform.extractFluid(w, fluids.east(4), Direction.EAST, Fluids.WATER, 10 * BUCKET, true));
            stone[0] += Math.max(0, TestPlatform.extractItem(w, items.east(11), Direction.EAST, Items.COBBLESTONE, 64, true));
        });
        long[] before = new long[2];
        at(600, () -> {
            before[0] = water[0];
            before[1] = stone[0];
        });
        at(900, () -> {
            double buckets = (water[0] - before[0]) / (double) BUCKET, each = (stone[0] - before[1]) / 300.0;
            check("pipe: a long line carries 37.5 buckets from pipe to pipe", buckets > 30 && buckets < 40, buckets);
            check("pipe: a long line carries 16 items per tick from pipe to pipe", each > 13 && each < 17, each);
        });
    }

    private static BlockPos longLine(Block bus, int length) {
        BlockPos first = next().east();
        w.setBlockAndUpdate(first.west(), Blocks.ENCHANTING_TABLE.defaultBlockState());
        for (int i = 0; i < length; i++) w.setBlockAndUpdate(first.east(i), bus.defaultBlockState());
        w.setBlockAndUpdate(first.east(length), Blocks.ENCHANTING_TABLE.defaultBlockState());
        mode(w, first.east(length - 1), Direction.EAST, FaceMode.PUSH);
        return first;
    }

    /** A target with little room that something empties all the time, at a long line. Either a pipe brings the goods, or the target also looks at the bus. */
    private static void emptied(boolean pipe, boolean looks) {
        BlockPos bus = longLine(TranspoRegistries.ITEM_TRANSFER_BUSES.get(2), 12), last = bus.east(11);
        chest(last.east(), Items.STICK, 26 * 64);
        Container target = (Container) w.getBlockEntity(last.east());
        if (!pipe) {
            chest(bus.west(), Items.COBBLESTONE, 27 * 64);
            mode(w, bus, PIPE, FaceMode.PULL);
        }
        long[] arrived = new long[1], before = new long[1];
        every(5, 900, () -> {
            if (pipe) TestPlatform.insertItem(w, bus, PIPE, Items.COBBLESTONE, 64, true);
            else ((Container) w.getBlockEntity(bus.west())).setItem(0, new ItemStack(Items.COBBLESTONE, 64));
            if (looks) TestPlatform.extractItem(w, last, Direction.EAST, Items.COBBLESTONE, 64, false);
            arrived[0] += target.getItem(26).getCount();
            target.setItem(26, ItemStack.EMPTY);
        });
        at(600, () -> before[0] = arrived[0]);
        at(900, () -> {
            double each = (arrived[0] - before[0]) / 300.0;
            // Without a measurement it is one stack in the 60 ticks of the way.
            check("pipe: a target that is emptied gets more and more" + (pipe ? " from a pipe" : " while it looks at the bus"), each > 4 && each < 17, each);
        });
    }

    /** The target never takes what comes first in the source, so that says nothing about how fast it is emptied. */
    private static void behindOthers() {
        BlockPos bus = longLine(TranspoRegistries.ITEM_TRANSFER_BUSES.get(2), 12), target = bus.east(12);
        // From the side only fuel gets in.
        w.setBlockAndUpdate(target, Blocks.FURNACE.defaultBlockState());
        chest(bus.west(), Items.DIRT, 64);
        mode(w, bus, PIPE, FaceMode.PULL);
        long[] arrived = new long[1], before = new long[1];
        every(5, 900, () -> {
            ((Container) w.getBlockEntity(bus.west())).setItem(1, new ItemStack(Items.COAL, 64));
            Container furnace = (Container) w.getBlockEntity(target);
            arrived[0] += furnace.getItem(1).getCount();
            furnace.setItem(1, ItemStack.EMPTY);
        });
        at(600, () -> before[0] = arrived[0]);
        at(900, () -> {
            double each = (arrived[0] - before[0]) / 300.0;
            check("pipe: coal behind dirt gets faster as well", each > 4 && each < 17, each);
        });
    }

    /** Puts 16 pearls into a chest and returns how many went out since the last time. */
    private static int refill(BlockPos chest) {
        Container source = (Container) w.getBlockEntity(chest);
        int left = source.countItem(Items.ENDER_PEARL);
        source.clearContent();
        source.setItem(0, new ItemStack(Items.ENDER_PEARL, 16));
        return 16 - left;
    }

    /** Much more is on its way on a long line than the target has room for. That must not lock out a line that comes later. */
    private static void beside(int tier, boolean doubled, String name) {
        BlockPos bus = longLine(TranspoRegistries.ITEM_TRANSFER_BUSES.get(0), 9), target = bus.east(9), near = target.east(doubled ? 2 : 1);
        chest(target, Items.STICK, 26 * 64);
        if (doubled) {
            chest(target.east(), Items.STICK, 27 * 64);
            BlockState chest = Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH);
            w.setBlockAndUpdate(target, chest.setValue(ChestBlock.TYPE, ChestType.LEFT));
            w.setBlockAndUpdate(target.east(), chest.setValue(ChestBlock.TYPE, ChestType.RIGHT));
        }
        chest(bus.west(), Items.ENDER_PEARL, 0);
        chest(near.east(), Items.ENDER_PEARL, 0);
        mode(w, bus, PIPE, FaceMode.PULL);
        w.setBlockAndUpdate(near, TranspoRegistries.ITEM_TRANSFER_BUSES.get(tier).defaultBlockState());
        mode(w, near, Direction.WEST, FaceMode.PUSH);
        long[] used = new long[1], far = new long[1], close = new long[1];
        for (int i = 5; i < 900; i++) {
            int tick = i;
            at(i, () -> {
                far[0] += refill(bus.west());
                close[0] += refill(near.east());
                if (tick == 450) {
                    mode(w, near, Direction.EAST, FaceMode.PULL);
                    used[0] = far[0] = close[0] = 0;
                }
                Container slots = (Container) w.getBlockEntity(target);
                if (tick % 4 != 0 || slots.getItem(26).isEmpty()) return;
                slots.removeItem(26, 1);
                used[0]++;
            });
        }
        at(900, () -> {
            check("pipe: " + name + " gets its share", close[0] > 25, close[0]);
            check("pipe: " + name + " leaves the other its share", far[0] > 25, far[0]);
            check("pipe: " + name + " helps the target", used[0] > 85, used[0]);
        });
    }

    /** What the target never takes must not disturb what it does take, also from a source that is much closer. */
    private static void besideRefused() {
        long[] with = steps(true), without = steps(false);
        at(900, () -> check("pipe: refused goods nearby do not slow a long line", with[0] > .7 * without[0] && with[0] > 75, with[0] + " of 192, without them " + without[0]));
    }

    /** A long line into a slot that is emptied now and then. Counts what is used from tick 516 to 900. */
    private static long[] steps(boolean refused) {
        BlockPos bus = longLine(TranspoRegistries.ITEM_TRANSFER_BUSES.get(1), 9), last = bus.east(8);
        chest(last.east(), Items.STICK, 26 * 64);
        chest(bus.west(), Items.ENDER_PEARL, 0);
        mode(w, bus, PIPE, FaceMode.PULL);
        if (refused) {
            chest(last.above(), Items.STICK, 64);
            mode(w, last, Direction.UP, FaceMode.PULL);
        }
        long[] used = new long[1];
        for (int i = 5; i < 900; i++) {
            int tick = i;
            at(i, () -> {
                refill(bus.west());
                if (tick == 516) used[0] = 0;
                if (tick % 32 == 0) used[0] += ((Container) w.getBlockEntity(last.east())).removeItemNoUpdate(26).getCount();
            });
        }
        return used;
    }

    /**
     * A slot that is emptied at once now and then, between a long line and a short one that is much faster. A furnace can have a storage of its
     * own for each side, although two of them lead to the same slot.
     */
    private static void sharedSlot(boolean furnace) {
        BlockPos bus = longLine(TranspoRegistries.ITEM_TRANSFER_BUSES.get(1), 10), target = bus.east(10), near = target.east();
        if (furnace) w.setBlockAndUpdate(target, Blocks.FURNACE.defaultBlockState());
        else chest(target, Items.STICK, 26 * 64);
        chest(bus.west(), Items.COAL, 64);
        mode(w, bus, PIPE, FaceMode.PULL);
        Block faster = TranspoRegistries.ITEM_TRANSFER_BUSES.get(2);
        line(w, near, faster, faster);
        chest(near.east(2), Items.COAL, 64);
        mode(w, near, Direction.WEST, FaceMode.PUSH);
        mode(w, near.east(), Direction.EAST, FaceMode.PULL);
        long[] sent = new long[2], before = new long[2];
        for (int i = 5; i < 900; i++) {
            int tick = i;
            at(i, () -> {
                sent[0] += refillCoal(bus.west());
                sent[1] += refillCoal(near.east(2));
                if (tick % 20 == 0) ((Container) w.getBlockEntity(target)).setItem(furnace ? 1 : 26, ItemStack.EMPTY);
            });
        }
        at(450, () -> System.arraycopy(sent, 0, before, 0, 2));
        at(900, () -> {
            long far = sent[0] - before[0], close = sent[1] - before[1];
            String name = "pipe: a slot of a " + (furnace ? "furnace" : "chest") + " gives ";
            check(name + "a fast line its share next to a long one", close > 500, close + " of 1440");
            check(name + "the long line its share as well", far > 100, far + " of 450");
        });
    }

    private static int refillCoal(BlockPos chest) {
        Container source = (Container) w.getBlockEntity(chest);
        int left = source.countItem(Items.COAL);
        source.clearContent();
        source.setItem(0, new ItemStack(Items.COAL, 64));
        return 64 - left;
    }

    /** Fluid storages of the checks, on barrels, because Forge needs a block entity. */
    private static final Map<BlockPos, Storage<FluidKey>> PLACES = new HashMap<>();

    /** Those that take nothing from the east, although they do not say so. */
    private static final Set<BlockPos> CLOSED = new HashSet<>();
    private static final Storage<FluidKey> NOTHING = new SimpleFluidStorage() {
        @Override
        public long getCapacity() {
            return 0;
        }
    };

    static void register() {
        BlockStorages.FLUIDS.register(Blocks.BARREL, (level, pos, side) -> side == Direction.EAST && CLOSED.contains(pos) ? NOTHING : PLACES.get(pos));
    }

    private static void place(BlockPos pos, Storage<FluidKey> storage) {
        PLACES.put(pos, storage);
        w.setBlockAndUpdate(pos, Blocks.BARREL.defaultBlockState());
    }

    private static SimpleFluidStorage place(BlockPos pos, long amount, long capacity) {
        return place(pos, amount, new SimpleFluidStorage() {
            @Override
            public long getCapacity() {
                return capacity;
            }
        });
    }

    private static SimpleFluidStorage place(BlockPos pos, long amount, SimpleFluidStorage storage) {
        storage.amount = amount;
        if (amount > 0) storage.fluid = FluidKey.of(Fluids.WATER);
        place(pos, storage);
        return storage;
    }

    /**
     * A line into a pipe that passes on at once what it gets: first into the same line at another place, then into a tank. So the line is
     * asked what it takes while it is trying out or filling that very pipe.
     */
    private static void leadsBack(int variant) {
        Block bus = TranspoRegistries.FLUID_TRANSFER_BUSES.get(1);
        BlockPos pipe = next().east(4).above(), side = pipe.west(), start = pipe.west(2), corner = side.above(), top = pipe.above(), back = top.above();
        long much = 100 * BUCKET;
        SimpleFluidStorage source = place(start.west(), much, much);
        SimpleFluidStorage tank = place(pipe.east(2), 0, (1L << variant % 4) * 2 * BUCKET);
        SimpleFluidStorage second = place(corner.west(), 0, (variant / 4 % 4 * 5 + 1) * BUCKET);
        PLACES.put(pipe, new Storage<FluidKey>() {
            @Override
            public long insert(FluidKey fluid, long amount, Transaction transaction) {
                Storage<FluidKey> line = BlockStorages.FLUIDS.find(w, back, Direction.EAST);
                long gone = line == null ? 0 : line.insert(fluid, amount, transaction);
                return gone + (gone < amount ? tank.insert(fluid, amount - gone, transaction) : 0);
            }

            @Override
            public long extract(FluidKey fluid, long amount, Transaction transaction) {
                return 0;
            }
        });
        w.setBlockAndUpdate(pipe, Blocks.BARREL.defaultBlockState());
        w.setBlockAndUpdate(back.east(), Blocks.ENCHANTING_TABLE.defaultBlockState());
        BlockPos[] buses = {start, side, corner, top, back};
        for (BlockPos pos : buses) w.setBlockAndUpdate(pos, bus.defaultBlockState());
        mode(w, side, Direction.EAST, FaceMode.PUSH);
        if (variant % 2 == 0) mode(w, top, Direction.DOWN, FaceMode.PUSH);
        mode(w, corner, Direction.WEST, FaceMode.PUSH);
        mode(w, start, Direction.WEST, FaceMode.PULL);
        long[] used = new long[1];
        for (int i = 5; i < 700; i++) {
            int tick = i;
            at(i, () -> {
                if (tick % (3 + variant % 5) == 0) used[0] += Moves.extract(tank, FluidKey.of(Fluids.WATER), BUCKET / 2);
                if (tick % (7 + variant * 3) == 0) used[0] += Moves.extract(second, FluidKey.of(Fluids.WATER), BUCKET);
            });
        }
        at(700, () -> {
            long there = source.amount + tank.amount + second.amount + used[0];
            for (BlockPos pos : buses) {
                if (!(w.getBlockEntity(pos) instanceof TransferBusBlockEntity entity)) continue;
                for (var cargo : entity.carrier().held(FluidTransferKind.INSTANCE)) there += cargo.amount();
                for (Direction direction : Direction.values()) there += entity.carrier().buffer(FluidTransferKind.INSTANCE, direction).amount(FluidKey.of(Fluids.WATER));
            }
            eq("pipe: a line that leads back into itself loses nothing, variant " + variant, much, there);
            check("pipe: and still delivers, variant " + variant, used[0] > 10 * BUCKET, used[0] / (double) BUCKET);
        });
    }

    /** Two lines into two slots of a machine, of which one is emptied slowly. That says nothing about the other. */
    private static void twoSlots() {
        Block bus = TranspoRegistries.ITEM_TRANSFER_BUSES.get(1);
        BlockPos fuel = longLine(bus, 3), target = fuel.east(3);
        w.setBlockAndUpdate(target, Blocks.FURNACE.defaultBlockState());
        chest(fuel.west(), Items.COAL, 64);
        mode(w, fuel, PIPE, FaceMode.PULL);
        BlockPos source = upwards(bus, target, 12);
        chest(source, Items.DIRT, 64);
        mode(w, source.below(), Direction.UP, FaceMode.PULL);
        long[] used = new long[2], before = new long[2];
        for (int i = 5; i < 900; i++) {
            int tick = i;
            at(i, () -> {
                ((Container) w.getBlockEntity(fuel.west())).setItem(0, new ItemStack(Items.COAL, 64));
                ((Container) w.getBlockEntity(source)).setItem(0, new ItemStack(Items.DIRT, 64));
                Container furnace = (Container) w.getBlockEntity(target);
                used[0] += furnace.removeItem(0, 1).getCount();
                if (tick % 8 == 0) used[1] += furnace.removeItem(1, 1).getCount();
            });
        }
        at(450, () -> System.arraycopy(used, 0, before, 0, 2));
        at(900, () -> {
            check("pipe: a slot that needs little does not slow the line into another slot", used[0] - before[0] > 360, used[0] - before[0] + " of 450");
            check("pipe: and gets what it needs", used[1] - before[1] > 50, used[1] - before[1] + " of 56");
        });
    }

    /** The line with the longest way would claim every place before it is free, and a line without hold time as soon as it is. The others must get their turn all the same. */
    private static void turns() {
        // Two lines into one slot.
        turns(true, 2, 6, 2, 8, 0, 2, 8, 4);
        turns(true, 0, 1, 2, 9, 1, 3, 10, 8);
        turns(true, 2, 1, 1, 5, 0, 1, 8, 4);
        turns(true, 1, 5, 4, 3, 0, 1, 40, 16);
        turns(true, 4, 2, 0, 11, 0, 1, 10, 8);
        // A machine that takes one now and then, so only one place becomes free at a time.
        turns(true, 4, 2, 2, 6, 0, 1, 25, 1);
        turns(true, 4, 1, 1, 3, 0, 1, 40, 1);
        // Two slots with a line for each, and a line that brings something for both.
        turns(false, 1, 3, 1, 11, 2, 3, 2, 1);
        turns(false, 1, 4, 1, 9, 1, 3, 2, 1);
        turns(false, 1, 2, 1, 12, 2, 2, 2, 1);
        turns(false, 1, 3, 1, 10, 2, 4, 8, 4);
        turns(false, 2, 6, 2, 10, 2, 6, 8, 4);
        turns(false, 1, 6, 1, 10, 1, 6, 8, 4);
    }

    /** The tiers and lengths of the line from the west, from above and from the east, and how much is taken out of each slot how often. */
    private static void turns(boolean two, int west, int westLength, int above, int aboveLength, int east, int eastLength, int every, int amount) {
        BlockPos bus = longLine(TranspoRegistries.ITEM_TRANSFER_BUSES.get(west), westLength), target = bus.east(westLength);
        chest(target, Items.STICK, 25 * 64);
        Container slots = (Container) w.getBlockEntity(target);
        // One of each always stays, so nothing else gets into its slot.
        slots.setItem(25, new ItemStack(Items.COAL));
        slots.setItem(26, new ItemStack(Items.IRON_INGOT));
        BlockPos coal = bus.west(), both = upwards(TranspoRegistries.ITEM_TRANSFER_BUSES.get(above), target, aboveLength), iron = target.east(eastLength + 1);
        for (int i = 1; i <= eastLength; i++) w.setBlockAndUpdate(target.east(i), TranspoRegistries.ITEM_TRANSFER_BUSES.get(east).defaultBlockState());
        for (BlockPos source : new BlockPos[]{coal, both, iron}) chest(source, Items.COAL, 0);
        mode(w, target.east(), Direction.WEST, FaceMode.PUSH);
        mode(w, bus, PIPE, FaceMode.PULL);
        mode(w, both.below(), Direction.UP, FaceMode.PULL);
        if (!two) mode(w, iron.west(), Direction.EAST, FaceMode.PULL);
        long[] sent = new long[4], before = new long[4];
        every(5, 900, () -> {
            sent[0] += refill(coal, 0, Items.COAL);
            sent[1] += refill(both, 0, Items.COAL);
            if (two) return;
            sent[2] += refill(both, 1, Items.IRON_INGOT);
            sent[3] += refill(iron, 0, Items.IRON_INGOT);
        });
        step(every, () -> {
            for (int slot = 25; slot < 27; slot++) slots.removeItem(slot, Math.min(amount, slots.getItem(slot).getCount() - 1));
        });
        at(450, () -> System.arraycopy(sent, 0, before, 0, 4));
        at(900, () -> {
            String name = "pipe: " + (two ? "two lines into one slot" : "three lines into two slots") + " (" + west + "/" + westLength + ", " + above + "/" + aboveLength + ", " + east + "/" + eastLength + "): ";
            double need = 450.0 * amount / every;
            share(name + "the one from the west gets a share", sent[0] - before[0], west, need);
            if (two) share(name + "the one from above gets a share", sent[1] - before[1], above, need);
            else {
                share(name + "the one from the east gets a share", sent[3] - before[3], east, need);
                share(name + "the one for both gets a share", sent[1] - before[1] + sent[2] - before[2], above, need * 2);
            }
        });
    }

    /** At least an eighth of an even part, or of what the line could bring. */
    private static void share(String name, long got, int tier, double need) {
        double even = Math.min(need / 2, 450 * new double[]{1 / 8.0, 1, 16, 4096, 4096}[tier]);
        check(name, got > even / 8, got + " of " + Math.round(even));
    }

    /** Two sources at one line, one at its far end and one at its last bus. */
    private static void turnsAtOneLine(int tier, int length, int every, int amount) {
        BlockPos bus = longLine(TranspoRegistries.ITEM_TRANSFER_BUSES.get(tier), length), target = bus.east(length), far = bus.west(), near = target.west().above();
        chest(target, Items.STICK, 26 * 64);
        for (BlockPos source : new BlockPos[]{far, near}) chest(source, Items.COAL, 0);
        mode(w, bus, PIPE, FaceMode.PULL);
        mode(w, target.west(), Direction.UP, FaceMode.PULL);
        long[] sent = new long[2];
        every(5, 900, () -> {
            sent[0] += refill(far, 0, Items.COAL);
            sent[1] += refill(near, 0, Items.COAL);
        });
        step(every, () -> ((Container) w.getBlockEntity(target)).removeItem(26, amount));
        at(450, () -> sent[0] = sent[1] = 0);
        at(900, () -> {
            String name = "pipe: two chests at one line (" + tier + "/" + length + ", " + amount + "/" + every + "): ";
            share(name + "the far one gets a share", sent[0], tier, 450.0 * amount / every);
            share(name + "the near one gets a share", sent[1], tier, 450.0 * amount / every);
        });
    }

    /** A line that also leads into a storage always has something to do, but the other line must get its turn at the machine all the same. */
    private static void turnsBesideStorage() {
        BlockPos bus = longLine(TranspoRegistries.ITEM_TRANSFER_BUSES.get(3), 3), target = bus.east(3), source = upwards(TranspoRegistries.ITEM_TRANSFER_BUSES.get(4), target, 10);
        BlockPos storage = source.below().east();
        chest(target, Items.STICK, 26 * 64);
        chest(storage, Items.COAL, 0);
        for (BlockPos from : new BlockPos[]{bus.west(), source}) chest(from, Items.COAL, 0);
        mode(w, bus, PIPE, FaceMode.PULL);
        mode(w, source.below(), Direction.UP, FaceMode.PULL);
        mode(w, source.below(), Direction.EAST, FaceMode.PUSH);
        long[] sent = new long[1];
        every(1, 900, () -> {
            sent[0] += refill(bus.west(), 0, Items.COAL);
            refill(source, 0, Items.COAL);
            Container slots = (Container) w.getBlockEntity(storage);
            for (int i = 0; i < slots.getContainerSize(); i++) slots.setItem(i, ItemStack.EMPTY);
        });
        step(8, () -> ((Container) w.getBlockEntity(target)).removeItem(26, 64));
        at(450, () -> sent[0] = 0);
        at(900, () -> share("pipe: a line gets a share next to one that also leads into a storage", sent[0], 3, 450 * 64 / 8.0));
    }

    /**
     * The room that a line leaves for the other one is not for its own next goods.
     *
     * @param both whether the other line waits with both goods, or only with those that the first one tries first
     */
    private static void turnsForSeveralGoods(boolean both) {
        BlockPos bus = longLine(TranspoRegistries.ITEM_TRANSFER_BUSES.get(4), 1), target = bus.east(), source = upwards(TranspoRegistries.ITEM_TRANSFER_BUSES.get(2), target, 3);
        chest(target, Items.STICK, 26 * 64);
        for (BlockPos from : new BlockPos[]{bus.west(), source}) chest(from, Items.COAL, 0);
        mode(w, bus, PIPE, FaceMode.PULL);
        mode(w, source.below(), Direction.UP, FaceMode.PULL);
        long[] sent = new long[1];
        every(1, 900, () -> {
            refill(bus.west(), 0, Items.COAL);
            refill(bus.west(), 1, Items.IRON_INGOT);
            sent[0] += refill(source, 0, Items.COAL);
            if (both) sent[0] += refill(source, 1, Items.IRON_INGOT);
        });
        step(10, () -> ((Container) w.getBlockEntity(target)).removeItem(26, 64));
        at(450, () -> sent[0] = 0);
        at(900, () -> share("pipe: a line with " + (both ? "two goods" : "one") + " gets a share next to a fast one with two", sent[0], 2, 450 * 64 / 10.0));
    }

    /** Two chests at one fast line must not count only what they send themselves, or they leave nothing to the other line together. */
    private static void turnsBesideTwo() {
        BlockPos bus = longLine(TranspoRegistries.ITEM_TRANSFER_BUSES.get(4), 1), target = bus.east(), source = upwards(TranspoRegistries.ITEM_TRANSFER_BUSES.get(1), target, 6);
        chest(target, Items.STICK, 26 * 64);
        BlockPos[] near = {bus.west(), bus.below()};
        for (BlockPos from : near) chest(from, Items.COAL, 0);
        chest(source, Items.COAL, 0);
        mode(w, bus, PIPE, FaceMode.PULL);
        mode(w, bus, Direction.DOWN, FaceMode.PULL);
        mode(w, source.below(), Direction.UP, FaceMode.PULL);
        long[] sent = new long[1];
        every(1, 900, () -> {
            for (BlockPos from : near) refill(from, 0, Items.COAL);
            sent[0] += refill(source, 0, Items.COAL);
        });
        step(20, () -> ((Container) w.getBlockEntity(target)).removeItem(26, 16));
        at(450, () -> sent[0] = 0);
        at(900, () -> share("pipe: a line gets a share next to two fast chests", sent[0], 1, 450 * 16 / 20.0));
    }

    /**
     * Where only one thing has room, that room stays empty while it is on its way. So a slow line must not get a turn all the time.
     *
     * @param mixed whether both have the same two things in a different order. Two that each wait with what the other one just sent must not wait for each other
     */
    private static void turnsForSingleItems(boolean mixed) {
        BlockPos bus = longLine(TranspoRegistries.ITEM_TRANSFER_BUSES.get(4), 1), target = bus.east(), source = upwards(TranspoRegistries.ITEM_TRANSFER_BUSES.get(0), target, 15);
        chest(target, Items.STICK, 26 * 64);
        for (BlockPos from : new BlockPos[]{bus.west(), source}) chest(from, Items.COAL, 0);
        mode(w, bus, PIPE, FaceMode.PULL);
        mode(w, source.below(), Direction.UP, FaceMode.PULL);
        every(1, 900, () -> {
            for (BlockPos from : new BlockPos[]{bus.west(), source}) {
                Container chest = (Container) w.getBlockEntity(from);
                chest.setItem(0, new ItemStack(mixed && from == source ? Items.IRON_PICKAXE : Items.IRON_SWORD));
                if (mixed) chest.setItem(1, new ItemStack(from == source ? Items.IRON_SWORD : Items.IRON_PICKAXE));
            }
        });
        long[] used = new long[1];
        step(12, () -> used[0] += ((Container) w.getBlockEntity(target)).removeItem(26, 1).getCount());
        at(100, () -> used[0] = 0);
        at(900, () -> check("pipe: a long line does not keep a place for a single item empty" + (mixed ? ", also with two of them" : ""), used[0] > .45 * 800 / 12, used[0] + " of " + 800 / 12));
    }

    /** What a slow line sends would find the slot full each time if a fast one could fill it again before these goods arrive. */
    private static void alwaysTooLate() {
        BlockPos bus = longLine(TranspoRegistries.ITEM_TRANSFER_BUSES.get(4), 1), target = bus.east(), source = upwards(TranspoRegistries.ITEM_TRANSFER_BUSES.get(0), target, 7);
        chest(target, Items.STICK, 26 * 64);
        for (BlockPos from : new BlockPos[]{bus.west(), source}) chest(from, Items.COAL, 27 * 64);
        mode(w, bus, PIPE, FaceMode.PULL);
        mode(w, source.below(), Direction.UP, FaceMode.PULL);
        step(40, () -> ((Container) w.getBlockEntity(target)).removeItem(26, 64));
        at(900, () -> {
            long sent = 27 * 64 - count(source, Items.COAL) - carried(source.below(), ItemTransferKind.INSTANCE, ItemKey.of(new ItemStack(Items.COAL)));
            // The first one always arrives, because the slot is still empty then.
            check("pipe: a slow line finds room again and again next to a fast one", sent > 1, sent);
        });
    }

    /** A machine of another mod with two slots. Nothing goes into its output, so what it gave cannot come back. */
    private static final class Machine<R> extends SnapshotParticipant<List<Map.Entry<R, Long>>> implements Storage<R> {
        private final long capacity;
        private final boolean output;
        /** What each slot holds, or null. */
        private List<Map.Entry<R, Long>> slots = new ArrayList<>(2);

        private Machine(long capacity, boolean output) {
            this.capacity = capacity;
            this.output = output;
            clear();
        }

        /** Returns how much was in it. */
        private long clear() {
            long amount = amount();
            slots.clear();
            slots.add(null);
            slots.add(null);
            return amount;
        }

        /** Fills the output again. Returns how much was taken out of it. */
        private long refill(List<R> goods) {
            long left = amount();
            for (int i = 0; i < 2; i++) slots.set(i, Map.entry(goods.get(i), capacity));
            return 2 * capacity - left;
        }

        private long amount(R resource) {
            return slots.stream().filter(slot -> slot != null && slot.getKey().equals(resource)).mapToLong(Map.Entry::getValue).sum();
        }

        private long amount() {
            return slots.stream().mapToLong(slot -> slot == null ? 0 : slot.getValue()).sum();
        }

        @Override
        public long insert(R resource, long maxAmount, Transaction transaction) {
            return output ? 0 : change(resource, maxAmount, true, transaction);
        }

        @Override
        public long extract(R resource, long maxAmount, Transaction transaction) {
            return change(resource, maxAmount, false, transaction);
        }

        private long change(R resource, long most, boolean in, Transaction transaction) {
            long changed = 0;
            for (int i = 0; i < 2; i++) {
                Map.Entry<R, Long> slot = slots.get(i);
                if (slot != null && !slot.getKey().equals(resource)) continue;
                long has = slot == null ? 0 : slot.getValue(), amount = Math.min(most - changed, in ? capacity - has : has);
                if (amount <= 0) continue;
                updateSnapshots(transaction);
                changed += amount;
                has += in ? amount : -amount;
                slots.set(i, has == 0 ? null : Map.entry(resource, has));
            }
            return changed;
        }

        @Override
        public Iterable<Storage.View<R>> views() {
            List<Storage.View<R>> views = new ArrayList<>();
            for (Map.Entry<R, Long> slot : slots) {
                if (slot == null) continue;
                views.add(new Storage.View<>() {
                    @Override
                    public R getResource() {
                        return slot.getKey();
                    }

                    @Override
                    public long extract(R resource, long maxAmount, Transaction transaction) {
                        return Machine.this.extract(resource, maxAmount, transaction);
                    }
                });
            }
            return views;
        }

        @Override
        protected List<Map.Entry<R, Long>> createSnapshot() {
            return new ArrayList<>(slots);
        }

        @Override
        protected void readSnapshot(List<Map.Entry<R, Long>> snapshot) {
            slots = snapshot;
        }
    }

    /**
     * A target that is emptied at once gets more than it has room for in the end. If the source does not take that back, it waits in the bus. It
     * must go first when there is room again, or new goods take every place and it piles up.
     */
    private static void cameBack() {
        cameBack("items", ItemTransferKind.INSTANCE, TranspoRegistries.ITEM_TRANSFER_BUSES, 64, List.of(ItemKey.of(new ItemStack(Items.COAL)), ItemKey.of(new ItemStack(Items.IRON_INGOT))), StorageTests::machine);
        cameBack("fluid", FluidTransferKind.INSTANCE, TranspoRegistries.FLUID_TRANSFER_BUSES, 64 * BUCKET, List.of(FluidKey.of(Fluids.WATER), FluidKey.of(Fluids.LAVA)), PipeTests::place);
    }

    private static <R> void cameBack(String name, TransferKind<R> kind, List<? extends Block> buses, long capacity, List<R> goods, BiConsumer<BlockPos, Storage<R>> place) {
        BlockPos first = longLine(buses.get(4), 5), target = first.east(5), source = upwards(buses.get(3), target, 5);
        Machine<R> machine = new Machine<>(capacity, false);
        place.accept(target, machine);
        List<Machine<R>> outputs = List.of(new Machine<>(capacity, true), new Machine<>(capacity, true));
        place.accept(first.west(), outputs.get(0));
        place.accept(source, outputs.get(1));
        mode(w, first, PIPE, FaceMode.PULL);
        mode(w, source.below(), Direction.UP, FaceMode.PULL);
        long[] sent = new long[1], used = new long[1];
        for (Machine<R> output : outputs) output.refill(goods);
        every(5, 900, () -> {
            for (Machine<R> output : outputs) sent[0] += output.refill(goods);
        });
        step(10, () -> used[0] += machine.clear());
        at(900, () -> {
            long waiting = waiting(kind, first) + waiting(kind, source.below());
            check("pipe: what came back does not pile up (" + name + ")", waiting <= 4 * capacity, waiting / (double) capacity + " slots wait");
            check("pipe: and the machine still gets enough (" + name + ")", used[0] > 100 * capacity, used[0] / capacity + " slots");
            long gone = outputs.stream().mapToLong(output -> 2 * capacity - output.amount()).sum();
            eq("pipe: and nothing is lost (" + name + ")", sent[0] + gone, used[0] + machine.amount() + held(kind, first) + held(kind, source.below()));
        });
    }

    /** What found no room and waits in a bus. */
    private static <R> long waiting(TransferKind<R> kind, BlockPos bus) {
        return w.getBlockEntity(bus) instanceof TransferBusBlockEntity entity ? entity.carrier().held(kind).stream().filter(cargo -> !cargo.moving()).mapToLong(Cargo::amount).sum() : 0;
    }

    private static <R> long held(TransferKind<R> kind, BlockPos bus) {
        return w.getBlockEntity(bus) instanceof TransferBusBlockEntity entity ? entity.carrier().held(kind).stream().mapToLong(Cargo::amount).sum() : 0;
    }

    /** The same with nothing but blocks of the game: two furnaces that give what they made into one slot of a chest. */
    private static void cameBackToFurnaces() {
        BlockPos first = longLine(TranspoRegistries.ITEM_TRANSFER_BUSES.get(4), 4), target = first.east(4), above = upwards(TranspoRegistries.ITEM_TRANSFER_BUSES.get(1), target, 11);
        chest(target, Items.STICK, 26 * 64);
        BlockPos[] furnaces = {first.above(), above};
        for (BlockPos furnace : furnaces) {
            w.setBlockAndUpdate(furnace, Blocks.FURNACE.defaultBlockState());
            mode(w, furnace.below(), Direction.UP, FaceMode.PULL);
        }
        every(1, 900, () -> {
            for (BlockPos furnace : furnaces) refill(furnace, 2, Items.IRON_INGOT);
        });
        long[] used = new long[1];
        step(20, () -> used[0] += ((Container) w.getBlockEntity(target)).removeItem(26, 64).getCount());
        at(900, () -> {
            long waiting = 0;
            for (BlockPos furnace : furnaces) waiting += waiting(ItemTransferKind.INSTANCE, furnace.below());
            check("pipe: what comes back does not pile up below furnaces", waiting <= 64, waiting + " items wait");
            check("pipe: and still arrives", used[0] > 2000, used[0] + " of 2816");
        });
    }

    /** What a pipe of another mod brought cannot go back into it either. */
    private static void cameBackToPipe() {
        BlockPos bus = longLine(TranspoRegistries.ITEM_TRANSFER_BUSES.get(3), 5), target = bus.east(5), above = upwards(TranspoRegistries.ITEM_TRANSFER_BUSES.get(4), target, 4);
        chest(target, Items.STICK, 26 * 64);
        w.setBlockAndUpdate(above, Blocks.FURNACE.defaultBlockState());
        refill(above, 2, Items.IRON_INGOT);
        mode(w, above.below(), Direction.UP, FaceMode.PULL);
        long[] brought = new long[1], used = new long[2];
        every(5, 900, () -> {
            brought[0] += TestPlatform.insertItem(w, bus, PIPE, Items.IRON_INGOT, 64, true);
            used[1] += refill(above, 2, Items.IRON_INGOT);
        });
        step(20, () -> used[0] += ((Container) w.getBlockEntity(target)).removeItem(26, 64).getCount());
        at(900, () -> {
            long waiting = waiting(ItemTransferKind.INSTANCE, bus) + waiting(ItemTransferKind.INSTANCE, above.below()), left = waiting(bus, ItemTransferKind.INSTANCE, ItemKey.of(new ItemStack(Items.IRON_INGOT)));
            check("pipe: what a pipe brought and came back does not pile up", waiting <= 64, waiting + " items wait, " + left + " in the buffer");
            check("pipe: and still arrives beside a furnace", used[0] > 2000 && brought[0] > 100, used[0] + " of 2816, " + brought[0] + " from the pipe");
            long gone = 64 - ((Container) w.getBlockEntity(above)).getItem(2).getCount();
            eq("pipe: and nothing of both is lost", brought[0] + used[1] + gone, used[0] + count(target, Items.IRON_INGOT) + left + held(ItemTransferKind.INSTANCE, bus) + held(ItemTransferKind.INSTANCE, above.below()));
        });
    }

    /** Half a bucket came back, and by then the target only takes whole ones. It has to go together with new goods, or it would hold them up forever. */
    private static void cameBackInPart() {
        BlockPos bus = longLine(TranspoRegistries.FLUID_TRANSFER_BUSES.get(1), 5);
        boolean[] whole = new boolean[1];
        SimpleFluidStorage source = place(bus.west(), 100 * BUCKET, 0), tank = place(bus.east(5), 0, new SimpleFluidStorage() {
            @Override
            public long insert(FluidKey resource, long maxAmount, Transaction transaction) {
                return super.insert(resource, whole[0] ? maxAmount / BUCKET * BUCKET : maxAmount, transaction);
            }

            @Override
            public long getCapacity() {
                return whole[0] ? 64 * BUCKET : 2 * BUCKET;
            }
        });
        mode(w, bus, PIPE, FaceMode.PULL);
        // Before the first of it arrives.
        at(40, () -> Moves.insert(tank, FluidKey.of(Fluids.WATER), BUCKET / 2));
        at(200, () -> {
            eq("pipe: half a bucket came back", BUCKET / 2, waiting(FluidTransferKind.INSTANCE, bus));
            tank.amount = 0;
            whole[0] = true;
        });
        at(700, () -> {
            eq("pipe: a target for whole buckets still gets filled", 64 * BUCKET, tank.amount);
            eq("pipe: and none of it is lost", 98 * BUCKET, source.amount + tank.amount + held(FluidTransferKind.INSTANCE, bus) - BUCKET / 2);
        });
    }

    /** What happens to a bus while goods that came back wait in it, or are sent out again. */
    private enum Meanwhile {
        CUT, BROKEN, LOADED, CONVERTED
    }

    /** Coal finds its slot filled when it arrives. Iron still has room, and must not wait for the coal. */
    private static void keepsWhatCameBack(Meanwhile meanwhile) {
        BlockPos bus = longLine(TranspoRegistries.ITEM_TRANSFER_BUSES.get(1), 5), target = bus.east(5);
        ItemKey coal = ItemKey.of(new ItemStack(Items.COAL));
        chest(target, Items.STICK, 25 * 64);
        Container chest = (Container) w.getBlockEntity(target);
        chest.setItem(25, new ItemStack(Items.IRON_INGOT));
        Machine<ItemKey> source = new Machine<>(64, true);
        source.refill(List.of(coal, ItemKey.of(new ItemStack(Items.IRON_INGOT))));
        StorageTests.machine(bus.west(), source);
        mode(w, bus, PIPE, FaceMode.PULL);
        String name = "pipe: what came back, bus " + meanwhile.name().toLowerCase(java.util.Locale.ROOT) + ": ";
        // Before the first of it arrives.
        at(40, () -> chest.setItem(26, new ItemStack(Items.STICK, 64)));
        at(400, () -> {
            check(name + "waits in the bus", waiting(ItemTransferKind.INSTANCE, bus) > 0, waiting(ItemTransferKind.INSTANCE, bus));
            check(name + "does not hold up other goods", chest.getItem(25).getCount() == 64, chest.getItem(25));
            if (meanwhile == Meanwhile.CUT) w.removeBlock(bus.east(2), false);
        });
        at(410, () -> chest.setItem(26, ItemStack.EMPTY));
        // By now, some of it is on its way again.
        at(435, () -> {
            long there = source.amount(coal) + held(ItemTransferKind.INSTANCE, bus) + count(target, Items.COAL);
            eq(name + "is still all there", 64, there);
            if (meanwhile == Meanwhile.CUT) {
                eq(name + "nothing passes the gap", 0, count(target, Items.COAL));
                w.setBlockAndUpdate(bus.east(2), TranspoRegistries.ITEM_TRANSFER_BUSES.get(1).defaultBlockState());
            } else if (meanwhile == Meanwhile.BROKEN) {
                w.setBlockAndUpdate(bus, Blocks.AIR.defaultBlockState());
                long dropped = w.getEntitiesOfClass(ItemEntity.class, new AABB(bus).inflate(4)).stream().map(ItemEntity::getItem).filter(stack -> stack.is(Items.COAL)).mapToLong(ItemStack::getCount).sum();
                eq(name + "falls to the ground", 64, source.amount(coal) + dropped + count(target, Items.COAL));
            } else if (meanwhile == Meanwhile.LOADED) {
                TransferBusBlockEntity entity = TransferBusBlockEntity.at(w, bus);
                entity.load(Game.save(entity));
            } else {
                BusSystem.get(server).convert(w, bus, (TransferBusBlock) TranspoRegistries.ITEM_TRANSFER_BUSES.get(2), true, 64, player);
            }
        });
        if (meanwhile != Meanwhile.BROKEN) at(895, () -> {
            eq(name + "arrives once there is room", 64, count(target, Items.COAL));
            eq(name + "and nothing stays behind", 0, held(ItemTransferKind.INSTANCE, bus));
        });
    }

    /** A pipe that only asks has its turn once, also if its line leads to two sides of the same block. */
    private static void asksOnTwoSides() {
        long[] with = askedOnTwoSides(true), without = askedOnTwoSides(false);
        at(900, () -> check("pipe: a pipe that only asks at two sides does not slow a line", with[0] > .7 * without[0] && with[0] > 0, with[0] + " items, without it " + without[0]));
    }

    private static long[] askedOnTwoSides(boolean asks) {
        Block bus = TranspoRegistries.ITEM_TRANSFER_BUSES.get(2);
        BlockPos first = longLine(TranspoRegistries.ITEM_TRANSFER_BUSES.get(3), 3), target = first.east(3), near = target.east();
        chest(first.west(), Items.COAL, 0);
        chest(target, Items.STICK, 26 * 64);
        mode(w, first, PIPE, FaceMode.PULL);
        for (BlockPos pos : new BlockPos[]{near, near.above(), target.above()}) w.setBlockAndUpdate(pos, bus.defaultBlockState());
        w.setBlockAndUpdate(near.east(), Blocks.ENCHANTING_TABLE.defaultBlockState());
        mode(w, near, Direction.WEST, FaceMode.PUSH);
        mode(w, target.above(), Direction.DOWN, FaceMode.PUSH);
        if (asks) every(1, 900, () -> TestPlatform.insertItem(w, near, Direction.EAST, Items.IRON_SWORD, 1, false));
        long[] used = new long[1];
        // One of these fills the slot.
        every(1, 900, () -> ((Container) w.getBlockEntity(first.west())).setItem(0, new ItemStack(Items.IRON_SWORD)));
        step(12, () -> used[0] += ((Container) w.getBlockEntity(target)).removeItem(26, 1).getCount());
        at(301, () -> used[0] = 0);
        return used;
    }

    /** Nobody knows how long goods were on their way that were loaded with the world, so their line must not leave the place alone because of them. */
    private static void turnsAfterLoading() {
        BlockPos bus = longLine(TranspoRegistries.ITEM_TRANSFER_BUSES.get(4), 1), target = bus.east(), source = upwards(TranspoRegistries.ITEM_TRANSFER_BUSES.get(0), target, 5);
        chest(target, Items.STICK, 26 * 64);
        for (BlockPos from : new BlockPos[]{bus.west(), source}) chest(from, Items.COAL, 0);
        long[] sent = new long[1];
        every(1, 900, () -> {
            ((Container) w.getBlockEntity(bus.west())).setItem(0, new ItemStack(Items.IRON_SWORD));
            Container chest = (Container) w.getBlockEntity(source);
            if (chest.getItem(0).isEmpty()) sent[0]++;
            chest.setItem(0, new ItemStack(Items.IRON_SWORD));
        });
        mode(w, source.below(), Direction.UP, FaceMode.PULL);
        // Only now, so the slow line is the first one to send something.
        at(40, () -> mode(w, bus, PIPE, FaceMode.PULL));
        at(70, () -> {
            TransferBusBlockEntity entity = TransferBusBlockEntity.at(w, source.below());
            entity.load(Game.save(entity));
            check("pipe: a slow line has something on its way when it is loaded", carried(source.below(), ItemTransferKind.INSTANCE, ItemKey.of(new ItemStack(Items.IRON_SWORD))) > 0, "");
        });
        step(20, () -> ((Container) w.getBlockEntity(target)).removeItem(26, 1));
        at(130, () -> sent[0] = 0);
        at(900, () -> check("pipe: and it still gets its turn after that arrived", sent[0] > 0, sent[0]));
    }

    /**
     * A long and a short line bring iron into a double chest, which has only one slot for it. A third line brings coal into the left half.
     *
     * @param same whether the long line ends at the left half as well. Otherwise both lines with iron end at the right one
     */
    private static void turnsInDoubleChest(boolean same) {
        Block bus = TranspoRegistries.ITEM_TRANSFER_BUSES.get(1);
        BlockPos first = longLine(bus, 3), target = first.east(3), right = target.east(), near = right.east();
        chest(target, Items.STICK, 26 * 64);
        chest(right, Items.STICK, 26 * 64);
        ((Container) w.getBlockEntity(target)).setItem(26, new ItemStack(Items.IRON_INGOT));
        ((Container) w.getBlockEntity(right)).setItem(26, new ItemStack(Items.COAL));
        BlockState chest = Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH);
        w.setBlockAndUpdate(target, chest.setValue(ChestBlock.TYPE, ChestType.LEFT));
        w.setBlockAndUpdate(right, chest.setValue(ChestBlock.TYPE, ChestType.RIGHT));
        BlockPos coal = first.west(), far = upwards(bus, same ? target : right, 10), close = near.east();
        w.setBlockAndUpdate(near, bus.defaultBlockState());
        for (BlockPos source : new BlockPos[]{coal, far, close}) chest(source, Items.COAL, 0);
        mode(w, first, PIPE, FaceMode.PULL);
        mode(w, far.below(), Direction.UP, FaceMode.PULL);
        mode(w, near, Direction.WEST, FaceMode.PUSH);
        mode(w, near, Direction.EAST, FaceMode.PULL);
        long[] sent = new long[2];
        every(5, 900, () -> {
            refill(coal, 0, Items.COAL);
            sent[0] += refill(far, 0, Items.IRON_INGOT);
            sent[1] += refill(close, 0, Items.IRON_INGOT);
        });
        step(8, () -> {
            for (BlockPos half : new BlockPos[]{target, right}) {
                Container slots = (Container) w.getBlockEntity(half);
                slots.removeItem(26, Math.min(4, slots.getItem(26).getCount() - 1));
            }
        });
        at(450, () -> sent[0] = sent[1] = 0);
        at(900, () -> {
            String name = "pipe: a double chest with " + (same ? "coal at the long line's half" : "both lines at one half") + ": ";
            share(name + "the long line gets a share", sent[0], 1, 450 / 2.0);
            share(name + "the short line gets a share", sent[1], 1, 450 / 2.0);
        });
    }

    /** A slow line that waits all the time gets a part of what it can carry, but it must not cost a fast one more than that. */
    private static void slowNextToFast() {
        // A fast line sometimes slows down for a while, also when it is alone. So this looks at three pairs.
        long[][] pairs = {slowNextToFast(true), slowNextToFast(true), slowNextToFast(true)};
        long[] without = slowNextToFast(false);
        at(900, () -> {
            share("pipe: a slow line gets a share next to a fast one", pairs[0][1], 0, 450 * 16 / 5.0);
            long together = 0;
            for (long[] pair : pairs) together += pair[0] + pair[1];
            // It is a few percent less on average. An even part for the slow one would cost half.
            check("pipe: and together they bring about as much as the fast one alone", together / 3 > .7 * without[0] && without[0] > 0, together / 3 + " items, alone " + without[0]);
        });
    }

    private static long[] slowNextToFast(boolean slow) {
        BlockPos bus = longLine(TranspoRegistries.ITEM_TRANSFER_BUSES.get(2), 9), target = bus.east(9), near = target.east();
        chest(target, Items.STICK, 26 * 64);
        for (BlockPos source : new BlockPos[]{bus.west(), near.east()}) chest(source, Items.COAL, 0);
        mode(w, bus, PIPE, FaceMode.PULL);
        if (slow) {
            w.setBlockAndUpdate(near, TranspoRegistries.ITEM_TRANSFER_BUSES.get(0).defaultBlockState());
            mode(w, near, Direction.WEST, FaceMode.PUSH);
            mode(w, near, Direction.EAST, FaceMode.PULL);
        }
        long[] sent = new long[2];
        every(1, 900, () -> {
            sent[0] += refill(bus.west(), 0, Items.COAL);
            sent[1] += refill(near.east(), 0, Items.COAL);
        });
        step(5, () -> ((Container) w.getBlockEntity(target)).removeItem(26, 16));
        at(450, () -> sent[0] = sent[1] = 0);
        return sent;
    }

    private static int refill(BlockPos chest, int slot, Item item) {
        Container source = (Container) w.getBlockEntity(chest);
        int left = source.getItem(slot).getCount();
        source.setItem(slot, new ItemStack(item, 64));
        return 64 - left;
    }

    private static void turnsForFluids() {
        long[] sent = fluids(FluidPlace.TAKES, 1);
        at(900, () -> {
            check("pipe: a short line of fluid gets a share next to a long one", sent[1] > 100 * BUCKET, sent[1] / BUCKET + " buckets");
            check("pipe: and leaves the long one its share", sent[0] > 60 * BUCKET, sent[0] / BUCKET + " buckets");
        });
    }

    /**
     * A target that only takes whole buckets, such as a cauldron, and sources that take nothing back. Whatever part of it a line gets, nothing
     * smaller than a bucket may stay behind in a bus.
     */
    private static void wholeBuckets() {
        BlockPos first = longLine(TranspoRegistries.FLUID_TRANSFER_BUSES.get(2), 9), target = first.east(9), near = target.east();
        SimpleFluidStorage tank = place(target, 0, new SimpleFluidStorage() {
            @Override
            public long insert(FluidKey resource, long maxAmount, Transaction transaction) {
                return super.insert(resource, maxAmount / BUCKET * BUCKET, transaction);
            }

            @Override
            public long getCapacity() {
                return 64 * BUCKET;
            }
        });
        long much = 1L << 50;
        SimpleFluidStorage[] sources = new SimpleFluidStorage[2];
        for (int i = 0; i < 2; i++) {
            // Without a capacity, they never have room for what comes back.
            sources[i] = place(i == 0 ? first.west() : near.east(), much, 0);
        }
        w.setBlockAndUpdate(near, TranspoRegistries.FLUID_TRANSFER_BUSES.get(0).defaultBlockState());
        mode(w, first, PIPE, FaceMode.PULL);
        mode(w, near, Direction.WEST, FaceMode.PUSH);
        mode(w, near, Direction.EAST, FaceMode.PULL);
        long[] sent = new long[1], arrived = new long[1];
        every(5, 890, () -> {
            // At the end there is room for everything that is still on its way.
            if (w.getGameTime() % 5 == 0 || sent[0] > 0) arrived[0] += Moves.extract(tank, FluidKey.of(Fluids.WATER), sent[0] > 0 ? 64 * BUCKET : 7 * BUCKET);
        });
        at(600, () -> {
            for (SimpleFluidStorage source : sources) {
                sent[0] += much - source.amount;
                source.amount = 0;
                source.fluid = FluidKey.BLANK;
            }
        });
        at(895, () -> eq("pipe: a target that takes whole buckets leaves nothing in the line", sent[0], arrived[0] + tank.amount));
    }

    /**
     * A source that never has enough for a target that only takes whole buckets must not keep the others waiting.
     *
     * @param every how often the target loses a bucket
     * @param alone how many buckets the line brings without it
     * @param grows whether there are three such sources, which slowly get more
     */
    private static void tooLittle(int tier, int length, int every, int alone, boolean grows) {
        BlockPos bus = longLine(TranspoRegistries.FLUID_TRANSFER_BUSES.get(tier), length), target = bus.east(length), last = target.west();
        SimpleFluidStorage tank = place(target, 0, new SimpleFluidStorage() {
            @Override
            public long insert(FluidKey resource, long maxAmount, Transaction transaction) {
                return super.insert(resource, maxAmount / BUCKET * BUCKET, transaction);
            }

            @Override
            public long getCapacity() {
                return BUCKET;
            }
        });
        place(bus.west(), 1L << 50, 0);
        mode(w, bus, PIPE, FaceMode.PULL);
        for (Direction side : grows ? new Direction[]{Direction.UP, Direction.NORTH, Direction.SOUTH} : new Direction[]{Direction.UP}) {
            SimpleFluidStorage little = place(last.relative(side), BUCKET / (side.ordinal() + 3), 0);
            mode(w, last, side, FaceMode.PULL);
            if (grows) every(1, 900, () -> little.amount += BUCKET / 4000);
        }
        long[] used = new long[1];
        step(every, () -> used[0] += Moves.extract(tank, FluidKey.of(Fluids.WATER), BUCKET));
        at(450, () -> used[0] = 0);
        at(900, () -> check("pipe: " + (grows ? "three sources that slowly get more, but never enough for the target, do" : "a source with too little for the target does") + " not hold up another (" + tier + "/" + length + ")", used[0] > alone * BUCKET / 2, used[0] / BUCKET + " of " + alone + " buckets"));
    }

    /** A side that takes nothing must not take a turn from another side. */
    private static void neverInHere() {
        long[] with = fluids(FluidPlace.REFUSES, 2), without = fluids(FluidPlace.NONE, 2);
        at(900, () -> check("pipe: a side that takes nothing does not slow the others", with[0] > .9 * without[0] && with[0] > 0, with[0] / BUCKET + " buckets, without it " + without[0] / BUCKET));
    }

    private enum FluidPlace {
        TAKES, REFUSES, ASKS, NONE
    }

    /** A long line from the west and a short one from the east into a small tank that is emptied all the time. Returns what each of them sends from tick 450 to 900. */
    private static long[] fluids(FluidPlace east, int tier) {
        Block bus = TranspoRegistries.FLUID_TRANSFER_BUSES.get(tier);
        BlockPos first = longLine(bus, 9), target = first.east(9), near = target.east();
        long much = 1L << 50;
        SimpleFluidStorage far = place(first.west(), much, much), tank = place(target, 0, 64 * BUCKET), close = place(near.east(2), much, much);
        mode(w, first, PIPE, FaceMode.PULL);
        if (east == FluidPlace.REFUSES) CLOSED.add(target);
        line(w, near, bus, bus);
        mode(w, near, Direction.WEST, FaceMode.PUSH);
        if (east == FluidPlace.ASKS) {
            w.setBlockAndUpdate(near.east(2), Blocks.ENCHANTING_TABLE.defaultBlockState());
            for (int i = 5; i < 900; i += 5) at(i, () -> TestPlatform.insertFluid(w, near.east(), Direction.EAST, Fluids.WATER, 64 * BUCKET, false));
        } else if (east != FluidPlace.NONE) {
            mode(w, near.east(), Direction.EAST, FaceMode.PULL);
        }
        long[] sent = new long[2];
        every(5, 900, () -> Moves.extract(tank, FluidKey.of(Fluids.WATER), (tier == 1 ? 1 : 8) * BUCKET));
        at(450, () -> {
            sent[0] = far.amount;
            sent[1] = close.amount;
        });
        at(899, () -> {
            sent[0] -= far.amount;
            sent[1] -= close.amount;
        });
        return sent;
    }

    /** Some pipes ask all the time and never bring anything. */
    private static void onlyAsks() {
        long[] with = fluids(FluidPlace.ASKS, 2), without = fluids(FluidPlace.NONE, 2);
        at(900, () -> check("pipe: a pipe that only asks does not slow a long line", with[0] > .9 * without[0] && with[0] > 0, with[0] / BUCKET + " buckets, without it " + without[0] / BUCKET));
    }

    private static void pipeWaits() {
        long[] sent = besidePipe();
        at(900, () -> {
            check("pipe: a pipe at a short line gets a share next to a long line", sent[1] > 60, sent[1] + " items");
            check("pipe: and leaves the long line its share", sent[0] > 60, sent[0] + " items");
        });
    }

    /** A long line from the west into a slot, and a pipe at a short line from the east. Returns what each of them sends from tick 450 to 900. */
    private static long[] besidePipe() {
        Block bus = TranspoRegistries.ITEM_TRANSFER_BUSES.get(1);
        BlockPos first = longLine(bus, 9), target = first.east(9), near = target.east();
        chest(target, Items.STICK, 26 * 64);
        chest(first.west(), Items.COAL, 0);
        mode(w, first, PIPE, FaceMode.PULL);
        line(w, near, bus, bus);
        w.setBlockAndUpdate(near.east(2), Blocks.ENCHANTING_TABLE.defaultBlockState());
        mode(w, near, Direction.WEST, FaceMode.PUSH);
        long[] sent = new long[2];
        for (int i = 5; i < 900; i++) {
            int tick = i;
            at(i, () -> {
                sent[0] += refill(first.west(), 0, Items.COAL);
                if (tick % 5 == 0) sent[1] += Math.max(0, TestPlatform.insertItem(w, near.east(), Direction.EAST, Items.COAL, 64, true));
                if (tick % 8 == 0) ((Container) w.getBlockEntity(target)).removeItem(26, 6);
                if (tick == 450) sent[0] = sent[1] = 0;
            });
        }
        return sent;
    }

    /** A line that goes up from a block. Returns the place for its source. */
    private static BlockPos upwards(Block bus, BlockPos target, int length) {
        w.setBlockAndUpdate(target.above(length + 1), Blocks.ENCHANTING_TABLE.defaultBlockState());
        for (int i = 1; i <= length; i++) w.setBlockAndUpdate(target.above(i), bus.defaultBlockState());
        mode(w, target.above(), Direction.DOWN, FaceMode.PUSH);
        return target.above(length + 1);
    }

    /** A composter takes one at a time and has the same room again at once, so its room does not show what went in. */
    private static void passedOn() {
        BlockPos hopper = next(), target = hopper.above();
        w.setBlockAndUpdate(hopper, Blocks.HOPPER.defaultBlockState());
        w.setBlockAndUpdate(target, Blocks.COMPOSTER.defaultBlockState());
        BlockPos source = upwards(TranspoRegistries.ITEM_TRANSFER_BUSES.get(0), target, 4);
        chest(source, Items.PUMPKIN_PIE, 64);
        mode(w, source.below(), Direction.UP, FaceMode.PULL);
        every(5, 900, () -> ((Container) w.getBlockEntity(source)).setItem(0, new ItemStack(Items.PUMPKIN_PIE, 64)));
        at(900, () -> {
            int meal = count(hopper, Items.BONE_MEAL);
            check("pipe: a target that passes on what it gets has more than one on its way", meal > 1, meal);
        });
    }

    /** A machine without energy takes nothing for a while. Afterwards the line must be fast again soon. */
    private static void afterStop() {
        BlockPos bus = longLine(TranspoRegistries.ITEM_TRANSFER_BUSES.get(1), 9), target = bus.east(9);
        chest(target, Items.STICK, 26 * 64);
        chest(bus.west(), Items.COBBLESTONE, 64);
        mode(w, bus, PIPE, FaceMode.PULL);
        long[] used = new long[1], before = new long[2];
        for (int i = 5; i < 900; i++) {
            int tick = i;
            at(i, () -> {
                ((Container) w.getBlockEntity(bus.west())).setItem(0, new ItemStack(Items.COBBLESTONE, 64));
                if (tick % 2 == 0 && (tick < 300 || tick >= 420)) used[0] += ((Container) w.getBlockEntity(target)).removeItem(26, 3).getCount();
            });
        }
        at(300, () -> before[0] = used[0]);
        at(650, () -> before[1] = used[0]);
        at(900, () -> {
            double each = (used[0] - before[1]) / 250.0;
            check("pipe: a line is fast again soon after its target stopped", each > .9, each + ", before the stop " + before[0]);
        });
    }

    /** A command can load a bus that is in the world. What it carries arrives once. */
    private static void reloaded() {
        BlockPos bus = longLine(TranspoRegistries.ITEM_TRANSFER_BUSES.get(0), 3);
        chest(bus.east(3), Items.STICK, 0);
        chest(bus.west(), Items.COBBLESTONE, 5);
        mode(w, bus, PIPE, FaceMode.PULL);
        ItemKey stone = ItemKey.of(new ItemStack(Items.COBBLESTONE));
        at(55, () -> {
            long carried = carried(bus, ItemTransferKind.INSTANCE, stone);
            TransferBusBlockEntity entity = TransferBusBlockEntity.at(w, bus);
            entity.load(Game.save(entity));
            check("pipe: a bus still carries what it did when a command loads it", carried > 0 && carried(bus, ItemTransferKind.INSTANCE, stone) == carried, carried);
        });
        at(300, () -> {
            eq("pipe: that arrives", 5, count(bus.east(3), Items.COBBLESTONE));
            eq("pipe: and nothing is left of it", 0, carried(bus, ItemTransferKind.INSTANCE, stone));
        });
    }

    /** A target that loses a stack every few ticks, at the end of a fast line. Hardly anything may turn back or wait in the bus. */
    private static void inBursts(boolean pipe) {
        BlockPos bus = longLine(TranspoRegistries.ITEM_TRANSFER_BUSES.get(3), 3), full = bus.east(3);
        chest(full, Items.COBBLESTONE, 27 * 64);
        Block slower = TranspoRegistries.ITEM_TRANSFER_BUSES.get(2);
        line(w, full.east(), slower, slower);
        chest(full.east(3), Items.STICK, 0);
        mode(w, full.east(), Direction.WEST, FaceMode.PULL);
        mode(w, full.east(2), Direction.EAST, FaceMode.PUSH);
        if (!pipe) {
            chest(bus.west(), Items.COBBLESTONE, 0);
            mode(w, bus, PIPE, FaceMode.PULL);
        }
        ItemKey stone = ItemKey.of(new ItemStack(Items.COBBLESTONE));
        long[] moved = new long[1], back = new long[1], most = new long[1], last = new long[1];
        every(5, 900, () -> {
            Container out = (Container) w.getBlockEntity(full.east(3));
            moved[0] += out.countItem(Items.COBBLESTONE);
            out.clearContent();
            most[0] = Math.max(most[0], carried(bus, ItemTransferKind.INSTANCE, stone));
            if (pipe) {
                TestPlatform.insertItem(w, bus, PIPE, Items.COBBLESTONE, 1000, true);
                return;
            }
            Container source = (Container) w.getBlockEntity(bus.west());
            int there = source.countItem(Items.COBBLESTONE);
            back[0] += Math.max(0, there - last[0]);
            for (int i = 0; i < 9; i++) source.setItem(i, new ItemStack(Items.COBBLESTONE, 64));
            for (int i = 9; i < 27; i++) source.setItem(i, ItemStack.EMPTY);
            last[0] = 9 * 64;
        });
        at(900, () -> {
            String name = "pipe: a target that is emptied in bursts" + (pipe ? ", fed by a pipe," : "");
            check(name + " gets all it can take", moved[0] > 13 * 895, moved[0] / 895.0);
            check(name + " sends hardly anything back", back[0] < moved[0] / 20, back[0] + " of " + moved[0]);
            // While the pipe pauses, five stacks get free, and they are on their way at once.
            check(name + " leaves little in the bus", most[0] <= 512, most[0]);
        });
    }

    /** Some pipes are another block while they have no connection, so switching a side off replaces them. */
    private static void otherBlock() {
        BlockPos bus = line(TranspoRegistries.ITEM_TRANSFER_BUSES.get(3));
        chest(end(bus), Items.STICK, 0);
        mode(w, bus.east(2), Direction.EAST, FaceMode.PUSH);
        at(20, () -> {
            eq("pipe: takes one before", 1, TestPlatform.insertItem(w, bus, PIPE, Items.DIRT, 1, true));
            BusSystem.get(server).choose(w, bus, PIPE, FaceMode.IGNORE);
            w.setBlockAndUpdate(bus.relative(PIPE), Blocks.CARTOGRAPHY_TABLE.defaultBlockState());
            eq("pipe: the new block finds nothing", -1, TestPlatform.insertItem(w, bus, PIPE, Items.DIRT, 1, true));
        });
        at(60, () -> {
            check("pipe: a player can still set the side", BusSystem.get(server).allows(w, bus, PIPE, ItemTransferKind.INSTANCE, FaceMode.PULL), "");
            BusSystem.get(server).choose(w, bus, PIPE, FaceMode.PULL);
            eq("pipe: and then it takes items again", 1, TestPlatform.insertItem(w, bus, PIPE, Items.DIRT, 1, true));
        });
    }

    /** One kind alone is enough for a whole operation, whatever it is. */
    private static void wholeStep() {
        for (int tier = 0; tier < 4; tier++) {
            BlockPos bus = line(TranspoRegistries.ITEM_TRANSFER_BUSES.get(tier));
            w.setBlockAndUpdate(end(bus), TranspoRegistries.VOID_GENERATOR.defaultBlockState());
            mode(w, bus.east(2), Direction.EAST, FaceMode.PUSH);
            String name = "pipe: tier " + (tier + 1);
            long step = Math.min(64, ItemTransferKind.INSTANCE.amount(BusTier.values()[tier]));
            at(20, () -> {
                // They come one by one, because each is a stack of its own.
                long taken = 0;
                for (int i = 0; i < 64; i++) taken += TestPlatform.insertItem(w, bus, PIPE, Items.SADDLE, 1, true);
                check(name + " takes a whole step of something that does not stack", taken >= step, taken + " of " + step);
            });
        }
        for (int tier = 0; tier < 4; tier++) {
            BlockPos bus = line(TranspoRegistries.FLUID_TRANSFER_BUSES.get(tier));
            w.setBlockAndUpdate(end(bus), TranspoRegistries.TANKS.get(3).defaultBlockState());
            mode(w, bus.east(2), Direction.EAST, FaceMode.PUSH);
            String name = "pipe: tier " + (tier + 1);
            long step = Math.max(BUCKET, FluidTransferKind.INSTANCE.amount(BusTier.values()[tier]));
            at(20, () -> eq(name + " takes a whole step of a fluid", step + BUCKET, TestPlatform.insertFluid(w, bus, PIPE, Fluids.WATER, 100_000 * BUCKET, true)));
        }
    }

    /** A pipe goes over the slots and empties one after the other. None of them may move up meanwhile, or it misses every second one. */
    private static void allAtOnce() {
        BlockPos bus = line(TranspoRegistries.ITEM_TRANSFER_BUSES.get(3));
        chest(end(bus), Items.APPLE, 714);
        mode(w, bus.east(2), Direction.EAST, FaceMode.PULL);
        mode(w, bus, PIPE, FaceMode.PUSH);
        ItemKey apple = ItemKey.of(new ItemStack(Items.APPLE));
        every(20, 100, () -> TestPlatform.items(w, bus, PIPE));
        at(100, () -> {
            eq("pipe: all apples wait", 714, waiting(bus, ItemTransferKind.INSTANCE, apple));
            eq("pipe: gets an exact amount out of several slots", 100, TestPlatform.extractItem(w, bus, PIPE, Items.APPLE, 100, true));
            eq("pipe: sees what is left", 614, TestPlatform.items(w, bus, PIPE));
            eq("pipe: one look at every slot takes all", 614, TestPlatform.takeAll(w, bus, PIPE));
            eq("pipe: and nothing is left", 0, waiting(bus, ItemTransferKind.INSTANCE, apple) + TestPlatform.items(w, bus, PIPE));
        });
        // With gaps in between, and filled up again.
        at(101, () -> chest(end(bus), Items.APPLE, 640));
        every(101, 160, () -> TestPlatform.items(w, bus, PIPE));
        at(160, () -> {
            eq("pipe: all apples wait again", 640, waiting(bus, ItemTransferKind.INSTANCE, apple));
            eq("pipe: takes some", 200, TestPlatform.extractItem(w, bus, PIPE, Items.APPLE, 200, true));
        });
        at(161, () -> {
            eq("pipe: sees the rest in the next tick", 440, TestPlatform.items(w, bus, PIPE));
            eq("pipe: and takes it", 440, TestPlatform.takeAll(w, bus, PIPE));
        });
    }

    /** A pipe that plans ahead gives the first slot to what is on its way, and asks only the next one for something else. */
    private static void littleRoom() {
        BlockPos full = line(TranspoRegistries.ITEM_TRANSFER_BUSES.get(0));
        chest(end(full), Items.STICK, 0);
        mode(w, full.east(2), Direction.EAST, FaceMode.PUSH);
        BlockPos furnace = line(TranspoRegistries.ITEM_TRANSFER_BUSES.get(3));
        w.setBlockAndUpdate(end(furnace), Blocks.FURNACE.defaultBlockState());
        mode(w, furnace.east(2), Direction.EAST, FaceMode.PUSH);
        at(20, () -> {
            eq("pipe: one thing fills all that is shared", 640, fill(full, Items.COBBLESTONE));
            for (int slot : new int[]{8, 3, 1}) eq("pipe: slot " + slot + " promises the last room", 64, TestPlatform.trySlot(w, full, PIPE, slot, Items.GOLD_INGOT, 64));
            eq("pipe: slot 1 promises the room of a furnace", 64, TestPlatform.trySlot(w, furnace, PIPE, 1, Items.COAL, 64));
            eq("pipe: and all slots together no more", 64, TestPlatform.insertItem(w, furnace, PIPE, Items.COAL, 1000, false));
        });
    }

    /** A bus whose pipe and chest are gone has no open end, but it still holds something. */
    private static void converted() {
        BlockPos bus = line(TranspoRegistries.ITEM_TRANSFER_BUSES.get(3));
        chest(end(bus), Items.STICK, 0);
        mode(w, bus.east(2), Direction.EAST, FaceMode.PUSH);
        ItemKey emerald = ItemKey.of(new ItemStack(Items.EMERALD));
        at(20, () -> {
            eq("convert: fills the buffer", 7, TestPlatform.insertItem(w, bus, PIPE, Items.EMERALD, 7, true));
            w.removeBlock(bus.east(), false);
            w.removeBlock(bus.relative(PIPE), false);
        });
        at(60, () -> {
            eq("convert: it waits", 7, waiting(bus, ItemTransferKind.INSTANCE, emerald));
            eq("convert: the tier changes", 1, BusSystem.get(server).convert(w, bus, (TransferBusBlock) TranspoRegistries.ITEM_TRANSFER_BUSES.get(1), false, 64, player)[3]);
            eq("convert: the bus keeps what a pipe brought", 7, waiting(bus, ItemTransferKind.INSTANCE, emerald));
            w.setBlockAndUpdate(bus.east(), TranspoRegistries.ITEM_TRANSFER_BUSES.get(1).defaultBlockState());
        });
        at(600, () -> eq("convert: and delivers it", 7, count(end(bus), Items.EMERALD)));

        // The same with goods that came back, because their target is gone.
        BlockPos source = next();
        Block block = TranspoRegistries.ITEM_TRANSFER_BUSES.get(0);
        chest(source, Items.EMERALD, 5);
        line(w, source.east(), block, block, block);
        chest(source.east(4), Items.STICK, 0);
        mode(w, source.east(3), Direction.EAST, FaceMode.PUSH);
        mode(w, source.east(), Direction.WEST, FaceMode.PULL);
        once(() -> carried(source.east(), ItemTransferKind.INSTANCE, emerald) == 5, 200, () -> {
            eq("convert: emeralds are on their way", 5, carried(source.east(), ItemTransferKind.INSTANCE, emerald));
            ((Container) w.getBlockEntity(source)).clearContent();
            w.removeBlock(source, false);
            w.removeBlock(source.east(2), false);
        });
        at(500, () -> {
            eq("convert: and wait in the bus", 5, carried(source.east(), ItemTransferKind.INSTANCE, emerald));
            BusSystem.get(server).convert(w, source.east(), (TransferBusBlock) TranspoRegistries.ITEM_TRANSFER_BUSES.get(2), false, 64, player);
            eq("convert: the bus keeps goods without a place", 5, carried(source.east(), ItemTransferKind.INSTANCE, emerald));
        });
    }

    private static void hopper() {
        BlockPos bus = line(TranspoRegistries.ITEM_TRANSFER_BUSES.get(0));
        chest(end(bus), Items.STICK, 0);
        mode(w, bus.east(2), Direction.EAST, FaceMode.PUSH);
        BlockPos hopper = bus.relative(PIPE);
        w.setBlockAndUpdate(hopper, Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.EAST));
        ((Container) w.getBlockEntity(hopper)).setItem(0, new ItemStack(Items.BRICK, 12));
        at(400, () -> eq("a hopper feeds a bus", 12, count(end(bus), Items.BRICK)));
    }

    /** Both ends of a line at the same pipe: goods must not go round, and nothing may ask itself forever. */
    private static void noLoop() {
        BlockPos pipe = next();
        w.setBlockAndUpdate(pipe, Blocks.ENCHANTING_TABLE.defaultBlockState());
        Block bus = cable(1);
        for (BlockPos pos : new BlockPos[]{pipe.east(), pipe.east().south(), pipe.south()}) w.setBlockAndUpdate(pos, bus.defaultBlockState());
        mode(w, pipe.south(), Direction.NORTH, FaceMode.PUSH);
        at(15, () -> eq("pipe: takes no energy that could only go back", 0, Math.max(0, TestPlatform.insertEnergy(w, pipe.east(), Direction.WEST, 100, true))));
        SimpleEnergyStorage[] machine = new SimpleEnergyStorage[1];
        at(16, () -> {
            machine[0] = cell(w, pipe.east(2), 0, 100, true, false);
            mode(w, pipe.east(), Direction.EAST, FaceMode.PUSH);
        });
        at(30, () -> {
            eq("pipe: takes energy", 100, TestPlatform.insertEnergy(w, pipe.east(), Direction.WEST, 100, true));
            // Something else fills the machine before the energy gets there.
            machine[0].amount = 100;
        });
        every(31, 60, () -> TestPlatform.extractEnergy(w, pipe.south(), Direction.NORTH, 0, true));
        at(60, () -> eq("pipe: energy does not go back to the same pipe", 100, waiting(pipe.east(), EnergyTransferKind.INSTANCE, Energy.E)));
    }

    /** What waits in a buffer is saved with the world. */
    private static void keep() {
        BlockPos bus = line(TranspoRegistries.ITEM_TRANSFER_BUSES.get(3));
        kept = bus;
        chest(end(bus), Items.STICK, 0);
        mode(w, bus.east(2), Direction.EAST, FaceMode.PUSH);
        at(20, () -> {
            eq("pipe: fills the buffer", 7, TestPlatform.insertItem(w, bus, PIPE, Items.EMERALD, 7, true));
            // Without a way to go, it waits.
            w.removeBlock(bus.east(), false);
        });
        BlockPos below = longLine(TranspoRegistries.ITEM_TRANSFER_BUSES.get(1), 5), furnace = below.above(), target = below.east(5);
        returned = below;
        chest(target, Items.STICK, 26 * 64);
        w.setBlockAndUpdate(furnace, Blocks.FURNACE.defaultBlockState());
        ((Container) w.getBlockEntity(furnace)).setItem(2, new ItemStack(Items.IRON_INGOT, 64));
        mode(w, below, Direction.UP, FaceMode.PULL);
        at(40, () -> ((Container) w.getBlockEntity(target)).setItem(26, new ItemStack(Items.STICK, 64)));
        at(400, () -> check("pipe: what a furnace does not take back waits in the bus", waiting(ItemTransferKind.INSTANCE, below) > 0, waiting(ItemTransferKind.INSTANCE, below)));
        at(60, () -> eq("pipe: waits in the bus", 7, waiting(bus, ItemTransferKind.INSTANCE, ItemKey.of(new ItemStack(Items.EMERALD)))));
    }

    static String snapshot() {
        return kept.asLong() + " " + returned.asLong() + " " + waiting(ItemTransferKind.INSTANCE, returned);
    }

    static void again(String saved) {
        String[] parts = saved.split(" ");
        BlockPos bus = BlockPos.of(Long.parseLong(parts[0])), below = BlockPos.of(Long.parseLong(parts[1]));
        eq("restart keeps what a pipe brought", 7, waiting(bus, ItemTransferKind.INSTANCE, ItemKey.of(new ItemStack(Items.EMERALD))));
        check("restart keeps the side", mode(bus) == FaceMode.PULL && ((TransferBusBlockEntity) w.getBlockEntity(bus)).carrier().isReceiving(PIPE), mode(bus));
        line(w, bus.east(), TranspoRegistries.ITEM_TRANSFER_BUSES.get(3));
        once(() -> count(end(bus), Items.EMERALD) == 7, 400, () -> eq("restart: it goes on its way", 7, count(end(bus), Items.EMERALD)));
        eq("restart keeps what came back", Long.parseLong(parts[2]), waiting(ItemTransferKind.INSTANCE, below));
        BlockPos target = below.east(5);
        ((Container) w.getBlockEntity(target)).setItem(26, ItemStack.EMPTY);
        once(() -> count(target, Items.IRON_INGOT) == 64, 400, () -> {
            eq("restart: what came back arrives, and then the rest", 64, count(target, Items.IRON_INGOT));
            eq("restart: and nothing is doubled", 0, held(ItemTransferKind.INSTANCE, below) + count(below.above(), Items.IRON_INGOT));
        });
    }
}
