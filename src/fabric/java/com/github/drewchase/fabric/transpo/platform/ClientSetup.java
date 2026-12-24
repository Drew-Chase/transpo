package com.github.drewchase.fabric.transpo.platform;

//? if >=1.21.6 {
/*import net.fabricmc.fabric.api.client.rendering.v1.BlockRenderLayerMap;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
*///?} else {
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.minecraft.client.renderer.RenderType;
//?}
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
import java.util.function.ToIntFunction;

/** Tells the client how our content looks. Only for use while the client starts. */
@ClientOnly
public final class ClientSetup {
    private ClientSetup() {
    }

    public static <M extends AbstractContainerMenu, S extends Screen & MenuAccess<M>> void screen(MenuType<M> type, MenuScreens.ScreenConstructor<M, S> screen) {
        MenuScreens.register(type, screen);
    }

    public static <B extends BlockEntity> void renderer(BlockEntityType<B> type, BlockEntityRendererProvider<? super B> renderer) {
        //? if >=1.19.2 {
        BlockEntityRenderers.register(type, renderer::create);
        //?} else
        /*net.fabricmc.fabric.api.client.rendering.v1.BlockEntityRendererRegistry.register(type, (net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider<B>) context -> (net.minecraft.client.renderer.blockentity.BlockEntityRenderer<B>) renderer.create(context));*/
    }

    public static void translucent(Collection<Block> blocks) {
        for (Block block : blocks) BlockRenderLayerMap./*? if >=1.21.6 {*//*putBlock(block, ChunkSectionLayer.TRANSLUCENT)*//*?} else {*/INSTANCE.putBlock(block, RenderType.translucent())/*?}*/;
    }

    /** Colors the tinted faces of a block's model. */
    public static void tint(Block block, ToIntFunction<BlockState> color) {
        ColorProviderRegistry.BLOCK.register((state, level, pos, index) -> color.applyAsInt(state), block);
    }
}
