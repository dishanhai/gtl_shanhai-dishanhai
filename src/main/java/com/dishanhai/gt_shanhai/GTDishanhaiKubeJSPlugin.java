package com.dishanhai.gt_shanhai;

import dev.latvian.mods.kubejs.KubeJSPlugin;
import dev.latvian.mods.kubejs.recipe.RecipesEventJS;
import dev.latvian.mods.kubejs.script.BindingsEvent;
import dev.latvian.mods.kubejs.script.ScriptType;
import dev.latvian.mods.kubejs.util.ClassFilter;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeManager;

import java.util.Map;

import com.dishanhai.gt_shanhai.api.*;
import com.dishanhai.gt_shanhai.api.pack.DShanhaiPackRegistry;
import com.dishanhai.gt_shanhai.api.recipe.DShanhaiRecipeRegistry;

public class GTDishanhaiKubeJSPlugin extends KubeJSPlugin {

    @Override
    public void registerClasses(ScriptType type, ClassFilter filter) {
        filter.allow("com.dishanhai.gt_shanhai.api.DShanhaiRecipeKJSAPI");
        filter.allow("com.dishanhai.gt_shanhai.common.recipe.editor.ShanhaiRecipeQuery");
        filter.allow("com.dishanhai.gt_shanhai.common.recipe.RecipeRebuildService");
        filter.allow("com.dishanhai.gt_shanhai.api.TooltipEffectAPI");
        filter.allow("com.dishanhai.gt_shanhai.api.TooltipEffectRegistry");
        filter.allow("com.dishanhai.gt_shanhai.api.TooltipEffectLine");
        filter.allow("com.dishanhai.gt_shanhai.api.DShanhaiAttributionAPI");
    }

    @Override
    public void registerBindings(BindingsEvent event) {
        if (event.getType() == ScriptType.STARTUP) event.add("GTSHNativeBaseCoins", true);
        if (event.getType() == ScriptType.CLIENT) {
            event.add("GuideDocuments", com.dishanhai.gt_shanhai.client.guide.GuideKubeJS.class);
        }
        event.add("DShanhaiJS", DShanhaiJS.class);
        event.add("DShanhaiTextUtil", DShanhaiTextUtil.class);
        event.add("ShanhaiText", ShanhaiTextAPI.class);
        event.add("ShanhaiStyleRegistry", DShanhaiStyleRegistry.class);
        event.add("TooltipEffectAPI", TooltipEffectAPI.class);
        event.add("DShanhaiItemTooltipAPI", DShanhaiItemTooltipAPI.class);
        event.add("DShanhaiFluidTooltipAPI", DShanhaiFluidTooltipAPI.class);
        event.add("DShanhaiAttributionAPI", DShanhaiAttributionAPI.class);
        event.add("DShanhaiNBTAPI", DShanhaiNBTAPI.class);
        event.add("NBTBuilder", NBTBuilder.class);
        event.add("DShanhaiRecipeRegistry", DShanhaiRecipeRegistry.class);
        event.add("DShanhaiPackRegistry", DShanhaiPackRegistry.class);
        event.add("DShanhaiRecipeEngine", DShanhaiRecipeEngine.class);
        event.add("DShanhaiRecipeCache", com.dishanhai.gt_shanhai.common.recipe.DShanhaiRecipeCache.class);
        event.add("ShanhaiRecipes", DShanhaiRecipeKJSAPI.class);
        event.add("RecipeModAPI", DShanhaiRecipeModifierAPI.class);
        event.add("ShanhaiRecipeQuery",
                com.dishanhai.gt_shanhai.common.recipe.editor.ShanhaiRecipeQuery.class);
        event.add("ShanhaiRecipeEditorOps",
                com.dishanhai.gt_shanhai.common.recipe.editor.ShanhaiRecipeEditorOps.class);
        event.add("ShanhaiRecipeRebuild",
                com.dishanhai.gt_shanhai.common.recipe.RecipeRebuildService.class);
    }

    @Override
    public void injectRuntimeRecipes(RecipesEventJS event, RecipeManager manager,
                                     Map<ResourceLocation, Recipe<?>> recipes) {
        com.dishanhai.gt_shanhai.common.recipe.CoinForgeLoadGate.stripNameMap(recipes);
        com.dishanhai.gt_shanhai.common.recipe.PrimordialReverseEntropyRecipes.addToNameMap(recipes);
    }
}
