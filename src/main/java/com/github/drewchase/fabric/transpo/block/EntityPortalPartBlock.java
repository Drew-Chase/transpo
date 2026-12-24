package com.github.drewchase.fabric.transpo.block;

import com.github.drewchase.fabric.transpo.compat.ModBlock;
import com.github.drewchase.fabric.transpo.persistence.PortalIndex;
import com.github.drewchase.fabric.transpo.portal.PortalSystem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.NotNull;

/** A block of a portal's frame. Used on its own for the plain ones. */
public class EntityPortalPartBlock extends ModBlock {
    public EntityPortalPartBlock(Properties properties) {
        super(properties);
        BlockState state = stateDefinition.any();
        for (Direction direction : Direction.values()) state = state.setValue(side(direction), false);
        registerDefaultState(state);
    }

    /** Whether the finished frame goes on to that side. Visual only, and set by {@link PortalSystem}. */
    public static BooleanProperty side(Direction direction) {
        return PipeBlock.PROPERTY_BY_DIRECTION.get(direction);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        for (Direction direction : Direction.values()) builder.add(side(direction));
    }

    @Override
    public boolean isRandomlyTicking(BlockState state) {
        return state != defaultBlockState();
    }

    /** Resets what still looks joined because its portal broke while this chunk was not loaded. */
    @Override
    @SuppressWarnings("deprecation")
    public void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (PortalIndex.get(level.getServer()).at(level.dimension(), pos) == null) level.setBlock(pos, defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
    }

    /** Blocks used to build a portal, or to power it, are placed against the frame instead of opening its screen. */
    @Override
    @SuppressWarnings("deprecation")
    public @NotNull InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (player.getItemInHand(hand).getItem() instanceof BlockItem item && (item.getBlock() instanceof EntityPortalPartBlock || item.getBlock() instanceof NetworkPort || item.getBlock() instanceof TransferBusBlock)) return InteractionResult.PASS;
        return level instanceof ServerLevel server ? PortalSystem.get(server.getServer()).use(server, pos, player) : InteractionResult.SUCCESS;
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean moved) {
        super.onPlace(state, level, pos, oldState, moved);
        if (!oldState.is(this) && level instanceof ServerLevel server) PortalSystem.partPlaced(server, pos);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!newState.is(this) && level instanceof ServerLevel server) PortalSystem.partRemoved(server, pos);
        super.onRemove(state, level, pos, newState, moved);
    }
}
