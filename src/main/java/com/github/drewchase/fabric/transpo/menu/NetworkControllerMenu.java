package com.github.drewchase.fabric.transpo.menu;

import com.github.drewchase.fabric.transpo.transfer.TransferType;
import com.github.drewchase.fabric.transpo.block.NetworkBatteryBlock;
import com.github.drewchase.fabric.transpo.block.NetworkControllerBlock;
import com.github.drewchase.fabric.transpo.block.entity.NetworkControllerBlockEntity;
import com.github.drewchase.fabric.transpo.network.ControllerNetworking;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.NetworkList;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.NetworkRates;
import com.github.drewchase.fabric.transpo.registry.TranspoRegistries;
import com.github.drewchase.fabric.transpo.transfer.ControllerMode;
import com.github.drewchase.fabric.transpo.transfer.Network;
import com.github.drewchase.fabric.transpo.transfer.TransferOrder;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** The network screen of a controller, or of a battery when {@link #batteryCapacity()} is above zero. */
public class NetworkControllerMenu extends AbstractContainerMenu {
    private final ContainerLevelAccess access;
    private final ContainerData data;
    private final TransferType type;
    private final long batteryCapacity;
    public static final int ORDER_BUTTON_OFFSET = 10;

    public @Nullable NetworkList sentList;
    public @Nullable NetworkRates sentRates;
    public boolean lookingUpPlayer;

    public NetworkControllerMenu(int syncId, FriendlyByteBuf buffer) {
        super(TranspoRegistries.NETWORK_CONTROLLER_MENU, syncId);
        this.type = buffer.readEnum(TransferType.class);
        this.batteryCapacity = buffer.readVarLong();
        this.access = ContainerLevelAccess.NULL;
        this.data = new SimpleContainerData(2);
        addDataSlots(this.data);
    }

    public NetworkControllerMenu(int syncId, ContainerLevelAccess access, TransferType type, long batteryCapacity) {
        super(TranspoRegistries.NETWORK_CONTROLLER_MENU, syncId);
        this.type = type;
        this.batteryCapacity = batteryCapacity;
        this.access = access;
        this.data = new ContainerData() {
            @Override
            public int get(int i) {
                return switch (i) {
                    case 0 -> access.evaluate((level, pos) -> {
                        BlockState state = level.getBlockState(pos);
                        return state.hasProperty(NetworkControllerBlock.MODE) ? state.getValue(NetworkControllerBlock.MODE).ordinal() : 0;
                    }, 0);
                    case 1 -> access.evaluate((level, pos) -> level.getBlockEntity(pos) instanceof NetworkControllerBlockEntity be ? be.getOrder().ordinal() : 0, 0);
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

    /** Writes what the client constructor reads. */
    public static void write(FriendlyByteBuf buffer, TransferType type, long batteryCapacity) {
        buffer.writeEnum(type);
        buffer.writeVarLong(batteryCapacity);
    }

    public TransferType type() {
        return type;
    }

    public long batteryCapacity() {
        return batteryCapacity;
    }

    private boolean controller(BlockState state) {
        if (batteryCapacity > 0) return state.getBlock() instanceof NetworkBatteryBlock;
        return state.getBlock() instanceof NetworkControllerBlock block && block.type() == type;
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
        return access.evaluate((level, pos) -> controller(level.getBlockState(pos)) && player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= 64, true);
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (access == ContainerLevelAccess.NULL) return false;
        return access.evaluate((level, pos) -> {
            BlockState current = level.getBlockState(pos);
            if (!controller(current)) return false;
            if (!(level.getBlockEntity(pos) instanceof NetworkControllerBlockEntity be)) return false;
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
                level.setBlockAndUpdate(pos, current.setValue(NetworkControllerBlock.MODE, mode));
                if (player instanceof ServerPlayer serverPlayer) ControllerNetworking.sync(serverPlayer.server);
                return true;
            }
        }, false);
    }
}
