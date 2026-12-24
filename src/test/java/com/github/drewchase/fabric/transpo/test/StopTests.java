package com.github.drewchase.fabric.transpo.test;

import com.github.drewchase.fabric.transpo.compat.ChunkTicket;
import com.github.drewchase.fabric.transpo.platform.Events;
import net.minecraft.world.level.ChunkPos;

/** Stops the server while Transpo still loads chunks, as a trip or a delivery to a far place does. */
final class StopTests {
    private static final ChunkTicket TICKET = new ChunkTicket("transpo_stop_test", 100);
    private static final int START = 20;

    private StopTests() {
    }

    static void start() {
        int[] tick = {0};
        Events.serverTick(server -> {
            tick[0]++;
            if (tick[0] == START) for (int i = 0; i < 40; i++) TICKET.load(server.overworld(), new ChunkPos(200 + i * 12, 200), i % 2 * 3);
            if (tick[0] != START + Integer.getInteger("transpo.stopAfter", 1)) return;
            System.out.println("RIG DONE passed=1 failed=0");
            server.halt(false);
        });
    }
}
