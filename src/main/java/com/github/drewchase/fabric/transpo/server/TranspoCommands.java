package com.github.drewchase.fabric.transpo.server;

import com.github.drewchase.fabric.transpo.persistence.TranspoNetworks;
import com.github.drewchase.fabric.transpo.platform.Events;
import com.github.drewchase.fabric.transpo.transfer.Network;
import com.github.drewchase.fabric.transpo.transfer.TransferType;
//? if <26.4
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Items;

public class TranspoCommands {
    public static void registerCommands() {
        Events.commands(dispatcher -> {
            dispatcher.register(
                    Commands.literal("transpo")
                            .then(networksCommand())
            );
        });
    }

    private static LiteralArgumentBuilder<CommandSourceStack> networksCommand() {
        return Commands.literal("networks")
                //? if >=26.4 {
                /*.requires(Commands.hasPermission(net.minecraft.commands.CommandPermissionLevels.LEVEL_GAMEMASTERS))
                *///?} else {
                .requires(source -> source./*? if >=1.21.11 {*//*permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER)*//*?} else {*/hasPermission(2)/*?}*/)
                //?}
                .then(Commands.literal("create")
                        .then(Commands.argument("networkName", /*? if >=26.4 {*//*net.minecraft.commands.arguments.StringArgument*//*?} else {*/StringArgumentType/*?}*/.greedyString())
                                .executes(ctx -> {
                                    ServerPlayer player = ctx.getSource().getPlayerOrException();
                                    TranspoNetworks networks = TranspoNetworks.get(ctx.getSource().getServer());
                                    networks.add(Network.create(player, TransferType.ITEM, ctx.getArgument("networkName", String.class), Items.ENDER_PEARL, DyeColor.WHITE, true));
                                    ctx.getSource().sendSuccess(/*? if >=1.20 {*/() -> /*?}*/Component.literal("Network created!"), false);
                                    return 1;
                                })
                        )
                ).then(Commands.literal("list").executes(ctx -> {
                    TranspoNetworks networks = TranspoNetworks.get(ctx.getSource().getServer());
                    if (networks.size() == 0) {
                        ctx.getSource().sendSuccess(/*? if >=1.20 {*/() -> /*?}*/Component.literal("No networks found!").withStyle(ChatFormatting.RED), false);
                    } else {
                        MutableComponent response = Component.literal("Networks:\n");
                        networks.all().forEach(network -> {
                            response.append(
                                    Component.literal("%s: ".formatted(network.getId().toString()))
                                            .withStyle(s -> s.withClickEvent(/*? if >=1.21.5 {*//*new ClickEvent.CopyToClipboard(network.getId().toString())*//*?} else {*/new ClickEvent(ClickEvent.Action.COPY_TO_CLIPBOARD, network.getId().toString())/*?}*/)
                                                    .withHoverEvent(/*? if >=1.21.5 {*//*new HoverEvent.ShowText(Component.literal("Click to copy"))*//*?} else {*/new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal("Click to copy"))/*?}*/))
                                            .withStyle(ChatFormatting.GOLD)
                                            .append(Component.literal(network.getName())
                                                    .withStyle(ChatFormatting.GREEN)).append("\n"));
                        });
                        ctx.getSource().sendSuccess(/*? if >=1.20 {*/() -> /*?}*/response, false);
                    }
                    return 1;
                }));
    }
}
