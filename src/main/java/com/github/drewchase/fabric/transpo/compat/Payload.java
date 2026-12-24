package com.github.drewchase.fabric.transpo.compat;
//? if >=1.20.5 {

/*import com.github.drewchase.fabric.transpo.Transpo;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.jetbrains.annotations.NotNull;

/^* One of our packets as the game carries them. *^/
public record Payload(byte[] data) implements CustomPacketPayload {
    public static final Type<Payload> TYPE = new Type<>(Transpo.id("main"));
    public static final StreamCodec<FriendlyByteBuf, Payload> CODEC = StreamCodec.of((buffer, payload) -> buffer.writeBytes(payload.data), buffer -> {
        byte[] data = new byte[buffer.readableBytes()];
        buffer.readBytes(data);
        return new Payload(data);
    });

    @Override
    public @NotNull Type<Payload> type() {
        return TYPE;
    }
}
*///?}
