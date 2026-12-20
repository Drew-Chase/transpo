package com.github.drewchase.fabric.transpo.item;

import com.github.drewchase.fabric.transpo.bus.BusSystem;
import com.github.drewchase.fabric.transpo.transfer.ControllerMode;
import com.github.drewchase.fabric.transpo.transfer.TransferOrder;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class ItemNetworkControllerItem extends BlockItem {

    public ItemNetworkControllerItem(Block block, Properties properties) {
        super(block, properties);
    }

    @Override
    protected boolean canPlace(@NotNull BlockPlaceContext context, @NotNull BlockState state) {
        return super.canPlace(context, state) && (!(context.getLevel() instanceof ServerLevel level) || BusSystem.mayConnect(level, context.getClickedPos(), false, context.getPlayer()));
    }

    @Override
    public void appendHoverText(ItemStack itemStack, @Nullable Level level, List<Component> list, TooltipFlag tooltipFlag) {
        super.appendHoverText(itemStack, level, list, tooltipFlag);
        CompoundTag tag = itemStack.getTag();
        final ControllerMode mode;
        if (tag != null) {
            mode = ControllerMode.fromId(tag.getCompound("BlockStateTag").getString("mode"));
        } else {
            mode = null;
        }
        CompoundTag blockEntityData = BlockItem.getBlockEntityData(itemStack);
        final TransferOrder order;
        final String network;
        if (blockEntityData != null) {
            order = TransferOrder.fromId(blockEntityData.getString("TransferOrder"));
            network = blockEntityData.getString("network");
        } else {
            order = null;
            network = null;
        }
        if (mode != null) {
            list.add(Component.translatable("item.transpo.item_network_controller_block.tooltip.mode", mode.displayName().withStyle(s -> s.withColor(mode.color()))).withStyle(s -> s.withColor(ChatFormatting.GRAY)));
        }
        if (order != null) {
            list.add(Component.translatable("item.transpo.item_network_controller_block.tooltip.order", order.displayName().withStyle(s -> s.withColor(order.color()))).withStyle(s -> s.withColor(ChatFormatting.GRAY)));
        }
        if (network != null && !network.isEmpty()) {
            list.add(Component.translatable("item.transpo.item_network_controller_block.tooltip.network", Component.literal(network).withStyle(s -> s.withColor(ChatFormatting.GOLD))).withStyle(s -> s.withColor(ChatFormatting.GRAY)));
        }
    }
}
