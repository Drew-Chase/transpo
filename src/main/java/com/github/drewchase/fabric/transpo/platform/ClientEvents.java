package com.github.drewchase.fabric.transpo.platform;

import com.github.drewchase.fabric.transpo.client.ui.Canvas;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.function.Consumer;

/** The events of the loader that the mod listens to on a client. */
@ClientOnly
public final class ClientEvents {
    private ClientEvents() {
    }

    @FunctionalInterface
    public interface WorldRender {
        /** Draws with positions relative to the camera. */
        void render(Matrix4f pose, Vec3 camera, float partialTick);
    }

    /** At the end of the tick, also without a world. */
    public static void tick(Consumer<Minecraft> listener) {
        ClientTickEvents.END_CLIENT_TICK.register(listener::accept);
    }

    public static void hud(Consumer<Canvas> listener) {
        HudRenderCallback.EVENT.register((graphics, partialTick) -> listener.accept(new Canvas(graphics)));
    }

    /** After water and other translucent blocks. */
    public static void afterTranslucent(WorldRender listener) {
        WorldRenderEvents.AFTER_TRANSLUCENT.register(context -> listener.render(context.matrixStack().last().pose(), context.camera().getPosition(), context.tickDelta()));
    }
}
