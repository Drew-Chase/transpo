package com.github.drewchase.fabric.transpo.client.render;

import com.github.drewchase.fabric.transpo.config.Settings;
import com.github.drewchase.fabric.transpo.platform.ClientEvents;
import com.github.drewchase.fabric.transpo.platform.ClientOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.player.LocalPlayer;

/** The waves of a nether portal: they grow while the player waits in an entity portal, and fade out after every trip. */
@ClientOnly
public final class PortalWaitEffect {
    private static final int FADE_TICKS = 30;

    private static int total;
    private static int elapsed;
    private static int fade;

    private PortalWaitEffect() {
    }

    public static void register() {
        ClientEvents.tick(PortalWaitEffect::tick);
    }

    /** Starts a wait of this many ticks, or ends it with zero. */
    public static void show(int ticks) {
        total = ticks;
        elapsed = 0;
    }

    /** Covers the jump to the other end, also if there was no wait. */
    public static void arrive() {
        total = 0;
        fade = FADE_TICKS;
    }

    private static void tick(Minecraft client) {
        LocalPlayer player = client.player;
        if (player == null) {
            total = 0;
            fade = 0;
        }
        if (player == null || client.isPaused()) return;
        float intensity = 0;
        if (fade > 0) {
            intensity = (float) fade / FADE_TICKS;
            // Another dimension hides the view until it is loaded.
            if (!(client.screen instanceof ReceivingLevelScreen)) fade--;
        }
        if (total > 0) intensity = Math.max(intensity, Math.min(1, (float) ++elapsed / total));
        intensity *= Settings.PORTAL_WAVES.get() / 100F;
        //? if >=1.21.5 {
        /*player.portalEffectIntensity = Math.max(player.portalEffectIntensity, intensity);
        *///?} elif >=1.20 {
        player.spinningEffectIntensity = Math.max(player.spinningEffectIntensity, intensity);
        //?} else
        /*player.portalTime = Math.max(player.portalTime, intensity);*/
    }
}
