package com.github.drewchase.fabric.transpo.platform;

import com.github.drewchase.fabric.transpo.Transpo;
import com.github.drewchase.fabric.transpo.network.Packets;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.function.Supplier;

/** Carries the bytes of {@link Packets} over the network of the loader, and hands them over on the game thread. */
public final class PacketTransport {
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(Transpo.id("main"), () -> "1", version -> true, version -> true);

    private PacketTransport() {
    }

    private record Payload(byte[] data) {
        private static Payload read(FriendlyByteBuf buffer) {
            byte[] data = new byte[buffer.readableBytes()];
            buffer.readBytes(data);
            return new Payload(data);
        }

        private void write(FriendlyByteBuf buffer) {
            buffer.writeBytes(data);
        }

        private void handle(Supplier<NetworkEvent.Context> source) {
            NetworkEvent.Context context = source.get();
            context.enqueueWork(() -> {
                ServerPlayer player = context.getSender();
                if (player == null) Packets.receivedOnClient(data);
                else if (!player.hasDisconnected()) Packets.received(data, player);
            });
            context.setPacketHandled(true);
        }
    }

    public static void register() {
        CHANNEL.registerMessage(0, Payload.class, Payload::write, Payload::read, Payload::handle);
    }

    public static void toPlayer(ServerPlayer player, byte[] data) {
        if (player instanceof FakePlayer || !CHANNEL.isRemotePresent(player.connection.connection)) return;
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new Payload(data));
    }

    public static void toServer(byte[] data) {
        CHANNEL.sendToServer(new Payload(data));
    }

    @ClientOnly
    public static final class Client {
        private Client() {
        }

        /** The one channel already works both ways. */
        public static void register() {
        }
    }
}
