package com.github.drewchase.fabric.transpo.storage;

import java.util.List;

/**
 * Something that holds amounts of a resource: an inventory, a tank or a battery. Our own blocks implement it, and
 * {@link BlockStorages} wraps the storages of the game and of other mods. Changes count only once their transaction is
 * committed.
 */
public interface Storage<R> {
    default boolean supportsInsertion() {
        return true;
    }

    default boolean supportsExtraction() {
        return true;
    }

    /** Returns how much went in. */
    long insert(R resource, long maxAmount, Transaction transaction);

    /** Returns how much came out. */
    long extract(R resource, long maxAmount, Transaction transaction);

    /** The parts that hold something, such as the slots of an inventory. */
    default Iterable<? extends View<R>> views() {
        return List.of();
    }

    interface View<R> {
        R getResource();

        long extract(R resource, long maxAmount, Transaction transaction);
    }

    /**
     * A storage of a loader without transactions. It can only pretend to take part in one, so it promises amounts in a
     * transaction that is thrown away, and {@link Moves} uses these methods for real changes.
     */
    interface Immediate<R> extends Storage<R> {
        long insertNow(R resource, long maxAmount);

        long extractNow(R resource, long maxAmount);
    }
}
