package com.github.drewchase.fabric.transpo.menu;

import com.github.drewchase.fabric.transpo.block.DebugBlock;
import com.github.drewchase.fabric.transpo.block.entity.DebugBlockEntity;
import com.github.drewchase.fabric.transpo.network.DebugPackets.DebugState;
import com.github.drewchase.fabric.transpo.network.Packets;
import com.github.drewchase.fabric.transpo.registry.TranspoRegistries;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class DebugMenu extends AbstractContainerMenu {
    private static final int SYNC_TICKS = 4;

    private final Level level;
    private final BlockPos pos;
    private final @Nullable ServerPlayer viewer;
    private @Nullable DebugState sent;
    private int age;

    public DebugMenu(int syncId, Level level, BlockPos pos, @Nullable ServerPlayer viewer) {
        super(TranspoRegistries.DEBUG_MENU, syncId);
        this.level = level;
        this.pos = pos;
        this.viewer = viewer;
    }

    public BlockPos pos() {
        return pos;
    }

    /** Runs every tick on the server while the screen is open. */
    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        if (viewer == null || viewer.containerMenu != this || age++ % SYNC_TICKS != 0 || !(level.getBlockEntity(pos) instanceof DebugBlockEntity block)) return;
        DebugState state = block.state();
        if (state.equals(sent)) return;
        sent = state;
        Packets.send(viewer, state);
    }

    @Override
    public @NotNull ItemStack quickMoveStack(Player player, int slot) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        return player.level() == level && level.getBlockState(pos).getBlock() instanceof DebugBlock && player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= 64;
    }
}
