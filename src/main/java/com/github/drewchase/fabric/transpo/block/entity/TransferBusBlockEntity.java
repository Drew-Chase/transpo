package com.github.drewchase.fabric.transpo.block.entity;

import com.github.drewchase.fabric.transpo.block.TransferBusBlock;
import com.github.drewchase.fabric.transpo.bus.BusSystem;
import com.github.drewchase.fabric.transpo.bus.Carrier;
import com.github.drewchase.fabric.transpo.bus.FaceMode;
import com.github.drewchase.fabric.transpo.compat.ModBlockEntity;
import com.github.drewchase.fabric.transpo.registry.TranspoRegistries;
import com.github.drewchase.fabric.transpo.transfer.TransferType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Clearable;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class TransferBusBlockEntity extends ModBlockEntity implements Carrier.Holder, Clearable {
    private final Carrier carrier;
    /** What each end side shows, two bits per direction. The bus graph decides the modes; this is for the client. */
    private int ends;

    public TransferBusBlockEntity(BlockPos pos, BlockState state) {
        super(TranspoRegistries.TRANSFER_BUS_BLOCK_ENTITY, pos, state);
        this.carrier = new Carrier(this, ((TransferBusBlock) state.getBlock()).kind());
    }

    public Carrier carrier() {
        return carrier;
    }

    @Override
    public @Nullable Carrier carrier(TransferType type) {
        return carrier.kind().type() == type ? carrier : null;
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
        carrier.attach();
    }

    @Override
    public void clearContent() {
        BusSystem.clear(level, carrier);
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        carrier.detach();
    }

    /** Takes everything from the bus that was here before. */
    public void takeOver(TransferBusBlockEntity old) {
        ends = old.ends;
        carrier.takeOver(old.carrier);
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.putInt("Ends", ends);
        carrier.save(tag);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        ends = tag.getInt("Ends");
        carrier.load(tag);
    }
}
