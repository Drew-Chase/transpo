package com.github.drewchase.fabric.transpo.block;

import com.github.drewchase.fabric.transpo.block.entity.ItemNetworkControllerBlockEntity;
import com.github.drewchase.fabric.transpo.menu.ItemNetworkControllerMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.NotNull;

public class ItemNetworkController extends Block implements EntityBlock {

    /**
     * Matches the block model: plinth and step, four corner posts, and the cap with its item port.
     * The open core (where the block entity renderer draws the item) is left out.
     */
    private static final VoxelShape SHAPE = Shapes.or(
            Block.box(0, 0, 0, 16, 2, 16),
            Block.box(1, 2, 1, 15, 3, 15),
            Block.box(1, 3, 1, 3, 13, 3),
            Block.box(13, 3, 1, 15, 13, 3),
            Block.box(1, 3, 13, 3, 13, 15),
            Block.box(13, 3, 13, 15, 13, 15),
            Block.box(0, 13, 0, 16, 15, 16),
            Block.box(4, 15, 4, 12, 16, 12));

    public ItemNetworkController(Properties properties) {
        super(properties);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ItemNetworkControllerBlockEntity(pos, state);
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
            serverPlayer.openMenu(new SimpleMenuProvider((syncId, inventory, p) -> new ItemNetworkControllerMenu(syncId), Component.translatable("screen.transpo.item_network_controller")));
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
