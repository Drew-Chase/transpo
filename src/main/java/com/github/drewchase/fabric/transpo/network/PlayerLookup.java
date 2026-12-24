package com.github.drewchase.fabric.transpo.network;

import com.mojang.authlib.GameProfile;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.GameProfileCache;
import org.jetbrains.annotations.Nullable;

import java.util.function.Consumer;
import java.util.regex.Pattern;

final class PlayerLookup {
    private static final Pattern NAME = Pattern.compile("[!-~]{1,16}");

    private PlayerLookup() {
    }

    static void find(MinecraftServer server, String name, Consumer<@Nullable GameProfile> result) {
        ServerPlayer online = server.getPlayerList().getPlayerByName(name);
        GameProfileCache profiles = server.getProfileCache();
        if (online != null) result.accept(online.getGameProfile());
        else if (profiles == null || !NAME.matcher(name).matches()) result.accept(null);
        //? if >=1.20.2 {
        /*else profiles.getAsync(name).thenAccept(profile -> server.execute(() -> result.accept(profile.orElse(null))));
        *///?} else
        else profiles.getAsync(name, profile -> server.execute(() -> result.accept(profile == null ? null : profile.orElse(null))));
    }
}
