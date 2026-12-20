package com.github.drewchase.fabric.transpo.menu;

import com.github.drewchase.fabric.transpo.block.ItemNetworkControllerBlock;
import com.github.drewchase.fabric.transpo.block.entity.ItemNetworkControllerBlockEntity;
import com.github.drewchase.fabric.transpo.network.ControllerNetworking;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.NetworkList;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.NetworkRates;
import com.github.drewchase.fabric.transpo.registry.TranspoRegistries;
import com.github.drewchase.fabric.transpo.transfer.ControllerMode;
import com.github.drewchase.fabric.transpo.transfer.Network;
import com.github.drewchase.fabric.transpo.transfer.TransferOrder;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class ItemNetworkControllerMenu extends AbstractContainerMenu {
    private final ContainerLevelAccess access;
    private final ContainerData data;
    public static final int ORDER_BUTTON_OFFSET = 10;

    public @Nullable NetworkList sentList;
    public @Nullable NetworkRates sentRates;
    public boolean lookingUpPlayer;

    public ItemNetworkControllerMenu(int syncId) {
        super(TranspoRegistries.ITEM_NETWORK_CONTROLLER_MENU, syncId);
        this.access = ContainerLevelAccess.NULL;
        this.data = new SimpleContainerData(2);
        addDataSlots(this.data);
    }

    public ItemNetworkControllerMenu(int syncId, ContainerLevelAccess access) {
        super(TranspoRegistries.ITEM_NETWORK_CONTROLLER_MENU, syncId);
        this.access = access;
        this.data = new ContainerData() {
            @Override
            public int get(int i) {
                return switch (i) {
                    case 0 -> access.evaluate((level, pos) -> {
                        BlockState state = level.getBlockState(pos);
                        return state.hasProperty(ItemNetworkControllerBlock.MODE) ? state.getValue(ItemNetworkControllerBlock.MODE).ordinal() : 0;
                    }, 0);
                    case 1 -> access.evaluate((level, pos) -> level.getBlockEntity(pos) instanceof ItemNetworkControllerBlockEntity be ? be.getOrder().ordinal() : 0, 0);
                    default -> 0;
                };
            }

            @Override
            public void set(int i, int j) {

            }

            @Override
            public int getCount() {
                return 2;
            }
        };
        addDataSlots(this.data);
    }

    public ContainerLevelAccess access() {
        return access;
    }

    public ControllerMode getMode() {
        ControllerMode mode = ControllerMode.fromOrdinal(data.get(0));
        return mode != null ? mode : ControllerMode.INPUT;
    }

    public TransferOrder getOrder() {
        TransferOrder order = TransferOrder.fromOrdinal(data.get(1));
        return order != null ? order : TransferOrder.ROUND_ROBIN;
    }


    @Override
    public @NotNull ItemStack quickMoveStack(Player player, int i) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(access, player, TranspoRegistries.ITEM_NETWORK_CONTROLLER_BLOCK);
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (access == ContainerLevelAccess.NULL) return false;
        return access.evaluate((level, pos) -> {
            BlockState current = level.getBlockState(pos);
            if (!current.is(TranspoRegistries.ITEM_NETWORK_CONTROLLER_BLOCK)) return false;
            if (!(level.getBlockEntity(pos) instanceof ItemNetworkControllerBlockEntity be)) return false;
            Network network = be.getNetwork();
            if (network != null && !network.canLink(player)) return false;
            if (id >= ORDER_BUTTON_OFFSET) {
                TransferOrder order = TransferOrder.fromOrdinal(id - ORDER_BUTTON_OFFSET);
                if (order == null) return false;
                be.setOrder(order);
                return true;
            } else {
                ControllerMode mode = ControllerMode.fromOrdinal(id);
                if (mode == null) return false;
                level.setBlockAndUpdate(pos, current.setValue(ItemNetworkControllerBlock.MODE, mode));
                if (player instanceof ServerPlayer serverPlayer) ControllerNetworking.sync(serverPlayer.server);
                return true;
            }
        }, false);
    }
}
