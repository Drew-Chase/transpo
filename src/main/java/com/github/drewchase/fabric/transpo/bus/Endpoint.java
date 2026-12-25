package com.github.drewchase.fabric.transpo.bus;

import com.github.drewchase.fabric.transpo.storage.Both;
import com.github.drewchase.fabric.transpo.storage.Moves;
import com.github.drewchase.fabric.transpo.storage.Storage;
import com.github.drewchase.fabric.transpo.storage.Transaction;
import it.unimi.dsi.fastutil.objects.Object2LongLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2LongMap;
import it.unimi.dsi.fastutil.objects.Object2LongMaps;
import org.jetbrains.annotations.Nullable;

import java.util.function.LongConsumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * A storage at the end of a route. It is looked up for every operation, because the block may change in between. The outlet is where
 * a pipe of another mod takes goods from the bus itself, and null while nothing does.
 */
public record Endpoint<R>(Supplier<? extends @Nullable Storage<R>> source, Supplier<? extends @Nullable Buffer<R>> outlet) {
    Endpoint(Supplier<? extends @Nullable Storage<R>> source) {
        this(source, () -> null);
    }

    /** What could come out right now, up to {@code limit} of each resource. */
    Object2LongMap<R> contents(long limit, Predicate<R> filter) {
        Storage<R> storage = source.get();
        if (storage == null || !storage.supportsExtraction()) return Object2LongMaps.emptyMap();
        Object2LongLinkedOpenHashMap<R> contents = null;
        try (Transaction transaction = Transaction.openOuter()) {
            for (Storage.View<R> view : storage.views()) {
                R resource = view.getResource();
                if (!filter.test(resource)) continue;
                long found = contents == null ? 0 : contents.getLong(resource);
                if (found >= limit) continue;
                long extracted = view.extract(resource, limit - found, transaction);
                if (extracted <= 0) continue;
                if (contents == null) contents = new Object2LongLinkedOpenHashMap<>();
                contents.addTo(resource, extracted);
            }
        }
        return contents == null ? Object2LongMaps.emptyMap() : contents;
    }

    /** Tries out an insertion as part of a transaction. */
    long insert(R resource, long amount, Transaction transaction) {
        Storage<R> storage = target();
        return storage == null ? 0 : storage.insert(resource, amount, transaction);
    }

    long insert(R resource, long amount) {
        Storage<R> storage = target();
        return storage == null ? 0 : Moves.insert(storage, resource, amount);
    }

    long extract(R resource, long amount) {
        Storage<R> storage = source.get();
        return storage == null ? 0 : Moves.extract(storage, resource, amount);
    }

    /** The rest is what neither side took in the end. */
    long moveTo(Endpoint<R> other, R resource, long amount, LongConsumer rest) {
        Storage<R> from = source.get();
        Storage<R> to = other.target();
        return from == null || to == null ? 0 : Moves.move(from, to, resource, amount, rest);
    }

    private @Nullable Storage<R> target() {
        Storage<R> storage = source.get();
        if (storage != null && !storage.supportsInsertion()) storage = null;
        Storage<R> outlet = this.outlet.get();
        return outlet == null ? storage : storage == null ? outlet : Both.of(storage, outlet);
    }
}
