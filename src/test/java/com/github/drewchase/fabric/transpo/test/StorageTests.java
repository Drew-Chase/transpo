package com.github.drewchase.fabric.transpo.test;

import com.github.drewchase.fabric.transpo.block.entity.TankBlockEntity;
import com.github.drewchase.fabric.transpo.block.entity.TransferBusBlockEntity;
import com.github.drewchase.fabric.transpo.block.entity.VoidGeneratorBlockEntity;
import com.github.drewchase.fabric.transpo.bus.Cargo;
import com.github.drewchase.fabric.transpo.bus.EnergyTransferKind;
import com.github.drewchase.fabric.transpo.bus.FaceMode;
import com.github.drewchase.fabric.transpo.bus.ItemTransferKind;
import com.github.drewchase.fabric.transpo.registry.TranspoRegistries;
import com.github.drewchase.fabric.transpo.storage.BlockStorages;
import com.github.drewchase.fabric.transpo.storage.Energy;
import com.github.drewchase.fabric.transpo.storage.EnergyStorage;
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
    private static final Map<BlockPos, Storage<ItemKey>> MACHINES = new HashMap<>();
    private static final Map<BlockPos, LiarEnergy> POWERED = new HashMap<>();
    /** Less than the smallest unit of Forge and NeoForge above a whole number of them. */
    private static final long ODD = FluidStorage.BUCKET / 1000 * 7 + 19;

    private static BlockPos stuck;

    private StorageTests() {
    }

    /** Before the world loads, because the loaders ask only once. */
    static void register() {
        BlockStorages.ITEMS.register(MACHINE, (level, pos, side) -> MACHINES.get(pos));
        BlockStorages.ENERGY.register(MACHINE, (level, pos, side) -> POWERED.get(pos));
    }

    /** Places a block that shows this storage on every side. */
    static void machine(BlockPos pos, Storage<ItemKey> storage) {
        MACHINES.put(pos, storage);
        w.setBlockAndUpdate(pos, MACHINE.defaultBlockState());
    }

    static void build() {
        moves();
        push();
        pull();
        energy();
        stuck();
        generator();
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

    /** The same for energy. It can also refuse to take back what it gave. */
    private static final class LiarEnergy implements EnergyStorage, Storage.Immediate<Energy> {
        private final boolean takesBack;
        private long amount;
        private long most;

        private LiarEnergy(long amount, long most, boolean takesBack) {
            this.amount = amount;
            this.most = most;
            this.takesBack = takesBack;
        }

        @Override
        public long insert(long maxAmount, Transaction transaction) {
            return maxAmount;
        }

        @Override
        public long extract(long maxAmount, Transaction transaction) {
            return Math.min(maxAmount, amount);
        }

        @Override
        public long insertNow(Energy resource, long maxAmount) {
            long moved = takesBack ? Math.min(maxAmount, most) : 0;
            amount += moved;
            return moved;
        }

        @Override
        public long extractNow(Energy resource, long maxAmount) {
            long moved = Math.min(maxAmount, amount);
            amount -= moved;
            return moved;
        }

        @Override
        public long getAmount() {
            return amount;
        }

        @Override
        public long getCapacity() {
            return Long.MAX_VALUE;
        }
    }

    private static LiarEnergy powered(BlockPos pos, long amount, long most, boolean takesBack) {
        LiarEnergy machine = new LiarEnergy(amount, most, takesBack);
        POWERED.put(pos.immutable(), machine);
        w.setBlockAndUpdate(pos, MACHINE.defaultBlockState());
        return machine;
    }

    private static long energyIn(BlockPos cable) {
        return w.getBlockEntity(cable) instanceof TransferBusBlockEntity entity ? entity.carrier().held(EnergyTransferKind.INSTANCE).stream().mapToLong(Cargo::amount).sum() : 0;
    }

    /** The target takes less than it promised, and the source does not take the rest back. */
    private static void energy() {
        BlockPos pos = next();
        LiarEnergy source = powered(pos, 100_000, Long.MAX_VALUE, false), target = powered(pos.east(3), 0, 100, true);
        for (int i = 1; i <= 2; i++) w.setBlockAndUpdate(pos.east(i), TestRig.cable(1).defaultBlockState());
        mode(w, pos.east(1), Direction.WEST, FaceMode.PULL);
        mode(w, pos.east(2), Direction.EAST, FaceMode.PUSH);
        for (int tick = 3; tick < 200; tick += 7) at(tick, () -> eq("promise: a cable loses no energy", 100_000, source.getAmount() + target.getAmount() + energyIn(pos.east())));
        at(100, () -> check("promise: the machine still gets energy", target.getAmount() > 0, target.getAmount()));
        at(150, () -> target.most = 0);
        at(180, () -> {
            check("promise: the rest waits in the cable", energyIn(pos.east()) > 0 && energyIn(pos.east()) <= 256, energyIn(pos.east()));
            target.most = Long.MAX_VALUE;
        });
        at(200, () -> eq("promise: the rest arrives later", 0, energyIn(pos.east())));
    }

    /** Ends with a rest in the cable, which must be there after a restart as well. */
    private static void stuck() {
        BlockPos pos = next();
        powered(pos, 1_000, 0, false);
        powered(pos.east(2), 0, 0, true);
        w.setBlockAndUpdate(pos.east(), TestRig.cable(1).defaultBlockState());
        mode(w, pos.east(), Direction.WEST, FaceMode.PULL);
        mode(w, pos.east(), Direction.EAST, FaceMode.PUSH);
        at(60, () -> eq("promise: a cable stops pulling while it holds a rest", 256, energyIn(pos.east())));
        stuck = pos.east();
    }

    static String snapshot() {
        return stuck.asLong() + " " + energyIn(stuck);
    }

    static void again(String saved) {
        BlockPos pos = BlockPos.of(Long.parseLong(saved.split(" ")[0]));
        eq("restart keeps the rest in a cable", Long.parseLong(saved.split(" ")[1]), energyIn(pos));
    }

    private static void generator() {
        BlockPos pos = next();
        w.setBlockAndUpdate(pos, TranspoRegistries.VOID_GENERATOR.defaultBlockState());
        LiarEnergy target = powered(pos.east(), 0, 3, true);
        TestPlatform.insertItem(w, pos, Direction.UP, Items.COBBLESTONE, 64, true);
        at(5, () -> eq("promise: a generator loses no energy", 64, target.getAmount() + ((VoidGeneratorBlockEntity) w.getBlockEntity(pos)).energyAmount()));
        at(5, () -> check("promise: the machine next to it gets some", target.getAmount() > 0, target.getAmount()));
    }

    private static TankBlockEntity tank(BlockPos pos, long amount) {
        w.setBlockAndUpdate(pos, TranspoRegistries.TANKS.get(0).defaultBlockState());
        TankBlockEntity tank = (TankBlockEntity) w.getBlockEntity(pos);
        Moves.insert(tank.group(), FluidKey.of(Fluids.WATER), amount);
        return tank;
    }

    /** For storages that always take the rest back. */
    private static <R> long move(Storage<R> from, Storage<R> to, R resource, long amount) {
        return Moves.move(from, to, resource, amount, rest -> check("promise: the source takes the rest back", false, rest));
    }

    private static void moves() {
        FluidKey water = FluidKey.of(Fluids.WATER);
        long bucket = FluidStorage.BUCKET;
        TankBlockEntity tank = tank(next(), 10 * bucket);
        Liar<FluidKey> machine = new Liar<>(water, 0, 3 * bucket);
        eq("promise: only what arrived counts", 3 * bucket, move(tank.group(), machine, water, 8 * bucket));
        eq("promise: the rest goes back", 7 * bucket, tank.group().getAmount());
        eq("promise: the machine has its part", 3 * bucket, machine.amount);
        machine.amount = 5 * bucket;
        eq("promise: a source that gives less", 3 * bucket, move(machine, tank.group(), water, 5 * bucket));
        eq("promise: nothing is made", 12 * bucket, tank.group().getAmount() + machine.amount);
        Liar<FluidKey> other = new Liar<>(water, 0, bucket);
        eq("promise: both break it", bucket, move(machine, other, water, 2 * bucket));
        eq("promise: still nothing is lost", 2 * bucket, machine.amount + other.amount);
    }

    private static long held(BlockPos bus) {
        return w.getBlockEntity(bus) instanceof TransferBusBlockEntity entity ? entity.carrier().held(ItemTransferKind.INSTANCE).stream().mapToLong(Cargo::amount).sum() : 0;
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
