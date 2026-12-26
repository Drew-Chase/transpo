package com.github.drewchase.fabric.transpo.test;

import com.github.drewchase.fabric.transpo.block.entity.EntityPortalPowerModuleBlockEntity;
import com.github.drewchase.fabric.transpo.block.PumpBlock;
import com.github.drewchase.fabric.transpo.bus.BusSystem;
import com.github.drewchase.fabric.transpo.client.render.PortalWaitEffect;
import com.github.drewchase.fabric.transpo.client.screen.ConfigScreen;
import com.github.drewchase.fabric.transpo.config.Setting;
import com.github.drewchase.fabric.transpo.config.Settings;
import com.github.drewchase.fabric.transpo.bus.FaceMode;
import com.github.drewchase.fabric.transpo.persistence.BatteryIndex;
import com.github.drewchase.fabric.transpo.persistence.NodeIndex;
import com.github.drewchase.fabric.transpo.persistence.PortalIndex;
import com.github.drewchase.fabric.transpo.persistence.TransferHistory;
import com.github.drewchase.fabric.transpo.persistence.TranspoNetworks;
import com.github.drewchase.fabric.transpo.portal.PortalShape;
import com.github.drewchase.fabric.transpo.portal.PortalSystem;
import com.github.drewchase.fabric.transpo.registry.TranspoRegistries;
import com.github.drewchase.fabric.transpo.transfer.Network;
import com.github.drewchase.fabric.transpo.transfer.TransferType;
import com.github.drewchase.fabric.transpo.block.NetworkControllerBlock;
import com.github.drewchase.fabric.transpo.block.entity.NetworkBatteryBlockEntity;
import com.github.drewchase.fabric.transpo.block.entity.NetworkLinked;
import com.github.drewchase.fabric.transpo.block.entity.DebugBlockEntity;
import com.github.drewchase.fabric.transpo.block.entity.DebugChannel.Mode;
import com.github.drewchase.fabric.transpo.block.entity.PumpBlockEntity;
import com.github.drewchase.fabric.transpo.block.entity.TankBlockEntity;
import com.github.drewchase.fabric.transpo.bus.BusGraph;
import com.github.drewchase.fabric.transpo.storage.FluidKey;
import com.github.drewchase.fabric.transpo.storage.FluidStorage;
import com.github.drewchase.fabric.transpo.storage.Transaction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

import java.util.Map;
import java.util.stream.Stream;

/** Opens every screen, tab and dialog, and takes a picture of each. */
final class ClientSteps {
    private static final BlockPos ITEM = new BlockPos(2, -60, 2);
    private static final BlockPos UNIVERSAL = new BlockPos(0, -60, 3);
    private static final BlockPos BATTERY = new BlockPos(-2, -60, 2);
    private static final BlockPos BUS = new BlockPos(3, -60, 0);
    private static final BlockPos CABLE = new BlockPos(3, -60, -2);
    private static final BlockPos PUMP = new BlockPos(-3, -60, 0);
    private static final BlockPos GENERATOR = new BlockPos(0, -60, -3);
    private static final BlockPos DEBUG = new BlockPos(20, -60, -20);
    private static final BlockPos PORTAL = new BlockPos(20, -59, 2);
    private static final BlockPos OTHER_PORTAL = new BlockPos(26, -59, 2);

    private ClientSteps() {
    }

    private static final BlockPos SIDEWAYS_PUMP = new BlockPos(-40, -59, 9);
    private static final BlockPos OLD_LINE = new BlockPos(-40, -59, -1);

    /** Lines along all axes, for the texture on their sides, and each tier beside each other one. */
    private static final BlockPos LINES = new BlockPos(-60, -60, 0);
    /** Four tiers of joined batteries, from west to east. */
    private static final BlockPos BATTERIES = new BlockPos(60, -60, -40);
    /** Where the switch between the measures starts in the statistics of the universal controller. */
    private static final int SWITCH = 114;

    /** Its settings arrive on the server as they are clicked and typed. */
    private static void debugBlock(TestClient test) {
        int width = 236, height = 182;
        test.commands("tp @a 20.5 -60 -17.5 180 25");
        test.pause(40);
        test.shot("world_debug_block");
        test.use(DEBUG).shot("debug_block");
        test.click(width, height, 161, 35);
        test.type(width, height, 194, 53, "50");
        test.click(width, height, 161, 87);
        test.click(width, height, 205, 139);
        test.expect("the debug block takes clicks and text", server -> debug(server).energy().mode() == Mode.MAKE && debug(server).energy().limit() == 100_050 && debug(server).items().mode() == Mode.MAKE
                && debug(server).fluid().mode() == Mode.DELETE && debug(server).fluid().resource() == null);
        test.shot("debug_block_set");
        test.click(width, height, 60, 105).shot("debug_block_items");
        test.click(224, 184, 165, 168);
        test.click(width, height, 60, 157).shot("debug_block_fluids");
        test.click(224, 184, 165, 168);
        test.expect("the debug block takes the fluid that was picked", server -> debug(server).fluid().resource() != null);
        test.shot("debug_block_picked");
        test.click(width, height, 115, 157);
        test.expect("and forgets it again", server -> debug(server).fluid().resource() == null && debug(server).fluid().mode() == Mode.DELETE);
        test.escape();
        test.commands("tp @a 0.5 -60 0.5 0 10");
        test.pause(20);
    }

    private static DebugBlockEntity debug(MinecraftServer server) {
        return (DebugBlockEntity) server.overworld().getBlockEntity(DEBUG);
    }

    static void script(TestClient test) {
        test.server(ClientSteps::build);
        test.commands("tp @a 0.5 -60 0.5 0 10");
        test.pause(60);
        switch (System.getProperty("transpo.part", "")) {
            case "items" -> items(test);
            case "blocks" -> blocks(test);
            case "portals" -> {
                hands(test);
                fluids(test);
                portals(test);
            }
            default -> {
                items(test);
                blocks(test);
                hands(test);
                fluids(test);
                portals(test);
            }
        }
    }

    private static void items(TestClient test) {
        // Item controller: empty, a new network, the list and every dialog.
        int w = 320, h = 208;
        test.use(ITEM).shot("item_empty");
        test.click(w, h, 100, 160).shot("item_create");
        test.escape().escape();
        test.server(ClientSteps::networks);
        test.use(ITEM).shot("item_list");
        test.click(w, h, 60, 98).shot("item_selected");
        test.click(w, h, 290, 174).shot("item_edit");
        test.click(224, 184, 180, 141).shot("item_players");
        test.escape().click(w, h, 290, 174).click(224, 184, 110, 168).shot("item_delete");
        test.escape().click(w, h, 290, 174).click(224, 184, 207, 78).shot("item_icons");
        // Back to the edit dialog, then out of it.
        test.escape().escape();
        test.type(w, h, 60, 52, "main").shot("item_search");
        test.click(w, h, 100, -6).shot("item_nodes");
        test.click(w, h, 160, -6).shot("item_statistics");
        test.escape();

        test.scale(4);
        test.use(ITEM).shot("item_scale4");
        test.escape();
        test.scale(2);
        settings(test);
    }

    /** The settings, opened by the command and by the list of mods. */
    private static void settings(TestClient test) {
        int w = 430, h = 270;
        test.commands("execute as @a run transpo config");
        test.shot("settings");
        test.click(w, h, 40, 48).shot("settings_tiers");
        test.type(w, h, 330, 12, "tier 5").shot("settings_search");
        test.escape();
        test.commands("execute as @a run transpo config");
        test.type(w, h, 330, 12, "capacity void").shot("settings_one");

        // Another computer decides, as on a server.
        test.escape();
        Setting amount = Settings.find("item_buses.tier_1.amount");
        test.show(() -> Settings.useServer(Map.of(amount, 5L)));
        test.commands("execute as @a run transpo config");
        test.click(w, h, 40, 48).shot("settings_server");
        test.sees("the values of a server count", client -> amount.get() == 5);
        test.show(Settings::leaveServer);
        test.sees("the own values return", client -> amount.get() == 1);
        test.escape();

        test.show(() -> {
            if (ClientPlatform.hasModList()) TestClient.open(ClientPlatform.settings(null));
        });
        test.sees("the list of mods opens the settings", client -> client.screen instanceof ConfigScreen || !ClientPlatform.hasModList());
        test.escape();
        test.scale(4);
        test.commands("execute as @a run transpo config");
        test.shot("settings_scale4");
        test.escape();
        test.scale(2);
    }

    private static void blocks(TestClient test) {
        test.server(ClientSteps::networks);
        test.use(UNIVERSAL).shot("universal");
        test.click(340, 206, 60, 80).shot("universal_selected");
        test.escape();
        test.use(BATTERY).shot("battery");
        test.click(320, 208, 60, 85).shot("battery_none");
        test.escape();
        test.server(ClientSteps::charge);
        test.use(BATTERY).shot("battery_linked");
        test.escape();
        batteries(test);
        test.use(UNIVERSAL).click(340, 206, 90, 35).shot("universal_energy");
        statistics(test);
        test.escape();
        test.scale(4);
        test.use(UNIVERSAL).click(340, 206, 90, 35);
        test.click(340, 206, 260, 155).click(340, 206, 160, -6).shot("energy_input_scale4");
        test.escape();
        test.scale(2);
        test.hold("transpo:wireless_universal_controller").useItem().shot("wireless_universal");
        test.escape();
        test.hold("transpo:wireless_item_controller").useItem().shot("wireless_item");
        test.escape();
        test.hold("transpo:filter_mesh").useItem().shot("filter");
        test.escape();
        test.hold("air");

        test.use(BUS).shot("bus");
        test.click(236, 211, 199, 16).shot("bus_access");
        test.escape().escape();
        test.use(CABLE).shot("cable");
        test.escape();
        test.use(PUMP).shot("pump");
        test.escape();
        test.use(GENERATOR).shot("void_generator");
        test.escape();
        debugBlock(test);

        test.commands("tp @a 1 -57 -9 -15 28");
        test.pause(40);
        test.shot("world_blocks");
        test.commands("tp @a -16.5 -60 -6 0 0");
        test.pause(40);
        test.shot("world_buses");
        test.commands("tp @a -14 -60 1.5 150 -10");
        test.pause(20);
        test.shot("world_buses_back");

        test.commands("tp @a -56.5 -57 -6 0 28");
        test.pause(40);
        test.shot("world_lines");
        test.commands("tp @a -56.5 -58.5 9.5 180 25");
        test.pause(20);
        test.shot("world_lines_back");
        test.commands("tp @a -73 -60 -4 0 -2");
        test.pause(40);
        test.shot("world_tiers");
        test.commands("tp @a -81 -60 3 -100 -8");
        test.pause(20);
        test.shot("world_tiers_side");

        // The three kinds of the fifth tier, as crossings, straight pipes and ends.
        test.commands("tp @a -28.5 -60 -9 0 -6");
        test.pause(40);
        test.shot("world_tier_5");

        // What only shows while the player does something: a pump's area, and the choice of a new tier.
        test.commands("tp @a -42.0 -60 7.5 -45 -3");
        test.sneak(true).pause(40);
        test.shot("world_pump_area");
        test.sneak(false);
        test.commands("tp @a -42.0 -60 -2.5 -51.3 -4");
        test.hold("transpo:item_transfer_bus_tier_3").sneak(true).pause(20);
        test.shot("world_conversion");
        test.sneak(false);
        test.hold("air");
    }

    /** What an energy network has besides the others: what goes in, what comes out and what stays. */
    private static void statistics(TestClient test) {
        int w = 340, h = 206;
        test.click(w, h, 260, 155).click(w, h, 160, -6).shot("energy_input");
        test.click(w, h, SWITCH + 57, 11).shot("energy_output");
        test.click(w, h, SWITCH + 95, 11).shot("energy_stored");
        test.click(w, h, SWITCH + 57, 11);
    }

    private static void portals(TestClient test) {
        test.server(ClientSteps::networks);
        test.commands("tp @a 21 -60 0.5 0 10");
        test.pause(20);
        BlockPos controller = shape(PORTAL).frame().get(1);
        test.use(controller).shot("portal");
        test.click(320, 234, 157, 13).shot("portal_settings");
        test.escape().click(320, 234, 276, 53).shot("portal_types");
        test.escape().click(320, 234, 134, 13).shot("portal_picking");
        test.click(320, 234, 100, -6).shot("portal_nodes");
        test.escape();

        test.commands("tp @a 23 -58 -5 0 10");
        test.pause(40);
        test.shot("world_portals");
        test.show(() -> PortalWaitEffect.show(40)).pause(24);
        test.shot("world_portal_waves");
    }

    private static BlockPos hand(int index) {
        return new BlockPos(-20 + 4 * index, -60, 30);
    }

    /** Clicks blocks with something in the hand. What the block does not take must not end up next to it. */
    private static void hands(TestClient test) {
        test.server(server -> {
            ServerLevel level = server.overworld();
            Block[] blocks = {TranspoRegistries.TANKS.get(0), TranspoRegistries.PUMPS.get(0), TranspoRegistries.ITEM_NETWORK_CONTROLLER_BLOCK, TranspoRegistries.UNIVERSAL_CONTROLLER, TranspoRegistries.NETWORK_BATTERIES.get(0), TranspoRegistries.VOID_GENERATOR};
            for (int i = 0; i < blocks.length; i++) level.setBlockAndUpdate(hand(i), blocks[i].defaultBlockState());
            for (int i = 6; i < 8; i++) {
                level.setBlockAndUpdate(hand(i).south(), Blocks.CHEST.defaultBlockState());
                place(level, hand(i), TranspoRegistries.ITEM_TRANSFER_BUSES.get(0));
            }
        });
        test.hold("minecraft:water_bucket").press(hand(0));
        test.expect("water bucket fills a tank", server -> amount(server.overworld()) == FluidStorage.BUCKET);
        test.expect("water stays out of the world", server -> dry(server, hand(0)));
        test.sees("the client knows what is in the tank", client -> amount(client.level) == FluidStorage.BUCKET && client.screen == null);
        test.hold("minecraft:bucket").press(hand(0));
        test.expect("empty bucket empties a tank", server -> amount(server.overworld()) == 0);
        test.hold("air").press(hand(0));
        test.sees("a tank has no screen", client -> client.screen == null);
        test.hold("minecraft:water_bucket").press(hand(1));
        test.sees("a pump takes the bucket instead of opening", client -> client.screen == null);
        test.expect("a pump spills nothing", server -> dry(server, hand(1)));
        String[] names = {"item controller", "universal controller", "battery", "void generator", "bus"};
        for (int i = 0; i < names.length; i++) {
            String name = names[i];
            BlockPos pos = hand(2 + i);
            test.hold("minecraft:water_bucket");
            // Buses take water themselves.
            if (i == 4) test.hold("minecraft:lava_bucket");
            test.press(pos).sees(name + " opens with a bucket in the hand", client -> client.screen != null);
            test.escape();
            test.expect(name + " spills nothing", server -> dry(server, pos));
        }
        BlockPos bus = hand(7);
        test.hold("transpo:wrench").press(bus);
        test.expect("wrench changes a bus", server -> sides(server, bus).anyMatch(mode -> mode != FaceMode.IGNORE));
        test.sees("wrench opens nothing", client -> client.screen == null);
        test.hold("transpo:filter_mesh").sneak(true).press(bus);
        test.expect("filter mesh attaches", server -> BusSystem.get(server).filter(server.overworld(), bus) != null);
        test.hold("transpo:item_transfer_bus_tier_3").press(bus);
        test.expect("holding a better bus upgrades", server -> server.overworld().getBlockState(bus).is(TranspoRegistries.ITEM_TRANSFER_BUSES.get(2)));
        test.sneak(false);
        test.hold("minecraft:water_bucket").press(bus);
        test.expect("a bus takes water in itself", server -> server.overworld().getFluidState(bus).isSource());
        test.hold("minecraft:stone").press(hand(0));
        test.expect("blocks can be placed on a tank", server -> server.overworld().getBlockState(hand(0).north()).is(Blocks.STONE));
        test.hold("air");
    }

    private static boolean dry(MinecraftServer server, BlockPos pos) {
        for (Direction side : Direction.values()) if (!server.overworld().getFluidState(pos.relative(side)).isEmpty()) return false;
        return true;
    }

    private static long amount(net.minecraft.world.level.Level level) {
        return level.getBlockEntity(hand(0)) instanceof TankBlockEntity tank ? tank.amount() : -1;
    }

    private static Stream<FaceMode> sides(MinecraftServer server, BlockPos pos) {
        int node = BusSystem.get(server).graph(server.overworld()).node(pos.asLong());
        return Stream.of(Direction.values()).map(side -> BusGraph.mode(node, side));
    }

    /** Fluids in tanks and in the gauge of a pump, and the items in linked controllers. */
    private static void fluids(TestClient test) {
        BlockPos pump = new BlockPos(30, -60, 30);
        test.server(server -> {
            ServerLevel level = server.overworld();
            tank(level, 0, 0, 0, Fluids.WATER, 1);
            tank(level, 2, 0, 1, Fluids.LAVA, 0.7);
            for (int i = 0; i < 4; i++) tank(level, 4 + i % 2, i / 2, 2, Fluids.WATER, i / 2 == 0 ? 1 : 0.5);
            for (int i = 0; i < 2; i++) tank(level, 7, i, 3, Fluids.LAVA, i == 0 ? 1 : 0.3);
            Item[] icons = {Items.REDSTONE_BLOCK, Items.EMERALD_BLOCK, Items.GOLD_BLOCK};
            for (int i = 0; i < icons.length; i++) {
                BlockPos pos = new BlockPos(20 + 2 * i, -60, 40);
                level.setBlockAndUpdate(pos, TranspoRegistries.ITEM_NETWORK_CONTROLLER_BLOCK.defaultBlockState());
                NetworkControllerBlock.link(level, pos, add(server, TransferType.ITEM, "Shown " + i, icons[i], DyeColor.WHITE, true), server.getPlayerList().getPlayers().get(0));
            }
            for (BlockPos pos : BlockPos.betweenClosed(pump.offset(-1, -1, -1), pump.offset(1, -1, 1))) level.setBlockAndUpdate(pos, Blocks.WATER.defaultBlockState());
            level.setBlockAndUpdate(pump, TranspoRegistries.PUMPS.get(0).defaultBlockState());
            try (Transaction transaction = Transaction.openOuter()) {
                ((PumpBlockEntity) level.getBlockEntity(pump)).energy(Direction.UP).insert(1000, transaction);
                transaction.commit();
            }
        });
        test.commands("tp @a 4 -60 36.5 0 0");
        test.pause(40);
        test.shot("world_tanks");
        test.commands("tp @a 22.5 -60 37.5 0 25");
        test.pause(20);
        test.shot("world_controllers");
        test.commands("tp @a 30.5 -60 27.5 0 20");
        test.sees("a pump fills up", client -> client.player.getX() > 30);
        test.pause(150);
        test.use(pump).shot("pump_filled");
        test.escape();
    }

    private static void tank(ServerLevel level, int x, int y, int tier, Fluid fluid, double part) {
        BlockPos pos = new BlockPos(x, -60 + y, 40);
        place(level, pos, TranspoRegistries.TANKS.get(tier));
        var storage = ((TankBlockEntity) level.getBlockEntity(pos)).storage();
        try (Transaction transaction = Transaction.openOuter()) {
            storage.insert(FluidKey.of(fluid), (long) (storage.getCapacity() * part), transaction);
            transaction.commit();
        }
    }

    private static PortalShape shape(BlockPos min) {
        return new PortalShape(Axis.Z, min, 2, 3, min, null, null);
    }

    private static void build(MinecraftServer server) {
        ServerLevel level = server.overworld();
        level.setBlockAndUpdate(ITEM, TranspoRegistries.ITEM_NETWORK_CONTROLLER_BLOCK.defaultBlockState());
        level.setBlockAndUpdate(UNIVERSAL, TranspoRegistries.UNIVERSAL_CONTROLLER.defaultBlockState());
        level.setBlockAndUpdate(BATTERY, TranspoRegistries.NETWORK_BATTERIES.get(1).defaultBlockState());
        level.setBlockAndUpdate(BUS.east(), Blocks.CHEST.defaultBlockState());
        place(level, BUS, TranspoRegistries.ITEM_TRANSFER_BUSES.get(1));
        place(level, BUS.above(), TranspoRegistries.ITEM_TRANSFER_BUSES.get(2));
        level.setBlockAndUpdate(CABLE.east(), TranspoRegistries.ENERGY_NETWORK_CONTROLLER_BLOCK.defaultBlockState());
        place(level, CABLE, TranspoRegistries.ENERGY_CABLES.get(0));
        level.setBlockAndUpdate(PUMP, TranspoRegistries.PUMPS.get(2).defaultBlockState());
        level.setBlockAndUpdate(DEBUG, TranspoRegistries.DEBUG_BLOCK.defaultBlockState());
        level.setBlockAndUpdate(GENERATOR, TranspoRegistries.VOID_GENERATOR.defaultBlockState());
        for (int i = 0; i < 4; i++) {
            BlockPos tank = new BlockPos(-6 + 2 * i, -60, 8);
            place(level, tank, TranspoRegistries.TANKS.get(i));
            place(level, tank.above(), TranspoRegistries.TANKS.get(i));
        }
        // Buses with all six sides in use, next to storages that hide little.
        FaceMode[] modes = {FaceMode.PULL, FaceMode.PUSH, FaceMode.PUSH, FaceMode.PULL, FaceMode.PUSH, FaceMode.PULL};
        for (int i = 0; i < 3; i++) {
            BlockPos bus = new BlockPos(-20 + 3 * i, -58, -2);
            place(level, bus, TranspoRegistries.ITEM_TRANSFER_BUSES.get(i));
            for (Direction side : Direction.values()) {
                level.setBlockAndUpdate(bus.relative(side), Blocks.BREWING_STAND.defaultBlockState());
                BusSystem.get(server).setMode(level, bus, side, modes[side.ordinal()]);
            }
        }
        Block[] fifth = {TranspoRegistries.ITEM_TRANSFER_BUSES.get(4), TranspoRegistries.FLUID_TRANSFER_BUSES.get(4), TranspoRegistries.ENERGY_CABLES.get(4)};
        Block[] ends = {Blocks.CHEST, TranspoRegistries.TANKS.get(3), TranspoRegistries.VOID_GENERATOR};
        for (int i = 0; i < 3; i++) {
            BlockPos start = new BlockPos(-32, -60 + 2 * i, -1);
            level.setBlockAndUpdate(start, ends[i].defaultBlockState());
            level.setBlockAndUpdate(start.east(6), ends[i].defaultBlockState());
            for (int x = 1; x < 6; x++) place(level, start.east(x), fifth[i]);
            place(level, start.east(3).north(), fifth[i]);
            BusSystem.get(server).setMode(level, start.east(), Direction.WEST, FaceMode.PULL);
            BusSystem.get(server).setMode(level, start.east(5), Direction.EAST, FaceMode.PUSH);
        }
        Block[][] kinds = {TranspoRegistries.ITEM_TRANSFER_BUSES.toArray(Block[]::new), TranspoRegistries.FLUID_TRANSFER_BUSES.toArray(Block[]::new), TranspoRegistries.ENERGY_CABLES.toArray(Block[]::new)};
        for (int i = 0; i < 3; i++) {
            BlockPos corner = LINES.east(3 * i);
            for (int j = 0; j < 4; j++) {
                place(level, corner.south(j), kinds[i][3]);
                if (j > 0) place(level, corner.above(j), kinds[i][3]);
            }
            for (int j = 1; j < 3; j++) place(level, corner.south(5).east(j - 1), kinds[i][3]);
            // One line with all tiers, and back, so that every step up and down in size shows.
            int[] tiers = {0, 1, 2, 3, 4, 0, 2, 4, 1, 3, 0};
            for (int j = 0; j < tiers.length; j++) place(level, new BlockPos(-78 + j, -60 + 2 * i, 2), kinds[i][tiers[j]]);
        }
        level.setBlockAndUpdate(SIDEWAYS_PUMP, TranspoRegistries.PUMPS.get(0).defaultBlockState().setValue(PumpBlock.FACING, Direction.SOUTH));
        for (int i = 0; i < 3; i++) place(level, OLD_LINE.above(i), TranspoRegistries.ITEM_TRANSFER_BUSES.get(0));
        portal(level, PORTAL, DyeColor.CYAN, 42_100);
        portal(level, OTHER_PORTAL, DyeColor.RED, 76_000);
        PortalSystem.get(server);
    }

    private static void place(ServerLevel level, BlockPos pos, Block block) {
        level.setBlockAndUpdate(pos, Block.updateFromNeighbourShapes(block.defaultBlockState(), level, pos));
    }

    private static void portal(ServerLevel level, BlockPos min, DyeColor color, long energy) {
        var frame = shape(min).frame();
        for (BlockPos pos : frame) level.setBlockAndUpdate(pos, TranspoRegistries.ENTITY_PORTAL_FRAME.defaultBlockState());
        level.setBlockAndUpdate(frame.get(3), TranspoRegistries.ENTITY_PORTAL_POWER_MODULE.defaultBlockState());
        level.setBlockAndUpdate(frame.get(1), TranspoRegistries.ENTITY_PORTAL_CONTROLLER.defaultBlockState());
        ((EntityPortalPowerModuleBlockEntity) level.getBlockEntity(frame.get(3))).energy().load(energy);
        var portal = PortalIndex.get(level.getServer()).portal(GlobalPos.of(level.dimension(), frame.get(1)));
        PortalSystem.get(level.getServer()).form(level, portal);
        portal.setColor(color);
        PortalSystem.get(level.getServer()).changed(portal);
    }

    /** Joined batteries of each tier in several shapes, their screen, their node, and the choice of an upgrade. */
    private static void batteries(TestClient test) {
        test.server(server -> {
            ServerLevel level = server.overworld();
            double[] fills = {0.3, 0.6, 1, 0.45};
            for (int tier = 0; tier < 4; tier++) {
                BlockPos corner = BATTERIES.east(5 * tier);
                Block block = TranspoRegistries.NETWORK_BATTERIES.get(tier);
                // A wall, an L that is two high, and one alone.
                for (int i = 0; i < 9; i++) level.setBlockAndUpdate(corner.offset(i % 3, i / 3, 0), block.defaultBlockState());
                for (int i = 0; i < 2; i++) for (BlockPos pos : new BlockPos[]{corner.south(4), corner.south(4).east(), corner.south(5), corner.south(4).east(2)}) level.setBlockAndUpdate(pos.above(i), block.defaultBlockState());
                level.setBlockAndUpdate(corner.south(6).east(2), block.defaultBlockState());
                for (BlockPos pos : new BlockPos[]{corner, corner.south(4), corner.south(6).east(2)}) {
                    var battery = (NetworkBatteryBlockEntity) level.getBlockEntity(pos);
                    BatteryIndex.get(server).fill(GlobalPos.of(level.dimension(), pos), (long) (battery.group().capacity() * fills[tier]));
                    battery.refreshAll();
                }
            }
        });
        test.commands("tp @a " + (BATTERIES.getX() + 9.5) + " -58 " + (BATTERIES.getZ() + 15.5) + " 180 12");
        test.pause(40);
        test.shot("world_batteries");
        // Something to stand on, to see them from above.
        test.commands("setblock " + (BATTERIES.getX() + 9) + " -55 " + (BATTERIES.getZ() + 14) + " barrier", "tp @a " + (BATTERIES.getX() + 9.5) + " -54 " + (BATTERIES.getZ() + 14.5) + " 180 32");
        test.pause(20);
        test.shot("world_batteries_above");
        test.commands("tp @a " + (BATTERIES.getX() + 1.5) + " -60 " + (BATTERIES.getZ() - 3.5) + " 0 0");
        test.pause(20);
        test.shot("world_batteries_near");
        test.use(BATTERIES.offset(1, 1, 0)).shot("battery_joined");
        test.escape();
        test.server(server -> {
            Network power = TranspoNetworks.get(server).all().stream().filter(network -> network.getName().equals("Base Power")).findFirst().orElseThrow();
            ((NetworkLinked) server.overworld().getBlockEntity(BATTERIES)).link(power, server.getPlayerList().getPlayers().get(0));
        });
        test.use(BATTERIES.offset(2, 2, 0)).click(320, 208, 100, -6).shot("battery_nodes");
        test.escape();
        test.expect("linking one battery links all", server -> BatteryIndex.get(server).group(GlobalPos.of(server.overworld().dimension(), BATTERIES.offset(2, 2, 0))).network() != null);
        test.server(server -> {
            var battery = (NetworkLinked) server.overworld().getBlockEntity(BATTERIES);
            battery.unlink(TransferType.ENERGY);
        });
        test.hold("transpo:network_battery_tier_2").sneak(true);
        test.commands("tp @a " + (BATTERIES.getX() + 0.5) + " -60 " + (BATTERIES.getZ() - 1.5) + " 0 21");
        test.pause(20);
        test.shot("world_battery_conversion");
        test.press(BATTERIES);
        test.expect("a battery changes its tier in place", server -> server.overworld().getBlockState(BATTERIES).is(TranspoRegistries.NETWORK_BATTERIES.get(1)) && server.overworld().getBlockState(BATTERIES.east()).is(TranspoRegistries.NETWORK_BATTERIES.get(0)));
        BlockPos tank = new BlockPos(-6, -60, 8);
        test.hold("transpo:fluid_tank_tier_2").press(tank);
        test.expect("a tank changes its tier in place", server -> server.overworld().getBlockState(tank).is(TranspoRegistries.TANKS.get(1)) && server.overworld().getBlockState(tank.above()).is(TranspoRegistries.TANKS.get(0)));
        test.sneak(false).hold("air");
        test.server(server -> {
            place(server.overworld(), tank, TranspoRegistries.TANKS.get(0));
            server.overworld().setBlockAndUpdate(BATTERIES, TranspoRegistries.NETWORK_BATTERIES.get(0).defaultBlockState());
        });
        test.commands("tp @a 0.5 -60 0.5 0 10");
        test.pause(40);
    }

    private static void networks(MinecraftServer server) {
        add(server, TransferType.ITEM, "Main Storage", Items.CHEST, DyeColor.BLUE, true);
        add(server, TransferType.ITEM, "Main Smelter", Items.BLAST_FURNACE, DyeColor.ORANGE, false);
        add(server, TransferType.ITEM, "Farm", Items.WHEAT, DyeColor.GREEN, true);
        add(server, TransferType.FLUID, "Water", Items.WATER_BUCKET, DyeColor.CYAN, true);
        add(server, TransferType.ENERGY, "Base Power", Items.REDSTONE, DyeColor.RED, true);
        Network hub = add(server, TransferType.ENTITY, "Spawn Hub", Items.ENDER_PEARL, DyeColor.PURPLE, true);
        var player = server.getPlayerList().getPlayers().get(0);
        var level = server.overworld();
        var portals = PortalSystem.get(server);
        int number = 0;
        for (BlockPos min : new BlockPos[]{OTHER_PORTAL, PORTAL}) {
            GlobalPos controller = GlobalPos.of(level.dimension(), shape(min).frame().get(1));
            portals.link(PortalIndex.get(server).portal(controller), hub, player);
            NodeIndex.get(server).rename(controller, number++ == 0 ? "Iron Mine" : "Home");
        }
    }

    /** Links the battery and the universal controller to the energy network, and half fills it. */
    private static void charge(MinecraftServer server) {
        var player = server.getPlayerList().getPlayers().get(0);
        var level = server.overworld();
        Network power = TranspoNetworks.get(server).all().stream().filter(network -> network.getName().equals("Base Power")).findFirst().orElseThrow();
        // It takes its energy along into the network.
        BatteryIndex.get(server).fill(GlobalPos.of(level.dimension(), BATTERY), 8_300_000);
        for (BlockPos pos : new BlockPos[]{BATTERY, UNIVERSAL}) ((NetworkLinked) level.getBlockEntity(pos)).link(power, player);
        TransferHistory.get(server).recordInput(power.getId(), 1_000_000_000);
        TransferHistory.get(server).recordOutput(power.getId(), 250_000_000);
    }

    private static Network add(MinecraftServer server, TransferType type, String name, Item icon, DyeColor color, boolean isPublic) {
        Network network = Network.create(server.getPlayerList().getPlayers().get(0), type, name, icon, color, isPublic);
        TranspoNetworks.get(server).add(network);
        return network;
    }
}
