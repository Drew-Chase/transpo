package com.github.drewchase.fabric.transpo.block.entity;

import com.github.drewchase.fabric.transpo.compat.ModBlockEntity;
import com.github.drewchase.fabric.transpo.block.TransferBusBlock;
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
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;

public class TransferBusBlockEntity extends ModBlockEntity {
    private final TransferKind<?> kind;
    private final List<Cargo<?>> held = new ArrayList<>();
    private final ListTag unreadable = new ListTag();
    /** What each end side shows, two bits per direction. The bus graph decides the modes; this is for the client. */
    private int ends;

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
        held.addAll(old.held);
        unreadable.addAll(old.unreadable);
        old.held.clear();
        old.unreadable.clear();
        setChanged();
        if (level instanceof ServerLevel server && !held.isEmpty()) BusSystem.loaded(server, this);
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
    }

    private <R> void save(TransferKind<R> kind, ListTag list) {
        for (Cargo<R> cargo : held(kind)) list.add(cargo.save(kind));
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        ends = tag.getInt("Ends");
        held.clear();
        unreadable.clear();
        for (Tag element : tag.getList("Held", Tag.TAG_COMPOUND)) {
            Cargo<?> cargo = Cargo.load(kind, (CompoundTag) element);
            if (cargo == null) unreadable.add(element);
            else held.add(cargo);
        }
    }
}
