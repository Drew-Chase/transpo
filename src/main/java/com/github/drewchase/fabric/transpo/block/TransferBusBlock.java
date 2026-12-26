package com.github.drewchase.fabric.transpo.block;

import com.github.drewchase.fabric.transpo.compat.Vanilla;
import com.github.drewchase.fabric.transpo.compat.ModBlock;
import com.github.drewchase.fabric.transpo.block.entity.TransferBusBlockEntity;
import com.github.drewchase.fabric.transpo.bus.BusSystem;
import com.github.drewchase.fabric.transpo.bus.BusTier;
import com.github.drewchase.fabric.transpo.bus.EnergyTransferKind;
import com.github.drewchase.fabric.transpo.bus.FaceMode;
import com.github.drewchase.fabric.transpo.bus.TransferKind;
import com.github.drewchase.fabric.transpo.menu.TransferBusMenu;
import com.github.drewchase.fabric.transpo.platform.DataMenuProvider;
import com.github.drewchase.fabric.transpo.platform.Menus;
import com.github.drewchase.fabric.transpo.registry.TranspoRegistries;
import com.github.drewchase.fabric.transpo.storage.Moves;
import com.github.drewchase.fabric.transpo.transfer.ControllerMode;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.text.DecimalFormat;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class TransferBusBlock extends ModBlock implements EntityBlock, SimpleWaterloggedBlock, ConvertibleBlock {
    private static final DecimalFormat NUMBER = new DecimalFormat("#,##0.##");
    private static final String TOOLTIP = "block.transpo.transfer_bus.tooltip.";

    private static final Map<TransferKind<?>, TransferBusBlock[]> BLOCKS = new HashMap<>();
    private static final Direction[] DIRECTIONS = Direction.values();
    /** Hub width in pixels per tier; the models in {@code models/block/*_transfer_bus_tier_N.json} match it. */
    private static final int[] HUB = {6, 8, 8, 10, 10};
    /** Arm width in pixels per tier, flange included. */
    private static final int[] ARM = {6, 6, 8, 8, 8};
    /** The same widths for energy cables, which are thinner; see {@code models/block/energy_cable_tier_N.json}. */
    private static final int[] CABLE_HUB = {4, 6, 6, 8, 8};
    private static final int[] CABLE_ARM = {4, 4, 6, 6, 6};

    private static final Map<Direction, EnumProperty<BusLink>> SIDES = new EnumMap<>(Direction.class);
    public static final BooleanProperty WATERLOGGED = BlockStateProperties.WATERLOGGED;

    static {
        for (Direction direction : DIRECTIONS) SIDES.put(direction, EnumProperty.create(direction.getSerializedName(), BusLink.class));
    }

    private final VoxelShape[] shapes = new VoxelShape[1 << 6];

    private final TransferKind<?> kind;
    private final BusTier tier;

    public TransferBusBlock(Properties properties, TransferKind<?> kind, BusTier tier) {
        super(properties);
        this.kind = kind;
        this.tier = tier;
        BlockState state = stateDefinition.any();
        for (Direction direction : DIRECTIONS) state = state.setValue(side(direction), BusLink.NONE);
        registerDefaultState(state.setValue(WATERLOGGED, false));
        buildShapes();
        BLOCKS.computeIfAbsent(kind, key -> new TransferBusBlock[BusTier.values().length])[tier.ordinal()] = this;
    }

    public static EnumProperty<BusLink> side(Direction direction) {
        return SIDES.get(direction);
    }

    private void buildShapes() {
        boolean cable = kind == EnergyTransferKind.INSTANCE;
        double hub = (cable ? CABLE_HUB : HUB)[tier.ordinal()] / 2.0;
        double arm = (cable ? CABLE_ARM : ARM)[tier.ordinal()] / 2.0;
        VoxelShape core = Block.box(8 - hub, 8 - hub, 8 - hub, 8 + hub, 8 + hub, 8 + hub);
        VoxelShape[] arms = new VoxelShape[DIRECTIONS.length];
        for (Direction direction : DIRECTIONS) {
            double[] min = {8 - arm, 8 - arm, 8 - arm};
            double[] max = {8 + arm, 8 + arm, 8 + arm};
            int axis = direction.getAxis().ordinal();
            if (direction.getAxisDirection() == Direction.AxisDirection.POSITIVE) max[axis] = 16;
            else min[axis] = 0;
            arms[direction.ordinal()] = Block.box(min[0], min[1], min[2], max[0], max[1], max[2]);
        }
        for (int mask = 0; mask < shapes.length; mask++) {
            VoxelShape shape = core;
            for (Direction direction : DIRECTIONS) {
                if ((mask & 1 << direction.ordinal()) != 0) shape = Shapes.or(shape, arms[direction.ordinal()]);
            }
            shapes[mask] = shape.optimize();
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    public @NotNull VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        int mask = 0;
        for (Direction direction : DIRECTIONS) {
            BusLink link = state.getValue(side(direction));
            if (link == BusLink.PIPE || link == BusLink.END && end(level, pos, direction) != FaceMode.IGNORE) mask |= 1 << direction.ordinal();
        }
        return shapes[mask];
    }

    /** The end of a pipe is only drawn where it meets a thinner one, which would leave a gap around itself. */
    @Override
    @SuppressWarnings("deprecation")
    public boolean skipRendering(BlockState state, BlockState neighbor, Direction direction) {
        return !(neighbor.getBlock() instanceof TransferBusBlock bus) || bus.kind != kind || bus.arm() >= arm();
    }

    private int arm() {
        return (kind == EnergyTransferKind.INSTANCE ? CABLE_ARM : ARM)[tier.ordinal()];
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        for (Direction direction : DIRECTIONS) builder.add(side(direction));
        builder.add(WATERLOGGED);
    }

    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        // Water that only flows here is pushed out, as with other blocks that can hold water.
        BlockState state = defaultBlockState().setValue(WATERLOGGED, level.getFluidState(pos).getType() == Fluids.WATER);
        for (Direction direction : DIRECTIONS) {
            BlockPos neighbor = pos.relative(direction);
            state = state.setValue(side(direction), link(level, neighbor, level.getBlockState(neighbor), direction));
        }
        return state;
    }

    @Override
    @SuppressWarnings("deprecation")
    public boolean canBeReplaced(BlockState state, Fluid fluid) {
        return false;
    }

    @Override
    @SuppressWarnings("deprecation")
    public @NotNull FluidState getFluidState(BlockState state) {
        return state.getValue(WATERLOGGED) ? Fluids.WATER.defaultFluidState() : super.getFluidState(state);
    }

    @Override
    @SuppressWarnings("deprecation")
    public @NotNull BlockState updateShape(BlockState state, Direction direction, BlockState neighborState, LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        if (state.getValue(WATERLOGGED)) level.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
        BusLink link = link(level, neighborPos, neighborState, direction);
        // Only the server knows which pipes of other mods connect.
        if (level.isClientSide() && link == BusLink.NONE && state.getValue(side(direction)) == BusLink.END && !neighborState.isAir() && !(neighborState.getBlock() instanceof TransferBusBlock)) link = BusLink.END;
        // A changed state is handled in onPlace. Here only the mode may have changed.
        if (link == BusLink.END && state.getValue(side(direction)) == link && level instanceof ServerLevel server) showEnd(server, pos, neighborState, direction);
        return state.setValue(side(direction), link);
    }

    /** Visual connection only: the bus graph decides what actually links. */
    private BusLink link(LevelAccessor level, BlockPos neighborPos, BlockState neighbor, Direction direction) {
        if (neighbor.getBlock() instanceof TransferBusBlock bus) return bus.kind == kind ? BusLink.PIPE : BusLink.NONE;
        if (neighbor.getBlock() instanceof NetworkPort port) return port.mode(neighbor, kind.type()) == null ? BusLink.NONE : BusLink.END;
        if (level instanceof ServerLevel server && BusSystem.isPipe(server, neighborPos.relative(direction.getOpposite()), direction, kind.type())) return BusLink.END;
        if (!neighbor.hasBlockEntity() || !(level instanceof Level world) || !kind.exposes(world, neighborPos, direction.getOpposite())) return BusLink.NONE;
        return BusLink.END;
    }

    /** What an end side should show. Controllers show the way cargo flows: Input takes from the line, Output feeds it. */
    private FaceMode endMode(ServerLevel level, BlockPos pos, BlockState neighbor, Direction direction) {
        if (neighbor.getBlock() instanceof NetworkPort port) {
            return port.mode(neighbor, kind.type()) == ControllerMode.INPUT ? FaceMode.PUSH : FaceMode.PULL;
        }
        return BusSystem.get(level.getServer()).mode(level, pos, direction);
    }

    /** What an end side shows. An unknown position counts as pulled, so collision boxes include the arm. */
    public static FaceMode end(BlockGetter level, BlockPos pos, Direction direction) {
        return level.getBlockEntity(pos) instanceof TransferBusBlockEntity bus ? bus.end(direction) : FaceMode.PULL;
    }

    private void showEnds(ServerLevel level, BlockPos pos, BlockState state) {
        for (Direction direction : DIRECTIONS) {
            if (state.getValue(side(direction)) == BusLink.END) showEnd(level, pos, level.getBlockState(pos.relative(direction)), direction);
        }
    }

    private void showEnd(ServerLevel level, BlockPos pos, BlockState neighbor, Direction direction) {
        if (level.getBlockEntity(pos) instanceof TransferBusBlockEntity bus) bus.setEnd(direction, endMode(level, pos, neighbor, direction));
    }

    /** Whether any side touches something the bus screen can configure: a storage of this kind or a matching controller. */
    private boolean hasEndpoint(Level level, BlockPos pos) {
        for (Direction direction : DIRECTIONS) {
            BlockPos neighborPos = pos.relative(direction);
            BlockState neighbor = level.getBlockState(neighborPos);
            if (neighbor.getBlock() instanceof TransferBusBlock) continue;
            if (neighbor.getBlock() instanceof NetworkPort port) {
                if (port.mode(neighbor, kind.type()) != null) return true;
                continue;
            }
            if (level.getBlockState(pos).getValue(side(direction)) == BusLink.END || neighbor.hasBlockEntity() && kind.exposes(level, neighborPos, direction.getOpposite())) return true;
        }
        return false;
    }

    private boolean storage(Level level, BlockPos pos, Direction direction) {
        BlockPos neighbor = pos.relative(direction);
        if (controller(level, pos, direction)) return false;
        return level.getBlockState(pos).getValue(side(direction)) == BusLink.END || level.getBlockState(neighbor).hasBlockEntity() && kind.exposes(level, neighbor, direction.getOpposite());
    }

    private boolean controller(Level level, BlockPos pos, Direction direction) {
        return NetworkPort.modeOf(level.getBlockState(pos.relative(direction)), kind.type()) != null;
    }

    /** The side a click means: the arm it hit, else the face, else the only side with a storage. */
    private Direction clicked(Level level, BlockPos pos, BlockState state, Vec3 hit, Direction face) {
        Vec3 offset = hit.subtract(Vec3.atCenterOf(pos));
        Direction arm = Vanilla.nearest(offset.x, offset.y, offset.z);
        double reach = Math.max(Math.abs(offset.x), Math.max(Math.abs(offset.y), Math.abs(offset.z)));
        double hub = (kind == EnergyTransferKind.INSTANCE ? CABLE_HUB : HUB)[tier.ordinal()] / 32.0;
        Direction side = reach > hub + 1.0e-4 && state.getValue(side(arm)) != BusLink.NONE ? arm : face;
        if (storage(level, pos, side) || controller(level, pos, side)) return side;
        Direction only = null;
        for (Direction direction : DIRECTIONS) {
            if (!storage(level, pos, direction)) continue;
            if (only != null) return side;
            only = direction;
        }
        return only == null ? side : only;
    }

    /** Moves the clicked side to the next mode its neighbor supports, and says what happened. The caller checks access. */
    public Component cycle(ServerLevel level, BlockPos pos, BlockState state, Vec3 hit, Direction face) {
        Direction side = clicked(level, pos, state, hit, face);
        BlockPos neighbor = pos.relative(side);
        Component name = Component.translatable("screen.transpo.transfer_bus.side." + side.getSerializedName());
        if (controller(level, pos, side)) return Component.translatable("message.transpo.wrench.controller", name);
        if (!storage(level, pos, side)) return Component.translatable("message.transpo.wrench.nothing", name);
        BusSystem system = BusSystem.get(level.getServer());
        FaceMode mode = system.mode(level, pos, side);
        do mode = switch (mode) {
            case IGNORE -> FaceMode.PULL;
            case PULL -> FaceMode.PUSH;
            case PUSH -> FaceMode.IGNORE;
        }; while (mode != FaceMode.IGNORE && !system.allows(level, pos, side, kind, mode));
        system.choose(level, pos, side, mode);
        level.playSound(null, pos, SoundEvents.SPYGLASS_USE, SoundSource.BLOCKS, 1, 1.4F);
        ChatFormatting color = mode == FaceMode.PULL ? ChatFormatting.BLUE : mode == FaceMode.PUSH ? ChatFormatting.GOLD : ChatFormatting.GRAY;
        return Component.translatable("message.transpo.wrench.side", name, level.getBlockState(neighbor).getBlock().getName(), Component.translatable("screen.transpo.transfer_bus.mode." + mode.name().toLowerCase(Locale.ROOT)).withStyle(color));
    }

    /** Gives a bus a block entity if there is a block of another mod beside it, because on Forge pipes only connect to those. */
    public static void meet(ServerLevel level, BlockPos pos, BlockState state) {
        if (!(state.getBlock() instanceof TransferBusBlock) || level.getBlockEntity(pos) != null) return;
        for (Direction direction : DIRECTIONS) {
            BlockState neighbor = level.getBlockState(pos.relative(direction));
            if (!neighbor.hasBlockEntity() || neighbor.getBlock() instanceof TransferBusBlock || neighbor.getBlock() instanceof NetworkPort) continue;
            TransferBusBlockEntity.at(level, pos);
            announce(level, pos);
            return;
        }
    }

    /** Lets the blocks beside a bus look at it again. */
    public static void announce(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        level.updateNeighborsAt(pos, state.getBlock());
        state.updateNeighbourShapes(level, pos, Block.UPDATE_ALL);
    }

    /** Re-reads one side after its mode changed in the bus graph, so the flare follows the bus screen. */
    public static void refresh(ServerLevel level, BlockPos pos, Direction direction) {
        if (!level.isLoaded(pos)) return;
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof TransferBusBlock bus)) return;
        BlockPos neighborPos = pos.relative(direction);
        BlockState neighbor = level.getBlockState(neighborPos);
        BlockState updated = state.setValue(side(direction), bus.link(level, neighborPos, neighbor, direction));
        if (updated != state) level.setBlock(pos, updated, Block.UPDATE_CLIENTS);
        else if (updated.getValue(side(direction)) == BusLink.END) bus.showEnd(level, pos, neighbor, direction);
    }

    @Override
    @SuppressWarnings("deprecation")
    public @NotNull BlockState rotate(BlockState state, Rotation rotation) {
        BlockState rotated = state;
        for (Direction direction : Direction.Plane.HORIZONTAL) rotated = rotated.setValue(side(rotation.rotate(direction)), state.getValue(side(direction)));
        return rotated;
    }

    @Override
    @SuppressWarnings("deprecation")
    public @NotNull BlockState mirror(BlockState state, Mirror mirror) {
        BlockState mirrored = state;
        for (Direction direction : Direction.Plane.HORIZONTAL) mirrored = mirrored.setValue(side(mirror.mirror(direction)), state.getValue(side(direction)));
        return mirrored;
    }

    public static TransferBusBlock of(TransferKind<?> kind, BusTier tier) {
        return BLOCKS.get(kind)[tier.ordinal()];
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        // Plain pipes need none. The engine adds one itself if such a bus ever holds cargo.
        for (Direction direction : DIRECTIONS) if (state.getValue(side(direction)) == BusLink.END) return new TransferBusBlockEntity(pos, state);
        return null;
    }

    public TransferKind<?> kind() {
        return kind;
    }

    @Override
    public BusTier tier() {
        return tier;
    }

    @Override
    public String family() {
        return "bus";
    }

    @Override
    public boolean convertsTo(Block other) {
        return other instanceof TransferBusBlock bus && bus.kind == kind && bus.tier != tier;
    }

    /** A bucket that would fill this block with water, or take it out. */
    private static boolean isWaterBucket(BlockState state, ItemStack stack) {
        return stack.is(state.getValue(WATERLOGGED) ? Items.BUCKET : Items.WATER_BUCKET);
    }

    @Override
    @SuppressWarnings("deprecation")
    public @NotNull InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (player.getItemInHand(hand).getItem() instanceof BlockItem item && item.getBlock() instanceof TransferBusBlock) return InteractionResult.PASS;
        if (player.getItemInHand(hand).is(TranspoRegistries.WRENCH)) return InteractionResult.PASS;
        if (isWaterBucket(state, player.getItemInHand(hand))) return InteractionResult.PASS;
        // Nothing to configure without an inventory or controller beside it. Both sides run this, so the client never opens it either.
        if (!hasEndpoint(level, pos)) return InteractionResult.PASS;
        if (level instanceof ServerLevel serverLevel) {
            BusSystem system = BusSystem.get(serverLevel.getServer());
            system.verify(serverLevel, pos);
            if (!system.canUse(serverLevel, pos, player)) {
                BusSystem.deny(player);
                return InteractionResult.CONSUME;
            }
            Menus.open(player, new MenuFactory(serverLevel, pos, getName()));
        }
        return Vanilla.success(level.isClientSide());
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean moved) {
        super.onPlace(state, level, pos, oldState, moved);
        if (!(level instanceof ServerLevel serverLevel)) return;
        if (!oldState.is(this)) BusSystem.get(serverLevel.getServer()).place(serverLevel, pos, this);
        showEnds(serverLevel, pos, state);
        meet(serverLevel, pos, state);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (placer instanceof Player player && level instanceof ServerLevel serverLevel) {
            // Forge and NeoForge call onPlace only after this when a player places it.
            BusSystem.get(serverLevel.getServer()).place(serverLevel, pos, this);
            BusSystem.get(serverLevel.getServer()).claim(serverLevel, pos, player);
            PumpBlock.connect(serverLevel, pos, player);
            if (kind == EnergyTransferKind.INSTANCE) connectEnergy(serverLevel, pos);
        }
    }

    /** Sets the sides that can only go one way. Blocks that both give and take energy stay off until the player decides. */
    private void connectEnergy(ServerLevel level, BlockPos pos) {
        BusSystem system = BusSystem.get(level.getServer());
        for (Direction direction : DIRECTIONS) {
            BlockPos neighbor = pos.relative(direction);
            if (!level.getBlockState(neighbor).hasBlockEntity() || system.mode(level, pos, direction) != FaceMode.IGNORE) continue;
            boolean gives = kind.supports(level, neighbor, direction.getOpposite(), FaceMode.PULL);
            boolean takes = kind.supports(level, neighbor, direction.getOpposite(), FaceMode.PUSH);
            if (gives != takes) system.setMode(level, pos, direction, gives ? FaceMode.PULL : FaceMode.PUSH);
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
        if (!(level instanceof ServerLevel serverLevel)) return;
        BusSystem.get(serverLevel.getServer()).place(serverLevel, pos, this);
        meet(serverLevel, pos, state);
        BusSystem.recheckBus(serverLevel, pos, kind.type());
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable BlockGetter level, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, level, tooltip, flag);
        boolean unlimited = kind.amount(tier) >= TransferKind.UNLIMITED;
        tooltip.add(line("throughput." + (unlimited ? "unlimited" : kind.type().id()), unlimited ? Component.translatable(TOOLTIP + "unlimited") : Component.literal(NUMBER.format(kind.perSecond(tier)))));
        if (kind.instant()) return;
        int hold = kind.hold(tier);
        tooltip.add(hold == 0 ? line("hold.none", Component.translatable(TOOLTIP + "none")) : line("hold", Component.literal(NUMBER.format(hold / 20.0))));
    }

    private Component line(String key, MutableComponent value) {
        return Component.translatable(TOOLTIP + key, value.withStyle(tier.color())).withStyle(ChatFormatting.GRAY);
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
            return new TransferBusMenu(syncId, level, pos);
        }
    }
}
