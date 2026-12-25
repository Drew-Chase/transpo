package com.github.drewchase.fabric.transpo.compat;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
//? if >=1.20.5 {
/*import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.CustomData;
import org.jetbrains.annotations.NotNull;
*///?}
//? if >=1.21.6 {
/*import com.mojang.serialization.MapCodec;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
*///?}

/** A block entity with the methods of 1.20.1, see {@link ModBlock}. */
public abstract class ModBlockEntity extends BlockEntity {
    protected ModBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    /** What the dropped item keeps from 1.20.5 on, where a loot table cannot choose parts of it. */
    protected void saveForItem(CompoundTag tag) {
        saveAdditional(tag);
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

    //? if >=1.21.6 {

    /^/^¹* Our data lies directly in the tag of the block entity. ¹^/
    private static final MapCodec<CompoundTag> WHOLE = MapCodec.assumeMapUnsafe(CompoundTag.CODEC);

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        CompoundTag tag = new CompoundTag();
        if (level == null) saveAdditional(tag);
        else DataScope.run(level.registryAccess(), () -> saveAdditional(tag));
        output.store(WHOLE, tag);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        CompoundTag tag = input.read(WHOLE).orElseGet(CompoundTag::new);
        DataScope.run(input.lookup(), () -> load(tag));
    }
    ^///?} else {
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
    //?}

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
        DataScope.run(level.registryAccess(), () -> saveForItem(tag));
        if (tag.isEmpty()) return;
        tag.putString("id", String.valueOf(net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(getType())));
        components.set(DataComponents.BLOCK_ENTITY_DATA, /^? if >=1.21.9 {^//^net.minecraft.world.item.component.TypedEntityData.of(getType(), tag)^//^?} else {^/CustomData.of(tag)/^?}^/);
    }
    *///?}
}
