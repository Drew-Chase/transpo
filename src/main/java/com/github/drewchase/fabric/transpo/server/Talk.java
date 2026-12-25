package com.github.drewchase.fabric.transpo.server;

import com.github.drewchase.fabric.transpo.compat.CommandTools;
import com.github.drewchase.fabric.transpo.config.ConfigFile;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;

/** The answers of commands. Players get translations. The console gets English, because servers do not know the texts of mods. */
record Talk(CommandSourceStack source) {
    private static final String KEY = "commands.transpo.";
    private static final int PAGE = 10;

    MutableComponent text(String key, Object... values) {
        return full(KEY + key, values);
    }

    MutableComponent full(String key, Object... values) {
        if (source.getEntity() instanceof ServerPlayer) return Component.translatable(key, values);
        Object[] plain = new Object[values.length];
        for (int i = 0; i < values.length; i++) plain[i] = values[i] instanceof Component text ? text.getString() : values[i];
        return Component.literal(String.format(Locale.ROOT, ConfigFile.text(key), plain));
    }

    MutableComponent gray(String key, Object... values) {
        return text(key, values).withStyle(ChatFormatting.GRAY);
    }

    void say(Component text) {
        CommandTools.reply(source, text, false);
    }

    /** Also tells the other operators. */
    int changed(Component text) {
        CommandTools.reply(source, text, true);
        return 1;
    }

    int fail(String key, Object... values) {
        source.sendFailure(text(key, values));
        return 0;
    }

    /** Tells one page of a list, with links to the others. The command gets the number of the page at its end. */
    <T> int page(String title, List<T> entries, int page, String command, Function<T, Component> line) {
        int pages = Math.max(1, (entries.size() + PAGE - 1) / PAGE);
        int shown = Math.min(page, pages);
        say(text(title, entries.size()).withStyle(ChatFormatting.GOLD));
        for (T entry : entries.subList((shown - 1) * PAGE, Math.min(entries.size(), shown * PAGE))) say(line.apply(entry));
        if (pages > 1) {
            MutableComponent footer = Component.empty();
            footer.append(link(text("page.previous"), shown > 1, command + " " + (shown - 1)));
            footer.append(" ").append(gray("page", shown, pages)).append(" ");
            footer.append(link(text("page.next"), shown < pages, command + " " + (shown + 1)));
            say(footer);
        }
        return entries.size();
    }

    private MutableComponent link(MutableComponent text, boolean works, String command) {
        return works ? CommandTools.run(text.withStyle(ChatFormatting.AQUA), command, Component.literal(command)) : text.withStyle(ChatFormatting.DARK_GRAY);
    }

    Component place(GlobalPos pos) {
        return Component.literal(where(pos)).withStyle(ChatFormatting.GRAY);
    }

    /** Such as minecraft:overworld 10 64 -20, which commands understand as well. */
    static String where(GlobalPos pos) {
        return pos.dimension().location() + " " + pos.pos().getX() + " " + pos.pos().getY() + " " + pos.pos().getZ();
    }

    /** Suggests names, with quotes where they need some. Typing works with and without the quote. */
    static CompletableFuture<Suggestions> suggest(Collection<String> names, SuggestionsBuilder builder) {
        String typed = builder.getRemaining().toLowerCase(Locale.ROOT);
        String plain = typed.startsWith("\"") ? typed.substring(1) : typed;
        for (String name : names) if (name.toLowerCase(Locale.ROOT).contains(plain)) builder.suggest(quote(name));
        return builder.buildFuture();
    }

    static String quote(String name) {
        return StringArgumentType.escapeIfRequired(name);
    }
}
