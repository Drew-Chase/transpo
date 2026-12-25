package com.github.drewchase.fabric.transpo.platform;

import com.mojang.brigadier.CommandDispatcher;
import net.fabricmc.fabric.api.command./*? if >=1.19 {*/v2/*?} else {*//*v1*//*?}*/.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerWorldEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.function.Consumer;

/** The events of the loader that the mod listens to on a server. The client ones are in {@link ClientEvents}. */
public final class Events {
    private Events() {
    }

    public static void serverStarted(Consumer<MinecraftServer> listener) {
        ServerLifecycleEvents.SERVER_STARTED.register(listener::accept);
    }

    /** Before the world is saved for the last time. */
    public static void serverStopping(Consumer<MinecraftServer> listener) {
        ServerLifecycleEvents.SERVER_STOPPING.register(listener::accept);
    }

    public static void serverStopped(Consumer<MinecraftServer> listener) {
        ServerLifecycleEvents.SERVER_STOPPED.register(listener::accept);
    }

    /** After everything else in the tick. */
    public static void serverTick(Consumer<MinecraftServer> listener) {
        ServerTickEvents.END_SERVER_TICK.register(listener::accept);
    }

    public static void levelLoaded(Consumer<ServerLevel> listener) {
        ServerWorldEvents.LOAD.register((server, level) -> listener.accept(level));
    }

    public static void levelUnloaded(Consumer<ServerLevel> listener) {
        ServerWorldEvents.UNLOAD.register((server, level) -> listener.accept(level));
    }

    public static void beforeBlockBreak(BlockBreakListener listener) {
        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) -> !(level instanceof ServerLevel server) || listener.allows(server, player, pos, state));
    }

    /** A player is in the world and can be sent packets. */
    public static void playerJoined(Consumer<ServerPlayer> listener) {
        ServerPlayConnectionEvents.JOIN.register((connection, sender, server) -> listener.accept(connection.getPlayer()));
    }

    /** Runs on both sides. */
    public static void useBlock(BlockUseListener listener) {
        UseBlockCallback.EVENT.register(listener::use);
    }

    public static void commands(Consumer<CommandDispatcher<CommandSourceStack>> listener) {
        CommandRegistrationCallback.EVENT.register((dispatcher, /*? if >=1.19 {*/registries, /*?}*/environment) -> listener.accept(dispatcher));
    }

    /** Tells mods that log changes about a block that a player removed by other means than breaking it. */
    public static void broken(ServerLevel level, Player player, BlockPos pos, BlockState state, @Nullable BlockEntity blockEntity) {
        PlayerBlockBreakEvents.AFTER.invoker().afterBlockBreak(level, player, pos, state, blockEntity);
    }

    /** Whether every mod lets a player break a block that is about to be removed by other means. */
    public static boolean mayBreak(ServerLevel level, Player player, BlockPos pos, BlockState state) {
        var blockEntity = level.getBlockEntity(pos);
        if (PlayerBlockBreakEvents.BEFORE.invoker().beforeBlockBreak(level, player, pos, state, blockEntity)) return true;
        PlayerBlockBreakEvents.CANCELED.invoker().onBlockBreakCanceled(level, player, pos, state, blockEntity);
        return false;
    }
}
