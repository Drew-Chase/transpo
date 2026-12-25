package com.github.drewchase.fabric.transpo.bus;

import com.github.drewchase.fabric.transpo.block.TransferBusBlock;
import com.github.drewchase.fabric.transpo.block.entity.TransferBusBlockEntity;
import com.github.drewchase.fabric.transpo.storage.Slots;
import com.github.drewchase.fabric.transpo.storage.SnapshotParticipant;
import com.github.drewchase.fabric.transpo.storage.Transaction;
import it.unimi.dsi.fastutil.objects.Object2LongLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2LongMap;
import it.unimi.dsi.fastutil.objects.Object2LongOpenHashMap;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Goods on one side of a bus that a pipe of another mod brought, or that it may take. The mode of the side says which of the two.
 * {@link Hatch} is how those pipes reach it, and the engine empties or fills it like any other storage.
 */
public final class Buffer<R> extends SnapshotParticipant<Buffer.State<R>> implements Slots<R> {
    /** Longer than any pipe waits between two looks. */
    static final int ASKED_TICKS = 200;
    static final int REFUSED_TICKS = 20;
    private static final int MAX_REFUSED = 64;
    /** Pipes look at every stack and every kind, and all of it falls to the ground if the bus is broken, so neither may be endless. */
    private static final int MAX_KINDS = 256;
    private static final int STACKS = 64;

    private final TransferBusBlockEntity bus;
    private final TransferKind<R> kind;
    private final Direction side;
    private Object2LongLinkedOpenHashMap<R> contents = new Object2LongLinkedOpenHashMap<>();
    private long total;
    private long stacks;
    /** What there is of all kinds beyond the room that each of them has of its own. */
    private long beyond;
    /** What {@link #parts()} answers, or null if it has to be made again. */
    private @Nullable List<Part<R>> parts;
    /** Whether something was taken out of the parts since they were made, and when they were made or changed last. */
    private boolean loose;
    private long madeAt;
    /** What the slots promised to pipes that only tried in this tick. */
    private final Map<R, Promise> promises = new HashMap<>();
    private long promisedAt;
    private long asked = Long.MIN_VALUE;
    /** What no target took, and until when that counts. */
    private Object2LongOpenHashMap<R> refused = new Object2LongOpenHashMap<>();
    private long closedUntil;
    private long openUntil;
    /** What all kinds share at first, and by now. */
    private long first;
    private long grown;
    /** The most there was since it was last empty. */
    private long peak;
    private long peakStacks;
    /** What was taken since it grew last, and what there was after the last change. */
    private long taken;
    private long takenStacks;
    private long lastTotal;
    private long lastStacks;

    public Buffer(TransferBusBlockEntity bus, TransferKind<R> kind, Direction side) {
        this.bus = bus;
        this.kind = kind;
        this.side = side;
    }

    public boolean isEmpty() {
        return contents.isEmpty();
    }

    public long total() {
        return total;
    }

    /** Someone looked at what there is to take. */
    void ask(long now) {
        asked = now;
    }

    /** Whether something takes from here. Without that, nothing may be put in, because it would stay there. */
    boolean isAsked(long now) {
        return asked != Long.MIN_VALUE && now - asked <= ASKED_TICKS;
    }

    boolean refuses(R resource, long now) {
        return refused.getLong(resource) > now;
    }

    void refuse(R resource, long until) {
        if (refused.size() >= MAX_REFUSED) refused.clear();
        refused.put(resource, until);
    }

    boolean isClosed(long now) {
        return closedUntil > now;
    }

    void close(long now) {
        closedUntil = now + REFUSED_TICKS;
    }

    /** Whether strangers may use this side, as far as that was checked lately. */
    boolean isOpen(long now) {
        return openUntil > now;
    }

    void open(long now) {
        openUntil = now + REFUSED_TICKS;
    }

    boolean isReceiving() {
        return bus.isReceiving(side);
    }

    @Override
    public List<R> resources() {
        return List.copyOf(contents.keySet());
    }

    /** Whether the parts have gaps from an earlier tick. Hatch asks before each look, so {@link #asked} is the tick of the look. */
    private boolean isStale() {
        return parts == null || loose && madeAt != asked;
    }

    @Override
    public List<Part<R>> parts() {
        if (!isStale()) return parts;
        List<Part<R>> list = new ArrayList<>();
        for (Object2LongMap.Entry<R> entry : contents.object2LongEntrySet()) {
            long size = kind.stackSize(entry.getKey());
            for (long left = entry.getLongValue(); left > 0; left -= size) list.add(new Part<>(entry.getKey(), Math.min(left, size)));
        }
        loose = false;
        madeAt = asked;
        return parts = Collections.unmodifiableList(list);
    }

    @Override
    public long extractPart(int part, long maxAmount, Transaction transaction) {
        List<Part<R>> list = parts();
        if (part < 0 || part >= list.size()) return 0;
        R resource = list.get(part).resource();
        long amount = Math.min(maxAmount, list.get(part).amount());
        if (amount <= 0) return 0;
        updateSnapshots(transaction);
        List<Part<R>> left = new ArrayList<>(list);
        left.set(part, new Part<>(resource, list.get(part).amount() - amount));
        take(resource, amount, left);
        return amount;
    }

    /** What is left of the parts if some of a resource is taken, no matter which part it comes from. */
    private @Nullable List<Part<R>> without(R resource, long amount) {
        if (isStale()) return null;
        List<Part<R>> left = new ArrayList<>(parts);
        for (int i = left.size() - 1; i >= 0 && amount > 0; i--) {
            Part<R> part = left.get(i);
            if (!part.resource().equals(resource)) continue;
            long taken = Math.min(amount, part.amount());
            left.set(i, new Part<>(resource, part.amount() - taken));
            amount -= taken;
        }
        return left;
    }

    private void take(R resource, long amount, @Nullable List<Part<R>> left) {
        long there = contents.getLong(resource);
        count(resource, there, there - amount);
        // Whatever had its turn waits behind the others, or one thing that never runs out would hold up all of them.
        if (amount == there) contents.removeLong(resource);
        else contents.putAndMoveToLast(resource, there - amount);
        parts = left == null || total == 0 ? null : Collections.unmodifiableList(left);
        // The list can be much older. From now on it has to stay as it is for this tick.
        loose = true;
        madeAt = asked;
    }

    @Override
    public long promised(R resource, int slot, long slotSize) {
        long now = bus.getLevel() instanceof ServerLevel level ? BusSystem.now(level) : 0;
        if (promisedAt != now || promises.size() >= MAX_KINDS) promises.clear();
        promisedAt = now;
        Promise before = promises.get(resource);
        // A pipe may also fill a slot with more than it tried, when it knows that some of it is on its way already.
        return before == null || slot <= before.slot ? 0 : Math.max(before.amount, (slot - before.first) * slotSize);
    }

    @Override
    public void promise(R resource, int slot, long amount) {
        Promise before = promises.get(resource);
        boolean first = before == null || slot <= before.slot;
        promises.put(resource, new Promise(first ? slot : before.first, slot, first ? amount : before.amount + amount));
    }

    @Override
    public long amount(R resource) {
        return contents.getLong(resource);
    }

    private static long stacks(long amount, long size) {
        return (amount + size - 1) / size;
    }

    /** Every kind has this much room of its own, on top of what all of them share. So one of them cannot block the way for another. */
    private long own(R resource) {
        long size = kind.stackSize(resource);
        return size == TransferKind.UNLIMITED ? kind.own() : size;
    }

    /** How much there may be beyond that, of all kinds together. */
    private long pool() {
        if (!(bus.getBlockState().getBlock() instanceof TransferBusBlock block)) return 0;
        long start = kind.buffer(block.tier());
        // Someone changed the settings.
        if (start != first) grown = 0;
        first = start;
        return Math.max(start, grown);
    }

    /** How many stacks there may be beyond the first of each kind. */
    private long places() {
        return Math.max(STACKS, pool() / STACKS);
    }

    /** How much more of this fits. It makes no difference in which order things come. */
    long room(R resource) {
        long there = contents.getLong(resource);
        if (there == 0 && contents.size() >= MAX_KINDS) return 0;
        long own = own(resource);
        long shared = Math.max(0, there - own);
        long free = Math.max(0, pool() - beyond);
        long size = kind.stackSize(resource);
        if (size != TransferKind.UNLIMITED) {
            // Things that do not stack need more places.
            long places = Math.max(0, places() - (stacks - contents.size()));
            free = Math.min(free, (stacks(shared, size) + places) * size - shared);
        }
        return Math.max(0, own - there) + free;
    }

    @Override
    public long capacity() {
        return pool() + kind.own();
    }

    /** Whether something really takes from here. Some blocks only look, and what they do not take says nothing about them. */
    boolean isTaken() {
        return grown > 0 || taken > 0;
    }

    private void grow() {
        grown = Math.min(kind.largestBuffer(), pool() * 2);
        taken = 0;
        takenStacks = 0;
    }

    /**
     * Goods on their way here need their room from the start. On a long line that would be nearly all there is, though a pipe takes
     * everything as soon as it arrives. So this makes more room for as long as that is the case. Returns whether it did.
     */
    boolean makeRoom() {
        if (!(bus.getBlockState().getBlock() instanceof TransferBusBlock block) || total > kind.amount(block.tier())) return false;
        if (taken < pool() / 2 && takenStacks < places() / 2 || pool() >= kind.largestBuffer()) return false;
        grow();
        return true;
    }

    @Override
    public long insert(R resource, long maxAmount, Transaction transaction) {
        long amount = Math.min(maxAmount, room(resource));
        if (amount <= 0) return 0;
        updateSnapshots(transaction);
        load(resource, amount);
        return amount;
    }

    @Override
    public long extract(R resource, long maxAmount, Transaction transaction) {
        long amount = Math.min(maxAmount, contents.getLong(resource));
        if (amount <= 0) return 0;
        updateSnapshots(transaction);
        take(resource, amount, without(resource, amount));
        return amount;
    }

    /** Adds something without a transaction, when a bus is loaded or replaced. */
    public void load(R resource, long amount) {
        long there = contents.addTo(resource, amount);
        count(resource, there, there + amount);
        parts = null;
    }

    private void count(R resource, long before, long after) {
        long size = kind.stackSize(resource);
        long own = own(resource);
        total += after - before;
        stacks += stacks(after, size) - stacks(before, size);
        beyond += Math.max(0, after - own) - Math.max(0, before - own);
    }

    public void clear() {
        contents.clear();
        promises.clear();
        total = 0;
        stacks = 0;
        beyond = 0;
        lastTotal = 0;
        lastStacks = 0;
        parts = null;
    }

    @Override
    protected State<R> createSnapshot() {
        return new State<>(contents.clone(), total, stacks, beyond, parts, loose, madeAt, refused.clone());
    }

    @Override
    protected void readSnapshot(State<R> snapshot) {
        contents = snapshot.contents;
        total = snapshot.total;
        stacks = snapshot.stacks;
        beyond = snapshot.beyond;
        parts = snapshot.parts;
        loose = snapshot.loose;
        madeAt = snapshot.madeAt;
        // Perhaps there was only no place for more of what is not there now.
        refused = snapshot.refused;
    }

    @Override
    protected void onFinalCommit() {
        promises.clear();
        taken += Math.max(0, lastTotal - total);
        takenStacks += Math.max(0, lastStacks - stacks);
        lastTotal = total;
        lastStacks = stacks;
        if (total > 0) {
            peak = Math.max(peak, total);
            peakStacks = Math.max(peakStacks, stacks);
        } else {
            // On a line without a limit it was well filled, and all of that is gone at once, so there is room for more.
            if (bus.getBlockState().getBlock() instanceof TransferBusBlock block && kind.amount(block.tier()) == TransferKind.UNLIMITED && (peak >= pool() / 2 || peakStacks >= places() / 2)) grow();
            peak = 0;
            peakStacks = 0;
        }
        bus.heldChanged();
        BusSystem.bufferChanged(bus, side);
    }

    record State<R>(Object2LongLinkedOpenHashMap<R> contents, long total, long stacks, long beyond, @Nullable List<Part<R>> parts,
                    boolean loose, long madeAt, Object2LongOpenHashMap<R> refused) {
    }

    /** What the slots from the first to this one promised together. */
    private record Promise(int first, int slot, long amount) {
    }
}
