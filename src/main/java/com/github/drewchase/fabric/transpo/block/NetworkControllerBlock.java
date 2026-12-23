package com.github.drewchase.fabric.transpo.block;

import com.github.drewchase.fabric.transpo.block.entity.NetworkControllerBlockEntity;
import com.github.drewchase.fabric.transpo.menu.NetworkControllerMenu;
import com.github.drewchase.fabric.transpo.persistence.ControllerIndex;
import com.github.drewchase.fabric.transpo.persistence.TranspoNetworks;
import com.github.drewchase.fabric.transpo.transfer.ControllerLink;
import com.github.drewchase.fabric.transpo.transfer.ControllerMode;
import com.github.drewchase.fabric.transpo.transfer.Network;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerFactory;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import com.github.drewchase.fabric.transpo.transfer.TransferType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class NetworkControllerBlock extends Block implements EntityBlock {

    public static final EnumProperty<ControllerMode> MODE = EnumProperty.create("mode", ControllerMode.class);
    private static final VoxelShape SHAPE = Shapes.block();

    private final TransferType type;

    public NetworkControllerBlock(Properties properties, TransferType type) {
        super(properties);
        this.type = type;
        registerDefaultState(this.getStateDefinition().any().setValue(MODE, ControllerMode.INPUT));
    }

    public TransferType type() {
        return type;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new NetworkControllerBlockEntity(pos, state);
    }

    @Override
    @SuppressWarnings("deprecation")
    public @NotNull VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    @SuppressWarnings("deprecation")
    public @NotNull InteractionResult use(BlockState blockState, Level level, BlockPos blockPos, Player player, InteractionHand interactionHand, BlockHitResult blockHitResult) {
        if (!level.isClientSide && player instanceof ServerPlayer serverPlayer) {
            serverPlayer.openMenu(new ExtendedScreenHandlerFactory() {
                @Override
                public void writeScreenOpeningData(ServerPlayer player, FriendlyByteBuf buffer) {
                    NetworkControllerMenu.write(buffer, type, 0);
                }

                @Override
                public @NotNull Component getDisplayName() {
                    return Component.translatable("screen.transpo." + type.id() + "_network_controller");
                }

                @Override
                public AbstractContainerMenu createMenu(int syncId, Inventory inventory, Player player) {
                    return new NetworkControllerMenu(syncId, ContainerLevelAccess.create(level, blockPos), type, 0);
                }
            });
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        CompoundTag tag = BlockItem.getBlockEntityData(stack);
        if (tag == null || !tag.hasUUID("NetworkId") || !(level instanceof ServerLevel serverLevel) || !(placer instanceof Player player)) return;
        Network network = TranspoNetworks.get(serverLevel.getServer()).network(tag.getUUID("NetworkId"));
        if (network != null && network.getType() == type && network.canLink(player)) link(serverLevel, pos, network, player);
    }

    public static boolean link(ServerLevel level, BlockPos pos, Network network, Player player) {
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof NetworkControllerBlock block) || block.type != network.getType() || !(level.getBlockEntity(pos) instanceof NetworkControllerBlockEntity controller)) return false;
        ControllerIndex.get(level.getServer()).link(ControllerIndex.key(level, pos), new ControllerLink(network.getId(), player.getUUID(), state.getValue(MODE), controller.getOrder()));
        return true;
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean moved) {
        super.onPlace(state, level, pos, oldState, moved);
        if (oldState.is(this) && level instanceof ServerLevel serverLevel) {
            ControllerIndex.get(serverLevel.getServer()).setMode(ControllerIndex.key(serverLevel, pos), state.getValue(MODE));
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (level.getBlockEntity(pos) instanceof NetworkControllerBlockEntity controller) controller.syncDisplay();
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!newState.is(this) && level.getBlockEntity(pos) instanceof NetworkControllerBlockEntity controller) {
            controller.unlinkRemoved();
        }
        super.onRemove(state, level, pos, newState, moved);
    }


    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(MODE);
    }

}
