package com.github.drewchase.fabric.transpo.storage;

/** Something that changes in transactions. It remembers its state before the first change, to go back to it. */
public abstract class SnapshotParticipant<T> {
    private final Journal journal = new Journal();

    protected abstract T createSnapshot();

    protected abstract void readSnapshot(T snapshot);

    /** Runs once after the outermost transaction with a change was committed. */
    protected void onFinalCommit() {
    }

    /** Must be called before every change. */
    public final void updateSnapshots(Transaction transaction) {
        journal.updateSnapshots(transaction.context());
    }

    private final class Journal extends net.fabricmc.fabric.api.transfer.v1.transaction.base.SnapshotParticipant<T> {
        @Override
        protected T createSnapshot() {
            return SnapshotParticipant.this.createSnapshot();
        }

        @Override
        protected void readSnapshot(T snapshot) {
            SnapshotParticipant.this.readSnapshot(snapshot);
        }

        @Override
        protected void onFinalCommit() {
            SnapshotParticipant.this.onFinalCommit();
        }
    }
}
