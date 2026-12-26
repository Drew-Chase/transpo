package com.github.drewchase.fabric.transpo.block.entity;

import com.github.drewchase.fabric.transpo.block.TransferBusBlock;
import com.github.drewchase.fabric.transpo.bus.TransferKind;
import com.github.drewchase.fabric.transpo.storage.BlockStorages;
import com.github.drewchase.fabric.transpo.storage.Moves;
import com.github.drewchase.fabric.transpo.storage.Slots;
import com.github.drewchase.fabric.transpo.storage.SnapshotParticipant;
import com.github.drewchase.fabric.transpo.storage.Storage;
import com.github.drewchase.fabric.transpo.storage.Transaction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** What a debug block makes or deletes of one kind. All sides, and all that it does by itself, share one amount per tick. */
public final class DebugChannel<R> extends SnapshotParticipant<Long> implements Slots<R> {
    private static final int SECOND = 20;
    /** Pipes look at every part. */
    private static final int MAX_PARTS = 256;
    private static final Direction[] DIRECTIONS = Direction.values();

    private final TransferKind<R> kind;
    private final BlockStorages.Lookup<? extends Storage<R>> lookup;
    @SuppressWarnings("unchecked")
    private final BlockStorages.Cache<? extends Storage<R>>[] neighbors = new BlockStorages.Cache[DIRECTIONS.length];
    private Mode mode = Mode.OFF;
    private long amount;
    /** Null for anything, which only works for deleting. */
    private @Nullable R resource;
    private long used;
    private long counted;
    private long total;
    private long second;
    private long rate;
    private int age;
    private @Nullable Promise<R> promise;

    DebugChannel(TransferKind<R> kind, BlockStorages.Lookup<? extends Storage<R>> lookup, long amount, @Nullable R resource) {
        this.kind = kind;
        this.lookup = lookup;
        this.amount = amount;
        this.resource = resource;
    }

    public Mode mode() {
        return mode;
    }

    /** Per tick. */
    public long limit() {
        return amount;
    }

    public @Nullable R resource() {
        return resource;
    }

    /** Per tick, over the last second. */
    public long rate() {
        return rate;
    }

    /** Since the mode or resource changed, or the block was loaded. */
    public long total() {
        return total;
    }

    void set(Mode mode, long amount, @Nullable R resource) {
        if (mode != this.mode || resource != null && !resource.equals(this.resource) || resource == null && this.resource != null) total = second = rate = 0;
        this.mode = mode;
        this.amount = Math.max(0, amount);
        this.resource = resource;
    }

    void tick(ServerLevel level, BlockPos pos) {
        used = counted = 0;
        promise = null;
        if (++age >= SECOND) {
            age = 0;
            rate = (second + SECOND / 2) / SECOND;
            second = 0;
        }
        if (mode == Mode.OFF) return;
        // Another side is first in every tick, so all of them get something.
        int first = Math.floorMod(level.getGameTime(), DIRECTIONS.length);
        for (int i = 0; i < DIRECTIONS.length && left() > 0; i++) {
            Direction side = DIRECTIONS[(first + i) % DIRECTIONS.length];
            BlockPos target = pos.relative(side);
            // Buses and cables take and bring by themselves, as far as their sides are set to.
            if (!level.isLoaded(target) || level.getBlockState(target).getBlock() instanceof TransferBusBlock) continue;
            if (neighbors[side.ordinal()] == null) neighbors[side.ordinal()] = lookup.cache(level, target);
            Storage<R> found = neighbors[side.ordinal()].find(side.getOpposite());
            if (found == null) continue;
            if (mode == Mode.MAKE && found.supportsInsertion()) Moves.move(this, found, resource, left(), this::putBack);
            if (mode == Mode.DELETE && found.supportsExtraction()) empty(found);
        }
    }

    private void empty(Storage<R> storage) {
        Set<R> there = new LinkedHashSet<>();
        for (Storage.View<R> view : storage.views()) if (isWanted(view.getResource())) there.add(view.getResource());
        for (R found : there) {
            if (left() <= 0) return;
            // What the other side does not take back is gone, which is what was asked for.
            Moves.move(storage, this, found, left(), rest -> {
            });
        }
    }

    /** What a machine refused after all was never made. */
    private void putBack(long rest) {
        used -= rest;
        counted -= rest;
        total -= rest;
        second -= rest;
    }

    private long left() {
        return Math.max(0, amount - used);
    }

    private boolean isWanted(R other) {
        return resource == null || resource.equals(other);
    }

    @Override
    public boolean supportsInsertion() {
        return mode == Mode.DELETE;
    }

    @Override
    public boolean supportsExtraction() {
        return mode == Mode.MAKE;
    }

    @Override
    public long insert(R resource, long maxAmount, Transaction transaction) {
        return mode == Mode.DELETE && isWanted(resource) ? use(maxAmount, transaction) : 0;
    }

    @Override
    public long extract(R resource, long maxAmount, Transaction transaction) {
        return mode == Mode.MAKE && resource.equals(this.resource) ? use(maxAmount, transaction) : 0;
    }

    private long use(long maxAmount, Transaction transaction) {
        long now = Math.min(maxAmount, left());
        if (now <= 0) return 0;
        updateSnapshots(transaction);
        used += now;
        return now;
    }

    @Override
    public List<R> resources() {
        return mode == Mode.MAKE && resource != null && left() > 0 ? List.of(resource) : List.of();
    }

    /** What was taken in this tick is missing from the first ones, which keep their places. */
    @Override
    public List<Part<R>> parts() {
        if (mode != Mode.MAKE || resource == null) return List.of();
        long size = kind.stackSize(resource);
        List<Part<R>> parts = new ArrayList<>();
        for (long start = 0; start < amount && parts.size() < MAX_PARTS; start += size) {
            long whole = Math.min(size, amount - start);
            parts.add(new Part<>(resource, whole - Math.min(whole, Math.max(0, used - start))));
            if (size >= amount) break;
        }
        return parts;
    }

    @Override
    public long extractPart(int part, long maxAmount, Transaction transaction) {
        List<Part<R>> parts = parts();
        return part < 0 || part >= parts.size() ? 0 : extract(parts.get(part).resource(), Math.min(maxAmount, parts.get(part).amount()), transaction);
    }

    @Override
    public long promised(R resource, int slot, long slotSize) {
        return promise == null || !promise.resource.equals(resource) || slot <= promise.slot ? 0 : promise.amount;
    }

    @Override
    public void promise(R resource, int slot, long amount) {
        promise = new Promise<>(resource, slot, promised(resource, slot, 0) + amount);
    }

    @Override
    public long amount(R resource) {
        return mode == Mode.MAKE && resource.equals(this.resource) ? left() : 0;
    }

    @Override
    public long capacity() {
        return amount;
    }

    @Override
    protected Long createSnapshot() {
        return used;
    }

    @Override
    protected void readSnapshot(Long snapshot) {
        used = snapshot;
    }

    @Override
    protected void onFinalCommit() {
        total += used - counted;
        second += used - counted;
        counted = used;
    }

    public enum Mode {
        OFF, MAKE, DELETE
    }

    private record Promise<R>(R resource, int slot, long amount) {
    }
}
