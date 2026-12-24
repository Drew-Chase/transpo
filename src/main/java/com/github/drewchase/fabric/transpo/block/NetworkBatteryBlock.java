package com.github.drewchase.fabric.transpo.block;

import com.github.drewchase.fabric.transpo.compat.Vanilla;
import com.github.drewchase.fabric.transpo.compat.StackData;
import com.github.drewchase.fabric.transpo.compat.ModBlock;
import com.github.drewchase.fabric.transpo.block.entity.NetworkBatteryBlockEntity;
import com.github.drewchase.fabric.transpo.bus.BusTier;
import com.github.drewchase.fabric.transpo.bus.EnergyTransferKind;
import com.github.drewchase.fabric.transpo.menu.NetworkMenuFactory;
import com.github.drewchase.fabric.transpo.persistence.BatteryIndex;
import com.github.drewchase.fabric.transpo.persistence.ControllerIndex;
import com.github.drewchase.fabric.transpo.persistence.NodeIndex;
import com.github.drewchase.fabric.transpo.persistence.TranspoNetworks;
import com.github.drewchase.fabric.transpo.platform.Menus;
import com.github.drewchase.fabric.transpo.registry.TranspoRegistries;
import com.github.drewchase.fabric.transpo.storage.Energy;
import com.github.drewchase.fabric.transpo.transfer.Network;
import com.github.drewchase.fabric.transpo.transfer.TransferType;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** Adds storage to an energy network. It exposes no energy storage of its own, so cables and machines ignore it. */
public class NetworkBatteryBlock extends ModBlock implements EntityBlock {
    public static final TransferType TYPE = TransferType.ENERGY;
    private static final List<TransferType> TYPES = List.of(TYPE);
    public static final int MAX_CHARGE = 4;
    public static final IntegerProperty CHARGE = IntegerProperty.create("charge", 0, MAX_CHARGE);

    private final BusTier tier;

    public NetworkBatteryBlock(Properties properties, BusTier tier) {
        super(properties);
        this.tier = tier;
        registerDefaultState(getStateDefinition().any().setValue(CHARGE, 0));
    }

    public BusTier tier() {
        return tier;
    }

    public long capacity() {
        return BatteryIndex.capacity(tier);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(CHARGE);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new NetworkBatteryBlockEntity(pos, state);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide() || type != TranspoRegistries.NETWORK_BATTERY_BLOCK_ENTITY) return null;
        return (BlockEntityTicker<T>) (BlockEntityTicker<NetworkBatteryBlockEntity>) NetworkBatteryBlockEntity::tick;
    }

    @Override
    @SuppressWarnings("deprecation")
    public @NotNull InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!level.isClientSide() && level.getBlockEntity(pos) instanceof NetworkBatteryBlockEntity battery) Menus.open(player, NetworkMenuFactory.block(battery, TYPES, capacity(), getName()));
        return Vanilla.success(level.isClientSide());
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean moved) {
        super.onPlace(state, level, pos, oldState, moved);
        if (!oldState.is(this) && level instanceof ServerLevel server) BatteryIndex.get(server.getServer()).place(ControllerIndex.key(server, pos), tier);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level instanceof ServerLevel server) NodeIndex.place(server, pos, stack);
        CompoundTag tag = StackData.block(stack);
        if (tag == null || !(level instanceof ServerLevel server) || !(level.getBlockEntity(pos) instanceof NetworkBatteryBlockEntity battery)) return;
        BatteryIndex.get(server.getServer()).fill(ControllerIndex.key(server, pos), tag.getLong("Energy"));
        Network network = tag.hasUUID("NetworkId") ? TranspoNetworks.get(server.getServer()).network(tag.getUUID("NetworkId")) : null;
        if (network != null && placer instanceof Player player && network.canLink(player)) battery.link(network, player);
        battery.refresh();
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!newState.is(this) && level.getBlockEntity(pos) instanceof NetworkBatteryBlockEntity battery) battery.remove();
        super.onRemove(state, level, pos, newState, moved);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable BlockGetter level, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, level, tooltip, flag);
        CompoundTag tag = StackData.block(stack);
        long energy = tag == null ? 0 : tag.getLong("Energy");
        String network = tag == null ? "" : tag.getString("network");
        tooltip.add(Component.translatable("block.transpo.network_battery.tooltip.energy", EnergyTransferKind.energy(energy), Component.literal(EnergyTransferKind.energy(capacity())).withStyle(tier.color())).withStyle(ChatFormatting.GRAY));
        String name = tag == null ? "" : NodeIndex.nameOf(tag);
        if (!name.isEmpty()) tooltip.add(Component.translatable("item.transpo.item_network_controller_block.tooltip.name", Component.literal(name).withStyle(ChatFormatting.WHITE)).withStyle(ChatFormatting.GRAY));
        if (!network.isEmpty()) tooltip.add(Component.translatable("item.transpo.item_network_controller_block.tooltip.network", Component.literal(network).withStyle(ChatFormatting.GOLD)).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("block.transpo.network_battery.tooltip.use").withStyle(ChatFormatting.DARK_GRAY));
    }
}
