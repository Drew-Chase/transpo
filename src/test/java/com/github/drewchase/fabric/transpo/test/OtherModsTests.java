package com.github.drewchase.fabric.transpo.test;

import com.github.drewchase.fabric.transpo.block.ControllerBlock;
import com.github.drewchase.fabric.transpo.block.NetworkControllerBlock;
import com.github.drewchase.fabric.transpo.block.TransferBusBlock;
import com.github.drewchase.fabric.transpo.block.entity.TankBlockEntity;
import com.github.drewchase.fabric.transpo.block.entity.TransferBusBlockEntity;
import com.github.drewchase.fabric.transpo.block.entity.VoidGeneratorBlockEntity;
import com.github.drewchase.fabric.transpo.bus.BusSystem;
import com.github.drewchase.fabric.transpo.bus.FaceMode;
import com.github.drewchase.fabric.transpo.bus.ItemTransferKind;
import com.github.drewchase.fabric.transpo.registry.TranspoRegistries;
import com.github.drewchase.fabric.transpo.storage.FluidKey;
import com.github.drewchase.fabric.transpo.storage.FluidStorage;
import com.github.drewchase.fabric.transpo.storage.Moves;
import com.github.drewchase.fabric.transpo.transfer.ControllerMode;
import com.github.drewchase.fabric.transpo.transfer.Network;
import com.github.drewchase.fabric.transpo.transfer.TransferType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.LongSupplier;

/** Real pipes and cables of other mods, with {@code -Pwith=<folder of their jars>}. Every line lies along the x-axis, from west to east. */
final class OtherModsTests extends TestRig {
    private static final long BUCKET = FluidStorage.BUCKET;

    private OtherModsTests() {
    }

    private static final String[] KINDS = {"item", "fluid", "energy"};
    /** Their pipes and storage blocks for items, fluids and energy. */
    private static final Map<String, String[]> PIPES = Map.of(
            "pipez", new String[]{"item_pipe", "fluid_pipe", "energy_pipe"},
            "oritech", new String[]{"item_pipe", "fluid_pipe", "energy_pipe"},
            "mekanism", new String[]{"basic_logistical_transporter", "basic_mechanical_pipe", "basic_universal_cable"},
            "techreborn", new String[]{"", "", "copper_cable"});
    private static final Map<String, String[]> STORAGES = Map.of(
            "mekanism", new String[]{"basic_bin", "basic_fluid_tank", "basic_energy_cube"},
            "techreborn", new String[]{"crude_storage_unit", "basic_tank_unit", "low_voltage_su"});

    static void build() {
        List<String> tested = new ArrayList<>();
        for (String mod : PIPES.keySet().stream().sorted().toList()) {
            if (!TestPlatform.isLoaded(mod)) continue;
            tested.add(mod);
            for (int i = 0; i < KINDS.length; i++) {
                String pipe = mod + ":" + PIPES.get(mod)[i];
                if (pipe.endsWith(":")) continue;
                into(pipe, KINDS[i]);
                offAndOn(pipe, KINDS[i]);
                pipeFirst(pipe, KINDS[i]);
                outOf(pipe, KINDS[i]);
                direct(pipe, KINDS[i]);
                for (boolean universal : new boolean[]{false, true}) {
                    intoController(pipe, KINDS[i], universal);
                    outOfController(pipe, KINDS[i], universal);
                }
                throughControllers(pipe, KINDS[i]);
                controllerLast(pipe, KINDS[i]);
            }
            for (int i = 0; STORAGES.containsKey(mod) && i < KINDS.length; i++) storage(mod + ":" + STORAGES.get(mod)[i], KINDS[i]);
        }
        if (TestPlatform.isLoaded("mekanism")) {
            twoSources("mekanism:basic_logistical_transporter", 60, 16);
            // Brings more than the first tiers take, so what waits in the bus grows until it is full.
            twoSources("mekanism:advanced_logistical_transporter", 60, 16);
            twoSources("mekanism:advanced_logistical_transporter", 450, 16);
        }
        check("other mods to test with", !tested.isEmpty(), tested);
        if (tested.isEmpty()) at(1, () -> { });
    }

    private static Block bus(String kind) {
        return kind.equals("item") ? TranspoRegistries.ITEM_TRANSFER_BUSES.get(2) : kind.equals("fluid") ? TranspoRegistries.FLUID_TRANSFER_BUSES.get(2) : cable(2);
    }

    /** As a player does, because that is when pipes connect. */
    private static void place(BlockPos pos, String block) {
        w.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        ServerPlayer hand = (ServerPlayer) player;
        hand.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(BuiltInRegistries.ITEM.stream().filter(item -> Game.id(block).equals(BuiltInRegistries.ITEM.getKey(item))).findFirst().orElseThrow()));
        hand.gameMode.useItemOn(hand, w, hand.getMainHandItem(), InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(pos.below()).add(0, .5, 0), Direction.UP, pos.below(), false));
        hand.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
    }

    /** Something full. Returns what is left in it. */
    private static LongSupplier source(BlockPos pos, String kind) {
        if (kind.equals("item")) {
            w.setBlockAndUpdate(pos, Blocks.CHEST.defaultBlockState());
            ((Container) w.getBlockEntity(pos)).setItem(0, new ItemStack(Items.DIRT, 40));
            return () -> ((Container) w.getBlockEntity(pos)).countItem(Items.DIRT);
        }
        if (kind.equals("fluid")) {
            LongSupplier amount = target(pos, kind);
            Moves.insert(((TankBlockEntity) w.getBlockEntity(pos)).group(), FluidKey.of(Fluids.WATER), 10 * BUCKET);
            return amount;
        }
        w.setBlockAndUpdate(pos, TranspoRegistries.VOID_GENERATOR.defaultBlockState());
        TestPlatform.insertItem(w, pos, Direction.UP, Items.DIRT, 64, true);
        return () -> ((VoidGeneratorBlockEntity) w.getBlockEntity(pos)).energyAmount();
    }

    /** Something empty. Returns what arrived. */
    private static LongSupplier target(BlockPos pos, String kind) {
        if (kind.equals("item")) {
            w.setBlockAndUpdate(pos, Blocks.CHEST.defaultBlockState());
            return () -> ((Container) w.getBlockEntity(pos)).countItem(Items.DIRT);
        }
        if (kind.equals("fluid")) {
            w.setBlockAndUpdate(pos, TranspoRegistries.TANKS.get(1).defaultBlockState());
            return () -> ((TankBlockEntity) w.getBlockEntity(pos)).group().getAmount();
        }
        w.setBlockAndUpdate(pos, TranspoRegistries.ENTITY_PORTAL_POWER_MODULE.defaultBlockState());
        return () -> TestPlatform.energy(w, pos, Direction.UP);
    }

    /** What a player does with an empty hand or the mod's wrench: this end takes things out. */
    private static void extract(BlockPos pos, Direction side) {
        BlockState state = w.getBlockState(pos);
        if (state.getBlock().getStateDefinition().getProperty(side.getName()) instanceof IntegerProperty ends) {
            // Oritech's cables only push.
            if (ends.getPossibleValues().contains(2)) w.setBlockAndUpdate(pos, state.setValue(ends, 2));
            return;
        }
        try {
            Object tile = w.getBlockEntity(pos);
            if (tile != null && tile.getClass().getName().startsWith("mekanism.")) {
                Object pipe = tile.getClass().getMethod("getTransmitter").invoke(tile);
                Class<?> type = Class.forName("mekanism.common.lib.transmitter.ConnectionType");
                // The same steps as the Configurator. Without the last ones, the pipe also puts back what it pulled.
                pipe.getClass().getMethod("setConnectionTypeRaw", Direction.class, type).invoke(pipe, side, type.getField("PULL").get(null));
                pipe.getClass().getMethod("onModeChange", Direction.class).invoke(pipe, side);
                pipe.getClass().getMethod("refreshConnections").invoke(pipe);
                pipe.getClass().getMethod("notifyTileChange").invoke(pipe);
                return;
            }
            // Tech Reborn's cables take and give everywhere.
            if (state.getBlock().getClass().getName().startsWith("techreborn.")) return;
            state.getBlock().getClass().getMethod("setExtracting", Level.class, BlockPos.class, Direction.class, boolean.class).invoke(state.getBlock(), w, pos, side, true);
        } catch (ReflectiveOperationException e) {
            e.printStackTrace();
            check("extracting", false, e);
        }
    }

    private static void expect(String name, BlockPos pos, LongSupplier left, LongSupplier arrived) {
        expect(name, 500, pos, left, arrived);
    }

    private static void expect(String name, int end, BlockPos pos, LongSupplier left, LongSupplier arrived) {
        long before = left.getAsLong();
        at(60, () -> System.out.println("RIG info " + name + ": " + show(pos) + ", " + left.getAsLong() + " left, " + arrived.getAsLong() + " arrived"));
        at(end, () -> check(name, arrived.getAsLong() == before && left.getAsLong() == 0, before + " -> " + left.getAsLong() + " left, " + arrived.getAsLong() + " arrived " + show(pos)));
    }

    private static String show(BlockPos pos) {
        StringBuilder text = new StringBuilder();
        for (int i = 1; i < 6; i++) if (!w.getBlockState(pos.east(i)).isAir()) text.append(w.getBlockState(pos.east(i))).append(' ');
        return text.toString().replaceAll("[a-z_]+=(false|none|0),?", "");
    }

    /** source, their pipe, their pipe, bus, bus, bus, target */
    private static void into(String pipe, String kind) {
        BlockPos pos = next();
        LongSupplier left = source(pos, kind), arrived = target(pos.east(6), kind);
        line(w, pos.east(3), bus(kind), bus(kind), bus(kind));
        mode(w, pos.east(5), Direction.EAST, FaceMode.PUSH);
        place(pos.east(1), pipe);
        place(pos.east(2), pipe);
        at(5, () -> extract(pos.east(1), Direction.WEST));
        expect(pipe + " feeds a line", pos, left, arrived);
    }

    /** As {@link #into}, but the pipe is there long before the line is. */
    private static void pipeFirst(String pipe, String kind) {
        BlockPos pos = next();
        LongSupplier left = source(pos, kind), arrived = target(pos.east(6), kind);
        place(pos.east(1), pipe);
        place(pos.east(2), pipe);
        at(5, () -> extract(pos.east(1), Direction.WEST));
        at(40, () -> {
            line(w, pos.east(3), bus(kind), bus(kind), bus(kind));
            mode(w, pos.east(5), Direction.EAST, FaceMode.PUSH);
        });
        expect(pipe + " feeds a line that comes later", 700, pos, left, arrived);
    }

    /** As {@link #into}, but a player switches the side off for a while. */
    private static void offAndOn(String pipe, String kind) {
        BlockPos pos = next(), bus = pos.east(3);
        LongSupplier left = source(pos, kind), arrived = target(pos.east(6), kind);
        line(w, bus, bus(kind), bus(kind), bus(kind));
        mode(w, pos.east(5), Direction.EAST, FaceMode.PUSH);
        place(pos.east(1), pipe);
        place(pos.east(2), pipe);
        // The pipe is connected already, but nothing moved yet.
        BusSystem.get(server).choose(w, bus, Direction.WEST, FaceMode.IGNORE);
        at(5, () -> extract(pos.east(1), Direction.WEST));
        at(60, () -> {
            eq(pipe + ": nothing gets into a side that is off", 0, arrived.getAsLong());
            check(pipe + ": a player can switch it on again", BusSystem.get(server).allows(w, bus, Direction.WEST, ((TransferBusBlock) bus(kind)).kind(), FaceMode.PULL), show(pos));
            BusSystem.get(server).choose(w, bus, Direction.WEST, FaceMode.PULL);
        });
        expect(pipe + " feeds a side that was off", 700, pos, left, arrived);
    }

    /** One source never runs dry, and the other one still gets its turn on the way to the same bus. */
    private static void twoSources(String pipe, int start, int least) {
        for (int tier = 0; tier < 4; tier++) {
            BlockPos pos = next();
            Block bus = TranspoRegistries.ITEM_TRANSFER_BUSES.get(tier);
            BlockPos much = pos, other = pos.east(4).north();
            w.setBlockAndUpdate(much, Blocks.CHEST.defaultBlockState());
            for (int i = 1; i < 5; i++) place(pos.east(i), pipe);
            line(w, pos.east(5), bus, bus);
            LongSupplier gold = () -> ((Container) w.getBlockEntity(pos.east(7))).countItem(Items.GOLD_INGOT);
            w.setBlockAndUpdate(pos.east(7), Blocks.CHEST.defaultBlockState());
            mode(w, pos.east(6), Direction.EAST, FaceMode.PUSH);
            // The target always has room.
            int end = start + 440;
            for (int i = 1; i < end; i++) at(i, () -> {
                for (int slot = 0; slot < 27; slot++) {
                    ((Container) w.getBlockEntity(much)).setItem(slot, new ItemStack(Items.COBBLESTONE, 64));
                    Container target = (Container) w.getBlockEntity(pos.east(7));
                    if (target.getItem(slot).is(Items.COBBLESTONE)) target.setItem(slot, ItemStack.EMPTY);
                }
            });
            at(5, () -> extract(pos.east(1), Direction.WEST));
            // Any earlier, the pipe would bring the cobblestone there.
            at(start, () -> {
                w.setBlockAndUpdate(other, Blocks.CHEST.defaultBlockState());
                extract(pos.east(4), Direction.NORTH);
                ((Container) w.getBlockEntity(other)).setItem(0, new ItemStack(Items.GOLD_INGOT, 16));
            });
            String name = pipe + " brings two things to tier " + (tier + 1) + " from tick " + start;
            at(end, () -> check(name, gold.getAsLong() >= least, gold.getAsLong() + " of 16, " + (w.getBlockEntity(other) instanceof Container chest ? chest.countItem(Items.GOLD_INGOT) : -1) + " left, " + TransferBusBlockEntity.at(w, pos.east(5)).carrier().buffer(ItemTransferKind.INSTANCE, Direction.WEST).total() + " wait"));
        }
    }

    /** source, bus, bus, bus, their pipe, their pipe, target */
    private static void outOf(String pipe, String kind) {
        BlockPos pos = next();
        LongSupplier left = source(pos, kind), arrived = target(pos.east(6), kind);
        place(pos.east(4), pipe);
        place(pos.east(5), pipe);
        line(w, pos.east(1), bus(kind), bus(kind), bus(kind));
        mode(w, pos.east(1), Direction.WEST, FaceMode.PULL);
        at(5, () -> {
            check(pipe + ": the side can push", BusSystem.get(server).allows(w, pos.east(3), Direction.EAST, ((TransferBusBlock) bus(kind)).kind(), FaceMode.PUSH), show(pos));
            BusSystem.get(server).choose(w, pos.east(3), Direction.EAST, FaceMode.PUSH);
            extract(pos.east(4), Direction.WEST);
        });
        expect(pipe + " takes out of a line", pos, left, arrived);
    }

    private static void controller(BlockPos pos, String kind, boolean universal, ControllerMode mode, Network network) {
        if (universal) {
            w.setBlockAndUpdate(pos, UniversalControllerTests.U.withMode(UniversalControllerTests.U.defaultBlockState(), network.getType(), mode));
            ControllerBlock.link(w, pos, network, player);
        } else {
            controller(w, pos, kind.equals("item") ? TranspoRegistries.ITEM_NETWORK_CONTROLLER_BLOCK : kind.equals("fluid") ? TranspoRegistries.FLUID_NETWORK_CONTROLLER_BLOCK : TranspoRegistries.ENERGY_NETWORK_CONTROLLER_BLOCK, mode, network);
        }
    }

    private static Network network(String kind) {
        return net(TransferType.fromId(kind));
    }

    /** source, their pipe, their pipe, Input controller ~ Output controller, bus, target */
    private static void intoController(String pipe, String kind, boolean universal) {
        BlockPos pos = next(), output = pos.south(4);
        Network network = network(kind);
        LongSupplier left = source(pos, kind), arrived = target(output.east(2), kind);
        controller(pos.east(3), kind, universal, ControllerMode.INPUT, network);
        controller(output, kind, universal, ControllerMode.OUTPUT, network);
        w.setBlockAndUpdate(output.east(), bus(kind).defaultBlockState());
        mode(w, output.east(), Direction.EAST, FaceMode.PUSH);
        place(pos.east(1), pipe);
        place(pos.east(2), pipe);
        at(5, () -> extract(pos.east(1), Direction.WEST));
        expect(pipe + " feeds " + (universal ? "a universal controller" : "a controller"), pos, left, arrived);
    }

    /** source, bus, Input controller ~ Output controller, their pipe, their pipe, target */
    private static void outOfController(String pipe, String kind, boolean universal) {
        BlockPos pos = next(), output = pos.south(4);
        Network network = network(kind);
        LongSupplier left = source(pos, kind), arrived = target(output.east(3), kind);
        w.setBlockAndUpdate(pos.east(), bus(kind).defaultBlockState());
        controller(pos.east(2), kind, universal, ControllerMode.INPUT, network);
        controller(output, kind, universal, ControllerMode.OUTPUT, network);
        mode(w, pos.east(), Direction.WEST, FaceMode.PULL);
        place(output.east(1), pipe);
        place(output.east(2), pipe);
        at(5, () -> extract(output.east(1), Direction.WEST));
        expect(pipe + " takes out of " + (universal ? "a universal controller" : "a controller"), output, left, arrived);
    }

    /** source, their pipe, their pipe, Input controller ~ Output controller, their pipe, their pipe, target */
    private static void throughControllers(String pipe, String kind) {
        BlockPos pos = next(), output = pos.south(4);
        Network network = network(kind);
        LongSupplier left = source(pos, kind), arrived = target(output.east(3), kind);
        controller(pos.east(3), kind, false, ControllerMode.INPUT, network);
        controller(output, kind, false, ControllerMode.OUTPUT, network);
        for (BlockPos first : new BlockPos[]{pos, output}) {
            place(first.east(1), pipe);
            place(first.east(2), pipe);
            at(5, () -> extract(first.east(1), Direction.WEST));
        }
        expect(pipe + " goes through a network", 700, pos, left, arrived);
    }

    /** The pipes are there long before the controllers, which get their network even later. */
    private static void controllerLast(String pipe, String kind) {
        BlockPos pos = next(), output = pos.south(4);
        LongSupplier left = source(pos, kind), arrived = target(output.east(3), kind);
        for (BlockPos first : new BlockPos[]{pos, output}) {
            place(first.east(1), pipe);
            place(first.east(2), pipe);
            at(5, () -> extract(first.east(1), Direction.WEST));
        }
        at(40, () -> {
            controller(w, pos.east(3), kind.equals("item") ? TranspoRegistries.ITEM_NETWORK_CONTROLLER_BLOCK : kind.equals("fluid") ? TranspoRegistries.FLUID_NETWORK_CONTROLLER_BLOCK : TranspoRegistries.ENERGY_NETWORK_CONTROLLER_BLOCK, ControllerMode.INPUT, null);
            w.setBlockAndUpdate(output, w.getBlockState(pos.east(3)).setValue(NetworkControllerBlock.MODE, ControllerMode.OUTPUT));
        });
        at(45, () -> extract(output.east(1), Direction.WEST));
        at(80, () -> {
            Network network = network(kind);
            ControllerBlock.link(w, pos.east(3), network, player);
            ControllerBlock.link(w, output, network, player);
        });
        expect(pipe + " connects to controllers that come later", 700, pos, left, arrived);
    }

    /** Between two of our blocks, without a bus. */
    private static void direct(String pipe, String kind) {
        BlockPos pos = next();
        LongSupplier left = source(pos, kind), arrived = target(pos.east(3), kind);
        place(pos.east(1), pipe);
        place(pos.east(2), pipe);
        at(5, () -> extract(pos.east(1), Direction.WEST));
        expect(pipe + " between two blocks", pos, left, arrived);
    }

    /** source, bus, bus, bus, their storage. Then out of it again, on a side that gives something. */
    private static void storage(String block, String kind) {
        BlockPos pos = next(), storage = pos.east(4);
        LongSupplier left;
        if (kind.equals("energy")) {
            var cell = cell(w, pos, 5_000, 1L << 40, true, true);
            left = () -> cell.amount;
        } else {
            left = source(pos, kind);
        }
        long all = left.getAsLong();
        place(storage, block);
        // Its sides can be set once it has ticked.
        at(5, () -> {
            open(storage, Direction.WEST, "INPUT", 0);
            open(storage, Direction.UP, "OUTPUT", 1);
        });
        line(w, pos.east(1), bus(kind), bus(kind), bus(kind));
        mode(w, pos.east(1), Direction.WEST, FaceMode.PULL);
        mode(w, pos.east(3), Direction.EAST, FaceMode.PUSH);
        at(250, () -> {
            // Tech Reborn shows them only where they come out.
            long inside = Math.max(held(storage, Direction.WEST, kind), held(storage, Direction.UP, kind));
            check("a line fills " + block, left.getAsLong() == 0 && inside == all, all + " -> " + left.getAsLong() + " left, " + inside + " in " + show(pos));
            for (int i = 1; i < 4; i++) w.removeBlock(pos.east(i), false);
            for (Direction side : Direction.values()) {
                if (gives(storage, side, kind) <= 0) continue;
                BlockPos bus = storage.relative(side);
                LongSupplier arrived;
                if (kind.equals("energy")) {
                    var cell = cell(w, bus.relative(side), 0, 1L << 40, true, true);
                    arrived = () -> cell.amount;
                } else {
                    arrived = target(bus.relative(side), kind);
                }
                w.setBlockAndUpdate(bus, bus(kind).defaultBlockState());
                mode(w, bus, side.getOpposite(), FaceMode.PULL);
                mode(w, bus, side, FaceMode.PUSH);
                at(500, () -> check("a line empties " + block, arrived.getAsLong() == all, arrived.getAsLong() + " of " + all + " through " + side));
                return;
            }
            check("a line empties " + block, false, "no side gives anything");
        });
    }

    /** Machines of Tech Reborn let items through only where a player allowed it. */
    private static void open(BlockPos pos, Direction side, String way, int slot) {
        Object machine = w.getBlockEntity(pos);
        if (machine == null || !machine.getClass().getName().startsWith("techreborn.blockentity.storage.item.")) return;
        try {
            String root = "reborncore.common.blockentity.SlotConfiguration$";
            Class<?> ways = Class.forName(root + "ExtractConfig"), io = Class.forName(root + "SlotIO"), config = Class.forName(root + "SlotConfig");
            Object slots = machine.getClass().getMethod("getSlotConfiguration").invoke(machine);
            Object holder = slots.getClass().getMethod("getSlotDetails", int.class).invoke(slots, slot);
            Object allowed = config.getConstructor(Direction.class, io, int.class).newInstance(side, io.getConstructor(ways).newInstance(ways.getField(way).get(null)), slot);
            holder.getClass().getMethod("updateSlotConfig", config).invoke(holder, allowed);
        } catch (ReflectiveOperationException e) {
            e.printStackTrace();
            check("open", false, e);
        }
    }

    private static long held(BlockPos pos, Direction side, String kind) {
        return kind.equals("item") ? TestPlatform.items(w, pos, side) : kind.equals("fluid") ? TestPlatform.fluid(w, pos, side) : TestPlatform.energy(w, pos, side);
    }

    private static long gives(BlockPos pos, Direction side, String kind) {
        if (kind.equals("item")) return TestPlatform.extractItem(w, pos, side, Items.DIRT, 1, false);
        return kind.equals("fluid") ? TestPlatform.extractFluid(w, pos, side, Fluids.WATER, BUCKET, false) : TestPlatform.extractEnergy(w, pos, side, 100, false);
    }
}
