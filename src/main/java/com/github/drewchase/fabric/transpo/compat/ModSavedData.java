package com.github.drewchase.fabric.transpo.compat;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.DimensionDataStorage;
//? if >=1.21.5
/*import net.minecraft.world.level.saveddata.SavedDataType;*/
//? if >=1.20.5 {
/*import net.minecraft.core.HolderLookup;
import org.jetbrains.annotations.NotNull;
*///?}
//? if >=1.20.2
/*import net.minecraft.util.datafix.DataFixTypes;*/

import java.util.function.Function;
import java.util.function.Supplier;

/** Data of a world with the methods of 1.20.1, see {@link ModBlock}. */
public abstract class ModSavedData extends SavedData {
    /** Loads the data on first use, and makes it if the world has none. */
    public static <D extends ModSavedData> D of(DimensionDataStorage storage, Function<CompoundTag, D> load, Supplier<D> create, String name) {
        //? if >=1.21.5 {
        /*return storage.computeIfAbsent(new SavedDataType<>(name, context -> create.get(), context -> CompoundTag.CODEC.xmap(
                tag -> DataScope.get(context.levelOrThrow().registryAccess(), () -> load.apply(tag)),
                data -> DataScope.get(context.levelOrThrow().registryAccess(), () -> data.save(new CompoundTag()))), DataFixTypes.SAVED_DATA_COMMAND_STORAGE));
        *///?} elif >=1.20.5 {
        /*return storage.computeIfAbsent(new Factory<>(create, (tag, registries) -> DataScope.get(registries, () -> load.apply(tag)), DataFixTypes.SAVED_DATA_COMMAND_STORAGE), name);
        *///?} elif >=1.20.2 {
        /*return storage.computeIfAbsent(new Factory<>(create, load, DataFixTypes.SAVED_DATA_COMMAND_STORAGE), name);
        *///?} else
        return storage.computeIfAbsent(load, create, name);
    }
    //? if >=1.21.5 {

    /*public abstract CompoundTag save(CompoundTag tag);
    *///?} elif >=1.20.5 {

    /*public abstract @NotNull CompoundTag save(CompoundTag tag);

    @Override
    public @NotNull CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        return DataScope.get(registries, () -> save(tag));
    }
    *///?}
}
