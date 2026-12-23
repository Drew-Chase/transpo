package com.github.drewchase.fabric.transpo.block.entity;

import com.github.drewchase.fabric.transpo.transfer.ControllerMode;
import com.github.drewchase.fabric.transpo.transfer.Network;
import com.github.drewchase.fabric.transpo.transfer.TransferOrder;
import com.github.drewchase.fabric.transpo.transfer.TransferType;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

/** A block entity that links to networks through the controller screen. Callers check access first. Server only. */
public interface NetworkLinked {
    @Nullable Network getNetwork(TransferType type);

    /** Links the network's type to it. */
    void link(Network network, Player player);

    void unlink(TransferType type);

    /** Null for blocks without a direction. */
    default @Nullable ControllerMode getMode(TransferType type) {
        return null;
    }

    default void setMode(TransferType type, ControllerMode mode) {
    }

    default TransferOrder getOrder(TransferType type) {
        return TransferOrder.ROUND_ROBIN;
    }

    default void setOrder(TransferType type, TransferOrder order) {
    }
}
