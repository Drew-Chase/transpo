package com.github.drewchase.fabric.transpo.menu;

import com.github.drewchase.fabric.transpo.block.ItemNetworkControllerBlock;
import com.github.drewchase.fabric.transpo.block.TransferBusBlock;
import com.github.drewchase.fabric.transpo.bus.BusSystem;
import com.github.drewchase.fabric.transpo.bus.FaceMode;
import com.github.drewchase.fabric.transpo.bus.TransferKind;
import com.github.drewchase.fabric.transpo.registry.TranspoRegistries;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class TransferBusMenu extends AbstractContainerMenu {
    private static final int SIDES = Direction.values().length;
    private static final int MODES = FaceMode.values().length;

    private final BlockPos pos;
    private final @Nullable ServerLevel level;
    private final ContainerData data;

    public TransferBusMenu(int syncId, BlockPos pos) {
        super(TranspoRegistries.TRANSFER_BUS_MENU, syncId);
        this.pos = pos;
        this.level = null;
        this.data = new SimpleContainerData(SIDES);
        addDataSlots(data);
    }

    public TransferBusMenu(int syncId, ServerLevel level, BlockPos pos) {
        super(TranspoRegistries.TRANSFER_BUS_MENU, syncId);
        this.pos = pos;
        this.level = level;
        this.data = new ContainerData() {
            @Override
            public int get(int side) {
                return describe(level, Direction.from3DDataValue(side));
            }

            @Override
            public void set(int side, int value) {
            }

            @Override
            public int getCount() {
                return SIDES;
            }
        };
        addDataSlots(data);
    }

    public static int buttonId(Direction side, FaceMode mode) {
        return side.get3DDataValue() * MODES + mode.ordinal();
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
        return connection(side) == Connection.INVENTORY && (mode == FaceMode.IGNORE || (data.get(side.get3DDataValue()) >> 3 + mode.ordinal() & 1) != 0);
    }

    private int describe(ServerLevel level, Direction side) {
        if (!(level.getBlockState(pos).getBlock() instanceof TransferBusBlock bus)) return 0;
        BlockPos neighbor = pos.relative(side);
        if (!BusSystem.loaded(level, neighbor)) return 0;
        Block block = level.getBlockState(neighbor).getBlock();
        if (block instanceof TransferBusBlock other) return other.kind() == bus.kind() ? Connection.BUS.ordinal() : 0;
        if (block instanceof ItemNetworkControllerBlock) return Connection.CONTROLLER.ordinal();
        TransferKind<?> kind = bus.kind();
        Direction face = side.getOpposite();
        if (!kind.supports(level, neighbor, face, FaceMode.IGNORE)) return 0;
        int value = Connection.INVENTORY.ordinal() | BusSystem.get(level.getServer()).mode(level, pos, side).ordinal() << 2;
        if (kind.supports(level, neighbor, face, FaceMode.PULL)) value |= 1 << 3 + FaceMode.PULL.ordinal();
        if (kind.supports(level, neighbor, face, FaceMode.PUSH)) value |= 1 << 3 + FaceMode.PUSH.ordinal();
        return value;
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        FaceMode mode = FaceMode.fromOrdinal(Math.floorMod(id, MODES));
        if (level == null || mode == null || id < 0 || id >= SIDES * MODES || !stillValid(player)) return false;
        Direction side = Direction.from3DDataValue(id / MODES);
        if (!allows(side, mode)) return false;
        BusSystem.get(level.getServer()).setMode(level, pos, side, mode);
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
