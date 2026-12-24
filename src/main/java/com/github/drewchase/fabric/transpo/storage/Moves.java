package com.github.drewchase.fabric.transpo.storage;

/** Complete operations on storages, for code that is not part of a transaction itself. */
public final class Moves {
    private Moves() {
    }

    public static <R> long insert(Storage<R> storage, R resource, long maxAmount) {
        if (storage instanceof Storage.Immediate<R> immediate) return immediate.insertNow(resource, maxAmount);
        try (Transaction transaction = Transaction.openOuter()) {
            long inserted = storage.insert(resource, maxAmount, transaction);
            transaction.commit();
            return inserted;
        }
    }

    public static <R> long extract(Storage<R> storage, R resource, long maxAmount) {
        if (storage instanceof Storage.Immediate<R> immediate) return immediate.extractNow(resource, maxAmount);
        try (Transaction transaction = Transaction.openOuter()) {
            long extracted = storage.extract(resource, maxAmount, transaction);
            transaction.commit();
            return extracted;
        }
    }

    /** Moves as much as the target takes, if the source has it. Returns how much arrived. */
    public static <R> long move(Storage<R> from, Storage<R> to, R resource, long maxAmount) {
        if (from instanceof Storage.Immediate<R> || to instanceof Storage.Immediate<R>) return moveNow(from, to, resource, maxAmount);
        long wanted = maxAmount;
        // The source may count in larger units than the target, and then only has a little less.
        for (int attempt = 0; attempt < 2 && wanted > 0; attempt++) {
            try (Transaction transaction = Transaction.openOuter()) {
                long amount = to.insert(resource, wanted, transaction);
                wanted = amount <= 0 ? 0 : from.extract(resource, amount, transaction);
                if (wanted != amount) continue;
                if (amount > 0) transaction.commit();
                return amount;
            }
        }
        return 0;
    }

    /** Asks first, then takes out and puts in. What the target refuses after all goes back, so nothing is made or lost. */
    private static <R> long moveNow(Storage<R> from, Storage<R> to, R resource, long maxAmount) {
        long amount;
        try (Transaction transaction = Transaction.openOuter()) {
            amount = to.insert(resource, maxAmount, transaction);
        }
        if (amount <= 0) return 0;
        long taken = extract(from, resource, amount);
        if (taken <= 0) return 0;
        long moved = insert(to, resource, taken);
        if (moved < taken) insert(from, resource, taken - moved);
        return moved;
    }
}
