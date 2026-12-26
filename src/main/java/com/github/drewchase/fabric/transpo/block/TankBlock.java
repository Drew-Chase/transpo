package com.github.drewchase.fabric.transpo.block;

import com.github.drewchase.fabric.transpo.compat.Vanilla;
import com.github.drewchase.fabric.transpo.compat.StackData;
import com.github.drewchase.fabric.transpo.compat.ModBlock;
import com.github.drewchase.fabric.transpo.block.entity.TankBlockEntity;
import com.github.drewchase.fabric.transpo.block.entity.TankGroup;
import com.github.drewchase.fabric.transpo.bus.BusTier;
import com.github.drewchase.fabric.transpo.bus.FluidTransferKind;
import com.github.drewchase.fabric.transpo.config.Settings;
import com.github.drewchase.fabric.transpo.storage.FluidContainers;
import com.github.drewchase.fabric.transpo.storage.FluidKey;
import com.github.drewchase.fabric.transpo.storage.FluidStorage;
import com.github.drewchase.fabric.transpo.storage.FluidTraits;
import com.github.drewchase.fabric.transpo.storage.SimpleFluidStorage;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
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

public class TankBlock extends ModBlock implements EntityBlock, ConvertibleStorage {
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
        return stateAt(context.getLevel(), context.getClickedPos());
    }

    private BlockState stateAt(Level level, BlockPos pos) {
        BlockState state = defaultBlockState();
        for (Direction direction : Direction.values()) state = state.setValue(side(direction), joins(level.getBlockState(pos.relative(direction))));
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

    @Override
    public BusTier tier() {
        return tier;
    }

    @Override
    public String family() {
        return "tank";
    }

    @Override
    public boolean convertsTo(Block other) {
        return other instanceof TankBlock tank && tank.tier != tier;
    }

    @Override
    public boolean canConvert(ServerLevel level, BlockPos pos, Player player) {
        return true;
    }

    @Override
    public List<BlockPos> joined(ServerLevel level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof TankBlockEntity tank ? tank.group().positions() : List.of();
    }

    /** If all joined tanks change, they share their fluid again. Otherwise each has to hold its own. */
    @Override
    public List<BlockPos> fitting(ServerLevel level, List<BlockPos> blocks, ConvertibleStorage target) {
        long capacity = ((TankBlock) target).capacity();
        if (capacity >= capacity() || !(level.getBlockEntity(blocks.get(0)) instanceof TankBlockEntity first)) return blocks;
        TankGroup group = first.group();
        if (group.size() == blocks.size() && group.fits(capacity)) return blocks;
        return blocks.stream().filter(pos -> level.getBlockEntity(pos) instanceof TankBlockEntity tank && tank.amount() <= capacity).toList();
    }

    @Override
    public int replace(ServerLevel level, List<BlockPos> blocks, ConvertibleStorage target) {
        int replaced = 0;
        for (BlockPos pos : blocks) {
            if (!(level.getBlockEntity(pos) instanceof TankBlockEntity old)) continue;
            FluidKey fluid = old.fluid();
            long amount = old.amount();
            if (!level.setBlock(pos, ((TankBlock) target).stateAt(level, pos), Block.UPDATE_ALL)) continue;
            // Minecraft makes a new block entity for the new block.
            if (level.getBlockEntity(pos) instanceof TankBlockEntity tank) tank.replaceContent(fluid, amount);
            level.scheduleTick(pos, target.block(), 1);
            replaced++;
        }
        return replaced;
    }

    public long capacity() {
        return Settings.tankCapacity(tier) * FluidStorage.BUCKET;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new TankBlockEntity(pos, state);
    }

    @Override
    @SuppressWarnings("deprecation")
    public @NotNull InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        ItemStack held = player.getItemInHand(hand);
        boolean container = FluidContainers.isHeld(player, hand);
        if (!held.isEmpty() && !container) return InteractionResult.PASS;
        if (level.isClientSide() || !(level.getBlockEntity(pos) instanceof TankBlockEntity tank)) return InteractionResult.SUCCESS;
        TankGroup group = tank.group();
        if (container) FluidContainers.use(group, player, hand);
        else Vanilla.tell(player, describe(group.getResource(), group.getAmount(), group.getCapacity()));
        return InteractionResult.CONSUME;
    }

    public static Component describe(FluidKey fluid, long amount, long capacity) {
        String stored = FluidTransferKind.buckets(amount) + " / " + FluidTransferKind.buckets(capacity);
        if (fluid.isBlank() || amount <= 0) return Component.translatable("message.transpo.tank.empty", stored);
        return Component.translatable("message.transpo.tank", FluidTraits.name(fluid), stored);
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
    public int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos/*? if >=1.21.9 {*//*, net.minecraft.core.Direction side*//*?}*/) {
        if (!(level.getBlockEntity(pos) instanceof TankBlockEntity tank) || tank.amount() <= 0) return 0;
        return 1 + (int) Math.min(14, tank.amount() * 14 / capacity());
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable BlockGetter level, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, level, tooltip, flag);
        CompoundTag data = StackData.block(stack);
        SimpleFluidStorage.Content content = SimpleFluidStorage.read(data == null ? new CompoundTag() : data);
        tooltip.add(describe(content.fluid(), content.amount(), capacity()).copy().withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("block.transpo.tank.tooltip.use").withStyle(ChatFormatting.DARK_GRAY));
    }
}
