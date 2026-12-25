package com.github.drewchase.fabric.transpo.platform;

import com.github.drewchase.fabric.transpo.client.render.BlockDrawer;
import com.github.drewchase.fabric.transpo.client.screen.ConfigScreen;
//? if >=26.1 {
//?} elif >=1.21.6 {
/*import net.fabricmc.fabric.api.client.rendering.v1.BlockRenderLayerMap;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
*///?} else {
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.minecraft.client.renderer.RenderType;
//?}
//? if <26.1
import net.fabricmc.fabric.api.client.rendering.v1.ColorProviderRegistry;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
//? if >=1.19.2
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Collection;
import java.util.function.Function;
import java.util.function.ToIntFunction;

/** Tells the client how our content looks. Only for use while the client starts. */
@ClientOnly
public final class ClientSetup {
    private ClientSetup() {
    }

    /** What the list of mods opens. */
    static Screen configScreen(Object parent) {
        return new ConfigScreen((Screen) parent);
    }

    public static <M extends AbstractContainerMenu, S extends Screen & MenuAccess<M>> void screen(MenuType<M> type, MenuScreens.ScreenConstructor<M, S> screen) {
        //? if >=26.4 {
        /*net.minecraft.core.Registry.register(net.minecraft.client.core.registries.BuiltInClientRegistries.MENU_SCREEN, net.minecraft.core.registries.BuiltInRegistries.MENU.getKey(type), screen);
        *///?} else
        MenuScreens.register(type, screen);
    }

    public static <B extends BlockEntity> void renderer(BlockEntityType<B> type, Function<BlockEntityRendererProvider.Context, BlockDrawer<B>> renderer) {
        //? if >=26.4 {
        /*BlockEntityRendererProvider<B, BlockDrawer.State<B>> provider = renderer::apply;
        net.minecraft.core.Registry.register(net.minecraft.client.core.registries.BuiltInClientRegistries.BLOCK_ENTITY_RENDERER, net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(type), provider);
        *///?} elif >=1.19.2 {
        BlockEntityRenderers.register(type, renderer::apply);
        //?} else
        /*net.fabricmc.fabric.api.client.rendering.v1.BlockEntityRendererRegistry.register(type, renderer::apply);*/
    }

    /** Since 26.1 the textures decide this. */
    public static void translucent(Collection<Block> blocks) {
        //? if <26.1 {
        for (Block block : blocks) BlockRenderLayerMap./*? if >=1.21.6 {*//*putBlock(block, ChunkSectionLayer.TRANSLUCENT)*//*?} else {*/INSTANCE.putBlock(block, RenderType.translucent())/*?}*/;
        //?}
    }

    /** Colors the tinted faces of a block's model. The color needs no alpha. */
    public static void tint(Block block, ToIntFunction<BlockState> color) {
        //? if >=26.1 {
        /*net.fabricmc.fabric.api.client.rendering.v1.BlockColorRegistry.register(java.util.List.of(state -> 0xFF000000 | color.applyAsInt(state)), block);
        *///?} else
        ColorProviderRegistry.BLOCK.register((state, level, pos, index) -> color.applyAsInt(state), block);
    }
}
