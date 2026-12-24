package com.github.drewchase.fabric.transpo.mixin;

import com.github.drewchase.fabric.transpo.platform.ClientEvents;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
public class MouseHandlerMixin {
    //? if >=1.21.2 {
    /*@Inject(method = "onScroll", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/ScrollWheelHandler;getNextScrollWheelSelection(DII)I"), cancellable = true)
    *///?} else
    @Inject(method = "onScroll", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Inventory;swapPaint(D)V"), cancellable = true)
    private void transpo$scrollHologram(long window, double horizontal, double vertical, CallbackInfo callback) {
        if (ClientEvents.scrolled(vertical)) callback.cancel();
    }
}
