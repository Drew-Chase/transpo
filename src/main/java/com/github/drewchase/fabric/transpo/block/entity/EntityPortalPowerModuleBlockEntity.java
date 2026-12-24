package com.github.drewchase.fabric.transpo.block.entity;

import com.github.drewchase.fabric.transpo.compat.ModBlockEntity;
import com.github.drewchase.fabric.transpo.persistence.PortalIndex;
import com.github.drewchase.fabric.transpo.portal.Portal;
import com.github.drewchase.fabric.transpo.portal.PortalEnergy;
import com.github.drewchase.fabric.transpo.portal.PortalPower;
import com.github.drewchase.fabric.transpo.registry.TranspoRegistries;
import com.github.drewchase.fabric.transpo.storage.Energy;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

public class EntityPortalPowerModuleBlockEntity extends ModBlockEntity {
    private final PortalEnergy energy = new PortalEnergy(() -> level == null ? 0 : level.getGameTime(), this::setChanged);

    public EntityPortalPowerModuleBlockEntity(BlockPos pos, BlockState state) {
        super(TranspoRegistries.ENTITY_PORTAL_POWER_MODULE_BLOCK_ENTITY, pos, state);
    }

    public PortalEnergy energy() {
        return energy;
    }

    /** A network controller in the same frame keeps the module charged. */
    public void tick(ServerLevel level, BlockPos pos) {
        if (energy.getAmount() >= energy.getCapacity()) return;
        Portal portal = PortalIndex.get(level.getServer()).at(level.dimension(), pos);
        if (portal != null && portal.shape() != null && portal.shape().network() != null) PortalPower.of(level, portal.shape()).charge(level.getServer());
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        if (energy.getAmount() > 0) tag.putLong("Energy", energy.getAmount());
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        energy.load(tag.getLong("Energy"));
    }
}
