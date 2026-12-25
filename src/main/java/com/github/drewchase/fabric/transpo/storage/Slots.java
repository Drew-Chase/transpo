package com.github.drewchase.fabric.transpo.storage;

import java.util.ArrayList;
import java.util.List;

/**
 * A storage that shows other mods what can be taken out of it, one resource at a time. Where a loader counts slots, there are more in
 * front that always look empty, and everything goes in there: {@link #INPUTS} for items, one for fluids.
 */
public interface Slots<R> extends Storage<R> {
    /** Some pipes plan ahead and count a slot as taken while an item is on its way to it, so one alone would let only one kind through. */
    int INPUTS = 9;

    /** What can be taken out. */
    List<R> resources();

    /**
     * The same as others count it, in parts no larger than a stack. Pipes walk over them slot by slot while they take things out, so every
     * part keeps its place for the rest of the tick, even if nothing is left of it.
     */
    List<Part<R>> parts();

    /** Takes something out of one of the {@link #parts()}. */
    long extractPart(int part, long maxAmount, Transaction transaction);

    /**
     * How much of a resource the slots before this one promised to a pipe that only tries, because it may add them all up. A slot that is
     * tried without those before it promises all there is.
     */
    long promised(R resource, int slot, long slotSize);

    void promise(R resource, int slot, long amount);

    long amount(R resource);

    long capacity();

    @Override
    default Iterable<? extends View<R>> views() {
        List<View<R>> views = new ArrayList<>();
        for (R resource : resources()) views.add(new Slot<>(this, resource));
        return views;
    }

    record Part<R>(R resource, long amount) {
    }

    record Slot<R>(Slots<R> slots, R resource) implements View<R> {
        @Override
        public R getResource() {
            return resource;
        }

        @Override
        public long extract(R resource, long maxAmount, Transaction transaction) {
            return slots.extract(resource, maxAmount, transaction);
        }
    }
}
