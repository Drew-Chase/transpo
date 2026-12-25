package com.github.drewchase.fabric.transpo.storage;

//? if neoforge && >=1.21.9 {
/*import net.neoforged.neoforge.transfer.transaction.TransactionContext;

/^* A group of changes to storages that happen together or not at all. NeoForge's own do the work, so storages of other mods take part. ^/
public final class Transaction implements AutoCloseable {
    private final TransactionContext context;

    private Transaction(TransactionContext context) {
        this.context = context;
    }

    public static Transaction openOuter() {
        return new Transaction(net.neoforged.neoforge.transfer.transaction.Transaction.open(null));
    }

    /^* For questions that may come up while a transaction is open. ^/
    @SuppressWarnings("deprecation")
    public static Transaction openAnywhere() {
        return openIn(net.neoforged.neoforge.transfer.transaction.Transaction.getCurrentOpenedTransaction());
    }

    static Transaction openIn(TransactionContext outer) {
        return new Transaction(net.neoforged.neoforge.transfer.transaction.Transaction.open(outer));
    }

    public static boolean isOpen() {
        return net.neoforged.neoforge.transfer.transaction.Transaction.getLifecycle() != net.neoforged.neoforge.transfer.transaction.Transaction.Lifecycle.NONE;
    }

    /^* The transaction another mod opened before it called one of our storages. It cannot be committed or closed here. ^/
    static Transaction of(TransactionContext context) {
        return new Transaction(context);
    }

    TransactionContext context() {
        return context;
    }

    public void commit() {
        ((net.neoforged.neoforge.transfer.transaction.Transaction) context).commit();
    }

    @Override
    public void close() {
        ((net.neoforged.neoforge.transfer.transaction.Transaction) context).close();
    }
}
*///?} else {
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * A group of changes to storages that happen together or not at all. Closing it without {@link #commit} undoes them.
 * Storages of other mods know nothing of it, see {@link Storage.Immediate}.
 */
public final class Transaction implements AutoCloseable {
    /** The innermost open transaction of each thread. A singleplayer game has a client and a server thread. */
    private static final ThreadLocal<Transaction> CURRENT = new ThreadLocal<>();

    private final @Nullable Transaction outer;
    private final int depth;
    private final List<SnapshotParticipant<?>> changed = new ArrayList<>();
    private boolean open = true;

    private Transaction(@Nullable Transaction outer) {
        this.outer = outer;
        depth = outer == null ? 0 : outer.depth + 1;
        CURRENT.set(this);
    }

    public static Transaction openOuter() {
        if (CURRENT.get() != null) throw new IllegalStateException("A transaction is already open on this thread");
        return new Transaction(null);
    }

    /** For calls from outside, which may come while we try something out ourselves. */
    public static Transaction openAnywhere() {
        return new Transaction(CURRENT.get());
    }

    public static boolean isOpen() {
        return CURRENT.get() != null;
    }

    int depth() {
        return depth;
    }

    void changed(SnapshotParticipant<?> participant) {
        if (!open || CURRENT.get() != this) throw new IllegalStateException("Only the innermost open transaction can change something");
        changed.add(participant);
    }

    public void commit() {
        end();
        if (outer != null) {
            for (SnapshotParticipant<?> participant : changed) if (participant.moveOut(depth)) outer.changed.add(participant);
            return;
        }
        for (SnapshotParticipant<?> participant : changed) participant.keep();
        for (SnapshotParticipant<?> participant : changed) participant.onFinalCommit();
    }

    @Override
    public void close() {
        if (!open) return;
        end();
        for (int i = changed.size() - 1; i >= 0; i--) changed.get(i).undo(depth);
    }

    private void end() {
        if (!open || CURRENT.get() != this) throw new IllegalStateException("Transactions must end from the inside out");
        open = false;
        if (outer == null) CURRENT.remove();
        else CURRENT.set(outer);
    }
}
//?}
