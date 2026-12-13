package com.github.drewchase.fabric.transpo.block.entity;

import com.github.drewchase.fabric.transpo.registry.TranspoRegistries;
import com.github.drewchase.fabric.transpo.transfer.TransferOrder;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Block entity for the Item Network Controller. For now it only supplies the item shown floating in the
 * controller's core; transfer state will live here once the item network exists.
 */
public class ItemNetworkControllerBlockEntity extends BlockEntity {

    private TransferOrder order = TransferOrder.ROUND_ROBIN;

    /**
     * Placeholder until transfers exist. Shared and never mutated, so callers must not modify it.
     */
    private static final ItemStack TEMPLATE_ITEM = new ItemStack(Items.ENDER_PEARL);

    public ItemNetworkControllerBlockEntity(BlockPos pos, BlockState state) {
        super(TranspoRegistries.ITEM_NETWORK_CONTROLLER_BLOCK_ENTITY, pos, state);
    }

    /**
     * The item to render in the core: the item currently passing through the network. Until transfers are
     * implemented this always returns an ender pearl. Returns {@link ItemStack#EMPTY} to show nothing.
     * The returned stack is read-only.
     */
    public ItemStack getDisplayedItem() {
        return TEMPLATE_ITEM;
    }

    @Override
    protected void saveAdditional(CompoundTag compoundTag) {
        super.saveAdditional(compoundTag);
        compoundTag.putString("TransferOrder", order.getId());
    }

    @Override
    public void load(CompoundTag compoundTag) {
        super.load(compoundTag);
        TransferOrder loaded = TransferOrder.fromId(compoundTag.getString("TransferOrder"));
        order = loaded != null ? loaded : TransferOrder.ROUND_ROBIN;
    }

    public void setOrder(TransferOrder order) {
        if (this.order.equals(order)) return;
        this.order = order;
        setChanged();
    }

    public TransferOrder getOrder() {
        return this.order;
    }
}
