package com.github.drewchase.fabric.transpo.block.entity;

import com.github.drewchase.fabric.transpo.transfer.Network;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

/** A block entity that links to a network through the controller screen. Callers check access first. Server only. */
public interface NetworkLinked {
    @Nullable Network getNetwork();

    void link(Network network, Player player);

    void unlink();
}
