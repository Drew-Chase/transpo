package com.github.drewchase.fabric.transpo.platform;

import net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerFactory;
import net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerType;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
//? if >=1.19.4
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;

//? if >=1.20.5 {
/*import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import net.minecraft.network.codec.ByteBufCodecs;
*///?}

import java.util.function.BiFunction;

/** Menus, and those that tell the client something when they open. */
public final class Menus {
    private Menus() {
    }

    public static <M extends AbstractContainerMenu> MenuType<M> withData(DataMenuReader<M> client) {
        //? if >=1.20.5 {
        /*return new ExtendedScreenHandlerType<>((id, inventory, data) -> client.create(id, inventory, new FriendlyByteBuf(Unpooled.wrappedBuffer(data))), ByteBufCodecs.BYTE_ARRAY.cast());
        *///?} else
        return new ExtendedScreenHandlerType<>(client::create);
    }

    public static <M extends AbstractContainerMenu> MenuType<M> plain(BiFunction<Integer, Inventory, M> client) {
        return new MenuType<>(client::apply/*? if >=1.19.4 {*/, FeatureFlags.VANILLA_SET/*?}*/);
    }

    /** Does nothing on a client, which hears from the server. */
    public static void open(Player player, DataMenuProvider provider) {
        if (player instanceof ServerPlayer) player.openMenu(new Factory(provider));
    }

    private record Factory(DataMenuProvider provider) implements ExtendedScreenHandlerFactory/*? if >=1.20.5 {*//*<byte[]>*//*?}*/ {
        @Override
        public Component getDisplayName() {
            return provider.getDisplayName();
        }

        //? if >=1.20.5 {
        /*@Override
        public byte[] getScreenOpeningData(ServerPlayer player) {
            FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
            provider.write(buffer);
            return ByteBufUtil.getBytes(buffer);
        }
        *///?} else {
        @Override
        public void writeScreenOpeningData(ServerPlayer player, FriendlyByteBuf buffer) {
            provider.write(buffer);
        }
        //?}

        @Override
        public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
            return provider.createMenu(id, inventory, player);
        }
    }
}
