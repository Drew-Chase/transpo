package com.github.drewchase.fabric.transpo.platform;

import com.github.drewchase.fabric.transpo.network.Packets;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;
//? if >=1.20.5 {
/*import com.github.drewchase.fabric.transpo.compat.Payload;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
*///?} else {
import com.github.drewchase.fabric.transpo.Transpo;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
//?}

/** Carries the bytes of {@link Packets} over the network of the loader, and hands them over on the game thread. */
//? if >=1.20.5 {
/*public final class PacketTransport {
    private PacketTransport() {
    }

    public static void register() {
        PayloadTypeRegistry.playC2S().register(Payload.TYPE, Payload.CODEC);
        PayloadTypeRegistry.playS2C().register(Payload.TYPE, Payload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Payload.TYPE, (payload, context) -> {
            if (!context.player().hasDisconnected()) Packets.received(payload.data(), context.player());
        });
    }

    public static void toPlayer(ServerPlayer player, byte[] data) {
        if (ServerPlayNetworking.canSend(player, Payload.TYPE)) ServerPlayNetworking.send(player, new Payload(data));
    }

    public static void toServer(byte[] data) {
        Client.send(data);
    }

    public static boolean serverListens() {
        return Client.serverListens();
    }

    /^* In a class of its own, because a dedicated server has none of these classes. *^/
    @Environment(EnvType.CLIENT)
    public static final class Client {
        private Client() {
        }

        public static void register() {
            ClientPlayNetworking.registerGlobalReceiver(Payload.TYPE, (payload, context) -> Packets.receivedOnClient(payload.data()));
        }

        private static void send(byte[] data) {
            ClientPlayNetworking.send(new Payload(data));
        }

        private static boolean serverListens() {
            return ClientPlayNetworking.canSend(Payload.TYPE);
        }
    }
}
*///?} else {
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

    public static boolean serverListens() {
        return Client.serverListens();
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

        private static boolean serverListens() {
            return ClientPlayNetworking.canSend(CHANNEL);
        }
    }
}
//?}
