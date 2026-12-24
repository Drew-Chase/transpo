package com.github.drewchase.fabric.transpo.platform;

import com.github.drewchase.fabric.transpo.client.render.BlockDrawer;
import net.minecraft.client.color.block.BlockColors;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterColorHandlersEvent;
//? if neoforge && >=1.20.5
/*import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;*/
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.ToIntFunction;

/** Tells the client how our content looks. Everything waits here until Forge asks for it. */
@ClientOnly
public final class ClientSetup {
    private static final List<Runnable> SETUP = new ArrayList<>();
    //? if neoforge && >=1.20.5
    /*private static final List<Consumer<RegisterMenuScreensEvent>> SCREENS = new ArrayList<>();*/
    private static final List<Consumer<EntityRenderersEvent.RegisterRenderers>> RENDERERS = new ArrayList<>();
    private static final List<Consumer<BlockColors>> TINTS = new ArrayList<>();

    private ClientSetup() {
    }

    static void listen(IEventBus bus) {
        bus.addListener((FMLClientSetupEvent event) -> event.enqueueWork(() -> SETUP.forEach(Runnable::run)));
        //? if neoforge && >=1.21.7
        /*bus.addListener((net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent event) -> event.register(com.github.drewchase.fabric.transpo.compat.Payload.TYPE, PacketTransport::received));*/
        //? if neoforge && >=1.20.5
        /*bus.addListener((RegisterMenuScreensEvent event) -> SCREENS.forEach(screen -> screen.accept(event)));*/
        bus.addListener((EntityRenderersEvent.RegisterRenderers event) -> RENDERERS.forEach(renderer -> renderer.accept(event)));
        bus.addListener((RegisterColorHandlersEvent.Block event) -> TINTS.forEach(tint -> tint.accept(event.getBlockColors())));
    }

    public static <M extends AbstractContainerMenu, S extends Screen & MenuAccess<M>> void screen(MenuType<M> type, MenuScreens.ScreenConstructor<M, S> screen) {
        //? if neoforge && >=1.20.5 {
        /*SCREENS.add(event -> event.register(type, screen));
        *///?} else
        SETUP.add(() -> MenuScreens.register(type, screen));
    }

    public static <B extends BlockEntity> void renderer(BlockEntityType<B> type, Function<BlockEntityRendererProvider.Context, BlockDrawer<B>> renderer) {
        RENDERERS.add(event -> event.registerBlockEntityRenderer(type, renderer::apply));
    }

    @SuppressWarnings("removal")
    public static void translucent(Collection<Block> blocks) {
        SETUP.add(() -> {
            for (Block block : blocks) ItemBlockRenderTypes.setRenderLayer(block, /*? if >=1.21.6 {*//*net.minecraft.client.renderer.chunk.ChunkSectionLayer.TRANSLUCENT*//*?} else {*/net.minecraft.client.renderer.RenderType.translucent()/*?}*/);
        });
    }

    /** Colors the tinted faces of a block's model. */
    public static void tint(Block block, ToIntFunction<BlockState> color) {
        TINTS.add(colors -> colors.register((state, level, pos, index) -> color.applyAsInt(state), block));
    }
}
