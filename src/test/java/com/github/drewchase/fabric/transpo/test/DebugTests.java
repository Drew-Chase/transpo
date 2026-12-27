package com.github.drewchase.fabric.transpo.test;

import com.github.drewchase.fabric.transpo.block.DebugBlock;
import com.github.drewchase.fabric.transpo.block.entity.DebugBlockEntity;
import com.github.drewchase.fabric.transpo.block.entity.DebugChannel.Mode;
import com.github.drewchase.fabric.transpo.block.entity.TankBlockEntity;
import com.github.drewchase.fabric.transpo.bus.FaceMode;
import com.github.drewchase.fabric.transpo.menu.DebugMenu;
import com.github.drewchase.fabric.transpo.network.DebugNetworking;
import com.github.drewchase.fabric.transpo.network.DebugPackets.SetDebugRow;
import com.github.drewchase.fabric.transpo.registry.TranspoRegistries;
import com.github.drewchase.fabric.transpo.storage.FluidKey;
import com.github.drewchase.fabric.transpo.storage.FluidStorage;
import com.github.drewchase.fabric.transpo.storage.Moves;
import com.github.drewchase.fabric.transpo.storage.SimpleEnergyStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;
import java.util.function.Consumer;

/** The debug block makes and deletes exactly what it is set to, and only for those who may set it. */
final class DebugTests extends TestRig {
    private static final int ENERGY = DebugBlockEntity.ENERGY, ITEMS = DebugBlockEntity.ITEMS, FLUID = DebugBlockEntity.FLUID;
    private static final long MUCH = 1L << 50;
    private static final long MB = FluidStorage.BUCKET / 1000;
    private static BlockPos kept = BlockPos.ZERO;

    private DebugTests() {
    }

    static void build() {
        energy();
        items();
        fluids();
        lines();
        pipes();
        rules();
        saved();
    }

    private static DebugBlockEntity place(BlockPos pos) {
        w.setBlockAndUpdate(pos, TranspoRegistries.DEBUG_BLOCK.defaultBlockState());
        return (DebugBlockEntity) w.getBlockEntity(pos);
    }

    private static int id(Item item) {
        return BuiltInRegistries.ITEM.getId(item);
    }

    private static int id(Fluid fluid) {
        return BuiltInRegistries.FLUID.getId(fluid);
    }

    private static Container chest(BlockPos pos, Item... items) {
        w.setBlockAndUpdate(pos, Blocks.CHEST.defaultBlockState());
        Container chest = (Container) w.getBlockEntity(pos);
        for (int i = 0; i < items.length; i++) chest.setItem(i, new ItemStack(items[i], 64));
        return chest;
    }

    private static TankBlockEntity tank(BlockPos pos, long amount) {
        w.setBlockAndUpdate(pos, TranspoRegistries.TANKS.get(3).defaultBlockState());
        TankBlockEntity tank = (TankBlockEntity) w.getBlockEntity(pos);
        if (amount > 0) Moves.insert(tank.group(), FluidKey.of(Fluids.WATER), amount);
        return tank;
    }

    /** Builds something once its chunk runs, which takes a slow computer a second or longer. Until then a debug block does nothing. */
    private static void running(BlockPos pos, Consumer<BlockPos> scene) {
        DebugBlockEntity probe = place(pos.above(6));
        SimpleEnergyStorage cell = cell(w, pos.above(7), 0, MUCH, true, false);
        probe.set(ENERGY, Mode.MAKE, 1, 0);
        at(1, () -> once(() -> cell.amount > 0, 1_200, () -> scene.accept(pos)));
    }

    /** Ticks after the scene was built. */
    private static void after(int ticks, Runnable step) {
        at(now + ticks, step);
    }

    private static void energy() {
        running(next(), pos -> {
            DebugBlockEntity block = place(pos);
            SimpleEnergyStorage west = cell(w, pos.west(), 0, MUCH, true, false), up = cell(w, pos.above(), 0, 10_000, true, false);
            after(5, () -> eq("debug: does nothing by itself", 0, west.amount + up.amount));
            after(10, () -> block.set(ENERGY, Mode.MAKE, 500, 0));
            after(30, () -> {
                eq("debug: makes energy, one amount for all sides", 20 * 500, west.amount + up.amount);
                check("debug: every side gets some", west.amount > 0 && up.amount > 0, west.amount + " " + up.amount);
            });
            after(60, () -> {
                eq("debug: shows its rate", 500, block.energy().rate());
                eq("debug: counts what it made", 50 * 500, block.energy().total());
                block.set(ENERGY, Mode.DELETE, 300, 0);
            });
            after(70, () -> eq("debug: takes nothing from what only takes", 50 * 500, west.amount + up.amount));
        });

        running(next(), other -> {
            DebugBlockEntity eater = place(other);
            SimpleEnergyStorage from = cell(w, other.east(), 7_100, MUCH, false, true);
            eater.set(ENERGY, Mode.DELETE, 300, 0);
            after(5, () -> from.amount = 7_100);
            after(15, () -> eq("debug: deletes energy", 7_100 - 10 * 300, from.amount));
            after(40, () -> eq("debug: deletes the rest", 0, from.amount));
        });

        running(next(), full -> {
            DebugBlockEntity idle = place(full);
            SimpleEnergyStorage small = cell(w, full.east(), 0, 1_234, true, false);
            idle.set(ENERGY, Mode.MAKE, 1_000, 0);
            after(60, () -> {
                eq("debug: stops when nothing has room", 1_234, small.amount);
                eq("debug: and counts only what went in", 1_234, idle.energy().total());
                eq("debug: its rate is 0 then", 0, idle.energy().rate());
            });
        });
    }

    private static void items() {
        running(next(), pos -> {
            DebugBlockEntity block = place(pos);
            Container chest = chest(pos.east());
            after(10, () -> block.set(ITEMS, Mode.MAKE, 3, id(Items.DIAMOND)));
            after(30, () -> {
                eq("debug: makes items", 60, chest.countItem(Items.DIAMOND));
                block.set(ITEMS, Mode.MAKE, 3, 0);
            });
            after(32, () -> eq("debug: made of nothing chosen, it is cobblestone", 6, chest.countItem(Items.COBBLESTONE)));
            after(33, () -> block.set(ITEMS, Mode.OFF, 3, 0));
            after(40, () -> eq("debug: stops when it is off", 9, chest.countItem(Items.COBBLESTONE)));
        });

        running(next(), other -> {
            DebugBlockEntity eater = place(other);
            Container mixed = chest(other.east(), Items.DIRT, Items.STONE, Items.DIRT, Items.SAND);
            after(10, () -> eater.set(ITEMS, Mode.DELETE, 4, id(Items.DIRT)));
            after(20, () -> {
                eq("debug: deletes what is chosen", 128 - 40, mixed.countItem(Items.DIRT));
                eq("debug: and nothing else", 128, mixed.countItem(Items.STONE) + mixed.countItem(Items.SAND));
                eater.set(ITEMS, Mode.DELETE, 1_000, 0);
            });
            after(25, () -> check("debug: deletes anything", mixed.isEmpty(), ""));
        });
    }

    private static void fluids() {
        running(next(), pos -> {
            DebugBlockEntity block = place(pos);
            TankBlockEntity tank = tank(pos.east(), 0);
            after(10, () -> block.set(FLUID, Mode.MAKE, 250, id(Fluids.LAVA)));
            after(20, () -> {
                eq("debug: makes fluid", 2_500 * MB, tank.group().getAmount());
                check("debug: of the chosen kind", tank.group().getResource().getFluid() == Fluids.LAVA, tank.group().getResource());
                block.set(FLUID, Mode.DELETE, 100, id(Fluids.WATER));
            });
            after(25, () -> {
                eq("debug: leaves other fluid alone", 2_500 * MB, tank.group().getAmount());
                block.set(FLUID, Mode.DELETE, 100, 0);
            });
            after(35, () -> eq("debug: deletes any fluid", 1_500 * MB, tank.group().getAmount()));
            after(60, () -> eq("debug: until it is empty", 0, tank.group().getAmount()));
        });
    }

    /** Our own buses pull from it and push into it. */
    private static void lines() {
        running(next(), pos -> {
            Block bus = TranspoRegistries.ITEM_TRANSFER_BUSES.get(4);
            DebugBlockEntity from = place(pos), to = place(pos.east(4));
            line(w, pos.east(), bus, bus, bus);
            BlockPos power = pos.south(3);
            DebugBlockEntity source = place(power), sink = place(power.east(4));
            line(w, power.east(), cable(5), cable(5), cable(5));
            after(5, () -> {
                for (BlockPos start : new BlockPos[]{pos, power}) {
                    mode(w, start.east(3), Direction.EAST, FaceMode.PUSH);
                    mode(w, start.east(), Direction.WEST, FaceMode.PULL);
                }
                from.set(ITEMS, Mode.MAKE, 5, id(Items.GOLD_INGOT));
                to.set(ITEMS, Mode.DELETE, 1_000, 0);
                source.set(ENERGY, Mode.MAKE, 7_000, 0);
                sink.set(ENERGY, Mode.DELETE, 100_000, 0);
            });
            after(80, () -> {
                check("debug: a bus takes items from it", from.items().total() > 100, from.items().total());
                eq("debug: and all arrive", from.items().total(), to.items().total());
                check("debug: a cable takes energy from it", source.energy().total() > 70 * 7_000, source.energy().total());
                eq("debug: and all of it arrives", source.energy().total(), sink.energy().total());
                check("debug: never more than its amount", from.items().total() <= 75 * 5 && source.energy().total() <= 75 * 7_000, from.items().total() + " " + source.energy().total());
                sink.set(ENERGY, Mode.OFF, 0, 0);
            });
        });
    }

    /** What pipes of other mods see. */
    private static void pipes() {
        running(next(), pos -> {
            DebugBlockEntity block = place(pos);
            after(10, () -> {
                block.set(ENERGY, Mode.MAKE, 100, 0);
                block.set(ITEMS, Mode.MAKE, 100, id(Items.STONE));
                block.set(FLUID, Mode.MAKE, 500, id(Fluids.WATER));
            });
            after(12, () -> {
                eq("debug: trying takes nothing", 100, TestPlatform.extractEnergy(w, pos, Direction.UP, 1_000, false));
                eq("debug: a pipe takes energy", 100, TestPlatform.extractEnergy(w, pos, Direction.UP, 1_000, true));
                eq("debug: once per tick, on all sides together", 0, TestPlatform.extractEnergy(w, pos, Direction.DOWN, 1_000, true));
                eq("debug: a pipe takes items", 100, TestPlatform.extractItem(w, pos, Direction.UP, Items.STONE, 1_000, true));
                eq("debug: and no more items", 0, TestPlatform.extractItem(w, pos, Direction.UP, Items.STONE, 1_000, true));
                eq("debug: a pipe takes fluid", 500 * MB, TestPlatform.extractFluid(w, pos, Direction.UP, Fluids.WATER, FluidStorage.BUCKET, true));
                eq("debug: takes nothing while it makes", 0, TestPlatform.insertItem(w, pos, Direction.UP, Items.STONE, 10, true));
            });
            after(13, () -> {
                eq("debug: a pipe takes all slots", 100, TestPlatform.takeAll(w, pos, Direction.UP));
                block.set(ENERGY, Mode.DELETE, 100, 0);
                block.set(ITEMS, Mode.DELETE, 10, 0);
                block.set(FLUID, Mode.DELETE, 500, 0);
            });
            after(15, () -> {
                eq("debug: a pipe brings energy", 100, TestPlatform.insertEnergy(w, pos, Direction.UP, 1_000, true));
                eq("debug: a pipe brings items", 10, TestPlatform.insertItem(w, pos, Direction.UP, Items.STONE, 64, true));
                eq("debug: no more items in this tick", 0, TestPlatform.insertItem(w, pos, Direction.NORTH, Items.DIRT, 64, true));
                eq("debug: a pipe brings fluid", 500 * MB, TestPlatform.insertFluid(w, pos, Direction.UP, Fluids.LAVA, FluidStorage.BUCKET, true));
                eq("debug: gives nothing while it deletes", 0, TestPlatform.extractEnergy(w, pos, Direction.UP, 1_000, true));
            });
        });
    }

    private static void send(ServerPlayer from, SetDebugRow packet) {
        try {
            var set = DebugNetworking.class.getDeclaredMethod("set", SetDebugRow.class, ServerPlayer.class);
            set.setAccessible(true);
            set.invoke(null, packet, from);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void rules() {
        BlockPos pos = next();
        DebugBlockEntity block = place(pos);
        // Not earlier, because the sound checks of the tanks listen to the player who joined last.
        at(60, () -> {
            ServerPlayer who = PortalTests.real("debugger", w, Vec3.atCenterOf(pos.north(2)));
            SetDebugRow packet = new SetDebugRow(pos, ENERGY, Mode.MAKE.ordinal(), 700, 0);
            who.setGameMode(GameType.SURVIVAL);
            TankTests.click(who, pos, ItemStack.EMPTY);
            check("debug: no screen in survival", !(who.containerMenu instanceof DebugMenu), who.containerMenu);
            who.containerMenu = new DebugMenu(1, w, pos, who);
            send(who, packet);
            check("debug: no change in survival, whatever the client says", block.energy().mode() == Mode.OFF, block.energy().mode());
            ToolTests.wrench(who, pos, Direction.NORTH, true);
            check("debug: no wrench picks it up in survival", w.getBlockState(pos).getBlock() instanceof DebugBlock, w.getBlockState(pos));
            check("debug: it cannot be broken in survival", w.getBlockState(pos).getDestroySpeed(w, pos) < 0 && Block.getDrops(w.getBlockState(pos), w, pos, block, who, who.getMainHandItem()).isEmpty(), "");
            Game.operator(server, who, true);
            check("debug: operators may in survival", DebugBlock.mayUse(who), "");
            Game.operator(server, who, false);
            check("debug: but not once they are none", !DebugBlock.mayUse(who), "");

            who.setGameMode(GameType.CREATIVE);
            who.containerMenu = who.inventoryMenu;
            send(who, packet);
            check("debug: no change without the screen", block.energy().mode() == Mode.OFF, block.energy().mode());
            // NeoForge refuses to open a screen for a player without a real client. ClientSteps opens it with one.
            who.containerMenu = new DebugMenu(2, w, pos, who);
            send(who, new SetDebugRow(pos.above(), ENERGY, Mode.MAKE.ordinal(), 700, 0));
            send(who, new SetDebugRow(pos, 3, Mode.MAKE.ordinal(), 700, 0));
            send(who, new SetDebugRow(pos, -1, Mode.MAKE.ordinal(), 700, 0));
            send(who, new SetDebugRow(pos, ENERGY, 9, 700, 0));
            check("debug: broken packets do nothing", block.energy().mode() == Mode.OFF, block.energy().mode());
            send(who, packet);
            check("debug: and changes it", block.energy().mode() == Mode.MAKE && block.energy().limit() == 700, block.energy().limit());
            send(who, new SetDebugRow(pos, ITEMS, Mode.OFF.ordinal(), Long.MAX_VALUE, Integer.MAX_VALUE));
            check("debug: amounts have a limit, unknown items are none", block.items().limit() == DebugBlockEntity.most(ITEMS) && block.items().resource() == null, block.items().limit());
            send(who, new SetDebugRow(pos, FLUID, Mode.DELETE.ordinal(), -5, -5));
            check("debug: and none below 0", block.fluid().limit() == 0 && block.fluid().resource() == null, block.fluid().limit());
            Game.teleport(who, w, pos.getX() + 12, pos.getY(), pos.getZ(), 0);
            send(who, new SetDebugRow(pos, ENERGY, Mode.DELETE.ordinal(), 1, 0));
            check("debug: not from far away", block.energy().mode() == Mode.MAKE, block.energy().mode());
            who.containerMenu = who.inventoryMenu;
        });
    }

    private static void saved() {
        kept = next();
        DebugBlockEntity block = place(kept);
        block.set(ENERGY, Mode.MAKE, 4_321, 0);
        block.set(ITEMS, Mode.DELETE, 12, id(Items.EMERALD));
        block.set(FLUID, Mode.MAKE, 55, id(Fluids.LAVA));
    }

    static String snapshot() {
        return Long.toString(kept.asLong());
    }

    static void again(String saved) {
        DebugBlockEntity block = (DebugBlockEntity) w.getBlockEntity(BlockPos.of(Long.parseLong(saved)));
        check("restart keeps a debug block", block != null, "");
        if (block == null) return;
        check("restart keeps its energy", block.energy().mode() == Mode.MAKE && block.energy().limit() == 4_321, block.energy().limit());
        check("restart keeps its items", block.items().mode() == Mode.DELETE && block.items().limit() == 12 && block.items().resource() != null && block.items().resource().getItem() == Items.EMERALD, block.items().resource());
        check("restart keeps its fluid", block.fluid().mode() == Mode.MAKE && block.fluid().limit() == 55 * MB && block.fluid().resource() != null && block.fluid().resource().getFluid() == Fluids.LAVA, block.fluid().resource());
    }
}
