package com.sgr792.gwo.entity.target;

import com.mojang.serialization.MapCodec;
import com.sgr792.gwo.GwoMod;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapelessRecipe;

/** Preserve the normal shapeless recipe book entry and transfer only the validated target settings. */
final class StrawTargetCartRecipe extends ShapelessRecipe {
    private StrawTargetCartRecipe(ShapelessRecipe base) {
        super(base.getGroup(), base.category(), base.getResultItem(RegistryAccess.EMPTY), base.getIngredients());
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        ItemStack result = super.assemble(input, registries);
        for (ItemStack ingredient : input.items()) {
            if (ingredient.is(GwoMod.TRAINING_DUMMY.get())) {
                DummySettings settings = DummySettings.read(ingredient);
                if (!settings.equals(DummySettings.DEFAULT)) settings.write(result);
                break;
            }
        }
        return result;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return TargetRegistration.STRAW_CART_RECIPE.get();
    }

    static final class Serializer implements RecipeSerializer<StrawTargetCartRecipe> {
        private final MapCodec<StrawTargetCartRecipe> codec =
                SHAPELESS_RECIPE.codec().xmap(StrawTargetCartRecipe::new, recipe -> recipe);
        private final StreamCodec<RegistryFriendlyByteBuf, StrawTargetCartRecipe> stream =
                SHAPELESS_RECIPE.streamCodec().map(StrawTargetCartRecipe::new, recipe -> recipe);

        @Override public MapCodec<StrawTargetCartRecipe> codec() { return codec; }
        @Override public StreamCodec<RegistryFriendlyByteBuf, StrawTargetCartRecipe> streamCodec() { return stream; }
    }
}
