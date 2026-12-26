package com.github.drewchase.fabric.transpo.block.entity;

import com.github.drewchase.fabric.transpo.block.entity.DebugChannel.Mode;
import com.github.drewchase.fabric.transpo.bus.EnergyTransferKind;
import com.github.drewchase.fabric.transpo.bus.FluidTransferKind;
import com.github.drewchase.fabric.transpo.bus.ItemTransferKind;
import com.github.drewchase.fabric.transpo.compat.ModBlockEntity;
import com.github.drewchase.fabric.transpo.network.DebugPackets.DebugRow;
import com.github.drewchase.fabric.transpo.network.DebugPackets.DebugState;
import com.github.drewchase.fabric.transpo.registry.TranspoRegistries;
import com.github.drewchase.fabric.transpo.storage.BlockStorages;
import com.github.drewchase.fabric.transpo.storage.Energy;
import com.github.drewchase.fabric.transpo.storage.EnergyStorage;
import com.github.drewchase.fabric.transpo.storage.FluidKey;
import com.github.drewchase.fabric.transpo.storage.FluidStorage;
import com.github.drewchase.fabric.transpo.storage.ItemKey;
import com.github.drewchase.fabric.transpo.storage.Transaction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;

import java.util.List;

/** Makes and deletes energy, items and fluid, each with its own {@link DebugChannel}. */
public class DebugBlockEntity extends ModBlockEntity {
    public static final int ENERGY = 0;
    public static final int ITEMS = 1;
    public static final int FLUID = 2;
    /** Thousandths of a bucket, which is how the screen counts fluid. */
    public static final long UNIT = FluidStorage.BUCKET / 1000;
    private static final long[] MOST = {2_000_000_000, 10_000, 2_000_000_000};

    private final DebugChannel<Energy> energy = new DebugChannel<>(EnergyTransferKind.INSTANCE, BlockStorages.ENERGY, 1000, Energy.E);
    private final DebugChannel<ItemKey> items = new DebugChannel<>(ItemTransferKind.INSTANCE, BlockStorages.ITEMS, 1, null);
    private final DebugChannel<FluidKey> fluid = new DebugChannel<>(FluidTransferKind.INSTANCE, BlockStorages.FLUIDS, 100 * UNIT, null);
    private final EnergyStorage power = new Power();

    public DebugBlockEntity(BlockPos pos, BlockState state) {
        super(TranspoRegistries.DEBUG_BLOCK_ENTITY, pos, state);
    }

    public DebugChannel<Energy> energy() {
        return energy;
    }

    public EnergyStorage power() {
        return power;
    }

    public DebugChannel<ItemKey> items() {
        return items;
    }

    public DebugChannel<FluidKey> fluid() {
        return fluid;
    }

    /** The largest amount per tick, as the screen counts it. */
    public static long most(int channel) {
        return MOST[channel];
    }

    public void tick(ServerLevel level, BlockPos pos) {
        energy.tick(level, pos);
        items.tick(level, pos);
        fluid.tick(level, pos);
    }

    /** The resource is the number of an item or fluid in its registry, and 0 is anything. Of that, nothing can be made, so it starts with cobblestone and water. */
    public void set(int channel, Mode mode, long amount, int resource) {
        long limit = Math.max(0, Math.min(MOST[channel], amount));
        switch (channel) {
            case ENERGY -> energy.set(mode, limit, Energy.E);
            case ITEMS -> {
                ItemKey item = ItemKey.of(BuiltInRegistries.ITEM.byId(resource));
                items.set(mode, limit, !item.isBlank() ? item : mode == Mode.MAKE ? ItemKey.of(Items.COBBLESTONE) : null);
            }
            case FLUID -> {
                FluidKey key = FluidKey.of(BuiltInRegistries.FLUID.byId(resource));
                fluid.set(mode, limit * UNIT, !key.isBlank() ? key : mode == Mode.MAKE ? FluidKey.of(Fluids.WATER) : null);
            }
            default -> {
                return;
            }
        }
        setChanged();
    }

    public DebugState state() {
        return new DebugState(worldPosition, List.of(
                row(energy, 1, 0),
                row(items, 1, items.resource() == null ? 0 : BuiltInRegistries.ITEM.getId(items.resource().getItem())),
                row(fluid, UNIT, fluid.resource() == null ? 0 : BuiltInRegistries.FLUID.getId(fluid.resource().getFluid()))));
    }

    private static DebugRow row(DebugChannel<?> channel, long unit, int resource) {
        return new DebugRow(channel.mode().ordinal(), channel.limit() / unit, resource, channel.rate() / unit, channel.total() / unit);
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.put("DebugEnergy", save(energy, new CompoundTag()));
        tag.put("DebugItems", save(items, items.resource() == null ? new CompoundTag() : items.resource().save()));
        tag.put("DebugFluid", save(fluid, fluid.resource() == null ? new CompoundTag() : fluid.resource().save()));
    }

    private static CompoundTag save(DebugChannel<?> channel, CompoundTag resource) {
        CompoundTag tag = new CompoundTag();
        tag.putInt("Mode", channel.mode().ordinal());
        tag.putLong("Amount", channel.limit());
        if (!resource.isEmpty()) tag.put("Resource", resource);
        return tag;
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        if (!tag.contains("DebugEnergy")) return;
        CompoundTag saved = tag.getCompound("DebugEnergy");
        energy.set(mode(saved), saved.getLong("Amount"), Energy.E);
        saved = tag.getCompound("DebugItems");
        ItemKey item = saved.contains("Resource") ? ItemKey.load(saved.getCompound("Resource")) : ItemKey.BLANK;
        items.set(mode(saved, item.isBlank()), saved.getLong("Amount"), item.isBlank() ? null : item);
        saved = tag.getCompound("DebugFluid");
        FluidKey key = saved.contains("Resource") ? FluidKey.load(saved.getCompound("Resource")) : FluidKey.BLANK;
        fluid.set(mode(saved, key.isBlank()), saved.getLong("Amount"), key.isBlank() ? null : key);
    }

    private static Mode mode(CompoundTag saved) {
        int mode = saved.getInt("Mode");
        return mode < 0 || mode >= Mode.values().length ? Mode.OFF : Mode.values()[mode];
    }

    /** The mod whose item it made may be gone. */
    private static Mode mode(CompoundTag saved, boolean anything) {
        Mode mode = mode(saved);
        return mode == Mode.MAKE && anything ? Mode.OFF : mode;
    }

    private final class Power implements EnergyStorage {
        @Override
        public boolean supportsInsertion() {
            return energy.supportsInsertion();
        }

        @Override
        public boolean supportsExtraction() {
            return energy.supportsExtraction();
        }

        @Override
        public long insert(long maxAmount, Transaction transaction) {
            return energy.insert(Energy.E, maxAmount, transaction);
        }

        @Override
        public long extract(long maxAmount, Transaction transaction) {
            return energy.extract(Energy.E, maxAmount, transaction);
        }

        @Override
        public long getAmount() {
            return energy.amount(Energy.E);
        }

        @Override
        public long getCapacity() {
            return energy.capacity();
        }
    }
}
