package com.github.drewchase.fabric.transpo.block;

import com.github.drewchase.fabric.transpo.compat.StackData;
import com.github.drewchase.fabric.transpo.block.entity.EntityPortalPowerModuleBlockEntity;
import com.github.drewchase.fabric.transpo.bus.EnergyTransferKind;
import com.github.drewchase.fabric.transpo.config.Settings;
import com.github.drewchase.fabric.transpo.registry.TranspoRegistries;
import com.github.drewchase.fabric.transpo.storage.Energy;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** The part of a frame that stores energy for trips. */
public class EntityPortalPowerModuleBlock extends EntityPortalPartBlock implements EntityBlock {
    public EntityPortalPowerModuleBlock(Properties properties) {
        super(properties);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new EntityPortalPowerModuleBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide() || type != TranspoRegistries.ENTITY_PORTAL_POWER_MODULE_BLOCK_ENTITY) return null;
        return (world, pos, current, blockEntity) -> ((EntityPortalPowerModuleBlockEntity) blockEntity).tick((ServerLevel) world, pos);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable BlockGetter level, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, level, tooltip, flag);
        CompoundTag tag = StackData.block(stack);
        long energy = tag == null ? 0 : tag.getLong("Energy");
        tooltip.add(Component.translatable("block.transpo.network_battery.tooltip.energy", EnergyTransferKind.energy(energy), EnergyTransferKind.energy(Settings.PORTAL_CAPACITY.get())).withStyle(ChatFormatting.GRAY));
    }
}
