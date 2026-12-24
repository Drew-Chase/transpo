package com.github.drewchase.fabric.transpo.compat;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
//? if >=26.1 {
/*import com.github.drewchase.fabric.transpo.Transpo;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
*///?}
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
    public static <D extends ModSavedData> D of(ServerLevel level, Function<CompoundTag, D> load, Supplier<D> create, String name) {
        var storage = level.getDataStorage();
        //? if >=1.21.5 {
        /*var codec = CompoundTag.CODEC.xmap(
                tag -> DataScope.get(level.registryAccess(), () -> load.apply(tag)),
                (D data) -> DataScope.get(level.registryAccess(), () -> data.save(new CompoundTag())));
        //? if >=26.1 {
        /^var id = Transpo.id(name.substring(Transpo.MOD_ID.length() + 1));
        carryOver(level, name, id);
        return storage.computeIfAbsent(new SavedDataType<>(id, create, codec, DataFixTypes.SAVED_DATA_COMMAND_STORAGE));
        ^///?} else
        return storage.computeIfAbsent(new SavedDataType<>(name, create, codec, DataFixTypes.SAVED_DATA_COMMAND_STORAGE));
        *///?} elif >=1.20.5 {
        /*return storage.computeIfAbsent(new Factory<>(create, (tag, registries) -> DataScope.get(registries, () -> load.apply(tag)), DataFixTypes.SAVED_DATA_COMMAND_STORAGE), name);
        *///?} elif >=1.20.2 {
        /*return storage.computeIfAbsent(new Factory<>(create, load, DataFixTypes.SAVED_DATA_COMMAND_STORAGE), name);
        *///?} else
        return storage.computeIfAbsent(load, create, name);
    }
    //? if >=26.1 {

    /*/^* Since 26.1 every mod and dimension has a folder of its own. Minecraft only moves its own files there, so ours follow here. ^/
    private static void carryOver(ServerLevel level, String oldName, ResourceLocation id) {
        Path world = level.getServer().getWorldPath(LevelResource.ROOT);
        Path folder = DimensionType.getStorageFolder(level.dimension(), world);
        Path file = id.withSuffix(".dat").resolveAgainst(folder.resolve("data"));
        Path before = level.dimension() == Level.OVERWORLD ? world : level.dimension() == Level.NETHER ? world.resolve("DIM-1") : level.dimension() == Level.END ? world.resolve("DIM1") : folder;
        Path old = before.resolve("data").resolve(oldName + ".dat");
        if (Files.exists(file) || !Files.exists(old)) return;
        try {
            Files.createDirectories(file.getParent());
            // Complete or not there at all, even if the game dies meanwhile.
            Path copy = file.resolveSibling(file.getFileName() + ".tmp");
            Files.copy(old, copy, StandardCopyOption.REPLACE_EXISTING);
            Files.move(copy, file, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            // Going on would start with empty data and save it over what the player has.
            throw new UncheckedIOException("Could not move " + old + " to " + file, e);
        }
    }
    *///?}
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
