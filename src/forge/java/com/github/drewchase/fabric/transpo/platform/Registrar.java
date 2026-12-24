package com.github.drewchase.fabric.transpo.platform;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.item.ItemStack;
import net.minecraft.network.chat.Component;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import com.github.drewchase.fabric.transpo.Transpo;
import com.github.drewchase.fabric.transpo.client.TranspoClient;
import com.github.drewchase.fabric.transpo.registry.TranspoRegistries;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.eventbus.api.IEventBus;
//? if >=1.19 {
import net.minecraftforge.registries.RegisterEvent;
//?} else {
/*import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.registries.IForgeRegistryEntry;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.RecipeSerializer;
*///?}
//? if <1.19.3
/*import net.minecraft.core.NonNullList;*/

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Puts our content into the registries of the game. Forge opens all of them before it asks for the content of the first
 * one, so everything is created then, and each registry gets its part when it is asked for.
 */
public final class Registrar {
    private static final Map<ResourceKey<?>, Map<ResourceLocation, Object>> WAITING = new HashMap<>();
    //? if forge && >=1.19.3 && <1.20
    /*private static final Map<String, Consumer<CreativeModeTab.Builder>> TABS = new LinkedHashMap<>();*/
    private static boolean started;

    private Registrar() {
    }

    public static <T, R extends T> R register(Registry<T> registry, String path, R value) {
        WAITING.computeIfAbsent(registry.key(), key -> new LinkedHashMap<>()).put(Transpo.id(path), value);
        return value;
    }

    public static <T extends BlockEntity> BlockEntityType<T> blockEntity(String path, BiFunction<BlockPos, BlockState, T> create, Block... blocks) {
        //? if >=1.21.2 {
        /*return register(BuiltInRegistries.BLOCK_ENTITY_TYPE, path, new BlockEntityType<>(create::apply, java.util.Set.of(blocks)));
        *///?} else
        return register(BuiltInRegistries.BLOCK_ENTITY_TYPE, path, BlockEntityType.Builder.of(create::apply, blocks).build(null));
    }

    /** A creative tab, called itemGroup.transpo.path in the language files. Null on 1.19.3 and 1.19.4, where Forge creates it later. */
    public static CreativeModeTab tab(String path, Supplier<ItemStack> icon, Consumer<Consumer<ItemLike>> items) {
        //? if >=1.20 {
        return register(BuiltInRegistries.CREATIVE_MODE_TAB, path, CreativeModeTab.builder().icon(icon).title(Component.translatable("itemGroup.transpo." + path))
                .displayItems((parameters, output) -> items.accept(output::accept)).build());
        //?} elif >=1.19.3 {
        /*TABS.put(path, tab -> tab.icon(icon).title(Component.translatable("itemGroup.transpo." + path))
                .displayItems((/^? if >=1.19.4 {^/parameters, output/^?} else {^//^flags, output, operator^//^?}^/) -> items.accept(output::accept)));
        return null;
        *///?} else {
        /*return new CreativeModeTab("transpo." + path) {
            @Override
            public ItemStack makeIcon() {
                return icon.get();
            }

            @Override
            public void fillItemList(NonNullList<ItemStack> list) {
                items.accept(item -> list.add(new ItemStack(item)));
            }
        };
        *///?}
    }

    static void listen(IEventBus bus) {
        //? if >=1.19 {
        bus.addListener((RegisterEvent event) -> fill(event));
        //?} else {
        /*fill(bus, Block.class, BuiltInRegistries.BLOCK);
        fill(bus, Item.class, BuiltInRegistries.ITEM);
        fill(bus, BlockEntityType.class, BuiltInRegistries.BLOCK_ENTITY_TYPE);
        fill(bus, MenuType.class, BuiltInRegistries.MENU);
        fill(bus, RecipeSerializer.class, BuiltInRegistries.RECIPE_SERIALIZER);
        *///?}
        //? if forge && >=1.19.3 && <1.20
        /*bus.addListener((net.minecraftforge.event.CreativeModeTabEvent.Register event) -> TABS.forEach((path, tab) -> event.registerCreativeModeTab(Transpo.id(path), tab)));*/
    }

    private static void create() {
        if (started) return;
        started = true;
        TranspoRegistries.register();
        if (FMLEnvironment./*? if neoforge && >=1.21.9 {*//*getDist()*//*?} else {*/dist/*?}*/ == Dist.CLIENT) TranspoClient.start();
    }

    //? if >=1.19 {
    private static void fill(RegisterEvent event) {
        create();
        Map<ResourceLocation, Object> content = WAITING.remove(event.getRegistryKey());
        if (content != null) content.forEach((id, value) -> add(event, id, value));
    }

    @SuppressWarnings("unchecked")
    private static <T> void add(RegisterEvent event, ResourceLocation id, Object value) {
        event.register((ResourceKey<? extends Registry<T>>) event.getRegistryKey(), id, () -> (T) value);
    }
    //?} else {
    /*@SuppressWarnings({"unchecked", "rawtypes"})
    private static void fill(IEventBus bus, Class type, Registry<?> registry) {
        bus.addGenericListener(type, (RegistryEvent.Register event) -> {
            create();
            Map<ResourceLocation, Object> content = WAITING.remove(registry.key());
            if (content != null) content.forEach((id, value) -> event.getRegistry().register((IForgeRegistryEntry) ((IForgeRegistryEntry) value).setRegistryName(id)));
        });
    }
    *///?}
}
