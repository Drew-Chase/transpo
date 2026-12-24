package com.github.drewchase.fabric.transpo.menu;

import com.github.drewchase.fabric.transpo.compat.Vanilla;
import com.github.drewchase.fabric.transpo.block.entity.NetworkLinked;
import com.github.drewchase.fabric.transpo.platform.DataMenuProvider;
import com.github.drewchase.fabric.transpo.transfer.TransferType;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.Predicate;

/** Opens the network screen for a block, or for a handheld when {@code target} is null. */
public record NetworkMenuFactory(@Nullable NetworkLinked target, List<TransferType> types, long batteryCapacity, Component title, Predicate<Player> valid) implements DataMenuProvider {
    public static <T extends BlockEntity & NetworkLinked> NetworkMenuFactory block(T target, List<TransferType> types, long batteryCapacity, Component title) {
        return new NetworkMenuFactory(target, types, batteryCapacity, title, player -> Vanilla.inReach(target, player));
    }

    @Override
    public @NotNull Component getDisplayName() {
        return title;
    }

    @Override
    public void write(FriendlyByteBuf buffer) {
        buffer.writeVarInt(types.size());
        for (TransferType type : types) buffer.writeEnum(type);
        buffer.writeVarLong(batteryCapacity);
        buffer.writeBoolean(target == null);
    }

    @Override
    public AbstractContainerMenu createMenu(int syncId, Inventory inventory, Player player) {
        return new NetworkControllerMenu(syncId, target, types, batteryCapacity, valid);
    }
}
