package com.github.drewchase.fabric.transpo.registry;

import com.github.drewchase.fabric.transpo.config.ConfigFile;
import com.github.drewchase.fabric.transpo.network.ConfigNetworking;
import com.github.drewchase.fabric.transpo.network.DebugNetworking;
import com.github.drewchase.fabric.transpo.platform.Mods;
import net.minecraft.world.level.ItemLike;
import java.util.function.Consumer;
import java.util.function.Function;
import com.github.drewchase.fabric.transpo.compat.ModProperties;
import com.github.drewchase.fabric.transpo.compat.ModBlockItem;
import com.github.drewchase.fabric.transpo.Transpo;
import com.github.drewchase.fabric.transpo.block.DebugBlock;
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
import com.github.drewchase.fabric.transpo.block.entity.DebugBlockEntity;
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
import com.github.drewchase.fabric.transpo.bus.Hatch;
import com.github.drewchase.fabric.transpo.bus.ItemTransferKind;
import com.github.drewchase.fabric.transpo.bus.TransferKind;
import com.github.drewchase.fabric.transpo.item.FilterMeshItem;
import com.github.drewchase.fabric.transpo.item.NetworkBatteryItem;
import com.github.drewchase.fabric.transpo.item.NetworkControllerItem;
import com.github.drewchase.fabric.transpo.item.TransferBusItem;
import com.github.drewchase.fabric.transpo.item.WirelessControllerItem;
import com.github.drewchase.fabric.transpo.item.WrenchItem;
import com.github.drewchase.fabric.transpo.menu.DebugMenu;
import com.github.drewchase.fabric.transpo.menu.EntityPortalMenu;
import com.github.drewchase.fabric.transpo.menu.FilterMenu;
import com.github.drewchase.fabric.transpo.menu.NetworkControllerMenu;
import com.github.drewchase.fabric.transpo.menu.PumpMenu;
import com.github.drewchase.fabric.transpo.menu.TransferBusMenu;
import com.github.drewchase.fabric.transpo.menu.VoidGeneratorMenu;
import com.github.drewchase.fabric.transpo.network.BusNetworking;
import com.github.drewchase.fabric.transpo.network.ControllerNetworking;
import com.github.drewchase.fabric.transpo.platform.Menus;
import com.github.drewchase.fabric.transpo.platform.PacketTransport;
import com.github.drewchase.fabric.transpo.platform.Registrar;
import com.github.drewchase.fabric.transpo.portal.PortalSystem;
import com.github.drewchase.fabric.transpo.recipe.UpgradeRecipe;
import com.github.drewchase.fabric.transpo.server.TranspoCommands;
import com.github.drewchase.fabric.transpo.storage.BlockStorages;
import com.github.drewchase.fabric.transpo.transfer.TransferType;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

/**
 * Central place where every block, item, block entity type, menu type, and creative tab is registered.
 * {@link #register()} must be called from the main entrypoint so these static fields initialize.
 */
public final class TranspoRegistries {
    /** First, because items name their tab in older versions. */
    public static final CreativeModeTab MAIN_TAB = Registrar.tab("main", () -> new ItemStack(TranspoRegistries.ITEM_NETWORK_CONTROLLER_BLOCK), TranspoRegistries::list);
    private TranspoRegistries() {
    }

    public static final Block ITEM_NETWORK_CONTROLLER_BLOCK = create(BuiltInRegistries.BLOCK, "item_network_controller_block", id -> new NetworkControllerBlock(ModProperties.block(id).strength(0.3f).sound(SoundType.STONE).noOcclusion(), TransferType.ITEM));
    public static final Item ITEM_NETWORK_CONTROLLER_BLOCK_ITEM = create(BuiltInRegistries.ITEM, "item_network_controller_block", id -> new NetworkControllerItem(ITEM_NETWORK_CONTROLLER_BLOCK, ModProperties.blockItem(id)));
    public static final Block FLUID_NETWORK_CONTROLLER_BLOCK = create(BuiltInRegistries.BLOCK, "fluid_network_controller_block", id -> new NetworkControllerBlock(ModProperties.block(id).strength(0.3f).sound(SoundType.STONE).noOcclusion(), TransferType.FLUID));
    public static final Item FLUID_NETWORK_CONTROLLER_BLOCK_ITEM = create(BuiltInRegistries.ITEM, "fluid_network_controller_block", id -> new NetworkControllerItem(FLUID_NETWORK_CONTROLLER_BLOCK, ModProperties.blockItem(id)));
    public static final Block ENERGY_NETWORK_CONTROLLER_BLOCK = create(BuiltInRegistries.BLOCK, "energy_network_controller_block", id -> new NetworkControllerBlock(ModProperties.block(id).strength(0.3f).sound(SoundType.STONE).noOcclusion(), TransferType.ENERGY));
    public static final Item ENERGY_NETWORK_CONTROLLER_BLOCK_ITEM = create(BuiltInRegistries.ITEM, "energy_network_controller_block", id -> new NetworkControllerItem(ENERGY_NETWORK_CONTROLLER_BLOCK, ModProperties.blockItem(id)));
    public static final Block UNIVERSAL_CONTROLLER = create(BuiltInRegistries.BLOCK, "universal_controller", id -> new UniversalControllerBlock(ModProperties.block(id).strength(0.3f).sound(SoundType.STONE).noOcclusion()));
    public static final Item UNIVERSAL_CONTROLLER_ITEM = create(BuiltInRegistries.ITEM, "universal_controller", id -> new NetworkControllerItem(UNIVERSAL_CONTROLLER, ModProperties.blockItem(id)));
    public static final BlockEntityType<NetworkControllerBlockEntity> NETWORK_CONTROLLER_BLOCK_ENTITY = Registrar.blockEntity("item_network_controller", NetworkControllerBlockEntity::new, ITEM_NETWORK_CONTROLLER_BLOCK, FLUID_NETWORK_CONTROLLER_BLOCK, ENERGY_NETWORK_CONTROLLER_BLOCK, UNIVERSAL_CONTROLLER);
    public static final MenuType<NetworkControllerMenu> NETWORK_CONTROLLER_MENU = register(BuiltInRegistries.MENU, "item_network_controller", Menus.withData((syncId, inventory, buffer) -> new NetworkControllerMenu(syncId, buffer)));
    public static final List<Block> NETWORK_BATTERIES = BusTier.OF_MACHINES.stream().map(tier -> registerBattery("network_battery_tier_" + tier.level(), id -> new NetworkBatteryBlock(ModProperties.block(id).strength(0.3f).sound(SoundType.METAL).noOcclusion(), tier))).toList();
    public static final BlockEntityType<NetworkBatteryBlockEntity> NETWORK_BATTERY_BLOCK_ENTITY = Registrar.blockEntity("network_battery", NetworkBatteryBlockEntity::new, NETWORK_BATTERIES.toArray(Block[]::new));
    public static final List<Block> ITEM_TRANSFER_BUSES = Arrays.stream(BusTier.values()).map(tier -> registerBus("item_transfer_bus_tier_" + tier.level(), ItemTransferKind.INSTANCE, tier)).toList();
    public static final List<Block> FLUID_TRANSFER_BUSES = Arrays.stream(BusTier.values()).map(tier -> registerBus("fluid_transfer_bus_tier_" + tier.level(), FluidTransferKind.INSTANCE, tier)).toList();
    public static final List<Block> ENERGY_CABLES = Arrays.stream(BusTier.values()).map(tier -> registerBus("energy_cable_tier_" + tier.level(), EnergyTransferKind.INSTANCE, tier)).toList();
    public static final BlockEntityType<TransferBusBlockEntity> TRANSFER_BUS_BLOCK_ENTITY = Registrar.blockEntity("transfer_bus", TransferBusBlockEntity::new, Stream.of(ITEM_TRANSFER_BUSES, FLUID_TRANSFER_BUSES, ENERGY_CABLES).flatMap(List::stream).toArray(Block[]::new));
    public static final MenuType<TransferBusMenu> TRANSFER_BUS_MENU = register(BuiltInRegistries.MENU, "transfer_bus", Menus.withData((syncId, inventory, buffer) -> new TransferBusMenu(syncId, buffer.readBlockPos())));
    public static final List<Block> TANKS = BusTier.OF_MACHINES.stream().map(tier -> registerBlock("fluid_tank_tier_" + tier.level(), id -> new TankBlock(ModProperties.block(id).strength(0.3f).sound(SoundType.GLASS).noOcclusion().isViewBlocking((state, level, pos/*? if >=26.3 {*//*, box*//*?}*/) -> false).isSuffocating((state, level, pos) -> false).isRedstoneConductor((state, level, pos) -> false), tier))).toList();
    public static final BlockEntityType<TankBlockEntity> TANK_BLOCK_ENTITY = Registrar.blockEntity("fluid_tank", TankBlockEntity::new, TANKS.toArray(Block[]::new));
    public static final List<Block> PUMPS = BusTier.OF_MACHINES.stream().map(tier -> registerBlock("fluid_pump_tier_" + tier.level(), id -> new PumpBlock(ModProperties.block(id).strength(0.3f).sound(SoundType.METAL).noOcclusion(), tier))).toList();
    public static final BlockEntityType<PumpBlockEntity> PUMP_BLOCK_ENTITY = Registrar.blockEntity("fluid_pump", PumpBlockEntity::new, PUMPS.toArray(Block[]::new));
    public static final MenuType<PumpMenu> PUMP_MENU = register(BuiltInRegistries.MENU, "fluid_pump", Menus.withData((syncId, inventory, buffer) -> new PumpMenu(syncId, inventory.player.level(), buffer.readBlockPos())));
    public static final Block VOID_GENERATOR = registerBlock("void_generator", id -> new VoidGeneratorBlock(ModProperties.block(id).strength(0.3f).sound(SoundType.METAL).noOcclusion().lightLevel(state -> state.getValue(VoidGeneratorBlock.LIT) ? 7 : 0)));
    public static final BlockEntityType<VoidGeneratorBlockEntity> VOID_GENERATOR_BLOCK_ENTITY = Registrar.blockEntity("void_generator", VoidGeneratorBlockEntity::new, VOID_GENERATOR);
    public static final MenuType<VoidGeneratorMenu> VOID_GENERATOR_MENU = register(BuiltInRegistries.MENU, "void_generator", Menus.plain(VoidGeneratorMenu::new));
    /** For testing. It makes things out of nothing, so it has no recipe and no drop, and survival players cannot break it. */
    public static final Block DEBUG_BLOCK = registerBlock("debug_block", id -> new DebugBlock(ModProperties.immovable(id).strength(-1, 3_600_000).sound(SoundType.METAL).noLootTable()));
    public static final BlockEntityType<DebugBlockEntity> DEBUG_BLOCK_ENTITY = Registrar.blockEntity("debug_block", DebugBlockEntity::new, DEBUG_BLOCK);
    public static final MenuType<DebugMenu> DEBUG_MENU = register(BuiltInRegistries.MENU, "debug_block", Menus.withData((syncId, inventory, buffer) -> new DebugMenu(syncId, inventory.player.level(), buffer.readBlockPos(), null)));
    public static final Block ENTITY_PORTAL_FRAME = registerBlock("entity_portal_frame", id -> new EntityPortalPartBlock(portalPart(id)));
    public static final Block ENTITY_PORTAL_CONTROLLER = registerBlock("entity_portal_controller", id -> new EntityPortalControllerBlock(portalPart(id).noOcclusion()));
    public static final BlockEntityType<EntityPortalControllerBlockEntity> ENTITY_PORTAL_CONTROLLER_BLOCK_ENTITY = Registrar.blockEntity("entity_portal_controller", EntityPortalControllerBlockEntity::new, ENTITY_PORTAL_CONTROLLER);
    public static final Block ENTITY_PORTAL_POWER_MODULE = registerBlock("entity_portal_power_module", id -> new EntityPortalPowerModuleBlock(portalPart(id).noOcclusion()));
    public static final BlockEntityType<EntityPortalPowerModuleBlockEntity> ENTITY_PORTAL_POWER_MODULE_BLOCK_ENTITY = Registrar.blockEntity("entity_portal_power_module", EntityPortalPowerModuleBlockEntity::new, ENTITY_PORTAL_POWER_MODULE);
    /** The surface of a portal. It has no item, because only a finished frame makes it. */
    public static final Block ENTITY_PORTAL = create(BuiltInRegistries.BLOCK, "entity_portal", id -> new EntityPortalBlock(ModProperties.immovable(id).strength(-1, 3_600_000).sound(SoundType.GLASS).noCollission().noOcclusion().noLootTable().randomTicks().lightLevel(state -> 11)));
    public static final MenuType<EntityPortalMenu> ENTITY_PORTAL_MENU = register(BuiltInRegistries.MENU, "entity_portal", Menus.plain((syncId, inventory) -> new EntityPortalMenu(syncId)));
    public static final Item WRENCH = create(BuiltInRegistries.ITEM, "wrench", id -> new WrenchItem(ModProperties.item(id).stacksTo(1)));
    public static final Item WIRELESS_ITEM_CONTROLLER = registerWireless("item", TransferType.ITEM);
    public static final Item WIRELESS_FLUID_CONTROLLER = registerWireless("fluid", TransferType.FLUID);
    public static final Item WIRELESS_ENERGY_CONTROLLER = registerWireless("energy", TransferType.ENERGY);
    public static final Item WIRELESS_UNIVERSAL_CONTROLLER = registerWireless("universal", UniversalControllerBlock.TYPES.toArray(TransferType[]::new));
    public static final Item FILTER_MESH = create(BuiltInRegistries.ITEM, "filter_mesh", id -> new FilterMeshItem(ModProperties.item(id)));
    public static final MenuType<FilterMenu> FILTER_MENU = register(BuiltInRegistries.MENU, "filter", Menus.withData((syncId, inventory, buffer) -> new FilterMenu(syncId, inventory, buffer.readEnum(InteractionHand.class))));
    /** Crafting components. Each core is made from the one before it, and marks the tier of what it goes into. */
    public static final List<Item> TRANSFER_CORES = Arrays.stream(BusTier.values()).map(tier -> registerItem("transfer_core_tier_" + tier.level())).toList();
    public static final Item ITEM_COUPLER = registerItem("item_coupler");
    public static final Item FLUID_COUPLER = registerItem("fluid_coupler");
    public static final Item ENERGY_COUPLER = registerItem("energy_coupler");
    public static final Item ENTITY_COUPLER = registerItem("entity_coupler");
    public static final Item NETWORK_CORE = registerItem("network_core");
    public static final RecipeSerializer<UpgradeRecipe> UPGRADE_RECIPE = register(BuiltInRegistries.RECIPE_SERIALIZER, "upgrade", UpgradeRecipe.serializer());

    /** Everything in the creative tab, in its order. */
    private static void list(Consumer<ItemLike> output) {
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
        output.accept(DEBUG_BLOCK);
    }

    /**
     * Forces class initialization so every registration above runs.
     */
    public static void register() {
        Transpo.LOGGER.debug("Registered Transpo content");
        ConfigFile.start(Mods.configFolder());
        TranspoCommands.registerCommands();
        ControllerNetworking.register();
        PacketTransport.register();
        BusNetworking.register();
        ConfigNetworking.register();
        DebugNetworking.register();
        BusSystem.register();
        PortalSystem.register();
        FilterMeshItem.register();
        BlockStorages.FLUIDS.register(TANK_BLOCK_ENTITY, (tank, side) -> tank.group());
        BlockStorages.FLUIDS.register(PUMP_BLOCK_ENTITY, PumpBlockEntity::storage);
        BlockStorages.ENERGY.register(PUMP_BLOCK_ENTITY, PumpBlockEntity::energy);
        BlockStorages.ENERGY.register(VOID_GENERATOR_BLOCK_ENTITY, VoidGeneratorBlockEntity::energy);
        BlockStorages.ENERGY.register(ENTITY_PORTAL_POWER_MODULE_BLOCK_ENTITY, (module, side) -> module.energy());
        BlockStorages.ENERGY.register(DEBUG_BLOCK_ENTITY, (block, side) -> block.power());
        BlockStorages.ITEMS.register(DEBUG_BLOCK_ENTITY, (block, side) -> block.items());
        BlockStorages.FLUIDS.register(DEBUG_BLOCK_ENTITY, (block, side) -> block.fluid());
        BlockStorages.ITEMS.register(VOID_GENERATOR_BLOCK_ENTITY, VoidGeneratorBlockEntity::items);
        for (Block bus : ITEM_TRANSFER_BUSES) BlockStorages.ITEMS.register(bus, (level, pos, side) -> Hatch.find(ItemTransferKind.INSTANCE, level, pos, side));
        for (Block bus : FLUID_TRANSFER_BUSES) BlockStorages.FLUIDS.register(bus, (level, pos, side) -> Hatch.find(FluidTransferKind.INSTANCE, level, pos, side));
        for (Block cable : ENERGY_CABLES) BlockStorages.ENERGY.register(cable, Hatch::energy);
        for (Block controller : List.of(ITEM_NETWORK_CONTROLLER_BLOCK, UNIVERSAL_CONTROLLER)) BlockStorages.ITEMS.register(controller, (level, pos, side) -> Hatch.find(ItemTransferKind.INSTANCE, level, pos, side));
        for (Block controller : List.of(FLUID_NETWORK_CONTROLLER_BLOCK, UNIVERSAL_CONTROLLER)) BlockStorages.FLUIDS.register(controller, (level, pos, side) -> Hatch.find(FluidTransferKind.INSTANCE, level, pos, side));
        for (Block controller : List.of(ENERGY_NETWORK_CONTROLLER_BLOCK, UNIVERSAL_CONTROLLER)) BlockStorages.ENERGY.register(controller, Hatch::energy);
    }

    /** Portals stand up to creepers, since a trip should not end in a hole. */
    private static BlockBehaviour.Properties portalPart(String id) {
        return ModProperties.immovable(id).strength(3, 1200).sound(SoundType.STONE);
    }

    private static Block registerBus(String path, TransferKind<?> kind, BusTier tier) {
        Block block = create(BuiltInRegistries.BLOCK, path, id -> new TransferBusBlock(ModProperties.immovable(id).strength(0.3f).sound(SoundType.METAL).noOcclusion(), kind, tier));
        create(BuiltInRegistries.ITEM, path, id -> new TransferBusItem(block, ModProperties.blockItem(id)));
        return block;
    }

    private static Item registerWireless(String name, TransferType... types) {
        return create(BuiltInRegistries.ITEM, "wireless_" + name + "_controller", id -> new WirelessControllerItem(ModProperties.item(id), List.of(types)));
    }

    private static Item registerItem(String path) {
        return create(BuiltInRegistries.ITEM, path, id -> new Item(ModProperties.item(id)));
    }

    private static Block registerBattery(String path, Function<String, Block> create) {
        Block block = create(BuiltInRegistries.BLOCK, path, create);
        create(BuiltInRegistries.ITEM, path, id -> new NetworkBatteryItem(block, ModProperties.blockItem(id)));
        return block;
    }

    private static Block registerBlock(String path, Function<String, Block> create) {
        Block block = create(BuiltInRegistries.BLOCK, path, create);
        create(BuiltInRegistries.ITEM, path, id -> new ModBlockItem(block, ModProperties.blockItem(id)));
        return block;
    }

    /** For blocks and items, which must know their ID when they are made. */
    private static <T, R extends T> R create(Registry<T> registry, String path, Function<String, R> create) {
        return register(registry, path, create.apply(path));
    }

    private static <T, R extends T> R register(Registry<T> registry, String path, R value) {
        return Registrar.register(registry, path, value);
    }
}
