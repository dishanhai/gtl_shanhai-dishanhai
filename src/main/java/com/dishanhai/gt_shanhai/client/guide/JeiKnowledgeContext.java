package com.dishanhai.gt_shanhai.client.guide;

import com.dishanhai.gt_shanhai.client.ShanhaiJEIPlugin;
import com.dishanhai.gt_shanhai.client.personnel.PersonnelTraining;
import com.dishanhai.uge.ContextKey;
import com.dishanhai.uge.GuideId;
import com.gregtechceu.gtceu.integration.jei.recipe.GTRecipeWrapper;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.gui.recipes.RecipesGui;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.LinkedHashSet;
import java.util.Set;

/** Loaded from JEI's own plugin lifecycle, so the Forge knowledge client has no hard JEI dependency. */
public final class JeiKnowledgeContext {
    private JeiKnowledgeContext() {}

    public static boolean hasEngineeringRecipe(Screen screen, int x, int y) {
        if (!(screen instanceof RecipesGui recipes)) return false;
        var layout = recipes.getRecipeLayoutUnderMouse(x, y).orElse(null);
        if (layout == null || !(layout.getRecipeLayout().getRecipe() instanceof GTRecipeWrapper wrapper)) return false;
        return com.dishanhai.gt_shanhai.common.engineering.EngineeringCatalog.recipeArchive(wrapper.recipe.recipeType.registryName)
                != null;
    }

    public static void register() {
        GuideContextApi.registerContextResolver(GuideContextApi.Source.HOVERED, JeiKnowledgeContext::resolve);
        KnowledgeAccess.setRecipeSearchFocus(() -> {
            var runtime = ShanhaiJEIPlugin.getRuntime();
            return runtime != null && runtime.getIngredientListOverlay().hasKeyboardFocus();
        });
        PersonnelTraining.setRecipeOpener(JeiKnowledgeContext::openPersonnelRecipe);
        PersonnelTraining.setRecipeReadiness(() -> ShanhaiJEIPlugin.getRuntime() != null);
    }

    private static boolean openPersonnelRecipe() {
        var runtime = ShanhaiJEIPlugin.getRuntime();
        var target = PersonnelTraining.targetItem();
        if (runtime == null || target.isEmpty()) return false;
        var focuses = runtime.getJeiHelpers().getFocusFactory();
        runtime.getRecipesGui().show(focuses.createFocus(RecipeIngredientRole.OUTPUT, VanillaTypes.ITEM_STACK, target.copy()));
        return true;
    }

    private static GuideContextApi.Target resolve(Screen screen, int mouseX, int mouseY) {
        var runtime = ShanhaiJEIPlugin.getRuntime();
        if (runtime == null || screen == null) return null;
        var list = runtime.getIngredientListOverlay();
        var overlay = list.isListDisplayed() ? list.getIngredientUnderMouse().orElse(null) : null;
        if (overlay == null) overlay = runtime.getBookmarkOverlay().getIngredientUnderMouse().orElse(null);
        if (overlay != null) return ingredient(overlay, overlay.getType());
        if (!(screen instanceof RecipesGui recipeScreen)) return null;

        var hovered = recipeScreen.getIngredientUnderMouse(mouseX, mouseY).findFirst().orElse(null);
        var layout = recipeScreen.getRecipeLayoutUnderMouse(mouseX, mouseY).orElse(null);
        if (layout == null && hovered == null) return null;
        var recipe = layout == null ? null : layout.getRecipeLayout().getRecipe();
        var subject = hovered == null ? null : ingredient(hovered.getTypedIngredient(), recipeScreen);
        ResourceLocation id = switch (recipe) {
            case GTRecipeWrapper wrapper -> wrapper.recipe.id;
            case Recipe<?> vanilla -> vanilla.getId();
            case null, default -> null;
        };
        if (id == null) return subject;
        var keys = new LinkedHashSet<ContextKey>();
        if (subject != null) keys.addAll(subject.getKeys());
        RecipeViewerKnowledgeContext.addRecipeKey(keys, id);
        if (recipe instanceof GTRecipeWrapper wrapper) RecipeViewerKnowledgeContext.addRecipeType(keys, wrapper.recipe.recipeType.registryName);
        return new GuideContextApi.Target(subject == null ? Component.literal(id.toString()) : subject.getName(),
                keys, subject == null ? keys : subject.getIdentity(), GuideContextApi.Type.RECIPE_VIEW);
    }

    private static GuideContextApi.Target ingredient(ITypedIngredient<?> ingredient, Object token) {
        var item = ingredient.getItemStack().orElse(null);
        if (item != null) return KnowledgeAccess.item(item, token);
        if (ingredient.getIngredient() instanceof FluidStack fluid && !fluid.isEmpty()) {
            var id = ForgeRegistries.FLUIDS.getKey(fluid.getFluid());
            if (id != null) return new GuideContextApi.Target(fluid.getDisplayName(),
                    Set.of(new ContextKey("fluid", GuideId.parse(id.toString()))), id, GuideContextApi.Type.RECIPE_VIEW);
        }
        return new GuideContextApi.Target(Component.empty(), Set.of(), token);
    }
}
