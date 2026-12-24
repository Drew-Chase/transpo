package com.github.drewchase.fabric.transpo.mixin;
//? if >=1.21 && <1.21.2 {

/*import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.BooleanSupplier;

/^*
 * Minecraft 1.21 and 1.21.1 can hang while they stop with chunks that still load, which lines and portals make more likely.
 * The loop that unloads chunks puts a chunk that is not ready back into its own queue, and never lets the server do what
 * that chunk waits for. So this does one such task after each turn. 1.21.2 fixed it.
 *^/
@Mixin(ChunkMap.class)
abstract class ChunkUnloadMixin {
    @Shadow
    @Final
    ServerLevel level;

    // Another mod may have replaced this loop with its own.
    @Inject(method = "processUnloads", at = @At(value = "INVOKE", target = "Ljava/lang/Runnable;run()V", shift = At.Shift.AFTER, remap = false), require = 0)
    private void transpo$finishLoading(BooleanSupplier hasTime, CallbackInfo info) {
        if (!level.getServer().isRunning()) level.getChunkSource().pollTask();
    }
}
*///?}
