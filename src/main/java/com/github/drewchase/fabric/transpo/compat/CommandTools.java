package com.github.drewchase.fabric.transpo.compat;

import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
//? if >=26.4 {
/*import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.LongArgument;
import net.minecraft.commands.arguments.StringArgument;
*///?} else {
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
//?}

import java.util.concurrent.CompletableFuture;
import java.util.function.Predicate;

/** What commands need from Minecraft and what differs between its versions. */
public final class CommandTools {
    private CommandTools() {
    }

    /** Whether the source may use commands such as /gamemode. */
    private static boolean operator(CommandSourceStack source) {
        //? if >=1.21.11 {
        /*return source.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER);
        *///?} else
        return source.hasPermission(2);
    }

    /**
     * Operators, and those that the other check lets in. From 26.4 on, Minecraft refuses to start with any check that is not its own,
     * so only operators are left there.
     */
    public static Predicate<CommandSourceStack> operatorsAnd(Predicate<CommandSourceStack> others) {
        //? if >=26.4 {
        /*return net.minecraft.commands.Commands.hasPermission(net.minecraft.commands.CommandPermissionLevels.LEVEL_GAMEMASTERS);
        *///?} else
        return source -> operator(source) || others.test(source);
    }

    /** One word without spaces. */
    public static ArgumentType<String> word() {
        return /*? if >=26.4 {*//*StringArgument*//*?} else {*/StringArgumentType/*?}*/.word();
    }

    /** One word, or anything in quotes. */
    public static ArgumentType<String> quoted() {
        return /*? if >=26.4 {*//*StringArgument*//*?} else {*/StringArgumentType/*?}*/.string();
    }

    /** Everything up to the end. */
    public static ArgumentType<String> rest() {
        return /*? if >=26.4 {*//*StringArgument*//*?} else {*/StringArgumentType/*?}*/.greedyString();
    }

    public static ArgumentType<Integer> page() {
        return /*? if >=26.4 {*//*IntegerArgument*//*?} else {*/IntegerArgumentType/*?}*/.integer(1);
    }

    public static ArgumentType<Long> amount() {
        return /*? if >=26.4 {*//*LongArgument*//*?} else {*/LongArgumentType/*?}*/.longArg(0);
    }

    /** Suggestions that only the server can make. From 26.4 on, Minecraft refuses to start with any others that it does not know. */
    public static SuggestionProvider<CommandSourceStack> suggestions(ServerSuggestions suggestions) {
        //? if >=26.4 {
        /*return net.minecraft.commands.suggestions.SuggestionProviders.serverOnly(suggestions::suggest);
        *///?} else
        return (context, builder) -> suggestions.suggest(context.getSource().getServer(), context, builder);
    }

    /** The source in the context is not a command source in every version, so nothing may use it. */
    @FunctionalInterface
    public interface ServerSuggestions {
        CompletableFuture<Suggestions> suggest(MinecraftServer server, CommandContext<?> context, SuggestionsBuilder builder);
    }

    /** Answers the source, and tells the other operators if something changed. */
    public static void reply(CommandSourceStack source, Component text, boolean changed) {
        source.sendSuccess(/*? if >=1.20 {*/() -> /*?}*/text, changed);
    }

    /** Runs a command when it is clicked. */
    public static MutableComponent run(MutableComponent text, String command, Component hint) {
        return text.withStyle(style -> style.withClickEvent(/*? if >=1.21.5 {*//*new ClickEvent.RunCommand(command)*//*?} else {*/new ClickEvent(ClickEvent.Action.RUN_COMMAND, command)/*?}*/).withHoverEvent(hover(hint)));
    }

    /** Puts a command into the chat box when it is clicked. */
    public static MutableComponent suggest(MutableComponent text, String command, Component hint) {
        return text.withStyle(style -> style.withClickEvent(/*? if >=1.21.5 {*//*new ClickEvent.SuggestCommand(command)*//*?} else {*/new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, command)/*?}*/).withHoverEvent(hover(hint)));
    }

    public static MutableComponent copy(MutableComponent text, String copied, Component hint) {
        return text.withStyle(style -> style.withClickEvent(/*? if >=1.21.5 {*//*new ClickEvent.CopyToClipboard(copied)*//*?} else {*/new ClickEvent(ClickEvent.Action.COPY_TO_CLIPBOARD, copied)/*?}*/).withHoverEvent(hover(hint)));
    }

    private static HoverEvent hover(Component hint) {
        return /*? if >=1.21.5 {*//*new HoverEvent.ShowText(hint)*//*?} else {*/new HoverEvent(HoverEvent.Action.SHOW_TEXT, hint)/*?}*/;
    }
}
