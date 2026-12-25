package com.github.drewchase.fabric.transpo.bus;

import com.github.drewchase.fabric.transpo.block.entity.NetworkControllerBlockEntity;
import com.github.drewchase.fabric.transpo.config.Settings;
import com.github.drewchase.fabric.transpo.storage.BlockStorages;
import com.github.drewchase.fabric.transpo.storage.ItemKey;
import com.github.drewchase.fabric.transpo.storage.Storage;
import com.github.drewchase.fabric.transpo.transfer.TransferType;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import org.jetbrains.annotations.Nullable;

public final class ItemTransferKind implements TransferKind<ItemKey> {
    public static final ItemTransferKind INSTANCE = new ItemTransferKind();

    private ItemTransferKind() {
    }

    @Override
    public TransferType type() {
        return TransferType.ITEM;
    }

    @Override
    public boolean enabled() {
        return Settings.ITEMS.on();
    }

    @Override
    public long amount(BusTier tier) {
        return Settings.itemAmount(tier);
    }

    @Override
    public int interval(BusTier tier) {
        return Settings.itemInterval(tier);
    }

    @Override
    public int hold(BusTier tier) {
        return Settings.itemHold(tier);
    }

    @Override
    public BlockStorages.Lookup<Storage<ItemKey>> lookup() {
        return BlockStorages.ITEMS;
    }

    @Override
    public @Nullable BlockPos partner(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof ChestBlock) || state.getValue(ChestBlock.TYPE) == ChestType.SINGLE) return null;
        return pos.relative(ChestBlock.getConnectedDirection(state));
    }

    @Override
    public CompoundTag save(ItemKey resource) {
        return resource.save();
    }

    @Override
    public @Nullable ItemKey load(CompoundTag tag) {
        ItemKey variant = ItemKey.load(tag);
        return variant.isBlank() ? null : variant;
    }

    @Override
    public void drop(ServerLevel level, BlockPos pos, ItemKey resource, long amount) {
        int stackSize = resource.toStack(1).getMaxStackSize();
        while (amount > 0) {
            int count = (int) Math.min(stackSize, amount);
            level.addFreshEntity(new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, resource.toStack(count)));
            amount -= count;
        }
    }

    @Override
    public void passed(ServerLevel level, BlockPos controller, ItemKey resource) {
        if (level.getBlockEntity(controller) instanceof NetworkControllerBlockEntity blockEntity) blockEntity.display(resource.getItem());
    }

    @Override
    public boolean matches(BusFilter filter, ItemKey resource) {
        return filter.allows(resource.getItem());
    }

    @Override
    public Item icon(ItemKey resource) {
        return resource.getItem();
    }
}
