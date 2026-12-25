package com.github.drewchase.fabric.transpo.server;

import com.github.drewchase.fabric.transpo.compat.CommandTools;
import com.github.drewchase.fabric.transpo.persistence.NodeIndex;
import com.github.drewchase.fabric.transpo.persistence.PortalIndex;
import com.github.drewchase.fabric.transpo.portal.Portal;
import com.github.drewchase.fabric.transpo.portal.PortalPower;
import com.github.drewchase.fabric.transpo.portal.PortalSystem;
import com.github.drewchase.fabric.transpo.portal.Routing;
import com.github.drewchase.fabric.transpo.transfer.ControllerLink;
import com.github.drewchase.fabric.transpo.transfer.Network;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.ToIntBiFunction;

/** /transpo portals: finds, checks and closes the entity portals of all players. */
final class PortalCommands {
    private PortalCommands() {
    }

    static LiteralArgumentBuilder<CommandSourceStack> create() {
        return Commands.literal("portals")
                .then(Commands.literal("list").executes(context -> list(context, 1))
                        .then(Commands.argument("page", CommandTools.page()).executes(context -> list(context, context.getArgument("page", Integer.class)))))
                .then(Commands.literal("info").then(portal().executes(context -> with(context, PortalCommands::info))))
                .then(Commands.literal("tp").then(portal().executes(PortalCommands::teleport)))
                .then(Commands.literal("close").then(portal().executes(context -> with(context, PortalCommands::close))));
    }

    private static RequiredArgumentBuilder<CommandSourceStack, String> portal() {
        return Commands.argument("portal", CommandTools.quoted()).suggests(CommandTools.suggestions((server, context, builder) -> Talk.suggest(ids(server), builder)));
    }

    /** What commands call the portals: their names, or their places if they have none or share it. */
    private static List<String> ids(MinecraftServer server) {
        NodeIndex names = NodeIndex.get(server);
        Map<String, Integer> uses = new HashMap<>();
        for (Portal portal : PortalIndex.get(server).all()) uses.merge(names.name(portal.controller()).toLowerCase(Locale.ROOT), 1, Integer::sum);
        List<String> ids = new ArrayList<>();
        for (Portal portal : PortalIndex.get(server).all()) {
            String name = names.name(portal.controller());
            ids.add(name.isEmpty() || uses.get(name.toLowerCase(Locale.ROOT)) > 1 ? Talk.where(portal.controller()) : name);
        }
        return ids;
    }

    private static List<Portal> find(MinecraftServer server, String text) {
        List<Portal> found = new ArrayList<>();
        for (Portal portal : PortalIndex.get(server).all()) {
            if (Talk.where(portal.controller()).equals(text)) return List.of(portal);
            if (NodeIndex.get(server).name(portal.controller()).equalsIgnoreCase(text)) found.add(portal);
        }
        return found;
    }

    private static int with(CommandContext<CommandSourceStack> context, ToIntBiFunction<Talk, Portal> action) {
        Talk talk = new Talk(context.getSource());
        String text = context.getArgument("portal", String.class);
        List<Portal> found = text.isBlank() ? List.of() : find(context.getSource().getServer(), text);
        if (found.isEmpty()) return talk.fail("portals.unknown", text);
        if (found.size() == 1) return action.applyAsInt(talk, found.get(0));
        talk.fail("portals.ambiguous", text);
        for (Portal portal : found) talk.say(line(talk, portal));
        return 0;
    }

    private static int list(CommandContext<CommandSourceStack> context, int page) {
        Talk talk = new Talk(context.getSource());
        NodeIndex names = NodeIndex.get(context.getSource().getServer());
        List<Portal> portals = new ArrayList<>(PortalIndex.get(context.getSource().getServer()).all());
        portals.sort(Comparator.comparing((Portal portal) -> names.name(portal.controller()).isEmpty()).thenComparing(portal -> names.name(portal.controller()), String.CASE_INSENSITIVE_ORDER));
        return talk.page("portals.list", portals, page, "/transpo portals list", portal -> line(talk, portal));
    }

    private static Component line(Talk talk, Portal portal) {
        MinecraftServer server = talk.source().getServer();
        String place = Talk.where(portal.controller());
        MutableComponent title = CommandTools.run(name(talk, portal).withStyle(ChatFormatting.GREEN), "/transpo portals info " + Talk.quote(place), talk.text("portals.click"));
        Network destination = PortalSystem.get(server).destination(portal);
        title.append(" ").append(talk.place(portal.controller()));
        if (destination != null) title.append(" ").append(Component.literal("(" + destination.getName() + ")").withStyle(ChatFormatting.AQUA));
        if (portal.shape() == null) title.append(" ").append(talk.text("portals.unfinished").withStyle(ChatFormatting.YELLOW));
        return title;
    }

    private static MutableComponent name(Talk talk, Portal portal) {
        String name = NodeIndex.get(talk.source().getServer()).name(portal.controller());
        return name.isEmpty() ? talk.text("portals.unnamed") : Component.literal(name);
    }

    private static int info(Talk talk, Portal portal) {
        MinecraftServer server = talk.source().getServer();
        PortalSystem system = PortalSystem.get(server);
        talk.say(name(talk, portal).withStyle(ChatFormatting.GOLD));
        String place = Talk.where(portal.controller());
        String command = "/transpo portals tp " + Talk.quote(place);
        talk.say(CommandTools.run(talk.gray("portals.place", place), command, Component.literal(command)));
        ServerLevel level = system.level(portal);
        if (portal.shape() == null || level == null) {
            talk.say(talk.text("portals.unfinished").withStyle(ChatFormatting.YELLOW));
        } else {
            PortalPower power = PortalPower.of(level, portal.shape());
            talk.say(talk.gray("portals.energy", power.stored(), power.capacity()));
            if (power.module() == null && portal.shape().module() != null) talk.say(talk.gray("portals.unloaded"));
        }
        ControllerLink link = system.link(portal);
        Network destination = system.destination(portal);
        if (link == null || destination == null) {
            talk.say(talk.gray("portals.not_linked"));
        } else {
            boolean picks = portal.routing() == Routing.PICKED;
            Portal picked = picks ? system.picked(portal) : null;
            talk.say(talk.gray("portals.destination", NetworkCommands.title(talk, destination), talk.text("portals." + (picks ? "picked" : link.mode().getSerializedName()))));
            if (picked != null) talk.say(Component.literal("-> ").append(line(talk, picked)));
        }
        talk.say(talk.gray("portals.times", portal.delay(), portal.cooldown(), talk.text("portals.allowed." + portal.allowed().id())));
        if (portal.access() != null) talk.say(talk.gray("portals.owner", portal.access().ownerName(), talk.text(portal.access().isPublic() ? "networks.public" : "networks.private")));
        Portal.Trip trip = portal.lastTrip();
        if (trip != null) talk.say(talk.gray("portals.last", trip.traveler(), Math.max(0, server.overworld().getGameTime() - trip.time()) / 20));
        return 1;
    }

    private static int teleport(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        return with(context, (talk, portal) -> {
            if (!PortalSystem.get(context.getSource().getServer()).travel().bring(player, portal)) return talk.fail("portals.no_world");
            return talk.changed(talk.text("portals.tp", name(talk, portal)));
        });
    }

    private static int close(Talk talk, Portal portal) {
        if (portal.shape() == null) return talk.fail("portals.already_closed");
        if (!PortalSystem.get(talk.source().getServer()).close(portal)) return talk.fail("portals.no_world");
        return talk.changed(talk.text("portals.closed", name(talk, portal)));
    }
}
