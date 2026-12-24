package com.github.drewchase.fabric.transpo.platform;

import com.github.drewchase.fabric.transpo.Transpo;
import com.github.drewchase.fabric.transpo.network.Packets;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/** Carries the bytes of {@link Packets} over the network of the loader, and hands them over on the game thread. */
public final class PacketTransport {
    private static final ResourceLocation CHANNEL = Transpo.id("main");

    private PacketTransport() {
    }

    public static void register() {
        ServerPlayNetworking.registerGlobalReceiver(CHANNEL, (server, player, handler, buf, responses) -> {
            byte[] data = bytes(buf);
            server.execute(() -> {
                if (!player.hasDisconnected()) Packets.received(data, player);
            });
        });
    }

    public static void toPlayer(ServerPlayer player, byte[] data) {
        if (ServerPlayNetworking.canSend(player, CHANNEL)) ServerPlayNetworking.send(player, CHANNEL, new FriendlyByteBuf(PacketByteBufs.create().writeBytes(data)));
    }

    public static void toServer(byte[] data) {
        Client.send(data);
    }

    private static byte[] bytes(FriendlyByteBuf buf) {
        byte[] data = new byte[buf.readableBytes()];
        buf.readBytes(data);
        return data;
    }

    /** In a class of its own, because a dedicated server has none of these classes. */
    @Environment(EnvType.CLIENT)
    public static final class Client {
        private Client() {
        }

        public static void register() {
            ClientPlayNetworking.registerGlobalReceiver(CHANNEL, (client, handler, buf, responses) -> {
                byte[] data = bytes(buf);
                client.execute(() -> Packets.receivedOnClient(data));
            });
        }

        private static void send(byte[] data) {
            ClientPlayNetworking.send(CHANNEL, new FriendlyByteBuf(PacketByteBufs.create().writeBytes(data)));
        }
    }
}
