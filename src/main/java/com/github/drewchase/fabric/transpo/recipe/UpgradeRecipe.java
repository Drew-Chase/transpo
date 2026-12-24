package com.github.drewchase.fabric.transpo.recipe;

import com.github.drewchase.fabric.transpo.compat.StackData;
import com.github.drewchase.fabric.transpo.registry.TranspoRegistries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.level.block.EntityBlock;
import org.jetbrains.annotations.NotNull;
//? if >=1.20.5 {
/*import com.mojang.serialization.MapCodec;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.crafting.ShapedRecipePattern;

import java.util.Optional;
*///?} elif >=1.20.2 {
/*import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.FriendlyByteBuf;
*///?} else {
import com.google.gson.JsonObject;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
//?}
//? if >=1.20.3 && <1.20.5 {
/*import net.minecraft.world.item.crafting.ShapedRecipePattern;
import java.util.Optional;
*///?}
//? if >=1.21 {
/*import net.minecraft.world.item.crafting.CraftingInput;
*///?} else
import net.minecraft.world.inventory.CraftingContainer;

/**
 * A shaped recipe that turns a storage block into its next tier and keeps what it holds. The storage block is the one
 * ingredient with a block entity, and all its data moves to the result.
 */
public class UpgradeRecipe extends ShapedRecipe {
    private UpgradeRecipe(ShapedRecipe recipe) {
        //? if >=1.21.2 {
        /*super(recipe.group(), recipe.category(), new ShapedRecipePattern(recipe.getWidth(), recipe.getHeight(), recipe.getIngredients(), Optional.empty()), recipe.assemble(CraftingInput.EMPTY, RegistryAccess.EMPTY), recipe.showNotification());
        *///?} elif >=1.20.5 {
        /*super(recipe.getGroup(), recipe.category(), new ShapedRecipePattern(recipe.getWidth(), recipe.getHeight(), recipe.getIngredients(), Optional.empty()), recipe.getResultItem(RegistryAccess.EMPTY), recipe.showNotification());
        *///?} elif >=1.20.3 {
        /*super(recipe.getGroup(), recipe.category(), new ShapedRecipePattern(recipe.getWidth(), recipe.getHeight(), recipe.getIngredients(), Optional.empty()), recipe.getResultItem(RegistryAccess.EMPTY), recipe.showNotification());
        *///?} elif >=1.20.2 {
        /*super(recipe.getGroup(), recipe.category(), recipe.getWidth(), recipe.getHeight(), recipe.getIngredients(), recipe.getResultItem(RegistryAccess.EMPTY), recipe.showNotification());
        *///?} elif >=1.19.4 {
        super(recipe.getId(), recipe.getGroup(), recipe.category(), recipe.getWidth(), recipe.getHeight(), recipe.getIngredients(), recipe.getResultItem(RegistryAccess.EMPTY), recipe.showNotification());
        //?} elif >=1.19.3 {
        /*super(recipe.getId(), recipe.getGroup(), recipe.category(), recipe.getWidth(), recipe.getHeight(), recipe.getIngredients(), recipe.getResultItem());
        *///?} else
        /*super(recipe.getId(), recipe.getGroup(), recipe.getWidth(), recipe.getHeight(), recipe.getIngredients(), recipe.getResultItem());*/
    }

    @Override
    //? if >=1.21 {
    /*public @NotNull ItemStack assemble(CraftingInput container, HolderLookup.Provider registries) {
    *///?} elif >=1.20.5 {
    /*public @NotNull ItemStack assemble(CraftingContainer container, HolderLookup.Provider registries) {
    *///?} elif >=1.19.4 {
    public @NotNull ItemStack assemble(CraftingContainer container, RegistryAccess registries) {
    //?} else
    /*public @NotNull ItemStack assemble(CraftingContainer container) {*/
        ItemStack result = super.assemble(container/*? if >=1.19.4 {*/, registries/*?}*/);
        for (int slot = 0; slot < container./*? if >=1.21 {*//*size*//*?} else {*/getContainerSize/*?}*/(); slot++) {
            ItemStack stack = container.getItem(slot);
            if (!(stack.getItem() instanceof BlockItem item) || !(item.getBlock() instanceof EntityBlock)) continue;
            StackData.copy(stack, result);
            break;
        }
        return result;
    }

    @Override
    public @NotNull RecipeSerializer</*? if >=1.21.2 {*//*UpgradeRecipe*//*?} else {*/?/*?}*/> getSerializer() {
        return TranspoRegistries.UPGRADE_RECIPE;
    }

    /** Reads and writes exactly like {@code minecraft:crafting_shaped}. */
    //? if >=1.19 {
    public static final class Serializer implements RecipeSerializer<UpgradeRecipe> {
    //?} else {
    /*public static final class Serializer extends net.minecraft.world.item.crafting.SimpleRecipeSerializer<UpgradeRecipe> {
        /^* Forge wants more from a serializer than Minecraft does, which this class of Minecraft already has. ^/
        public Serializer() {
            super(id -> null);
        }

    *///?}
        //? if >=1.20.5 {
        /*private static final MapCodec<UpgradeRecipe> CODEC = SHAPED_RECIPE.codec().xmap(UpgradeRecipe::new, recipe -> recipe);
        private static final StreamCodec<RegistryFriendlyByteBuf, UpgradeRecipe> STREAM_CODEC = SHAPED_RECIPE.streamCodec().map(UpgradeRecipe::new, recipe -> recipe);

        @Override
        public @NotNull MapCodec<UpgradeRecipe> codec() {
            return CODEC;
        }

        @Override
        public @NotNull StreamCodec<RegistryFriendlyByteBuf, UpgradeRecipe> streamCodec() {
            return STREAM_CODEC;
        }
        *///?} elif >=1.20.2 {
        /*private static final Codec<UpgradeRecipe> CODEC = codec(SHAPED_RECIPE.codec());

        /^* Minecraft only finds the fields of a recipe next to its type if the codec still says that it is a map. ^/
        private static Codec<UpgradeRecipe> codec(Codec<ShapedRecipe> shaped) {
            if (shaped instanceof MapCodec.MapCodecCodec<ShapedRecipe> map) return map.codec().<UpgradeRecipe>xmap(UpgradeRecipe::new, recipe -> recipe).codec();
            return shaped.xmap(UpgradeRecipe::new, recipe -> recipe);
        }

        @Override
        public @NotNull Codec<UpgradeRecipe> codec() {
            return CODEC;
        }

        @Override
        public @NotNull UpgradeRecipe fromNetwork(FriendlyByteBuf buffer) {
            return new UpgradeRecipe(SHAPED_RECIPE.fromNetwork(buffer));
        }

        @Override
        public void toNetwork(FriendlyByteBuf buffer, UpgradeRecipe recipe) {
            SHAPED_RECIPE.toNetwork(buffer, recipe);
        }
        *///?} else {
        @Override
        public @NotNull UpgradeRecipe fromJson(ResourceLocation id, JsonObject json) {
            return new UpgradeRecipe(SHAPED_RECIPE.fromJson(id, json));
        }

        @Override
        public @NotNull UpgradeRecipe fromNetwork(ResourceLocation id, FriendlyByteBuf buffer) {
            return new UpgradeRecipe(SHAPED_RECIPE.fromNetwork(id, buffer));
        }

        @Override
        public void toNetwork(FriendlyByteBuf buffer, UpgradeRecipe recipe) {
            SHAPED_RECIPE.toNetwork(buffer, recipe);
        }
        //?}
    }
}
