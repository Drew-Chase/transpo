package com.github.drewchase.fabric.transpo.storage;

import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;

import java.util.ArrayList;
import java.util.List;

/** The tanks of another mod. They count in thousandths of a bucket, so anything smaller stays where it is. See {@link HandlerItems}. */
final class HandlerFluids extends SnapshotParticipant<HandlerFluids.Promises> implements Storage.Immediate<FluidKey> {
    static final long UNIT = FluidStorage.BUCKET / 1000;

    private final IFluidHandler handler;
    private Promises promises = new Promises(new Object2IntOpenHashMap<>(), new Object2IntOpenHashMap<>());

    HandlerFluids(IFluidHandler handler) {
        this.handler = handler;
    }

    record Promises(Object2IntOpenHashMap<FluidKey> in, Object2IntOpenHashMap<FluidKey> out) {
        private Promises copy() {
            return new Promises(in.clone(), out.clone());
        }
    }

    static int units(long amount) {
        return (int) Math.min(amount / UNIT, Integer.MAX_VALUE);
    }

    static FluidStack stack(FluidKey fluid, int amount) {
        return new FluidStack(fluid.getFluid(), amount, fluid.data() == null ? null : fluid.data().copy());
    }

    static FluidKey key(FluidStack stack) {
        return stack.isEmpty() ? FluidKey.BLANK : FluidKey.of(stack.getFluid(), stack.getTag() == null ? null : stack.getTag().copy());
    }

    @Override
    public long insert(FluidKey fluid, long maxAmount, Transaction transaction) {
        int promised = promises.in.getInt(fluid);
        // A single tank that was promised one fluid has no room for another.
        if (fluid.isBlank() || promised == 0 && !promises.in.isEmpty() && handler.getTanks() == 1) return 0;
        int total = (int) Math.min((long) promised + units(maxAmount), Integer.MAX_VALUE);
        int in = total == promised ? 0 : handler.fill(stack(fluid, total), IFluidHandler.FluidAction.SIMULATE);
        if (in <= promised) return 0;
        updateSnapshots(transaction);
        promises.in.put(fluid, in);
        return (in - promised) * UNIT;
    }

    @Override
    public long extract(FluidKey fluid, long maxAmount, Transaction transaction) {
        int promised = promises.out.getInt(fluid);
        int total = fluid.isBlank() ? 0 : (int) Math.min((long) promised + units(maxAmount), Integer.MAX_VALUE);
        int out = total == promised ? 0 : handler.drain(stack(fluid, total), IFluidHandler.FluidAction.SIMULATE).getAmount();
        if (out <= promised) return 0;
        updateSnapshots(transaction);
        promises.out.put(fluid, out);
        return (out - promised) * UNIT;
    }

    @Override
    public long insertNow(FluidKey fluid, long maxAmount) {
        int amount = units(maxAmount);
        return fluid.isBlank() || amount <= 0 ? 0 : handler.fill(stack(fluid, amount), IFluidHandler.FluidAction.EXECUTE) * UNIT;
    }

    @Override
    public long extractNow(FluidKey fluid, long maxAmount) {
        int amount = units(maxAmount);
        return fluid.isBlank() || amount <= 0 ? 0 : handler.drain(stack(fluid, amount), IFluidHandler.FluidAction.EXECUTE).getAmount() * UNIT;
    }

    @Override
    public Iterable<Storage.View<FluidKey>> views() {
        List<Storage.View<FluidKey>> views = new ArrayList<>();
        for (int tank = 0; tank < handler.getTanks(); tank++) {
            FluidStack stack = handler.getFluidInTank(tank);
            if (!stack.isEmpty()) views.add(new Tank(this, key(stack)));
        }
        return views;
    }

    /** Fluid comes out of whichever tank the handler likes, so the same fluid in two tanks is one supply. */
    private record Tank(HandlerFluids tanks, FluidKey fluid) implements Storage.View<FluidKey> {
        @Override
        public FluidKey getResource() {
            return fluid;
        }

        @Override
        public long extract(FluidKey fluid, long maxAmount, Transaction transaction) {
            return tanks.extract(fluid, maxAmount, transaction);
        }
    }

    @Override
    protected Promises createSnapshot() {
        return promises.copy();
    }

    @Override
    protected void readSnapshot(Promises snapshot) {
        promises = snapshot;
    }

    @Override
    protected void onFinalCommit() {
        promises = new Promises(new Object2IntOpenHashMap<>(), new Object2IntOpenHashMap<>());
        throw new IllegalStateException("Changes to storages of other mods must go through Moves");
    }
}
