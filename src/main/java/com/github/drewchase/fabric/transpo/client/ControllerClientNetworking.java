package com.github.drewchase.fabric.transpo.client;

import com.github.drewchase.fabric.transpo.client.screen.ItemNetworkControllerScreen;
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
        handle(NetworkList.class, ItemNetworkControllerScreen::showNetworks);
        handle(NetworkRates.class, ItemNetworkControllerScreen::showRates);
        handle(NetworkCreated.class, (screen, packet) -> screen.select(packet.id()));
        handle(NetworkMembers.class, ItemNetworkControllerScreen::showMembers);
        handle(MemberAdded.class, ItemNetworkControllerScreen::showMemberResult);
    }

    private static <R extends Record> void handle(Class<R> type, BiConsumer<ItemNetworkControllerScreen, R> handler) {
        CHANNEL.registerClientbound(type, (packet, access) -> {
            if (Minecraft.getInstance().screen instanceof ItemNetworkControllerScreen screen) handler.accept(screen, packet);
        });
    }
}
