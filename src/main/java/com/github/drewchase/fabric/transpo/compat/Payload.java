package com.github.drewchase.fabric.transpo.compat;
//? if >=1.20.5 || (neoforge && >=1.20.4) {

/*import com.github.drewchase.fabric.transpo.Transpo;
import net.minecraft.network.FriendlyByteBuf;
//? if >=1.20.5
/^import net.minecraft.network.codec.StreamCodec;^/
import net.minecraft.resources.ResourceLocation;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.jetbrains.annotations.NotNull;

/^* One of our packets as the game carries them. *^/
public record Payload(byte[] data) implements CustomPacketPayload {
    //? if >=1.20.5 {
    /^public static final Type<Payload> TYPE = new Type<>(Transpo.id("main"));
    public static final StreamCodec<FriendlyByteBuf, Payload> CODEC = StreamCodec.of((buffer, payload) -> buffer.writeBytes(payload.data), buffer -> {
        byte[] data = new byte[buffer.readableBytes()];
        buffer.readBytes(data);
        return new Payload(data);
    });

    @Override
    public @NotNull Type<Payload> type() {
        return TYPE;
    }
    ^///?} else {
    public static final ResourceLocation ID = Transpo.id("main");

    public static Payload read(FriendlyByteBuf buffer) {
        byte[] data = new byte[buffer.readableBytes()];
        buffer.readBytes(data);
        return new Payload(data);
    }

    @Override
    public void write(FriendlyByteBuf buffer) {
        buffer.writeBytes(data);
    }

    @Override
    public @NotNull ResourceLocation id() {
        return ID;
    }
    //?}
}
*///?}
