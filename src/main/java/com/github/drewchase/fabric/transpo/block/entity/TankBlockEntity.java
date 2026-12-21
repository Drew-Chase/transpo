package com.github.drewchase.fabric.transpo.block.entity;

import com.github.drewchase.fabric.transpo.block.TankBlock;
import com.github.drewchase.fabric.transpo.registry.TranspoRegistries;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.base.SingleVariantStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.NotNull;

public class TankBlockEntity extends BlockEntity {
    private static final int SYNC_DELAY = 4;

    private final SingleVariantStorage<FluidVariant> storage = new SingleVariantStorage<>() {
        @Override
        protected FluidVariant getBlankVariant() {
            return FluidVariant.blank();
        }

        @Override
        protected long getCapacity(FluidVariant variant) {
            return ((TankBlock) getBlockState().getBlock()).capacity();
        }

        @Override
        protected void onFinalCommit() {
            changed();
        }
    };

    /** The joined tanks this one belongs to; null or invalid until rebuilt. */
    TankGroup group;

    public TankBlockEntity(BlockPos pos, BlockState state) {
        super(TranspoRegistries.TANK_BLOCK_ENTITY, pos, state);
    }

    public SingleVariantStorage<FluidVariant> storage() {
        return storage;
    }

    /** The storage buses and buckets use: all tanks joined to this one, as one. */
    public TankGroup group() {
        if (group == null || !group.valid()) TankGroup.build(this);
        return group;
    }

    public void invalidateGroup() {
        if (group != null) group.invalidate();
        group = null;
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        invalidateGroup();
    }

    /** Placed or loaded with its chunk: groups of the joined tanks around it now include it. */
    @Override
    public void clearRemoved() {
        super.clearRemoved();
        if (level == null) return;
        for (Direction direction : Direction.values()) {
            if (!getBlockState().getValue(TankBlock.side(direction))) continue;
            TankBlockEntity neighbor = TankGroup.loaded(level, worldPosition.relative(direction));
            if (neighbor != null) neighbor.invalidateGroup();
        }
    }

    /** Sets this tank's share directly; only for {@link TankGroup#settle}, outside transactions. */
    void set(FluidVariant fluid, long amount) {
        if (storage.amount == amount && storage.variant.equals(fluid)) return;
        storage.variant = fluid;
        storage.amount = amount;
        changed();
    }

    public FluidVariant fluid() {
        return storage.variant;
    }

    public long amount() {
        return storage.amount;
    }

    private void changed() {
        setChanged();
        if (level instanceof ServerLevel server && !server.getBlockTicks().hasScheduledTick(worldPosition, getBlockState().getBlock())) {
            server.scheduleTick(worldPosition, getBlockState().getBlock(), SYNC_DELAY);
        }
    }

    static void save(SingleVariantStorage<FluidVariant> storage, CompoundTag tag) {
        if (storage.isResourceBlank() || storage.amount <= 0) return;
        CompoundTag fluid = new CompoundTag();
        storage.writeNbt(fluid);
        tag.put("Fluid", fluid);
    }

    static void load(SingleVariantStorage<FluidVariant> storage, CompoundTag tag) {
        CompoundTag fluid = tag.getCompound("Fluid");
        storage.variant = FluidVariant.fromNbt(fluid.getCompound("variant"));
        storage.amount = storage.variant.isBlank() ? 0 : fluid.getLong("amount");
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        save(storage, tag);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        load(storage, tag);
    }

    @Override
    public @NotNull CompoundTag getUpdateTag() {
        // An empty update tag is never sent, so an emptied tank says so explicitly; load reads it as blank.
        CompoundTag tag = saveWithoutMetadata();
        if (!tag.contains("Fluid")) tag.put("Fluid", new CompoundTag());
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
