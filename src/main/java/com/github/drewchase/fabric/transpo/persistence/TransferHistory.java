package com.github.drewchase.fabric.transpo.persistence;

import com.github.drewchase.fabric.transpo.compat.ModSavedData;
import com.github.drewchase.fabric.transpo.persistence.ControllerIndex.Port;
import com.github.drewchase.fabric.transpo.transfer.TransferType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * What went into and out of every network over time, what each node passed on, and what the batteries of a network held.
 * Time counts ticks this server ran, so a restart leaves no gap. The short ranges are only in memory; the long ones are
 * saved. What goes into batteries is input, and only becomes output once something takes it out of them.
 */
public class TransferHistory extends ModSavedData {
    /** How many points a graph has at most. */
    public static final int POINTS = 60;
    private static final int SECOND = 20;
    private static final int RATE_SECONDS = 4;
    private static final int PRUNE_TICKS = 1200;

    private final Map<UUID, NetworkHistory> networks = new HashMap<>();
    private long time;

    public static TransferHistory get(MinecraftServer server) {
        return ModSavedData.of(server.overworld(), TransferHistory::load, TransferHistory::new, "transpo_history");
    }

    public void recordInput(UUID network, long amount) {
        NetworkHistory history = history(network);
        if (history.input == null) history.input = new Series(time);
        history.input.add(amount, time);
        setDirty();
    }

    public void recordOutput(UUID network, long amount) {
        NetworkHistory history = history(network);
        if (history.output == null) history.output = new Series(time);
        history.output.add(amount, time);
        setDirty();
    }

    /** What one node of the network passed on. */
    public void record(UUID network, Port node, long amount) {
        history(network).nodes.computeIfAbsent(node, key -> new Series(time)).add(amount, time);
    }

    private NetworkHistory history(UUID network) {
        return networks.computeIfAbsent(network, id -> new NetworkHistory());
    }

    public @Nullable Series input(UUID network) {
        NetworkHistory history = networks.get(network);
        return history == null ? null : history.input;
    }

    public @Nullable Series output(UUID network) {
        NetworkHistory history = networks.get(network);
        return history == null ? null : history.output;
    }

    public @Nullable Series moved(UUID network, Port node) {
        NetworkHistory history = networks.get(network);
        return history == null ? null : history.nodes.get(node);
    }

    public @Nullable Series stored(UUID network) {
        NetworkHistory history = networks.get(network);
        return history == null ? null : history.stored;
    }

    /** The amount per second, averaged over the last full seconds. */
    public double rate(@Nullable Series series) {
        return series == null ? 0 : series.rate(time);
    }

    /** What moves through a network, counting what only goes into its batteries or comes out of them. */
    public double rate(UUID network) {
        return Math.max(rate(input(network)), rate(output(network)));
    }

    public int ticksSinceTransfer(UUID network) {
        Series input = input(network);
        Series output = output(network);
        if (input == null && output == null) return -1;
        long last = Math.max(input == null ? 0 : input.lastTick, output == null ? 0 : output.lastTick);
        return (int) Math.min(Integer.MAX_VALUE, time - last);
    }

    public Graph graph(@Nullable Series series, Range range) {
        return series == null ? Graph.EMPTY : series.graph(range, time);
    }

    public void remove(UUID network) {
        if (networks.remove(network) != null) setDirty();
    }

    /** Ends a server tick. */
    public void tick(MinecraftServer server) {
        time++;
        if (time % SECOND == 0) sample(BatteryIndex.get(server));
        if (time % PRUNE_TICKS == 0) prune();
    }

    private void sample(BatteryIndex batteries) {
        for (NetworkHistory history : networks.values()) history.sampled = false;
        for (UUID network : batteries.networks()) {
            NetworkHistory history = history(network);
            if (history.stored == null) history.stored = new Series(time);
            history.stored.set(batteries.pool(network).getAmount(), time);
            history.sampled = true;
            setDirty();
        }
        for (NetworkHistory history : networks.values()) if (!history.sampled) history.stored = null;
    }

    /** Forgets what no graph can show anymore. */
    private void prune() {
        long oldest = time - Range.DAY.ticks();
        networks.values().removeIf(history -> {
            history.nodes.values().removeIf(series -> series.lastTick < oldest);
            if (history.input != null && history.input.lastTick < oldest) history.input = null;
            if (history.output != null && history.output.lastTick < oldest) history.output = null;
            return history.input == null && history.output == null && history.stored == null && history.nodes.isEmpty();
        });
    }

    @Override
    public @NotNull CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        networks.forEach((id, history) -> {
            CompoundTag entry = new CompoundTag();
            entry.putUUID("network", id);
            if (history.input != null) entry.put("input", history.input.save());
            // Before 0.2.2 this was all that was counted, hence the name.
            if (history.output != null) entry.put("moved", history.output.save());
            if (history.stored != null) entry.put("stored", history.stored.save());
            ListTag nodes = new ListTag();
            history.nodes.forEach((port, series) -> {
                CompoundTag node = series.save();
                node.putString("dimension", port.dimension().location().toString());
                node.putLong("pos", port.pos().asLong());
                node.putString("type", port.type().id());
                nodes.add(node);
            });
            entry.put("nodes", nodes);
            list.add(entry);
        });
        tag.putInt("DataVersion", 1);
        tag.putLong("time", time);
        tag.put("networks", list);
        return tag;
    }

    private static TransferHistory load(CompoundTag tag) {
        TransferHistory all = new TransferHistory();
        all.time = tag.getLong("time");
        for (Tag element : tag.getList("networks", Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag) element;
            if (!entry.hasUUID("network")) continue;
            NetworkHistory history = all.history(entry.getUUID("network"));
            if (entry.contains("input")) history.input = Series.load(entry.getCompound("input"), all.time);
            if (entry.contains("moved")) history.output = Series.load(entry.getCompound("moved"), all.time);
            if (entry.contains("stored")) history.stored = Series.load(entry.getCompound("stored"), all.time);
            for (Tag nodeElement : entry.getList("nodes", Tag.TAG_COMPOUND)) {
                CompoundTag node = (CompoundTag) nodeElement;
                ResourceLocation dimension = ResourceLocation.tryParse(node.getString("dimension"));
                if (dimension == null) continue;
                GlobalPos pos = GlobalPos.of(ResourceKey.create(Registries.DIMENSION, dimension), BlockPos.of(node.getLong("pos")));
                history.nodes.put(new Port(pos, TransferType.fromId(node.getString("type"))), Series.load(node, all.time));
            }
        }
        return all;
    }

    public enum Range {
        LIVE(SECOND, false), MINUTES(5 * SECOND, false), HOUR(60 * SECOND, true), DAY(24 * 60 * SECOND, true);

        private final int step;
        private final boolean saved;

        Range(int step, boolean saved) {
            this.step = step;
            this.saved = saved;
        }

        /** The ticks between two points. */
        public int step() {
            return step;
        }

        public int ticks() {
            return step * POINTS;
        }
    }

    /**
     * Up to {@link #POINTS} values, oldest first. For what moved, each is everything of its time, so one burst looks the
     * same in every range, and the average is per tick. For what was stored, all are amounts, and there is no total.
     */
    public record Graph(double[] values, double average, double peak, long total) {
        static final Graph EMPTY = new Graph(new double[0], 0, 0, 0);
    }

    private static final class NetworkHistory {
        private final Map<Port, Series> nodes = new HashMap<>();
        private @Nullable Series input;
        private @Nullable Series output;
        private @Nullable Series stored;
        private boolean sampled;
    }

    /** One value over every range, each kept in a ring with a slot more than a graph shows, for the one being filled. */
    public static final class Series {
        private static final int SLOTS = POINTS + 1;
        private static final Range[] RANGES = Range.values();

        private final long[][] slots = new long[RANGES.length][SLOTS];
        /** The newest slot of each ring, counted from the start of time. */
        private final long[] newest = new long[RANGES.length];
        /** The tick each ring began to know anything. */
        private final long[] since = new long[RANGES.length];
        private boolean level;
        private long lastTick;

        private Series(long time) {
            Arrays.fill(since, time);
            for (Range range : RANGES) newest[range.ordinal()] = time / range.step;
            lastTick = time;
        }

        private void add(long amount, long time) {
            advance(time);
            for (int range = 0; range < slots.length; range++) slots[range][(int) (newest[range] % SLOTS)] += amount;
            lastTick = time;
        }

        private void set(long amount, long time) {
            level = true;
            advance(time);
            for (int range = 0; range < slots.length; range++) slots[range][(int) (newest[range] % SLOTS)] = amount;
            lastTick = time;
        }

        private void advance(long time) {
            for (Range range : RANGES) {
                int i = range.ordinal();
                long now = time / range.step;
                if (now == newest[i]) continue;
                long fill = level ? slots[i][(int) (newest[i] % SLOTS)] : 0;
                for (long slot = Math.max(newest[i] + 1, now - SLOTS + 1); slot <= now; slot++) slots[i][(int) (slot % SLOTS)] = fill;
                newest[i] = now;
            }
        }

        private double rate(long time) {
            advance(time);
            long total = 0;
            int live = Range.LIVE.ordinal();
            for (long slot = Math.max(0, newest[live] - RATE_SECONDS); slot < newest[live]; slot++) total += slots[live][(int) (slot % SLOTS)];
            return (double) total / RATE_SECONDS;
        }

        private Graph graph(Range range, long time) {
            advance(time);
            int i = range.ordinal();
            long last = newest[i];
            // A slot that just began says little, so it waits until it holds a full second.
            if (time - last * range.step < (range == Range.LIVE ? range.step : SECOND)) last--;
            long first = Math.max(Math.max(0, last - POINTS + 1), since[i] / range.step);
            if (last < first) return Graph.EMPTY;
            double[] values = new double[(int) (last - first + 1)];
            long total = 0;
            long ticks = 0;
            double sum = 0;
            long peak = 0;
            for (long slot = first; slot <= last; slot++) {
                long amount = slots[i][(int) (slot % SLOTS)];
                long elapsed = Math.max(1, Math.min(time, (slot + 1) * range.step) - Math.max(since[i], slot * range.step));
                values[(int) (slot - first)] = amount;
                peak = Math.max(peak, amount);
                total += amount;
                ticks += elapsed;
                sum += (double) amount * elapsed;
            }
            return new Graph(values, (level ? sum : total) / ticks, peak, level ? 0 : total);
        }

        private CompoundTag save() {
            CompoundTag tag = new CompoundTag();
            tag.putLong("last", lastTick);
            tag.putBoolean("level", level);
            for (Range range : RANGES) {
                if (!range.saved) continue;
                int i = range.ordinal();
                CompoundTag ring = new CompoundTag();
                ring.putLongArray("slots", slots[i]);
                ring.putLong("newest", newest[i]);
                ring.putLong("since", since[i]);
                tag.put("range_" + range.step, ring);
            }
            return tag;
        }

        private static Series load(CompoundTag tag, long time) {
            Series series = new Series(time);
            series.level = tag.getBoolean("level");
            series.lastTick = tag.getLong("last");
            for (Range range : RANGES) {
                CompoundTag ring = tag.getCompound("range_" + range.step);
                long[] slots = ring.getLongArray("slots");
                if (!range.saved || slots.length != SLOTS) continue;
                int i = range.ordinal();
                series.slots[i] = slots;
                series.newest[i] = Math.max(0, ring.getLong("newest"));
                series.since[i] = ring.getLong("since");
            }
            return series;
        }
    }
}
