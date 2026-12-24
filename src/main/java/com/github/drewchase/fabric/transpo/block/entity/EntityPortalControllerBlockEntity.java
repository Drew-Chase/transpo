package com.github.drewchase.fabric.transpo.block.entity;

import com.github.drewchase.fabric.transpo.compat.ModBlockEntity;
import com.github.drewchase.fabric.transpo.persistence.ControllerIndex;
import com.github.drewchase.fabric.transpo.persistence.NodeIndex;
import com.github.drewchase.fabric.transpo.persistence.PortalIndex;
import com.github.drewchase.fabric.transpo.portal.Portal;
import com.github.drewchase.fabric.transpo.portal.PortalSystem;
import com.github.drewchase.fabric.transpo.registry.TranspoRegistries;
import com.github.drewchase.fabric.transpo.transfer.ControllerLink;
import com.github.drewchase.fabric.transpo.transfer.ControllerMode;
import com.github.drewchase.fabric.transpo.transfer.Network;
import com.github.drewchase.fabric.transpo.transfer.TransferType;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/** The block's view of its entry in {@link PortalIndex}, which owns the settings. */
public class EntityPortalControllerBlockEntity extends ModBlockEntity implements NetworkLinked {
    private @Nullable CompoundTag removed;

    public EntityPortalControllerBlockEntity(BlockPos pos, BlockState state) {
        super(TranspoRegistries.ENTITY_PORTAL_CONTROLLER_BLOCK_ENTITY, pos, state);
    }

    public @Nullable Portal portal() {
        return level instanceof ServerLevel server ? PortalIndex.get(server.getServer()).portal(ControllerIndex.key(server, worldPosition)) : null;
    }

    private @Nullable PortalSystem system() {
        return level instanceof ServerLevel server ? PortalSystem.get(server.getServer()) : null;
    }

    @Override
    public @Nullable Network getNetwork(TransferType type) {
        Portal portal = type == TransferType.ENTITY ? portal() : null;
        return portal == null ? null : system().destination(portal);
    }

    @Override
    public void link(Network network, Player player) {
        Portal portal = network.getType() == TransferType.ENTITY ? portal() : null;
        if (portal != null) system().link(portal, network, player);
    }

    @Override
    public void unlink(TransferType type) {
        Portal portal = type == TransferType.ENTITY ? portal() : null;
        if (portal == null) return;
        ControllerIndex.get(level.getServer()).unlink(PortalSystem.port(portal));
        system().changed(portal);
    }

    /** Whether the portal is an entrance (input) or the exit (output) of its destination. */
    @Override
    public @Nullable ControllerMode getMode(TransferType type) {
        Portal portal = type == TransferType.ENTITY ? portal() : null;
        ControllerLink link = portal == null ? null : system().link(portal);
        return link == null ? null : link.mode();
    }

    /** Takes the portal out of the index. Its drop is made later, so it keeps what the item needs. */
    public void remove() {
        if (!(level instanceof ServerLevel server)) return;
        removed = new CompoundTag();
        write(removed);
        PortalSystem.get(server.getServer()).remove(server, worldPosition);
    }

    private void write(CompoundTag tag) {
        Portal portal = portal();
        if (portal == null) return;
        NodeIndex.write(level, worldPosition, tag);
        tag.put("Portal", portal.saveSettings());
        Network network = getNetwork(TransferType.ENTITY);
        if (network == null) return;
        tag.putUUID("NetworkId", network.getId());
        tag.putString("network", network.getName());
        tag.putBoolean("Exit", getMode(TransferType.ENTITY) == ControllerMode.OUTPUT);
    }

    /** Written for the dropped item only. Loading never reads it back, because the index is what counts. */
    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        if (removed != null) tag.merge(removed);
        else write(tag);
    }
}
