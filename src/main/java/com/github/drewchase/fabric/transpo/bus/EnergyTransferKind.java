package com.github.drewchase.fabric.transpo.bus;

import com.github.drewchase.fabric.transpo.block.entity.NetworkControllerBlockEntity;
import com.github.drewchase.fabric.transpo.config.Settings;
import com.github.drewchase.fabric.transpo.persistence.BatteryIndex;
import com.github.drewchase.fabric.transpo.storage.BlockStorages;
import com.github.drewchase.fabric.transpo.storage.Energy;
import com.github.drewchase.fabric.transpo.storage.EnergyStorage;
import com.github.drewchase.fabric.transpo.storage.Moves;
import com.github.drewchase.fabric.transpo.transfer.TransferType;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/** Moves Team Reborn energy (E). Transfers are instant, so a cable only holds what neither side took. */
public final class EnergyTransferKind implements TransferKind<Energy> {
    public static final EnergyTransferKind INSTANCE = new EnergyTransferKind();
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
    public boolean enabled() {
        return Settings.ENERGY.on();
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
        long rate = Settings.cableRate(tier);
        return rate == 0 ? UNLIMITED : rate;
    }

    /** What the cable moves in a second, because some mods bring their energy only every few ticks. */
    @Override
    public long buffer(BusTier tier) {
        long amount = amount(tier);
        return amount == UNLIMITED ? 1 << 22 : amount * TICKS_PER_SECOND;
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
    public BlockStorages.Lookup<EnergyStorage> lookup() {
        return BlockStorages.ENERGY;
    }

    @Override
    public Endpoint<Energy> storage(BatteryIndex.Pool pool) {
        return new Endpoint<>(() -> pool);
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
        return Energy.E;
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
}
