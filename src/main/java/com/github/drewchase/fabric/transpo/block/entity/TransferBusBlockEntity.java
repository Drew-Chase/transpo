package com.github.drewchase.fabric.transpo.block.entity;

import com.github.drewchase.fabric.transpo.compat.ModBlockEntity;
import com.github.drewchase.fabric.transpo.block.TransferBusBlock;
import com.github.drewchase.fabric.transpo.bus.Buffer;
import com.github.drewchase.fabric.transpo.bus.BusSystem;
import com.github.drewchase.fabric.transpo.bus.Cargo;
import com.github.drewchase.fabric.transpo.bus.FaceMode;
import com.github.drewchase.fabric.transpo.bus.TransferKind;
import com.github.drewchase.fabric.transpo.registry.TranspoRegistries;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import org.jetbrains.annotations.NotNull;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;

public class TransferBusBlockEntity extends ModBlockEntity {
    private final TransferKind<?> kind;
    private final List<Cargo<?>> held = new ArrayList<>();
    private final ListTag unreadable = new ListTag();
    /** What each end side shows, two bits per direction. The bus graph decides the modes; this is for the client. */
    private int ends;
    /** What pipes of other mods brought to each side, or may take from it. */
    private final Buffer<?>[] buffers = new Buffer[Direction.values().length];
    /** One bit per direction each: sides a pipe of another mod asked about, sides that only receive what such a pipe brings, and sides that a player switched off. */
    private int touched;
    private int receiving;
    private int closed;
    /** The blocks that asked, as far as that is known since the bus was loaded. */
    private final Block[] askers = new Block[Direction.values().length];

    public TransferBusBlockEntity(BlockPos pos, BlockState state) {
        super(TranspoRegistries.TRANSFER_BUS_BLOCK_ENTITY, pos, state);
        this.kind = ((TransferBusBlock) state.getBlock()).kind();
    }

    public TransferKind<?> kind() {
        return kind;
    }

    public FaceMode end(Direction direction) {
        FaceMode mode = FaceMode.fromOrdinal(ends >> direction.get3DDataValue() * 2 & 3);
        return mode == null ? FaceMode.IGNORE : mode;
    }

    public void setEnd(Direction direction, FaceMode mode) {
        int shift = direction.get3DDataValue() * 2;
        int updated = ends & ~(3 << shift) | mode.ordinal() << shift;
        if (updated == ends) return;
        ends = updated;
        if (!(level instanceof ServerLevel server)) return;
        server.blockEntityChanged(worldPosition);
        server.getChunkSource().blockChanged(worldPosition);
    }

    /** The block entity of a bus, which gets one if it had none. */
    public static TransferBusBlockEntity at(ServerLevel level, BlockPos pos) {
        if (level.getBlockEntity(pos) instanceof TransferBusBlockEntity bus) return bus;
        TransferBusBlockEntity bus = new TransferBusBlockEntity(pos.immutable(), level.getBlockState(pos));
        level.setBlockEntity(bus);
        return bus;
    }

    @SuppressWarnings("unchecked")
    public <R> Buffer<R> buffer(TransferKind<R> kind, Direction side) {
        if (kind != this.kind) throw new IllegalArgumentException("Bus holds a different kind of resource");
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
        if (level instanceof ServerLevel server && BusSystem.loaded(server, worldPosition)) {
            BlockState asker = server.getBlockState(worldPosition.relative(side));
            // Some pipes ask while they are being placed.
            if (!BusSystem.isNothing(asker)) askers[side.get3DDataValue()] = asker.getBlock();
        }
        if (has(touched, side)) return;
        touched = with(touched, side, true);
        heldChanged();
        if (level instanceof ServerLevel server) BusSystem.recheck(server, worldPosition, side);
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
        heldChanged();
    }

    public boolean isTouched(Direction side) {
        return has(touched, side);
    }

    public boolean isReceiving(Direction side) {
        return has(receiving, side);
    }

    public void setReceiving(Direction side, boolean on) {
        receiving = with(receiving, side, on);
        heldChanged();
    }

    public boolean isClosed(Direction side) {
        return has(closed, side);
    }

    public void setClosed(Direction side, boolean on) {
        closed = with(closed, side, on);
        heldChanged();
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

    /** Only the ends: clients do not need to know the cargo. */
    @Override
    public @NotNull CompoundTag getUpdateTag() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("Ends", ends);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void clearRemoved() {
        super.clearRemoved();
        if (level instanceof ServerLevel server && !held.isEmpty()) BusSystem.loaded(server, this);
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        if (level instanceof ServerLevel server) BusSystem.unloaded(server, this);
    }

    @SuppressWarnings("unchecked")
    public <R> List<Cargo<R>> held(TransferKind<R> kind) {
        if (kind != this.kind) throw new IllegalArgumentException("Bus holds a different kind of resource");
        return (List<Cargo<R>>) (List<?>) held;
    }

    /** Takes everything from the bus that was here before. */
    public void takeOver(TransferBusBlockEntity old) {
        ends = old.ends;
        touched = old.touched;
        receiving = old.receiving;
        closed = old.closed;
        System.arraycopy(old.askers, 0, askers, 0, askers.length);
        takeBuffers(kind, old);
        held.addAll(old.held);
        unreadable.addAll(old.unreadable);
        old.held.clear();
        old.unreadable.clear();
        setChanged();
        if (level instanceof ServerLevel server && !held.isEmpty()) BusSystem.loaded(server, this);
    }

    private <R> void takeBuffers(TransferKind<R> kind, TransferBusBlockEntity old) {
        for (Direction side : Direction.values()) {
            if (!old.isFilled(side)) continue;
            Buffer<R> from = old.buffer(kind, side);
            for (R resource : from.resources()) buffer(kind, side).load(resource, from.amount(resource));
            from.clear();
        }
    }

    public void heldChanged() {
        if (level != null) level.blockEntityChanged(worldPosition);
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.putInt("Ends", ends);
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

    private <R> void saveBuffers(TransferKind<R> kind, ListTag list) {
        for (Direction side : Direction.values()) {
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

    private <R> void save(TransferKind<R> kind, ListTag list) {
        for (Cargo<R> cargo : held(kind)) list.add(cargo.save(kind));
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        // A command such as /data changes a bus that is in the world. What it carried would arrive, and then once more from here.
        ServerLevel running = level instanceof ServerLevel server && !isRemoved() ? server : null;
        if (running != null) BusSystem.unloaded(running, this);
        ends = tag.getInt("Ends");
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
        if (running != null && !held.isEmpty()) BusSystem.loaded(running, this);
    }
}
