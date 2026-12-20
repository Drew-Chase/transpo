package com.github.drewchase.fabric.transpo.block;

import com.github.drewchase.fabric.transpo.bus.BusSystem;
import com.github.drewchase.fabric.transpo.bus.BusTier;
import com.github.drewchase.fabric.transpo.bus.TransferKind;
import com.github.drewchase.fabric.transpo.menu.TransferBusMenu;
import net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerFactory;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.text.DecimalFormat;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class TransferBusBlock extends Block implements EntityBlock {
    private static final DecimalFormat NUMBER = new DecimalFormat("#,##0.##");

    private static final Map<TransferKind<?>, TransferBusBlock[]> BLOCKS = new HashMap<>();

    private final TransferKind<?> kind;
    private final BusTier tier;

    public TransferBusBlock(Properties properties, TransferKind<?> kind, BusTier tier) {
        super(properties);
        this.kind = kind;
        this.tier = tier;
        BLOCKS.computeIfAbsent(kind, key -> new TransferBusBlock[BusTier.values().length])[tier.ordinal()] = this;
    }

    public static TransferBusBlock of(TransferKind<?> kind, BusTier tier) {
        return BLOCKS.get(kind)[tier.ordinal()];
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return null;
    }

    public TransferKind<?> kind() {
        return kind;
    }

    public BusTier tier() {
        return tier;
    }

    @Override
    @SuppressWarnings("deprecation")
    public @NotNull InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (player.getItemInHand(hand).getItem() instanceof BlockItem item && item.getBlock() instanceof TransferBusBlock) return InteractionResult.PASS;
        if (level instanceof ServerLevel serverLevel) {
            BusSystem system = BusSystem.get(serverLevel.getServer());
            system.verify(serverLevel, pos);
            if (!system.canUse(serverLevel, pos, player)) {
                BusSystem.deny(player);
                return InteractionResult.CONSUME;
            }
            player.openMenu(new MenuFactory(serverLevel, pos, getName()));
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean moved) {
        super.onPlace(state, level, pos, oldState, moved);
        if (!oldState.is(this) && level instanceof ServerLevel serverLevel) BusSystem.get(serverLevel.getServer()).place(serverLevel, pos, this);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (placer instanceof Player player && level instanceof ServerLevel serverLevel) {
            BusSystem.get(serverLevel.getServer()).claim(serverLevel, pos, player);
            PumpBlock.connect(serverLevel, pos, player);
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!newState.is(this) && level instanceof ServerLevel serverLevel) {
            BusSystem system = BusSystem.get(serverLevel.getServer());
            if (system.converting()) return;
            system.remove(serverLevel, pos);
        }
        super.onRemove(state, level, pos, newState, moved);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos neighbor, boolean moved) {
        super.neighborChanged(state, level, pos, block, neighbor, moved);
        if (level instanceof ServerLevel serverLevel) BusSystem.get(serverLevel.getServer()).place(serverLevel, pos, this);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable BlockGetter level, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, level, tooltip, flag);
        tooltip.add(Component.translatable("block.transpo.transfer_bus.tooltip.throughput." + kind.type().id(), Component.literal(NUMBER.format(kind.perSecond(tier))).withStyle(tier.color())).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("block.transpo.transfer_bus.tooltip.hold", Component.literal(NUMBER.format(tier.holdSeconds())).withStyle(tier.color())).withStyle(ChatFormatting.GRAY));
    }

    private record MenuFactory(ServerLevel level, BlockPos pos, Component title) implements ExtendedScreenHandlerFactory {
        @Override
        public @NotNull Component getDisplayName() {
            return title;
        }

        @Override
        public void writeScreenOpeningData(ServerPlayer player, FriendlyByteBuf buffer) {
            buffer.writeBlockPos(pos);
        }

        @Override
        public AbstractContainerMenu createMenu(int syncId, Inventory inventory, Player player) {
            return new TransferBusMenu(syncId, level, pos);
        }
    }
}
