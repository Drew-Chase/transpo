package com.github.drewchase.fabric.transpo.storage;

/** Fills one storage, and then another with what is left. */
public class Both<R> implements Storage<R> {
    final Storage<R> first;
    final Storage<R> second;

    private Both(Storage<R> first, Storage<R> second) {
        this.first = first;
        this.second = second;
    }

    public static <R> Storage<R> of(Storage<R> first, Storage<R> second) {
        return first instanceof Immediate<R> || second instanceof Immediate<R> ? new Now<>(first, second) : new Both<>(first, second);
    }

    @Override
    public boolean supportsExtraction() {
        return false;
    }

    @Override
    public long insert(R resource, long maxAmount, Transaction transaction) {
        long inserted = first.insert(resource, maxAmount, transaction);
        return inserted < maxAmount ? inserted + second.insert(resource, maxAmount - inserted, transaction) : inserted;
    }

    @Override
    public long extract(R resource, long maxAmount, Transaction transaction) {
        return 0;
    }

    /** For a loader without transactions. */
    private static final class Now<R> extends Both<R> implements Immediate<R> {
        private Now(Storage<R> first, Storage<R> second) {
            super(first, second);
        }

        @Override
        public long insertNow(R resource, long maxAmount) {
            long inserted = Moves.insert(first, resource, maxAmount);
            return inserted < maxAmount ? inserted + Moves.insert(second, resource, maxAmount - inserted) : inserted;
        }

        @Override
        public long extractNow(R resource, long maxAmount) {
            return 0;
        }
    }
}
