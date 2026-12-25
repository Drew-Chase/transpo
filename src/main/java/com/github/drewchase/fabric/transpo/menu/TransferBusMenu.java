package com.github.drewchase.fabric.transpo.menu;

import com.github.drewchase.fabric.transpo.block.NetworkPort;
import com.github.drewchase.fabric.transpo.block.TransferBusBlock;
import com.github.drewchase.fabric.transpo.bus.BusSystem;
import com.github.drewchase.fabric.transpo.bus.FaceMode;
import com.github.drewchase.fabric.transpo.bus.TransferKind;
import com.github.drewchase.fabric.transpo.network.BusPackets.BusState;
import com.github.drewchase.fabric.transpo.registry.TranspoRegistries;
import com.github.drewchase.fabric.transpo.transfer.TransferOrder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class TransferBusMenu extends AbstractContainerMenu {
    private static final int SIDES = Direction.values().length;
    private static final int MODES = FaceMode.values().length;

    private final BlockPos pos;
    private final @Nullable ServerLevel level;
    private final ContainerData data;

    public @Nullable BusState sentState;

    public TransferBusMenu(int syncId, BlockPos pos) {
        super(TranspoRegistries.TRANSFER_BUS_MENU, syncId);
        this.pos = pos;
        this.level = null;
        this.data = new SimpleContainerData(SIDES + 1);
        addDataSlots(data);
    }

    public TransferBusMenu(int syncId, ServerLevel level, BlockPos pos) {
        super(TranspoRegistries.TRANSFER_BUS_MENU, syncId);
        this.pos = pos;
        this.level = level;
        this.data = new ContainerData() {
            @Override
            public int get(int side) {
                return side == SIDES ? BusSystem.get(level.getServer()).order(level.dimension(), pos).ordinal() : describe(level, Direction.from3DDataValue(side));
            }

            @Override
            public void set(int side, int value) {
            }

            @Override
            public int getCount() {
                return SIDES + 1;
            }
        };
        addDataSlots(data);
    }

    public static int buttonId(Direction side, FaceMode mode) {
        return side.get3DDataValue() * MODES + mode.ordinal();
    }

    public static int buttonId(TransferOrder order) {
        return SIDES * MODES + order.ordinal();
    }

    public TransferOrder order() {
        TransferOrder order = TransferOrder.fromOrdinal(data.get(SIDES));
        return order == null ? TransferOrder.ROUND_ROBIN : order;
    }

    public @Nullable ServerLevel level() {
        return level;
    }

    public BlockPos pos() {
        return pos;
    }

    public Connection connection(Direction side) {
        return Connection.VALUES[data.get(side.get3DDataValue()) & 3];
    }

    public FaceMode mode(Direction side) {
        FaceMode mode = FaceMode.fromOrdinal(data.get(side.get3DDataValue()) >> 2 & 3);
        return mode == null ? FaceMode.IGNORE : mode;
    }

    public boolean allows(Direction side, FaceMode mode) {
        return mode == FaceMode.IGNORE || connection(side) == Connection.INVENTORY && (data.get(side.get3DDataValue()) >> 3 + mode.ordinal() & 1) != 0;
    }

    private int describe(ServerLevel level, Direction side) {
        return connect(level, side) | BusSystem.get(level.getServer()).mode(level, pos, side).ordinal() << 2;
    }

    private int connect(ServerLevel level, Direction side) {
        if (!(level.getBlockState(pos).getBlock() instanceof TransferBusBlock bus)) return 0;
        BlockPos neighbor = pos.relative(side);
        BusSystem system = BusSystem.get(level.getServer());
        if (!BusSystem.loaded(level, neighbor)) return 0;
        BlockState state = level.getBlockState(neighbor);
        Block block = state.getBlock();
        if (block instanceof TransferBusBlock other) return other.kind() == bus.kind() ? Connection.BUS.ordinal() : 0;
        if (block instanceof NetworkPort) return NetworkPort.modeOf(state, bus.kind().type()) != null ? Connection.CONTROLLER.ordinal() : 0;
        TransferKind<?> kind = bus.kind();
        if (!system.allows(level, pos, side, kind, FaceMode.IGNORE)) return 0;
        int value = Connection.INVENTORY.ordinal();
        if (system.allows(level, pos, side, kind, FaceMode.PULL)) value |= 1 << 3 + FaceMode.PULL.ordinal();
        if (system.allows(level, pos, side, kind, FaceMode.PUSH)) value |= 1 << 3 + FaceMode.PUSH.ordinal();
        return value;
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (level == null || id < 0 || !stillValid(player) || !BusSystem.get(level.getServer()).canUse(level, pos, player)) return false;
        if (id >= SIDES * MODES) {
            TransferOrder order = TransferOrder.fromOrdinal(id - SIDES * MODES);
            if (order == null) return false;
            BusSystem.get(level.getServer()).setOrder(level, pos, order);
            return true;
        }
        FaceMode mode = FaceMode.fromOrdinal(id % MODES);
        Direction side = Direction.from3DDataValue(id / MODES);
        if (!allows(side, mode)) return false;
        BusSystem.get(level.getServer()).choose(level, pos, side, mode);
        return true;
    }

    @Override
    public @NotNull ItemStack quickMoveStack(Player player, int slot) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        return level == null || player.level() == level
                && level.getBlockState(pos).getBlock() instanceof TransferBusBlock
                && player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= 64;
    }

    public enum Connection {
        EMPTY, INVENTORY, BUS, CONTROLLER;

        private static final Connection[] VALUES = values();
    }
}
