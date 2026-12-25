package com.github.drewchase.fabric.transpo.persistence;

import com.github.drewchase.fabric.transpo.compat.ModSavedData;
import com.github.drewchase.fabric.transpo.bus.BusTier;
import com.github.drewchase.fabric.transpo.config.Settings;
import com.github.drewchase.fabric.transpo.storage.EnergyStorage;
import com.github.drewchase.fabric.transpo.storage.SnapshotParticipant;
import com.github.drewchase.fabric.transpo.storage.Transaction;
import com.github.drewchase.fabric.transpo.transfer.Network;
import net.minecraft.core.BlockPos;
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
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * The only source of truth for networked batteries and the energy in them. A network's batteries share one {@link Pool},
 * so moving energy costs the same with one battery or a thousand, and works while their chunks are unloaded. A battery
 * that leaves the pool takes a share that matches its part of the capacity.
 */
public class BatteryIndex extends ModSavedData {
    private final Map<GlobalPos, Battery> batteries = new HashMap<>();
    private final Map<UUID, Pool> pools = new HashMap<>();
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

    /** The energy this battery holds, or would keep if it left its network now. */
    public long energy(GlobalPos pos) {
        Battery battery = batteries.get(pos);
        if (battery == null) return 0;
        return battery.network == null ? battery.energy : pools.get(battery.network).share(battery);
    }

    public void place(GlobalPos pos, BusTier tier) {
        if (tier(pos) == tier) return;
        remove(pos);
        batteries.put(pos, new Battery(tier));
        setDirty();
    }

    /** Sets the energy of a battery that is not linked. */
    public void fill(GlobalPos pos, long energy) {
        Battery battery = batteries.get(pos);
        if (battery == null || battery.network != null) return;
        battery.energy = Math.max(0, energy);
        setDirty();
    }

    /** Forgets the battery along with its energy. Read {@link #energy} first to keep it. */
    public void remove(GlobalPos pos) {
        unlink(pos);
        if (batteries.remove(pos) != null) setDirty();
    }

    public void link(GlobalPos pos, UUID network, UUID linkedBy) {
        Battery battery = batteries.get(pos);
        if (battery == null) return;
        unlink(pos);
        battery.linkedBy = linkedBy;
        battery.network = network;
        Pool pool = pools.computeIfAbsent(network, id -> new Pool());
        pool.join(pos, battery);
        pool.amount += battery.energy;
        battery.energy = 0;
        changed(network);
    }

    public void unlink(GlobalPos pos) {
        Battery battery = batteries.get(pos);
        if (battery == null || battery.network == null) return;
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
        changed(network);
    }

    public void unlinkAll(UUID network) {
        Pool pool = pools.get(network);
        if (pool != null) List.copyOf(pool.members).forEach(this::unlink);
    }

    public void unlinkRevoked(MinecraftServer server, Network network) {
        Pool pool = pools.get(network.getId());
        if (pool == null) return;
        for (GlobalPos pos : List.copyOf(pool.members)) {
            if (ControllerIndex.revoked(server, network, batteries.get(pos).linkedBy)) unlink(pos);
        }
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
        private final BusTier tier;
        private @Nullable UUID network;
        private @Nullable UUID linkedBy;
        /** Only while the battery is not linked. */
        private long energy;

        private Battery(BusTier tier) {
            this.tier = tier;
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
            return BigInteger.valueOf(amount).multiply(BigInteger.valueOf(BatteryIndex.capacity(battery.tier))).divide(BigInteger.valueOf(getCapacity())).longValue();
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
