package com.github.drewchase.fabric.transpo.menu;

import com.github.drewchase.fabric.transpo.block.PumpBlock;
import com.github.drewchase.fabric.transpo.block.entity.PumpBlockEntity;
import com.github.drewchase.fabric.transpo.network.BusNetworking;
import com.github.drewchase.fabric.transpo.network.BusPackets.PumpState;
import com.github.drewchase.fabric.transpo.registry.TranspoRegistries;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** Shows what a pump holds. It is read-only, so the client never sends anything for it. */
public class PumpMenu extends AbstractContainerMenu {
    private static final int SYNC_TICKS = 2;

    private final Level level;
    private final BlockPos pos;
    private final @Nullable ServerPlayer viewer;
    private @Nullable PumpState sent;
    private int age;

    public PumpMenu(int syncId, Level level, BlockPos pos) {
        this(syncId, level, pos, null);
    }

    public PumpMenu(int syncId, Level level, BlockPos pos, @Nullable ServerPlayer viewer) {
        super(TranspoRegistries.PUMP_MENU, syncId);
        this.level = level;
        this.pos = pos;
        this.viewer = viewer;
    }

    public BlockPos pos() {
        return pos;
    }

    public @Nullable PumpBlock pump() {
        return level.getBlockState(pos).getBlock() instanceof PumpBlock pump ? pump : null;
    }

    /** Runs every tick on the server while the screen is open. */
    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        if (viewer == null || viewer.containerMenu != this || age++ % SYNC_TICKS != 0 || !(level.getBlockEntity(pos) instanceof PumpBlockEntity pump)) return;
        PumpState state = new PumpState(pos, BuiltInRegistries.FLUID.getId(pump.fluid().getFluid()), pump.amount(), pump.energyAmount(), pump.status().ordinal());
        if (state.equals(sent)) return;
        sent = state;
        BusNetworking.CHANNEL.serverHandle(viewer).send(state);
    }

    @Override
    public @NotNull ItemStack quickMoveStack(Player player, int slot) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        return player.level() == level && pump() != null && player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= 64;
    }
}
