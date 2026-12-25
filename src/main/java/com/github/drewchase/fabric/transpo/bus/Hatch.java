package com.github.drewchase.fabric.transpo.bus;

import com.github.drewchase.fabric.transpo.block.TransferBusBlock;
import com.github.drewchase.fabric.transpo.block.entity.TransferBusBlockEntity;
import com.github.drewchase.fabric.transpo.storage.Energy;
import com.github.drewchase.fabric.transpo.storage.EnergyStorage;
import com.github.drewchase.fabric.transpo.storage.Slots;
import com.github.drewchase.fabric.transpo.storage.Storage;
import com.github.drewchase.fabric.transpo.storage.Transaction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * How pipes and cables of other mods see one side of a bus. They can put things in wherever the side does not push, which makes a
 * side that nobody set yet receive them, and they can take things out where it does. On a client it only shows that there is a
 * connection.
 */
public record Hatch<R>(TransferKind<R> kind, Level level, BlockPos pos, Direction side) implements Slots<R> {
    /** Null on a side that a player switched off. */
    public static <R> @Nullable Hatch<R> find(TransferKind<R> kind, @Nullable Level level, BlockPos pos, @Nullable Direction side) {
        if (level == null || side == null) return null;
        if (level instanceof ServerLevel && level.getBlockEntity(pos) instanceof TransferBusBlockEntity bus) {
            // Also at a side that is off: some pipes become another block then, and a player can still set the side for that one.
            bus.touch(side);
            if (bus.isClosed(side)) return null;
        }
        return new Hatch<>(kind, level, pos.immutable(), side);
    }

    public static @Nullable EnergyStorage energy(@Nullable Level level, BlockPos pos, @Nullable Direction side) {
        Hatch<Energy> hatch = find(EnergyTransferKind.INSTANCE, level, pos, side);
        return hatch == null ? null : new OfEnergy(hatch);
    }

    static boolean isBus(@Nullable Storage<?> storage) {
        return storage instanceof Hatch<?> || storage instanceof OfEnergy;
    }

    private @Nullable FaceMode mode() {
        if (!(level instanceof ServerLevel server) || !(level.getBlockState(pos).getBlock() instanceof TransferBusBlock)) return null;
        return BusSystem.get(server.getServer()).mode(server, pos, side);
    }

    private @Nullable Buffer<R> buffer() {
        return level.getBlockEntity(pos) instanceof TransferBusBlockEntity bus ? bus.buffer(kind, side) : null;
    }

    /** Some pipes keep a hatch for long, and the bus may have forgotten them meanwhile. */
    private void used(TransferBusBlockEntity bus) {
        if (!bus.isTouched(side) && !bus.isClosed(side)) bus.touch(side);
    }

    @Override
    public boolean supportsInsertion() {
        return mode() != FaceMode.PUSH;
    }

    @Override
    public boolean supportsExtraction() {
        return mode() != FaceMode.PULL;
    }

    @Override
    public long insert(R resource, long maxAmount, Transaction transaction) {
        FaceMode mode = mode();
        if (mode == null || mode == FaceMode.PUSH || maxAmount <= 0) return 0;
        ServerLevel server = (ServerLevel) level;
        TransferBusBlockEntity bus = TransferBusBlockEntity.at(server, pos);
        used(bus);
        Buffer<R> buffer = bus.buffer(kind, side);
        long amount = BusSystem.get(server.getServer()).wanted(server, Face.ofBus(level.dimension(), pos, side), kind, buffer, resource, Math.min(maxAmount, buffer.room(resource)));
        return amount <= 0 ? 0 : buffer.insert(resource, amount, transaction);
    }

    @Override
    public long extract(R resource, long maxAmount, Transaction transaction) {
        Buffer<R> buffer = asked();
        return buffer == null ? 0 : buffer.extract(resource, maxAmount, transaction);
    }

    /** What can be taken out, or null if this side does not push. Looking is enough to be given something. */
    private @Nullable Buffer<R> asked() {
        if (mode() != FaceMode.PUSH) return null;
        if (!(level.getBlockEntity(pos) instanceof TransferBusBlockEntity bus)) return null;
        used(bus);
        Buffer<R> buffer = bus.buffer(kind, side);
        BusSystem.get(((ServerLevel) level).getServer()).asked(buffer, BusSystem.now((ServerLevel) level));
        return buffer;
    }

    @Override
    public List<R> resources() {
        Buffer<R> buffer = asked();
        return buffer == null ? List.of() : buffer.resources();
    }

    @Override
    public List<Part<R>> parts() {
        Buffer<R> buffer = asked();
        return buffer == null ? List.of() : buffer.parts();
    }

    @Override
    public long extractPart(int part, long maxAmount, Transaction transaction) {
        Buffer<R> buffer = asked();
        return buffer == null ? 0 : buffer.extractPart(part, maxAmount, transaction);
    }

    @Override
    public long promised(R resource, int slot, long slotSize) {
        Buffer<R> buffer = level instanceof ServerLevel ? buffer() : null;
        return buffer == null ? 0 : buffer.promised(resource, slot, slotSize);
    }

    @Override
    public void promise(R resource, int slot, long amount) {
        Buffer<R> buffer = level instanceof ServerLevel ? buffer() : null;
        if (buffer != null) buffer.promise(resource, slot, amount);
    }

    @Override
    public long amount(R resource) {
        Buffer<R> buffer = asked();
        return buffer == null ? 0 : buffer.amount(resource);
    }

    /** What is in there, also if it cannot be taken out here. */
    private long total() {
        asked();
        Buffer<R> buffer = level instanceof ServerLevel ? buffer() : null;
        return buffer == null ? 0 : buffer.total();
    }

    @Override
    public long capacity() {
        Buffer<R> buffer = level instanceof ServerLevel ? buffer() : null;
        if (buffer != null) return buffer.capacity();
        return level.getBlockState(pos).getBlock() instanceof TransferBusBlock block ? kind.buffer(block.tier()) + kind.own() : 0;
    }

    /** The same for energy, which has an amount instead of resources. */
    private record OfEnergy(Hatch<Energy> hatch) implements EnergyStorage {
        @Override
        public boolean supportsInsertion() {
            return hatch.supportsInsertion();
        }

        @Override
        public boolean supportsExtraction() {
            return hatch.supportsExtraction();
        }

        @Override
        public long insert(long maxAmount, Transaction transaction) {
            return hatch.insert(Energy.E, maxAmount, transaction);
        }

        @Override
        public long extract(long maxAmount, Transaction transaction) {
            return hatch.extract(Energy.E, maxAmount, transaction);
        }

        @Override
        public long getAmount() {
            return hatch.total();
        }

        @Override
        public long getCapacity() {
            return hatch.capacity();
        }
    }
}
