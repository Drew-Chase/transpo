package com.github.drewchase.fabric.transpo.block.entity;

import com.github.drewchase.fabric.transpo.persistence.ControllerIndex;
import com.github.drewchase.fabric.transpo.persistence.TranspoNetworks;
import com.github.drewchase.fabric.transpo.registry.TranspoRegistries;
import com.github.drewchase.fabric.transpo.transfer.ControllerLink;
import com.github.drewchase.fabric.transpo.transfer.Network;
import com.github.drewchase.fabric.transpo.transfer.TransferOrder;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

public class ItemNetworkControllerBlockEntity extends BlockEntity {
    private static final ItemStack TEMPLATE_ITEM = new ItemStack(Items.ENDER_PEARL);

    private TransferOrder order = TransferOrder.ROUND_ROBIN;
    private @Nullable Network removedLink;

    public ItemNetworkControllerBlockEntity(BlockPos pos, BlockState state) {
        super(TranspoRegistries.ITEM_NETWORK_CONTROLLER_BLOCK_ENTITY, pos, state);
    }

    public ItemStack getDisplayedItem() {
        return TEMPLATE_ITEM;
    }

    public @Nullable Network getNetwork() {
        if (!(level instanceof ServerLevel serverLevel)) return null;
        ControllerLink link = ControllerIndex.get(serverLevel.getServer()).get(ControllerIndex.key(serverLevel, worldPosition));
        return link == null ? null : TranspoNetworks.get(serverLevel.getServer()).network(link.network());
    }

    public void unlinkRemoved() {
        if (!(level instanceof ServerLevel serverLevel)) return;
        removedLink = getNetwork();
        ControllerIndex.get(serverLevel.getServer()).unlink(ControllerIndex.key(serverLevel, worldPosition));
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.putString("TransferOrder", order.getId());
        Network network = removedLink != null ? removedLink : getNetwork();
        if (network != null) {
            tag.putUUID("NetworkId", network.getId());
            tag.putString("network", network.getName());
        }
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        TransferOrder loaded = TransferOrder.fromId(tag.getString("TransferOrder"));
        order = loaded != null ? loaded : TransferOrder.ROUND_ROBIN;
    }

    public void setOrder(TransferOrder order) {
        if (this.order == order) return;
        this.order = order;
        setChanged();
        if (level instanceof ServerLevel serverLevel) {
            ControllerIndex.get(serverLevel.getServer()).setOrder(ControllerIndex.key(serverLevel, worldPosition), order);
        }
    }

    public TransferOrder getOrder() {
        return this.order;
    }
}
