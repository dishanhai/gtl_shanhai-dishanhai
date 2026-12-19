package com.dishanhai.gt_shanhai.integration.jei;

import com.dishanhai.gt_shanhai.api.recipe.DShanhaiRecipeTypes;
import com.dishanhai.gt_shanhai.client.gui.recipe.EngineeringRecipeCard;
import com.dishanhai.gt_shanhai.client.gui.recipe.EngineeringRecipeTheme;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.GTRecipeType;
import com.gregtechceu.gtceu.integration.jei.recipe.GTRecipeWrapper;
import com.lowdragmc.lowdraglib.gui.widget.WidgetGroup;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.library.focus.FocusGroup;
import mezz.jei.library.recipes.RecipeManagerInternal;
import net.minecraft.resources.ResourceLocation;

import java.util.HashSet;
import java.util.function.Function;
import java.util.stream.Stream;

/** A view of JEI's existing index. Only a visible layout owns a second, independently styled widget tree. */
public final class AsteriaJeiView {
    static final ResourceLocation SOURCE = new ResourceLocation("gtceu", "miner_module");
    static final ResourceLocation TARGET = new ResourceLocation("gtceu", "asteria_collection");

    private AsteriaJeiView() {}

    public static boolean affected(String changedType, ResourceLocation page) {
        return TARGET.equals(page) && (SOURCE.toString().equals(changedType) || TARGET.toString().equals(changedType));
    }

    static final class Card extends GTRecipeWrapper {
        Card(GTRecipe original) {
            super(original);
            EngineeringRecipeCard.apply(original, (WidgetGroup) getWidget(), null,
                    EngineeringRecipeTheme.forType(DShanhaiRecipeTypes.ASTERIA_COLLECTION), false);
        }
    }

    public static GTRecipeType displayType(GTRecipeWrapper wrapper) {
        return wrapper instanceof Card ? DShanhaiRecipeTypes.ASTERIA_COLLECTION : wrapper.recipe.recipeType;
    }

    public static Object layout(RecipeType<?> type, Object value) {
        if (value instanceof GTRecipeWrapper wrapper && !(value instanceof Card)
                && TARGET.equals(type.getUid()) && SOURCE.equals(wrapper.recipe.recipeType.registryName)) {
            return new Card(wrapper.recipe);
        }
        return value;
    }

    /** Include the page for matching ingredients, without claiming GTL's other machines as catalysts. */
    public static Stream<RecipeType<?>> categories(RecipeManagerInternal manager, IFocusGroup focuses,
                                                    Stream<RecipeType<?>> matches) {
        return matches.<RecipeType<?>>mapMulti((type, result) -> {
            result.accept(type);
            if (SOURCE.equals(type.getUid()) && focuses.getAllFocuses().stream()
                    .noneMatch(focus -> manager.isRecipeCatalyst(type, focus))) {
                manager.getRecipeType(TARGET, GTRecipeWrapper.class).ifPresent(result);
            }
        }).distinct();
    }

    public static <T> Stream<T> visible(RecipeManagerInternal manager, RecipeType<T> type, IFocusGroup focuses,
                                        Stream<T> own) {
        if (!TARGET.equals(type.getUid()) || !GTRecipeWrapper.class.equals(type.getRecipeClass())) return own;
        var source = manager.getRecipeType(SOURCE, GTRecipeWrapper.class).orElse(null);
        if (source == null) return own;
        var query = focuses.getAllFocuses().stream().anyMatch(focus -> manager.isRecipeCatalyst(type, focus))
                ? FocusGroup.EMPTY : focuses;
        if (query.getAllFocuses().stream().anyMatch(focus -> manager.isRecipeCatalyst(source, focus))) return own;
        var inherited = manager.getRecipesStream(source, query, false).<T>map(type.getRecipeClass()::cast);
        return combine(own, inherited, value -> ((GTRecipeWrapper) value).recipe.id);
    }

    // JEI already deduplicates the source. Keep IDs only for the usually empty custom subset.
    static <T> Stream<T> combine(Stream<T> own, Stream<T> inherited, Function<T, ResourceLocation> id) {
        var local = new HashSet<ResourceLocation>();
        return Stream.concat(own.filter(value -> local.add(id.apply(value))),
                inherited.filter(value -> local.isEmpty() || !local.contains(id.apply(value)))).sequential();
    }
}
