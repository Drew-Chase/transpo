package com.github.drewchase.fabric.transpo.platform;

import com.github.drewchase.fabric.transpo.client.ui.Canvas;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
//? if <26.1
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
//? if <1.21.9
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionResult;

import java.util.function.Consumer;
import java.util.function.DoublePredicate;

/** The events of the loader that the mod listens to on a client. */
@ClientOnly
public final class ClientEvents {
    private static DoublePredicate scroll = amount -> false;

    private ClientEvents() {
    }

    /** At the end of the tick, also without a world. */
    public static void tick(Consumer<Minecraft> listener) {
        ClientTickEvents.END_CLIENT_TICK.register(listener::accept);
    }

    public static void hud(Consumer<Canvas> listener) {
        //? if >=26.1 {
        /*net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.addLast(com.github.drewchase.fabric.transpo.Transpo.id("hud"), /^? if >=26.4 {^//^graphics^//^?} else {^/(graphics, time)/^?}^/ -> listener.accept(new Canvas(graphics)));
        *///?} else {
        HudRenderCallback.EVENT.register((graphics, partialTick) -> listener.accept(new Canvas(/*? if >=1.20 {*/graphics/*?} else {*//*new com.github.drewchase.fabric.transpo.compat.GuiGraphics(graphics)*//*?}*/)));
        //?}
    }

    /** After water and other translucent blocks. */
    public static void afterTranslucent(WorldRenderListener listener) {
        //? if >=1.21.9 {
        /*com.github.drewchase.fabric.transpo.client.render.WorldDrawing.add(listener);
        *///?} else {
        WorldRenderEvents.AFTER_TRANSLUCENT.register(context -> listener.render(context.matrixStack().last().pose(), context.camera().getPosition(), context./*? if >=1.21 {*//*tickCounter().getGameTimeDeltaPartialTick(true)*//*?} else {*/tickDelta()/*?}*/));
        //?}
    }

    /** A click on a block. Anything but {@link InteractionResult#PASS} stops it, and the server does not hear of it. */
    public static void useBlock(BlockUseListener listener) {
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            InteractionResult result = level.isClientSide() ? listener.use(player, level, hand, hit) : InteractionResult.PASS;
            // Fabric would tell the server about a success.
            return result == InteractionResult.PASS ? result : InteractionResult.FAIL;
        });
    }

    /** The scroll wheel, before it changes the selected slot. Return true to keep the slot. */
    public static void scroll(DoublePredicate listener) {
        scroll = listener;
    }

    public static boolean scrolled(double amount) {
        return scroll.test(amount);
    }
}
