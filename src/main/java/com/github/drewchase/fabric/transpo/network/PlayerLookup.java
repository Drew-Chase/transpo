package com.github.drewchase.fabric.transpo.network;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;
import java.util.function.Consumer;
import java.util.regex.Pattern;

public final class PlayerLookup {
    private static final Pattern NAME = Pattern.compile("[!-~]{1,16}");

    private PlayerLookup() {
    }

    public record Found(UUID id, String name) {
    }

    /** Calls back on the server thread. Asks Mojang if the player is not online, which takes a moment. */
    public static void find(MinecraftServer server, String name, Consumer<@Nullable Found> result) {
        ServerPlayer online = server.getPlayerList().getPlayerByName(name);
        if (online != null) result.accept(new Found(online.getUUID(), online.getScoreboardName()));
        else if (!NAME.matcher(name).matches()) result.accept(null);
        else ask(server, name, found -> server.execute(() -> result.accept(found)));
    }

    private static void ask(MinecraftServer server, String name, Consumer<@Nullable Found> result) {
        //? if >=1.21.9 {
        /*java.util.concurrent.CompletableFuture.supplyAsync(() -> server.services().nameToIdCache().get(name), net.minecraft.Util.nonCriticalIoPool())
                .whenComplete((found, error) -> result.accept(found == null ? null : found.map(player -> new Found(player.id(), player.name())).orElse(null)));
        *///?} else {
        net.minecraft.server.players.GameProfileCache profiles = server.getProfileCache();
        if (profiles == null) result.accept(null);
        //? if >=1.20.2 {
        /*else profiles.getAsync(name).thenAccept(profile -> result.accept(profile.map(player -> new Found(player.getId(), player.getName())).orElse(null)));
        *///?} else
        else profiles.getAsync(name, profile -> result.accept(profile == null ? null : profile.map(player -> new Found(player.getId(), player.getName())).orElse(null)));
        //?}
    }
}
