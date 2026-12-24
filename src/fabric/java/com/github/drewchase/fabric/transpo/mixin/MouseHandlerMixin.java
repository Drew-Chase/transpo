package com.github.drewchase.fabric.transpo.mixin;

import com.github.drewchase.fabric.transpo.platform.ClientEvents;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
public class MouseHandlerMixin {
    @Inject(method = "onScroll", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Inventory;swapPaint(D)V"), cancellable = true)
    private void transpo$scrollHologram(long window, double horizontal, double vertical, CallbackInfo callback) {
        if (ClientEvents.scrolled(vertical)) callback.cancel();
    }
}
