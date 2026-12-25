package com.github.drewchase.fabric.transpo.storage;
//? if !(neoforge && >=1.21.9) {

import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.Supplier;

/**
 * One of our storages for fluids. Others only see and move whole thousandths of a bucket. If it has {@link Slots}, the first tank
 * is always empty and takes everything, and more follow with what can be taken out.
 */
record ExposedFluids(Supplier<? extends @Nullable Storage<FluidKey>> source) implements IFluidHandler, Exposed<Storage<FluidKey>> {
    @Override
    public int getTanks() {
        return storage() instanceof Slots<FluidKey> slots ? 1 + slots.resources().size() : 1;
    }

    @Override
    public @NotNull FluidStack getFluidInTank(int index) {
        Storage<FluidKey> storage = storage();
        FluidKey fluid = null;
        long held = 0;
        if (storage instanceof FluidStorage tank && !tank.isEmpty()) {
            fluid = tank.getResource();
            held = tank.getAmount();
        } else if (storage instanceof Slots<FluidKey> slots) {
            List<FluidKey> fluids = index == 0 ? List.of() : slots.resources();
            if (index > 0 && index <= fluids.size()) {
                fluid = fluids.get(index - 1);
                held = slots.amount(fluid);
            }
        }
        int amount = FluidUnits.units(held);
        return amount == 0 ? FluidStack.EMPTY : FluidUnits.stack(fluid, amount);
    }

    @Override
    public int getTankCapacity(int index) {
        Storage<FluidKey> storage = storage();
        return storage instanceof FluidStorage tank ? FluidUnits.units(tank.getCapacity()) : storage instanceof Slots<FluidKey> slots ? FluidUnits.units(slots.capacity()) : 0;
    }

    @Override
    public boolean isFluidValid(int index, @NotNull FluidStack stack) {
        return true;
    }

    @Override
    public int fill(FluidStack stack, FluidAction action) {
        return stack.isEmpty() ? 0 : move(FluidUnits.key(stack), stack.getAmount(), action, true);
    }

    @Override
    public @NotNull FluidStack drain(FluidStack stack, FluidAction action) {
        FluidKey fluid = FluidUnits.key(stack);
        int drained = fluid.isBlank() ? 0 : move(fluid, stack.getAmount(), action, false);
        return drained == 0 ? FluidStack.EMPTY : FluidUnits.stack(fluid, drained);
    }

    @Override
    public @NotNull FluidStack drain(int maxAmount, FluidAction action) {
        for (int i = 0; i < getTanks(); i++) {
            FluidStack there = getFluidInTank(i);
            if (there.isEmpty()) continue;
            there.setAmount(maxAmount);
            return drain(there, action);
        }
        return FluidStack.EMPTY;
    }

    private int move(FluidKey fluid, int amount, FluidAction action, boolean in) {
        Storage<FluidKey> tank = storage();
        if (tank == null || amount <= 0) return 0;
        int possible = attempt(tank, fluid, amount, in, false);
        return possible <= 0 || action.simulate() ? possible : attempt(tank, fluid, possible, in, true);
    }

    private static int attempt(Storage<FluidKey> tank, FluidKey fluid, int amount, boolean in, boolean commit) {
        try (Transaction transaction = Transaction.openAnywhere()) {
            long wanted = amount * FluidUnits.UNIT;
            long moved = in ? tank.insert(fluid, wanted, transaction) : tank.extract(fluid, wanted, transaction);
            if (commit) transaction.commit();
            return FluidUnits.units(moved);
        }
    }
}
//?}
