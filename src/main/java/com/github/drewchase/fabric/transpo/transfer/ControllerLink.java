package com.github.drewchase.fabric.transpo.transfer;

import java.util.UUID;

public record ControllerLink(UUID network, UUID linkedBy, ControllerMode mode, TransferOrder order) {
    public ControllerLink withMode(ControllerMode mode) {
        return new ControllerLink(network, linkedBy, mode, order);
    }

    public ControllerLink withOrder(TransferOrder order) {
        return new ControllerLink(network, linkedBy, mode, order);
    }
}
