package com.github.drewchase.fabric.transpo.block.entity;

import com.github.drewchase.fabric.transpo.block.TankBlock;
import com.github.drewchase.fabric.transpo.registry.TranspoRegistries;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.base.SingleVariantStorage;
import net.minecraft.core.BlockPos;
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

    public TankBlockEntity(BlockPos pos, BlockState state) {
        super(TranspoRegistries.TANK_BLOCK_ENTITY, pos, state);
    }

    public SingleVariantStorage<FluidVariant> storage() {
        return storage;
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
        return saveWithoutMetadata();
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
