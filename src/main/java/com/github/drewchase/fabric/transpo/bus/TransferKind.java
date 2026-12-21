package com.github.drewchase.fabric.transpo.bus;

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
    TransferType type();

    Endpoint<R> endpoint(ServerLevel level, BlockPos pos, Direction side);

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

    boolean matches(BusFilter filter, R resource);

    Item icon(R resource);

    default long unit() {
        return 1;
    }

    default String format(long amount) {
        return Long.toString(amount);
    }

    default double perSecond(BusTier tier) {
        return amount(tier) * 20.0 / tier.interval() / unit();
    }

    interface Endpoint<R> {
        Object2LongMap<R> contents(long limit, Predicate<R> filter);

        long extract(R resource, long amount);

        long insert(R resource, long amount, TransactionContext transaction);
    }
}
