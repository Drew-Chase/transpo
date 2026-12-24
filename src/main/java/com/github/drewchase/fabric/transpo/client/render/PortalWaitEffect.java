package com.github.drewchase.fabric.transpo.client.render;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

/** The waves of a nether portal, while the player waits in an entity portal. The game fades them out by itself. */
@Environment(EnvType.CLIENT)
public final class PortalWaitEffect {
    private static int total;
    private static int elapsed;

    private PortalWaitEffect() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(PortalWaitEffect::tick);
    }

    /** Starts a wait of this many ticks, or ends it with zero. */
    public static void show(int ticks) {
        total = ticks;
        elapsed = 0;
    }

    private static void tick(Minecraft client) {
        LocalPlayer player = client.player;
        if (player == null) total = 0;
        if (total <= 0 || client.isPaused()) return;
        elapsed++;
        player.spinningEffectIntensity = Math.max(player.spinningEffectIntensity, Math.min(1, (float) elapsed / total));
    }
}
