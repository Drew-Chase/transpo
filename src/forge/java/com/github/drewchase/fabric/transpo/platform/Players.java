package com.github.drewchase.fabric.transpo.platform;

import net.minecraft.world.entity.player.Player;
//? if neoforge || <1.20.2 {
import net.minecraftforge.common.util.FakePlayer;
//?} else
/*import net.minecraft.server.level.ServerPlayer;*/

final class Players {
    private Players() {
    }

    /** Whether a mod made this player up, so that nobody is there to hear from the server. */
    static boolean isFake(Player player) {
        //? if neoforge || <1.20.2 {
        return player instanceof FakePlayer;
        //?} else
        /*return player instanceof ServerPlayer server && (server.connection == null || !server.connection.getConnection().isConnected());*/
    }
}
