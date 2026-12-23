package com.github.drewchase.fabric.transpo.recipe;

import com.github.drewchase.fabric.transpo.registry.TranspoRegistries;
import com.google.gson.JsonObject;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.level.block.EntityBlock;
import org.jetbrains.annotations.NotNull;

/**
 * A shaped recipe that turns a storage block into its next tier and keeps what it holds. The storage block is the one
 * ingredient with a block entity, and its whole tag moves to the result.
 */
public class UpgradeRecipe extends ShapedRecipe {
    private UpgradeRecipe(ShapedRecipe recipe) {
        super(recipe.getId(), recipe.getGroup(), recipe.category(), recipe.getWidth(), recipe.getHeight(), recipe.getIngredients(), recipe.getResultItem(RegistryAccess.EMPTY), recipe.showNotification());
    }

    @Override
    public @NotNull ItemStack assemble(CraftingContainer container, RegistryAccess registries) {
        ItemStack result = super.assemble(container, registries);
        for (int slot = 0; slot < container.getContainerSize(); slot++) {
            ItemStack stack = container.getItem(slot);
            if (!(stack.getItem() instanceof BlockItem item) || !(item.getBlock() instanceof EntityBlock)) continue;
            if (stack.getTag() != null) result.setTag(stack.getTag().copy());
            break;
        }
        return result;
    }

    @Override
    public @NotNull RecipeSerializer<?> getSerializer() {
        return TranspoRegistries.UPGRADE_RECIPE;
    }

    /** Reads and writes exactly like {@code minecraft:crafting_shaped}. */
    public static final class Serializer implements RecipeSerializer<UpgradeRecipe> {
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
    }
}
