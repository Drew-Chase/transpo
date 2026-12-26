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
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Adds storage to an energy network. It exposes no energy storage of its own, so cables and machines ignore it. Batteries
 * that touch are one large battery, see {@link BatteryIndex.Group}.
 */
public class NetworkBatteryBlock extends ModBlock implements EntityBlock, ConvertibleStorage {
    public static final TransferType TYPE = TransferType.ENERGY;
    private static final List<TransferType> TYPES = List.of(TYPE);
    /** Steps of the gauge for each block of height. */
    public static final int MAX_CHARGE = 8;
    public static final IntegerProperty CHARGE = IntegerProperty.create("charge", 0, MAX_CHARGE);

    private final BusTier tier;

    public NetworkBatteryBlock(Properties properties, BusTier tier) {
        super(properties);
        this.tier = tier;
        BlockState state = getStateDefinition().any().setValue(CHARGE, 0);
        for (Direction side : Direction.values()) state = state.setValue(side(side), false);
        registerDefaultState(state);
    }

    /** Whether the battery on that side belongs to it. Only the server knows, because that depends on their networks. */
    public static BooleanProperty side(Direction side) {
        return PipeBlock.PROPERTY_BY_DIRECTION.get(side);
    }

    @Override
    public BusTier tier() {
        return tier;
    }

    @Override
    public String family() {
        return "battery";
    }

    @Override
    public boolean convertsTo(Block other) {
        return other instanceof NetworkBatteryBlock battery && battery.tier != tier;
    }

    @Override
    public boolean canConvert(ServerLevel level, BlockPos pos, Player player) {
        UUID id = BatteryIndex.get(level.getServer()).network(ControllerIndex.key(level, pos));
        Network network = id == null ? null : TranspoNetworks.get(level.getServer()).network(id);
        return network == null || network.canLink(player);
    }

    @Override
    public List<BlockPos> joined(ServerLevel level, BlockPos pos) {
        if (!(level.getBlockEntity(pos) instanceof NetworkBatteryBlockEntity battery)) return List.of();
        return battery.group().members().stream().map(GlobalPos::pos).filter(member -> level.isLoaded(member) && level.getBlockState(member).is(this)).toList();
    }

    /** What is on a network is spread over all its batteries, so only their capacity together counts. */
    @Override
    public List<BlockPos> fitting(ServerLevel level, List<BlockPos> blocks, ConvertibleStorage target) {
        BatteryIndex index = BatteryIndex.get(level.getServer());
        long less = capacity() - BatteryIndex.capacity(target.tier());
        if (less <= 0) return blocks;
        UUID network = index.network(ControllerIndex.key(level, blocks.get(0)));
        if (network == null) return blocks.stream().filter(pos -> index.energy(ControllerIndex.key(level, pos)) <= BatteryIndex.capacity(target.tier())).toList();
        BatteryIndex.Pool pool = index.pool(network);
        return blocks.subList(0, (int) Math.max(0, Math.min(blocks.size(), (pool.getCapacity() - pool.getAmount()) / less)));
    }

    @Override
    public int replace(ServerLevel level, List<BlockPos> blocks, ConvertibleStorage target) {
        BatteryIndex index = BatteryIndex.get(level.getServer());
        List<BlockPos> replaced = new ArrayList<>();
        index.convert(() -> {
            for (BlockPos pos : blocks) {
                // Before the new block asks for its entry, or it would start a new one.
                index.setTier(ControllerIndex.key(level, pos), target.tier());
                if (level.setBlock(pos, target.block().defaultBlockState(), Block.UPDATE_ALL)) replaced.add(pos);
                else index.setTier(ControllerIndex.key(level, pos), tier);
            }
        });
        NodeIndex names = NodeIndex.get(level.getServer());
        Set<BatteryIndex.Group> shown = new HashSet<>();
        for (BlockPos pos : replaced) {
            if (!(level.getBlockEntity(pos) instanceof NetworkBatteryBlockEntity battery) || !shown.add(battery.group())) continue;
            names.unify(battery.group(), "");
            battery.refreshAll();
        }
        return replaced.size();
    }

    public long capacity() {
        return BatteryIndex.capacity(tier);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(CHARGE);
        for (Direction side : Direction.values()) builder.add(side(side));
    }

    /** Remembers which battery it is placed against, for {@link #setPlacedBy}. The side is right or corrected after that. */
    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction against = context.getClickedFace().getOpposite();
        boolean battery = !context.getLevel().isClientSide() && context.getLevel().getBlockState(context.getClickedPos().relative(against)).getBlock() instanceof NetworkBatteryBlock;
        return defaultBlockState().setValue(side(against), battery);
    }

    /** Only parts from what is gone. What joins, the block entity finds out. */
    @Override
    @SuppressWarnings("deprecation")
    public @NotNull BlockState updateShape(BlockState state, Direction direction, BlockState neighborState, LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        return neighborState.is(this) ? state : state.setValue(side(direction), false);
    }

    /**
     * Whether the inside between two joined batteries stays hidden. It shows where one of them has a neighbor around the
     * corner and the other one has not, because the walls lie a bit behind the frame.
     */
    @Override
    @SuppressWarnings("deprecation")
    public boolean skipRendering(BlockState state, BlockState neighbor, Direction direction) {
        if (!state.getValue(side(direction)) || !neighbor.is(this)) return false;
        for (Direction side : Direction.values()) {
            if (side.getAxis() != direction.getAxis() && state.getValue(side(side)) && !neighbor.getValue(side(side))) return false;
        }
        return true;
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
        if (!level.isClientSide() && level.getBlockEntity(pos) instanceof NetworkBatteryBlockEntity battery) Menus.open(player, NetworkMenuFactory.block(battery, TYPES, battery.group().capacity(), getName()));
        return Vanilla.success(level.isClientSide());
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean moved) {
        super.onPlace(state, level, pos, oldState, moved);
        if (oldState.is(this) || !(level instanceof ServerLevel server)) return;
        BatteryIndex index = BatteryIndex.get(server.getServer());
        if (!index.isConverting()) index.place(ControllerIndex.key(server, pos), tier);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level instanceof ServerLevel server) NodeIndex.place(server, pos, stack);
        if (!(level instanceof ServerLevel server) || !(level.getBlockEntity(pos) instanceof NetworkBatteryBlockEntity battery)) return;
        CompoundTag tag = StackData.block(stack);
        BatteryIndex index = BatteryIndex.get(server.getServer());
        NodeIndex names = NodeIndex.get(server.getServer());
        TranspoNetworks networks = TranspoNetworks.get(server.getServer());
        GlobalPos key = ControllerIndex.key(server, pos);
        // Forge and NeoForge call onPlace only after this when a player places it.
        index.place(key, tier);
        // It may already have a share of what the batteries beside it hold.
        if (tag != null) index.fill(key, index.energy(key) + tag.getLong("Energy"));
        if (placer instanceof Player player) {
            GlobalPos against = against(index, key, state);
            List<GlobalPos> neighbors = neighbors(index, key);
            Network own = tag != null && tag.hasUUID("NetworkId") ? networks.network(tag.getUUID("NetworkId")) : null;
            // Whoever places it on a battery wants it there. On the ground beside one, what the item remembers counts more.
            Network network = against == null ? null : open(index, networks, List.of(against), player);
            if (network == null && own != null && own.canLink(player)) network = own;
            if (network == null && against == null) network = open(index, networks, neighbors, player);
            if (network != null) index.link(key, network.getId(), player.getUUID());
            if (network != null && network == own) {
                for (GlobalPos neighbor : neighbors) {
                    if (index.tier(neighbor) == tier && index.network(neighbor) == null) index.link(index.group(neighbor).members(), network.getId(), player.getUUID());
                }
            }
        }
        // What was there before names the new one, not the other way round.
        String name = "";
        for (Direction side : Direction.values()) {
            if (name.isEmpty() && index.isJoined(key, side)) name = names.name(GlobalPos.of(key.dimension(), pos.relative(side)));
        }
        names.unify(battery.group(), name);
        battery.refreshAll();
    }

    /** The battery it was placed against, of any tier. */
    private static @Nullable GlobalPos against(BatteryIndex index, GlobalPos pos, BlockState state) {
        for (Direction side : Direction.values()) {
            GlobalPos neighbor = GlobalPos.of(pos.dimension(), pos.pos().relative(side));
            if (state.getValue(side(side)) && index.tier(neighbor) != null) return neighbor;
        }
        return null;
    }

    /** The batteries beside it, first those of this tier. */
    private List<GlobalPos> neighbors(BatteryIndex index, GlobalPos pos) {
        List<GlobalPos> found = new ArrayList<>();
        int same = 0;
        for (Direction side : Direction.values()) {
            GlobalPos neighbor = GlobalPos.of(pos.dimension(), pos.pos().relative(side));
            BusTier other = index.tier(neighbor);
            if (other != null) found.add(other == tier ? same++ : found.size(), neighbor);
        }
        return found;
    }

    /** The first network of these batteries that the player may use. */
    private static @Nullable Network open(BatteryIndex index, TranspoNetworks networks, List<GlobalPos> batteries, Player player) {
        for (GlobalPos battery : batteries) {
            Network network = index.network(battery) == null ? null : networks.network(index.network(battery));
            if (network != null && network.canLink(player)) return network;
        }
        return null;
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        boolean converting = level instanceof ServerLevel server && BatteryIndex.get(server.getServer()).isConverting();
        if (!newState.is(this) && !converting && level.getBlockEntity(pos) instanceof NetworkBatteryBlockEntity battery) battery.remove();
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
        tooltip.add(Component.translatable("block.transpo.network_battery.tooltip.link").withStyle(ChatFormatting.DARK_GRAY));
    }
}
