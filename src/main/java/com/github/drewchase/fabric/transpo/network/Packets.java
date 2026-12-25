package com.github.drewchase.fabric.transpo.network;

import com.github.drewchase.fabric.transpo.Transpo;
import com.github.drewchase.fabric.transpo.network.RecordCodec.Codec;
import com.github.drewchase.fabric.transpo.platform.PacketTransport;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * Every packet of the mod. Packets are records, and all of them share one channel of the loader. A packet is named by
 * its place in the order of registration, so both sides must register the same packets: all of it happens in common code.
 */
public final class Packets {
    private static final Direction<ServerPlayer> TO_SERVER = new Direction<>();
    private static final Direction<Void> TO_CLIENT = new Direction<>();

    private Packets() {
    }

    /** A packet from a player. The handler runs on the server thread and must not trust the packet. */
    public static <R extends Record> void toServer(Class<R> type, BiConsumer<R, ServerPlayer> handler) {
        TO_SERVER.add(type);
        TO_SERVER.handlers.put(type, (packet, player) -> handler.accept(type.cast(packet), player));
    }

    /** A packet the client handles. It says how with {@link #onClient}. */
    public static void toClient(Class<? extends Record> type) {
        TO_CLIENT.add(type);
    }

    /** The handler runs on the client thread. */
    public static <R extends Record> void onClient(Class<R> type, Consumer<R> handler) {
        TO_CLIENT.handlers.put(type, (packet, nobody) -> handler.accept(type.cast(packet)));
    }

    public static void send(ServerPlayer player, Record packet) {
        PacketTransport.toPlayer(player, TO_CLIENT.write(packet));
    }

    /** Only for the client. */
    public static void sendToServer(Record packet) {
        PacketTransport.toServer(TO_SERVER.write(packet));
    }

    /** Whether the server this client is connected to has Transpo. Only for the client. */
    public static boolean serverListens() {
        return PacketTransport.serverListens();
    }

    /** Called by the transport on the server thread. */
    public static void received(byte[] data, ServerPlayer player) {
        try {
            TO_SERVER.receive(data, player);
        } catch (RuntimeException e) {
            Transpo.LOGGER.warn("Ignored a broken packet from {}", player.getScoreboardName(), e);
        }
    }

    /** Called by the transport on the client thread. */
    public static void receivedOnClient(byte[] data) {
        TO_CLIENT.receive(data, null);
    }

    private static final class Direction<P> {
        private final List<Codec<Record>> codecs = new ArrayList<>();
        private final List<Class<?>> types = new ArrayList<>();
        private final Map<Class<?>, Integer> ids = new HashMap<>();
        private final Map<Class<?>, BiConsumer<Record, P>> handlers = new HashMap<>();

        @SuppressWarnings("unchecked")
        private void add(Class<? extends Record> type) {
            if (ids.putIfAbsent(type, codecs.size()) != null) throw new IllegalStateException(type + " is registered twice");
            codecs.add(RecordCodec.of((Class<Record>) type));
            types.add(type);
        }

        private byte[] write(Record packet) {
            int id = ids.get(packet.getClass());
            FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
            buf.writeVarInt(id);
            codecs.get(id).write(buf, packet);
            byte[] data = new byte[buf.readableBytes()];
            buf.readBytes(data);
            return data;
        }

        private void receive(byte[] data, P from) {
            FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.wrappedBuffer(data));
            int id = buf.readVarInt();
            if (id < 0 || id >= codecs.size()) throw new IllegalArgumentException("Unknown packet " + id);
            Record packet = codecs.get(id).read(buf);
            BiConsumer<Record, P> handler = handlers.get(types.get(id));
            if (handler != null) handler.accept(packet, from);
        }
    }
}
