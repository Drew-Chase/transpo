package com.github.drewchase.fabric.transpo.platform;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import com.github.drewchase.fabric.transpo.Transpo;
import net.minecraft.core.Registry;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
//? if >=1.20
import net.minecraft.network.chat.Component;
//? if >=1.19.3 {
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
//?} else
/*import net.fabricmc.fabric.api.client.itemgroup.FabricItemGroupBuilder;*/

import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Puts our content into the registries of the game. */
public final class Registrar {
    private Registrar() {
    }

    public static <T, R extends T> R register(Registry<T> registry, String path, R value) {
        return Registry.register(registry, Transpo.id(path), value);
    }

    public static <T extends BlockEntity> BlockEntityType<T> blockEntity(String path, BiFunction<BlockPos, BlockState, T> create, Block... blocks) {
        //? if >=1.19.2 {
        //? if >=1.21.2 {
        /*return register(BuiltInRegistries.BLOCK_ENTITY_TYPE, path, net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder.<T>create(create::apply, blocks).build());
        *///?} else
        return register(BuiltInRegistries.BLOCK_ENTITY_TYPE, path, BlockEntityType.Builder.of(create::apply, blocks).build(null));
        //?} else
        /*return register(BuiltInRegistries.BLOCK_ENTITY_TYPE, path, net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder.create(create::apply, blocks).build());*/
    }

    /** A creative tab, called itemGroup.transpo.path in the language files. */
    public static CreativeModeTab tab(String path, Supplier<ItemStack> icon, Consumer<Consumer<ItemLike>> items) {
        //? if >=1.20 {
        return register(BuiltInRegistries.CREATIVE_MODE_TAB, path, FabricItemGroup.builder().icon(icon).title(Component.translatable("itemGroup.transpo." + path))
                .displayItems((parameters, output) -> items.accept(output::accept)).build());
        //?} elif >=1.19.4 {
        /*return FabricItemGroup.builder(Transpo.id(path)).icon(icon).displayItems((parameters, output) -> items.accept(output::accept)).build();
        *///?} elif >=1.19.3 {
        /*return FabricItemGroup.builder(Transpo.id(path)).icon(icon).displayItems((flags, output, operator) -> items.accept(output::accept)).build();
        *///?} else
        /*return FabricItemGroupBuilder.create(Transpo.id(path)).icon(icon).appendItems(list -> items.accept(item -> list.add(new ItemStack(item)))).build();*/
    }
}
