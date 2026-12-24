package com.github.drewchase.fabric.transpo.test;

import com.github.drewchase.fabric.transpo.block.entity.TankBlockEntity;
import com.github.drewchase.fabric.transpo.block.entity.TransferBusBlockEntity;
import com.github.drewchase.fabric.transpo.bus.Cargo;
import com.github.drewchase.fabric.transpo.bus.FaceMode;
import com.github.drewchase.fabric.transpo.bus.ItemTransferKind;
import com.github.drewchase.fabric.transpo.registry.TranspoRegistries;
import com.github.drewchase.fabric.transpo.storage.BlockStorages;
import com.github.drewchase.fabric.transpo.storage.FluidKey;
import com.github.drewchase.fabric.transpo.storage.FluidStorage;
import com.github.drewchase.fabric.transpo.storage.ItemKey;
import com.github.drewchase.fabric.transpo.storage.Moves;
import com.github.drewchase.fabric.transpo.storage.Storage;
import com.github.drewchase.fabric.transpo.storage.Transaction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.github.drewchase.fabric.transpo.test.TestRig.at;
import static com.github.drewchase.fabric.transpo.test.TestRig.check;
import static com.github.drewchase.fabric.transpo.test.TestRig.eq;
import static com.github.drewchase.fabric.transpo.test.TestRig.mode;
import static com.github.drewchase.fabric.transpo.test.TestRig.next;
import static com.github.drewchase.fabric.transpo.test.TestRig.w;

/** Machines that break their promises, and amounts that do not fit the units of a loader. Nothing may be made or lost. */
final class StorageTests {
    /** It has a block entity, which Forge needs, and no storage of its own. */
    private static final Block MACHINE = Blocks.DAYLIGHT_DETECTOR;
    private static final Map<BlockPos, Liar<ItemKey>> MACHINES = new HashMap<>();
    /** Less than the smallest unit of Forge and NeoForge above a whole number of them. */
    private static final long ODD = FluidStorage.BUCKET / 1000 * 7 + 19;

    private StorageTests() {
    }

    /** Before the world loads, because the loaders ask only once. */
    static void register() {
        BlockStorages.ITEMS.register(MACHINE, (level, pos) -> MACHINES.get(pos));
    }

    static void build() {
        moves();
        push();
        pull();
        oddAmounts();
    }

    /** Promises everything, but then takes and gives only up to {@code most} at once. */
    private static final class Liar<R> implements Storage.Immediate<R> {
        private final R resource;
        private final long most;
        private long amount;

        private Liar(R resource, long amount, long most) {
            this.resource = resource;
            this.amount = amount;
            this.most = most;
        }

        @Override
        public long insert(R resource, long maxAmount, Transaction transaction) {
            return resource.equals(this.resource) ? maxAmount : 0;
        }

        @Override
        public long extract(R resource, long maxAmount, Transaction transaction) {
            return resource.equals(this.resource) ? Math.min(maxAmount, amount) : 0;
        }

        @Override
        public long insertNow(R resource, long maxAmount) {
            long moved = Math.min(insert(resource, maxAmount, null), most);
            amount += moved;
            return moved;
        }

        @Override
        public long extractNow(R resource, long maxAmount) {
            long moved = Math.min(extract(resource, maxAmount, null), most);
            amount -= moved;
            return moved;
        }

        @Override
        public Iterable<Storage.View<R>> views() {
            Liar<R> all = this;
            return amount == 0 ? List.of() : List.of(new Storage.View<>() {
                @Override
                public R getResource() {
                    return resource;
                }

                @Override
                public long extract(R resource, long maxAmount, Transaction transaction) {
                    return all.extract(resource, maxAmount, transaction);
                }
            });
        }
    }

    private static TankBlockEntity tank(BlockPos pos, long amount) {
        w.setBlockAndUpdate(pos, TranspoRegistries.TANKS.get(0).defaultBlockState());
        TankBlockEntity tank = (TankBlockEntity) w.getBlockEntity(pos);
        Moves.insert(tank.group(), FluidKey.of(Fluids.WATER), amount);
        return tank;
    }

    private static void moves() {
        FluidKey water = FluidKey.of(Fluids.WATER);
        long bucket = FluidStorage.BUCKET;
        TankBlockEntity tank = tank(next(), 10 * bucket);
        Liar<FluidKey> machine = new Liar<>(water, 0, 3 * bucket);
        eq("promise: only what arrived counts", 3 * bucket, Moves.move(tank.group(), machine, water, 8 * bucket));
        eq("promise: the rest goes back", 7 * bucket, tank.group().getAmount());
        eq("promise: the machine has its part", 3 * bucket, machine.amount);
        machine.amount = 5 * bucket;
        eq("promise: a source that gives less", 3 * bucket, Moves.move(machine, tank.group(), water, 5 * bucket));
        eq("promise: nothing is made", 12 * bucket, tank.group().getAmount() + machine.amount);
        Liar<FluidKey> other = new Liar<>(water, 0, bucket);
        eq("promise: both break it", bucket, Moves.move(machine, other, water, 2 * bucket));
        eq("promise: still nothing is lost", 2 * bucket, machine.amount + other.amount);
    }

    private static long held(BlockPos bus) {
        return w.getBlockEntity(bus) instanceof TransferBusBlockEntity entity ? entity.held(ItemTransferKind.INSTANCE).stream().mapToLong(Cargo::amount).sum() : 0;
    }

    private static BlockPos line(BlockPos pos) {
        for (int i = 1; i <= 2; i++) w.setBlockAndUpdate(pos.east(i), TranspoRegistries.ITEM_TRANSFER_BUSES.get(2).defaultBlockState());
        mode(w, pos.east(1), Direction.WEST, FaceMode.PULL);
        mode(w, pos.east(2), Direction.EAST, FaceMode.PUSH);
        return pos;
    }

    private static void balance(String name, BlockPos pos, BlockPos chest, Liar<ItemKey> machine) {
        for (int tick = 5; tick <= 200; tick += 39) at(tick, () -> {
            long stored = ((Container) w.getBlockEntity(chest)).countItem(Items.COBBLESTONE);
            eq("promise: " + name + " keeps every item", 256, stored + held(pos.east(1)) + machine.amount);
        });
    }

    private static BlockPos chest(BlockPos pos, int stacks) {
        w.setBlockAndUpdate(pos, Blocks.CHEST.defaultBlockState());
        for (int i = 0; i < stacks; i++) ((Container) w.getBlockEntity(pos)).setItem(i, new ItemStack(Items.COBBLESTONE, 64));
        return pos;
    }

    private static Liar<ItemKey> machine(BlockPos pos, long amount) {
        Liar<ItemKey> machine = new Liar<>(ItemKey.of(new ItemStack(Items.COBBLESTONE)), amount, 5);
        MACHINES.put(pos.immutable(), machine);
        w.setBlockAndUpdate(pos, MACHINE.defaultBlockState());
        return machine;
    }

    private static void push() {
        BlockPos pos = next();
        Liar<ItemKey> machine = machine(pos.east(3), 0);
        BlockPos chest = chest(pos, 4);
        balance("a pipe into a machine that takes less", line(pos), chest, machine);
        at(200, () -> check("promise: the machine still gets items", machine.amount > 0, machine.amount));
    }

    private static void pull() {
        BlockPos pos = next();
        Liar<ItemKey> machine = machine(pos, 256);
        BlockPos chest = chest(pos.east(3), 0);
        balance("a pipe out of a machine that gives less", line(pos), chest, machine);
        at(200, () -> check("promise: the chest still gets items", machine.amount < 256, machine.amount));
    }

    /** Forge and NeoForge count in 1/1000 of a bucket. What is smaller stays where it is. */
    private static void oddAmounts() {
        BlockPos pos = next();
        TankBlockEntity tank = tank(pos, ODD);
        long tried = TestPlatform.extractFluid(w, pos, Direction.UP, Fluids.WATER, FluidStorage.BUCKET, false);
        long out = TestPlatform.extractFluid(w, pos, Direction.UP, Fluids.WATER, FluidStorage.BUCKET, true);
        eq("odd amount: as much as was promised", tried, out);
        check("odd amount: comes out", out > 0 && out <= ODD, out);
        eq("odd amount: the rest stays", ODD - out, tank.group().getAmount());

        BlockPos other = pos.above(3);
        TankBlockEntity full = tank(other, 32 * FluidStorage.BUCKET - ODD);
        long in = TestPlatform.insertFluid(w, other, Direction.UP, Fluids.WATER, FluidStorage.BUCKET, true);
        check("odd room: is filled", in > 0 && in <= ODD, in);
        eq("odd room: only what was taken arrives", 32 * FluidStorage.BUCKET - ODD + in, full.group().getAmount());

        BlockPos from = next();
        TankBlockEntity source = tank(from, ODD), target = tank(from.east(3), 0);
        for (int i = 1; i <= 2; i++) w.setBlockAndUpdate(from.east(i), TranspoRegistries.FLUID_TRANSFER_BUSES.get(2).defaultBlockState());
        mode(w, from.east(1), Direction.WEST, FaceMode.PULL);
        mode(w, from.east(2), Direction.EAST, FaceMode.PUSH);
        at(200, () -> {
            eq("odd amount: a pipe moves all of it", ODD, target.group().getAmount());
            eq("odd amount: and leaves nothing", 0, source.group().getAmount());
        });
    }
}
