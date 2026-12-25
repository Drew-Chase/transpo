package com.github.drewchase.fabric.transpo.bus;

import com.github.drewchase.fabric.transpo.block.NetworkPort;
import com.github.drewchase.fabric.transpo.block.TransferBusBlock;
import com.github.drewchase.fabric.transpo.block.entity.TransferBusBlockEntity;
import com.github.drewchase.fabric.transpo.transfer.TransferType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * What a block holds of one kind: what it sent out, what pipes of other mods brought to its sides or may take there, and which sides those
 * pipes are at. A bus has one, and a controller has one for each type it carries.
 */
public final class Carrier {
    private static final Direction[] DIRECTIONS = Direction.values();

    private final BlockEntity block;
    private final TransferKind<?> kind;
    private final List<Cargo<?>> held = new ArrayList<>();
    private final ListTag unreadable = new ListTag();
    /** What pipes of other mods brought to each side, or may take from it. */
    private final Buffer<?>[] buffers = new Buffer[DIRECTIONS.length];
    /** One bit per direction each: sides a pipe of another mod asked about, sides that only receive what such a pipe brings, and sides that a player switched off. */
    private int touched;
    private int receiving;
    private int closed;
    /** The blocks that asked, as far as that is known since the block was loaded. */
    private final Block[] askers = new Block[DIRECTIONS.length];

    public Carrier(BlockEntity block, TransferKind<?> kind) {
        this.block = block;
        this.kind = kind;
    }

    /** A block entity that has carriers. */
    public interface Holder {
        /** Null if the block does not carry this type. */
        @Nullable Carrier carrier(TransferType type);
    }

    public static @Nullable Carrier find(Level level, BlockPos pos, TransferType type) {
        return level.getBlockEntity(pos) instanceof Holder holder ? holder.carrier(type) : null;
    }

    /** The same for a block that is known to carry the type. A bus gets a block entity if it had none. */
    static Carrier at(ServerLevel level, BlockPos pos, TransferType type) {
        Carrier carrier = find(level, pos, type);
        return carrier != null ? carrier : TransferBusBlockEntity.at(level, pos).carrier();
    }

    public TransferKind<?> kind() {
        return kind;
    }

    public @Nullable Level level() {
        return block.getLevel();
    }

    public BlockPos pos() {
        return block.getBlockPos();
    }

    /** Controllers have no limit of their own, or null if neither stands here anymore. */
    @Nullable BusTier tier() {
        Block type = block.getBlockState().getBlock();
        return type instanceof TransferBusBlock bus ? bus.tier() : type instanceof NetworkPort ? BusTier.FASTEST : null;
    }

    private boolean isPort() {
        return block.getBlockState().getBlock() instanceof NetworkPort;
    }

    @SuppressWarnings("unchecked")
    public <R> Buffer<R> buffer(TransferKind<R> kind, Direction side) {
        if (kind != this.kind) throw new IllegalArgumentException("Holds a different kind of resource");
        int index = side.get3DDataValue();
        if (buffers[index] == null) buffers[index] = new Buffer<>(this, kind, side);
        return (Buffer<R>) buffers[index];
    }

    /** Whether another mod brought something to this side, or something waits here to be taken. */
    public boolean isFilled(Direction side) {
        Buffer<?> buffer = buffers[side.get3DDataValue()];
        return buffer != null && !buffer.isEmpty();
    }

    private static boolean has(int sides, Direction side) {
        return (sides >> side.get3DDataValue() & 1) != 0;
    }

    private static int with(int sides, Direction side, boolean on) {
        int bit = 1 << side.get3DDataValue();
        return on ? sides | bit : sides & ~bit;
    }

    /** A block next to this side asked for a storage, as pipes do to see where they connect. */
    public void touch(Direction side) {
        if (level() instanceof ServerLevel server && BusSystem.loaded(server, pos())) {
            BlockState asker = server.getBlockState(pos().relative(side));
            // Some pipes ask while they are being placed.
            if (!BusSystem.isNothing(asker)) askers[side.get3DDataValue()] = asker.getBlock();
        }
        if (has(touched, side)) return;
        touched = with(touched, side, true);
        changed();
        if (level() instanceof ServerLevel server) BusSystem.recheck(server, pos(), side, kind.type());
    }

    /** Whether another block stands where the one was that asked, without anything in between that would have told. */
    public boolean isReplaced(Direction side, Block block) {
        if (!has(touched, side)) return false;
        int index = side.get3DDataValue();
        if (askers[index] == null) askers[index] = block;
        return askers[index] != block;
    }

    /** Forgets that a pipe is at this side, until it asks again. */
    public void leave(Direction side) {
        touched = with(touched, side, false);
        askers[side.get3DDataValue()] = null;
        changed();
    }

    public boolean isTouched(Direction side) {
        return has(touched, side);
    }

    /** Whether a side only takes what a pipe brings, and never what the block beside it holds. A controller never does more. */
    public boolean isReceiving(Direction side) {
        return isPort() || has(receiving, side);
    }

    public void setReceiving(Direction side, boolean on) {
        receiving = with(receiving, side, on);
        changed();
    }

    public boolean isClosed(Direction side) {
        return has(closed, side);
    }

    public void setClosed(Direction side, boolean on) {
        closed = with(closed, side, on);
        changed();
    }

    /** Whether something that came in through this side is still on its way, or waits here because nothing takes it. */
    public boolean holds(Direction side) {
        for (Cargo<?> cargo : held) if (cargo.side() == side) return true;
        return false;
    }

    /** Forgets the pipe that was at this side, but not that the side receives, because what came last may still be there. */
    public void forget(Direction side) {
        if (!has(touched | closed, side)) return;
        closed = with(closed, side, false);
        leave(side);
    }

    @SuppressWarnings("unchecked")
    public <R> List<Cargo<R>> held(TransferKind<R> kind) {
        if (kind != this.kind) throw new IllegalArgumentException("Holds a different kind of resource");
        return (List<Cargo<R>>) (List<?>) held;
    }

    /** Whether something is on its way from here, or waits because nothing takes it. */
    public boolean isCarrying() {
        return !held.isEmpty();
    }

    /** Whether there is nothing to save. */
    public boolean isBlank() {
        for (Direction side : DIRECTIONS) if (isFilled(side)) return false;
        return (touched | receiving | closed) == 0 && held.isEmpty() && unreadable.isEmpty();
    }

    /** Takes everything from the bus that was here before. */
    public void takeOver(Carrier old) {
        touched = old.touched;
        receiving = old.receiving;
        closed = old.closed;
        System.arraycopy(old.askers, 0, askers, 0, askers.length);
        takeBuffers(kind, old);
        held.addAll(old.held);
        unreadable.addAll(old.unreadable);
        old.held.clear();
        old.unreadable.clear();
        block.setChanged();
        attach();
    }

    private <R> void takeBuffers(TransferKind<R> kind, Carrier old) {
        for (Direction side : DIRECTIONS) {
            if (!old.isFilled(side)) continue;
            Buffer<R> from = old.buffer(kind, side);
            for (R resource : from.resources()) buffer(kind, side).load(resource, from.amount(resource));
            from.clear();
        }
    }

    /** The block entity is in the world now, so what it holds goes on. */
    public void attach() {
        if (level() instanceof ServerLevel server && isCarrying()) BusSystem.loaded(server, this);
    }

    public void detach() {
        if (level() instanceof ServerLevel server) BusSystem.unloaded(server, this);
    }

    public void changed() {
        if (level() != null) level().blockEntityChanged(pos());
    }

    public void save(CompoundTag tag) {
        ListTag list = unreadable.copy();
        save(kind, list);
        if (!list.isEmpty()) tag.put("Held", list);
        ListTag stored = new ListTag();
        saveBuffers(kind, stored);
        if (!stored.isEmpty()) tag.put("Buffers", stored);
        tag.putInt("Touched", touched);
        tag.putInt("Receiving", receiving);
        tag.putInt("Closed", closed);
    }

    private <R> void save(TransferKind<R> kind, ListTag list) {
        for (Cargo<R> cargo : held(kind)) list.add(cargo.save(kind));
    }

    private <R> void saveBuffers(TransferKind<R> kind, ListTag list) {
        for (Direction side : DIRECTIONS) {
            if (!isFilled(side)) continue;
            Buffer<R> buffer = buffer(kind, side);
            for (R resource : buffer.resources()) {
                CompoundTag entry = new CompoundTag();
                entry.putByte("side", (byte) side.get3DDataValue());
                entry.put("resource", kind.save(resource));
                entry.putLong("amount", buffer.amount(resource));
                list.add(entry);
            }
        }
    }

    public void load(CompoundTag tag) {
        // A command such as /data changes a block that is in the world. What it carried would arrive, and then once more from here.
        boolean running = level() instanceof ServerLevel && !block.isRemoved();
        if (running) detach();
        touched = tag.getInt("Touched");
        receiving = tag.getInt("Receiving");
        closed = tag.getInt("Closed");
        held.clear();
        unreadable.clear();
        loadBuffers(kind, tag.getList("Buffers", Tag.TAG_COMPOUND));
        for (Tag element : tag.getList("Held", Tag.TAG_COMPOUND)) {
            Cargo<?> cargo = Cargo.load(kind, (CompoundTag) element);
            if (cargo == null) unreadable.add(element);
            else held.add(cargo);
        }
        if (running) attach();
    }

    private <R> void loadBuffers(TransferKind<R> kind, ListTag list) {
        for (Buffer<?> buffer : buffers) if (buffer != null) buffer.clear();
        for (Tag element : list) {
            CompoundTag entry = (CompoundTag) element;
            R resource = kind.load(entry.getCompound("resource"));
            long amount = entry.getLong("amount");
            // Its mod is missing. When it is back, this goes on like something that found no target.
            if (resource == null) unreadable.add(entry);
            else if (amount > 0) buffer(kind, Direction.from3DDataValue(entry.getByte("side"))).load(resource, amount);
        }
    }
}
