package com.github.drewchase.fabric.transpo.client;

import com.github.drewchase.fabric.transpo.client.render.ConversionHologram;
import com.github.drewchase.fabric.transpo.client.screen.PumpScreen;
import com.github.drewchase.fabric.transpo.client.screen.TransferBusScreen;
import com.github.drewchase.fabric.transpo.network.BusPackets.BusMemberResult;
import com.github.drewchase.fabric.transpo.network.BusPackets.BusState;
import com.github.drewchase.fabric.transpo.network.BusPackets.ConversionPreview;
import com.github.drewchase.fabric.transpo.network.BusPackets.PumpState;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;

import static com.github.drewchase.fabric.transpo.network.BusNetworking.CHANNEL;

@Environment(EnvType.CLIENT)
public final class BusClientNetworking {
    private BusClientNetworking() {
    }

    public static void register() {
        CHANNEL.registerClientbound(BusState.class, (packet, access) -> {
            if (Minecraft.getInstance().screen instanceof TransferBusScreen screen) screen.show(packet);
        });
        CHANNEL.registerClientbound(BusMemberResult.class, (packet, access) -> {
            if (Minecraft.getInstance().screen instanceof TransferBusScreen screen) screen.show(packet);
        });
        CHANNEL.registerClientbound(PumpState.class, (packet, access) -> {
            if (Minecraft.getInstance().screen instanceof PumpScreen screen) screen.show(packet);
        });
        CHANNEL.registerClientbound(ConversionPreview.class, (packet, access) -> ConversionHologram.show(packet));
    }
}
