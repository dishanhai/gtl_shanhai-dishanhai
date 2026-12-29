package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.common.recipe.EnhancedPlantInputs;
import com.dishanhai.gt_shanhai.common.recipe.ForgeRecipeBinaryLoader;
import com.dishanhai.gt_shanhai.common.recipe.PiggyPackageOutput;
import com.dishanhai.gt_shanhai.common.recipe.RecipeBinaryProfile;
import com.google.gson.JsonObject;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.GTRecipeSerializer;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = GTRecipeSerializer.class, remap = false)
public abstract class RecipeBinaryDeserializeProfileMixin {
    @WrapMethod(method = {
            "fromJson(Lnet/minecraft/resources/ResourceLocation;Lcom/google/gson/JsonObject;)Lcom/gregtechceu/gtceu/api/recipe/GTRecipe;",
            "m_6729_(Lnet/minecraft/resources/ResourceLocation;Lcom/google/gson/JsonObject;)Lcom/gregtechceu/gtceu/api/recipe/GTRecipe;"
    }, remap = false, require = 0)
    private GTRecipe gtsh$measure(ResourceLocation id, JsonObject json, Operation<GTRecipe> original) {
        json = EnhancedPlantInputs.adapt(id, json);
        json = PiggyPackageOutput.adapt(id, json);
        if (!ForgeRecipeBinaryLoader.PROFILE) return original.call(id, json);
        long started = System.nanoTime();
        try {
            return original.call(id, json);
        } finally {
            RecipeBinaryProfile.DESERIALIZE.finish(started);
        }
    }
}
