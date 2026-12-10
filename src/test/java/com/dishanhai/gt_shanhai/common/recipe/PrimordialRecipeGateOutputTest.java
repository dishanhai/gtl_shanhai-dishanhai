package com.dishanhai.gt_shanhai.common.recipe;

import com.gregtechceu.gtceu.api.capability.recipe.ItemRecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.RecipeCapability;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.content.Content;
import com.gregtechceu.gtceu.api.recipe.ingredient.SizedIngredient;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PrimordialRecipeGateOutputTest {

    private static final ResourceLocation TARGET = new ResourceLocation("minecraft", "iron_ingot");
    private static final Set<ResourceLocation> TARGETS =
            Set.of(new ResourceLocation("minecraft", "gold_ingot"), TARGET);

    @Test
    void findsEitherIdInAllSupportedRegularOutputForms() {
        assertTrue(matches(new ItemStack(Items.IRON_INGOT)));
        assertTrue(matches(Ingredient.of(Items.GOLD_INGOT)));
        assertTrue(matches(SizedIngredient.create(Ingredient.of(Items.IRON_INGOT), 2)));
        assertFalse(matches(new ItemStack(Items.COPPER_INGOT)));
    }

    @Test
    void ignoresEmptyTargetsAndTickOutputsForThePrimordialSeries() {
        var outputs = items(new ItemStack(Items.IRON_INGOT));
        assertFalse(CoinForgeLoadGate.outputsAnyMachineId(recipe(outputs, Map.of()), Set.of()));
        assertFalse(CoinForgeLoadGate.outputsAnyMachineId(recipe(Map.of(), outputs), TARGETS));
    }

    private static boolean matches(Object output) {
        return CoinForgeLoadGate.outputsAnyMachineId(recipe(items(output), Map.of()), TARGETS);
    }

    private static Map<RecipeCapability<?>, List<Content>> items(Object output) {
        return Map.of(ItemRecipeCapability.CAP, List.of(new Content(output, 10_000, 10_000, 0, null, null)));
    }

    private static GTRecipe recipe(Map<RecipeCapability<?>, List<Content>> outputs,
                                   Map<RecipeCapability<?>, List<Content>> tickOutputs) {
        return new GTRecipe(null, new ResourceLocation("gt_shanhai", "recipe_gate_test"),
                Map.of(), outputs, Map.of(), tickOutputs, Map.of(), Map.of(), Map.of(), Map.of(),
                List.of(), List.of(), new CompoundTag(), 1, false);
    }
}
