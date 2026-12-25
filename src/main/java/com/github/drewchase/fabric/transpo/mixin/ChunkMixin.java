package com.github.drewchase.fabric.transpo.mixin;
//? if >=1.21.5 {

/*import com.github.drewchase.fabric.transpo.compat.ModBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.Clearable;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/^*
 * Tells our blocks that they were replaced, while their block entity still exists. Since 1.21.5 Minecraft says nothing if
 * a block is replaced without updating its neighbors, and tells the others only after the block entity is gone.
 ^/
@Mixin(LevelChunk.class)
public class ChunkMixin {
    @Shadow
    @Final
    Level level;

    @ModifyVariable(method = "setBlockState", at = @At("STORE"), ordinal = 1)
    private BlockState transpo$replaced(BlockState old, BlockPos pos, BlockState state, int flags) {
        if (old == state || !(old.getBlock() instanceof ModBlock block) || level.isClientSide()) return old;
        // Commands that replace or move blocks used to empty them, and now they say so with this flag. Neighbors that only change their look get it as well.
        if (!state.is(old.getBlock()) && (flags & Block.UPDATE_SKIP_BLOCK_ENTITY_SIDEEFFECTS) != 0 && level.getBlockEntity(pos) instanceof Clearable contents) contents.clearContent();
        block.onRemove(old, level, pos, state, (flags & Block.UPDATE_MOVE_BY_PISTON) != 0);
        return old;
    }
}
*///?}
