package com.github.drewchase.fabric.transpo.block.entity;

import com.github.drewchase.fabric.transpo.compat.ModBlockEntity;
import com.github.drewchase.fabric.transpo.block.TankBlock;
import com.github.drewchase.fabric.transpo.registry.TranspoRegistries;
import com.github.drewchase.fabric.transpo.storage.FluidKey;
import com.github.drewchase.fabric.transpo.storage.SimpleFluidStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.NotNull;

public class TankBlockEntity extends ModBlockEntity {
    private static final int SYNC_DELAY = 4;

    private final SimpleFluidStorage storage = new SimpleFluidStorage() {
        @Override
        public long getCapacity() {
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

    public SimpleFluidStorage storage() {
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
    void set(FluidKey fluid, long amount) {
        if (storage.amount == amount && storage.fluid.equals(fluid)) return;
        storage.fluid = fluid;
        storage.amount = amount;
        changed();
    }

    /** For a tank that takes the place of another one. */
    public void replaceContent(FluidKey fluid, long amount) {
        set(fluid, amount);
        invalidateGroup();
    }

    public FluidKey fluid() {
        return storage.fluid;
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

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        storage.save(tag);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        storage.load(tag);
    }

    @Override
    public @NotNull CompoundTag getUpdateTag() {
        // An empty update tag is never sent, so an emptied tank says so explicitly; load reads it as blank.
        CompoundTag tag = new CompoundTag();
        storage.save(tag);
        if (!tag.contains("Fluid")) tag.put("Fluid", new CompoundTag());
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
