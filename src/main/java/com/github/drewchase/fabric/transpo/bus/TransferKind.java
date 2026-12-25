package com.github.drewchase.fabric.transpo.bus;

import com.github.drewchase.fabric.transpo.persistence.BatteryIndex;
import com.github.drewchase.fabric.transpo.storage.BlockStorages;
import com.github.drewchase.fabric.transpo.storage.Storage;
import com.github.drewchase.fabric.transpo.transfer.TransferType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

public interface TransferKind<R> {
    /** What "no limit" is in numbers: far more than anything holds, and small enough to add up for a whole day of ticks. */
    long UNLIMITED = 1L << 40;

    static TransferKind<?> of(TransferType type) {
        return switch (type) {
            case ITEM -> ItemTransferKind.INSTANCE;
            case FLUID -> FluidTransferKind.INSTANCE;
            case ENERGY -> EnergyTransferKind.INSTANCE;
            case ENTITY -> throw new IllegalArgumentException("Portals move entities, not buses");
        };
    }

    /** What rates of a type are divided by. Also works for entities, which have no kind. */
    static long unit(TransferType type) {
        return type == TransferType.ENTITY ? 1 : of(type).unit();
    }

    TransferType type();

    /** Whether the settings let this kind move. */
    boolean enabled();

    /** Whether transfers arrive in the tick they leave. Instant kinds never put cargo in a bus. */
    default boolean instant() {
        return false;
    }

    /** Whether a filter mesh can sort this kind. */
    default boolean filterable() {
        return true;
    }

    /** Finds the storages of this kind. */
    BlockStorages.Lookup<? extends Storage<R>> lookup();

    default Endpoint<R> endpoint(ServerLevel level, BlockPos pos, Direction side) {
        BlockStorages.Cache<? extends Storage<R>> cache = lookup().cache(level, pos);
        return new Endpoint<>(() -> {
            Storage<R> storage = cache.find(side);
            // Buses link to each other, so they never go through the way in for other mods.
            return Hatch.isBus(storage) ? null : storage;
        });
    }

    /** The storage of a network's batteries, or null if this kind has none. */
    default @Nullable Endpoint<R> storage(BatteryIndex.Pool pool) {
        return null;
    }

    default boolean supports(ServerLevel level, BlockPos pos, Direction side, FaceMode mode) {
        Storage<R> storage = lookup().find(level, pos, side);
        if (storage == null || Hatch.isBus(storage)) return false;
        return switch (mode) {
            case IGNORE -> true;
            case PULL -> storage.supportsExtraction();
            case PUSH -> storage.supportsInsertion();
        };
    }

    /** Whether the block at {@code pos} exposes this kind of storage on {@code side}. Runs on both sides, for bus connections. */
    default boolean exposes(Level level, BlockPos pos, Direction side) {
        Storage<R> storage = lookup().find(level, pos, side);
        return storage != null && !Hatch.isBus(storage);
    }

    @Nullable BlockPos partner(ServerLevel level, BlockPos pos);

    CompoundTag save(R resource);

    @Nullable R load(CompoundTag tag);

    void drop(ServerLevel level, BlockPos pos, R resource, long amount);

    void passed(ServerLevel level, BlockPos controller, R resource);

    /** The most one operation moves, or {@link #UNLIMITED}. */
    long amount(BusTier tier);

    /** How much a side of a bus takes from a pipe of another mod before the line picks it up. Without a limit it only starts there. */
    long buffer(BusTier tier);

    /** The room that every resource has of its own besides that, so others cannot take it. For things that stack it is one stack. */
    default long own() {
        return 0;
    }

    /** How far such a buffer grows if the line has no limit. */
    default long largestBuffer() {
        return UNLIMITED;
    }

    /** What counts as one stack in a buffer. */
    default long stackSize(R resource) {
        return UNLIMITED;
    }

    /** The ticks from one operation to the next. */
    int interval(BusTier tier);

    /** The ticks it takes to pass one block. Instant kinds do not ask. */
    default int hold(BusTier tier) {
        return 0;
    }

    boolean matches(BusFilter filter, R resource);

    Item icon(R resource);

    /** Divides an amount per second into the unit rates are shown in. */
    default long unit() {
        return 1;
    }

    default String format(long amount) {
        return Long.toString(amount);
    }

    default double perSecond(BusTier tier) {
        return amount(tier) * 20.0 / interval(tier) / unit();
    }
}
