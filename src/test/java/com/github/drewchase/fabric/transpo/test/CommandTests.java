package com.github.drewchase.fabric.transpo.test;

import com.github.drewchase.fabric.transpo.bus.BusSystem;
import com.github.drewchase.fabric.transpo.bus.FaceMode;
import com.github.drewchase.fabric.transpo.config.ConfigFile;
import com.github.drewchase.fabric.transpo.config.Settings;
import com.github.drewchase.fabric.transpo.persistence.NodeIndex;
import com.github.drewchase.fabric.transpo.persistence.TransferHistory;
import com.github.drewchase.fabric.transpo.persistence.TranspoNetworks;
import com.github.drewchase.fabric.transpo.platform.Mods;
import com.github.drewchase.fabric.transpo.portal.Portal;
import com.github.drewchase.fabric.transpo.registry.TranspoRegistries;
import com.github.drewchase.fabric.transpo.transfer.Network;
import com.github.drewchase.fabric.transpo.transfer.TransferType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Every command, by the console, by an operator, and by a player without permission. */
final class CommandTests extends TestRig {
    /** What was answered since the last command. */
    private static final List<String> SAID = new ArrayList<>();
    private static final CommandSource EAR = new CommandSource() {
        @Override
        public void /*? if >=1.19 {*/sendSystemMessage(Component text)/*?} else {*//*sendMessage(Component text, java.util.UUID sender)*//*?}*/ {
            SAID.add(text.getString());
        }

        @Override
        public boolean acceptsSuccess() {
            return true;
        }

        @Override
        public boolean acceptsFailure() {
            return true;
        }

        @Override
        public boolean shouldInformAdmins() {
            return false;
        }
    };
    private static ServerPlayer boss, member;

    private CommandTests() {
    }

    static void build() throws Exception {
        boss = PortalTests.real("boss", w, new Vec3(0, -50, 0));
        member = PortalTests.real("member", w, new Vec3(0, -50, 0));
        permissions();
        settings();
        networks();
        portals();
        storage();
        debug();
        after(120, () -> {
            server.getPlayerList().remove(boss);
            server.getPlayerList().remove(member);
        });
    }

    private static void after(int ticks, Runnable action) {
        at(now + ticks, action);
    }

    private static int run(CommandSourceStack source, String command) {
        SAID.clear();
        //? if >=26.4 {
        /*int[] result = {-1};
        server.getCommands().performPrefixedCommand(source.withSource(EAR).withCallback((success, value) -> result[0] = success ? value : -1), command);
        return result[0];
        *///?} else {
        try {
            return server.getCommands().getDispatcher().execute(command, source.withSource(EAR));
        } catch (CommandSyntaxException e) {
            SAID.add(e.getMessage());
            return -1;
        }
        //?}
    }

    /** The console may do everything. */
    static int console(String command) {
        return run(server.createCommandSourceStack(), command);
    }

    private static int operator(String command) {
        return run(Game.allow(boss.createCommandSourceStack(), true), command);
    }

    private static int stranger(String command) {
        return run(Game.allow(member.createCommandSourceStack(), false), command);
    }

    private static boolean said(String text) {
        return SAID.stream().anyMatch(line -> line.contains(text));
    }

    private static void works(String command) {
        int result = console(command);
        // A text without its translation would show as its key, and one with wrong values as its pattern.
        check("console: " + command, result > 0 && !SAID.isEmpty() && SAID.stream().noneMatch(line -> line.contains("transpo.") || line.contains("%")), result + " " + SAID);
    }

    private static void refuses(String command, String why) {
        int result = console(command);
        check("refuses: " + command, result <= 0 && said(why), result + " " + SAID);
    }

    private static void permissions() {
        Network network = net(TransferType.ITEM);
        String id = network.getId().toString();
        for (String command : new String[]{"config set limits.idle_delay 30", "config reset limits.idle_delay", "config reset all", "config reload", "networks list", "networks create item x", "networks info " + id, "networks rename " + id + " x",
                "networks owner " + id + " member", "networks access " + id + " private", "networks members add " + id + " member", "networks members remove " + id + " member", "networks delete " + id, "networks delete " + id + " confirm",
                "portals list", "portals info x", "portals tp x", "portals close x", "debug stats", "debug why", "debug why ~ ~ ~", "debug reroute", "battery get x", "battery set x 1", "history clear " + id}) {
            eq("no permission: " + command, -1, stranger("transpo " + command));
        }
        check("nothing happened", network.getName().startsWith("n") && network.isPublic() && TranspoNetworks.get(server).network(network.getId()) == network && Settings.IDLE_DELAY.get() == 20, network);
        for (String command : new String[]{"config", "config list", "config list tanks", "config get limits.idle_delay"}) check("everyone may look: " + command, stranger("transpo " + command) > 0, SAID);
    }

    private static void settings() throws Exception {
        works("transpo config");
        works("transpo config list");
        eq("lists the tanks", 4, console("transpo config list tanks"));
        refuses("transpo config list nothing", "nothing");
        works("transpo config get tanks.tier_1.capacity");
        check("shows value and range", said("= 32") && said("1000000000"), SAID);
        refuses("transpo config get tanks", "tanks");
        refuses("transpo config get client.portal_waves", "client.portal_waves");

        works("transpo config set tanks.tier_1.capacity 40");
        eq("a set value counts", 40, Settings.find("tanks.tier_1.capacity").get());
        Path file = Mods.configFolder().resolve("transpo.json5");
        check("a set value is saved", Files.readString(file).contains("\"capacity\": 40,") || Files.readString(file).contains("\"capacity\": 40 "), "");
        refuses("transpo config set tanks.tier_1.capacity 0", "1000000000");
        refuses("transpo config set tanks.tier_1.capacity many", "many");
        refuses("transpo config set tanks.tier_1.capacity 40", "40");
        refuses("transpo config set features.items 1", "1");
        works("transpo config set features.items false");
        check("a switch is off", !Settings.ITEMS.on(), "");
        works("transpo config reset features.items");
        check("and on again", Settings.ITEMS.on(), "");

        Files.writeString(file, Files.readString(file).replace("\"capacity\": 40", "\"capacity\": 50"));
        works("transpo config reload");
        check("reload lists the change", said("tanks.tier_1.capacity: 40 -> 50"), SAID);
        eq("a reloaded value counts", 50, Settings.find("tanks.tier_1.capacity").get());
        works("transpo config reload");
        String good = Files.readString(file);
        Files.writeString(file, good.replace("\"capacity\": 50", "\"capacity\": -1"));
        works("transpo config reload");
        check("reload lists corrections", said("tanks.tier_1.capacity: -1 -> 1"), SAID);
        Files.writeString(file, "{ nonsense");
        refuses("transpo config reload", "");
        eq("a broken file changes nothing", 1, Settings.find("tanks.tier_1.capacity").get());
        check("operators may change settings", operator("transpo config reset all") > 0, SAID);
        eq("everything is reset", 32, Settings.find("tanks.tier_1.capacity").get());
        Path broken = file.resolveSibling("transpo.json5.broken");
        check("the broken file is kept", Files.exists(broken) && Files.readString(broken).equals("{ nonsense"), "");
        Files.deleteIfExists(broken);
        check("and the file is whole again", ConfigFile.reload().isEmpty(), "");
        Files.writeString(file, Files.readString(file).replace("\"capacity\": 512", "\"capacity\": 513"));
        works("transpo config set tanks.tier_1.capacity 33");
        check("a change keeps what was typed into the file", Files.readString(file).contains("\"capacity\": 513") && Files.readString(file).contains("\"capacity\": 33"), "");
        eq("which counts after it is read", 512, Settings.find("tanks.tier_2.capacity").get());
        works("transpo config reload");
        eq("and then it does", 513, Settings.find("tanks.tier_2.capacity").get());
        check("back to normal", operator("transpo config reset all") > 0, SAID);
        ConfigTests.defaults(true);
    }

    private static Network named(String name) {
        return TranspoNetworks.get(server).all().stream().filter(network -> network.getName().equals(name)).findFirst().orElse(null);
    }

    private static void offers(String typed, String expected) {
        // Only operators see most of them.
        Game.operator(server, boss, true);
        List<String> offered = Game.suggestions(boss, typed);
        Game.operator(server, boss, false);
        check("offers: " + typed, offered.contains(expected), offered);
    }

    private static void networks() {
        for (int i = 0; i < 12; i++) net(TransferType.FLUID);
        refuses("transpo networks create item Console", "");
        check("creates a network", operator("transpo networks create item Far  away") > 0 && named("Far away") != null || named("Far  away") != null, SAID);
        operator("transpo networks create item Mine");
        Network mine = named("Mine");
        check("the operator owns it", mine != null && mine.getOwner().equals(boss.getUUID()) && mine.getType() == TransferType.ITEM && mine.isPublic(), mine);
        offers("transpo networks info M", "Mine");
        offers("transpo networks list owner b", "boss");
        offers("transpo networks members add Mine mem", "member");
        offers("transpo config list tan", "tanks");
        offers("transpo config get tanks.tier_1", "tanks.tier_1.capacity");
        offers("transpo config set tanks.tier_1.capacity ", "32");
        works("transpo networks list");
        check("shows pages", said("1") && SAID.size() == 12, SAID.size());
        works("transpo networks list 2");
        works("transpo networks list 9999");
        works("transpo networks list fluid");
        works("transpo networks list fluid 2");
        eq("lists by owner", TranspoNetworks.get(server).all().stream().filter(network -> network.getOwnerName().equals("boss")).count(), console("transpo networks list owner BOSS"));
        works("transpo networks list item owner boss 1");
        refuses("transpo networks list 0", "0");
        works("transpo networks info mine");
        check("shows the owner", said("boss"), SAID);
        works("transpo networks info " + mine.getId());
        refuses("transpo networks info nobody", "nobody");
        operator("transpo networks create energy Mine");
        refuses("transpo networks info Mine", "Mine");
        check("two of a name are listed", SAID.size() == 3, SAID);
        works("transpo networks rename " + mine.getId() + " Our items");
        eqText("renamed", "Our items", mine.getName());
        works("transpo networks info \"our items\"");
        works("transpo networks access " + mine.getId() + " private");
        check("private now", !mine.isPublic(), "");
        refuses("transpo networks access " + mine.getId() + " private", "Our items");
        works("transpo networks members add " + mine.getId() + " member");
        check("a member", mine.isMember(member.getUUID()), mine.getMembers());
        refusesLater("transpo networks members add " + mine.getId() + " member", "member");
        works("transpo networks members remove " + mine.getId() + " MEMBER");
        check("no member", !mine.getMembers().containsKey(member.getUUID()), mine.getMembers());
        refuses("transpo networks members remove " + mine.getId() + " member", "member");
        works("transpo networks owner " + mine.getId() + " member");
        check("a new owner", mine.getOwner().equals(member.getUUID()) && mine.getOwnerName().equals("member") && mine.getMembers().containsKey(boss.getUUID()), mine.getMembers());
        works("transpo networks delete " + mine.getId());
        check("deleting asks first", TranspoNetworks.get(server).network(mine.getId()) == mine, "");
        works("transpo networks delete " + mine.getId() + " confirm");
        check("deleted", TranspoNetworks.get(server).network(mine.getId()) == null, "");
    }

    private static void eqText(String name, String want, String got) {
        check(name, want.equals(got), got);
    }

    /** For answers that come after the command, so it cannot know yet that it fails. */
    private static void refusesLater(String command, String why) {
        console(command);
        check("refuses: " + command, said(why), SAID);
    }

    private static void portals() {
        Portal portal = PortalTests.std(w, next().offset(6, 0, 6), Axis.X), other = PortalTests.std(w, next().offset(6, 0, 6), Axis.X);
        PortalTests.fill(portal);
        Network network = net(TransferType.ENTITY);
        PortalTests.link(portal, network);
        PortalTests.link(other, network);
        NodeIndex.get(server).rename(portal.controller(), "Command Hub");
        works("transpo portals list");
        works("transpo portals list 1");
        works("transpo portals info \"command hub\"");
        check("shows energy and destination", said("100000") && said(network.getName()), SAID);
        String place = "\"" + portal.controller().dimension().location() + " " + portal.controller().pos().getX() + " " + portal.controller().pos().getY() + " " + portal.controller().pos().getZ() + "\"";
        works("transpo portals info " + place);
        refuses("transpo portals info nowhere", "nowhere");
        refuses("transpo portals info \"\"", "");
        refuses("transpo portals tp \"command hub\"", "");
        check("teleports", operator("transpo portals tp \"command hub\"") > 0, SAID);
        // Without a finished portal, and with a block above it. There is a floor in the east only.
        BlockPos lone = next().offset(4, 0, 4);
        w.setBlockAndUpdate(lone, TranspoRegistries.ENTITY_PORTAL_CONTROLLER.defaultBlockState());
        w.setBlockAndUpdate(lone.above(), Blocks.STONE.defaultBlockState());
        w.setBlockAndUpdate(lone.east().below(), Blocks.STONE.defaultBlockState());
        NodeIndex.get(server).rename(GlobalPos.of(w.dimension(), lone), "Lone Gate");
        after(8, () -> {
            boss.fallDistance = 50;
            check("teleports to a portal that is not finished", operator("transpo portals tp \"lone gate\"") > 0, SAID);
            check("arrives beside it, not inside a block", boss.blockPosition().equals(lone.east()) && w.noCollision(boss), boss.position());
            check("and does not fall for what was before", boss.fallDistance == 0, boss.fallDistance);
        });
        after(5, () -> {
            check("arrives at the portal", PortalTests.near(boss, portal), boss.position());
            works("transpo portals close \"command hub\"");
            check("closed", portal.shape() == null, "");
            refuses("transpo portals close \"command hub\"", "");
            works("transpo portals info \"command hub\"");
            // Its energy stays in the module.
            PortalTests.sys().form(w, portal);
            check("it can form again, with its energy", portal.shape() != null && PortalTests.mod(portal).getAmount() == 100_000, portal.shape());
        });
    }

    private static void storage() {
        Network network = net(TransferType.ENERGY), empty = net(TransferType.ENERGY);
        BatteryTests.bat(next(), 1, 5_000, network);
        String id = network.getId().toString();
        works("transpo battery get " + id);
        check("shows the energy", said("5000") && said("1000000"), SAID);
        works("transpo battery set " + id + " 700000");
        eq("sets the energy", 700_000, BatteryTests.pool(network));
        refuses("transpo battery set " + id + " 1000001", "1000000");
        refuses("transpo battery set " + id + " -1", "-1");
        eq("stays the same", 700_000, BatteryTests.pool(network));
        refuses("transpo battery get " + empty.getId(), empty.getName());
        TransferHistory.get(server).recordOutput(network.getId(), 100);
        eq("something moved", 0, TransferHistory.get(server).ticksSinceTransfer(network.getId()));
        works("transpo history clear " + id);
        eq("forgets the past", -1, TransferHistory.get(server).ticksSinceTransfer(network.getId()));
    }

    private static void debug() {
        BlockPos pos = next();
        w.setBlockAndUpdate(pos, Blocks.CHEST.defaultBlockState());
        w.setBlockAndUpdate(pos.east(), TranspoRegistries.ITEM_TRANSFER_BUSES.get(3).defaultBlockState());
        works("transpo debug stats");
        String why = "transpo debug why " + pos.getX() + " " + pos.getY() + " " + pos.getZ();
        refuses(why, "");
        String bus = "transpo debug why " + (pos.getX() + 1) + " " + pos.getY() + " " + pos.getZ();
        works(bus);
        check("nothing pulls", said(ConfigFile.text("commands.transpo.debug.why.none_pulls")), SAID);
        mode(w, pos.east(), Direction.WEST, FaceMode.PULL);
        works(bus);
        check("nothing in the chest", said(ConfigFile.text("commands.transpo.debug.why.empty")), SAID);
        ((Container) w.getBlockEntity(pos)).setItem(0, new ItemStack(Items.COBBLESTONE, 64));
        works(bus);
        check("nowhere to go", said(ConfigFile.text("commands.transpo.debug.why.no_target")), SAID);
        w.setBlockAndUpdate(pos.east(2), Blocks.CHEST.defaultBlockState());
        mode(w, pos.east(), Direction.EAST, FaceMode.PUSH);
        console(bus);
        check("ready", !said(ConfigFile.text("commands.transpo.debug.why.no_target")) && !said(ConfigFile.text("commands.transpo.debug.why.empty")), SAID);
        refuses("transpo debug why", "");
        Game.teleport(member, w, pos.getX() + 1.5, pos.getY() + 1, pos.getZ() + .5, 0);
        after(10, () -> {
            works("transpo debug reroute");
            eq("all routes are forgotten", 0, BusSystem.get(server).stats().routes());
            ((Container) w.getBlockEntity(pos)).setItem(0, new ItemStack(Items.COBBLESTONE, 64));
        });
        after(60, () -> {
            check("routes are found again", BusSystem.get(server).stats().routes() > 0, "");
            eq("and items still move", 128, ((Container) w.getBlockEntity(pos.east(2))).countItem(Items.COBBLESTONE));
        });
    }
}
