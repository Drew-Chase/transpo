package com.github.drewchase.fabric.transpo.portal;

import com.github.drewchase.fabric.transpo.block.entity.EntityPortalPowerModuleBlockEntity;
import com.github.drewchase.fabric.transpo.config.Settings;
import com.github.drewchase.fabric.transpo.persistence.BatteryIndex;
import com.github.drewchase.fabric.transpo.persistence.ControllerIndex.Port;
import com.github.drewchase.fabric.transpo.persistence.ControllerIndex;
import com.github.drewchase.fabric.transpo.persistence.TransferHistory;
import com.github.drewchase.fabric.transpo.storage.Energy;
import com.github.drewchase.fabric.transpo.storage.Moves;
import com.github.drewchase.fabric.transpo.storage.Transaction;
import com.github.drewchase.fabric.transpo.transfer.ControllerLink;
import com.github.drewchase.fabric.transpo.transfer.ControllerMode;
import com.github.drewchase.fabric.transpo.transfer.TransferType;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/** The energy a portal can spend: its module first, then the batteries of the network its frame is connected to. */
public record PortalPower(@Nullable PortalEnergy module, @Nullable BatteryIndex.Pool pool, @Nullable Port port, @Nullable UUID network, NetworkState state) {
    public static PortalPower of(ServerLevel level, PortalShape shape) {
        MinecraftServer server = level.getServer();
        PortalEnergy module = shape.module() != null && level.getChunkSource().getChunkNow(shape.module().getX() >> 4, shape.module().getZ() >> 4) != null
                && level.getBlockEntity(shape.module()) instanceof EntityPortalPowerModuleBlockEntity block ? block.energy() : null;
        if (shape.network() == null) return new PortalPower(module, null, null, null, NetworkState.NONE);
        Port port = Port.of(level, shape.network(), TransferType.ENERGY);
        ControllerLink link = ControllerIndex.get(server).get(port);
        if (link == null) return new PortalPower(module, null, port, null, NetworkState.UNLINKED);
        if (link.mode() != ControllerMode.OUTPUT) return new PortalPower(module, null, port, link.network(), NetworkState.INPUT);
        BatteryIndex.Pool pool = BatteryIndex.get(server).pool(link.network());
        if (pool != null && !pool.supplies(level.dimension())) pool = null;
        return new PortalPower(module, pool, port, link.network(), pool == null ? NetworkState.NO_BATTERIES : NetworkState.READY);
    }

    public long stored() {
        return (module == null ? 0 : module.getAmount()) + (pool == null ? 0 : pool.getAmount());
    }

    public long capacity() {
        return (module == null ? 0 : module.getCapacity()) + (pool == null ? 0 : pool.getCapacity());
    }

    /** Takes all of it or nothing. */
    public boolean spend(MinecraftServer server, long amount) {
        long drained;
        try (Transaction transaction = Transaction.openOuter()) {
            long taken = module == null ? 0 : module.spend(amount, transaction);
            drained = pool == null ? 0 : pool.extract(amount - taken, transaction);
            if (taken + drained < amount) return false;
            transaction.commit();
        }
        record(server, drained);
        return true;
    }

    /** Fills the module from the network. */
    public void charge(MinecraftServer server) {
        if (module == null || pool == null || module.getAmount() >= module.getCapacity()) return;
        long moved = Moves.move(pool, module, Energy.E, Math.min(Settings.PORTAL_INPUT.get(), pool.getAmount()), pool::putBack);
        record(server, moved);
    }

    /** What a portal uses left the network through the controller in its frame. */
    private void record(MinecraftServer server, long amount) {
        if (amount <= 0) return;
        TransferHistory history = TransferHistory.get(server);
        history.recordOutput(network, amount);
        history.record(network, port, amount);
    }

    public enum NetworkState {
        /** The frame has no network controller. */
        NONE, UNLINKED, INPUT, NO_BATTERIES, READY
    }
}
