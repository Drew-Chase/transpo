package com.github.drewchase.fabric.transpo.test;

import com.github.drewchase.fabric.transpo.block.PumpBlock;
import com.github.drewchase.fabric.transpo.block.entity.PumpBlockEntity;
import com.github.drewchase.fabric.transpo.block.entity.TankBlockEntity;
import com.github.drewchase.fabric.transpo.block.entity.VoidGeneratorBlockEntity;
import com.github.drewchase.fabric.transpo.bus.FaceMode;
import com.github.drewchase.fabric.transpo.config.ConfigFile;
import com.github.drewchase.fabric.transpo.config.Setting;
import com.github.drewchase.fabric.transpo.config.Settings;
import com.github.drewchase.fabric.transpo.network.ConfigNetworking;
import com.github.drewchase.fabric.transpo.network.ConfigPackets.Value;
import com.github.drewchase.fabric.transpo.persistence.BatteryIndex;
import com.github.drewchase.fabric.transpo.platform.Mods;
import com.github.drewchase.fabric.transpo.portal.Portal;
import com.github.drewchase.fabric.transpo.registry.TranspoRegistries;
import com.github.drewchase.fabric.transpo.storage.FluidKey;
import com.github.drewchase.fabric.transpo.storage.FluidStorage;
import com.github.drewchase.fabric.transpo.storage.Moves;
import com.github.drewchase.fabric.transpo.storage.SimpleEnergyStorage;
import com.github.drewchase.fabric.transpo.transfer.ControllerMode;
import com.github.drewchase.fabric.transpo.transfer.Network;
import com.github.drewchase.fabric.transpo.transfer.TransferType;
import com.google.gson.JsonParseException;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Settings change what everything else relies on, so these checks run after all others. */
final class ConfigTests extends TestRig {
    private static final long MUCH = 1L << 50;
    private static final long BUCKET = FluidStorage.BUCKET;
    private static BlockPos[] kept = {};

    private ConfigTests() {
    }

    static void build() throws Exception {
        file();
        packets();
        slowPump();
        amounts();
        switches();
        portals();
        shrink();
    }

    private static void after(int ticks, Runnable action) {
        at(now + ticks, action);
    }

    private static void set(String key, long value) {
        Settings.change(Map.of(Settings.find(key), value));
    }

    static void defaults() {
        defaults(true);
    }

    /** On a busy computer the engine leaves lines for the next tick, which would change what the checks measure. */
    static void defaults(boolean unlimited) {
        Map<Setting, Long> values = new LinkedHashMap<>();
        for (Setting setting : Settings.all()) values.put(setting, setting.fallback());
        if (unlimited) values.put(Settings.TICK_BUDGET, Settings.TICK_BUDGET.most());
        Settings.change(values);
    }

    private static Path path() {
        return Mods.configFolder().resolve("transpo.json5");
    }

    /** Nothing ticks in between, so the odd values disturb nothing. */
    private static void file() throws IOException {
        Path file = path();
        check("config file exists", Files.exists(file), file);
        String original = Files.readString(file);
        for (Setting setting : Settings.all()) check("config text " + setting.key(), !ConfigFile.text(setting.text()).equals(setting.text()) && !ConfigFile.text(setting.text() + ".info").equals(setting.text() + ".info") && original.contains(ConfigFile.text(setting.text() + ".info").split("\n")[0]), setting.text());

        Map<Setting, Long> odd = new LinkedHashMap<>();
        for (Setting setting : Settings.all()) odd.put(setting, setting.fallback() == setting.most() ? setting.least() : setting.most());
        Settings.change(odd);
        check("config is written", ConfigFile.save(Settings.all()), "");
        defaults();
        List<String> corrections = ConfigFile.reload();
        check("a written config needs no corrections", corrections.isEmpty(), corrections);
        odd.forEach((setting, value) -> eq("config keeps " + setting.key(), value, setting.get()));

        // Someone edits it by hand.
        Files.writeString(file, "// mine\n{ \"tanks\": { \"tier_1\": { \"capacity\": -5 }, \"tier_2\": { \"capacity\": 77 } }, features: { items: \"no\", \"fluids\": false }, \"later\": { \"thing\": 3 } }");
        corrections = ConfigFile.reload();
        eq("two values are corrected", 2, corrections.size());
        eq("too small becomes the smallest", 1, value("tanks.tier_1.capacity"));
        eq("a good value is taken", 77, value("tanks.tier_2.capacity"));
        eq("nonsense becomes the default", 1, value("features.items"));
        eq("a switch is taken", 0, value("features.fluids"));
        eq("a missing value is the default", 8_192, value("tanks.tier_3.capacity"));
        String written = Files.readString(file);
        check("unknown settings are kept", written.contains("\"later\"") && written.contains("\"thing\": 3"), written.length());
        check("missing settings are added", written.contains("\"players_per_network\": 64"), written.length());
        check("a corrected file is correct", ConfigFile.reload().isEmpty(), "");

        Files.writeString(file, "{ \"tanks\": ");
        boolean refused = false;
        try {
            ConfigFile.reload();
        } catch (JsonParseException e) {
            refused = true;
        }
        check("a broken file is refused", refused, "");
        eq("and changes nothing", 77, value("tanks.tier_2.capacity"));

        // While something is in the way, the file cannot be written.
        Files.writeString(file, original);
        ConfigFile.reload();
        Path obstacle = file.resolveSibling("transpo.json5.tmp");
        Files.createDirectory(obstacle);
        set("tanks.tier_1.capacity", 33);
        check("a file that cannot be written is noticed", !ConfigFile.save(List.of(Settings.find("tanks.tier_1.capacity"))), "");
        set("tanks.tier_2.capacity", 514);
        ConfigFile.save(List.of(Settings.find("tanks.tier_2.capacity")));
        Files.delete(obstacle);
        // Someone types another value for one of them meanwhile.
        Files.writeString(file, original.replace("\"capacity\": 512", "\"capacity\": 515"));
        set("tanks.tier_3.capacity", 8_193);
        check("later it can be written", ConfigFile.save(List.of(Settings.find("tanks.tier_3.capacity"))), "");
        written = Files.readString(file);
        check("then what failed before is written as well", written.contains("\"capacity\": 33") && written.contains("\"capacity\": 8193"), written.length());
        check("but not over what was typed since", written.contains("\"capacity\": 515") && !written.contains("\"capacity\": 514"), written.length());

        // The same after someone typed something that was not read yet.
        Files.writeString(file, original);
        ConfigFile.reload();
        Files.writeString(file, original.replace("\"capacity\": 512", "\"capacity\": 516"));
        Files.createDirectory(obstacle);
        set("tanks.tier_2.capacity", 517);
        ConfigFile.save(List.of(Settings.find("tanks.tier_2.capacity")));
        Files.delete(obstacle);
        set("tanks.tier_3.capacity", 8_194);
        ConfigFile.save(List.of(Settings.find("tanks.tier_3.capacity")));
        written = Files.readString(file);
        check("what the game changed last counts more than what was typed before", written.contains("\"capacity\": 517") && written.contains("\"capacity\": 8194"), written.length());

        Path other = Files.createTempDirectory(Path.of("."), "config-test");
        Files.writeString(other.resolve("transpo.json5"), "{ broken");
        ConfigFile.start(other);
        check("a broken file is kept at the start", Files.readString(other.resolve("transpo.json5.broken")).equals("{ broken") && Files.readString(other.resolve("transpo.json5")).contains("players_per_network"), "");
        try (var files = Files.list(other)) {
            for (Path each : files.toList()) Files.delete(each);
        }
        Files.delete(other);
        Files.writeString(file, original);
        ConfigFile.start(Mods.configFolder());
        defaults();
    }

    private static long value(String key) {
        return Settings.find(key).get();
    }

    private static void packets() throws Exception {
        ServerPlayer stranger = PortalTests.real("stranger", w, new Vec3(0, -50, 0));
        for (Method method : ConfigNetworking.class.getDeclaredMethods()) {
            if (!method.getName().equals("change") || method.getParameterCount() != 2) continue;
            method.setAccessible(true);
            method.invoke(null, List.of(new Value("features.items", 0), new Value("tanks.tier_1.capacity", 5)), stranger);
            eq("a stranger cannot change settings", 33, value("features.items") + value("tanks.tier_1.capacity"));
            Game.operator(server, stranger, true);
            method.invoke(null, List.of(new Value("tanks.tier_1.capacity", -5), new Value("nothing.here", 1), new Value("client.portal_waves", 1), new Value("tanks.tier_2.capacity", 600)), stranger);
            eq("out of range is refused", 32, value("tanks.tier_1.capacity"));
            eq("settings of players are refused", 100, value("client.portal_waves"));
            eq("operators can change settings", 600, value("tanks.tier_2.capacity"));
            check("and the file knows", Files.readString(path()).contains("\"capacity\": 600"), "");
            Game.operator(server, stranger, false);
        }
        server.getPlayerList().remove(stranger);
        defaults();
        ConfigFile.save(Settings.all());
    }

    private static BlockPos chest(BlockPos pos, int count) {
        w.setBlockAndUpdate(pos, Blocks.CHEST.defaultBlockState());
        for (int i = 0; i * 64 < count; i++) ((Container) w.getBlockEntity(pos)).setItem(i, new ItemStack(Items.COBBLESTONE, 64));
        return pos;
    }

    private static int count(BlockPos chest) {
        return ((Container) w.getBlockEntity(chest)).countItem(Items.COBBLESTONE);
    }

    private static BlockPos bus(BlockPos pos, Block bus) {
        w.setBlockAndUpdate(pos.east(), bus.defaultBlockState());
        mode(w, pos.east(), Direction.WEST, FaceMode.PULL);
        mode(w, pos.east(), Direction.EAST, FaceMode.PUSH);
        return pos;
    }

    private static TankBlockEntity tank(BlockPos pos, int tier, long amount) {
        w.setBlockAndUpdate(pos, TranspoRegistries.TANKS.get(tier - 1).defaultBlockState());
        TankBlockEntity tank = (TankBlockEntity) w.getBlockEntity(pos);
        if (amount > 0) Moves.insert(tank.group(), FluidKey.of(Fluids.WATER), amount);
        return tank;
    }

    /** What a tier moves follows the settings, at once and while it is running. */
    private static void amounts() {
        BlockPos items = next(), fluids = next(), energy = next(), generator = next();
        chest(items, 27 * 64);
        chest(items.east(2), 0);
        TankBlockEntity from = tank(fluids, 4, 100_000 * BUCKET), to = tank(fluids.east(2), 4, 0);
        SimpleEnergyStorage source = cell(w, energy, MUCH, MUCH, false, true), sink = cell(w, energy.east(2), 0, MUCH, true, false);
        w.setBlockAndUpdate(generator, TranspoRegistries.VOID_GENERATOR.defaultBlockState());
        long[] start = new long[3];
        after(1, () -> {
            for (String kind : new String[]{"item", "fluid"}) {
                set(kind + "_buses.tier_1.interval", 5);
                set(kind + "_buses.tier_1.hold", 0);
            }
            set("item_buses.tier_1.amount", 3);
            set("fluid_buses.tier_1.amount", 250);
            set("energy_cables.tier_1.rate", 1_000);
            set("void_generator.energy_per_item", 7);
            set("void_generator.capacity", 100);
            bus(items, TranspoRegistries.ITEM_TRANSFER_BUSES.get(0));
            bus(fluids, TranspoRegistries.FLUID_TRANSFER_BUSES.get(0));
            bus(energy, cable(1));
        });
        after(41, () -> {
            start[0] = count(items.east(2));
            start[1] = to.amount();
            start[2] = sink.amount;
        });
        after(141, () -> {
            near("setting: 3 items every 5 ticks", 60, count(items.east(2)) - start[0], 3);
            near("setting: 250 millibuckets every 5 ticks", 5 * BUCKET, to.amount() - start[1], BUCKET / 4.);
            eq("setting: 1000 E per tick", 100_000, sink.amount - start[2]);
            eq("setting: nothing is lost", 27 * 64, count(items) + count(items.east(2)));
            TestPlatform.insertItem(w, generator, Direction.UP, Items.COBBLESTONE, 64, true);
            // 14 items make 98, and there is no room for another 7.
            eq("setting: 7 E per item up to 100", 98, ((VoidGeneratorBlockEntity) w.getBlockEntity(generator)).energyAmount());
        });
    }

    /** Turning something off stops it, and turning it on again goes on where it was. */
    private static void switches() {
        BlockPos items = next(), fluids = next(), energy = next(), pump = next(), battery = next(), generator = next();
        after(150, () -> {
            defaults();
            chest(items, 27 * 64);
            chest(items.east(2), 0);
            bus(items, TranspoRegistries.ITEM_TRANSFER_BUSES.get(0));
            tank(fluids, 3, 5_000 * BUCKET);
            tank(fluids.east(2), 3, 0);
            bus(fluids, TranspoRegistries.FLUID_TRANSFER_BUSES.get(0));
            cell(w, energy, MUCH, MUCH, false, true);
            cell(w, energy.east(2), 0, MUCH, true, false);
            bus(energy, cable(1));
            for (BlockPos pos : BlockPos.betweenClosed(pump.offset(-2, -1, -2), pump.offset(2, -1, 2))) w.setBlockAndUpdate(pos, Blocks.WATER.defaultBlockState());
            w.setBlockAndUpdate(pump, TranspoRegistries.PUMPS.get(1).defaultBlockState());
            PumpTests.give(pump, 10_000);
            Network network = net(TransferType.ENERGY);
            BatteryTests.bat(battery, 1, 900_000, network);
            controller(w, battery.east(), BatteryTests.CTL, ControllerMode.OUTPUT, network);
            line(w, battery.east(2), cable(1));
            mode(w, battery.east(2), Direction.EAST, FaceMode.PUSH);
            cell(w, battery.east(3), 0, MUCH, true, false);
            w.setBlockAndUpdate(generator, TranspoRegistries.VOID_GENERATOR.defaultBlockState());
        });
        long[] before = new long[5];
        Runnable measure = () -> {
            before[0] = count(items.east(2));
            before[1] = ((TankBlockEntity) w.getBlockEntity(fluids.east(2))).amount();
            before[2] = CELLS.get(net.minecraft.core.GlobalPos.of(w.dimension(), energy.east(2))).amount;
            before[3] = ((PumpBlockEntity) w.getBlockEntity(pump)).amount();
            before[4] = CELLS.get(net.minecraft.core.GlobalPos.of(w.dimension(), battery.east(3))).amount;
        };
        String[] names = {"items", "fluids", "energy", "pumps", "batteries"};
        after(152, () -> {
            for (String name : names) set("features." + name, 0);
            set("features.void_generator", 0);
            eq("off: the generator takes nothing", 0, TestPlatform.insertItem(w, generator, Direction.UP, Items.COBBLESTONE, 64, true));
        });
        // What was on its way still arrives, so wait for that first.
        after(200, measure);
        after(250, () -> {
            long[] then = before.clone();
            measure.run();
            for (int i = 0; i < names.length; i++) eq("off: " + names[i] + " stand still", then[i], before[i]);
            for (String name : names) set("features." + name, 1);
            set("features.void_generator", 1);
            check("on: the generator works again", TestPlatform.insertItem(w, generator, Direction.UP, Items.COBBLESTONE, 64, true) > 0, "");
        });
        after(320, () -> {
            long[] then = before.clone();
            measure.run();
            for (int i = 0; i < names.length; i++) check("on: " + names[i] + " go on", before[i] > then[i], then[i] + " -> " + before[i]);
        });
    }

    private static void portals() {
        Portal[] pair = new Portal[2];
        Entity[] pigs = new Entity[2];
        after(1, () -> {
            Network network = net(TransferType.ENTITY);
            for (int i = 0; i < 2; i++) {
                pair[i] = PortalTests.std(w, next().offset(6, 0, 6), Axis.X);
                PortalTests.link(pair[i], network);
                PortalTests.fill(pair[i]);
            }
        });
        // What spawns inside a portal has to step out first, so it starts next to it.
        after(130, () -> pigs[0] = PortalTests.spawn(w, EntityType.PIG, pair[1]));
        after(150, () -> {
            set("features.portal_entities", 0);
            PortalTests.into(pigs[0], pair[1]);
        });
        after(230, () -> {
            check("off: entities stay", PortalTests.near(PortalTests.find(pigs[0].getUUID()), pair[1]), pigs[0]);
            set("features.portal_entities", 1);
            set("features.portals", 0);
            PortalTests.into(pigs[0], pair[1]);
        });
        after(310, () -> {
            check("off: portals lead nowhere", PortalTests.near(PortalTests.find(pigs[0].getUUID()), pair[1]), pigs[0]);
            set("features.portals", 1);
            PortalTests.into(pigs[0], pair[1]);
            PortalTests.fill(pair[1]);
        });
        UUID[] id = new UUID[1];
        after(151, () -> id[0] = pigs[0].getUUID());
        after(400, () -> check("on: portals work again", PortalTests.near(PortalTests.find(id[0]), pair[0]), PortalTests.SEEN.get(id[0]) + " from " + pair[1].shape() + " to " + pair[0].shape() + " with " + PortalTests.mod(pair[1]).getAmount()));
        // It gets a mind of its own when the world is loaded again, and would travel before the portals are compared.
        after(401, () -> PortalTests.find(id[0]).discard());
    }

    /** Lowering a capacity never deletes what is stored, not even when the world is loaded again. */
    private static void shrink() {
        BlockPos tankPos = next(), pumpPos = next(), battery = next(), generator = next(), portalPos = next();
        after(420, () -> {
            defaults();
            TankBlockEntity tank = tank(tankPos, 1, 30 * BUCKET);
            Network network = net(TransferType.ENERGY);
            BatteryTests.bat(battery, 1, 900_000, network);
            w.setBlockAndUpdate(pumpPos, TranspoRegistries.PUMPS.get(0).defaultBlockState());
            PumpTests.give(pumpPos, 5_000);
            long pumped = ((PumpBlockEntity) w.getBlockEntity(pumpPos)).energyAmount();
            w.setBlockAndUpdate(generator, TranspoRegistries.VOID_GENERATOR.defaultBlockState());
            TestPlatform.insertItem(w, generator, Direction.UP, Items.COBBLESTONE, 64, true);
            long made = ((VoidGeneratorBlockEntity) w.getBlockEntity(generator)).energyAmount();
            Portal portal = PortalTests.std(w, portalPos.offset(6, 0, 6), Axis.X);
            PortalTests.fill(portal);

            Map<Setting, Long> smallest = new LinkedHashMap<>();
            for (Setting setting : Settings.all()) if (setting.key().endsWith("capacity") || setting.key().endsWith("buffer") || setting.key().endsWith("max_size")) smallest.put(setting, setting.least());
            smallest.put(Settings.PUMP_ENERGY, 0L);
            Settings.change(smallest);

            eq("shrunk: a tank keeps its fluid", 30 * BUCKET, tank.amount());
            eq("shrunk: also when it is loaded", 30 * BUCKET, ((TankBlockEntity) Game.reload(tank)).amount());
            eq("shrunk: it takes no more", 0, Moves.insert(tank.group(), FluidKey.of(Fluids.WATER), BUCKET));
            eq("shrunk: a battery keeps its energy", 900_000, BatteryTests.pool(network));
            eq("shrunk: also when it is loaded", 900_000, BatteryIndex.load(BatteryTests.ix().save(new CompoundTag())).pool(network.getId()).getAmount());
            PumpBlockEntity pump = (PumpBlockEntity) w.getBlockEntity(pumpPos);
            eq("shrunk: a pump keeps its energy", pumped, pump.energyAmount());
            eq("shrunk: also when it is loaded", pumped, ((PumpBlockEntity) Game.reload(pump)).energyAmount());
            VoidGeneratorBlockEntity maker = (VoidGeneratorBlockEntity) w.getBlockEntity(generator);
            check("shrunk: a generator had energy", made > 1, made);
            eq("shrunk: a generator keeps its energy", made, maker.energyAmount());
            eq("shrunk: also when it is loaded", made, ((VoidGeneratorBlockEntity) Game.reload(maker)).energyAmount());
            eq("shrunk: a portal keeps its energy", 100_000, PortalTests.mod(portal).getAmount());
            check("shrunk: a portal keeps its shape", portal.shape() != null, portal.shape());
            defaults();
            eq("grown again: the tank has all of it", 30 * BUCKET, tank.group().getAmount());
            check("grown again: and takes more", Moves.insert(tank.group(), FluidKey.of(Fluids.WATER), BUCKET) == BUCKET, "");
        });
        // The world is loaded with these next, see RestartTests.
        after(430, () -> {
            kept = new BlockPos[]{tankPos, pumpPos, generator};
            Map<Setting, Long> smallest = new LinkedHashMap<>();
            for (Setting setting : Settings.all()) if (setting.key().endsWith("capacity") || setting.key().endsWith("buffer") || setting.key().endsWith("max_size")) smallest.put(setting, setting.least());
            Settings.change(smallest);
            check("small capacities are saved", ConfigFile.save(Settings.all()), "");
        });
    }

    /** A pump that works rarely needs energy for all blocks at once. */
    private static void slowPump() {
        for (int tier = 0; tier < 4; tier++) {
            PumpBlock pump = (PumpBlock) TranspoRegistries.PUMPS.get(tier);
            set("pumps.tier_" + (tier + 1) + ".interval", (int) Settings.find("pumps.tier_" + (tier + 1) + ".interval").most());
            check("a slow pump has energy for all it pumps, tier " + (tier + 1), pump.energyCapacity() >= Settings.PUMP_ENERGY.get() * pump.blocks(), pump.energyCapacity());
        }
        long before = Settings.revision();
        Settings.change(Map.of(Settings.PUMP_ENERGY, Settings.PUMP_ENERGY.get()));
        eq("the same value is no change", before, Settings.revision());
        defaults();
    }

    /** What the blocks with too much in them hold. */
    static String snapshot() {
        StringBuilder out = new StringBuilder();
        for (BlockPos pos : kept) out.append(pos.asLong()).append(' ').append(content(pos)).append('\n');
        return out.toString();
    }

    private static long content(BlockPos pos) {
        var block = w.getBlockEntity(pos);
        return block instanceof TankBlockEntity tank ? tank.amount() : block instanceof PumpBlockEntity pump ? pump.energyAmount() : block instanceof VoidGeneratorBlockEntity generator ? generator.energyAmount() : -1;
    }

    static void again(String saved) {
        eq("restart keeps small capacities", 1, value("tanks.tier_1.capacity"));
        for (String line : saved.strip().split("\n")) {
            BlockPos pos = BlockPos.of(Long.parseLong(line.split(" ")[0]));
            long before = Long.parseLong(line.split(" ")[1]);
            check("restart keeps what no longer fits", before > 0 && content(pos) == before, before + " -> " + content(pos) + " " + w.getBlockState(pos));
        }
        defaults(false);
    }
}
