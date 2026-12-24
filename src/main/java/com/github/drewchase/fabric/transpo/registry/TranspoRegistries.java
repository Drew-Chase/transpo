package com.github.drewchase.fabric.transpo.registry;

import com.github.drewchase.fabric.transpo.platform.PacketTransport;
import com.github.drewchase.fabric.transpo.Transpo;
import com.github.drewchase.fabric.transpo.block.EntityPortalBlock;
import com.github.drewchase.fabric.transpo.block.EntityPortalControllerBlock;
import com.github.drewchase.fabric.transpo.block.EntityPortalPartBlock;
import com.github.drewchase.fabric.transpo.block.EntityPortalPowerModuleBlock;
import com.github.drewchase.fabric.transpo.block.NetworkBatteryBlock;
import com.github.drewchase.fabric.transpo.block.NetworkControllerBlock;
import com.github.drewchase.fabric.transpo.block.PumpBlock;
import com.github.drewchase.fabric.transpo.block.TankBlock;
import com.github.drewchase.fabric.transpo.block.TransferBusBlock;
import com.github.drewchase.fabric.transpo.block.UniversalControllerBlock;
import com.github.drewchase.fabric.transpo.block.VoidGeneratorBlock;
import com.github.drewchase.fabric.transpo.block.entity.EntityPortalControllerBlockEntity;
import com.github.drewchase.fabric.transpo.block.entity.EntityPortalPowerModuleBlockEntity;
import com.github.drewchase.fabric.transpo.block.entity.NetworkBatteryBlockEntity;
import com.github.drewchase.fabric.transpo.block.entity.NetworkControllerBlockEntity;
import com.github.drewchase.fabric.transpo.block.entity.PumpBlockEntity;
import com.github.drewchase.fabric.transpo.block.entity.TankBlockEntity;
import com.github.drewchase.fabric.transpo.block.entity.TransferBusBlockEntity;
import com.github.drewchase.fabric.transpo.block.entity.VoidGeneratorBlockEntity;
import com.github.drewchase.fabric.transpo.bus.BusSystem;
import com.github.drewchase.fabric.transpo.bus.BusTier;
import com.github.drewchase.fabric.transpo.bus.EnergyTransferKind;
import com.github.drewchase.fabric.transpo.bus.FluidTransferKind;
import com.github.drewchase.fabric.transpo.bus.ItemTransferKind;
import com.github.drewchase.fabric.transpo.bus.TransferKind;
import com.github.drewchase.fabric.transpo.item.FilterMeshItem;
import com.github.drewchase.fabric.transpo.item.NetworkControllerItem;
import com.github.drewchase.fabric.transpo.item.TransferBusItem;
import com.github.drewchase.fabric.transpo.item.WirelessControllerItem;
import com.github.drewchase.fabric.transpo.item.WrenchItem;
import com.github.drewchase.fabric.transpo.menu.EntityPortalMenu;
import com.github.drewchase.fabric.transpo.menu.FilterMenu;
import com.github.drewchase.fabric.transpo.menu.NetworkControllerMenu;
import com.github.drewchase.fabric.transpo.menu.PumpMenu;
import com.github.drewchase.fabric.transpo.menu.TransferBusMenu;
import com.github.drewchase.fabric.transpo.menu.VoidGeneratorMenu;
import com.github.drewchase.fabric.transpo.network.BusNetworking;
import com.github.drewchase.fabric.transpo.network.ControllerNetworking;
import com.github.drewchase.fabric.transpo.portal.PortalSystem;
import com.github.drewchase.fabric.transpo.recipe.UpgradeRecipe;
import com.github.drewchase.fabric.transpo.server.TranspoCommands;
import com.github.drewchase.fabric.transpo.transfer.TransferType;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerType;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.PushReaction;
import team.reborn.energy.api.EnergyStorage;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

/**
 * Central place where every block, item, block entity type, menu type, and creative tab is registered.
 * {@link #register()} must be called from the main entrypoint so these static fields initialize.
 */
public final class TranspoRegistries {
    private TranspoRegistries() {
    }

    public static final Block ITEM_NETWORK_CONTROLLER_BLOCK = register(BuiltInRegistries.BLOCK, "item_network_controller_block", new NetworkControllerBlock(BlockBehaviour.Properties.of().strength(0.3f).sound(SoundType.STONE).noOcclusion(), TransferType.ITEM));
    public static final Item ITEM_NETWORK_CONTROLLER_BLOCK_ITEM = register(BuiltInRegistries.ITEM, "item_network_controller_block", new NetworkControllerItem(ITEM_NETWORK_CONTROLLER_BLOCK, new Item.Properties()));
    public static final Block FLUID_NETWORK_CONTROLLER_BLOCK = register(BuiltInRegistries.BLOCK, "fluid_network_controller_block", new NetworkControllerBlock(BlockBehaviour.Properties.of().strength(0.3f).sound(SoundType.STONE).noOcclusion(), TransferType.FLUID));
    public static final Item FLUID_NETWORK_CONTROLLER_BLOCK_ITEM = register(BuiltInRegistries.ITEM, "fluid_network_controller_block", new NetworkControllerItem(FLUID_NETWORK_CONTROLLER_BLOCK, new Item.Properties()));
    public static final Block ENERGY_NETWORK_CONTROLLER_BLOCK = register(BuiltInRegistries.BLOCK, "energy_network_controller_block", new NetworkControllerBlock(BlockBehaviour.Properties.of().strength(0.3f).sound(SoundType.STONE).noOcclusion(), TransferType.ENERGY));
    public static final Item ENERGY_NETWORK_CONTROLLER_BLOCK_ITEM = register(BuiltInRegistries.ITEM, "energy_network_controller_block", new NetworkControllerItem(ENERGY_NETWORK_CONTROLLER_BLOCK, new Item.Properties()));
    public static final Block UNIVERSAL_CONTROLLER = register(BuiltInRegistries.BLOCK, "universal_controller", new UniversalControllerBlock(BlockBehaviour.Properties.of().strength(0.3f).sound(SoundType.STONE).noOcclusion()));
    public static final Item UNIVERSAL_CONTROLLER_ITEM = register(BuiltInRegistries.ITEM, "universal_controller", new NetworkControllerItem(UNIVERSAL_CONTROLLER, new Item.Properties()));
    public static final BlockEntityType<NetworkControllerBlockEntity> NETWORK_CONTROLLER_BLOCK_ENTITY = register(BuiltInRegistries.BLOCK_ENTITY_TYPE, "item_network_controller", BlockEntityType.Builder.of(NetworkControllerBlockEntity::new, ITEM_NETWORK_CONTROLLER_BLOCK, FLUID_NETWORK_CONTROLLER_BLOCK, ENERGY_NETWORK_CONTROLLER_BLOCK, UNIVERSAL_CONTROLLER).build(null));
    public static final MenuType<NetworkControllerMenu> NETWORK_CONTROLLER_MENU = register(BuiltInRegistries.MENU, "item_network_controller", new ExtendedScreenHandlerType<>((syncId, inventory, buffer) -> new NetworkControllerMenu(syncId, buffer)));
    public static final List<Block> NETWORK_BATTERIES = Arrays.stream(BusTier.values()).map(tier -> registerBlock("network_battery_tier_" + tier.level(), new NetworkBatteryBlock(BlockBehaviour.Properties.of().strength(0.3f).sound(SoundType.METAL).noOcclusion(), tier))).toList();
    public static final BlockEntityType<NetworkBatteryBlockEntity> NETWORK_BATTERY_BLOCK_ENTITY = register(BuiltInRegistries.BLOCK_ENTITY_TYPE, "network_battery", BlockEntityType.Builder.of(NetworkBatteryBlockEntity::new, NETWORK_BATTERIES.toArray(Block[]::new)).build(null));
    public static final List<Block> ITEM_TRANSFER_BUSES = Arrays.stream(BusTier.values()).map(tier -> registerBus("item_transfer_bus_tier_" + tier.level(), ItemTransferKind.INSTANCE, tier)).toList();
    public static final List<Block> FLUID_TRANSFER_BUSES = Arrays.stream(BusTier.values()).map(tier -> registerBus("fluid_transfer_bus_tier_" + tier.level(), FluidTransferKind.INSTANCE, tier)).toList();
    public static final List<Block> ENERGY_CABLES = Arrays.stream(BusTier.values()).map(tier -> registerBus("energy_cable_tier_" + tier.level(), EnergyTransferKind.INSTANCE, tier)).toList();
    public static final BlockEntityType<TransferBusBlockEntity> TRANSFER_BUS_BLOCK_ENTITY = register(BuiltInRegistries.BLOCK_ENTITY_TYPE, "transfer_bus", BlockEntityType.Builder.of(TransferBusBlockEntity::new, Stream.of(ITEM_TRANSFER_BUSES, FLUID_TRANSFER_BUSES, ENERGY_CABLES).flatMap(List::stream).toArray(Block[]::new)).build(null));
    public static final MenuType<TransferBusMenu> TRANSFER_BUS_MENU = register(BuiltInRegistries.MENU, "transfer_bus", new ExtendedScreenHandlerType<>((syncId, inventory, buffer) -> new TransferBusMenu(syncId, buffer.readBlockPos())));
    public static final List<Block> TANKS = Arrays.stream(BusTier.values()).map(tier -> registerBlock("fluid_tank_tier_" + tier.level(), new TankBlock(BlockBehaviour.Properties.of().strength(0.3f).sound(SoundType.GLASS).noOcclusion().isViewBlocking((state, level, pos) -> false).isSuffocating((state, level, pos) -> false).isRedstoneConductor((state, level, pos) -> false), tier))).toList();
    public static final BlockEntityType<TankBlockEntity> TANK_BLOCK_ENTITY = register(BuiltInRegistries.BLOCK_ENTITY_TYPE, "fluid_tank", BlockEntityType.Builder.of(TankBlockEntity::new, TANKS.toArray(Block[]::new)).build(null));
    public static final List<Block> PUMPS = Arrays.stream(BusTier.values()).map(tier -> registerBlock("fluid_pump_tier_" + tier.level(), new PumpBlock(BlockBehaviour.Properties.of().strength(0.3f).sound(SoundType.METAL).noOcclusion(), tier))).toList();
    public static final BlockEntityType<PumpBlockEntity> PUMP_BLOCK_ENTITY = register(BuiltInRegistries.BLOCK_ENTITY_TYPE, "fluid_pump", BlockEntityType.Builder.of(PumpBlockEntity::new, PUMPS.toArray(Block[]::new)).build(null));
    public static final MenuType<PumpMenu> PUMP_MENU = register(BuiltInRegistries.MENU, "fluid_pump", new ExtendedScreenHandlerType<>((syncId, inventory, buffer) -> new PumpMenu(syncId, inventory.player.level(), buffer.readBlockPos())));
    public static final Block VOID_GENERATOR = registerBlock("void_generator", new VoidGeneratorBlock(BlockBehaviour.Properties.of().strength(0.3f).sound(SoundType.METAL).noOcclusion().lightLevel(state -> state.getValue(VoidGeneratorBlock.LIT) ? 7 : 0)));
    public static final BlockEntityType<VoidGeneratorBlockEntity> VOID_GENERATOR_BLOCK_ENTITY = register(BuiltInRegistries.BLOCK_ENTITY_TYPE, "void_generator", BlockEntityType.Builder.of(VoidGeneratorBlockEntity::new, VOID_GENERATOR).build(null));
    public static final MenuType<VoidGeneratorMenu> VOID_GENERATOR_MENU = register(BuiltInRegistries.MENU, "void_generator", new MenuType<>(VoidGeneratorMenu::new, FeatureFlags.VANILLA_SET));
    public static final Block ENTITY_PORTAL_FRAME = registerBlock("entity_portal_frame", new EntityPortalPartBlock(portalPart()));
    public static final Block ENTITY_PORTAL_CONTROLLER = registerBlock("entity_portal_controller", new EntityPortalControllerBlock(portalPart().noOcclusion()));
    public static final BlockEntityType<EntityPortalControllerBlockEntity> ENTITY_PORTAL_CONTROLLER_BLOCK_ENTITY = register(BuiltInRegistries.BLOCK_ENTITY_TYPE, "entity_portal_controller", BlockEntityType.Builder.of(EntityPortalControllerBlockEntity::new, ENTITY_PORTAL_CONTROLLER).build(null));
    public static final Block ENTITY_PORTAL_POWER_MODULE = registerBlock("entity_portal_power_module", new EntityPortalPowerModuleBlock(portalPart().noOcclusion()));
    public static final BlockEntityType<EntityPortalPowerModuleBlockEntity> ENTITY_PORTAL_POWER_MODULE_BLOCK_ENTITY = register(BuiltInRegistries.BLOCK_ENTITY_TYPE, "entity_portal_power_module", BlockEntityType.Builder.of(EntityPortalPowerModuleBlockEntity::new, ENTITY_PORTAL_POWER_MODULE).build(null));
    /** The surface of a portal. It has no item, because only a finished frame makes it. */
    public static final Block ENTITY_PORTAL = register(BuiltInRegistries.BLOCK, "entity_portal", new EntityPortalBlock(BlockBehaviour.Properties.of().strength(-1, 3_600_000).sound(SoundType.GLASS).noCollission().noOcclusion().noLootTable().randomTicks().lightLevel(state -> 11).pushReaction(PushReaction.BLOCK)));
    public static final MenuType<EntityPortalMenu> ENTITY_PORTAL_MENU = register(BuiltInRegistries.MENU, "entity_portal", new MenuType<>((syncId, inventory) -> new EntityPortalMenu(syncId), FeatureFlags.VANILLA_SET));
    public static final Item WRENCH = register(BuiltInRegistries.ITEM, "wrench", new WrenchItem(new Item.Properties().stacksTo(1)));
    public static final Item WIRELESS_ITEM_CONTROLLER = registerWireless("item", TransferType.ITEM);
    public static final Item WIRELESS_FLUID_CONTROLLER = registerWireless("fluid", TransferType.FLUID);
    public static final Item WIRELESS_ENERGY_CONTROLLER = registerWireless("energy", TransferType.ENERGY);
    public static final Item WIRELESS_UNIVERSAL_CONTROLLER = registerWireless("universal", UniversalControllerBlock.TYPES.toArray(TransferType[]::new));
    public static final Item FILTER_MESH = register(BuiltInRegistries.ITEM, "filter_mesh", new FilterMeshItem(new Item.Properties()));
    public static final MenuType<FilterMenu> FILTER_MENU = register(BuiltInRegistries.MENU, "filter", new ExtendedScreenHandlerType<>((syncId, inventory, buffer) -> new FilterMenu(syncId, inventory, buffer.readEnum(InteractionHand.class))));
    /** Crafting components. Each core is made from the one before it, and marks the tier of what it goes into. */
    public static final List<Item> TRANSFER_CORES = Arrays.stream(BusTier.values()).map(tier -> registerItem("transfer_core_tier_" + tier.level())).toList();
    public static final Item ITEM_COUPLER = registerItem("item_coupler");
    public static final Item FLUID_COUPLER = registerItem("fluid_coupler");
    public static final Item ENERGY_COUPLER = registerItem("energy_coupler");
    public static final Item ENTITY_COUPLER = registerItem("entity_coupler");
    public static final Item NETWORK_CORE = registerItem("network_core");
    public static final RecipeSerializer<UpgradeRecipe> UPGRADE_RECIPE = register(BuiltInRegistries.RECIPE_SERIALIZER, "upgrade", new UpgradeRecipe.Serializer());
    public static final CreativeModeTab MAIN_TAB =
            register(BuiltInRegistries.CREATIVE_MODE_TAB, "main",
                    FabricItemGroup.builder()
                            .icon(() -> new ItemStack(ITEM_NETWORK_CONTROLLER_BLOCK))
                            .title(Component.translatable("itemGroup.transpo.main"))
                            .displayItems((parameters, output) -> {
                                output.accept(WRENCH);
                                output.accept(WIRELESS_UNIVERSAL_CONTROLLER);
                                output.accept(WIRELESS_ITEM_CONTROLLER);
                                output.accept(WIRELESS_FLUID_CONTROLLER);
                                output.accept(WIRELESS_ENERGY_CONTROLLER);
                                output.accept(UNIVERSAL_CONTROLLER_ITEM);
                                output.accept(ITEM_NETWORK_CONTROLLER_BLOCK_ITEM);
                                ITEM_TRANSFER_BUSES.forEach(output::accept);
                                output.accept(FILTER_MESH);
                                output.accept(FLUID_NETWORK_CONTROLLER_BLOCK_ITEM);
                                FLUID_TRANSFER_BUSES.forEach(output::accept);
                                TANKS.forEach(output::accept);
                                PUMPS.forEach(output::accept);
                                output.accept(ENERGY_NETWORK_CONTROLLER_BLOCK_ITEM);
                                ENERGY_CABLES.forEach(output::accept);
                                NETWORK_BATTERIES.forEach(output::accept);
                                output.accept(VOID_GENERATOR);
                                output.accept(ENTITY_PORTAL_CONTROLLER);
                                output.accept(ENTITY_PORTAL_POWER_MODULE);
                                output.accept(ENTITY_PORTAL_FRAME);
                                TRANSFER_CORES.forEach(output::accept);
                                output.accept(ITEM_COUPLER);
                                output.accept(FLUID_COUPLER);
                                output.accept(ENERGY_COUPLER);
                                output.accept(ENTITY_COUPLER);
                                output.accept(NETWORK_CORE);
                            })
                            .build());

    /**
     * Forces class initialization so every registration above runs.
     */
    public static void register() {
        Transpo.LOGGER.debug("Registered Transpo content");
        TranspoCommands.registerCommands();
        ControllerNetworking.register();
        PacketTransport.register();
        BusNetworking.register();
        BusSystem.register();
        PortalSystem.register();
        FilterMeshItem.register();
        FluidStorage.SIDED.registerForBlockEntity((tank, side) -> tank.group(), TANK_BLOCK_ENTITY);
        FluidStorage.SIDED.registerForBlockEntity(PumpBlockEntity::storage, PUMP_BLOCK_ENTITY);
        EnergyStorage.SIDED.registerForBlockEntity(PumpBlockEntity::energy, PUMP_BLOCK_ENTITY);
        EnergyStorage.SIDED.registerForBlockEntity(VoidGeneratorBlockEntity::energy, VOID_GENERATOR_BLOCK_ENTITY);
        EnergyStorage.SIDED.registerForBlockEntity((module, side) -> module.energy(), ENTITY_PORTAL_POWER_MODULE_BLOCK_ENTITY);
        ItemStorage.SIDED.registerForBlockEntity(VoidGeneratorBlockEntity::items, VOID_GENERATOR_BLOCK_ENTITY);
    }

    /** Portals stand up to creepers, since a trip should not end in a hole. */
    private static BlockBehaviour.Properties portalPart() {
        return BlockBehaviour.Properties.of().strength(3, 1200).sound(SoundType.STONE).pushReaction(PushReaction.BLOCK);
    }

    private static Block registerBus(String path, TransferKind<?> kind, BusTier tier) {
        Block block = register(BuiltInRegistries.BLOCK, path, new TransferBusBlock(BlockBehaviour.Properties.of().strength(0.3f).sound(SoundType.METAL).noOcclusion().pushReaction(PushReaction.BLOCK), kind, tier));
        register(BuiltInRegistries.ITEM, path, new TransferBusItem(block, new Item.Properties()));
        return block;
    }

    private static Item registerWireless(String name, TransferType... types) {
        return register(BuiltInRegistries.ITEM, "wireless_" + name + "_controller", new WirelessControllerItem(new Item.Properties(), List.of(types)));
    }

    private static Item registerItem(String path) {
        return register(BuiltInRegistries.ITEM, path, new Item(new Item.Properties()));
    }

    private static Block registerBlock(String path, Block block) {
        register(BuiltInRegistries.BLOCK, path, block);
        register(BuiltInRegistries.ITEM, path, new BlockItem(block, new Item.Properties()));
        return block;
    }

    private static <T, R extends T> R register(Registry<T> registry, String path, R value) {
        return Registry.register(registry, Transpo.id(path), value);
    }
}
