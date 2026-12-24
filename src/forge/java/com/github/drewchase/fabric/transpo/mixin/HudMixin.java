package com.github.drewchase.fabric.transpo.mixin;
//? if forge && >=1.20.5 {

/*import com.github.drewchase.fabric.transpo.client.ui.Canvas;
import com.github.drewchase.fabric.transpo.platform.ClientEvents;
//? if >=1.21 && <26.4
/^import net.minecraft.client.DeltaTracker;^/
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/^* Forge 1.21 has no event for drawing on top of the game, and the one of its neighbors differs. ^/
@Mixin(/^? if >=26.2 {^//^net.minecraft.client.gui.Hud.class^//^?} else {^/Gui.class/^?}^/)
public class HudMixin {
    /^* At every return, because Forge draws the layers itself and leaves early in some versions. ^/
    @Inject(method = /^? if >=26.1 {^//^"extractRenderState"^//^?} else {^/"render"/^?}^/, at = @At("RETURN"))
    private void transpo$drawHud(GuiGraphics graphics, /^? if >=1.21 && <26.4 {^//^DeltaTracker time, ^//^?} elif <1.21 {^/float time, /^?}^/CallbackInfo info) {
        ClientEvents.HUD.forEach(listener -> listener.accept(new Canvas(graphics)));
    }
}
*///?}
