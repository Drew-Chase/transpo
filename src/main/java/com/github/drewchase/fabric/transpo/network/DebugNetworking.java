package com.github.drewchase.fabric.transpo.network;

import com.github.drewchase.fabric.transpo.block.DebugBlock;
import com.github.drewchase.fabric.transpo.block.entity.DebugBlockEntity;
import com.github.drewchase.fabric.transpo.block.entity.DebugChannel.Mode;
import com.github.drewchase.fabric.transpo.menu.DebugMenu;
import com.github.drewchase.fabric.transpo.network.DebugPackets.DebugState;
import com.github.drewchase.fabric.transpo.network.DebugPackets.SetDebugRow;
import net.minecraft.server.level.ServerPlayer;

public final class DebugNetworking {
    private DebugNetworking() {
    }

    public static void register() {
        Packets.toClient(DebugState.class);
        Packets.toServer(SetDebugRow.class, DebugNetworking::set);
    }

    /** It makes things out of nothing, so this must not depend on what the client says or on how the screen was opened. */
    private static void set(SetDebugRow packet, ServerPlayer player) {
        if (!(player.containerMenu instanceof DebugMenu menu) || !menu.pos().equals(packet.pos()) || !menu.stillValid(player) || !DebugBlock.mayUse(player)) return;
        if (packet.channel() < 0 || packet.channel() > DebugBlockEntity.FLUID || packet.mode() < 0 || packet.mode() >= Mode.values().length) return;
        if (player.level().getBlockEntity(packet.pos()) instanceof DebugBlockEntity block) block.set(packet.channel(), Mode.values()[packet.mode()], packet.amount(), packet.resource());
    }
}
