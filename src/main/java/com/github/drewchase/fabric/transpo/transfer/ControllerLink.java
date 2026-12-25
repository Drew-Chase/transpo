package com.github.drewchase.fabric.transpo.transfer;

import net.minecraft.core.Direction;
import org.jetbrains.annotations.Nullable;

import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;

/**
 * The sides have one bit per direction, set where a pipe of another mod is connected straight to the controller. The openers are the players
 * who allowed that with the wrench, which a private network needs.
 */
public record ControllerLink(UUID network, UUID linkedBy, ControllerMode mode, TransferOrder order, int sides, Map<Direction, UUID> openers) {
    public ControllerLink(UUID network, UUID linkedBy, ControllerMode mode, TransferOrder order) {
        this(network, linkedBy, mode, order, 0, Map.of());
    }

    public boolean connects(Direction side) {
        return (sides >> side.get3DDataValue() & 1) != 0;
    }

    public ControllerLink withSide(Direction side, boolean connected) {
        int bit = 1 << side.get3DDataValue();
        return new ControllerLink(network, linkedBy, mode, order, connected ? sides | bit : sides & ~bit, openers);
    }

    public ControllerLink withOpener(Direction side, @Nullable UUID player) {
        Map<Direction, UUID> updated = new EnumMap<>(Direction.class);
        updated.putAll(openers);
        if (player == null) updated.remove(side);
        else updated.put(side, player);
        return new ControllerLink(network, linkedBy, mode, order, sides, updated);
    }

    public ControllerLink withMode(ControllerMode mode) {
        return new ControllerLink(network, linkedBy, mode, order, sides, openers);
    }

    public ControllerLink withOrder(TransferOrder order) {
        return new ControllerLink(network, linkedBy, mode, order, sides, openers);
    }
}
