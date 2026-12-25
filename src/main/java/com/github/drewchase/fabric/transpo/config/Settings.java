package com.github.drewchase.fabric.transpo.config;

import com.github.drewchase.fabric.transpo.bus.BusTier;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Every setting of the mod. The file, the screen, the commands and the sync are all made from this list, so a new setting
 * only needs a line here and its two texts in the language file. Times are in ticks unless the name says otherwise.
 */
public final class Settings {
    private static final Map<String, Setting> ALL = new LinkedHashMap<>();
    private static final long MILLION = 1_000_000;
    private static final long BILLION = 1_000 * MILLION;

    public static final Setting ITEMS = toggle("features.items");
    public static final Setting FLUIDS = toggle("features.fluids");
    public static final Setting ENERGY = toggle("features.energy");
    public static final Setting BETWEEN_DIMENSIONS = toggle("features.between_dimensions");
    public static final Setting BATTERIES = toggle("features.batteries");
    public static final Setting PUMPS = toggle("features.pumps");
    public static final Setting VOID_GENERATOR = toggle("features.void_generator");
    public static final Setting WIRELESS_CONTROLLERS = toggle("features.wireless_controllers");
    public static final Setting PORTALS = toggle("features.portals");
    public static final Setting PORTAL_PLAYERS = toggle("features.portal_players");
    public static final Setting PORTAL_ENTITIES = toggle("features.portal_entities");

    /** 0 is no limit, here and for fluids and energy. */
    private static final Setting[] ITEM_AMOUNT = tiers("item_buses", "amount", 0, 65_536, 1, 8, 64, 4_096, 0);
    private static final Setting[] ITEM_INTERVAL = tiers("item_buses", "interval", 1, 1_200, 8, 8, 4, 1, 1);
    private static final Setting[] ITEM_HOLD = tiers("item_buses", "hold", 0, 1_200, 20, 10, 5, 1, 0);
    /** In millibuckets, 1000 per bucket. */
    private static final Setting[] FLUID_AMOUNT = tiers("fluid_buses", "amount", 0, BILLION, 1_000, 8_000, 64_000, 4_096_000, 0);
    private static final Setting[] FLUID_INTERVAL = tiers("fluid_buses", "interval", 1, 1_200, 8, 8, 4, 1, 1);
    private static final Setting[] FLUID_HOLD = tiers("fluid_buses", "hold", 0, 1_200, 20, 10, 5, 1, 0);
    private static final Setting[] CABLE_RATE = tiers("energy_cables", "rate", 0, BILLION, 256, 2_048, 16_384, 131_072, 0);

    /** In buckets. */
    private static final Setting[] TANK_CAPACITY = tiers("tanks", "capacity", 1, BILLION, 32, 512, 8_192, 1_048_576);
    private static final Setting[] BATTERY_CAPACITY = tiers("batteries", "capacity", 1, 1_000 * BILLION, MILLION, 16 * MILLION, 128 * MILLION, BILLION);

    public static final Setting PUMP_ENERGY = number("pumps.energy_per_bucket", 0, MILLION, 100);
    private static final Setting[] PUMP_RADIUS = tiers("pumps", "radius", 0, 128, 1, 5, 16, 64);
    private static final Setting[] PUMP_DEPTH = tiers("pumps", "depth", 1, 257, 1, 11, 33, 129);
    private static final Setting[] PUMP_BLOCKS = tiers("pumps", "blocks", 1, 4_096, 1, 1, 4, 64);
    private static final Setting[] PUMP_INTERVAL = tiers("pumps", "interval", 1, 1_200, 20, 4, 1, 1);
    private static final Setting[] PUMP_SCAN = tiers("pumps", "scan", 1, 262_144, 9, 1_024, 4_096, 16_384);
    private static final Setting[] PUMP_BUFFER = tiers("pumps", "buffer", 1, MILLION, 4, 16, 64, 1_024);

    public static final Setting PORTAL_SIZE = number("portals.max_size", 2, 64, 21);
    public static final Setting PORTAL_BASE_COST = number("portals.base_cost", 0, BILLION, 800);
    public static final Setting PORTAL_BLOCK_COST = number("portals.cost_per_block", 0, MILLION, 1);
    public static final Setting PORTAL_MAX_COST = number("portals.max_cost", 0, BILLION, 4_000);
    public static final Setting PORTAL_CAPACITY = number("portals.module_capacity", 1, BILLION, 100_000);
    public static final Setting PORTAL_INPUT = number("portals.module_input", 1, BILLION, 512);
    /** The wait and the cooldown are in seconds. */
    public static final Setting PORTAL_DELAY = number("portals.default_delay", 0, 3_600, 2);
    public static final Setting PORTAL_MAX_DELAY = number("portals.max_delay", 0, 3_600, 10);
    public static final Setting PORTAL_COOLDOWN = number("portals.default_cooldown", 0, 3_600, 5);
    public static final Setting PORTAL_MAX_COOLDOWN = number("portals.max_cooldown", 0, 3_600, 60);

    public static final Setting GENERATOR_ENERGY = number("void_generator.energy_per_item", 1, MILLION, 1);
    public static final Setting GENERATOR_CAPACITY = number("void_generator.capacity", 1, BILLION, 10_000);

    /** In milliseconds. */
    public static final Setting TICK_BUDGET = number("limits.tick_budget", 1, 1_000, 10);
    public static final Setting IDLE_DELAY = number("limits.idle_delay", 1, 1_200, 20);
    public static final Setting CABLE_IDLE_DELAY = number("limits.cable_idle_delay", 1, 1_200, 5);
    public static final Setting RETRY_DELAY = number("limits.retry_delay", 1, 12_000, 100);
    public static final Setting LOADING_TIMEOUT = number("limits.loading_timeout", 20, 12_000, 200);
    public static final Setting NETWORK_PLAYERS = number("limits.players_per_network", 1, 1_000, 64);
    public static final Setting UPGRADE_BLOCKS = number("limits.blocks_per_upgrade", 1, 100_000, 4_096);

    /** The first two are in percent. */
    public static final Setting PORTAL_WAVES = add(new Setting("client.portal_waves", false, true, 0, 100, 100));
    public static final Setting PUMP_AREA = add(new Setting("client.pump_area", false, true, 0, 100, 100));
    public static final Setting UPGRADE_HOLOGRAM = add(new Setting("client.upgrade_hologram", true, true, 0, 1, 1));
    public static final Setting CONTROLLER_ITEMS = add(new Setting("client.controller_items", true, true, 0, 1, 1));

    private static volatile int revision;
    private static volatile boolean remote;

    private Settings() {
    }

    private static Setting add(Setting setting) {
        ALL.put(setting.key(), setting);
        return setting;
    }

    private static Setting number(String key, long least, long most, long fallback) {
        return add(new Setting(key, false, false, least, most, fallback));
    }

    private static Setting toggle(String key) {
        return add(new Setting(key, true, false, 0, 1, 1));
    }

    private static Setting[] tiers(String group, String name, long least, long most, long... fallbacks) {
        Setting[] settings = new Setting[fallbacks.length];
        for (int i = 0; i < settings.length; i++) settings[i] = number(group + ".tier_" + (i + 1) + "." + name, least, most, fallbacks[i]);
        return settings;
    }

    public static long itemAmount(BusTier tier) {
        return ITEM_AMOUNT[tier.ordinal()].get();
    }

    public static int itemInterval(BusTier tier) {
        return ITEM_INTERVAL[tier.ordinal()].asInt();
    }

    public static int itemHold(BusTier tier) {
        return ITEM_HOLD[tier.ordinal()].asInt();
    }

    public static long fluidAmount(BusTier tier) {
        return FLUID_AMOUNT[tier.ordinal()].get();
    }

    public static int fluidInterval(BusTier tier) {
        return FLUID_INTERVAL[tier.ordinal()].asInt();
    }

    public static int fluidHold(BusTier tier) {
        return FLUID_HOLD[tier.ordinal()].asInt();
    }

    public static long cableRate(BusTier tier) {
        return CABLE_RATE[tier.ordinal()].get();
    }

    public static long tankCapacity(BusTier tier) {
        return TANK_CAPACITY[tier.ordinal()].get();
    }

    public static long batteryCapacity(BusTier tier) {
        return BATTERY_CAPACITY[tier.ordinal()].get();
    }

    public static int pumpRadius(BusTier tier) {
        return PUMP_RADIUS[tier.ordinal()].asInt();
    }

    public static int pumpDepth(BusTier tier) {
        return PUMP_DEPTH[tier.ordinal()].asInt();
    }

    public static int pumpBlocks(BusTier tier) {
        return PUMP_BLOCKS[tier.ordinal()].asInt();
    }

    public static int pumpInterval(BusTier tier) {
        return PUMP_INTERVAL[tier.ordinal()].asInt();
    }

    public static int pumpScan(BusTier tier) {
        return PUMP_SCAN[tier.ordinal()].asInt();
    }

    public static long pumpBuffer(BusTier tier) {
        return PUMP_BUFFER[tier.ordinal()].get();
    }

    public static Collection<Setting> all() {
        return Collections.unmodifiableCollection(ALL.values());
    }

    public static @Nullable Setting find(String key) {
        return ALL.get(key);
    }

    /** The settings by group, those of a tier next to each other. */
    public static Map<String, List<Setting>> groups() {
        Map<String, List<Setting>> groups = new LinkedHashMap<>();
        for (Setting setting : ALL.values()) groups.computeIfAbsent(setting.group(), key -> new ArrayList<>()).add(setting);
        for (List<Setting> group : groups.values()) group.sort(Comparator.comparingInt(Setting::tier));
        return groups;
    }

    /** Goes up with every change but those of local settings, for what is too expensive to work out again each time. */
    public static int revision() {
        return revision;
    }

    /** Changes this computer's own values. While connected to a server, its values still count. */
    public static synchronized void change(Map<Setting, Long> values) {
        values.forEach((setting, value) -> {
            long allowed = setting.clamp(value);
            setting.setOwn(allowed);
            if (!remote || setting.isLocal()) activate(setting, allowed);
        });
    }

    /** The server thread may be in the middle of something, so only what really changes for it may count as a change. */
    private static void activate(Setting setting, long value) {
        if (setting.get() == value) return;
        setting.setActive(value);
        if (!setting.isLocal()) revision++;
    }

    /** Uses the values of the server this client is connected to, until {@link #leaveServer()}. */
    public static synchronized void useServer(Map<Setting, Long> values) {
        remote = true;
        values.forEach((setting, value) -> {
            if (!setting.isLocal()) activate(setting, setting.clamp(value));
        });
    }

    public static synchronized void leaveServer() {
        if (!remote) return;
        remote = false;
        for (Setting setting : ALL.values()) activate(setting, setting.own());
    }

    /** Whether the values come from another computer. */
    public static boolean remote() {
        return remote;
    }
}
