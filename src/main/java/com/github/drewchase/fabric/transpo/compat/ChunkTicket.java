package com.github.drewchase.fabric.transpo.compat;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;

import java.util.Comparator;

/** Keeps chunks loaded for a while. */
public final class ChunkTicket {
    private final TicketType/*? if <1.21.5 {*/<ChunkPos>/*?}*/ type;

    public ChunkTicket(String name, int ticks) {
        //? if >=1.21.9 {
        /*type = new TicketType(ticks, TicketType.FLAG_LOADING | TicketType.FLAG_SIMULATION);
        *///?} elif >=1.21.5 {
        /*type = new TicketType(ticks, false, TicketType.TicketUse.LOADING_AND_SIMULATION);
        *///?} else
        type = TicketType.create(name, Comparator.comparingLong(ChunkPos::toLong), ticks);
    }

    public void load(ServerLevel level, ChunkPos chunk, int radius) {
        //? if >=1.21.5 {
        /*level.getChunkSource().addTicketWithRadius(type, chunk, radius);
        *///?} else
        level.getChunkSource().addRegionTicket(type, chunk, radius, chunk);
    }
}
