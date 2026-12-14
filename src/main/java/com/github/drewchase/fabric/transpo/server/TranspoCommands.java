package com.github.drewchase.fabric.transpo.server;

import com.github.drewchase.fabric.transpo.persistence.TranspoNetworks;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;

public class TranspoCommands {
    public static void registerCommands() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            dispatcher.register(
                    Commands.literal("transpo")
                            .then(networksCommand())
            );
        });
    }

    private static LiteralArgumentBuilder<CommandSourceStack> networksCommand() {
        return Commands.literal("networks")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("create")
                        .then(Commands.argument("networkName", StringArgumentType.greedyString())
                                .executes(ctx -> {
                                    ServerPlayer player = ctx.getSource().getPlayerOrException();
                                    TranspoNetworks networks = TranspoNetworks.get(ctx.getSource().getServer());
                                    networks.createNetwork(ctx.getArgument("networkName", String.class), player.getUUID());
                                    ctx.getSource().sendSuccess(() -> Component.literal("Network created!"), false);
                                    return 1;
                                })
                        )
                ).then(Commands.literal("list").executes(ctx -> {
                    TranspoNetworks networks = TranspoNetworks.get(ctx.getSource().getServer());
                    if (networks.size() == 0) {
                        ctx.getSource().sendSuccess(() -> Component.literal("No networks found!").withStyle(ChatFormatting.RED), false);
                    } else {
                        MutableComponent response = Component.literal("Networks:\n");
                        networks.all().forEach(network -> {
                            response.append(
                                    Component.literal("%s: ".formatted(network.getId().toString()))
                                            .withStyle(s -> s.withClickEvent(new ClickEvent(ClickEvent.Action.COPY_TO_CLIPBOARD, network.getId().toString()))
                                                    .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal("Click to copy"))))
                                            .withStyle(ChatFormatting.GOLD)
                                            .append(Component.literal(network.getName())
                                                    .withStyle(ChatFormatting.GREEN)).append("\n"));
                        });
                        ctx.getSource().sendSuccess(() -> response, false);
                    }
                    return 1;
                }));
    }
}
