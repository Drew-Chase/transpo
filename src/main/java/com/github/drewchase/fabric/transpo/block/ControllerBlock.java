package com.github.drewchase.fabric.transpo.block;

import com.github.drewchase.fabric.transpo.compat.Vanilla;
import com.github.drewchase.fabric.transpo.compat.StackData;
import com.github.drewchase.fabric.transpo.compat.ModBlock;
import com.github.drewchase.fabric.transpo.block.entity.NetworkControllerBlockEntity;
import com.github.drewchase.fabric.transpo.bus.BusSystem;
import com.github.drewchase.fabric.transpo.bus.Carrier;
import com.github.drewchase.fabric.transpo.menu.NetworkMenuFactory;
import com.github.drewchase.fabric.transpo.persistence.ControllerIndex.Port;
import com.github.drewchase.fabric.transpo.persistence.ControllerIndex;
import com.github.drewchase.fabric.transpo.persistence.NodeIndex;
import com.github.drewchase.fabric.transpo.persistence.TranspoNetworks;
import com.github.drewchase.fabric.transpo.platform.Menus;
import com.github.drewchase.fabric.transpo.portal.PortalSystem;
import com.github.drewchase.fabric.transpo.registry.TranspoRegistries;
import com.github.drewchase.fabric.transpo.transfer.ControllerLink;
import com.github.drewchase.fabric.transpo.transfer.Network;
import com.github.drewchase.fabric.transpo.transfer.TransferType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** What every network controller shares. {@link ControllerIndex} owns the links; the block state holds the modes. */
public abstract class ControllerBlock extends ModBlock implements EntityBlock, NetworkPort {
    private final List<TransferType> types;

    protected ControllerBlock(Properties properties, List<TransferType> types) {
        super(properties);
        this.types = types;
    }

    @Override
    public List<TransferType> types() {
        return types;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new NetworkControllerBlockEntity(pos, state);
    }

    @Override
    @SuppressWarnings("deprecation")
    public @NotNull InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        // Next to something that could be a pipe of another mod, the wrench connects that.
        if (player.mayBuild() && player.getItemInHand(hand).is(TranspoRegistries.WRENCH) && BusSystem.isForeign(level.getBlockState(pos.relative(hit.getDirection())))) return InteractionResult.PASS;
        if (!level.isClientSide()) open(level, pos, player);
        return Vanilla.success(level.isClientSide());
    }

    public void open(Level level, BlockPos pos, Player player) {
        if (level.getBlockEntity(pos) instanceof NetworkControllerBlockEntity controller) Menus.open(player, NetworkMenuFactory.block(controller, types, 0, getName()));
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level instanceof ServerLevel serverLevel) NodeIndex.place(serverLevel, pos, stack);
        CompoundTag tag = StackData.block(stack);
        if (tag == null || !(level instanceof ServerLevel serverLevel) || !(placer instanceof Player player)) return;
        for (TransferType type : types) {
            CompoundTag channel = NetworkControllerBlockEntity.channel(tag, types, type);
            Network network = channel.hasUUID("NetworkId") ? TranspoNetworks.get(serverLevel.getServer()).network(channel.getUUID("NetworkId")) : null;
            if (network != null && network.canLink(player)) link(serverLevel, pos, network, player);
        }
    }

    public static boolean link(ServerLevel level, BlockPos pos, Network network, Player player) {
        BlockState state = level.getBlockState(pos);
        TransferType type = network.getType();
        if (!(state.getBlock() instanceof ControllerBlock block) || !block.types.contains(type) || !(level.getBlockEntity(pos) instanceof NetworkControllerBlockEntity controller)) return false;
        ControllerIndex.get(level.getServer()).link(Port.of(level, pos, type), new ControllerLink(network.getId(), player.getUUID(), block.mode(state, type), controller.getOrder(type)));
        return true;
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean moved) {
        super.onPlace(state, level, pos, oldState, moved);
        if (!(level instanceof ServerLevel serverLevel)) return;
        if (!oldState.is(this)) {
            // It may complete the frame of a portal.
            PortalSystem.partPlaced(serverLevel, pos);
            return;
        }
        ControllerIndex index = ControllerIndex.get(serverLevel.getServer());
        for (TransferType type : types) index.setMode(Port.of(serverLevel, pos, type), mode(state, type));
    }

    @Override
    @SuppressWarnings("deprecation")
    public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (level.getBlockEntity(pos) instanceof NetworkControllerBlockEntity controller) controller.syncDisplay();
    }

    @Override
    @SuppressWarnings("deprecation")
    public void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos neighbor, boolean moved) {
        super.neighborChanged(state, level, pos, block, neighbor, moved);
        if (!(level instanceof ServerLevel serverLevel)) return;
        for (TransferType type : types) for (Direction direction : Direction.values()) BusSystem.recheck(serverLevel, pos, direction, type);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!newState.is(this) && level.getBlockEntity(pos) instanceof NetworkControllerBlockEntity controller) {
            if (level instanceof ServerLevel serverLevel) for (Carrier carrier : controller.carriers()) BusSystem.drop(serverLevel, carrier);
            controller.unlinkRemoved();
        }
        if (!newState.is(this) && level instanceof ServerLevel serverLevel) PortalSystem.partRemoved(serverLevel, pos);
        super.onRemove(state, level, pos, newState, moved);
    }
}
