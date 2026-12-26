package com.github.drewchase.fabric.transpo.menu;

import com.github.drewchase.fabric.transpo.network.ControllerPackets.BatteryState;
import com.github.drewchase.fabric.transpo.block.entity.NetworkLinked;
import com.github.drewchase.fabric.transpo.network.ControllerNetworking;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.NetworkList;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.NetworkRates;
import com.github.drewchase.fabric.transpo.network.NodePackets.NodeList;
import com.github.drewchase.fabric.transpo.network.NodePackets.Watch;
import com.github.drewchase.fabric.transpo.registry.TranspoRegistries;
import com.github.drewchase.fabric.transpo.transfer.ControllerMode;
import com.github.drewchase.fabric.transpo.transfer.Network;
import com.github.drewchase.fabric.transpo.transfer.TransferOrder;
import com.github.drewchase.fabric.transpo.transfer.TransferType;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * The network screen of a controller, of a battery when {@link #batteryCapacity()} is above zero, or of a handheld that
 * only manages networks. A menu with several types has one channel for each.
 */
public class NetworkControllerMenu extends AbstractContainerMenu {
    private static final int BUTTONS = 8;
    private static final int MODES = ControllerMode.values().length;

    private final @Nullable NetworkLinked target;
    private final List<TransferType> types;
    private final long batteryCapacity;
    private final boolean handheld;
    private final Predicate<Player> valid;
    private final ContainerData data;

    public @Nullable NetworkList sentList;
    public @Nullable NetworkRates sentRates;
    public @Nullable BatteryState sentBattery;
    public boolean lookingUpPlayer;
    /** What the open tab of the screen shows. Null for the network list. */
    public @Nullable Watch watch;
    public @Nullable NodeList sentNodes;

    private static List<TransferType> readTypes(FriendlyByteBuf buffer) {
        List<TransferType> types = new ArrayList<>();
        for (int left = buffer.readVarInt(); left > 0; left--) types.add(buffer.readEnum(TransferType.class));
        return types;
    }

    public NetworkControllerMenu(int syncId, FriendlyByteBuf buffer) {
        this(TranspoRegistries.NETWORK_CONTROLLER_MENU, syncId, null, readTypes(buffer), buffer.readVarLong(), buffer.readBoolean(), player -> true);
    }

    public NetworkControllerMenu(int syncId, @Nullable NetworkLinked target, List<TransferType> types, long batteryCapacity, Predicate<Player> valid) {
        this(TranspoRegistries.NETWORK_CONTROLLER_MENU, syncId, target, types, batteryCapacity, target == null, valid);
    }

    protected NetworkControllerMenu(MenuType<?> menuType, int syncId, @Nullable NetworkLinked target, List<TransferType> types, long batteryCapacity, boolean handheld, Predicate<Player> valid) {
        super(menuType, syncId);
        this.target = target;
        this.types = types;
        this.batteryCapacity = batteryCapacity;
        this.handheld = handheld;
        this.valid = valid;
        this.data = target == null ? new SimpleContainerData(types.size() * 2) : new ServerData(target, types);
        addDataSlots(data);
    }

    public List<TransferType> types() {
        return types;
    }

    public long batteryCapacity() {
        return batteryCapacity;
    }

    /** Whether there is no block behind this screen, so nothing can be linked. */
    public boolean handheld() {
        return handheld;
    }

    /** What the links belong to. Null on the client and for handhelds. */
    public @Nullable NetworkLinked target() {
        return target;
    }

    public @Nullable Network linked(TransferType type) {
        return target == null || !types.contains(type) ? null : target.getNetwork(type);
    }

    /** Whether the player may change a channel, which a link to someone else's private network prevents. */
    public boolean controls(TransferType type, Player player) {
        if (target == null || !types.contains(type)) return false;
        Network current = target.getNetwork(type);
        return current == null || current.canLink(player);
    }

    public ControllerMode getMode(TransferType type) {
        ControllerMode mode = types.contains(type) ? ControllerMode.fromOrdinal(data.get(types.indexOf(type) * 2)) : null;
        return mode != null ? mode : ControllerMode.INPUT;
    }

    public TransferOrder getOrder(TransferType type) {
        TransferOrder order = types.contains(type) ? TransferOrder.fromOrdinal(data.get(types.indexOf(type) * 2 + 1)) : null;
        return order != null ? order : TransferOrder.ROUND_ROBIN;
    }

    public static int button(TransferType type, ControllerMode mode) {
        return type.ordinal() * BUTTONS + mode.ordinal();
    }

    public static int button(TransferType type, TransferOrder order) {
        return type.ordinal() * BUTTONS + MODES + order.ordinal();
    }

    @Override
    public @NotNull ItemStack quickMoveStack(Player player, int slot) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        return valid.test(player);
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (target == null || id < 0 || id / BUTTONS >= TransferType.values().length || !stillValid(player)) return false;
        TransferType type = TransferType.values()[id / BUTTONS];
        if (!controls(type, player) || target.getMode(type) == null) return false;
        ControllerMode mode = ControllerMode.fromOrdinal(id % BUTTONS);
        TransferOrder order = TransferOrder.fromOrdinal(id % BUTTONS - MODES);
        if (mode != null) {
            target.setMode(type, mode);
            if (player.level() instanceof ServerLevel level) ControllerNetworking.sync(level.getServer());
        } else if (order != null) {
            target.setOrder(type, order);
        }
        return mode != null || order != null;
    }

    private record ServerData(NetworkLinked target, List<TransferType> types) implements ContainerData {
        @Override
        public int get(int index) {
            TransferType type = types.get(index / 2);
            if (index % 2 == 1) return target.getOrder(type).ordinal();
            ControllerMode mode = target.getMode(type);
            return mode == null ? 0 : mode.ordinal();
        }

        @Override
        public void set(int index, int value) {
        }

        @Override
        public int getCount() {
            return types.size() * 2;
        }
    }
}
