package com.github.drewchase.fabric.transpo.test;

import com.github.drewchase.fabric.transpo.block.BusLink;
import com.github.drewchase.fabric.transpo.block.TransferBusBlock;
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
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ComposterBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Locale;

import static com.github.drewchase.fabric.transpo.test.TestRig.at;
import static com.github.drewchase.fabric.transpo.test.TestRig.cell;
import static com.github.drewchase.fabric.transpo.test.TestRig.check;
import static com.github.drewchase.fabric.transpo.test.TestRig.eq;
import static com.github.drewchase.fabric.transpo.test.TestRig.mode;
import static com.github.drewchase.fabric.transpo.test.TestRig.next;
import static com.github.drewchase.fabric.transpo.test.TestRig.once;
import static com.github.drewchase.fabric.transpo.test.TestRig.player;
import static com.github.drewchase.fabric.transpo.test.TestRig.server;
import static com.github.drewchase.fabric.transpo.test.TestRig.w;

/** A bus forgets how a side was set once the block there is gone, but never what it already took from it. */
final class BrokenBlockTests {
    private static final int LENGTH = 5;
    private static final int FULL = 27 * 64;

    private BrokenBlockTests() {
    }

    static void build() {
        for (TransferKind<?> kind : new TransferKind<?>[]{ItemTransferKind.INSTANCE, FluidTransferKind.INSTANCE, EnergyTransferKind.INSTANCE}) {
            BlockPos pos = next();
            allSides(kind, pos, FaceMode.PULL);
            allSides(kind, pos.south(5), FaceMode.PUSH);
        }
        replaced();
        remembered();
        hidden();
        delivers();
        waits();
        comesBack();
    }

    private static Block bus(TransferKind<?> kind) {
        return TransferBusBlock.of(kind, BusTier.TIER_1);
    }

    private static void machine(TransferKind<?> kind, BlockPos pos) {
        if (kind == EnergyTransferKind.INSTANCE) cell(w, pos, 500, 1000, true, true);
        else w.setBlockAndUpdate(pos, kind == FluidTransferKind.INSTANCE ? TranspoRegistries.TANKS.get(0).defaultBlockState() : Blocks.CHEST.defaultBlockState());
    }

    private static String side(BlockPos bus, Direction side) {
        BlockState state = w.getBlockState(bus);
        String link = state.getBlock() instanceof TransferBusBlock ? state.getValue(TransferBusBlock.side(side)).getSerializedName() : "no bus";
        String shown = w.getBlockEntity(bus) instanceof TransferBusBlockEntity entity ? entity.end(side).name() : "-";
        return link + ", set to " + BusSystem.get(server).mode(w, bus, side) + ", shows " + shown;
    }

    private static boolean forgot(BlockPos bus, Direction side) {
        return w.getBlockState(bus).getValue(TransferBusBlock.side(side)) == BusLink.NONE && BusSystem.get(server).mode(w, bus, side) == FaceMode.IGNORE;
    }

    /** The player breaks half of the blocks, and something else the others. */
    private static void allSides(TransferKind<?> kind, BlockPos bus, FaceMode mode) {
        String name = "broken block: " + kind.type().id() + " " + mode.name().toLowerCase(Locale.ROOT) + " ";
        w.setBlockAndUpdate(bus, bus(kind).defaultBlockState());
        for (Direction side : Direction.values()) {
            machine(kind, bus.relative(side));
            mode(w, bus, side, mode);
        }
        at(10, () -> {
            for (Direction side : Direction.values()) {
                check(name + side + " is set", BusSystem.get(server).mode(w, bus, side) == mode && w.getBlockState(bus).getValue(TransferBusBlock.side(side)) == BusLink.END, side(bus, side));
                if (side.ordinal() % 2 == 0) ((ServerPlayer) player).gameMode.destroyBlock(bus.relative(side));
                else if (side == Direction.UP) w.setBlockAndUpdate(bus.relative(side), Blocks.STONE.defaultBlockState());
                else w.removeBlock(bus.relative(side), false);
            }
        });
        at(13, () -> {
            for (Direction side : Direction.values()) {
                check(name + side + " is forgotten", forgot(bus, side), side(bus, side));
                machine(kind, bus.relative(side));
            }
        });
        at(20, () -> {
            for (Direction side : Direction.values()) {
                check(name + side + " starts new", w.getBlockState(bus).getValue(TransferBusBlock.side(side)) == BusLink.END && BusSystem.get(server).mode(w, bus, side) == FaceMode.IGNORE, side(bus, side));
            }
        });
    }

    /** Some mods upgrade a machine by replacing it. */
    private static void replaced() {
        BlockPos bus = next();
        w.setBlockAndUpdate(bus, bus(ItemTransferKind.INSTANCE).defaultBlockState());
        for (Direction side : new Direction[]{Direction.WEST, Direction.EAST}) {
            w.setBlockAndUpdate(bus.relative(side), Blocks.CHEST.defaultBlockState());
            mode(w, bus, side, FaceMode.PUSH);
        }
        at(10, () -> {
            w.setBlockAndUpdate(bus.west(), Blocks.BARREL.defaultBlockState());
            w.removeBlock(bus.east(), false);
            w.setBlockAndUpdate(bus.east(), Blocks.BARREL.defaultBlockState());
        });
        at(20, () -> {
            for (Direction side : new Direction[]{Direction.WEST, Direction.EAST}) check("broken block: a replaced one keeps its side " + side, BusSystem.get(server).mode(w, bus, side) == FaceMode.PUSH, side(bus, side));
        });
    }

    /** Worlds of older versions have sides that are set, although nothing is there. */
    private static void remembered() {
        BlockPos bus = next();
        w.setBlockAndUpdate(bus, bus(EnergyTransferKind.INSTANCE).defaultBlockState());
        BusSystem.get(server).graph(w).setMode(bus.asLong(), Direction.WEST, FaceMode.PUSH);
        BusSystem.get(server).setMode(w, bus, Direction.EAST, FaceMode.PULL);
        once(() -> forgot(bus, Direction.WEST) && forgot(bus, Direction.EAST), 400, () -> check("broken block: sides of older worlds are forgotten", forgot(bus, Direction.WEST) && forgot(bus, Direction.EAST), side(bus, Direction.WEST) + "; " + side(bus, Direction.EAST)));
    }

    /** On Forge a composter shows no storage while it is full, and a cauldron becomes another block with every fluid. */
    private static void hidden() {
        BlockPos items = next(), fluids = items.south(4);
        w.setBlockAndUpdate(items.below(), Blocks.COMPOSTER.defaultBlockState());
        w.setBlockAndUpdate(items, bus(ItemTransferKind.INSTANCE).defaultBlockState());
        w.setBlockAndUpdate(fluids.below(), Blocks.CAULDRON.defaultBlockState());
        w.setBlockAndUpdate(fluids, bus(FluidTransferKind.INSTANCE).defaultBlockState());
        mode(w, items, Direction.DOWN, FaceMode.PUSH);
        mode(w, fluids, Direction.DOWN, FaceMode.PUSH);
        Block[] cauldrons = {Blocks.WATER_CAULDRON, Blocks.CAULDRON, Blocks.LAVA_CAULDRON, Blocks.CAULDRON};
        for (int i = 0; i <= 8; i++) {
            int level = i;
            at(10 + 10 * i, () -> {
                w.setBlockAndUpdate(items.below(), Blocks.COMPOSTER.defaultBlockState().setValue(ComposterBlock.LEVEL, level));
                w.setBlockAndUpdate(fluids.below(), cauldrons[level % 4].defaultBlockState());
            });
            at(15 + 10 * i, () -> {
                check("broken block: a composter with level " + level + " keeps its side", BusSystem.get(server).mode(w, items, Direction.DOWN) == FaceMode.PUSH, side(items, Direction.DOWN));
                check("broken block: a cauldron keeps its side " + level, BusSystem.get(server).mode(w, fluids, Direction.DOWN) == FaceMode.PUSH, side(fluids, Direction.DOWN));
            });
        }
    }

    private static void chest(BlockPos pos, Item item, int count) {
        w.setBlockAndUpdate(pos, Blocks.CHEST.defaultBlockState());
        for (int i = 0; i * 64 < count; i++) ((Container) w.getBlockEntity(pos)).setItem(i, new ItemStack(item, Math.min(64, count - i * 64)));
    }

    private static int count(BlockPos chest, Item item) {
        return ((Container) w.getBlockEntity(chest)).countItem(item);
    }

    private static long held(BlockPos bus) {
        return w.getBlockEntity(bus) instanceof TransferBusBlockEntity entity ? entity.carrier().held(ItemTransferKind.INSTANCE).stream().mapToLong(Cargo::amount).sum() : 0;
    }

    /** A chest, buses, and another chest. Returns the first chest. */
    private static BlockPos line() {
        BlockPos pos = next();
        chest(pos, Items.COBBLESTONE, 64);
        chest(pos.east(LENGTH + 1), Items.STICK, 0);
        for (int i = 1; i <= LENGTH; i++) w.setBlockAndUpdate(pos.east(i), bus(ItemTransferKind.INSTANCE).defaultBlockState());
        mode(w, pos.east(), Direction.WEST, FaceMode.PULL);
        mode(w, pos.east(LENGTH), Direction.EAST, FaceMode.PUSH);
        return pos;
    }

    /** The source is gone while its items are on their way, and another chest is there two ticks later. */
    private static void delivers() {
        BlockPos pos = line();
        once(() -> held(pos.east()) > 0, 400, () -> {
            int taken = 64 - count(pos, Items.COBBLESTONE);
            check("broken block: items are on their way", held(pos.east()) == taken && taken > 0, held(pos.east()) + " of " + taken);
            w.removeBlock(pos, false);
            at(TestRig.now + 2, () -> chest(pos, Items.DIAMOND, 64));
            at(TestRig.now + 400, () -> {
                eq("broken block: they still arrive", taken, count(pos.east(LENGTH + 1), Items.COBBLESTONE));
                eq("broken block: nothing is taken from the next one", 64, count(pos, Items.DIAMOND));
                check("broken block: the side ends after them", BusSystem.get(server).mode(w, pos.east(), Direction.WEST) == FaceMode.IGNORE, side(pos.east(), Direction.WEST));
            });
        });
    }

    /** The target is full as well, so the items have no place until later. */
    private static void waits() {
        BlockPos pos = line();
        once(() -> held(pos.east()) > 0, 400, () -> {
            int taken = 64 - count(pos, Items.COBBLESTONE);
            w.removeBlock(pos, false);
            chest(pos.east(LENGTH + 1), Items.STICK, FULL);
            at(TestRig.now + 300, () -> {
                eq("broken block: items without a place wait in the bus", taken, held(pos.east()));
                ((Container) w.getBlockEntity(pos.east(LENGTH + 1))).setItem(0, ItemStack.EMPTY);
            });
            at(TestRig.now + 900, () -> {
                eq("broken block: they leave once there is room", taken, count(pos.east(LENGTH + 1), Items.COBBLESTONE));
                check("broken block: the side ends then", forgot(pos.east(), Direction.WEST), side(pos.east(), Direction.WEST));
            });
        });
    }

    /** The target is gone, so its items return. */
    private static void comesBack() {
        BlockPos pos = line();
        once(() -> held(pos.east()) > 0, 400, () -> {
            w.removeBlock(pos.east(LENGTH + 1), false);
            at(TestRig.now + 400, () -> {
                eq("broken block: items return if the target is gone", 64, count(pos, Items.COBBLESTONE));
                check("broken block: the target's side is forgotten", forgot(pos.east(LENGTH), Direction.EAST), side(pos.east(LENGTH), Direction.EAST));
                check("broken block: the source keeps its side", BusSystem.get(server).mode(w, pos.east(), Direction.WEST) == FaceMode.PULL, side(pos.east(), Direction.WEST));
            });
        });
    }
}
