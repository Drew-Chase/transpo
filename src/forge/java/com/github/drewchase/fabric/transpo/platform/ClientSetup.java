package com.github.drewchase.fabric.transpo.platform;

import com.github.drewchase.fabric.transpo.client.render.BlockDrawer;
import com.github.drewchase.fabric.transpo.client.screen.ConfigScreen;
import net.minecraft.client.color.block.BlockColors;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
//? if <26.1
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
//? if neoforge && >=1.20.5 && <26.4
/*import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;*/
//? if >=1.19 && (forge || <1.20.5)
import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
//? if >=26.4 {
/*import net.minecraft.client.core.registries.ClientRegistries;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraftforge.registries.RegisterEvent;
*///?}
import org.jetbrains.annotations.Nullable;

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
    //? if >=26.4 {
    /*// Screens and renderers have registries of their own, which are filled after those of the content.
    private static final List<Consumer<RegisterEvent>> SCREENS = new ArrayList<>();
    private static final List<Consumer<RegisterEvent>> RENDERERS = new ArrayList<>();
    *///?} else {
    //? if neoforge && >=1.20.5
    /*private static final List<Consumer<RegisterMenuScreensEvent>> SCREENS = new ArrayList<>();*/
    private static final List<Consumer<EntityRenderersEvent.RegisterRenderers>> RENDERERS = new ArrayList<>();
    //?}
    private static final List<Consumer<BlockColors>> TINTS = new ArrayList<>();

    private ClientSetup() {
    }

    /** What the list of mods opens. */
    static Screen configScreen(Object parent) {
        return new ConfigScreen((Screen) parent);
    }

    /** Adds the Config button in the list of mods. */
    static void addConfigButton(@Nullable Object context) {
        //? if neoforge && >=1.21 {
        /*ModLoadingContext.get().registerExtensionPoint(net.neoforged.neoforge.client.gui.IConfigScreenFactory.class, () -> (container, parent) -> configScreen(parent));
        *///?} elif neoforge && >=1.20.5 {
        /*ModLoadingContext.get().registerExtensionPoint(net.neoforged.neoforge.client.gui.IConfigScreenFactory.class, () -> (client, parent) -> configScreen(parent));
        *///?} elif <1.19 {
        /*ModLoadingContext.get().registerExtensionPoint(net.minecraftforge.client.ConfigGuiHandler.ConfigGuiFactory.class, () -> new net.minecraftforge.client.ConfigGuiHandler.ConfigGuiFactory((client, parent) -> configScreen(parent)));
        *///?} elif forge && >=26.4 {
        /*((ModLoadingContext) context).registerExtensionPoint(ConfigScreenHandler.ConfigScreenFactory.class, () -> new ConfigScreenHandler.ConfigScreenFactory((client, parent) -> configScreen(parent)));
        *///?} else
        ModLoadingContext.get().registerExtensionPoint(ConfigScreenHandler.ConfigScreenFactory.class, () -> new ConfigScreenHandler.ConfigScreenFactory((client, parent) -> configScreen(parent)));
    }

    static void listen(IEventBus bus) {
        bus.addListener((FMLClientSetupEvent event) -> event.enqueueWork(() -> SETUP.forEach(Runnable::run)));
        //? if neoforge && >=1.21.7
        /*bus.addListener((net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent event) -> event.register(com.github.drewchase.fabric.transpo.compat.Payload.TYPE, PacketTransport::received));*/
        //? if >=26.4 {
        /*bus.addListener((RegisterEvent event) -> {
            if (event.getRegistryKey().equals(ClientRegistries.MENU_SCREEN)) SCREENS.forEach(screen -> screen.accept(event));
            else if (event.getRegistryKey().equals(ClientRegistries.BLOCK_ENTITY_RENDERER)) RENDERERS.forEach(renderer -> renderer.accept(event));
        });
        *///?}
        //? if neoforge && >=1.20.5 && <26.4
        /*bus.addListener((RegisterMenuScreensEvent event) -> SCREENS.forEach(screen -> screen.accept(event)));*/
        //? if forge && >=26.1 {
        /*//? if <26.4
        EntityRenderersEvent.RegisterRenderers.BUS.addListener(event -> RENDERERS.forEach(renderer -> renderer.accept(event)));
        RegisterColorHandlersEvent.Block.BUS.addListener(event -> TINTS.forEach(tint -> tint.accept(event.getBlockColors())));
        *///?} else {
        //? if <26.4
        bus.addListener((EntityRenderersEvent.RegisterRenderers event) -> RENDERERS.forEach(renderer -> renderer.accept(event)));
        //? if neoforge && >=26.1 {
        /*bus.addListener((RegisterColorHandlersEvent.BlockTintSources event) -> TINTS.forEach(tint -> tint.accept(event.getBlockColors())));
        *///?} else
        bus.addListener((RegisterColorHandlersEvent.Block event) -> TINTS.forEach(tint -> tint.accept(event.getBlockColors())));
        //?}
    }

    public static <M extends AbstractContainerMenu, S extends Screen & MenuAccess<M>> void screen(MenuType<M> type, MenuScreens.ScreenConstructor<M, S> screen) {
        //? if >=26.4 {
        /*SCREENS.add(event -> event.register(ClientRegistries.MENU_SCREEN, BuiltInRegistries.MENU.getKey(type), () -> screen));
        *///?} elif neoforge && >=1.20.5 {
        /*SCREENS.add(event -> event.register(type, screen));
        *///?} else
        SETUP.add(() -> MenuScreens.register(type, screen));
    }

    public static <B extends BlockEntity> void renderer(BlockEntityType<B> type, Function<BlockEntityRendererProvider.Context, BlockDrawer<B>> renderer) {
        //? if >=26.4 {
        /*BlockEntityRendererProvider<B, BlockDrawer.State<B>> provider = renderer::apply;
        RENDERERS.add(event -> event.register(ClientRegistries.BLOCK_ENTITY_RENDERER, BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(type), () -> provider));
        *///?} else
        RENDERERS.add(event -> event.registerBlockEntityRenderer(type, renderer::apply));
    }

    /** Since 26.1 the textures decide this. */
    @SuppressWarnings("removal")
    public static void translucent(Collection<Block> blocks) {
        //? if <26.1 {
        SETUP.add(() -> {
            for (Block block : blocks) ItemBlockRenderTypes.setRenderLayer(block, /*? if >=1.21.6 {*//*net.minecraft.client.renderer.chunk.ChunkSectionLayer.TRANSLUCENT*//*?} else {*/net.minecraft.client.renderer.RenderType.translucent()/*?}*/);
        });
        //?}
    }

    /** Colors the tinted faces of a block's model. The color needs no alpha. */
    public static void tint(Block block, ToIntFunction<BlockState> color) {
        //? if >=26.1 {
        /*TINTS.add(colors -> colors.register(java.util.List.of(state -> 0xFF000000 | color.applyAsInt(state)), block));
        *///?} else
        TINTS.add(colors -> colors.register((state, level, pos, index) -> color.applyAsInt(state), block));
    }
}
