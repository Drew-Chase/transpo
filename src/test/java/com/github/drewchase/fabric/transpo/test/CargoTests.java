package com.github.drewchase.fabric.transpo.test;

import com.github.drewchase.fabric.transpo.block.TransferBusBlock;
import com.github.drewchase.fabric.transpo.block.entity.TransferBusBlockEntity;
import com.github.drewchase.fabric.transpo.bus.BusSystem;
import com.github.drewchase.fabric.transpo.bus.Cargo;
import com.github.drewchase.fabric.transpo.bus.FaceMode;
import com.github.drewchase.fabric.transpo.bus.ItemTransferKind;
import com.github.drewchase.fabric.transpo.registry.TranspoRegistries;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.Container;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

import static com.github.drewchase.fabric.transpo.test.TestRig.at;
import static com.github.drewchase.fabric.transpo.test.TestRig.check;
import static com.github.drewchase.fabric.transpo.test.TestRig.eq;
import static com.github.drewchase.fabric.transpo.test.TestRig.mode;
import static com.github.drewchase.fabric.transpo.test.TestRig.next;
import static com.github.drewchase.fabric.transpo.test.TestRig.player;
import static com.github.drewchase.fabric.transpo.test.TestRig.server;
import static com.github.drewchase.fabric.transpo.test.TestRig.w;

/** Items that are on their way while the bus that holds them changes or goes away. */
final class CargoTests {
    private static final int LENGTH = 5;
    /** Long enough to grab some items, and before the first of them arrives. */
    private static final int GRABBED = 60;

    private CargoTests() {
    }

    static void build() {
        convert();
        replace("replaced without updates", Block.UPDATE_CLIENTS);
        replace("broken", Block.UPDATE_ALL);
    }

    private static BlockPos line() {
        BlockPos pos = next();
        w.setBlockAndUpdate(pos, Blocks.CHEST.defaultBlockState());
        w.setBlockAndUpdate(pos.east(LENGTH + 1), Blocks.CHEST.defaultBlockState());
        for (int i = 1; i <= LENGTH; i++) w.setBlockAndUpdate(pos.east(i), TranspoRegistries.ITEM_TRANSFER_BUSES.get(0).defaultBlockState());
        ((Container) w.getBlockEntity(pos)).setItem(0, new ItemStack(Items.COBBLESTONE, 64));
        mode(w, pos.east(), Direction.WEST, FaceMode.PULL);
        mode(w, pos.east(LENGTH), Direction.EAST, FaceMode.PUSH);
        return pos;
    }

    private static long held(BlockPos bus) {
        return w.getBlockEntity(bus) instanceof TransferBusBlockEntity entity ? entity.carrier().held(ItemTransferKind.INSTANCE).stream().mapToLong(Cargo::amount).sum() : -1;
    }

    private static int stored(BlockPos chest) {
        return ((Container) w.getBlockEntity(chest)).countItem(Items.COBBLESTONE);
    }

    private static void convert() {
        BlockPos pos = line();
        at(GRABBED, () -> {
            long before = held(pos.east());
            check("cargo: on its way", before > 0, before);
            int[] replaced = BusSystem.get(server).convert(w, pos.east(), (TransferBusBlock) TranspoRegistries.ITEM_TRANSFER_BUSES.get(1), true, 64, player);
            eq("cargo: the whole line is converted", LENGTH, replaced[0]);
            eq("cargo: kept while converting", before, held(pos.east()));
            check("cargo: the converted bus still pulls", w.getBlockEntity(pos.east()) instanceof TransferBusBlockEntity bus && bus.end(Direction.WEST) == FaceMode.PULL, w.getBlockState(pos.east()));
        });
        at(GRABBED + 300, () -> eq("cargo: everything arrives after converting", 64, stored(pos.east(LENGTH + 1))));
    }

    private static void replace(String how, int flags) {
        BlockPos pos = line();
        at(GRABBED, () -> {
            check("cargo: on its way before it is " + how, held(pos.east()) > 0, held(pos.east()));
            w.setBlock(pos.east(), Blocks.AIR.defaultBlockState(), flags);
            check("cargo: the bus that is " + how + " leaves its line", BusSystem.get(server).mode(w, pos.east(), Direction.WEST) != FaceMode.PULL, "");
            int dropped = w.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(6)).stream().map(ItemEntity::getItem).filter(stack -> stack.is(Items.COBBLESTONE)).mapToInt(ItemStack::getCount).sum();
            eq("cargo: nothing is lost if the bus is " + how, 64, dropped + stored(pos) + stored(pos.east(LENGTH + 1)));
        });
    }
}
