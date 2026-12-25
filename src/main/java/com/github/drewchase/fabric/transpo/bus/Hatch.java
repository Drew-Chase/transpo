package com.github.drewchase.fabric.transpo.bus;

import com.github.drewchase.fabric.transpo.block.NetworkPort;
import com.github.drewchase.fabric.transpo.block.TransferBusBlock;
import com.github.drewchase.fabric.transpo.storage.Energy;
import com.github.drewchase.fabric.transpo.storage.EnergyStorage;
import com.github.drewchase.fabric.transpo.storage.Slots;
import com.github.drewchase.fabric.transpo.storage.Storage;
import com.github.drewchase.fabric.transpo.storage.Transaction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * How pipes and cables of other mods see one side of a bus or controller. They can put things in wherever the side does not push, which
 * makes a side that nobody set yet receive them, and they can take things out where it does. An Input controller takes, and an Output
 * controller gives. On a client it only shows that there is a connection.
 */
public record Hatch<R>(TransferKind<R> kind, Level level, BlockPos pos, Direction side) implements Slots<R> {
    /** Null on a side that a player switched off. */
    public static <R> @Nullable Hatch<R> find(TransferKind<R> kind, @Nullable Level level, BlockPos pos, @Nullable Direction side) {
        if (level == null || side == null) return null;
        Carrier carrier = level instanceof ServerLevel ? Carrier.find(level, pos, kind.type()) : null;
        if (carrier != null) {
            // Also at a side that is off: some pipes become another block then, and a player can still set the side for that one.
            carrier.touch(side);
            if (carrier.isClosed(side)) return null;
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
        if (!(level instanceof ServerLevel server) || tier() == null) return null;
        return BusSystem.get(server.getServer()).mode(server, pos, side, kind.type());
    }

    private @Nullable BusTier tier() {
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof TransferBusBlock bus) return bus.tier();
        return NetworkPort.modeOf(state, kind.type()) == null ? null : BusTier.FASTEST;
    }

    private @Nullable Buffer<R> buffer() {
        Carrier carrier = level instanceof ServerLevel ? Carrier.find(level, pos, kind.type()) : null;
        return carrier == null ? null : carrier.buffer(kind, side);
    }

    /** Some pipes keep a hatch for long, and the block may have forgotten them meanwhile. */
    private void used(Carrier carrier) {
        if (!carrier.isTouched(side) && !carrier.isClosed(side)) carrier.touch(side);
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
        Carrier carrier = Carrier.at(server, pos, kind.type());
        used(carrier);
        Buffer<R> buffer = carrier.buffer(kind, side);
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
        Carrier carrier = Carrier.find(level, pos, kind.type());
        if (carrier == null) return null;
        used(carrier);
        Buffer<R> buffer = carrier.buffer(kind, side);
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
        Buffer<R> buffer = buffer();
        return buffer == null ? 0 : buffer.promised(resource, slot, slotSize);
    }

    @Override
    public void promise(R resource, int slot, long amount) {
        Buffer<R> buffer = buffer();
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
        Buffer<R> buffer = buffer();
        return buffer == null ? 0 : buffer.total();
    }

    @Override
    public long capacity() {
        Buffer<R> buffer = buffer();
        if (buffer != null) return buffer.capacity();
        BusTier tier = tier();
        return tier == null ? 0 : kind.buffer(tier) + kind.own();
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
