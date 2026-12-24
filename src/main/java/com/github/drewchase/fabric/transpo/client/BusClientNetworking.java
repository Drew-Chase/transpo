package com.github.drewchase.fabric.transpo.client;

import com.github.drewchase.fabric.transpo.client.render.ConversionHologram;
import com.github.drewchase.fabric.transpo.client.screen.PumpScreen;
import com.github.drewchase.fabric.transpo.client.screen.TransferBusScreen;
import com.github.drewchase.fabric.transpo.network.BusPackets.BusMemberResult;
import com.github.drewchase.fabric.transpo.network.BusPackets.BusState;
import com.github.drewchase.fabric.transpo.network.BusPackets.ConversionPreview;
import com.github.drewchase.fabric.transpo.network.BusPackets.PumpState;
import com.github.drewchase.fabric.transpo.network.Packets;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;

@Environment(EnvType.CLIENT)
public final class BusClientNetworking {
    private BusClientNetworking() {
    }

    public static void register() {
        Packets.onClient(BusState.class, packet -> {
            if (Minecraft.getInstance().screen instanceof TransferBusScreen screen) screen.show(packet);
        });
        Packets.onClient(BusMemberResult.class, packet -> {
            if (Minecraft.getInstance().screen instanceof TransferBusScreen screen) screen.show(packet);
        });
        Packets.onClient(PumpState.class, packet -> {
            if (Minecraft.getInstance().screen instanceof PumpScreen screen) screen.show(packet);
        });
        Packets.onClient(ConversionPreview.class, packet -> ConversionHologram.show(packet));
    }
}
