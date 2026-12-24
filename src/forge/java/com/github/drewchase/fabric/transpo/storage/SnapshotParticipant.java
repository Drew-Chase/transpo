package com.github.drewchase.fabric.transpo.storage;

//? if neoforge && >=1.21.9 {
/*import net.neoforged.neoforge.transfer.transaction.SnapshotJournal;

/^* Something that changes in transactions. It remembers its state before the first change, to go back to it. ^/
public abstract class SnapshotParticipant<T> {
    private final Journal journal = new Journal();

    protected abstract T createSnapshot();

    protected abstract void readSnapshot(T snapshot);

    /^* Runs once after the outermost transaction with a change was committed. ^/
    protected void onFinalCommit() {
    }

    /^* Must be called before every change. ^/
    public final void updateSnapshots(Transaction transaction) {
        journal.updateSnapshots(transaction.context());
    }

    private final class Journal extends SnapshotJournal<T> {
        @Override
        protected T createSnapshot() {
            return SnapshotParticipant.this.createSnapshot();
        }

        @Override
        protected void revertToSnapshot(T snapshot) {
            readSnapshot(snapshot);
        }

        @Override
        protected void onRootCommit(T original) {
            onFinalCommit();
        }
    }
}
*///?} else {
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
//?}
