package com.github.drewchase.fabric.transpo.block;

import com.github.drewchase.fabric.transpo.block.entity.TankBlockEntity;
import com.github.drewchase.fabric.transpo.block.entity.TankGroup;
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
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.core.Direction;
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
        BlockState state = stateDefinition.any();
        for (Direction direction : Direction.values()) state = state.setValue(side(direction), false);
        registerDefaultState(state);
    }

    /** Whether this tank joins the neighbouring tank on that side. Visual only: each tank keeps its own fluid. */
    public static BooleanProperty side(Direction direction) {
        return PipeBlock.PROPERTY_BY_DIRECTION.get(direction);
    }

    private boolean joins(BlockState neighbor) {
        return neighbor.getBlock() == this;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        for (Direction direction : Direction.values()) builder.add(side(direction));
    }

    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState state = defaultBlockState();
        for (Direction direction : Direction.values()) {
            state = state.setValue(side(direction), joins(context.getLevel().getBlockState(context.getClickedPos().relative(direction))));
        }
        return state;
    }

    @Override
    @SuppressWarnings("deprecation")
    public @NotNull BlockState updateShape(BlockState state, Direction direction, BlockState neighborState, LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        boolean joined = joins(neighborState);
        if (joined != state.getValue(side(direction))) {
            if (level.getBlockEntity(pos) instanceof TankBlockEntity tank) tank.invalidateGroup();
            // A newly joined group spreads its fluid over its layers on the next tick.
            if (joined) level.scheduleTick(pos, this, 1);
        }
        return state.setValue(side(direction), joined);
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
        TankGroup group = tank.group();
        if (container) FluidStorageUtil.interactWithFluidStorage(group, player, hand);
        else player.displayClientMessage(describe(group.getResource(), group.getAmount(), group.getCapacity()), true);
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
        if (level.getBlockEntity(pos) instanceof TankBlockEntity tank) tank.group().settle();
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
