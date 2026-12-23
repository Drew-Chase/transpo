package com.github.drewchase.fabric.transpo.bus;

import com.github.drewchase.fabric.transpo.block.entity.NetworkControllerBlockEntity;
import com.github.drewchase.fabric.transpo.persistence.BatteryIndex;
import com.github.drewchase.fabric.transpo.transfer.TransferType;
import it.unimi.dsi.fastutil.objects.Object2LongLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2LongMap;
import it.unimi.dsi.fastutil.objects.Object2LongMaps;
import net.fabricmc.fabric.api.lookup.v1.block.BlockApiCache;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;
import team.reborn.energy.api.EnergyStorage;

import java.util.Locale;
import java.util.function.Predicate;
import java.util.function.Supplier;

/** Moves Team Reborn energy (E). Transfers are instant, so a cable never holds any. */
public final class EnergyTransferKind implements TransferKind<EnergyTransferKind.Energy> {
    public static final EnergyTransferKind INSTANCE = new EnergyTransferKind();
    private static final long[] RATE = {256, 2_048, 16_384, 131_072};
    private static final int TICKS_PER_SECOND = 20;

    private EnergyTransferKind() {
    }

    public static String energy(long amount) {
        if (amount < 10_000) return amount + " E";
        if (amount < 1_000_000) return String.format(Locale.ROOT, "%.1fk E", Math.floor(amount / 100.0) / 10);
        if (amount < 1_000_000_000) return String.format(Locale.ROOT, "%.1fM E", Math.floor(amount / 100_000.0) / 10);
        return String.format(Locale.ROOT, "%.1fB E", Math.floor(amount / 100_000_000.0) / 10);
    }

    @Override
    public TransferType type() {
        return TransferType.ENERGY;
    }

    @Override
    public boolean instant() {
        return true;
    }

    @Override
    public boolean filterable() {
        return false;
    }

    @Override
    public long amount(BusTier tier) {
        return RATE[tier.ordinal()];
    }

    @Override
    public int interval(BusTier tier) {
        return 1;
    }

    /** Rates read as E/t, so a rate per second divides by the ticks in one. */
    @Override
    public long unit() {
        return TICKS_PER_SECOND;
    }

    @Override
    public String format(long amount) {
        return energy(amount);
    }

    @Override
    public Endpoint<Energy> endpoint(ServerLevel level, BlockPos pos, Direction side) {
        BlockApiCache<EnergyStorage, Direction> cache = BlockApiCache.create(EnergyStorage.SIDED, level, pos);
        return new EnergyEndpoint(() -> cache.find(side));
    }

    @Override
    public Endpoint<Energy> storage(BatteryIndex.Pool pool) {
        return new EnergyEndpoint(() -> pool);
    }

    @Override
    public boolean supports(ServerLevel level, BlockPos pos, Direction side, FaceMode mode) {
        EnergyStorage storage = EnergyStorage.SIDED.find(level, pos, side);
        if (storage == null) return false;
        return switch (mode) {
            case IGNORE -> true;
            case PULL -> storage.supportsExtraction();
            case PUSH -> storage.supportsInsertion();
        };
    }

    @Override
    public boolean exposes(Level level, BlockPos pos, Direction side) {
        return EnergyStorage.SIDED.find(level, pos, side) != null;
    }

    @Override
    public @Nullable BlockPos partner(ServerLevel level, BlockPos pos) {
        return null;
    }

    @Override
    public CompoundTag save(Energy resource) {
        return new CompoundTag();
    }

    @Override
    public Energy load(CompoundTag tag) {
        return Energy.ENERGY;
    }

    @Override
    public void drop(ServerLevel level, BlockPos pos, Energy resource, long amount) {
    }

    @Override
    public void passed(ServerLevel level, BlockPos controller, Energy resource) {
        if (level.getBlockEntity(controller) instanceof NetworkControllerBlockEntity blockEntity) blockEntity.display(icon(resource));
    }

    @Override
    public boolean matches(BusFilter filter, Energy resource) {
        return true;
    }

    @Override
    public Item icon(Energy resource) {
        return Items.REDSTONE;
    }

    /** Energy has no variants, so there is one resource. */
    public enum Energy {
        ENERGY
    }

    private record EnergyEndpoint(Supplier<@Nullable EnergyStorage> source) implements Endpoint<Energy> {
        @Override
        public Object2LongMap<Energy> contents(long limit, Predicate<Energy> filter) {
            EnergyStorage storage = source.get();
            if (storage == null || !storage.supportsExtraction()) return Object2LongMaps.emptyMap();
            long available;
            try (Transaction transaction = Transaction.openOuter()) {
                available = storage.extract(limit, transaction);
            }
            if (available <= 0) return Object2LongMaps.emptyMap();
            Object2LongMap<Energy> contents = new Object2LongLinkedOpenHashMap<>(1);
            contents.put(Energy.ENERGY, available);
            return contents;
        }

        @Override
        public long extract(Energy resource, long amount, TransactionContext transaction) {
            EnergyStorage storage = source.get();
            return storage == null || !storage.supportsExtraction() ? 0 : storage.extract(amount, transaction);
        }

        @Override
        public long insert(Energy resource, long amount, TransactionContext transaction) {
            EnergyStorage storage = source.get();
            return storage == null || !storage.supportsInsertion() ? 0 : storage.insert(amount, transaction);
        }
    }
}
