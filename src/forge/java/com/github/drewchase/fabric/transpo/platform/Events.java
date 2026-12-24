package com.github.drewchase.fabric.transpo.platform;

import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
//? if neoforge && >=1.20.5 {
/*import net.neoforged.neoforge.event.tick.ServerTickEvent;
*///?} else
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import org.jetbrains.annotations.Nullable;

import java.util.function.Consumer;

/** The events of the loader that the mod listens to on a server. The client ones are in {@link ClientEvents}. */
public final class Events {
    private Events() {
    }

    static <E extends Event> void on(Class<E> type, Consumer<E> listener) {
        MinecraftForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, type, listener);
    }

    public static void serverStarted(Consumer<MinecraftServer> listener) {
        on(ServerStartedEvent.class, event -> listener.accept(event.getServer()));
    }

    public static void serverStopped(Consumer<MinecraftServer> listener) {
        on(ServerStoppedEvent.class, event -> listener.accept(event.getServer()));
    }

    /** After everything else in the tick. */
    public static void serverTick(Consumer<MinecraftServer> listener) {
        //? if neoforge && >=1.20.5 {
        /*on(ServerTickEvent.Post.class, event -> listener.accept(event.getServer()));
        *///?} else {
        on(TickEvent.ServerTickEvent.class, event -> {
            if (event.phase == TickEvent.Phase.END) listener.accept(/*? if >=1.19 {*/event.getServer()/*?} else {*//*net.minecraftforge.server.ServerLifecycleHooks.getCurrentServer()*//*?}*/);
        });
        //?}
    }

    public static void levelLoaded(Consumer<ServerLevel> listener) {
        on(LevelEvent.Load.class, event -> {
            if (event.getLevel() instanceof ServerLevel level) listener.accept(level);
        });
    }

    public static void levelUnloaded(Consumer<ServerLevel> listener) {
        on(LevelEvent.Unload.class, event -> {
            if (event.getLevel() instanceof ServerLevel level) listener.accept(level);
        });
    }

    public static void beforeBlockBreak(BlockBreakListener listener) {
        on(BlockEvent.BreakEvent.class, event -> {
            if (event.getLevel() instanceof ServerLevel level && !listener.allows(level, event.getPlayer(), event.getPos(), event.getState())) event.setCanceled(true);
        });
    }

    /** Runs on both sides. */
    public static void useBlock(BlockUseListener listener) {
        on(PlayerInteractEvent.RightClickBlock.class, event -> {
            InteractionResult result = listener.use(event./*? if >=1.19 {*/getEntity/*?} else {*//*getPlayer*//*?}*/(), event.getLevel(), event.getHand(), event.getHitVec());
            if (result == InteractionResult.PASS) return;
            event.setCancellationResult(result);
            event.setCanceled(true);
        });
    }

    public static void commands(Consumer<CommandDispatcher<CommandSourceStack>> listener) {
        on(RegisterCommandsEvent.class, event -> listener.accept(event.getDispatcher()));
    }

    /** Forge has no event for this, so mods that log changes only see {@link #mayBreak}. */
    public static void broken(ServerLevel level, Player player, BlockPos pos, BlockState state, @Nullable BlockEntity blockEntity) {
    }

    /** Whether every mod lets a player break a block that is about to be removed by other means. */
    public static boolean mayBreak(ServerLevel level, Player player, BlockPos pos, BlockState state) {
        return !MinecraftForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level, pos, state, player))/*? if neoforge {*//*.isCanceled()*//*?}*/;
    }
}
