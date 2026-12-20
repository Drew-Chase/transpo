package com.github.drewchase.fabric.transpo.registry;

import com.github.drewchase.fabric.transpo.Transpo;
import com.github.drewchase.fabric.transpo.block.ItemNetworkControllerBlock;
import com.github.drewchase.fabric.transpo.block.TransferBusBlock;
import com.github.drewchase.fabric.transpo.block.entity.ItemNetworkControllerBlockEntity;
import com.github.drewchase.fabric.transpo.block.entity.TransferBusBlockEntity;
import com.github.drewchase.fabric.transpo.bus.BusSystem;
import com.github.drewchase.fabric.transpo.bus.BusTier;
import com.github.drewchase.fabric.transpo.bus.ItemTransferKind;
import com.github.drewchase.fabric.transpo.bus.TransferKind;
import com.github.drewchase.fabric.transpo.item.ItemNetworkControllerItem;
import com.github.drewchase.fabric.transpo.menu.ItemNetworkControllerMenu;
import com.github.drewchase.fabric.transpo.item.FilterMeshItem;
import com.github.drewchase.fabric.transpo.item.TransferBusItem;
import com.github.drewchase.fabric.transpo.menu.FilterMenu;
import com.github.drewchase.fabric.transpo.network.BusNetworking;
import com.github.drewchase.fabric.transpo.network.ControllerNetworking;
import com.github.drewchase.fabric.transpo.menu.TransferBusMenu;
import com.github.drewchase.fabric.transpo.server.TranspoCommands;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerType;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.PushReaction;

import java.util.Arrays;
import java.util.List;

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
    public static final List<Block> ITEM_TRANSFER_BUSES = Arrays.stream(BusTier.values()).map(tier -> registerBus("item_transfer_bus_tier_" + tier.level(), ItemTransferKind.INSTANCE, tier)).toList();
    public static final BlockEntityType<TransferBusBlockEntity> TRANSFER_BUS_BLOCK_ENTITY = register(BuiltInRegistries.BLOCK_ENTITY_TYPE, "transfer_bus", BlockEntityType.Builder.of(TransferBusBlockEntity::new, ITEM_TRANSFER_BUSES.toArray(Block[]::new)).build(null));
    public static final MenuType<TransferBusMenu> TRANSFER_BUS_MENU = register(BuiltInRegistries.MENU, "transfer_bus", new ExtendedScreenHandlerType<>((syncId, inventory, buffer) -> new TransferBusMenu(syncId, buffer.readBlockPos())));
    public static final Item FILTER_MESH = register(BuiltInRegistries.ITEM, "filter_mesh", new FilterMeshItem(new Item.Properties()));
    public static final MenuType<FilterMenu> FILTER_MENU = register(BuiltInRegistries.MENU, "filter", new ExtendedScreenHandlerType<>((syncId, inventory, buffer) -> new FilterMenu(syncId, inventory, buffer.readEnum(InteractionHand.class))));
    public static final CreativeModeTab MAIN_TAB =
            register(BuiltInRegistries.CREATIVE_MODE_TAB, "main",
                    FabricItemGroup.builder()
                            .icon(() -> new ItemStack(ITEM_NETWORK_CONTROLLER_BLOCK))
                            .title(Component.translatable("itemGroup.transpo.main"))
                            .displayItems((parameters, output) -> {
                                output.accept(ITEM_NETWORK_CONTROLLER_BLOCK_ITEM);
                                ITEM_TRANSFER_BUSES.forEach(output::accept);
                                output.accept(FILTER_MESH);
                            })
                            .build());

    /**
     * Forces class initialization so every registration above runs.
     */
    public static void register() {
        Transpo.LOGGER.debug("Registered Transpo content");
        TranspoCommands.registerCommands();
        ControllerNetworking.register();
        BusNetworking.register();
        BusSystem.register();
        FilterMeshItem.register();
    }

    private static Block registerBus(String path, TransferKind<?> kind, BusTier tier) {
        Block block = register(BuiltInRegistries.BLOCK, path, new TransferBusBlock(BlockBehaviour.Properties.of().strength(0.3f).sound(SoundType.METAL).pushReaction(PushReaction.BLOCK), kind, tier));
        register(BuiltInRegistries.ITEM, path, new TransferBusItem(block, new Item.Properties()));
        return block;
    }

    private static <T, R extends T> R register(Registry<T> registry, String path, R value) {
        return Registry.register(registry, Transpo.id(path), value);
    }
}
