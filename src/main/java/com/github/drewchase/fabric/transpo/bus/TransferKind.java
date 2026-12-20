package com.github.drewchase.fabric.transpo.bus;

import com.github.drewchase.fabric.transpo.transfer.TransferType;
import it.unimi.dsi.fastutil.objects.Object2LongMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import org.jetbrains.annotations.Nullable;

public interface TransferKind<R> {
    TransferType type();

    Endpoint<R> endpoint(ServerLevel level, BlockPos pos, Direction side);

    boolean supports(ServerLevel level, BlockPos pos, Direction side, FaceMode mode);

    @Nullable BlockPos partner(ServerLevel level, BlockPos pos);

    CompoundTag save(R resource);

    @Nullable R load(CompoundTag tag);

    void drop(ServerLevel level, BlockPos pos, R resource, long amount);

    void passed(ServerLevel level, BlockPos controller, R resource);

    interface Endpoint<R> {
        boolean exists();

        Object2LongMap<R> contents(long limit);

        Object2LongMap<R> accept(Object2LongMap<R> offered, @Nullable Object2LongMap<R> reserved, long limit);

        long extract(R resource, long amount);

        long insert(R resource, long amount);
    }
}
