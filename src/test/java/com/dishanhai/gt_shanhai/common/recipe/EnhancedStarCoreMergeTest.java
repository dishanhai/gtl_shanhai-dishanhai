package com.dishanhai.gt_shanhai.common.recipe;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EnhancedStarCoreMergeTest {
    private static final List<String> INPUTS = List.of("in 1x dishanhai:time_reversal_protocol#c0");

    private static JsonObject fluidRecipe() throws IOException {
        return JsonParser.parseString(Files.readString(Path.of("src/main/resources/data/gt_shanhai/recipes/"
                + "star_core_stripper/fluid_production/star_core_stripper_fluid_2.json"))).getAsJsonObject();
    }

    private static List<String> mergedFluids(JsonObject recipe) {
        List<String> fluids = new ArrayList<>();
        fluids.add("out 10000x gtceu:miracle_gas#c10000");
        DShanhaiJsonRecipeStats.consumedBody(recipe).lines().filter(s -> s.startsWith("out ")).forEach(fluids::add);
        assertEquals(26, fluids.size());
        return fluids;
    }

    @Test
    void crystalRouteCoversTheWholeFluidRecipeWithoutACircuit() throws IOException {
        JsonObject recipe = fluidRecipe();
        assertTrue(DShanhaiJsonRecipeStats.coversMergedStripper(recipe, INPUTS, mergedFluids(recipe), 200, Integer.MAX_VALUE));
    }

    @Test
    void missingReducedOrProbabilisticOutputStillFails() throws IOException {
        JsonObject recipe = fluidRecipe();
        List<String> fluids = mergedFluids(recipe);
        assertTrue(fluids.remove("out 2147483647x gtceu:oil#c10000"));
        assertFalse(DShanhaiJsonRecipeStats.coversMergedStripper(recipe, INPUTS, fluids, 200, Integer.MAX_VALUE));
        fluids.add("out 2147483646x gtceu:oil#c10000");
        fluids.add("out 2147483647x gtceu:oil#c9999");
        assertFalse(DShanhaiJsonRecipeStats.coversMergedStripper(recipe, INPUTS, fluids, 200, Integer.MAX_VALUE));
    }

    @Test
    void selectorCatalystAndProcessingCostMustMatch() throws IOException {
        JsonObject recipe = fluidRecipe();
        List<String> fluids = mergedFluids(recipe);
        assertFalse(DShanhaiJsonRecipeStats.coversMergedStripper(recipe, List.of(), fluids, 200, Integer.MAX_VALUE));
        assertFalse(DShanhaiJsonRecipeStats.coversMergedStripper(recipe,
                List.of(INPUTS.get(0), "in circuit 4#c0"), fluids, 200, Integer.MAX_VALUE));
        assertFalse(DShanhaiJsonRecipeStats.coversMergedStripper(recipe, INPUTS, fluids, 201, Integer.MAX_VALUE));
        assertFalse(DShanhaiJsonRecipeStats.coversMergedStripper(recipe, INPUTS, fluids, 200, 1));
        recipe.getAsJsonObject("inputs").getAsJsonArray("item").get(1).getAsJsonObject()
                .getAsJsonObject("content").addProperty("configuration", 4);
        assertFalse(DShanhaiJsonRecipeStats.coversMergedStripper(recipe, INPUTS, fluids, 200, Integer.MAX_VALUE));
    }

    @Test
    void cannotReuseOneFluidOrSilentlySkipAMalformedEntry() throws IOException {
        JsonObject recipe = fluidRecipe();
        List<String> fluids = mergedFluids(recipe);
        var outputs = recipe.getAsJsonObject("outputs").getAsJsonArray("fluid");
        outputs.add(outputs.get(0).deepCopy());
        assertFalse(DShanhaiJsonRecipeStats.coversMergedStripper(recipe, INPUTS, fluids, 200, Integer.MAX_VALUE));
        outputs.set(outputs.size() - 1, new JsonObject());
        assertFalse(DShanhaiJsonRecipeStats.coversMergedStripper(recipe, INPUTS, fluids, 200, Integer.MAX_VALUE));
    }
}
