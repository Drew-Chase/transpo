package com.github.drewchase.fabric.transpo.test;
import com.github.drewchase.fabric.transpo.*;
import com.github.drewchase.fabric.transpo.persistence.*;
import com.github.drewchase.fabric.transpo.transfer.*;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.*;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
public class TestClient implements ClientModInitializer {
    int t = -1; boolean made;
    static void cmd(Minecraft c, String... all) { var srv = c.getSingleplayerServer(); for (String s : all) srv.execute(() -> srv.getCommands().performPrefixedCommand(srv.createCommandSourceStack(), s)); }
    static void shot(Minecraft c, String n) { Screenshot.grab(c.gameDirectory, n + ".png", c.getMainRenderTarget(), m -> {}); }
    static void use(Minecraft c) { if (c.hitResult instanceof net.minecraft.world.phys.BlockHitResult h) c.gameMode.useItemOn(c.player, InteractionHand.MAIN_HAND, h); }
    static void scale(Minecraft c, int s) { c.options.guiScale().set(s); c.resizeDisplay(); }
    static void net(Minecraft c, String n, Item i, DyeColor d) { var srv = c.getSingleplayerServer(); srv.execute(() -> TranspoNetworks.get(srv).add(Network.create(srv.getPlayerList().getPlayers().get(0), TransferType.ENERGY, n, i, d, true))); }
    public void onInitializeClient() {
        ClientTickEvents.END_CLIENT_TICK.register(c -> {
            if (!made && c.getOverlay() == null && c.screen instanceof TitleScreen) { made = true;
                c.createWorldOpenFlows().createFreshLevel("shot" + System.currentTimeMillis(), new LevelSettings("shot", GameType.CREATIVE, false, Difficulty.PEACEFUL, true, new GameRules(), WorldDataConfiguration.DEFAULT), new WorldOptions(1, false, false), r -> r.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions());
                return; }
            if (c.player == null || c.level == null) return;
            t++;
            if (t == 20) { cmd(c, "gamerule sendCommandFeedback false", "gamerule logAdminCommands false", "time set noon", "gamerule doDaylightCycle false", "gamerule doMobSpawning false"); c.player.getAbilities().flying = true; c.player.onUpdateAbilities(); }
            ClientSteps.step(c, t);
        });
    }
}
