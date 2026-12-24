package com.github.drewchase.fabric.transpo.bus;

import com.github.drewchase.fabric.transpo.persistence.BatteryIndex;
import com.github.drewchase.fabric.transpo.transfer.TransferType;
import it.unimi.dsi.fastutil.objects.Object2LongMap;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.function.Predicate;

public interface TransferKind<R> {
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

    /** Whether transfers arrive in the tick they leave. Instant kinds never put cargo in a bus. */
    default boolean instant() {
        return false;
    }

    /** Whether a filter mesh can sort this kind. */
    default boolean filterable() {
        return true;
    }

    Endpoint<R> endpoint(ServerLevel level, BlockPos pos, Direction side);

    /** The storage of a network's batteries, or null if this kind has none. */
    default @Nullable Endpoint<R> storage(BatteryIndex.Pool pool) {
        return null;
    }

    boolean supports(ServerLevel level, BlockPos pos, Direction side, FaceMode mode);

    /** Whether the block at {@code pos} exposes this kind of storage on {@code side}. Runs on both sides, for bus connections. */
    boolean exposes(Level level, BlockPos pos, Direction side);

    @Nullable BlockPos partner(ServerLevel level, BlockPos pos);

    CompoundTag save(R resource);

    @Nullable R load(CompoundTag tag);

    void drop(ServerLevel level, BlockPos pos, R resource, long amount);

    void passed(ServerLevel level, BlockPos controller, R resource);

    default long amount(BusTier tier) {
        return tier.amount();
    }

    default int interval(BusTier tier) {
        return tier.interval();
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

    interface Endpoint<R> {
        Object2LongMap<R> contents(long limit, Predicate<R> filter);

        long extract(R resource, long amount, TransactionContext transaction);

        long insert(R resource, long amount, TransactionContext transaction);
    }
}
