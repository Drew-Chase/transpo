package com.github.drewchase.fabric.transpo.client;

import com.github.drewchase.fabric.transpo.client.screen.NetworkControllerScreen;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.MemberAdded;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.NetworkCreated;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.NetworkList;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.NetworkMembers;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.NetworkRates;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;

import java.util.function.BiConsumer;

import static com.github.drewchase.fabric.transpo.network.ControllerNetworking.CHANNEL;

@Environment(EnvType.CLIENT)
public final class ControllerClientNetworking {
    private ControllerClientNetworking() {
    }

    public static void register() {
        handle(NetworkList.class, NetworkControllerScreen::showNetworks);
        handle(NetworkRates.class, NetworkControllerScreen::showRates);
        handle(NetworkCreated.class, (screen, packet) -> screen.select(packet.id()));
        handle(NetworkMembers.class, NetworkControllerScreen::showMembers);
        handle(MemberAdded.class, NetworkControllerScreen::showMemberResult);
    }

    private static <R extends Record> void handle(Class<R> type, BiConsumer<NetworkControllerScreen, R> handler) {
        CHANNEL.registerClientbound(type, (packet, access) -> {
            if (Minecraft.getInstance().screen instanceof NetworkControllerScreen screen) handler.accept(screen, packet);
        });
    }
}
