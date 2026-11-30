package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.common.recipe.ForgeRecipeBinaryLoader;
import com.dishanhai.gt_shanhai.common.recipe.RecipeBinaryProfile;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.lookup.GTRecipeLookup;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = GTRecipeLookup.class, remap = false)
public abstract class RecipeBinaryIndexProfileMixin {
    @WrapMethod(method = "addRecipe", remap = false)
    private boolean gtsh$add(GTRecipe recipe, Operation<Boolean> original) {
        if (!ForgeRecipeBinaryLoader.PROFILE) return original.call(recipe);
        long started = System.nanoTime();
        try {
            return original.call(recipe);
        } finally {
            RecipeBinaryProfile.INDEX.finish(started);
        }
    }

    @WrapMethod(method = "removeAllRecipes", remap = false)
    private void gtsh$clear(Operation<Void> original) {
        if (!ForgeRecipeBinaryLoader.PROFILE) {
            original.call();
            return;
        }
        long started = System.nanoTime();
        try {
            original.call();
        } finally {
            RecipeBinaryProfile.INDEX.finish(started);
        }
    }
}
