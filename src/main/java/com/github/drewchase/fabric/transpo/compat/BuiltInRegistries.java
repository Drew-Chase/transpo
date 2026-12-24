package com.github.drewchase.fabric.transpo.compat;
//? if <1.19.3 {

/*import net.minecraft.core.Registry;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.material.Fluid;

/^* The registries by the names they have since 1.19.3. *^/
public final class BuiltInRegistries {
    public static final Registry<Block> BLOCK = Registry.BLOCK;
    public static final Registry<Item> ITEM = Registry.ITEM;
    public static final Registry<Fluid> FLUID = Registry.FLUID;
    public static final Registry<EntityType<?>> ENTITY_TYPE = Registry.ENTITY_TYPE;
    public static final Registry<BlockEntityType<?>> BLOCK_ENTITY_TYPE = Registry.BLOCK_ENTITY_TYPE;
    public static final Registry<MenuType<?>> MENU = Registry.MENU;
    public static final Registry<RecipeSerializer<?>> RECIPE_SERIALIZER = Registry.RECIPE_SERIALIZER;

    private BuiltInRegistries() {
    }
}
*///?}
