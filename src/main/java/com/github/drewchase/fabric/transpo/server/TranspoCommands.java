package com.github.drewchase.fabric.transpo.server;

import com.github.drewchase.fabric.transpo.compat.CommandTools;
import com.github.drewchase.fabric.transpo.network.ConfigNetworking;
import com.github.drewchase.fabric.transpo.platform.Events;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.server.level.ServerPlayer;

import java.util.function.Predicate;

/** Everything under /transpo. Anyone may look at the settings. The rest is for operators. */
public final class TranspoCommands {
    private TranspoCommands() {
    }

    public static void registerCommands() {
        Events.commands(dispatcher -> dispatcher.register(Commands.literal("transpo")
                .then(ConfigCommands.create())
                .then(operators(NetworkCommands.create()))
                .then(operators(PortalCommands.create()))
                .then(operators(DebugCommands.create()))
                .then(operators(StorageCommands.battery()))
                .then(operators(StorageCommands.history()))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> operators(LiteralArgumentBuilder<CommandSourceStack> command) {
        return command.requires(CommandTools.operatorsAnd(source -> false));
    }

    /** Players may also change the settings of a world on their own computer, where they are their own. */
    static Predicate<CommandSourceStack> mayConfigure() {
        return CommandTools.operatorsAnd(source -> source.getEntity() instanceof ServerPlayer player && ConfigNetworking.mayChange(player));
    }
}
