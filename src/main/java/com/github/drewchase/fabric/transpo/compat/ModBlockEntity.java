package com.github.drewchase.fabric.transpo.compat;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
//? if >=1.20.5 {
/*import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.component.CustomData;
import org.jetbrains.annotations.NotNull;
*///?}

/** A block entity with the methods of 1.20.1, see {@link ModBlock}. */
public abstract class ModBlockEntity extends BlockEntity {
    protected ModBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }
    //? if >=1.20.5 {

    /*protected void saveAdditional(CompoundTag tag) {
    }

    public void load(CompoundTag tag) {
    }

    /^* Sent to clients. *^/
    public @NotNull CompoundTag getUpdateTag() {
        return new CompoundTag();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        DataScope.run(registries, () -> saveAdditional(tag));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        DataScope.run(registries, () -> load(tag));
    }

    @Override
    public @NotNull CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return DataScope.get(registries, this::getUpdateTag);
    }

    /^* What the dropped item keeps, if the loot table asks for it: everything the block saves. *^/
    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        if (level == null) return;
        CompoundTag tag = new CompoundTag();
        DataScope.run(level.registryAccess(), () -> saveAdditional(tag));
        if (tag.isEmpty()) return;
        addEntityType(tag, getType());
        components.set(DataComponents.BLOCK_ENTITY_DATA, CustomData.of(tag));
    }
    *///?}
}
