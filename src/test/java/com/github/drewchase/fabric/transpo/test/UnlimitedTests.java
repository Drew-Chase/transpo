package com.github.drewchase.fabric.transpo.test;

import com.github.drewchase.fabric.transpo.block.TransferBusBlock;
import com.github.drewchase.fabric.transpo.block.entity.TankBlockEntity;
import com.github.drewchase.fabric.transpo.block.entity.TransferBusBlockEntity;
import com.github.drewchase.fabric.transpo.bus.BusGraph;
import com.github.drewchase.fabric.transpo.bus.Buffer;
import com.github.drewchase.fabric.transpo.bus.BusSystem;
import com.github.drewchase.fabric.transpo.bus.BusTier;
import com.github.drewchase.fabric.transpo.bus.FaceMode;
import com.github.drewchase.fabric.transpo.bus.ItemTransferKind;
import com.github.drewchase.fabric.transpo.bus.TransferKind;
import com.github.drewchase.fabric.transpo.persistence.TransferHistory;
import com.github.drewchase.fabric.transpo.registry.TranspoRegistries;
import com.github.drewchase.fabric.transpo.storage.FluidKey;
import com.github.drewchase.fabric.transpo.storage.FluidStorage;
import com.github.drewchase.fabric.transpo.storage.ItemKey;
import com.github.drewchase.fabric.transpo.storage.Moves;
import com.github.drewchase.fabric.transpo.storage.SimpleEnergyStorage;
import com.github.drewchase.fabric.transpo.transfer.ControllerMode;
import com.github.drewchase.fabric.transpo.transfer.Network;
import com.github.drewchase.fabric.transpo.transfer.TransferOrder;
import com.github.drewchase.fabric.transpo.transfer.TransferType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;

/** The fifth tier has no limit and no hold time, so whatever is there arrives at once. */
final class UnlimitedTests extends TestRig {
    private static final long MUCH = 1L << 50;
    private static final int FULL = 27 * 64;
    private static final Block ITEMS = TranspoRegistries.ITEM_TRANSFER_BUSES.get(4);
    private static final Block FLUIDS = TranspoRegistries.FLUID_TRANSFER_BUSES.get(4);
    private static BlockPos kept = BlockPos.ZERO;

    private UnlimitedTests() {
    }

    static void build() {
        energy();
        items();
        fluids();
        mixed();
        network();
        farEnds();
        convert();
        pipe();
        growth();
        others();
    }

    private static void chest(BlockPos pos, Item item, int count) {
        w.setBlockAndUpdate(pos, Blocks.CHEST.defaultBlockState());
        for (int i = 0; i * 64 < count; i++) ((Container) w.getBlockEntity(pos)).setItem(i, new ItemStack(item, Math.min(64, count - i * 64)));
    }

    private static int count(BlockPos chest, Item item) {
        return ((Container) w.getBlockEntity(chest)).countItem(item);
    }

    private static TankBlockEntity tank(BlockPos pos, long amount) {
        w.setBlockAndUpdate(pos, TranspoRegistries.TANKS.get(3).defaultBlockState());
        TankBlockEntity tank = (TankBlockEntity) w.getBlockEntity(pos);
        if (amount > 0) Moves.insert(tank.group(), FluidKey.of(Fluids.WATER), amount);
        return tank;
    }

    /** The line lies between the two, and starts to work when its first side pulls. */
    private static void connect(BlockPos first, BlockPos last) {
        mode(w, last, Direction.EAST, FaceMode.PUSH);
        mode(w, first, Direction.WEST, FaceMode.PULL);
    }

    private static void energy() {
        BlockPos pos = next();
        SimpleEnergyStorage from = cell(w, pos, MUCH, MUCH, false, true);
        SimpleEnergyStorage to = cell(w, pos.east(4), 0, MUCH, true, false);
        line(w, pos.east(), cable(5), cable(5), cable(5));
        connect(pos.east(), pos.east(3));
        long[] start = new long[1];
        at(20, () -> start[0] = to.amount);
        at(30, () -> {
            eq("tier 5: energy has no limit", 10 * TransferKind.UNLIMITED, to.amount - start[0]);
            eq("tier 5: no energy is lost", MUCH, from.amount + to.amount);
        });
    }

    private static void items() {
        BlockPos pos = next();
        kept = pos;
        chest(pos, Items.COBBLESTONE, FULL);
        chest(pos.east(4), Items.COBBLESTONE, 0);
        line(w, pos.east(), ITEMS, ITEMS, ITEMS);
        at(10, () -> connect(pos.east(), pos.east(3)));
        at(13, () -> {
            eq("tier 5: a full chest arrives at once", FULL, count(pos.east(4), Items.COBBLESTONE));
            eq("tier 5: and is gone from the first", 0, count(pos, Items.COBBLESTONE));
            check("tier 5: nothing waits in a bus", !(w.getBlockEntity(pos.east()) instanceof TransferBusBlockEntity bus) || bus.carrier().held(ItemTransferKind.INSTANCE).isEmpty(), "");
        });
        // Many kinds, more than there is room for.
        BlockPos other = next();
        Item[] kinds = {Items.STONE, Items.DIRT, Items.SAND, Items.ENDER_PEARL, Items.IRON_SWORD};
        w.setBlockAndUpdate(other, Blocks.CHEST.defaultBlockState());
        for (int i = 0; i < 27; i++) ((Container) w.getBlockEntity(other)).setItem(i, new ItemStack(kinds[i % 5], kinds[i % 5] == Items.IRON_SWORD ? 1 : 16));
        w.setBlockAndUpdate(other.east(2), Blocks.HOPPER.defaultBlockState());
        line(w, other.east(), ITEMS);
        at(10, () -> connect(other.east(), other.east()));
        at(40, () -> {
            int sum = 0;
            int there = 0;
            for (Item item : kinds) {
                there += count(other.east(2), item);
                sum += count(other, item) + count(other.east(2), item);
            }
            check("tier 5: fills what has little room", there >= 5, there);
            eq("tier 5: and loses nothing", 22 * 16 + 5, sum);
        });
    }

    private static void fluids() {
        BlockPos pos = next();
        long amount = 100_000 * FluidStorage.BUCKET;
        TankBlockEntity from = tank(pos, amount);
        TankBlockEntity to = tank(pos.east(4), 0);
        line(w, pos.east(), FLUIDS, FLUIDS, FLUIDS);
        at(10, () -> connect(pos.east(), pos.east(3)));
        at(13, () -> {
            eq("tier 5: a tank empties at once", amount, to.amount());
            eq("tier 5: and nothing stays", 0, from.amount());
        });
    }

    /** The slowest bus on the way counts. */
    private static void mixed() {
        BlockPos pos = next();
        cell(w, pos, MUCH, MUCH, false, true);
        SimpleEnergyStorage to = cell(w, pos.east(4), 0, MUCH, true, false);
        line(w, pos.east(), cable(5), cable(1), cable(5));
        connect(pos.east(), pos.east(3));
        long[] start = new long[1];
        at(20, () -> start[0] = to.amount);
        at(40, () -> eq("tier 5: a slow cable limits the line", 20 * 256, to.amount - start[0]));

        BlockPos items = next();
        chest(items, Items.COBBLESTONE, 64);
        chest(items.east(4), Items.COBBLESTONE, 0);
        line(w, items.east(), ITEMS, TranspoRegistries.ITEM_TRANSFER_BUSES.get(0), ITEMS);
        at(10, () -> connect(items.east(), items.east(3)));
        at(60, () -> eq("tier 5: a slow bus keeps its hold time", 0, count(items.east(4), Items.COBBLESTONE)));
        at(120, () -> check("tier 5: and then it arrives", count(items.east(4), Items.COBBLESTONE) > 0, count(items.east(4), Items.COBBLESTONE)));
    }

    /** Through controllers, and into another dimension. */
    private static void network() {
        BlockPos pos = next();
        BlockPos far = new BlockPos(8, 208, 8);
        nether.setChunkForced(0, 0, true);
        chest(pos, Items.COBBLESTONE, FULL);
        nether.setBlockAndUpdate(far.east(2), Blocks.CHEST.defaultBlockState());
        Network network = net(TransferType.ITEM);
        line(w, pos.east(), ITEMS);
        controller(w, pos.east(2), TranspoRegistries.ITEM_NETWORK_CONTROLLER_BLOCK, ControllerMode.INPUT, network);
        controller(nether, far, TranspoRegistries.ITEM_NETWORK_CONTROLLER_BLOCK, ControllerMode.OUTPUT, network);
        line(nether, far.east(), ITEMS);
        at(10, () -> {
            mode(nether, far.east(), Direction.EAST, FaceMode.PUSH);
            mode(w, pos.east(), Direction.WEST, FaceMode.PULL);
        });
        at(13, () -> {
            eq("tier 5: another dimension is as fast", FULL, ((Container) nether.getBlockEntity(far.east(2))).countItem(Items.COBBLESTONE));
        });
        // The rate counts whole seconds.
        at(40, () -> {
            check("tier 5: the network counts it", TransferHistory.get(server).rate(TransferHistory.get(server).output(network.getId())) > 0, "");
        });
    }

    /** Once everything is delivered, the other outputs are nobody's business. Nor may their chunks load for it. */
    private static void farEnds() {
        BlockPos pos = next();
        BlockPos far = new BlockPos(-20000, 208, 20000);
        chest(pos, Items.COBBLESTONE, 0);
        chest(pos.east(2).above(), Items.COBBLESTONE, 0);
        Network network = net(TransferType.ITEM);
        line(w, pos.east(), ITEMS, ITEMS);
        controller(w, pos.east(3), TranspoRegistries.ITEM_NETWORK_CONTROLLER_BLOCK, ControllerMode.INPUT, network);
        nether.setChunkForced(far.getX() >> 4, far.getZ() >> 4, true);
        at(5, () -> {
            controller(nether, far, TranspoRegistries.ITEM_NETWORK_CONTROLLER_BLOCK, ControllerMode.OUTPUT, network);
            line(nether, far.east(), ITEMS);
            nether.setBlockAndUpdate(far.east(2), Blocks.CHEST.defaultBlockState());
            mode(nether, far.east(), Direction.EAST, FaceMode.PUSH);
            mode(w, pos.east(2), Direction.UP, FaceMode.PUSH);
            BusSystem.get(server).setOrder(w, pos.east(), TransferOrder.NEAREST_FIRST);
            mode(w, pos.east(), Direction.WEST, FaceMode.PULL);
            nether.setChunkForced(far.getX() >> 4, far.getZ() >> 4, false);
        });
        once(() -> now > 5 && !isLoaded(far), 1200, () -> {
            check("tier 5: the far chest is not loaded", !isLoaded(far), "");
            ((Container) w.getBlockEntity(pos)).setItem(0, new ItemStack(Items.COBBLESTONE, 64));
            at(now + 60, () -> {
                eq("tier 5: the near chest gets everything", 64, count(pos.east(2).above(), Items.COBBLESTONE));
                check("tier 5: and nothing else is loaded for it", !isLoaded(far), "");
            });
        });
    }

    private static boolean isLoaded(BlockPos far) {
        return nether.getChunkSource().getChunkNow(far.getX() >> 4, far.getZ() >> 4) != null;
    }

    private static void convert() {
        BlockPos pos = next();
        chest(pos, Items.COBBLESTONE, FULL);
        chest(pos.east(4), Items.COBBLESTONE, 0);
        Block old = TranspoRegistries.ITEM_TRANSFER_BUSES.get(3);
        line(w, pos.east(), old, old, old);
        mode(w, pos.east(3), Direction.EAST, FaceMode.PUSH);
        at(10, () -> {
            int[] replaced = BusSystem.get(server).convert(w, pos.east(), (TransferBusBlock) ITEMS, true, 64, player);
            eq("tier 5: upgrades a line", 3, replaced[3]);
            check("tier 5: every bus of it", w.getBlockState(pos.east()).is(ITEMS) && w.getBlockState(pos.east(2)).is(ITEMS) && w.getBlockState(pos.east(3)).is(ITEMS), "");
            eq("tier 5: the line knows its tier", 4, tier(pos.east(2)));
            eq("tier 5: an upgrade keeps the sides", FaceMode.PUSH.ordinal(), BusSystem.get(server).mode(w, pos.east(3), Direction.EAST).ordinal());
            mode(w, pos.east(), Direction.WEST, FaceMode.PULL);
        });
        at(13, () -> {
            eq("tier 5: an upgraded line is as fast", FULL, count(pos.east(4), Items.COBBLESTONE));
            int[] replaced = BusSystem.get(server).convert(w, pos.east(), (TransferBusBlock) TranspoRegistries.ITEM_TRANSFER_BUSES.get(1), true, 64, player);
            eq("tier 5: goes back too", 3, replaced[4]);
            eq("tier 5: and the line knows", 1, tier(pos.east(2)));
        });
    }

    private static int tier(BlockPos pos) {
        return BusGraph.tier(BusSystem.get(server).graph(w).node(pos.asLong()));
    }

    /** What a pipe of another mod may bring grows with what it brings, so the buffer is no limit either. */
    private static void pipe() {
        BlockPos pipe = next();
        w.setBlockAndUpdate(pipe, Blocks.ENCHANTING_TABLE.defaultBlockState());
        line(w, pipe.east(), cable(5), cable(5), cable(5));
        SimpleEnergyStorage to = cell(w, pipe.east(4), 0, MUCH, true, false);
        mode(w, pipe.east(3), Direction.EAST, FaceMode.PUSH);
        long[] first = new long[1];
        long[] sum = new long[1];
        for (int i = 20; i < 60; i++) {
            at(i, () -> {
                long taken = TestPlatform.insertEnergy(w, pipe.east(), Direction.WEST, Integer.MAX_VALUE, true);
                if (first[0] == 0) first[0] = taken;
                sum[0] += taken;
            });
        }
        at(70, () -> {
            check("tier 5: takes a lot from a pipe", first[0] >= 1 << 22, first[0]);
            check("tier 5: and soon all it brings", sum[0] >= 20L * Integer.MAX_VALUE, sum[0]);
            eq("tier 5: and all of that arrives", sum[0], to.amount);
        });
    }

    /** Things that stack only to 16 or not at all fill the stacks of a buffer long before its amount. It has to grow for them, too. */
    private static void growth() {
        BlockPos pos = next();
        w.setBlockAndUpdate(pos, ITEMS.defaultBlockState());
        for (Item item : new Item[]{Items.ENDER_PEARL, Items.SADDLE, Items.COBBLESTONE}) {
            Buffer<ItemKey> buffer = new Buffer<>(TransferBusBlockEntity.at(w, pos).carrier(), ItemTransferKind.INSTANCE, Direction.UP);
            ItemKey key = ItemKey.of(new ItemStack(item));
            long first = Moves.insert(buffer, key, MUCH), last = first;
            for (int i = 0; i < 8; i++) {
                eq("tier 5: the buffer gives back all of it", last, Moves.extract(buffer, key, MUCH));
                last = Moves.insert(buffer, key, MUCH);
            }
            int stack = item.getDefaultInstance().getMaxStackSize();
            check("tier 5: starts with some 64 stacks of " + item, first >= 64L * stack && first <= 72L * stack, first);
            eq("tier 5: grows for " + item, 1025L * stack, last);
        }
        w.removeBlock(pos, false);
    }

    /** Tanks, pumps and batteries stay at four tiers. */
    private static void others() {
        eq("four tiers of tanks", 4, TranspoRegistries.TANKS.size());
        eq("four tiers of pumps", 4, TranspoRegistries.PUMPS.size());
        eq("four tiers of batteries", 4, TranspoRegistries.NETWORK_BATTERIES.size());
        for (BusTier tier : BusTier.values()) {
            check("tier " + tier.level() + " has a limit unless it is the fifth", ItemTransferKind.INSTANCE.amount(tier) == TransferKind.UNLIMITED == (tier == BusTier.TIER_5), ItemTransferKind.INSTANCE.amount(tier));
        }
    }

    static String snapshot() {
        return Long.toString(kept.asLong());
    }

    static void again(String saved) {
        BlockPos pos = BlockPos.of(Long.parseLong(saved));
        eq("restart keeps the fifth tier", 4, tier(pos.east()));
        check("restart keeps its sides", BusSystem.get(server).mode(w, pos.east(), Direction.WEST) == FaceMode.PULL, "");
        ((Container) w.getBlockEntity(pos.east(4))).clearContent();
        ((Container) w.getBlockEntity(pos)).setItem(0, new ItemStack(Items.GOLD_INGOT, 64));
        // All of it in the same tick, but only once the chunk ticks.
        once(() -> count(pos.east(4), Items.GOLD_INGOT) > 0, 400, () -> eq("restart: the fifth tier still moves at once", 64, count(pos.east(4), Items.GOLD_INGOT)));
    }
}
