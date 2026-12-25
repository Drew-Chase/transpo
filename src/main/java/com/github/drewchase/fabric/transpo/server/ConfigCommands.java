package com.github.drewchase.fabric.transpo.server;

import com.github.drewchase.fabric.transpo.compat.CommandTools;
import com.github.drewchase.fabric.transpo.config.ConfigFile;
import com.github.drewchase.fabric.transpo.config.Setting;
import com.github.drewchase.fabric.transpo.config.Settings;
import com.github.drewchase.fabric.transpo.network.ConfigNetworking;
import com.github.drewchase.fabric.transpo.network.ConfigPackets.OpenSettings;
import com.github.drewchase.fabric.transpo.network.Packets;
import com.google.gson.JsonParseException;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToIntBiFunction;

/** /transpo config: shows and changes the settings of the server. */
final class ConfigCommands {
    private ConfigCommands() {
    }

    static LiteralArgumentBuilder<CommandSourceStack> create() {
        return Commands.literal("config").executes(context -> open(context.getSource()))
                .then(Commands.literal("list").executes(context -> groups(new Talk(context.getSource())))
                        .then(Commands.argument("group", CommandTools.word()).suggests(CommandTools.suggestions((server, context, builder) -> Talk.suggest(shared().keySet(), builder)))
                                .executes(context -> group(new Talk(context.getSource()), context.getArgument("group", String.class)))))
                .then(Commands.literal("get").then(setting().executes(context -> with(context, ConfigCommands::show))))
                .then(Commands.literal("set").requires(TranspoCommands.mayConfigure()).then(setting()
                        .then(Commands.argument("value", CommandTools.word())
                                .suggests(CommandTools.suggestions((server, context, builder) -> {
                                    Setting setting = Settings.find(context.getArgument("setting", String.class));
                                    return Talk.suggest(setting == null ? List.of() : setting.isSwitch() ? List.of("true", "false") : List.of(setting.format(setting.get()), setting.format(setting.fallback())), builder);
                                }))
                                .executes(context -> with(context, (talk, setting) -> set(talk, setting, context.getArgument("value", String.class)))))))
                .then(Commands.literal("reset").requires(TranspoCommands.mayConfigure())
                        .then(Commands.literal("all").executes(context -> resetAll(new Talk(context.getSource()))))
                        .then(setting().executes(context -> with(context, (talk, setting) -> set(talk, setting, setting.format(setting.fallback()))))))
                .then(Commands.literal("reload").requires(TranspoCommands.mayConfigure()).executes(context -> reload(new Talk(context.getSource()))));
    }

    private static RequiredArgumentBuilder<CommandSourceStack, String> setting() {
        return Commands.argument("setting", CommandTools.word())
                .suggests(CommandTools.suggestions((server, context, builder) -> Talk.suggest(Settings.all().stream().filter(setting -> !setting.isLocal()).map(Setting::key).toList(), builder)));
    }

    /** The settings a server has a say in, by group. */
    private static Map<String, List<Setting>> shared() {
        Map<String, List<Setting>> groups = Settings.groups();
        groups.values().removeIf(group -> group.get(0).isLocal());
        return groups;
    }

    private static int with(CommandContext<CommandSourceStack> context, ToIntBiFunction<Talk, Setting> action) {
        Talk talk = new Talk(context.getSource());
        String key = context.getArgument("setting", String.class);
        Setting setting = Settings.find(key);
        if (setting == null) return talk.fail("config.unknown", key);
        return setting.isLocal() ? talk.fail("config.local", key) : action.applyAsInt(talk, setting);
    }

    private static int open(CommandSourceStack source) {
        if (!(source.getEntity() instanceof ServerPlayer player)) return groups(new Talk(source));
        ConfigNetworking.send(player);
        Packets.send(player, new OpenSettings());
        return 1;
    }

    private static int groups(Talk talk) {
        Map<String, List<Setting>> groups = shared();
        talk.say(talk.text("config.groups").withStyle(ChatFormatting.GOLD));
        groups.forEach((name, settings) -> {
            String command = "/transpo config list " + name;
            talk.say(CommandTools.run(Component.literal(name).withStyle(ChatFormatting.AQUA), command, Component.literal(command))
                    .append(Component.literal(": ").append(talk.full("config.transpo." + name)).withStyle(ChatFormatting.GRAY)));
        });
        return groups.size();
    }

    private static int group(Talk talk, String name) {
        List<Setting> settings = shared().get(name);
        if (settings == null) return talk.fail("config.unknown_group", name);
        talk.say(talk.full("config.transpo." + name).withStyle(ChatFormatting.GOLD));
        for (Setting setting : settings) talk.say(line(talk, setting));
        return settings.size();
    }

    private static Component line(Talk talk, Setting setting) {
        boolean usual = setting.get() == setting.fallback();
        MutableComponent key = CommandTools.suggest(Component.literal(setting.key()).withStyle(ChatFormatting.AQUA), "/transpo config set " + setting.key() + " ", talk.full(setting.text() + ".info"));
        return key.append(Component.literal(" = " + setting.format(setting.get())).withStyle(usual ? ChatFormatting.WHITE : ChatFormatting.YELLOW));
    }

    private static int show(Talk talk, Setting setting) {
        talk.say(line(talk, setting));
        talk.say(talk.full(setting.text() + ".info").withStyle(ChatFormatting.GRAY));
        talk.say(setting.isSwitch() ? talk.gray("config.default", setting.format(setting.fallback()))
                : talk.gray("config.range", setting.format(setting.fallback()), setting.least(), setting.most()));
        return 1;
    }

    private static int set(Talk talk, Setting setting, String text) {
        Long value = setting.parse(text);
        if (value == null) return talk.fail(setting.isSwitch() ? "config.not_a_switch" : "config.not_a_number", text);
        if (!setting.allows(value)) return talk.fail("config.out_of_range", setting.key(), setting.least(), setting.most());
        if (value == setting.get()) return talk.fail("config.same", setting.key(), setting.format(value));
        String before = setting.format(setting.get());
        return apply(talk, Map.of(setting, value), talk.text("config.set", setting.key(), before, setting.format(value)));
    }

    private static int resetAll(Talk talk) {
        Map<Setting, Long> changes = new LinkedHashMap<>();
        for (Setting setting : Settings.all()) if (!setting.isLocal() && setting.get() != setting.fallback()) changes.put(setting, setting.fallback());
        return changes.isEmpty() ? talk.fail("config.all_default") : apply(talk, changes, talk.text("config.reset_all", changes.size()));
    }

    private static int apply(Talk talk, Map<Setting, Long> changes, Component done) {
        boolean saved = ConfigNetworking.change(talk.source().getServer(), changes, talk.source().getTextName());
        talk.changed(done);
        if (!saved) talk.fail("config.not_saved");
        return changes.size();
    }

    private static int reload(Talk talk) {
        Map<Setting, Long> before = new LinkedHashMap<>();
        for (Setting setting : Settings.all()) before.put(setting, setting.get());
        List<String> corrections;
        try {
            corrections = ConfigFile.reload();
        } catch (IOException | JsonParseException e) {
            return talk.fail("config.unreadable", String.valueOf(e.getMessage()));
        }
        ConfigNetworking.sendAll(talk.source().getServer());
        before.entrySet().removeIf(entry -> entry.getKey().get() == entry.getValue());
        talk.changed(before.isEmpty() ? talk.text("config.reloaded.same") : talk.text("config.reloaded", before.size()));
        before.forEach((setting, value) -> talk.say(Component.literal(setting.key() + ": " + setting.format(value) + " -> " + setting.format(setting.get())).withStyle(ChatFormatting.GRAY)));
        for (String correction : corrections) talk.say(talk.text("config.corrected", correction).withStyle(ChatFormatting.YELLOW));
        return 1;
    }
}
