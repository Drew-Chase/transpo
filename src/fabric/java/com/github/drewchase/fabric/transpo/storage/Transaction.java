package com.github.drewchase.fabric.transpo.storage;

import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;

/**
 * A group of changes to storages that happen together or not at all. Closing it without {@link #commit} undoes them. The
 * loader's own transactions do the work where it has some, so storages of other mods take part too.
 */
public final class Transaction implements AutoCloseable {
    private final TransactionContext context;

    private Transaction(TransactionContext context) {
        this.context = context;
    }

    public static Transaction openOuter() {
        return new Transaction(net.fabricmc.fabric.api.transfer.v1.transaction.Transaction.openOuter());
    }

    /** For questions that may come up while another mod has a transaction open. */
    public static Transaction openAnywhere() {
        return new Transaction(net.fabricmc.fabric.api.transfer.v1.transaction.Transaction.openNested(net.fabricmc.fabric.api.transfer.v1.transaction.Transaction.getCurrentUnsafe()));
    }

    public static boolean isOpen() {
        return net.fabricmc.fabric.api.transfer.v1.transaction.Transaction.isOpen();
    }

    /** The transaction another mod opened before it called one of our storages. It cannot be committed or closed here. */
    static Transaction of(TransactionContext context) {
        return new Transaction(context);
    }

    TransactionContext context() {
        return context;
    }

    public void commit() {
        ((net.fabricmc.fabric.api.transfer.v1.transaction.Transaction) context).commit();
    }

    @Override
    public void close() {
        ((net.fabricmc.fabric.api.transfer.v1.transaction.Transaction) context).close();
    }
}
