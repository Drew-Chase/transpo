package com.github.drewchase.fabric.transpo.block;

import com.github.drewchase.fabric.transpo.block.entity.TankBlockEntity;
import com.github.drewchase.fabric.transpo.bus.BusTier;
import com.github.drewchase.fabric.transpo.bus.FluidTransferKind;
import net.fabricmc.fabric.api.transfer.v1.context.ContainerItemContext;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorageUtil;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariantAttributes;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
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

import java.util.List;

public class TankBlock extends Block implements EntityBlock {
    private static final long[] CAPACITY = {32, 512, 8192, 1_048_576};

    private final BusTier tier;

    public TankBlock(Properties properties, BusTier tier) {
        super(properties);
        this.tier = tier;
    }

    public BusTier tier() {
        return tier;
    }

    public long capacity() {
        return CAPACITY[tier.ordinal()] * FluidConstants.BUCKET;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new TankBlockEntity(pos, state);
    }

    @Override
    @SuppressWarnings("deprecation")
    public @NotNull InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        ItemStack held = player.getItemInHand(hand);
        boolean container = ContainerItemContext.forPlayerInteraction(player, hand).find(FluidStorage.ITEM) != null;
        if (!held.isEmpty() && !container) return InteractionResult.PASS;
        if (level.isClientSide || !(level.getBlockEntity(pos) instanceof TankBlockEntity tank)) return InteractionResult.SUCCESS;
        if (container) FluidStorageUtil.interactWithFluidStorage(tank.storage(), player, hand);
        else player.displayClientMessage(describe(tank.fluid(), tank.amount(), capacity()), true);
        return InteractionResult.CONSUME;
    }

    public static Component describe(FluidVariant fluid, long amount, long capacity) {
        String stored = FluidTransferKind.buckets(amount) + " / " + FluidTransferKind.buckets(capacity);
        if (fluid.isBlank() || amount <= 0) return Component.translatable("message.transpo.tank.empty", stored);
        return Component.translatable("message.transpo.tank", FluidVariantAttributes.getName(fluid), stored);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        level.sendBlockUpdated(pos, state, state, Block.UPDATE_CLIENTS);
        level.updateNeighbourForOutputSignal(pos, this);
    }

    @Override
    @SuppressWarnings("deprecation")
    public boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    @SuppressWarnings("deprecation")
    public int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        if (!(level.getBlockEntity(pos) instanceof TankBlockEntity tank) || tank.amount() <= 0) return 0;
        return 1 + (int) (tank.amount() * 14 / capacity());
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable BlockGetter level, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, level, tooltip, flag);
        CompoundTag data = BlockItem.getBlockEntityData(stack);
        FluidVariant fluid = data == null ? FluidVariant.blank() : FluidVariant.fromNbt(data.getCompound("Fluid").getCompound("variant"));
        long amount = data == null ? 0 : data.getCompound("Fluid").getLong("amount");
        tooltip.add(describe(fluid, amount, capacity()).copy().withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("block.transpo.tank.tooltip.use").withStyle(ChatFormatting.DARK_GRAY));
    }
}
