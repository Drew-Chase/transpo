package com.github.drewchase.fabric.transpo.block;

import com.github.drewchase.fabric.transpo.compat.Dyes;
import com.github.drewchase.fabric.transpo.compat.ModBlock;
import com.github.drewchase.fabric.transpo.persistence.PortalIndex;
import com.github.drewchase.fabric.transpo.portal.Portal;
import com.github.drewchase.fabric.transpo.portal.PortalSystem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
//? if >=1.20.2 {
/*import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.LevelReader;
import org.jetbrains.annotations.Nullable;
*///?}
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlockContainer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.NotNull;
import org.joml.Vector3f;

/** The surface inside a finished frame. It exists only while the frame does. */
public class EntityPortalBlock extends ModBlock implements LiquidBlockContainer {
    /** The axis entities cross. */
    public static final EnumProperty<Direction.Axis> AXIS = BlockStateProperties.AXIS;
    public static final EnumProperty<DyeColor> COLOR = EnumProperty.create("color", DyeColor.class);

    private static final VoxelShape X_SHAPE = box(6, 0, 0, 10, 16, 16);
    private static final VoxelShape Y_SHAPE = box(0, 6, 0, 16, 10, 16);
    private static final VoxelShape Z_SHAPE = box(0, 0, 6, 16, 16, 10);
    private static final int SOUND_CHANCE = 400;
    private static final int PARTICLE_CHANCE = 4;

    public EntityPortalBlock(Properties properties) {
        super(properties);
        registerDefaultState(getStateDefinition().any().setValue(AXIS, Direction.Axis.Z).setValue(COLOR, DyeColor.PURPLE));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(AXIS, COLOR);
    }

    /** The color of the surface and its particles. Dyes are too dark for something that glows. */
    public static int tint(BlockState state) {
        int dye = Dyes.color(state.getValue(COLOR));
        int color = 0;
        for (int shift = 16; shift >= 0; shift -= 8) color = color << 8 | Math.round((0.18F + 0.82F * (dye >> shift & 0xFF) / 255F) * 255);
        return color;
    }

    @Override
    @SuppressWarnings("deprecation")
    public @NotNull VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return switch (state.getValue(AXIS)) {
            case X -> X_SHAPE;
            case Y -> Y_SHAPE;
            case Z -> Z_SHAPE;
        };
    }

    @Override
    @SuppressWarnings("deprecation")
    public void entityInside(BlockState state, Level level, BlockPos pos, Entity entity) {
        if (!(level instanceof ServerLevel server)) return;
        Portal portal = PortalIndex.get(server.getServer()).at(server.dimension(), pos);
        if (portal != null) PortalSystem.get(server.getServer()).travel().enter(portal, entity);
    }

    /** Cleans up what is left of a portal that broke while this chunk was not loaded. */
    @Override
    @SuppressWarnings("deprecation")
    public void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (PortalIndex.get(level.getServer()).at(level.dimension(), pos) == null) level.removeBlock(pos, false);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!newState.is(this) && level instanceof ServerLevel server) PortalSystem.partRemoved(server, pos);
        super.onRemove(state, level, pos, newState, moved);
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (random.nextInt(SOUND_CHANCE) == 0) level.playLocalSound(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, SoundEvents.PORTAL_AMBIENT, SoundSource.BLOCKS, 0.3F, random.nextFloat() * 0.4F + 1, false);
        if (random.nextInt(PARTICLE_CHANCE) != 0) return;
        int tint = tint(state);
        //? if >=1.21.2 {
        /*int color = tint;
        *///?} else
        Vector3f color = new Vector3f((tint >> 16 & 0xFF) / 255F, (tint >> 8 & 0xFF) / 255F, (tint & 0xFF) / 255F);
        level.addParticle(new DustParticleOptions(color, 0.7F), pos.getX() + random.nextDouble(), pos.getY() + random.nextDouble(), pos.getZ() + random.nextDouble(), 0, 0, 0);
    }

    @Override
    //? if >=1.20.3 {
    /*public @NotNull ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state/^? if >=1.21.4 {^//^, boolean data^//^?}^/) {
    *///?} else
    public @NotNull ItemStack getCloneItemStack(BlockGetter level, BlockPos pos, BlockState state) {
        return ItemStack.EMPTY;
    }

    @Override
    @SuppressWarnings("deprecation")
    public boolean canBeReplaced(BlockState state, Fluid fluid) {
        return false;
    }

    /** Refusing liquids as a container is what keeps them from flowing through. */
    @Override
    //? if >=1.20.2 {
    /*public boolean canPlaceLiquid(@Nullable /^? if >=1.21.5 {^//^net.minecraft.world.entity.LivingEntity^//^?} else {^/Player/^?}^/ player, BlockGetter level, BlockPos pos, BlockState state, /^? if >=26.4 {^//^FluidState^//^?} else {^/Fluid/^?}^/ fluid) {
    *///?} else
    public boolean canPlaceLiquid(BlockGetter level, BlockPos pos, BlockState state, Fluid fluid) {
        return false;
    }

    @Override
    public boolean placeLiquid(LevelAccessor level, BlockPos pos, BlockState state, FluidState fluid) {
        return false;
    }
}
