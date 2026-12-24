package com.github.drewchase.fabric.transpo.storage;

import java.util.ArrayList;
import java.util.List;

/** Something that changes in transactions. It remembers its state before the first change, to go back to it. */
public abstract class SnapshotParticipant<T> {
    /** One for each open transaction that changed this, by depth. Null where a transaction did not. */
    private final List<T> snapshots = new ArrayList<>(1);

    protected abstract T createSnapshot();

    protected abstract void readSnapshot(T snapshot);

    /** Runs once after the outermost transaction with a change was committed. */
    protected void onFinalCommit() {
    }

    /** Must be called before every change. */
    public final void updateSnapshots(Transaction transaction) {
        int depth = transaction.depth();
        while (snapshots.size() <= depth) snapshots.add(null);
        if (snapshots.get(depth) != null) return;
        transaction.changed(this);
        snapshots.set(depth, createSnapshot());
    }

    final void undo(int depth) {
        readSnapshot(snapshots.set(depth, null));
    }

    final void keep() {
        snapshots.set(0, null);
    }

    /** Hands the snapshot to the transaction around this one. Returns whether that one had none. */
    final boolean moveOut(int depth) {
        T snapshot = snapshots.set(depth, null);
        if (snapshots.get(depth - 1) != null) return false;
        snapshots.set(depth - 1, snapshot);
        return true;
    }
}
