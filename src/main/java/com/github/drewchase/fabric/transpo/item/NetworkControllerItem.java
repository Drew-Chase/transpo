package com.github.drewchase.fabric.transpo.item;

import com.github.drewchase.fabric.transpo.compat.StackData;
import com.github.drewchase.fabric.transpo.compat.ModBlockItem;
import com.github.drewchase.fabric.transpo.block.ControllerBlock;
import com.github.drewchase.fabric.transpo.block.entity.NetworkControllerBlockEntity;
import com.github.drewchase.fabric.transpo.bus.BusSystem;
import com.github.drewchase.fabric.transpo.persistence.NodeIndex;
import com.github.drewchase.fabric.transpo.transfer.ControllerMode;
import com.github.drewchase.fabric.transpo.transfer.TransferOrder;
import com.github.drewchase.fabric.transpo.transfer.TransferType;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class NetworkControllerItem extends ModBlockItem {

    public NetworkControllerItem(Block block, Properties properties) {
        super(block, properties);
    }

    @Override
    protected boolean canPlace(@NotNull BlockPlaceContext context, @NotNull BlockState state) {
        return super.canPlace(context, state) && (!(context.getLevel() instanceof ServerLevel level) || BusSystem.mayConnect(level, context.getClickedPos(), null, context.getPlayer()));
    }

    @Override
    public void appendHoverText(ItemStack itemStack, @Nullable Level level, List<Component> list, TooltipFlag tooltipFlag) {
        super.appendHoverText(itemStack, level, list, tooltipFlag);
        CompoundTag data = StackData.block(itemStack);
        if (data == null) data = new CompoundTag();
        String name = NodeIndex.nameOf(data);
        if (!name.isEmpty()) list.add(Component.translatable("item.transpo.item_network_controller_block.tooltip.name", Component.literal(name).withStyle(ChatFormatting.WHITE)).withStyle(ChatFormatting.GRAY));
        List<TransferType> types = ((ControllerBlock) getBlock()).types();
        if (types.size() == 1) {
            channel(list, ControllerMode.fromId(StackData.property(itemStack, "mode")), data);
            return;
        }
        for (TransferType type : types) {
            CompoundTag channel = NetworkControllerBlockEntity.channel(data, types, type);
            ControllerMode mode = ControllerMode.fromId(StackData.property(itemStack, type.id() + "_mode"));
            if (mode == null || !channel.contains("network")) continue;
            list.add(Component.translatable("item.transpo.universal_controller.tooltip.channel", Component.translatable("screen.transpo.item_network_controller.type." + type.id()), mode.displayName().withStyle(s -> s.withColor(mode.color())), Component.literal(channel.getString("network")).withStyle(ChatFormatting.GOLD)).withStyle(ChatFormatting.GRAY));
        }
    }

    private static void channel(List<Component> list, @Nullable ControllerMode mode, CompoundTag data) {
        TransferOrder order = TransferOrder.fromId(data.getString("TransferOrder"));
        String network = data.getString("network");
        if (mode != null) list.add(Component.translatable("item.transpo.item_network_controller_block.tooltip.mode", mode.displayName().withStyle(s -> s.withColor(mode.color()))).withStyle(ChatFormatting.GRAY));
        if (order != null) list.add(Component.translatable("item.transpo.item_network_controller_block.tooltip.order", order.displayName().withStyle(s -> s.withColor(order.color()))).withStyle(ChatFormatting.GRAY));
        if (!network.isEmpty()) list.add(Component.translatable("item.transpo.item_network_controller_block.tooltip.network", Component.literal(network).withStyle(ChatFormatting.GOLD)).withStyle(ChatFormatting.GRAY));
    }
}
