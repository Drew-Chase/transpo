package com.github.drewchase.fabric.transpo.persistence;

import com.github.drewchase.fabric.transpo.compat.ModSavedData;
import com.github.drewchase.fabric.transpo.bus.BusTier;
import com.github.drewchase.fabric.transpo.config.Settings;
import com.github.drewchase.fabric.transpo.storage.EnergyStorage;
import com.github.drewchase.fabric.transpo.storage.SnapshotParticipant;
import com.github.drewchase.fabric.transpo.storage.Transaction;
import com.github.drewchase.fabric.transpo.transfer.Network;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.math.BigInteger;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * The only source of truth for networked batteries and the energy in them. A network's batteries share one {@link Pool},
 * so moving energy costs the same with one battery or a thousand, and works while their chunks are unloaded. A battery
 * that leaves the pool takes a share that matches its part of the capacity.
 *
 * <p>Batteries that touch, and have the same tier and the same network, are a {@link Group}: one large battery for players.
 */
public class BatteryIndex extends ModSavedData {
    private final Map<GlobalPos, Battery> batteries = new HashMap<>();
    private final Map<UUID, Pool> pools = new HashMap<>();
    /** Set while blocks change their tier, so that the old block does not take its entry along. */
    private boolean converting;
    private Consumer<UUID> listener = network -> {
    };

    public static BatteryIndex get(MinecraftServer server) {
        return ModSavedData.of(server.overworld(), BatteryIndex::load, BatteryIndex::new, "transpo_batteries");
    }

    public static long capacity(BusTier tier) {
        return Settings.batteryCapacity(tier);
    }

    /** Called with a network when batteries join or leave it. */
    public void setListener(Consumer<UUID> listener) {
        this.listener = listener;
    }

    public Set<GlobalPos> positions() {
        return Collections.unmodifiableSet(batteries.keySet());
    }

    public Set<UUID> networks() {
        return Collections.unmodifiableSet(pools.keySet());
    }

    public @Nullable Pool pool(UUID network) {
        return pools.get(network);
    }

    public @Nullable BusTier tier(GlobalPos pos) {
        Battery battery = batteries.get(pos);
        return battery == null ? null : battery.tier;
    }

    public @Nullable UUID network(GlobalPos pos) {
        Battery battery = batteries.get(pos);
        return battery == null ? null : battery.network;
    }

    public Set<GlobalPos> members(UUID network) {
        Pool pool = pools.get(network);
        return pool == null ? Set.of() : Collections.unmodifiableSet(pool.members);
    }

    public @Nullable UUID linkedBy(GlobalPos pos) {
        Battery battery = batteries.get(pos);
        return battery == null ? null : battery.linkedBy;
    }

    /** The large battery that this one is part of, which may be only itself. Null where no battery is. */
    public @Nullable Group group(GlobalPos pos) {
        Battery battery = batteries.get(pos);
        if (battery == null) return null;
        if (battery.group == null || !battery.group.valid) new Group(pos, battery);
        return battery.group;
    }

    /** Whether two neighbors belong together. */
    public boolean isJoined(GlobalPos pos, Direction side) {
        Battery battery = batteries.get(pos);
        return battery != null && battery.joins(batteries.get(relative(pos, side)));
    }

    private static GlobalPos relative(GlobalPos pos, Direction side) {
        return GlobalPos.of(pos.dimension(), pos.pos().relative(side));
    }

    /** The groups at a battery, and at its neighbors, are built again when somebody asks. */
    private void regroup(GlobalPos pos, @Nullable Battery battery) {
        if (battery != null && battery.group != null) battery.group.valid = false;
        for (Direction side : Direction.values()) {
            Battery neighbor = batteries.get(relative(pos, side));
            if (neighbor != null && neighbor.group != null) neighbor.group.valid = false;
        }
    }

    public boolean isConverting() {
        return converting;
    }

    /** Runs something that replaces the blocks of batteries with those of another tier, see {@link #setTier}. */
    public void convert(Runnable change) {
        converting = true;
        try {
            change.run();
        } finally {
            converting = false;
        }
    }

    /** Changes the tier of a battery that keeps everything else. Nothing is lost if less fits into it. */
    public void setTier(GlobalPos pos, BusTier tier) {
        Battery battery = batteries.get(pos);
        if (battery == null || battery.tier == tier) return;
        // Its group shares the energy evenly before it leaves.
        if (battery.network == null) group(pos);
        else {
            int[] tiers = pools.get(battery.network).tiers;
            tiers[battery.tier.ordinal()]--;
            tiers[tier.ordinal()]++;
        }
        battery.tier = tier;
        regroup(pos, battery);
        setDirty();
    }

    /** The energy this battery holds, or would keep if it left its network now. */
    public long energy(GlobalPos pos) {
        Battery battery = batteries.get(pos);
        if (battery == null) return 0;
        // Without a network, the batteries of a group share their energy once the group is known.
        if (battery.network == null) group(pos);
        return battery.network == null ? battery.energy : pools.get(battery.network).share(battery);
    }

    public void place(GlobalPos pos, BusTier tier) {
        if (tier(pos) == tier) return;
        remove(pos);
        Battery battery = new Battery(tier);
        batteries.put(pos, battery);
        regroup(pos, battery);
        setDirty();
    }

    /** Sets the energy of a battery that is not linked. */
    public void fill(GlobalPos pos, long energy) {
        Battery battery = batteries.get(pos);
        if (battery == null || battery.network != null) return;
        battery.energy = Math.max(0, energy);
        regroup(pos, battery);
        setDirty();
    }

    /** Forgets the battery along with its energy. Read {@link #energy} first to keep it. */
    public void remove(GlobalPos pos) {
        unlink(pos);
        Battery battery = batteries.remove(pos);
        if (battery == null) return;
        regroup(pos, battery);
        setDirty();
    }

    public void link(GlobalPos pos, UUID network, UUID linkedBy) {
        link(List.of(pos), network, linkedBy);
    }

    /** Links several batteries at once, so that routes are only looked for once. */
    public void link(Collection<GlobalPos> positions, UUID network, UUID linkedBy) {
        Set<UUID> changed = new LinkedHashSet<>();
        for (GlobalPos pos : positions) {
            Battery battery = batteries.get(pos);
            if (battery == null) continue;
            leave(pos, battery, changed);
            join(pos, battery, network, linkedBy);
            changed.add(network);
        }
        changed.forEach(this::changed);
    }

    private void join(GlobalPos pos, Battery battery, UUID network, UUID linkedBy) {
        battery.linkedBy = linkedBy;
        battery.network = network;
        Pool pool = pools.computeIfAbsent(network, id -> new Pool());
        pool.join(pos, battery);
        pool.amount += battery.energy;
        battery.energy = 0;
        regroup(pos, battery);
    }

    public void unlink(GlobalPos pos) {
        unlink(List.of(pos));
    }

    public void unlink(Collection<GlobalPos> positions) {
        Set<UUID> changed = new LinkedHashSet<>();
        for (GlobalPos pos : positions) {
            Battery battery = batteries.get(pos);
            if (battery != null) leave(pos, battery, changed);
        }
        changed.forEach(this::changed);
    }

    private void leave(GlobalPos pos, Battery battery, Set<UUID> changed) {
        if (battery.network == null) return;
        UUID network = battery.network;
        Pool pool = pools.get(network);
        battery.energy = pool.share(battery);
        battery.network = null;
        battery.linkedBy = null;
        pool.amount -= battery.energy;
        pool.tiers[battery.tier.ordinal()]--;
        pool.members.remove(pos);
        pool.dimensions.computeIfPresent(pos.dimension(), (dimension, count) -> count == 1 ? null : count - 1);
        if (pool.members.isEmpty()) pools.remove(network);
        regroup(pos, battery);
        changed.add(network);
    }

    public void unlinkAll(UUID network) {
        Pool pool = pools.get(network);
        if (pool != null) unlink(List.copyOf(pool.members));
    }

    public void unlinkRevoked(MinecraftServer server, Network network) {
        Pool pool = pools.get(network.getId());
        if (pool == null) return;
        unlink(pool.members.stream().filter(pos -> ControllerIndex.revoked(server, network, batteries.get(pos).linkedBy)).toList());
    }

    private void changed(UUID network) {
        setDirty();
        listener.accept(network);
    }

    @Override
    public @NotNull CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        batteries.forEach((pos, battery) -> {
            CompoundTag entry = new CompoundTag();
            entry.putString("dimension", pos.dimension().location().toString());
            entry.putLong("pos", pos.pos().asLong());
            entry.putInt("tier", battery.tier.level());
            if (battery.network != null) {
                entry.putUUID("network", battery.network);
                entry.putUUID("linkedBy", battery.linkedBy);
            } else {
                entry.putLong("energy", battery.energy);
            }
            list.add(entry);
        });
        ListTag stored = new ListTag();
        pools.forEach((network, pool) -> {
            CompoundTag entry = new CompoundTag();
            entry.putUUID("network", network);
            entry.putLong("energy", pool.amount);
            stored.add(entry);
        });
        tag.putInt("DataVersion", 1);
        tag.put("batteries", list);
        tag.put("networks", stored);
        return tag;
    }

    public static BatteryIndex load(CompoundTag tag) {
        BatteryIndex index = new BatteryIndex();
        for (Tag element : tag.getList("batteries", Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag) element;
            ResourceLocation dimension = ResourceLocation.tryParse(entry.getString("dimension"));
            int tier = entry.getInt("tier");
            if (dimension == null || tier < 1 || tier > BusTier.OF_MACHINES.size()) continue;
            GlobalPos pos = GlobalPos.of(ResourceKey.create(Registries.DIMENSION, dimension), BlockPos.of(entry.getLong("pos")));
            Battery battery = new Battery(BusTier.byOrdinal(tier - 1));
            if (entry.hasUUID("network") && entry.hasUUID("linkedBy")) {
                battery.network = entry.getUUID("network");
                battery.linkedBy = entry.getUUID("linkedBy");
                index.pools.computeIfAbsent(battery.network, id -> index.new Pool()).join(pos, battery);
            } else {
                battery.energy = Math.max(0, entry.getLong("energy"));
            }
            index.batteries.put(pos, battery);
        }
        for (Tag element : tag.getList("networks", Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag) element;
            Pool pool = entry.hasUUID("network") ? index.pools.get(entry.getUUID("network")) : null;
            if (pool != null) pool.amount = Math.max(0, entry.getLong("energy"));
        }
        return index;
    }

    private static final class Battery {
        private BusTier tier;
        private @Nullable Group group;
        private @Nullable UUID network;
        private @Nullable UUID linkedBy;
        /** Only while the battery is not linked. */
        private long energy;

        private Battery(BusTier tier) {
            this.tier = tier;
        }

        private boolean joins(@Nullable Battery other) {
            return other != null && other.tier == tier && Objects.equals(other.network, network);
        }
    }

    /**
     * Batteries that touch, and have the same tier and network. It is found in the index and not in the world, so it is
     * complete while some of its chunks are unloaded. It fills from its lowest layer up, but only for the eye: the energy
     * is in the {@link Pool}, or spread evenly while there is no network.
     */
    public final class Group {
        private final List<GlobalPos> members = new ArrayList<>();
        private final BusTier tier;
        private final @Nullable UUID network;
        /** How many members are below each layer, then all. The first layer is the one of the root. */
        private final int[] below;
        private boolean valid = true;
        /** Only without a network. */
        private long energy;

        private Group(GlobalPos origin, Battery first) {
            tier = first.tier;
            network = first.network;
            ArrayDeque<GlobalPos> queue = new ArrayDeque<>();
            first.group = this;
            queue.add(origin);
            GlobalPos pos;
            while ((pos = queue.poll()) != null) {
                members.add(pos);
                for (Direction side : Direction.values()) {
                    GlobalPos next = relative(pos, side);
                    Battery battery = batteries.get(next);
                    if (!first.joins(battery) || battery.group == this) continue;
                    battery.group = this;
                    queue.add(next);
                }
            }
            members.sort(Comparator.<GlobalPos>comparingInt(member -> member.pos().getY()).thenComparingInt(member -> member.pos().getX()).thenComparingInt(member -> member.pos().getZ()));
            int bottom = root().pos().getY();
            below = new int[members.get(members.size() - 1).pos().getY() - bottom + 2];
            for (GlobalPos member : members) below[member.pos().getY() - bottom + 1]++;
            for (int layer = 1; layer < below.length; layer++) below[layer] += below[layer - 1];
            if (network == null) share();
        }

        private void share() {
            for (GlobalPos member : members) energy += batteries.get(member).energy;
            for (int i = 0; i < members.size(); i++) {
                Battery battery = batteries.get(members.get(i));
                long part = energy / members.size() + (i < energy % members.size() ? 1 : 0);
                if (battery.energy == part) continue;
                battery.energy = part;
                setDirty();
            }
        }

        /** Its lowest corner, which stands for all of it. */
        public GlobalPos root() {
            return members.get(0);
        }

        /** From the bottom up. */
        public List<GlobalPos> members() {
            return Collections.unmodifiableList(members);
        }

        public int size() {
            return members.size();
        }

        public BusTier tier() {
            return tier;
        }

        public @Nullable UUID network() {
            return network;
        }

        public long capacity() {
            return members.size() * BatteryIndex.capacity(tier);
        }

        public long energy() {
            return network == null ? energy : pools.get(network).share(capacity());
        }

        /** How full the layer at that height is, in steps. A layer with anything in it shows at least one. */
        public int charge(int y, int steps) {
            int layer = y - root().pos().getY();
            double capacity = BatteryIndex.capacity(tier);
            double fill = (energy() - below[layer] * capacity) / ((below[layer + 1] - below[layer]) * capacity);
            return (int) Math.ceil(Math.max(0, Math.min(1, fill)) * steps);
        }
    }

    /** The energy of all batteries on one network. */
    public final class Pool extends SnapshotParticipant<Long> implements EnergyStorage {
        private final Set<GlobalPos> members = new LinkedHashSet<>();
        /** How many members are in each dimension. */
        private final Map<ResourceKey<Level>, Integer> dimensions = new HashMap<>();
        /** How many batteries of each tier are members. */
        private final int[] tiers = new int[BusTier.OF_MACHINES.size()];
        /** More than the capacity after that was lowered. Nothing is lost then. */
        private long amount;

        private void join(GlobalPos pos, Battery battery) {
            members.add(pos);
            dimensions.merge(pos.dimension(), 1, Integer::sum);
            tiers[battery.tier.ordinal()]++;
        }

        /** Whether the batteries work with something in that dimension. */
        public boolean supplies(ResourceKey<Level> dimension) {
            return Settings.BATTERIES.on() && (Settings.BETWEEN_DIMENSIONS.on() || dimensions.containsKey(dimension));
        }

        /** Rounds down. What rounding leaves stays in the pool, so the last battery to leave takes it. */
        private long share(Battery battery) {
            return share(BatteryIndex.capacity(battery.tier));
        }

        private long share(long capacity) {
            return BigInteger.valueOf(amount).multiply(BigInteger.valueOf(capacity)).divide(BigInteger.valueOf(getCapacity())).longValue();
        }

        @Override
        public long insert(long maxAmount, Transaction transaction) {
            long inserted = Math.min(maxAmount, getCapacity() - amount);
            if (inserted <= 0) return 0;
            updateSnapshots(transaction);
            amount += inserted;
            return inserted;
        }

        @Override
        public long extract(long maxAmount, Transaction transaction) {
            long extracted = Math.min(maxAmount, amount);
            if (extracted <= 0) return 0;
            updateSnapshots(transaction);
            amount -= extracted;
            return extracted;
        }

        /** For commands. */
        public void set(long energy) {
            amount = energy;
            setDirty();
        }

        /** Takes back what a machine refused after all, also above the capacity. */
        public void putBack(long rest) {
            amount += rest;
            setDirty();
        }

        @Override
        public long getAmount() {
            return amount;
        }

        @Override
        public long getCapacity() {
            long capacity = 0;
            for (int i = 0; i < tiers.length; i++) capacity += tiers[i] * BatteryIndex.capacity(BusTier.byOrdinal(i));
            return capacity;
        }

        @Override
        protected Long createSnapshot() {
            return amount;
        }

        @Override
        protected void readSnapshot(Long snapshot) {
            amount = snapshot;
        }

        @Override
        protected void onFinalCommit() {
            setDirty();
        }
    }
}
