package com.github.drewchase.fabric.transpo.storage;

import net.minecraft.nbt.CompoundTag;

/** A tank for one fluid. */
public abstract class SimpleFluidStorage extends SnapshotParticipant<SimpleFluidStorage.Content> implements FluidStorage {
    private static final String KEY = "Fluid";

    public FluidKey fluid = FluidKey.BLANK;
    public long amount;

    @Override
    public long insert(FluidKey resource, long maxAmount, Transaction transaction) {
        if (resource.isBlank() || !fluid.isBlank() && !fluid.equals(resource)) return 0;
        long inserted = Math.min(maxAmount, getCapacity() - amount);
        if (inserted <= 0) return 0;
        updateSnapshots(transaction);
        fluid = resource;
        amount += inserted;
        return inserted;
    }

    @Override
    public long extract(FluidKey resource, long maxAmount, Transaction transaction) {
        long extracted = resource.isBlank() || !fluid.equals(resource) ? 0 : Math.min(maxAmount, amount);
        if (extracted <= 0) return 0;
        updateSnapshots(transaction);
        amount -= extracted;
        if (amount == 0) fluid = FluidKey.BLANK;
        return extracted;
    }

    /** Takes back what a machine refused after all, also above the capacity. */
    public void putBack(FluidKey resource, long rest) {
        fluid = resource;
        amount += rest;
        onFinalCommit();
    }

    @Override
    public FluidKey getResource() {
        return fluid;
    }

    @Override
    public long getAmount() {
        return amount;
    }

    /** Writes nothing for an empty tank, so its item stacks with new ones. */
    public void save(CompoundTag tag) {
        if (isEmpty()) return;
        CompoundTag content = new CompoundTag();
        content.put("variant", fluid.save());
        content.putLong("amount", amount);
        tag.put(KEY, content);
    }

    public void load(CompoundTag tag) {
        Content content = read(tag);
        fluid = content.fluid();
        amount = content.amount();
    }

    /** What a tank with this data holds, such as one that is an item. */
    public static Content read(CompoundTag tag) {
        CompoundTag content = tag.getCompound(KEY);
        FluidKey fluid = FluidKey.load(content.getCompound("variant"));
        return new Content(fluid, fluid.isBlank() ? 0 : content.getLong("amount"));
    }

    @Override
    protected Content createSnapshot() {
        return new Content(fluid, amount);
    }

    @Override
    protected void readSnapshot(Content snapshot) {
        fluid = snapshot.fluid();
        amount = snapshot.amount();
    }

    public record Content(FluidKey fluid, long amount) {
    }
}
