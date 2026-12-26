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
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.SectionPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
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

    /** Shows how full the battery is and what it joins, and registers it if something placed the block without telling it. */
    public void refresh() {
        if (!(level instanceof ServerLevel server) || !(getBlockState().getBlock() instanceof NetworkBatteryBlock block)) return;
        BatteryIndex index = BatteryIndex.get(server.getServer());
        index.place(key(server), block.tier());
        BlockState state = getBlockState().setValue(NetworkBatteryBlock.CHARGE, index.group(key(server)).charge(worldPosition.getY(), NetworkBatteryBlock.MAX_CHARGE));
        for (Direction side : Direction.values()) state = state.setValue(NetworkBatteryBlock.side(side), index.isJoined(key(server), side));
        if (state != getBlockState()) server.setBlock(worldPosition, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
    }

    /** Shows a change at once on all batteries joined to this one, where they are loaded. */
    public void refreshAll() {
        if (!(level instanceof ServerLevel server)) return;
        refresh();
        for (GlobalPos member : group().members()) {
            LevelChunk chunk = server.getChunkSource().getChunkNow(SectionPos.blockToSectionCoord(member.pos().getX()), SectionPos.blockToSectionCoord(member.pos().getZ()));
            if (chunk != null && chunk.getBlockEntity(member.pos()) instanceof NetworkBatteryBlockEntity battery) battery.refresh();
        }
    }

    /** The large battery this one is part of. Server only. */
    public BatteryIndex.Group group() {
        ServerLevel server = (ServerLevel) level;
        BatteryIndex index = BatteryIndex.get(server.getServer());
        if (index.group(key(server)) == null) index.place(key(server), ((NetworkBatteryBlock) getBlockState().getBlock()).tier());
        return index.group(key(server));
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

    /** Links all batteries joined to this one. */
    @Override
    public void link(Network network, Player player) {
        if (!(level instanceof ServerLevel server) || network.getType() != NetworkBatteryBlock.TYPE) return;
        String name = NodeIndex.get(server.getServer()).name(group());
        BatteryIndex.get(server.getServer()).link(group().members(), network.getId(), player.getUUID());
        // It may have joined others that were on the network before.
        NodeIndex.get(server.getServer()).unify(group(), name);
        refreshAll();
    }

    @Override
    public void unlink(TransferType type) {
        if (!(level instanceof ServerLevel server)) return;
        String name = NodeIndex.get(server.getServer()).name(group());
        BatteryIndex.get(server.getServer()).unlink(group().members());
        NodeIndex.get(server.getServer()).unify(group(), name);
        refreshAll();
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
