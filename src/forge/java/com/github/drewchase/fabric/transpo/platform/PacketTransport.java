package com.github.drewchase.fabric.transpo.platform;

import com.github.drewchase.fabric.transpo.network.Packets;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerPlayer;
//? if neoforge && >=1.20.5 {
/*import com.github.drewchase.fabric.transpo.compat.Payload;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
*///?} elif neoforge && >=1.20.4 {
/*import com.github.drewchase.fabric.transpo.Transpo;
import com.github.drewchase.fabric.transpo.compat.Payload;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlerEvent;
import net.neoforged.neoforge.network.handling.PlayPayloadContext;
*///?} elif forge && >=1.20.2 {
/*import com.github.drewchase.fabric.transpo.Transpo;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.event.network.CustomPayloadEvent;
import net.minecraftforge.network.ChannelBuilder;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.SimpleChannel;
*///?} else {
import com.github.drewchase.fabric.transpo.Transpo;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;
//? if !neoforge
import java.util.function.Supplier;
//?}

/** Carries the bytes of {@link Packets} over the network of the loader, and hands them over on the game thread. */
//? if neoforge && >=1.20.5 {
/*public final class PacketTransport {
    private PacketTransport() {
    }

    static void listen(IEventBus bus) {
        bus.addListener((RegisterPayloadHandlersEvent event) -> event.registrar("1").optional().playBidirectional(Payload.TYPE, Payload.CODEC, PacketTransport::received));
    }

    static void received(Payload payload, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player)) Packets.receivedOnClient(payload.data());
        else if (!player.hasDisconnected()) Packets.received(payload.data(), player);
    }

    public static void register() {
    }

    public static void toPlayer(ServerPlayer player, byte[] data) {
        if (!Players.isFake(player) && player.connection.hasChannel(Payload.TYPE)) PacketDistributor.sendToPlayer(player, new Payload(data));
    }

    public static void toServer(byte[] data) {
        /^? if >=1.21.7 {^//^net.neoforged.neoforge.client.network.ClientPacketDistributor^//^?} else {^/PacketDistributor/^?}^/.sendToServer(new Payload(data));
    }

    public static boolean serverListens() {
        return Client.serverListens();
    }

    @ClientOnly
    public static final class Client {
        private Client() {
        }

        /^* The one channel already works both ways. *^/
        public static void register() {
        }

        private static boolean serverListens() {
            return Minecraft.getInstance().getConnection().hasChannel(Payload.TYPE);
        }
    }
}
*///?} elif neoforge && >=1.20.4 {
/*public final class PacketTransport {
    private PacketTransport() {
    }

    static void listen(IEventBus bus) {
        bus.addListener((RegisterPayloadHandlerEvent event) -> event.registrar(Transpo.MOD_ID).optional().play(Payload.ID, Payload::read, PacketTransport::received));
    }

    private static void received(Payload payload, PlayPayloadContext context) {
        context.workHandler().execute(() -> {
            if (!(context.player().orElse(null) instanceof ServerPlayer player)) Packets.receivedOnClient(payload.data());
            else if (!player.hasDisconnected()) Packets.received(payload.data(), player);
        });
    }

    public static void register() {
    }

    public static void toPlayer(ServerPlayer player, byte[] data) {
        if (!Players.isFake(player) && player.connection.isConnected(Payload.ID)) PacketDistributor.PLAYER.with(player).send(new Payload(data));
    }

    public static void toServer(byte[] data) {
        PacketDistributor.SERVER.noArg().send(new Payload(data));
    }

    public static boolean serverListens() {
        return Client.serverListens();
    }

    @ClientOnly
    public static final class Client {
        private Client() {
        }

        /^* The one channel already works both ways. ^/
        public static void register() {
        }

        private static boolean serverListens() {
            return Minecraft.getInstance().getConnection().isConnected(Payload.ID);
        }
    }
}
*///?} elif forge && >=1.20.2 {
/*public final class PacketTransport {
    private static final SimpleChannel CHANNEL = ChannelBuilder.named(Transpo.id("main")).optional().simpleChannel();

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

        private void handle(CustomPayloadEvent.Context context) {
            ServerPlayer player = context.getSender();
            if (player == null) Packets.receivedOnClient(data);
            else if (!player.hasDisconnected()) Packets.received(data, player);
        }
    }

    public static void register() {
        CHANNEL.messageBuilder(Payload.class).encoder(Payload::write).decoder(Payload::read).consumerMainThread(Payload::handle).add();
    }

    public static void toPlayer(ServerPlayer player, byte[] data) {
        if (Players.isFake(player) || !CHANNEL.isRemotePresent(player.connection.getConnection())) return;
        CHANNEL.send(new Payload(data), PacketDistributor.PLAYER.with(player));
    }

    public static void toServer(byte[] data) {
        CHANNEL.send(new Payload(data), PacketDistributor.SERVER.noArg());
    }

    public static boolean serverListens() {
        return Client.serverListens();
    }

    @ClientOnly
    public static final class Client {
        private Client() {
        }

        /^* The one channel already works both ways. ^/
        public static void register() {
        }

        private static boolean serverListens() {
            return CHANNEL.isRemotePresent(Minecraft.getInstance().getConnection().getConnection());
        }
    }
}
*///?} else {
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

        private void handle(/*? if neoforge {*//*NetworkEvent.Context context*//*?} else {*/Supplier<NetworkEvent.Context> source/*?}*/) {
            //? if !neoforge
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
        if (Players.isFake(player) || !CHANNEL.isRemotePresent(player.connection.connection)) return;
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new Payload(data));
    }

    public static void toServer(byte[] data) {
        CHANNEL.sendToServer(new Payload(data));
    }

    public static boolean serverListens() {
        return Client.serverListens();
    }

    @ClientOnly
    public static final class Client {
        private Client() {
        }

        /** The one channel already works both ways. */
        public static void register() {
        }

        private static boolean serverListens() {
            return CHANNEL.isRemotePresent(Minecraft.getInstance().getConnection().getConnection());
        }
    }
}
//?}
