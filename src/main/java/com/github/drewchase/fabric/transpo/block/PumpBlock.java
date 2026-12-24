package com.github.drewchase.fabric.transpo.block;

import com.github.drewchase.fabric.transpo.compat.ModBlock;
import com.github.drewchase.fabric.transpo.block.entity.PumpBlockEntity;
import com.github.drewchase.fabric.transpo.bus.BusSystem;
import com.github.drewchase.fabric.transpo.bus.BusTier;
import com.github.drewchase.fabric.transpo.bus.EnergyTransferKind;
import com.github.drewchase.fabric.transpo.bus.FaceMode;
import com.github.drewchase.fabric.transpo.bus.FluidTransferKind;
import com.github.drewchase.fabric.transpo.menu.PumpMenu;
import com.github.drewchase.fabric.transpo.platform.DataMenuProvider;
import com.github.drewchase.fabric.transpo.platform.Menus;
import com.github.drewchase.fabric.transpo.registry.TranspoRegistries;
import com.github.drewchase.fabric.transpo.storage.BlockStorages;
import com.github.drewchase.fabric.transpo.storage.Energy;
import com.github.drewchase.fabric.transpo.storage.FluidContainers;
import com.github.drewchase.fabric.transpo.storage.FluidStorage;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
//? if <1.21.2
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.text.DecimalFormat;
import java.util.List;

public class PumpBlock extends ModBlock implements EntityBlock {
    public static final /*? if >=1.21.2 {*//*net.minecraft.world.level.block.state.properties.EnumProperty<Direction>*//*?} else {*/DirectionProperty/*?}*/ FACING = BlockStateProperties.FACING;
    public static final long ENERGY_PER_BUCKET = 100;
    private static final int ENERGY_TICKS = 80;
    private static final long MIN_ENERGY = 1000;
    private static final int[] RADIUS = {1, 5, 16, 64};
    private static final int[] INTERVAL = {20, 4, 1, 1};
    private static final int[] BLOCKS = {1, 1, 4, 64};
    private static final int[] SCAN = {9, 1024, 4096, 16384};
    private static final long[] BUFFER = {4, 16, 64, 1024};
    private static final DecimalFormat NUMBER = new DecimalFormat("#,##0.##");

    private final BusTier tier;

    public PumpBlock(Properties properties, BusTier tier) {
        super(properties);
        this.tier = tier;
        registerDefaultState(getStateDefinition().any().setValue(FACING, Direction.DOWN));
    }

    public BusTier tier() {
        return tier;
    }

    public int radius() {
        return RADIUS[tier.ordinal()];
    }

    public int depth() {
        return tier == BusTier.TIER_1 ? 1 : 2 * radius() + 1;
    }

    public int interval() {
        return INTERVAL[tier.ordinal()];
    }

    public int blocks() {
        return BLOCKS[tier.ordinal()];
    }

    public int scan() {
        return SCAN[tier.ordinal()];
    }

    public long buffer() {
        return BUFFER[tier.ordinal()] * FluidStorage.BUCKET;
    }

    /** Energy per tick at full speed. */
    public long energyUse() {
        return ENERGY_PER_BUCKET * blocks() / interval();
    }

    public long energyCapacity() {
        return Math.max(MIN_ENERGY, energyUse() * ENERGY_TICKS);
    }

    public double bucketsPerSecond() {
        return blocks() * 20.0 / interval();
    }

    public BoundingBox area(BlockPos pos, Direction facing) {
        int r = radius();
        Direction.Axis axis = facing.getAxis();
        int x = axis == Direction.Axis.X ? 0 : r;
        int y = axis == Direction.Axis.Y ? 0 : r;
        int z = axis == Direction.Axis.Z ? 0 : r;
        BlockPos near = pos.relative(facing);
        BlockPos far = pos.relative(facing, depth());
        return BoundingBox.fromCorners(near.offset(-x, -y, -z), far.offset(x, y, z));
    }

    public Component size() {
        int side = 2 * radius() + 1;
        return Component.translatable("block.transpo.pump.size", side, side, depth());
    }

    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getNearestLookingDirection());
    }

    @Override
    @SuppressWarnings("deprecation")
    public @NotNull BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    @SuppressWarnings("deprecation")
    public @NotNull BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new PumpBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide() || type != TranspoRegistries.PUMP_BLOCK_ENTITY) return null;
        return (world, pos, current, blockEntity) -> ((PumpBlockEntity) blockEntity).tick((ServerLevel) world, pos, current);
    }

    @Override
    @SuppressWarnings("deprecation")
    public @NotNull InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (player.getItemInHand(hand).getItem() instanceof BlockItem item && (item.getBlock() instanceof TransferBusBlock || item.getBlock() instanceof PumpBlock)) return InteractionResult.PASS;
        if (!(level instanceof ServerLevel server) || !(level.getBlockEntity(pos) instanceof PumpBlockEntity pump)) return InteractionResult.SUCCESS;
        if (FluidContainers.isHeld(player, hand)) FluidContainers.use(pump.storage(null), player, hand);
        else Menus.open(player, new MenuFactory(server, pos, getName()));
        return InteractionResult.CONSUME;
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean moved) {
        super.onPlace(state, level, pos, oldState, moved);
        if (oldState.is(this) && oldState != state) BlockStorages.changed(level, pos);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!(level instanceof ServerLevel server) || !(placer instanceof Player player)) return;
        for (Direction direction : Direction.values()) connect(server, pos.relative(direction), player);
    }

    /** Turns on the sides between a bus and the pumps around it: fluid buses pull from them, energy cables power them. */
    public static void connect(ServerLevel level, BlockPos bus, Player player) {
        if (!(level.getBlockState(bus).getBlock() instanceof TransferBusBlock block)) return;
        FaceMode mode = block.kind() == FluidTransferKind.INSTANCE ? FaceMode.PULL : block.kind() == EnergyTransferKind.INSTANCE ? FaceMode.PUSH : null;
        if (mode == null) return;
        BusSystem system = BusSystem.get(level.getServer());
        if (!system.canUse(level, bus, player)) return;
        for (Direction direction : Direction.values()) {
            BlockState neighbor = level.getBlockState(bus.relative(direction));
            if (!(neighbor.getBlock() instanceof PumpBlock) || neighbor.getValue(FACING) == direction.getOpposite()) continue;
            if (system.mode(level, bus, direction) == FaceMode.IGNORE) system.setMode(level, bus, direction, mode);
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable BlockGetter level, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, level, tooltip, flag);
        tooltip.add(Component.translatable("block.transpo.pump.tooltip.area", size().copy().withStyle(tier.color())).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("block.transpo.pump.tooltip.rate", Component.literal(NUMBER.format(bucketsPerSecond())).withStyle(tier.color())).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("block.transpo.pump.tooltip.tank", Component.literal(FluidTransferKind.buckets(buffer())).withStyle(tier.color())).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("block.transpo.pump.tooltip.energy", Component.literal(NUMBER.format(energyUse())).withStyle(tier.color())).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("block.transpo.pump.tooltip.use").withStyle(ChatFormatting.DARK_GRAY));
    }

    private record MenuFactory(ServerLevel level, BlockPos pos, Component title) implements DataMenuProvider {
        @Override
        public @NotNull Component getDisplayName() {
            return title;
        }

        @Override
        public void write(FriendlyByteBuf buffer) {
            buffer.writeBlockPos(pos);
        }

        @Override
        public AbstractContainerMenu createMenu(int syncId, Inventory inventory, Player player) {
            return new PumpMenu(syncId, level, pos, (ServerPlayer) player);
        }
    }
}
