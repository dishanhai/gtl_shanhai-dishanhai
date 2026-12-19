package com.dishanhai.gt_shanhai.common.recipe;

import com.dishanhai.gt_shanhai.api.recipe.DShanhaiRecipeTypes;
import com.dishanhai.gt_shanhai.common.machine.asteria.AsteriaMachine;
import com.gregtechceu.gtceu.api.capability.recipe.IRecipeCapabilityHolder;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.GTRecipeType;
import net.minecraft.world.item.crafting.RecipeManager;
import org.gtlcore.gtlcore.api.recipe.RecipeRunnerHelper;
import org.gtlcore.gtlcore.common.data.GTLRecipeTypes;
import org.jetbrains.annotations.Nullable;

import java.util.Comparator;
import java.util.function.Function;
import java.util.stream.Stream;

/** The collection category owns only explicit additions. The second source is read on demand. */
public final class AsteriaCollectionRecipes {
    private AsteriaCollectionRecipes() {}

    // GTL 1.2.3.3-fix5 bypasses RecipeLogic.searchRecipe. It tries custom runners only after
    // the active type's indexed candidates fail its input, output, tick and condition predicate.
    public static final GTRecipeType.ICustomRecipeLogic FALLBACK = AsteriaCollectionRecipes::findNative;

    private static @Nullable GTRecipe findNative(IRecipeCapabilityHolder holder) {
        if (!(holder instanceof AsteriaMachine machine) || machine.isRemote() || !holder.hasProxies()
                || machine.getRecipeType() != DShanhaiRecipeTypes.ASTERIA_COLLECTION) return null;
        var type = GTLRecipeTypes.MINER_MODULE_RECIPES;
        var matches = type.getLookup().getRecipeIterator(holder, recipe ->
                recipe.recipeType == type && RecipeRunnerHelper.matchRecipe(holder, recipe)
                        && recipe.matchTickRecipe(holder).isSuccess()
                        && recipe.checkConditions(machine.getRecipeLogic()).isSuccess());
        while (matches.hasNext()) {
            var recipe = matches.next();
            if (recipe != null && recipe.recipeType == type) return recipe;
        }
        for (var logic : type.getCustomRecipeLogicRunners()) {
            var recipe = logic.createCustomRecipe(holder);
            if (recipe != null && recipe.recipeType == type) return recipe;
        }
        return null;
    }

    public static boolean accepts(GTRecipeType active, GTRecipeType candidate) {
        return active == candidate || active == DShanhaiRecipeTypes.ASTERIA_COLLECTION
                && candidate == GTLRecipeTypes.MINER_MODULE_RECIPES;
    }

    public static boolean empty(RecipeManager manager) {
        return empty(manager, DShanhaiRecipeTypes.ASTERIA_COLLECTION)
                && empty(manager, GTLRecipeTypes.MINER_MODULE_RECIPES);
    }

    private static boolean empty(RecipeManager manager, GTRecipeType type) {
        return type.getLookup().getLookup().isEmptyBranch()
                && type.getCustomRecipeLogicRunners().stream().noneMatch(logic -> logic != FALLBACK)
                && manager.getAllRecipesFor(type).isEmpty();
    }

    public static Stream<GTRecipe> catalog(RecipeManager manager, GTRecipeType active, int limit) {
        var types = active == DShanhaiRecipeTypes.ASTERIA_COLLECTION
                ? Stream.of(active, GTLRecipeTypes.MINER_MODULE_RECIPES) : Stream.of(active);
        return ordered(types, type -> manager.getAllRecipesFor(type).stream(), limit);
    }

    static Stream<GTRecipe> ordered(Stream<GTRecipeType> types, Function<GTRecipeType, Stream<GTRecipe>> read, int limit) {
        return types.flatMap(type -> read.apply(type).sorted(Comparator.comparing(recipe -> recipe.id))).limit(limit);
    }
}
