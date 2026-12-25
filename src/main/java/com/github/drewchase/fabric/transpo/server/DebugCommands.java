package com.github.drewchase.fabric.transpo.server;

import com.github.drewchase.fabric.transpo.bus.BusSystem;
import com.github.drewchase.fabric.transpo.bus.TransferEngine;
import com.github.drewchase.fabric.transpo.persistence.PortalIndex;
import com.github.drewchase.fabric.transpo.persistence.TranspoNetworks;
import com.github.drewchase.fabric.transpo.transfer.Network;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

import java.util.Locale;

/** /transpo debug: what the mod is doing, and why a bus is doing nothing. */
final class DebugCommands {
    private static final double REACH = 20;

    private DebugCommands() {
    }

    static LiteralArgumentBuilder<CommandSourceStack> create() {
        return Commands.literal("debug")
                .then(Commands.literal("stats").executes(DebugCommands::stats))
                .then(Commands.literal("why").executes(DebugCommands::look)
                        .then(Commands.argument("bus", BlockPosArgument.blockPos()).executes(context -> why(context, BlockPosArgument.getLoadedBlockPos(context, "bus")))))
                .then(Commands.literal("reroute").executes(context -> {
                    Talk talk = new Talk(context.getSource());
                    int routes = BusSystem.get(context.getSource().getServer()).reroute();
                    return talk.changed(talk.text("debug.rerouted", routes));
                }));
    }

    private static int stats(CommandContext<CommandSourceStack> context) {
        Talk talk = new Talk(context.getSource());
        BusSystem.Stats stats = BusSystem.get(context.getSource().getServer()).stats();
        talk.say(talk.text("debug.stats").withStyle(ChatFormatting.GOLD));
        talk.say(talk.gray("debug.buses", stats.buses(), stats.lines()));
        talk.say(talk.gray("debug.sources", stats.sources(), stats.asleep(), stats.stalled()));
        talk.say(talk.gray("debug.cargo", stats.cargo()));
        talk.say(talk.gray("debug.routes", stats.routes()));
        talk.say(talk.gray("debug.networks", TranspoNetworks.get(context.getSource().getServer()).size(), PortalIndex.get(context.getSource().getServer()).all().size()));
        talk.say(talk.gray("debug.time", String.format(Locale.ROOT, "%.3f", stats.averageMillis()), String.format(Locale.ROOT, "%.3f", stats.longestMillis()), BusSystem.MEASURED_TICKS / 20));
        return 1;
    }

    private static int look(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        HitResult hit = player.pick(REACH, 1, false);
        if (hit.getType() != HitResult.Type.BLOCK) return new Talk(context.getSource()).fail("debug.why.look");
        return why(context, ((BlockHitResult) hit).getBlockPos());
    }

    private static int why(CommandContext<CommandSourceStack> context, BlockPos pos) {
        Talk talk = new Talk(context.getSource());
        ServerLevel level = context.getSource().getLevel();
        BusSystem system = BusSystem.get(context.getSource().getServer());
        BusSystem.Diagnosis diagnosis = system.diagnose(level, pos);
        if (diagnosis == null) return talk.fail("debug.why.no_bus");
        if (diagnosis.sides().isEmpty()) {
            talk.say(talk.text(diagnosis.pulling().isEmpty() ? "debug.why.none_pulls" : "debug.why.no_pull").withStyle(ChatFormatting.YELLOW));
            Network network = system.attachedNetwork(level, pos, null);
            if (network != null) talk.say(talk.gray("debug.why.network", network.getName()));
            for (BlockPos other : diagnosis.pulling()) talk.say(Component.literal("- ").append(talk.place(GlobalPos.of(level.dimension(), other))));
            return 1;
        }
        diagnosis.sides().forEach((side, reasons) -> {
            talk.say(talk.text("debug.why.side", talk.full("commands.transpo.direction." + side.getName())).withStyle(ChatFormatting.GOLD));
            for (TransferEngine.Reason reason : reasons) {
                boolean fine = reason.key().equals("ready");
                talk.say(Component.literal("- ").append(talk.text("debug.why." + reason.key(), reason.count())).withStyle(fine ? ChatFormatting.GREEN : ChatFormatting.YELLOW));
            }
        });
        return 1;
    }
}
