package com.github.drewchase.fabric.transpo.test;

import com.github.drewchase.fabric.transpo.block.ControllerBlock;
import com.github.drewchase.fabric.transpo.block.entity.NetworkControllerBlockEntity;
import com.github.drewchase.fabric.transpo.block.entity.TankBlockEntity;
import com.github.drewchase.fabric.transpo.bus.BusSystem;
import com.github.drewchase.fabric.transpo.bus.Carrier;
import com.github.drewchase.fabric.transpo.bus.EnergyTransferKind;
import com.github.drewchase.fabric.transpo.bus.FaceMode;
import com.github.drewchase.fabric.transpo.bus.FluidTransferKind;
import com.github.drewchase.fabric.transpo.bus.ItemTransferKind;
import com.github.drewchase.fabric.transpo.bus.TransferKind;
import com.github.drewchase.fabric.transpo.bus.BusTier;
import com.github.drewchase.fabric.transpo.persistence.BatteryIndex;
import com.github.drewchase.fabric.transpo.persistence.ControllerIndex;
import com.github.drewchase.fabric.transpo.persistence.ControllerIndex.Port;
import com.github.drewchase.fabric.transpo.persistence.TranspoNetworks;
import com.github.drewchase.fabric.transpo.registry.TranspoRegistries;
import com.github.drewchase.fabric.transpo.storage.Energy;
import com.github.drewchase.fabric.transpo.storage.FluidKey;
import com.github.drewchase.fabric.transpo.storage.FluidStorage;
import com.github.drewchase.fabric.transpo.storage.ItemKey;
import com.github.drewchase.fabric.transpo.storage.Moves;
import com.github.drewchase.fabric.transpo.storage.SimpleEnergyStorage;
import com.github.drewchase.fabric.transpo.transfer.ControllerLink;
import com.github.drewchase.fabric.transpo.transfer.ControllerMode;
import com.github.drewchase.fabric.transpo.transfer.Network;
import com.github.drewchase.fabric.transpo.transfer.TransferOrder;
import com.github.drewchase.fabric.transpo.transfer.TransferType;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.Container;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Pipes and cables of other mods straight at a controller, without a bus in between. As in {@link PipeTests}, an enchanting table stands in for them. */
final class ControllerPipeTests extends TestRig {
    private static final long BUCKET = FluidStorage.BUCKET;
    private static final long MUCH = 1L << 40;
    /** The pipe is west of every controller. */
    private static final Direction PIPE = Direction.WEST;
    private static BlockPos kept, keptOutput;

    private ControllerPipeTests() {
    }

    static void build() {
        for (boolean universal : new boolean[]{false, true}) {
            itemsIn(universal);
            itemsOut(universal);
            fluid(universal);
            energy(universal);
        }
        straightThrough();
        batteries();
        severalTypes();
        privateNetwork();
        becomesPrivate();
        wrench();
        strangers();
        strangerInPublic();
        strangerBeforeTheLink();
        memberRemoved();
        severalOwners();
        offWhileFull();
        nowhereToGo();
        pickedUp();
        pickedUpWithFluid();
        spillsBesidePipes();
        spillsAroundBlocks();
        spillsLava();
        movedByCommand();
        commandBeside();
        formerOperator();
        farAway();
        modeChange();
        unlinked();
        broken();
        brokenWithEnergy();
        pipeGone();
        beforeTheLink();
        busBeside();
        chestBeside();
        generator();
        loop();
        slowLine();
        reloaded();
        inTurn();
        keep();
    }

    private static Block block(TransferType type, boolean universal) {
        if (universal) return TranspoRegistries.UNIVERSAL_CONTROLLER;
        return switch (type) {
            case FLUID -> TranspoRegistries.FLUID_NETWORK_CONTROLLER_BLOCK;
            case ENERGY -> TranspoRegistries.ENERGY_NETWORK_CONTROLLER_BLOCK;
            default -> TranspoRegistries.ITEM_NETWORK_CONTROLLER_BLOCK;
        };
    }

    private static void place(BlockPos pos, boolean universal, ControllerMode mode, Network network) {
        TransferType type = network.getType();
        if (!universal) {
            controller(w, pos, block(type, false), mode, network);
            return;
        }
        w.setBlockAndUpdate(pos, UniversalControllerTests.U.withMode(UniversalControllerTests.U.defaultBlockState(), type, mode));
        ControllerBlock.link(w, pos, network, player);
    }

    /** A pipe and a controller east of it. */
    private static BlockPos piped(BlockPos pipe, boolean universal, ControllerMode mode, Network network) {
        w.setBlockAndUpdate(pipe, Blocks.ENCHANTING_TABLE.defaultBlockState());
        place(pipe.east(), universal, mode, network);
        return pipe.east();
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

    private static ItemKey key(Item item) {
        return ItemKey.of(new ItemStack(item));
    }

    /** All that a controller holds, on its way or at the pipe. */
    private static <R> long held(BlockPos pos, TransferKind<R> kind, R resource) {
        Carrier carrier = Carrier.find(w, pos, kind.type());
        if (carrier == null) return 0;
        long sum = carrier.buffer(kind, PIPE).amount(resource);
        for (var cargo : carrier.held(kind)) if (cargo.resource().equals(resource)) sum += cargo.amount();
        return sum;
    }

    private static boolean connected(BlockPos pos, TransferType type) {
        ControllerLink link = ControllerIndex.get(server).get(Port.of(w, pos, type));
        // An Output also remembers a pipe that may not use the network.
        return link != null && link.connects(PIPE) && (link.mode() == ControllerMode.INPUT || BusSystem.get(server).connects(w, pos, PIPE, type));
    }

    private static void every(int from, int to, Runnable action) {
        for (int i = from; i < to; i++) at(i, action);
    }

    private static long push(BlockPos pos, Item item, int amount) {
        return Math.max(0, TestPlatform.insertItem(w, pos, PIPE, item, amount, true));
    }

    private static long pull(BlockPos pos, Item item, int amount) {
        return Math.max(0, TestPlatform.extractItem(w, pos, PIPE, item, amount, true));
    }

    /** pipe, Input controller ~ Output controller, bus, chest */
    private static void itemsIn(boolean universal) {
        String name = (universal ? "universal" : "item") + " controller: ";
        BlockPos pipe = next(), output = pipe.south(4), bus = output.east();
        Network network = net(TransferType.ITEM);
        BlockPos input = piped(pipe, universal, ControllerMode.INPUT, network);
        place(output, universal, ControllerMode.OUTPUT, network);
        w.setBlockAndUpdate(bus, TranspoRegistries.ITEM_TRANSFER_BUSES.get(3).defaultBlockState());
        chest(bus.east(), Items.STICK, 0);
        mode(w, bus, Direction.EAST, FaceMode.PUSH);
        long[] pushed = new long[1];
        at(10, () -> push(input, Items.DIRT, 0));
        at(20, () -> {
            eq(name + "trying puts nothing in", 10, TestPlatform.insertItem(w, input, PIPE, Items.DIRT, 10, false));
            eq(name + "and leaves nothing", 0, held(input, ItemTransferKind.INSTANCE, key(Items.DIRT)));
            eq(name + "an Input gives nothing", 0, pull(input, Items.DIRT, 10));
        });
        every(21, 121, () -> pushed[0] += push(input, Items.DIRT, 4));
        at(300, () -> {
            eq(name + "takes all a pipe brings", 400, pushed[0]);
            eq(name + "every item arrives", pushed[0], count(bus.east(), Items.DIRT));
            check(name + "is connected", connected(input, TransferType.ITEM), "");
        });
    }

    /** chest, bus, Input controller ~ Output controller with a pipe */
    private static void itemsOut(boolean universal) {
        String name = (universal ? "universal" : "item") + " controller: ";
        BlockPos pipe = next(), chest = pipe.south(4), bus = chest.east();
        Network network = net(TransferType.ITEM);
        BlockPos output = piped(pipe, universal, ControllerMode.OUTPUT, network);
        chest(chest, Items.APPLE, 1000);
        w.setBlockAndUpdate(bus, TranspoRegistries.ITEM_TRANSFER_BUSES.get(3).defaultBlockState());
        place(bus.east(), universal, ControllerMode.INPUT, network);
        mode(w, bus, Direction.WEST, FaceMode.PULL);
        long[] taken = new long[1];
        at(60, () -> {
            eq(name + "nothing leaves the chest before a pipe asks", 1000, count(chest, Items.APPLE));
            eq(name + "an Output takes nothing", 0, push(output, Items.APPLE, 1));
        });
        every(61, 260, () -> taken[0] += pull(output, Items.APPLE, 64));
        at(300, () -> {
            check(name + "a pipe takes items out", taken[0] >= 300, taken[0]);
            long moving = held(output, ItemTransferKind.INSTANCE, key(Items.APPLE)) + busHeld(bus);
            eq(name + "no item is lost or doubled", 1000, taken[0] + count(chest, Items.APPLE) + moving);
        });
    }

    private static long busHeld(BlockPos bus) {
        Carrier carrier = Carrier.find(w, bus, TransferType.ITEM);
        long sum = 0;
        if (carrier != null) for (var cargo : carrier.held(ItemTransferKind.INSTANCE)) sum += cargo.amount();
        return sum;
    }

    /** Pipe to pipe through a network, without any bus. */
    private static void fluid(boolean universal) {
        String name = (universal ? "universal" : "fluid") + " controller: ";
        BlockPos pipe = next();
        Network network = net(TransferType.FLUID);
        BlockPos input = piped(pipe, universal, ControllerMode.INPUT, network), output = piped(pipe.south(4), universal, ControllerMode.OUTPUT, network);
        long[] pushed = new long[1], taken = new long[1];
        every(10, 210, () -> {
            pushed[0] += TestPlatform.insertFluid(w, input, PIPE, Fluids.WATER, BUCKET, true);
            taken[0] += TestPlatform.extractFluid(w, output, PIPE, Fluids.WATER, BUCKET, true);
        });
        every(210, 260, () -> taken[0] += TestPlatform.extractFluid(w, output, PIPE, Fluids.WATER, 10 * BUCKET, true));
        at(265, () -> {
            check(name + "fluid flows from pipe to pipe", taken[0] >= 150 * BUCKET, taken[0] / BUCKET);
            FluidKey water = FluidKey.of(Fluids.WATER);
            eq(name + "no drop is lost or doubled", pushed[0], taken[0] + held(input, FluidTransferKind.INSTANCE, water) + held(output, FluidTransferKind.INSTANCE, water));
        });
    }

    private static void energy(boolean universal) {
        String name = (universal ? "universal" : "energy") + " controller: ";
        BlockPos pipe = next(), second = pipe.south(4), cable = second.east(2);
        Network network = net(TransferType.ENERGY);
        BlockPos input = piped(pipe, universal, ControllerMode.INPUT, network), output = piped(second, universal, ControllerMode.OUTPUT, network);
        w.setBlockAndUpdate(cable, cable(2).defaultBlockState());
        SimpleEnergyStorage machine = cell(w, cable.east(), 0, MUCH, true, false);
        mode(w, cable, Direction.EAST, FaceMode.PUSH);
        long[] pushed = new long[1], taken = new long[1];
        every(10, 110, () -> {
            pushed[0] += TestPlatform.insertEnergy(w, input, PIPE, 5000, true);
            taken[0] += TestPlatform.extractEnergy(w, output, PIPE, 1000, true);
        });
        every(110, 160, () -> taken[0] += TestPlatform.extractEnergy(w, output, PIPE, MUCH, true));
        at(165, () -> {
            check(name + "a cable of another mod brings energy", pushed[0] >= 90 * 2000, pushed[0]);
            check(name + "and another one gets some", taken[0] >= 50 * 1000, taken[0]);
            check(name + "a machine at our own cable as well", machine.amount > 0, machine.amount);
            eq(name + "no energy is lost or made", pushed[0], taken[0] + machine.amount + held(input, EnergyTransferKind.INSTANCE, Energy.E) + held(output, EnergyTransferKind.INSTANCE, Energy.E));
        });
    }

    /** Items as well, with several kinds, and what comes out is what went in. */
    private static void straightThrough() {
        BlockPos pipe = next();
        Network network = net(TransferType.ITEM);
        BlockPos input = piped(pipe, false, ControllerMode.INPUT, network), output = piped(pipe.south(4), false, ControllerMode.OUTPUT, network);
        Item[] items = {Items.DIRT, Items.SAND, Items.GRAVEL, Items.ENDER_PEARL, Items.IRON_SWORD};
        long[] pushed = new long[items.length], taken = new long[items.length];
        every(10, 300, () -> {
            for (int i = 0; i < items.length; i++) {
                if (now < 200) pushed[i] += push(input, items[i], 3);
                taken[i] += pull(output, items[i], now < 200 ? 3 : 64);
            }
        });
        at(310, () -> {
            for (int i = 0; i < items.length; i++) {
                check("controllers: pipe to pipe, " + items[i], pushed[i] >= 200, pushed[i]);
                eq("controllers: nothing is lost or doubled, " + items[i], pushed[i], taken[i] + held(input, ItemTransferKind.INSTANCE, key(items[i])) + held(output, ItemTransferKind.INSTANCE, key(items[i])));
            }
        });
    }

    /** A cable of another mod charges the batteries of a network, and another one drains them. */
    private static void batteries() {
        BlockPos pipe = next();
        Network network = net(TransferType.ENERGY);
        BlockPos input = piped(pipe, false, ControllerMode.INPUT, network);
        BatteryTests.bat(pipe.south(2), 3, 0, network);
        long[] pushed = new long[1], taken = new long[1];
        every(10, 60, () -> pushed[0] += TestPlatform.insertEnergy(w, input, PIPE, 4000, true));
        at(70, () -> {
            check("controller: a cable of another mod charges batteries", pushed[0] >= 40 * 4000, pushed[0]);
            eq("controller: all of it is in there", pushed[0], BatteryTests.pool(network) + held(input, EnergyTransferKind.INSTANCE, Energy.E));
            piped(pipe.south(4), false, ControllerMode.OUTPUT, network);
        });
        BlockPos output = pipe.south(4).east();
        every(75, 140, () -> taken[0] += TestPlatform.extractEnergy(w, output, PIPE, 1000, true));
        at(145, () -> {
            check("controller: and another one drains them", taken[0] >= 50 * 1000, taken[0]);
            eq("controller: batteries lose nothing on the way", pushed[0], taken[0] + BatteryTests.pool(network) + held(input, EnergyTransferKind.INSTANCE, Energy.E) + held(output, EnergyTransferKind.INSTANCE, Energy.E));
        });
    }

    /** One pipe that carries everything, at one side of two universal controllers. */
    private static void severalTypes() {
        BlockPos pipe = next(), input = pipe.east(), output = pipe.south(4).east();
        Network[] networks = UniversalControllerTests.nets();
        w.setBlockAndUpdate(pipe, Blocks.ENCHANTING_TABLE.defaultBlockState());
        w.setBlockAndUpdate(pipe.south(4), Blocks.ENCHANTING_TABLE.defaultBlockState());
        UniversalControllerTests.uni(input, ControllerMode.INPUT, ControllerMode.INPUT, ControllerMode.INPUT, networks);
        UniversalControllerTests.uni(output, ControllerMode.OUTPUT, ControllerMode.OUTPUT, ControllerMode.OUTPUT, networks);
        long[] pushed = new long[3], taken = new long[3];
        every(10, 200, () -> {
            if (now < 100) {
                pushed[0] += push(input, Items.DIRT, 4);
                pushed[1] += TestPlatform.insertFluid(w, input, PIPE, Fluids.WATER, BUCKET, true);
                pushed[2] += TestPlatform.insertEnergy(w, input, PIPE, 100, true);
            }
            taken[0] += pull(output, Items.DIRT, 64);
            taken[1] += TestPlatform.extractFluid(w, output, PIPE, Fluids.WATER, 10 * BUCKET, true);
            taken[2] += TestPlatform.extractEnergy(w, output, PIPE, MUCH, true);
        });
        at(205, () -> {
            check("universal controller: one pipe with everything", pushed[0] > 200 && pushed[1] > 50 * BUCKET && pushed[2] > 5000, pushed[0] + " " + pushed[1] / BUCKET + " " + pushed[2]);
            eq("universal controller: all items", pushed[0], taken[0] + held(input, ItemTransferKind.INSTANCE, key(Items.DIRT)) + held(output, ItemTransferKind.INSTANCE, key(Items.DIRT)));
            eq("universal controller: all fluid", pushed[1], taken[1] + held(input, FluidTransferKind.INSTANCE, FluidKey.of(Fluids.WATER)) + held(output, FluidTransferKind.INSTANCE, FluidKey.of(Fluids.WATER)));
            eq("universal controller: all energy", pushed[2], taken[2] + held(input, EnergyTransferKind.INSTANCE, Energy.E) + held(output, EnergyTransferKind.INSTANCE, Energy.E));
        });
    }

    /** An Input and an Output with pipes, and a chest behind another Output. */
    private record Setup(Network network, BlockPos input, BlockPos output, BlockPos chest) {
    }

    private static Setup setup(int apples) {
        BlockPos pipe = next(), source = pipe.south(8), bus = source.east();
        Network network = net(TransferType.ITEM);
        BlockPos input = piped(pipe, false, ControllerMode.INPUT, network), output = piped(pipe.south(4), false, ControllerMode.OUTPUT, network);
        chest(source, Items.APPLE, apples);
        w.setBlockAndUpdate(bus, TranspoRegistries.ITEM_TRANSFER_BUSES.get(4).defaultBlockState());
        controller(w, bus.east(), TranspoRegistries.ITEM_NETWORK_CONTROLLER_BLOCK, ControllerMode.INPUT, network);
        mode(w, bus, Direction.WEST, FaceMode.PULL);
        return new Setup(network, input, output, source);
    }

    private static void setPublic(Network network, boolean on) {
        TranspoNetworks.get(server).update(server, network, network.getName(), Items.REDSTONE, DyeColor.RED, on);
    }

    private static void privateNetwork() {
        Setup s = setup(500);
        setPublic(s.network, false);
        long[] got = new long[1];
        every(10, 60, () -> got[0] += push(s.input, Items.DIRT, 5) + pull(s.output, Items.APPLE, 5));
        at(60, () -> {
            eq("private network: a pipe gets and brings nothing by itself", 0, got[0]);
            eq("private network: nothing left the chest", 500, count(s.chest, Items.APPLE));
            ToolTests.wrench(player, s.input, PIPE, false);
            ToolTests.wrench(player, s.output, PIPE, false);
            check("private network: a member connects it with the wrench", connected(s.input, TransferType.ITEM) && connected(s.output, TransferType.ITEM), "");
        });
        long[] apples = new long[1], dirt = new long[2];
        every(62, 160, () -> {
            apples[0] += pull(s.output, Items.APPLE, 5);
            dirt[0] += push(s.input, Items.DIRT, 5);
            dirt[1] += pull(s.output, Items.DIRT, 64);
        });
        at(160, () -> {
            check("private network: then items come out", apples[0] >= 50, apples[0]);
            check("private network: and go in", dirt[0] >= 200, dirt[0]);
            // Someone else puts a pipe of their own there.
            w.removeBlock(s.input.relative(PIPE), false);
        });
        at(165, () -> w.setBlockAndUpdate(s.input.relative(PIPE), Blocks.ENCHANTING_TABLE.defaultBlockState()));
        every(166, 180, () -> dirt[0] += push(s.input, Items.SAND, 5));
        at(180, () -> {
            check("private network: a new pipe needs the wrench again", !connected(s.input, TransferType.ITEM), "");
            eq("private network: it brought nothing", 0, held(s.input, ItemTransferKind.INSTANCE, key(Items.SAND)));
        });
    }

    private static void becomesPrivate() {
        Setup s = setup(1000);
        long[] got = new long[3];
        every(10, 40, () -> {
            got[0] += pull(s.output, Items.APPLE, 5);
            got[1] += push(s.input, Items.DIRT, 1);
        });
        at(40, () -> {
            check("a public network: connects by itself", got[0] > 50 && got[1] > 20, got[0] + " " + got[1]);
            setPublic(s.network, false);
        });
        at(43, () -> got[2] = count(s.chest, Items.APPLE));
        every(43, 100, () -> {
            eqQuiet("once private: gives nothing", 0, pull(s.output, Items.APPLE, 5));
            eqQuiet("once private: takes nothing", 0, push(s.input, Items.DIRT, 5));
        });
        at(100, () -> {
            check("once private: disconnected", !connected(s.input, TransferType.ITEM) && !connected(s.output, TransferType.ITEM), "");
            eq("once private: nothing more leaves the chest", got[2], count(s.chest, Items.APPLE));
            setPublic(s.network, true);
        });
        at(110, () -> check("public again: connected again", connected(s.input, TransferType.ITEM) && connected(s.output, TransferType.ITEM), ""));
    }

    private static void eqQuiet(String name, long want, long got) {
        if (want != got) eq(name, want, got);
    }

    private static void wrench() {
        Setup s = setup(1000);
        long[] got = new long[1];
        at(10, () -> pull(s.output, Items.APPLE, 5));
        at(20, () -> {
            check("wrench: connected first", connected(s.output, TransferType.ITEM), "");
            check("wrench: used at a controller, no screen", ToolTests.wrench(player, s.output, PIPE, false).consumesAction() && player.containerMenu == player.inventoryMenu, "");
            check("wrench: switches a pipe off", !connected(s.output, TransferType.ITEM), "");
        });
        every(21, 60, () -> got[0] += pull(s.output, Items.APPLE, 5));
        at(60, () -> {
            eq("wrench: an off side gives nothing", 0, got[0]);
            ToolTests.wrench(player, s.output, PIPE, false);
        });
        every(65, 100, () -> got[0] += pull(s.output, Items.APPLE, 5));
        at(100, () -> check("wrench: and switches it on again", got[0] > 50, got[0]));
    }

    private static void strangers() {
        Setup s = setup(10);
        setPublic(s.network, false);
        Player other = TestPlatform.player(w, new GameProfile(UUID.randomUUID(), "other"));
        at(10, () -> pull(s.output, Items.APPLE, 5));
        at(20, () -> {
            ToolTests.wrench(other, s.output, PIPE, false);
            check("wrench: strangers cannot connect a pipe to a private network", !connected(s.output, TransferType.ITEM), "");
        });
        at(30, () -> eq("wrench: so they get nothing", 0, pull(s.output, Items.APPLE, 5)));
    }

    private static Player other(String name) {
        return TestPlatform.player(w, new GameProfile(UUID.randomUUID(), name));
    }

    /** Someone who only used the network while it was public. */
    private static void strangerInPublic() {
        Setup s = setup(1000);
        Player other = other("guest");
        long[] got = new long[2];
        at(10, () -> pull(s.output, Items.APPLE, 5));
        at(15, () -> ToolTests.wrench(other, s.output, PIPE, false));
        at(17, () -> ToolTests.wrench(other, s.output, PIPE, false));
        every(20, 40, () -> got[0] += pull(s.output, Items.APPLE, 5));
        at(40, () -> {
            check("stranger: connects a pipe while the network is public", got[0] > 0 && connected(s.output, TransferType.ITEM), got[0]);
            setPublic(s.network, false);
            eq("stranger: gets nothing from the moment it is private", 0, pull(s.output, Items.APPLE, 5));
        });
        every(41, 60, () -> got[1] += pull(s.output, Items.APPLE, 5));
        at(60, () -> {
            eq("stranger: nor later", 0, got[1]);
            check("stranger: is disconnected", !connected(s.output, TransferType.ITEM), "");
        });
    }

    /** A controller without a network belongs to nobody yet. */
    private static void strangerBeforeTheLink() {
        BlockPos pipe = next(), output = pipe.east();
        Player other = other("early");
        w.setBlockAndUpdate(pipe, Blocks.ENCHANTING_TABLE.defaultBlockState());
        w.setBlockAndUpdate(output, TranspoRegistries.ITEM_NETWORK_CONTROLLER_BLOCK.defaultBlockState());
        at(5, () -> TestPlatform.items(w, output, PIPE));
        at(10, () -> {
            ToolTests.wrench(other, output, PIPE, false);
            Network network = net(TransferType.ITEM);
            setPublic(network, false);
            place(output, false, ControllerMode.OUTPUT, network);
        });
        at(15, () -> TestPlatform.items(w, output, PIPE));
        at(20, () -> {
            check("stranger: the wrench before the link opens nothing", !connected(output, TransferType.ITEM), "");
            ToolTests.wrench(player, output, PIPE, false);
            check("stranger: but the owner can connect it", connected(output, TransferType.ITEM), "");
            // The same controller in another network starts anew.
            Network second = net(TransferType.ITEM);
            setPublic(second, false);
            ControllerBlock.link(w, output, second, player);
        });
        at(25, () -> check("stranger: another network needs the wrench again", !connected(output, TransferType.ITEM), ""));
    }

    private static void memberRemoved() {
        Setup s = setup(1000);
        Player friend = other("friend");
        setPublic(s.network, false);
        TranspoNetworks.get(server).addMember(server, s.network, friend.getUUID(), "friend");
        long[] got = new long[1];
        at(10, () -> pull(s.output, Items.APPLE, 5));
        at(15, () -> {
            ToolTests.wrench(friend, s.output, PIPE, false);
            check("member: connects a pipe", connected(s.output, TransferType.ITEM), "");
        });
        at(30, () -> TranspoNetworks.get(server).removeMember(server, s.network, friend.getUUID()));
        every(31, 60, () -> got[0] += pull(s.output, Items.APPLE, 5));
        at(60, () -> {
            eq("member: gets nothing once removed", 0, got[0]);
            check("member: is disconnected", !connected(s.output, TransferType.ITEM), "");
            TranspoNetworks.get(server).addMember(server, s.network, friend.getUUID(), "friend");
        });
        at(63, () -> check("member: and connected again once they are back", connected(s.output, TransferType.ITEM), ""));
    }

    /** One universal controller with the private networks of two players. */
    private static void severalOwners() {
        BlockPos pipe = next(), pos = pipe.east();
        Player other = other("neighbor");
        Network items = net(TransferType.ITEM), fluids = Network.create(other, TransferType.FLUID, "theirs", Items.BUCKET, DyeColor.BLUE, false);
        TranspoNetworks.get(server).add(fluids);
        setPublic(items, false);
        w.setBlockAndUpdate(pipe, Blocks.ENCHANTING_TABLE.defaultBlockState());
        w.setBlockAndUpdate(pos, TranspoRegistries.UNIVERSAL_CONTROLLER.defaultBlockState());
        ControllerBlock.link(w, pos, items, player);
        ControllerBlock.link(w, pos, fluids, other);
        at(5, () -> {
            TestPlatform.items(w, pos, PIPE);
            TestPlatform.fluid(w, pos, PIPE);
        });
        at(10, () -> {
            // An operator may do everything, so this needs two others.
            ToolTests.wrench(other, pos, PIPE, false);
            check("two owners: each connects only what is theirs", connected(pos, TransferType.FLUID) && !connected(pos, TransferType.ITEM), connected(pos, TransferType.FLUID) + " " + connected(pos, TransferType.ITEM));
        });
    }

    /** Goods that find no target keep an Input side in use, also after it was switched off. */
    private static void offWhileFull() {
        BlockPos pipe = next();
        Network network = net(TransferType.ENERGY);
        BlockPos input = piped(pipe, false, ControllerMode.INPUT, network);
        SimpleEnergyStorage[] machine = new SimpleEnergyStorage[1];
        BlockPos output = pipe.south(4), cable = output.east();
        controller(w, output, TranspoRegistries.ENERGY_NETWORK_CONTROLLER_BLOCK, ControllerMode.OUTPUT, network);
        w.setBlockAndUpdate(cable, cable(2).defaultBlockState());
        machine[0] = cell(w, cable.east(), 0, 1000, true, false);
        mode(w, cable, Direction.EAST, FaceMode.PUSH);
        long[] got = new long[1];
        at(10, () -> TestPlatform.insertEnergy(w, input, PIPE, 1000, false));
        at(40, () -> {
            // Something else fills the machine before the energy gets there.
            got[0] = TestPlatform.insertEnergy(w, input, PIPE, 1000, true);
            machine[0].amount = 1000;
            check("full: energy waits in the controller", held(input, EnergyTransferKind.INSTANCE, Energy.E) > 0, held(input, EnergyTransferKind.INSTANCE, Energy.E));
            ToolTests.wrench(player, input, PIPE, false);
            check("full: the wrench switches the side off", !BusSystem.get(server).connects(w, input, PIPE, TransferType.ENERGY), "");
        });
        at(45, () -> eq("full: then nothing comes in", 0, Math.max(0, TestPlatform.insertEnergy(w, input, PIPE, 1000, true))));
        at(50, () -> {
            ToolTests.wrench(player, input, PIPE, false);
            check("full: and on again", BusSystem.get(server).connects(w, input, PIPE, TransferType.ENERGY), "");
            eq("full: nothing is lost", got[0], machine[0].amount - 1000 + held(input, EnergyTransferKind.INSTANCE, Energy.E));
        });
    }

    /** A generator keeps its energy when nothing has room for it. */
    private static void nowhereToGo() {
        for (boolean universal : new boolean[]{false, true}) {
            String name = "nowhere: " + (universal ? "universal, " : "");
            BlockPos pipe = next();
            Network network = net(TransferType.ENERGY);
            BlockPos input = piped(pipe, universal, ControllerMode.INPUT, network);
            BlockPos battery = pipe.south(2);
            long capacity = BatteryIndex.capacity(BusTier.TIER_1);
            BatteryTests.bat(battery, 1, capacity - 500, network);
            long[] pushed = new long[1];
            every(10, 60, () -> pushed[0] += TestPlatform.insertEnergy(w, input, PIPE, 400, true));
            at(60, () -> {
                eq(name + "a controller takes only what the batteries have room for", 500, pushed[0]);
                eq(name + "and nothing stays in it", 0, held(input, EnergyTransferKind.INSTANCE, Energy.E));
                eq(name + "they are full", capacity, BatteryTests.pool(network));
                eq(name + "a try says the same", 0, Math.max(0, TestPlatform.insertEnergy(w, input, PIPE, 400, false)));
                BatteryIndex.get(server).pool(network.getId()).set(capacity - 700);
            });
            every(61, 90, () -> pushed[0] += TestPlatform.insertEnergy(w, input, PIPE, 400, true));
            at(90, () -> eq(name + "it goes on once there is room", 1200, pushed[0]));
        }

        // Without batteries, for a machine behind an Output.
        BlockPos pipe = next(), output = pipe.south(4), cable = output.east();
        Network network = net(TransferType.ENERGY);
        BlockPos input = piped(pipe, false, ControllerMode.INPUT, network);
        at(9, () -> eq("nowhere: nothing without a target", 0, Math.max(0, TestPlatform.insertEnergy(w, input, PIPE, 400, true))));
        SimpleEnergyStorage[] machine = new SimpleEnergyStorage[1];
        at(10, () -> {
            controller(w, output, TranspoRegistries.ENERGY_NETWORK_CONTROLLER_BLOCK, ControllerMode.OUTPUT, network);
            w.setBlockAndUpdate(cable, cable(2).defaultBlockState());
            machine[0] = cell(w, cable.east(), 0, 1000, true, false);
            mode(w, cable, Direction.EAST, FaceMode.PUSH);
        });
        long[] got = new long[1], used = new long[1];
        every(20, 60, () -> got[0] += TestPlatform.insertEnergy(w, input, PIPE, 400, true));
        at(60, () -> eq("nowhere: a machine gets what fits and no more", 1000, got[0]));
        // It keeps running although nothing is stored on the way.
        every(61, 261, () -> {
            long use = Math.min(20, machine[0].amount);
            machine[0].amount -= use;
            used[0] += use;
            got[0] += TestPlatform.insertEnergy(w, input, PIPE, 400, true);
        });
        at(262, () -> {
            eq("nowhere: a machine that works never waits", 200 * 20, used[0]);
            eq("nowhere: nothing is lost or made", got[0], machine[0].amount + used[0] + held(input, EnergyTransferKind.INSTANCE, Energy.E));
        });

        // A machine and batteries share what one push brings.
        BlockPos third = next(), way = third.south(4).east();
        Network both = net(TransferType.ENERGY);
        BlockPos entry = piped(third, false, ControllerMode.INPUT, both);
        BatteryTests.bat(third.south(2), 1, capacity(300), both);
        controller(w, third.south(4), TranspoRegistries.ENERGY_NETWORK_CONTROLLER_BLOCK, ControllerMode.OUTPUT, both);
        w.setBlockAndUpdate(way, cable(2).defaultBlockState());
        cell(w, way.east(), 0, 200, true, false);
        mode(w, way, Direction.EAST, FaceMode.PUSH);
        at(10, () -> TestPlatform.insertEnergy(w, entry, PIPE, 4000, false));
        at(20, () -> eq("nowhere: the room of all counts together", 500, TestPlatform.insertEnergy(w, entry, PIPE, 4000, true)));

        // A generator that pushes into a cable.
        BlockPos generator = next(), line = generator.east();
        w.setBlockAndUpdate(generator, Blocks.ENCHANTING_TABLE.defaultBlockState());
        w.setBlockAndUpdate(line, cable(2).defaultBlockState());
        cell(w, line.east(), 0, 1000, true, false);
        mode(w, line, Direction.EAST, FaceMode.PUSH);
        long[] into = new long[1];
        every(10, 60, () -> into[0] += Math.max(0, TestPlatform.insertEnergy(w, line, PIPE, 400, true)));
        at(60, () -> eq("nowhere: a cable takes no more either", 1000, into[0]));
    }

    private static long capacity(long free) {
        return BatteryIndex.capacity(BusTier.TIER_1) - free;
    }

    /** The sneaking wrench hands over the controller, and what it holds must not be in the item as well. */
    private static void pickedUp() {
        for (boolean universal : new boolean[]{false, true}) {
            String name = universal ? "picked up universal controller: " : "picked up controller: ";
            BlockPos pipe = next(), output = pipe.south(4), bus = output.east();
            Network network = net(TransferType.ITEM);
            BlockPos input = piped(pipe, universal, ControllerMode.INPUT, network);
            place(output, universal, ControllerMode.OUTPUT, network);
            Block slow = TranspoRegistries.ITEM_TRANSFER_BUSES.get(0);
            line(w, bus, slow, slow, slow);
            chest(bus.east(3), Items.STICK, 0);
            mode(w, bus.east(2), Direction.EAST, FaceMode.PUSH);
            long[] got = new long[1];
            every(10, 60, () -> got[0] += push(input, Items.NETHERITE_SCRAP, 1));
            at(60, () -> {
                check(name + "some is on its way", held(input, ItemTransferKind.INSTANCE, key(Items.NETHERITE_SCRAP)) > 0, "");
                player.getInventory().clearContent();
                ToolTests.wrench(player, input, Direction.UP, true);
                ItemStack item = ToolTests.take(player, block(TransferType.ITEM, universal).asItem());
                eq(name + "is in the hand", 1, item.getCount());
                RecipeTests.place(item, pipe.south(2));
            });
            once(() -> now > 200, 200, () -> {
                long dropped = 0;
                for (ItemEntity entity : w.getEntitiesOfClass(ItemEntity.class, new AABB(input).inflate(8))) if (entity.getItem().is(Items.NETHERITE_SCRAP)) dropped += entity.getItem().getCount();
                eq(name + "nothing is lost or doubled", got[0], dropped + count(bus.east(3), Items.NETHERITE_SCRAP) + held(pipe.south(2), ItemTransferKind.INSTANCE, key(Items.NETHERITE_SCRAP)));
                check(name + "it is still linked", ((NetworkControllerBlockEntity) w.getBlockEntity(pipe.south(2))).getNetwork(TransferType.ITEM) == network, "");
            });
        }
    }

    /** Fluid takes the place of the block, but only after that has dropped. */
    private static void pickedUpWithFluid() {
        BlockPos pipe = next(), bus = pipe.south(8);
        Network network = net(TransferType.FLUID);
        BlockPos output = piped(pipe, false, ControllerMode.OUTPUT, network), input = pipe.south(4).east();
        controller(w, input, TranspoRegistries.FLUID_NETWORK_CONTROLLER_BLOCK, ControllerMode.INPUT, network);
        w.setBlockAndUpdate(input.west(), Blocks.ENCHANTING_TABLE.defaultBlockState());
        every(8, 40, () -> TestPlatform.fluid(w, output, PIPE));
        every(12, 20, () -> TestPlatform.insertFluid(w, input, PIPE, Fluids.WATER, BUCKET, true));
        Block fluidBus = TranspoRegistries.FLUID_TRANSFER_BUSES.get(3);
        w.setBlockAndUpdate(bus.west(), Blocks.ENCHANTING_TABLE.defaultBlockState());
        line(w, bus, fluidBus, fluidBus);
        tank(bus.east(2), 0);
        mode(w, bus.east(), Direction.EAST, FaceMode.PUSH);
        at(38, () -> TestPlatform.insertFluid(w, bus, PIPE, Fluids.WATER, BUCKET, true));
        at(39, () -> {
            TestPlatform.insertFluid(w, bus, PIPE, Fluids.WATER, BUCKET, true);
            check("picked up fluid pipe: holds a bucket", Carrier.find(w, bus, TransferType.FLUID).buffer(FluidTransferKind.INSTANCE, PIPE).amount(FluidKey.of(Fluids.WATER)) >= BUCKET, "");
            player.getInventory().clearContent();
            ToolTests.wrench(player, bus, Direction.UP, true);
            eq("picked up fluid pipe: is in the hand", 1, ToolTests.take(player, fluidBus.asItem()).getCount());
        });
        at(40, () -> {
            check("picked up fluid controller: holds buckets", held(output, FluidTransferKind.INSTANCE, FluidKey.of(Fluids.WATER)) >= BUCKET, "");
            player.getInventory().clearContent();
            ToolTests.wrench(player, output, Direction.UP, true);
            eq("picked up fluid controller: is in the hand", 1, ToolTests.take(player, TranspoRegistries.FLUID_NETWORK_CONTROLLER_BLOCK.asItem()).getCount());
        });
        at(42, () -> check("picked up fluid controller: the water is there", w.getFluidState(output).is(Fluids.WATER) || w.getFluidState(output).getType() == Fluids.WATER, w.getFluidState(output)));
    }

    private static List<BlockPos> spilled(BlockPos around) {
        List<BlockPos> found = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(around.offset(-6, -6, -6), around.offset(6, 6, 6))) if (w.getBlockState(pos).getBlock() instanceof LiquidBlock) found.add(pos.immutable());
        return found;
    }

    /** Before it flows into other checks. */
    private static void dry(BlockPos around) {
        for (BlockPos pos : spilled(around)) w.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
    }

    private static void spillsBesidePipes() {
        BlockPos source = next(), first = source.east();
        for (BlockPos floor : BlockPos.betweenClosed(source.offset(-1, -1, -2), source.offset(7, -1, 2))) w.setBlockAndUpdate(floor, Blocks.STONE.defaultBlockState());
        tank(source, 64 * BUCKET);
        Block slow = TranspoRegistries.FLUID_TRANSFER_BUSES.get(0);
        line(w, first, slow, slow, slow, slow, slow);
        tank(first.east(5), 0);
        w.setBlockAndUpdate(first.north(2), cable(1).defaultBlockState());
        mode(w, first, Direction.WEST, FaceMode.PULL);
        mode(w, first.east(4), Direction.EAST, FaceMode.PUSH);
        at(100, () -> w.destroyBlock(first, false));
        at(101, () -> {
            int buckets = spilled(first).size();
            dry(first);
            check("spill: many buckets were on their way", buckets >= 8, buckets);
            for (int i = 1; i < 5; i++) check("spill: the pipes beside it stay", w.getBlockState(first.east(i)).is(slow), w.getBlockState(first.east(i)));
            check("spill: also a cable", w.getBlockState(first.north(2)).is(cable(1)), w.getBlockState(first.north(2)));
        });
    }

    /** A pipe that holds more than a bucket of what another mod's pipe brought. */
    private static BlockPos filled(Fluid fluid, Runnable then) {
        BlockPos bus = next();
        Block pipe = TranspoRegistries.FLUID_TRANSFER_BUSES.get(3);
        for (BlockPos floor : BlockPos.betweenClosed(bus.offset(-2, -1, -2), bus.offset(3, -1, 2))) w.setBlockAndUpdate(floor, Blocks.STONE.defaultBlockState());
        w.setBlockAndUpdate(bus.west(), Blocks.ENCHANTING_TABLE.defaultBlockState());
        line(w, bus, pipe, pipe);
        tank(bus.east(2), 0);
        mode(w, bus.east(), Direction.EAST, FaceMode.PUSH);
        at(38, () -> TestPlatform.insertFluid(w, bus, PIPE, fluid, BUCKET, true));
        at(39, () -> {
            TestPlatform.insertFluid(w, bus, PIPE, fluid, BUCKET, true);
            check("spill: the pipe holds a bucket", Carrier.find(w, bus, TransferType.FLUID).buffer(FluidTransferKind.INSTANCE, PIPE).amount(FluidKey.of(fluid)) >= BUCKET, "");
            then.run();
        });
        return bus;
    }

    private static void spillsAroundBlocks() {
        BlockPos[] bus = new BlockPos[1];
        bus[0] = filled(Fluids.WATER, () -> w.setBlockAndUpdate(bus[0], Blocks.STONE.defaultBlockState()));
        at(40, () -> {
            int buckets = spilled(bus[0]).size();
            dry(bus[0]);
            check("spill: nothing is lost if a block takes the place of the pipe", buckets >= 1 && w.getBlockState(bus[0]).is(Blocks.STONE), buckets);
        });
    }

    private static void spillsLava() {
        BlockPos[] bus = new BlockPos[1];
        bus[0] = filled(Fluids.LAVA, () -> {
            // The portal checks turn drops off.
            Game.rule(server, "doTileDrops", true);
            w.destroyBlock(bus[0], true);
            Game.rule(server, "doTileDrops", false);
        });
        at(40, () -> {
            List<BlockPos> lava = spilled(bus[0]);
            dry(bus[0]);
            check("spill: lava leaves the place of the dropped pipe free", !lava.isEmpty() && !lava.contains(bus[0]), lava);
            check("spill: where the pipe lies", w.getEntitiesOfClass(ItemEntity.class, new AABB(bus[0]).inflate(1)).stream().anyMatch(entity -> entity.getItem().is(TranspoRegistries.FLUID_TRANSFER_BUSES.get(3).asItem())), "");
        });
    }

    /** As operators do with /clone. */
    private static void movedByCommand() {
        BlockPos source = next(), bus = source.east(), pipe = source.south(4), copy = pipe.south(4);
        Block slow = TranspoRegistries.ITEM_TRANSFER_BUSES.get(0);
        chest(source, Items.APPLE, 640);
        line(w, bus, slow, slow);
        chest(bus.east(2), Items.STICK, 0);
        mode(w, bus, Direction.WEST, FaceMode.PULL);
        mode(w, bus.east(), Direction.EAST, FaceMode.PUSH);
        Network network = net(TransferType.ITEM);
        BlockPos input = piped(pipe, false, ControllerMode.INPUT, network), output = input.south(2);
        place(output, false, ControllerMode.OUTPUT, network);
        line(w, output.east(), slow, slow, slow);
        chest(output.east(4), Items.STICK, 0);
        mode(w, output.east(3), Direction.EAST, FaceMode.PUSH);
        long[] got = new long[1];
        every(10, 60, () -> got[0] += push(input, Items.NETHERITE_SCRAP, 1));
        at(60, () -> {
            check("moved by a command: a pipe holds something", held(bus, ItemTransferKind.INSTANCE, key(Items.APPLE)) > 0, "");
            check("moved by a command: a controller holds something", held(input, ItemTransferKind.INSTANCE, key(Items.NETHERITE_SCRAP)) > 0, "");
            move(bus, copy);
            move(input, copy.east(2));
        });
        at(62, () -> {
            check("moved by a command: is there", w.getBlockState(copy).is(slow) && w.getBlockState(bus).isAir() && w.getBlockState(input).isAir(), "");
            eq("moved by a command: a pipe loses and doubles nothing", 640, count(source, Items.APPLE) + count(bus.east(2), Items.APPLE) + held(copy, ItemTransferKind.INSTANCE, key(Items.APPLE)) + lying(source, Items.APPLE));
            eq("moved by a command: nor does a controller", got[0], count(output.east(4), Items.NETHERITE_SCRAP) + held(copy.east(2), ItemTransferKind.INSTANCE, key(Items.NETHERITE_SCRAP)) + lying(input, Items.NETHERITE_SCRAP));
        });
    }

    /** A command changes a block beside a pipe, and with it only the look of the pipe. */
    private static void commandBeside() {
        BlockPos source = next(), bus = source.east();
        Block slow = TranspoRegistries.ITEM_TRANSFER_BUSES.get(0);
        chest(source, Items.APPLE, 640);
        line(w, bus, slow, slow);
        chest(bus.east(2), Items.STICK, 0);
        mode(w, bus, Direction.WEST, FaceMode.PULL);
        mode(w, bus.east(), Direction.EAST, FaceMode.PUSH);
        at(60, () -> {
            check("command beside a pipe: it holds something", held(bus, ItemTransferKind.INSTANCE, key(Items.APPLE)) > 0, "");
            BlockState before = w.getBlockState(bus);
            BlockPos beside = bus.north();
            Game.command(server, "setblock " + beside.getX() + " " + beside.getY() + " " + beside.getZ() + " minecraft:chest");
            check("command beside a pipe: it looks different", w.getBlockState(bus) != before, before);
            eq("command beside a pipe: nothing is lost", 640, count(source, Items.APPLE) + count(bus.east(2), Items.APPLE) + held(bus, ItemTransferKind.INSTANCE, key(Items.APPLE)));
        });
    }

    /** An operator connects a pipe to a private network of others, and is none anymore later. A chest stands in for a pipe that takes what it gets. */
    private static void formerOperator() {
        BlockPos pipe = next(), output = pipe.east(), source = pipe.south(4), bus = source.east();
        Network network = net(TransferType.ITEM);
        chest(pipe, Items.STICK, 0);
        place(output, false, ControllerMode.OUTPUT, network);
        chest(source, Items.APPLE, 1728);
        w.setBlockAndUpdate(bus, TranspoRegistries.ITEM_TRANSFER_BUSES.get(0).defaultBlockState());
        controller(w, bus.east(), TranspoRegistries.ITEM_NETWORK_CONTROLLER_BLOCK, ControllerMode.INPUT, network);
        mode(w, bus, Direction.WEST, FaceMode.PULL);
        setPublic(network, false);
        GameProfile profile = new GameProfile(UUID.randomUUID(), "operator");
        Game.operator(server, profile, true);
        Player operator = TestPlatform.player(w, profile);
        at(10, () -> TestPlatform.items(w, output, PIPE));
        at(15, () -> ToolTests.wrench(operator, output, PIPE, false));
        once(() -> now > 15 && count(pipe, Items.APPLE) > 0, 300, () -> {
            check("operator: connects a pipe to any network", count(pipe, Items.APPLE) > 0, "");
            Game.operator(server, profile, false);
            // One controller is looked at in each tick, and then what is on its way still arrives or returns.
            at(now + ControllerIndex.get(server).ports().size() * 2 + 200, () -> {
                int got = count(pipe, Items.APPLE);
                at(now + 60, () -> {
                    check("former operator: the pipe gets nothing more", count(pipe, Items.APPLE) == got && count(source, Items.APPLE) > 0, got + " " + count(pipe, Items.APPLE) + " " + count(source, Items.APPLE));
                    Game.operator(server, profile, true);
                    once(() -> count(pipe, Items.APPLE) > got, ControllerIndex.get(server).ports().size() * 2 + 300, () -> {
                        check("operator again: and it goes on", count(pipe, Items.APPLE) > got, "");
                        Game.operator(server, profile, false);
                        // Nothing may move anymore when the server stops, or the statistics do not match after it.
                        w.destroyBlock(bus, false);
                    });
                });
            });
        });
    }

    private static void move(BlockPos from, BlockPos to) {
        String start = from.getX() + " " + from.getY() + " " + from.getZ();
        Game.command(server, "clone " + start + " " + start + " " + to.getX() + " " + to.getY() + " " + to.getZ() + " replace move");
    }

    private static long lying(BlockPos around, Item item) {
        return w.getEntitiesOfClass(ItemEntity.class, new AABB(around).inflate(8)).stream().map(ItemEntity::getItem).filter(stack -> stack.is(item)).mapToLong(ItemStack::getCount).sum();
    }

    /** The network becomes private and public again while nobody is near its Output. A chest stands in for a pipe that takes what it gets. */
    private static void farAway() {
        BlockPos pipe = next(), far = pipe.offset(1600, 0, 0), source = pipe.south(4), bus = source.east(), output = far.east();
        Network network = net(TransferType.ITEM);
        w.setChunkForced(far.getX() >> 4, far.getZ() >> 4, true);
        chest(far, Items.STICK, 0);
        place(output, false, ControllerMode.OUTPUT, network);
        chest(source, Items.APPLE, 640);
        w.setBlockAndUpdate(bus, TranspoRegistries.ITEM_TRANSFER_BUSES.get(4).defaultBlockState());
        controller(w, bus.east(), TranspoRegistries.ITEM_NETWORK_CONTROLLER_BLOCK, ControllerMode.INPUT, network);
        once(() -> now >= 10 && w.isPositionEntityTicking(output), 200, () -> TestPlatform.items(w, output, PIPE));
        once(() -> connected(output, TransferType.ITEM), 400, () -> {
            check("far away: a pipe connects", connected(output, TransferType.ITEM), "");
            w.setChunkForced(far.getX() >> 4, far.getZ() >> 4, false);
            once(() -> !w.isLoaded(output), 1200, () -> {
                check("far away: the chunk is unloaded", !w.isLoaded(output), "");
                setPublic(network, false);
                mode(w, bus, Direction.WEST, FaceMode.PULL);
                at(now + 60, () -> {
                    eq("far away: nothing goes there once the network is private", 640, count(source, Items.APPLE));
                    check("far away: nor is it loaded for that", !w.isLoaded(output), "");
                    setPublic(network, true);
                });
                once(() -> now > 60 && count(source, Items.APPLE) == 0 && w.isLoaded(far) && count(far, Items.APPLE) == 640, 700, () ->
                        eq("far away: public again, and everything arrives", 640, w.getChunkAt(far).getBlockEntity(far) instanceof Container chest ? chest.countItem(Items.APPLE) : 0));
            });
        });
    }

    private static void modeChange() {
        Setup s = setup(100);
        long[] got = new long[2];
        every(10, 40, () -> got[0] += push(s.input, Items.DIRT, 5));
        at(40, () -> ((NetworkControllerBlockEntity) w.getBlockEntity(s.input)).setMode(TransferType.ITEM, ControllerMode.OUTPUT));
        // What was still there may come back out, and apples come as from any Output.
        every(41, 140, () -> {
            eqQuiet("mode: an Output takes nothing", 0, push(s.input, Items.DIRT, 5));
            got[1] += pull(s.input, Items.DIRT, 64) + pull(s.output, Items.DIRT, 64);
            pull(s.input, Items.APPLE, 64);
        });
        at(140, () -> {
            eq("mode: nothing is lost when an Input becomes an Output", got[0], got[1] + held(s.input, ItemTransferKind.INSTANCE, key(Items.DIRT)) + held(s.output, ItemTransferKind.INSTANCE, key(Items.DIRT)));
            eq("mode: it gives items now", 0, count(s.chest, Items.APPLE));
        });
    }

    private static void unlinked() {
        Setup s = setup(100);
        long[] got = new long[2];
        every(10, 40, () -> {
            got[0] += push(s.input, Items.DIRT, 5);
            got[1] += pull(s.output, Items.DIRT, 2);
        });
        at(40, () -> {
            ControllerIndex.get(server).unlink(Port.of(w, s.input, TransferType.ITEM));
            eq("unlinked: takes nothing", 0, push(s.input, Items.DIRT, 5));
        });
        every(41, 100, () -> got[1] += pull(s.output, Items.DIRT, 64));
        at(100, () -> {
            check("unlinked: some had moved", got[1] > 0, got[1]);
            eq("unlinked: nothing is lost", got[0], got[1] + held(s.input, ItemTransferKind.INSTANCE, key(Items.DIRT)) + held(s.output, ItemTransferKind.INSTANCE, key(Items.DIRT)));
            ControllerBlock.link(w, s.input, s.network, player);
        });
        at(110, () -> check("linked again: connected again", connected(s.input, TransferType.ITEM), ""));
    }

    private static void broken() {
        Setup s = setup(0);
        long[] got = new long[1];
        // Nothing takes it on the other side, so both controllers fill up.
        at(10, () -> TestPlatform.items(w, s.output, PIPE));
        every(12, 60, () -> {
            got[0] += push(s.input, Items.DIAMOND, 64);
            TestPlatform.items(w, s.output, PIPE);
        });
        at(60, () -> {
            long there = held(s.input, ItemTransferKind.INSTANCE, key(Items.DIAMOND)) + held(s.output, ItemTransferKind.INSTANCE, key(Items.DIAMOND));
            check("broken: something waits in the controllers", there > 0, there);
            eq("broken: and that is all of it", got[0], there);
            w.destroyBlock(s.input, false);
            w.destroyBlock(s.output, false);
        });
        at(62, () -> {
            long dropped = 0;
            for (ItemEntity entity : w.getEntitiesOfClass(ItemEntity.class, new AABB(s.input).inflate(8))) if (entity.getItem().is(Items.DIAMOND)) dropped += entity.getItem().getCount();
            eq("broken: controllers drop what they hold", got[0], dropped);
        });
    }

    /** Energy cannot drop. */
    private static void brokenWithEnergy() {
        BlockPos pipe = next();
        Network network = net(TransferType.ENERGY);
        BlockPos output = piped(pipe, false, ControllerMode.OUTPUT, network);
        BatteryTests.bat(pipe.south(2), 3, 1_000_000, network);
        for (int i = 10; i < 30; i++) at(i, () -> TestPlatform.energy(w, output, PIPE));
        long[] there = new long[1];
        at(30, () -> {
            there[0] = held(output, EnergyTransferKind.INSTANCE, Energy.E);
            check("broken: energy waits for the pipe", there[0] > 0, there[0]);
            eq("broken: and comes from the batteries", 1_000_000, there[0] + BatteryTests.pool(network));
            w.destroyBlock(output, false);
        });
        at(32, () -> eq("broken: a controller gives its energy back to the batteries", 1_000_000, BatteryTests.pool(network)));
    }

    private static void pipeGone() {
        Setup s = setup(500);
        at(10, () -> {
            pull(s.output, Items.APPLE, 1);
            push(s.input, Items.DIRT, 1);
        });
        at(20, () -> {
            check("pipe gone: both were connected", connected(s.input, TransferType.ITEM) && connected(s.output, TransferType.ITEM), "");
            w.removeBlock(s.input.relative(PIPE), false);
            w.removeBlock(s.output.relative(PIPE), false);
        });
        int[] left = new int[1];
        at(24, () -> {
            check("pipe gone: forgotten", !connected(s.input, TransferType.ITEM) && !connected(s.output, TransferType.ITEM), "");
            left[0] = count(s.chest, Items.APPLE);
        });
        at(80, () -> eq("pipe gone: nothing leaves the chest for it", left[0], count(s.chest, Items.APPLE)));
    }

    /** The pipe is there first, then the controller, and the link last. */
    private static void beforeTheLink() {
        BlockPos pipe = next(), input = pipe.east(), bus = pipe.south(4).east();
        w.setBlockAndUpdate(pipe, Blocks.ENCHANTING_TABLE.defaultBlockState());
        w.setBlockAndUpdate(input, TranspoRegistries.ITEM_NETWORK_CONTROLLER_BLOCK.defaultBlockState());
        long[] got = new long[1];
        every(5, 30, () -> got[0] += push(input, Items.DIRT, 5));
        at(30, () -> {
            eq("no network: a controller takes nothing", 0, got[0]);
            Network network = net(TransferType.ITEM);
            place(input, false, ControllerMode.INPUT, network);
            place(pipe.south(4), false, ControllerMode.OUTPUT, network);
            w.setBlockAndUpdate(bus, TranspoRegistries.ITEM_TRANSFER_BUSES.get(4).defaultBlockState());
            chest(bus.east(), Items.STICK, 0);
            mode(w, bus, Direction.EAST, FaceMode.PUSH);
        });
        every(40, 60, () -> got[0] += push(input, Items.DIRT, 5));
        at(80, () -> {
            eq("no network: until it is linked", 100, got[0]);
            eq("no network: then all arrives", 100, count(bus.east(), Items.DIRT));
        });
    }

    /** Our own buses and controllers look at each other as well, and are no pipes. */
    private static void busBeside() {
        BlockPos pos = next();
        Network network = net(TransferType.ENERGY);
        controller(w, pos, TranspoRegistries.ENERGY_NETWORK_CONTROLLER_BLOCK, ControllerMode.OUTPUT, network);
        w.setBlockAndUpdate(pos.west(), cable(4).defaultBlockState());
        cable(4).setPlacedBy(w, pos.west(), w.getBlockState(pos.west()), player, new ItemStack(cable(4)));
        controller(w, pos.east(), TranspoRegistries.ENERGY_NETWORK_CONTROLLER_BLOCK, ControllerMode.INPUT, network);
        at(20, () -> {
            int sides = ControllerIndex.get(server).get(Port.of(w, pos, TransferType.ENERGY)).sides() | ControllerIndex.get(server).get(Port.of(w, pos.east(), TransferType.ENERGY)).sides();
            eq("controller: a cable of ours beside it is no pipe", 0, sides);
            check("controller: and the cable keeps its side unset", BusSystem.get(server).mode(w, pos.west(), Direction.EAST) == FaceMode.IGNORE, "");
        });
    }

    /** A chest asks for nothing, so a controller leaves it alone, and the wrench opens the screen as always. */
    private static void chestBeside() {
        Setup s = setup(100);
        at(5, () -> {
            chest(s.output.east(), Items.STICK, 0);
            chest(s.input.east(), Items.DIAMOND, 64);
        });
        at(80, () -> {
            eq("controller: puts nothing into a chest", 0, count(s.output.east(), Items.APPLE));
            eq("controller: takes nothing out of one", 64, count(s.input.east(), Items.DIAMOND));
            ToolTests.wrench(player, s.output, Direction.EAST, false);
            eq("controller: the wrench connects no chest", 0, ControllerIndex.get(server).get(Port.of(w, s.output, TransferType.ITEM)).sides());
            player.containerMenu = player.inventoryMenu;
        });
    }

    /** A Void Generator pushes into what is beside it, also into a controller. */
    private static void generator() {
        BlockPos pos = next(), input = pos.east();
        Network network = net(TransferType.ENERGY);
        var generator = ToolTests.gen(pos);
        controller(w, input, TranspoRegistries.ENERGY_NETWORK_CONTROLLER_BLOCK, ControllerMode.INPUT, network);
        BatteryTests.bat(pos.south(2), 1, 0, network);
        at(5, () -> {
            w.setBlockAndUpdate(pos.above(), Blocks.HOPPER.defaultBlockState());
            ((Container) w.getBlockEntity(pos.above())).setItem(0, new ItemStack(Items.DIRT, 10));
        });
        at(150, () -> eq("controller: a Void Generator beside it charges the network", 10, BatteryTests.pool(network) + generator.energyAmount() + held(input, EnergyTransferKind.INSTANCE, Energy.E)));
        at(150, () -> check("controller: and the energy is in the batteries", BatteryTests.pool(network) > 0, BatteryTests.pool(network)));
    }

    /** The pipe behind the Output leads back into the Input. */
    private static void loop() {
        Setup s = setup(0);
        long[] put = new long[1], hand = new long[1];
        at(10, () -> push(s.input, Items.GOLD_INGOT, 0));
        every(11, 20, () -> TestPlatform.items(w, s.output, PIPE));
        at(20, () -> put[0] = push(s.input, Items.GOLD_INGOT, 50));
        every(21, 200, () -> {
            hand[0] += pull(s.output, Items.GOLD_INGOT, 64);
            hand[0] -= push(s.input, Items.GOLD_INGOT, (int) hand[0]);
        });
        at(200, () -> {
            check("loop: items go in", put[0] > 0, put[0]);
            eq("loop: and are neither lost nor doubled", put[0], hand[0] + held(s.input, ItemTransferKind.INSTANCE, key(Items.GOLD_INGOT)) + held(s.output, ItemTransferKind.INSTANCE, key(Items.GOLD_INGOT)));
        });
    }

    /** A tier 1 bus behind the network: goods are on their way in the controller, which saves them and returns them if the line is cut. */
    private static void slowLine() {
        BlockPos pipe = next(), output = pipe.south(4), bus = output.east();
        Network network = net(TransferType.ITEM);
        BlockPos input = piped(pipe, false, ControllerMode.INPUT, network);
        place(output, false, ControllerMode.OUTPUT, network);
        Block slow = TranspoRegistries.ITEM_TRANSFER_BUSES.get(0);
        line(w, bus, slow, slow, slow);
        chest(bus.east(3), Items.STICK, 0);
        mode(w, bus.east(2), Direction.EAST, FaceMode.PUSH);
        long[] got = new long[1];
        every(10, 60, () -> got[0] += push(input, Items.BRICK, 1));
        at(60, () -> {
            check("slow line: some is on its way", !Carrier.find(w, input, TransferType.ITEM).held(ItemTransferKind.INSTANCE).isEmpty(), "");
            w.removeBlock(bus.east(), false);
        });
        at(200, () -> {
            eq("slow line: cut, and nothing is lost", got[0], count(bus.east(3), Items.BRICK) + held(input, ItemTransferKind.INSTANCE, key(Items.BRICK)));
            line(w, bus.east(), slow);
        });
        once(() -> now > 200 && count(bus.east(3), Items.BRICK) == got[0], 2000, () -> eq("slow line: mended, and all arrives", got[0], count(bus.east(3), Items.BRICK)));
    }

    /** /data and similar commands load a block that is in the world. */
    private static void reloaded() {
        BlockPos pipe = next(), output = pipe.south(4), bus = output.east();
        Network network = net(TransferType.ITEM);
        BlockPos input = piped(pipe, true, ControllerMode.INPUT, network);
        place(output, true, ControllerMode.OUTPUT, network);
        Block slow = TranspoRegistries.ITEM_TRANSFER_BUSES.get(0);
        line(w, bus, slow);
        chest(bus.east(), Items.STICK, 0);
        mode(w, bus, Direction.EAST, FaceMode.PUSH);
        long[] got = new long[1];
        every(10, 40, () -> got[0] += push(input, Items.BRICK, 1));
        at(40, () -> {
            NetworkControllerBlockEntity entity = (NetworkControllerBlockEntity) w.getBlockEntity(input);
            long before = held(input, ItemTransferKind.INSTANCE, key(Items.BRICK));
            CompoundTag saved = Game.save(entity);
            entity.load(saved);
            check("reloaded: a controller keeps what it holds", before > 0 && before == held(input, ItemTransferKind.INSTANCE, key(Items.BRICK)), before);
            check("reloaded: and its network", entity.getNetwork(TransferType.ITEM) == network, "");
        });
        once(() -> now > 60 && count(bus.east(), Items.BRICK) >= got[0], 1500, () -> eq("reloaded: everything arrives once", got[0], count(bus.east(), Items.BRICK)));
    }

    /** An Output controller shares between a pipe and a bus as its order says. */
    private static void inTurn() {
        BlockPos pipe = next(), source = pipe.south(4), bus = source.east();
        Network network = net(TransferType.ENERGY);
        BlockPos output = piped(pipe, false, ControllerMode.OUTPUT, network);
        SimpleEnergyStorage from = cell(w, source, 10_000_000, MUCH, false, true), to = cell(w, output.east(2), 0, MUCH, true, false);
        w.setBlockAndUpdate(bus, cable(1).defaultBlockState());
        mode(w, bus, Direction.WEST, FaceMode.PULL);
        controller(w, bus.east(), TranspoRegistries.ENERGY_NETWORK_CONTROLLER_BLOCK, ControllerMode.INPUT, network);
        w.setBlockAndUpdate(output.east(), cable(1).defaultBlockState());
        mode(w, output.east(), Direction.EAST, FaceMode.PUSH);
        ((NetworkControllerBlockEntity) w.getBlockEntity(output)).setOrder(TransferType.ENERGY, TransferOrder.ROUND_ROBIN);
        long[] taken = new long[1];
        every(10, 210, () -> taken[0] += TestPlatform.extractEnergy(w, output, PIPE, MUCH, true));
        at(215, () -> {
            check("in turn: a pipe and a bus at one Output both get their part", taken[0] > 5000 && to.amount > 5000, taken[0] + " " + to.amount);
            eq("in turn: no energy is lost or made", 10_000_000, from.amount + taken[0] + to.amount + held(output, EnergyTransferKind.INSTANCE, Energy.E));
        });
    }

    private static void keep() {
        BlockPos pipe = next();
        Network network = net(TransferType.ITEM);
        kept = piped(pipe, false, ControllerMode.INPUT, network);
        keptOutput = piped(pipe.south(4), true, ControllerMode.OUTPUT, network);
        setPublic(network, false);
        at(10, () -> {
            push(kept, Items.EMERALD, 1);
            TestPlatform.items(w, keptOutput, PIPE);
        });
        at(15, () -> {
            ToolTests.wrench(player, kept, PIPE, false);
            ToolTests.wrench(player, keptOutput, PIPE, false);
        });
        every(20, 40, () -> TestPlatform.items(w, keptOutput, PIPE));
        at(25, () -> eq("controller: takes something to keep", 7, push(kept, Items.EMERALD, 7)));
        at(60, () -> eq("controller: which waits", 7, held(kept, ItemTransferKind.INSTANCE, key(Items.EMERALD)) + held(keptOutput, ItemTransferKind.INSTANCE, key(Items.EMERALD))));
    }

    static String snapshot() {
        // The last thing before the server stops.
        BlockPos spilled = kept.south(8);
        FluidTransferKind.INSTANCE.drop(w, spilled, FluidKey.of(Fluids.WATER), BUCKET);
        return kept.asLong() + " " + keptOutput.asLong() + " " + spilled.asLong();
    }

    static void again(String saved) {
        BlockPos input = BlockPos.of(Long.parseLong(saved.split(" ")[0])), output = BlockPos.of(Long.parseLong(saved.split(" ")[1]));
        BlockPos spilled = BlockPos.of(Long.parseLong(saved.split(" ")[2]));
        check("restart: what spilled in the last moment is there", w.getFluidState(spilled).isSource(), w.getBlockState(spilled));
        eq("restart: controllers keep what a pipe brought", 7, held(input, ItemTransferKind.INSTANCE, key(Items.EMERALD)) + held(output, ItemTransferKind.INSTANCE, key(Items.EMERALD)));
        check("restart: and stay connected, also in a private network", connected(input, TransferType.ITEM) && connected(output, TransferType.ITEM), "");
        long[] got = new long[2];
        every(10, 60, () -> {
            // Nobody takes anything at first, and a pipe that was refused waits a moment.
            if (now >= 15) got[0] += push(input, Items.LAPIS_LAZULI, 1);
            got[1] += pull(output, Items.EMERALD, 64);
            pull(output, Items.LAPIS_LAZULI, 64);
        });
        at(60, () -> {
            eq("restart: the pipe gets what waited", 7, got[1]);
            check("restart: and brings more", got[0] >= 40, got[0]);
        });
    }
}
