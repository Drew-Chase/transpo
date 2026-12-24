package com.github.drewchase.fabric.transpo.mixin;
//? if (forge && >=1.21.2) || (fabric && >=1.21.9) {

/*import com.github.drewchase.fabric.transpo.client.render.WorldDrawing;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/^* Forge has no event for drawing into the world in 1.21.3, 1.21.5 and 1.21.6, and a different one in the versions between. Fabric has none in 1.21.9. ^/
@Mixin(LevelRenderer.class)
public class LevelMixin {
    @Inject(method = /^? if >=26.2 {^//^"render"^//^?} else {^/"renderLevel"/^?}^/, at = @At("TAIL"))
    private void transpo$drawInWorld(CallbackInfo info) {
        WorldDrawing.draw();
    }
}
*///?}
