package com.github.drewchase.fabric.transpo.server;

import com.github.drewchase.fabric.transpo.bus.TransferKind;
import com.github.drewchase.fabric.transpo.compat.CommandTools;
import com.github.drewchase.fabric.transpo.network.ControllerNetworking;
import com.github.drewchase.fabric.transpo.network.NodeNetworking;
import com.github.drewchase.fabric.transpo.network.PlayerLookup;
import com.github.drewchase.fabric.transpo.persistence.BatteryIndex;
import com.github.drewchase.fabric.transpo.persistence.ControllerIndex;
import com.github.drewchase.fabric.transpo.persistence.TransferHistory;
import com.github.drewchase.fabric.transpo.persistence.TranspoNetworks;
import com.github.drewchase.fabric.transpo.transfer.Network;
import com.github.drewchase.fabric.transpo.transfer.TransferType;
import com.mojang.brigadier.builder.ArgumentBuilder;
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
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.function.ToIntBiFunction;

/** /transpo networks: manages the networks of all players. */
final class NetworkCommands {
    private static final int MAX_NODES = 10;

    private NetworkCommands() {
    }

    static LiteralArgumentBuilder<CommandSourceStack> create() {
        LiteralArgumentBuilder<CommandSourceStack> list = Commands.literal("list");
        listed(list, null);
        LiteralArgumentBuilder<CommandSourceStack> create = Commands.literal("create");
        for (TransferType type : TransferType.values()) {
            LiteralArgumentBuilder<CommandSourceStack> only = Commands.literal(type.id());
            listed(only, type);
            list.then(only);
            create.then(Commands.literal(type.id()).then(Commands.argument("name", CommandTools.rest()).executes(context -> create(context, type))));
        }
        return Commands.literal("networks").then(list).then(create)
                .then(Commands.literal("info").then(network().executes(context -> with(context, NetworkCommands::info))))
                .then(Commands.literal("rename").then(network().then(Commands.argument("name", CommandTools.rest())
                        .executes(context -> with(context, (talk, network) -> rename(talk, network, context.getArgument("name", String.class)))))))
                .then(Commands.literal("owner").then(network().then(player()
                        .executes(context -> with(context, (talk, network) -> find(talk, network, context.getArgument("player", String.class), NetworkCommands::setOwner))))))
                .then(Commands.literal("access").then(network()
                        .then(Commands.literal("public").executes(context -> with(context, (talk, network) -> access(talk, network, true))))
                        .then(Commands.literal("private").executes(context -> with(context, (talk, network) -> access(talk, network, false))))))
                .then(Commands.literal("members")
                        .then(Commands.literal("add").then(network().then(player()
                                .executes(context -> with(context, (talk, network) -> find(talk, network, context.getArgument("player", String.class), NetworkCommands::addMember))))))
                        .then(Commands.literal("remove").then(network().then(Commands.argument("member", CommandTools.word())
                                .suggests(CommandTools.suggestions((server, context, builder) -> {
                                    List<Network> found = find(server, context.getArgument("network", String.class), network -> true);
                                    return Talk.suggest(found.size() == 1 ? found.get(0).getMembers().values() : List.of(), builder);
                                }))
                                .executes(context -> with(context, (talk, network) -> removeMember(talk, network, context.getArgument("member", String.class))))))))
                .then(Commands.literal("delete").then(network()
                        .executes(context -> with(context, NetworkCommands::askDelete))
                        .then(Commands.literal("confirm").executes(context -> with(context, NetworkCommands::delete)))));
    }

    private static void listed(ArgumentBuilder<CommandSourceStack, ?> command, @Nullable TransferType type) {
        command.executes(context -> list(context, type, null, 1))
                .then(Commands.argument("page", CommandTools.page()).executes(context -> list(context, type, null, context.getArgument("page", Integer.class))))
                .then(Commands.literal("owner").then(Commands.argument("owner", CommandTools.word())
                        .suggests(CommandTools.suggestions((server, context, builder) -> Talk.suggest(TranspoNetworks.get(server).all().stream().map(Network::getOwnerName).distinct().toList(), builder)))
                        .executes(context -> list(context, type, context.getArgument("owner", String.class), 1))
                        .then(Commands.argument("page", CommandTools.page()).executes(context -> list(context, type, context.getArgument("owner", String.class), context.getArgument("page", Integer.class))))));
    }

    private static RequiredArgumentBuilder<CommandSourceStack, String> player() {
        return Commands.argument("player", CommandTools.word()).suggests(CommandTools.suggestions((server, context, builder) -> Talk.suggest(List.of(server.getPlayerNames()), builder)));
    }

    static RequiredArgumentBuilder<CommandSourceStack, String> network() {
        return network(network -> true);
    }

    static RequiredArgumentBuilder<CommandSourceStack, String> network(Predicate<Network> filter) {
        return Commands.argument("network", CommandTools.quoted()).suggests(CommandTools.suggestions((server, context, builder) -> {
            Collection<Network> all = TranspoNetworks.get(server).all();
            Map<String, Integer> uses = uses(all);
            return Talk.suggest(all.stream().filter(filter).map(network -> name(network, uses)).toList(), builder);
        }));
    }

    private static Map<String, Integer> uses(Collection<Network> networks) {
        Map<String, Integer> uses = new HashMap<>();
        for (Network network : networks) uses.merge(network.getName().toLowerCase(Locale.ROOT), 1, Integer::sum);
        return uses;
    }

    /** What commands call a network: its name, or its ID if others have the same name. */
    private static String name(Network network, Map<String, Integer> uses) {
        return uses.get(network.getName().toLowerCase(Locale.ROOT)) == 1 ? network.getName() : network.getId().toString();
    }

    private static List<Network> find(MinecraftServer server, String text, Predicate<Network> filter) {
        List<Network> found = new ArrayList<>();
        for (Network network : TranspoNetworks.get(server).all()) {
            if (network.getId().toString().equalsIgnoreCase(text)) return List.of(network);
            if (network.getName().equalsIgnoreCase(text) && filter.test(network)) found.add(network);
        }
        return found;
    }

    static int with(CommandContext<CommandSourceStack> context, ToIntBiFunction<Talk, Network> action) {
        return with(context, network -> true, action);
    }

    static int with(CommandContext<CommandSourceStack> context, Predicate<Network> filter, ToIntBiFunction<Talk, Network> action) {
        Talk talk = new Talk(context.getSource());
        String text = context.getArgument("network", String.class);
        List<Network> found = find(context.getSource().getServer(), text, filter);
        if (found.isEmpty()) return talk.fail("networks.unknown", text);
        if (found.size() == 1) return action.applyAsInt(talk, found.get(0));
        talk.fail("networks.ambiguous", text);
        for (Network network : found) talk.say(line(talk, network));
        return 0;
    }

    private static int list(CommandContext<CommandSourceStack> context, @Nullable TransferType type, @Nullable String owner, int page) {
        List<Network> networks = new ArrayList<>(TranspoNetworks.get(context.getSource().getServer()).all());
        networks.removeIf(network -> type != null && network.getType() != type || owner != null && !network.getOwnerName().equalsIgnoreCase(owner));
        networks.sort(Comparator.comparing(Network::getType).thenComparing(Network::getName, String.CASE_INSENSITIVE_ORDER).thenComparing(Network::getId));
        Talk talk = new Talk(context.getSource());
        String command = "/transpo networks list" + (type == null ? "" : " " + type.id()) + (owner == null ? "" : " owner " + owner);
        return talk.page("networks.list", networks, page, command, network -> line(talk, network));
    }

    private static Component line(Talk talk, Network network) {
        return title(talk, network).append(Component.literal(" ").append(talk.gray("networks.line", type(talk, network), network.getOwnerName(), access(talk, network))));
    }

    /** The name, which shows everything about the network when it is clicked. */
    static MutableComponent title(Talk talk, Network network) {
        return CommandTools.run(Component.literal(network.getName()).withStyle(ChatFormatting.GREEN), "/transpo networks info " + network.getId(), talk.text("networks.click"));
    }

    private static Component type(Talk talk, Network network) {
        return talk.full("screen.transpo.item_network_controller.type." + network.getType().id());
    }

    private static Component access(Talk talk, Network network) {
        return talk.text(network.isPublic() ? "networks.public" : "networks.private");
    }

    private static int create(CommandContext<CommandSourceStack> context, TransferType type) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        Talk talk = new Talk(context.getSource());
        String name = ControllerNetworking.cleanName(context.getArgument("name", String.class));
        if (name == null) return talk.fail("networks.no_name");
        Network network = Network.create(player, type, name, Items.ENDER_PEARL, DyeColor.WHITE, true);
        TranspoNetworks.get(context.getSource().getServer()).add(network);
        ControllerNetworking.sync(context.getSource().getServer());
        return talk.changed(talk.text("networks.created", title(talk, network)));
    }

    private static int info(Talk talk, Network network) {
        MinecraftServer server = talk.source().getServer();
        TransferHistory history = TransferHistory.get(server);
        talk.say(Component.literal(network.getName()).withStyle(ChatFormatting.GOLD));
        talk.say(talk.gray("networks.info", type(talk, network), network.getOwnerName(), access(talk, network)));
        String id = network.getId().toString();
        talk.say(CommandTools.copy(talk.gray("networks.id", id), id, talk.text("copy")));
        if (!network.getMembers().isEmpty()) talk.say(talk.gray("networks.members", String.join(", ", network.getMembers().values())));
        double rate = history.rate(history.moved(network.getId())) / TransferKind.unit(network.getType());
        talk.say(talk.gray("networks.rate." + network.getType().id(), String.format(Locale.ROOT, "%.1f", rate)));
        BatteryIndex.Pool pool = BatteryIndex.get(server).pool(network.getId());
        if (pool != null) talk.say(talk.gray("battery.stored", pool.getAmount(), pool.getCapacity()));
        List<NodeNetworking.Node> nodes = NodeNetworking.nodes(server, network);
        talk.say(talk.gray("networks.nodes", nodes.size()));
        for (NodeNetworking.Node node : nodes.subList(0, Math.min(nodes.size(), MAX_NODES))) {
            MutableComponent line = Component.literal("- ").append(talk.text("networks.node." + node.kind().name().toLowerCase(Locale.ROOT)));
            if (!node.name().isEmpty()) line.append(" ").append(Component.literal(node.name()).withStyle(ChatFormatting.WHITE));
            talk.say(line.append(" ").append(talk.place(node.port().block())).withStyle(ChatFormatting.GRAY));
        }
        if (nodes.size() > MAX_NODES) talk.say(talk.gray("more", nodes.size() - MAX_NODES));
        return 1;
    }

    private static int update(Talk talk, Network network, String name, boolean isPublic, Component done) {
        MinecraftServer server = talk.source().getServer();
        TranspoNetworks.get(server).update(server, network, name, network.getIcon(), network.getColor(), isPublic);
        ControllerNetworking.sync(server);
        return talk.changed(done);
    }

    private static int rename(Talk talk, Network network, String text) {
        String name = ControllerNetworking.cleanName(text);
        return name == null ? talk.fail("networks.no_name") : update(talk, network, name, network.isPublic(), talk.text("networks.renamed", network.getName(), name));
    }

    private static int access(Talk talk, Network network, boolean isPublic) {
        if (network.isPublic() == isPublic) return talk.fail("networks.access.same", network.getName(), access(talk, network));
        return update(talk, network, network.getName(), isPublic, talk.text(isPublic ? "networks.access.public" : "networks.access.private", network.getName()));
    }

    /** Looks up a player, which can take a moment. The network may be gone by then. */
    private static int find(Talk talk, Network network, String name, FoundPlayer action) {
        MinecraftServer server = talk.source().getServer();
        PlayerLookup.find(server, name, found -> {
            if (TranspoNetworks.get(server).network(network.getId()) != network) talk.fail("networks.unknown", network.getName());
            else if (found == null) talk.fail("networks.no_player", name);
            else action.accept(talk, network, found.id(), found.name());
        });
        return 1;
    }

    private static void setOwner(Talk talk, Network network, UUID player, String name) {
        if (network.getOwner().equals(player)) {
            talk.fail("networks.owner.same", name, network.getName());
            return;
        }
        MinecraftServer server = talk.source().getServer();
        String before = network.getOwnerName();
        TranspoNetworks.get(server).setOwner(server, network, player, name);
        ControllerNetworking.sync(server);
        ControllerNetworking.syncMembers(server, network);
        talk.changed(talk.text("networks.owner", name, network.getName(), before));
    }

    private static void addMember(Talk talk, Network network, UUID player, String name) {
        MinecraftServer server = talk.source().getServer();
        if (network.isMember(player)) {
            talk.fail("networks.members.already", name, network.getName());
        } else if (!TranspoNetworks.get(server).addMember(server, network, player, name)) {
            talk.fail("networks.members.full", network.getName());
        } else {
            ControllerNetworking.sync(server);
            ControllerNetworking.syncMembers(server, network);
            talk.changed(talk.text("networks.members.added", name, network.getName()));
        }
    }

    private static int removeMember(Talk talk, Network network, String name) {
        MinecraftServer server = talk.source().getServer();
        for (Map.Entry<UUID, String> member : network.getMembers().entrySet()) {
            if (!member.getValue().equalsIgnoreCase(name)) continue;
            String removed = member.getValue();
            TranspoNetworks.get(server).removeMember(server, network, member.getKey());
            ControllerNetworking.sync(server);
            ControllerNetworking.syncMembers(server, network);
            return talk.changed(talk.text("networks.members.removed", removed, network.getName()));
        }
        return talk.fail("networks.members.unknown", name, network.getName());
    }

    private static int askDelete(Talk talk, Network network) {
        MinecraftServer server = talk.source().getServer();
        int nodes = ControllerIndex.get(server).controllers(network.getId()).size() + BatteryIndex.get(server).members(network.getId()).size();
        String command = "/transpo networks delete " + network.getId() + " confirm";
        talk.say(talk.text("networks.delete", network.getName(), nodes).withStyle(ChatFormatting.YELLOW));
        talk.say(CommandTools.run(talk.text("networks.delete.confirm", command).withStyle(ChatFormatting.RED), command, Component.literal(command)));
        return 1;
    }

    private static int delete(Talk talk, Network network) {
        MinecraftServer server = talk.source().getServer();
        TranspoNetworks.get(server).delete(server, network);
        ControllerNetworking.sync(server);
        return talk.changed(talk.text("networks.deleted", network.getName()));
    }

    private interface FoundPlayer {
        void accept(Talk talk, Network network, UUID id, String name);
    }
}
