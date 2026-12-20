package com.github.drewchase.fabric.transpo.registry;

import com.github.drewchase.fabric.transpo.Transpo;
import com.github.drewchase.fabric.transpo.block.ItemNetworkControllerBlock;
import com.github.drewchase.fabric.transpo.block.entity.ItemNetworkControllerBlockEntity;
import com.github.drewchase.fabric.transpo.item.ItemNetworkControllerItem;
import com.github.drewchase.fabric.transpo.menu.ItemNetworkControllerMenu;
import com.github.drewchase.fabric.transpo.network.ControllerNetworking;
import com.github.drewchase.fabric.transpo.server.TranspoCommands;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;

/**
 * Central place where every block, item, block entity type, menu type, and creative tab is registered.
 * {@link #register()} must be called from the main entrypoint so these static fields initialize.
 */
public final class TranspoRegistries {
    private TranspoRegistries() {
    }

    public static final Block ITEM_NETWORK_CONTROLLER_BLOCK = register(BuiltInRegistries.BLOCK, "item_network_controller_block", new ItemNetworkControllerBlock(BlockBehaviour.Properties.of().strength(0.3f).sound(SoundType.STONE).noOcclusion()));
    public static final Item ITEM_NETWORK_CONTROLLER_BLOCK_ITEM = register(BuiltInRegistries.ITEM, "item_network_controller_block", new ItemNetworkControllerItem(ITEM_NETWORK_CONTROLLER_BLOCK, new Item.Properties()));
    public static final BlockEntityType<ItemNetworkControllerBlockEntity> ITEM_NETWORK_CONTROLLER_BLOCK_ENTITY = register(BuiltInRegistries.BLOCK_ENTITY_TYPE, "item_network_controller", BlockEntityType.Builder.of(ItemNetworkControllerBlockEntity::new, ITEM_NETWORK_CONTROLLER_BLOCK).build(null));
    public static final MenuType<ItemNetworkControllerMenu> ITEM_NETWORK_CONTROLLER_MENU = register(BuiltInRegistries.MENU, "item_network_controller", new MenuType<>((syncId, inventory) -> new ItemNetworkControllerMenu(syncId), FeatureFlags.VANILLA_SET));
    public static final CreativeModeTab MAIN_TAB =
            register(BuiltInRegistries.CREATIVE_MODE_TAB, "main",
                    FabricItemGroup.builder()
                            .icon(() -> new ItemStack(ITEM_NETWORK_CONTROLLER_BLOCK))
                            .title(Component.translatable("itemGroup.transpo.main"))
                            .displayItems((parameters, output) -> {
                                output.accept(ITEM_NETWORK_CONTROLLER_BLOCK_ITEM);
                            })
                            .build());

    /**
     * Forces class initialization so every registration above runs.
     */
    public static void register() {
        Transpo.LOGGER.debug("Registered Transpo content");
        TranspoCommands.registerCommands();
        ControllerNetworking.register();
    }

    private static <T, R extends T> R register(Registry<T> registry, String path, R value) {
        return Registry.register(registry, Transpo.id(path), value);
    }
}
