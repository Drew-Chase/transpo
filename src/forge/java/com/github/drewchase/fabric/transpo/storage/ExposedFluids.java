package com.github.drewchase.fabric.transpo.storage;
//? if !(neoforge && >=1.21.9) {

import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.function.Supplier;

/** One of our tanks. Others only see and move whole thousandths of a bucket. */
record ExposedFluids(Supplier<? extends @Nullable Storage<FluidKey>> source) implements IFluidHandler, Exposed<Storage<FluidKey>> {
    private @Nullable FluidStorage tank() {
        return (FluidStorage) storage();
    }

    @Override
    public int getTanks() {
        return 1;
    }

    @Override
    public @NotNull FluidStack getFluidInTank(int index) {
        FluidStorage tank = tank();
        int amount = tank == null || tank.isEmpty() ? 0 : FluidUnits.units(tank.getAmount());
        return amount == 0 ? FluidStack.EMPTY : FluidUnits.stack(tank.getResource(), amount);
    }

    @Override
    public int getTankCapacity(int index) {
        FluidStorage tank = tank();
        return tank == null ? 0 : FluidUnits.units(tank.getCapacity());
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
        FluidStack there = getFluidInTank(0);
        if (there.isEmpty()) return FluidStack.EMPTY;
        there.setAmount(maxAmount);
        return drain(there, action);
    }

    private int move(FluidKey fluid, int amount, FluidAction action, boolean in) {
        FluidStorage tank = tank();
        if (tank == null || amount <= 0) return 0;
        int possible = attempt(tank, fluid, amount, in, false);
        return possible <= 0 || action.simulate() ? possible : attempt(tank, fluid, possible, in, true);
    }

    private static int attempt(FluidStorage tank, FluidKey fluid, int amount, boolean in, boolean commit) {
        try (Transaction transaction = Transaction.openAnywhere()) {
            long wanted = amount * FluidUnits.UNIT;
            long moved = in ? tank.insert(fluid, wanted, transaction) : tank.extract(fluid, wanted, transaction);
            if (commit) transaction.commit();
            return FluidUnits.units(moved);
        }
    }
}
//?}
