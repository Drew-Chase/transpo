package com.github.drewchase.fabric.transpo.client;

import com.github.drewchase.fabric.transpo.client.render.PortalWaitEffect;
import com.github.drewchase.fabric.transpo.client.screen.EntityPortalScreen;
import com.github.drewchase.fabric.transpo.client.screen.NetworkControllerScreen;
import com.github.drewchase.fabric.transpo.client.screen.NetworkScreen;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.BatteryState;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.MemberAdded;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.NetworkCreated;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.NetworkList;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.NetworkMembers;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.NetworkRates;
import com.github.drewchase.fabric.transpo.network.NodePackets.NodeGraph;
import com.github.drewchase.fabric.transpo.network.NodePackets.NodeList;
import com.github.drewchase.fabric.transpo.network.NodePackets.NodeValues;
import com.github.drewchase.fabric.transpo.network.Packets;
import com.github.drewchase.fabric.transpo.network.PortalPackets.Destinations;
import com.github.drewchase.fabric.transpo.network.PortalPackets.PortalMemberResult;
import com.github.drewchase.fabric.transpo.network.PortalPackets.PortalPeers;
import com.github.drewchase.fabric.transpo.network.PortalPackets.PortalState;
import com.github.drewchase.fabric.transpo.network.PortalPackets.PortalTrip;
import com.github.drewchase.fabric.transpo.network.PortalPackets.PortalWait;
import com.github.drewchase.fabric.transpo.platform.ClientOnly;
import net.minecraft.client.Minecraft;

import java.util.function.BiConsumer;

@ClientOnly
public final class ControllerClientNetworking {
    private ControllerClientNetworking() {
    }

    public static void register() {
        handle(NetworkList.class, NetworkScreen::showNetworks);
        handle(NetworkRates.class, NetworkScreen::showRates);
        handle(NetworkCreated.class, (screen, packet) -> screen.select(packet.id()));
        handle(NetworkMembers.class, NetworkScreen::showMembers);
        handle(MemberAdded.class, NetworkScreen::showMemberResult);
        handle(BatteryState.class, (screen, packet) -> {
            if (screen instanceof NetworkControllerScreen controller) controller.showBattery(packet);
        });
        handle(NodeList.class, NetworkScreen::showNodes);
        handle(NodeValues.class, NetworkScreen::showNodeValues);
        handle(NodeGraph.class, NetworkScreen::showGraph);
        handlePortal(PortalState.class, EntityPortalScreen::showPortal);
        handlePortal(Destinations.class, EntityPortalScreen::showDestinations);
        handlePortal(PortalPeers.class, EntityPortalScreen::showPeers);
        Packets.onClient(PortalWait.class, packet -> PortalWaitEffect.show(packet.ticks()));
        Packets.onClient(PortalTrip.class, packet -> PortalWaitEffect.arrive());
        handlePortal(PortalMemberResult.class, EntityPortalScreen::showMemberResult);
    }

    private static <R extends Record> void handlePortal(Class<R> type, BiConsumer<EntityPortalScreen, R> handler) {
        handle(type, (screen, packet) -> {
            if (screen instanceof EntityPortalScreen portal) handler.accept(portal, packet);
        });
    }

    private static <R extends Record> void handle(Class<R> type, BiConsumer<NetworkScreen<?>, R> handler) {
        Packets.onClient(type, packet -> {
            if (Minecraft.getInstance().screen instanceof NetworkScreen<?> screen) handler.accept(screen, packet);
        });
    }
}
