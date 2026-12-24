package com.github.drewchase.fabric.transpo.block.entity;

import com.github.drewchase.fabric.transpo.compat.ModBlockEntity;
import com.github.drewchase.fabric.transpo.block.NetworkBatteryBlock;
import com.github.drewchase.fabric.transpo.persistence.BatteryIndex;
import com.github.drewchase.fabric.transpo.persistence.ControllerIndex;
import com.github.drewchase.fabric.transpo.persistence.NodeIndex;
import com.github.drewchase.fabric.transpo.persistence.TranspoNetworks;
import com.github.drewchase.fabric.transpo.registry.TranspoRegistries;
import com.github.drewchase.fabric.transpo.storage.Energy;
import com.github.drewchase.fabric.transpo.transfer.Network;
import com.github.drewchase.fabric.transpo.transfer.TransferType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/** The block's view of its entry in {@link BatteryIndex}, which owns the energy and the link. */
public class NetworkBatteryBlockEntity extends ModBlockEntity implements NetworkLinked {
    private static final int REFRESH_TICKS = 20;

    private @Nullable CompoundTag removed;

    public NetworkBatteryBlockEntity(BlockPos pos, BlockState state) {
        super(TranspoRegistries.NETWORK_BATTERY_BLOCK_ENTITY, pos, state);
    }

    public static void tick(Level level, BlockPos pos, BlockState state, NetworkBatteryBlockEntity battery) {
        if (Math.floorMod(level.getGameTime() + pos.hashCode(), REFRESH_TICKS) == 0) battery.refresh();
    }

    /** Shows how full the battery is, and registers it if something placed the block without telling it. */
    public void refresh() {
        if (!(level instanceof ServerLevel server) || !(getBlockState().getBlock() instanceof NetworkBatteryBlock block)) return;
        BatteryIndex index = BatteryIndex.get(server.getServer());
        index.place(key(server), block.tier());
        long energy = index.energy(key(server));
        int steps = NetworkBatteryBlock.MAX_CHARGE;
        int charge = (int) Math.min(steps, (energy * steps + block.capacity() - 1) / block.capacity());
        if (getBlockState().getValue(NetworkBatteryBlock.CHARGE) != charge) server.setBlock(worldPosition, getBlockState().setValue(NetworkBatteryBlock.CHARGE, charge), Block.UPDATE_CLIENTS);
    }

    private GlobalPos key(ServerLevel server) {
        return ControllerIndex.key(server, worldPosition);
    }

    @Override
    public @Nullable Network getNetwork(TransferType type) {
        return type == NetworkBatteryBlock.TYPE ? getNetwork() : null;
    }

    private @Nullable Network getNetwork() {
        if (!(level instanceof ServerLevel server)) return null;
        UUID network = BatteryIndex.get(server.getServer()).network(key(server));
        return network == null ? null : TranspoNetworks.get(server.getServer()).network(network);
    }

    @Override
    public void link(Network network, Player player) {
        if (!(level instanceof ServerLevel server) || network.getType() != NetworkBatteryBlock.TYPE) return;
        BatteryIndex.get(server.getServer()).link(key(server), network.getId(), player.getUUID());
        refresh();
    }

    @Override
    public void unlink(TransferType type) {
        if (!(level instanceof ServerLevel server)) return;
        BatteryIndex.get(server.getServer()).unlink(key(server));
        refresh();
    }

    /** Takes the battery out of the index. Its drop is made later, so it keeps what the item needs. */
    public void remove() {
        if (!(level instanceof ServerLevel server)) return;
        removed = new CompoundTag();
        write(removed);
        BatteryIndex.get(server.getServer()).remove(key(server));
        NodeIndex.remove(server, worldPosition);
    }

    private void write(CompoundTag tag) {
        if (!(level instanceof ServerLevel server)) return;
        NodeIndex.write(server, worldPosition, tag);
        long energy = BatteryIndex.get(server.getServer()).energy(key(server));
        if (energy > 0) tag.putLong("Energy", energy);
        Network network = getNetwork();
        if (network == null) return;
        tag.putUUID("NetworkId", network.getId());
        tag.putString("network", network.getName());
    }

    /** Written for the dropped item only. Loading never reads it back, because the index is what counts. */
    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        if (removed != null) tag.merge(removed);
        else write(tag);
    }
}
