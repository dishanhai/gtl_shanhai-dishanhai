package com.dishanhai.gt_shanhai.common.machine.millennium;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class MillenniumEngineeringRecipesTest {
    private static final Path RECIPES = Path.of("src/main/resources/data/gt_shanhai/recipes");
    private static final String ENGINEERING = "gtceu:millennium_engineering";
    private static final String ORIGINAL = "suprachronal_assembly_line/millennium_stars/millennium_";
    private static final String MINIATURE = "millennium_engineering/millennium_miniature";
    private static final String TUNER = "millennium_engineering/millennium_computation_tuner";
    private static final String MINER = "millennium_engineering/millennium_miner_";
    private static final String RESEARCH = "millennium_synthesis/research_hatch";
    private static final Set<String> RETIRED = Set.of("input_bus", "output_bus", "dynamo", "reagent_hatch", "product_hatch");

    private record Batch(String part, int duration, int count) {}

    private static final Set<Batch> MIGRATED = Set.of(
            new Batch("armor", 200, 64), new Batch("rim", 160, 64),
            new Batch("reflector", 200, 64), new Batch("signal", 120, 32),
            new Batch("joint", 160, 32), new Batch("lattice", 180, 16),
            new Batch("core", 320, 8), new Batch("corona", 200, 16),
            new Batch("dock", 180, 16), new Batch("fuel_hatch", 40, 1),
            new Batch("transmitter", 40, 1), new Batch("stars", 12000, 1));

    @Test
    void migratedBatchesKeepOriginalIdsSwitchesAndProductionValues() throws IOException {
        for (var batch : MIGRATED) {
            String id = ORIGINAL + batch.part();
            var recipe = engineeringRecipe(id, batch.part());
            assertEquals(batch.duration(), recipe.get("duration").getAsInt(), id);
            assertEquals(13, recipe.getAsJsonObject("data").get("euTier").getAsInt(), id);
            assertEquals(503316480, energy(recipe), id);
            assertEquals(batch.count(), output(recipe).get("actualAmount").getAsInt(), id);
        }
    }

    @Test
    void miniatureAndTunerUseEngineeringWhileResearchStillRequiresStellarSynthesis() throws IOException {
        engineeringRecipe(MINIATURE, "miniature");
        engineeringRecipe(TUNER, "computation_tuner");
        var research = read(RESEARCH);
        assertEquals("gtceu:millennium_synthesis", research.get("type").getAsString());
        assertEquals("gt_shanhai:millennium_research_hatch", output(research).get("item").getAsString());
    }

    @Test
    void miningHardwareUsesIndependentEngineeringRecipesWithMatchingItemModels() throws IOException {
        for (String part : Set.of("hatch", "board")) {
            var recipe = engineeringRecipe(MINER + part, "miner_" + part);
            assertEquals(13, recipe.getAsJsonObject("data").get("euTier").getAsInt());
            assertEquals(503_316_480, energy(recipe));
            assertEquals(40, recipe.get("duration").getAsInt());
            var inputs = recipe.getAsJsonObject("inputs");
            assertEquals(4, inputs.getAsJsonArray("item").size());
            assertEquals(144, inputs.getAsJsonArray("fluid").get(0).getAsJsonObject()
                    .getAsJsonObject("content").get("amount").getAsInt());
            var model = Path.of("src/main/resources/assets/gt_shanhai/models/item/millennium_miner_" + part + ".json");
            assertTrue(Files.readString(model).contains("/millennium_miner_" + part));
        }
    }

    @Test
    void noDuplicateConstructionRouteOrRetiredPortsRemainInRecipes() throws IOException {
        Set<String> expected = new HashSet<>(Set.of(MINIATURE, TUNER, RESEARCH, MINER + "hatch", MINER + "board"));
        for (var batch : MIGRATED) expected.add(ORIGINAL + batch.part());
        Set<String> actual = new HashSet<>();
        try (var paths = Files.walk(RECIPES)) {
            for (var path : paths.filter(p -> p.toString().endsWith(".json")).toList()) {
                String source = Files.readString(path);
                if (!source.contains("gt_shanhai:millennium_") && !source.contains(ENGINEERING)) continue;
                for (String suffix : RETIRED) {
                    assertFalse(source.contains("gt_shanhai:millennium_" + suffix), path + " uses " + suffix);
                }
                var recipe = JsonParser.parseString(source).getAsJsonObject();
                if (ENGINEERING.equals(recipe.get("type").getAsString())
                        || recipe.has("outputs") && recipe.get("outputs").toString().contains("gt_shanhai:millennium_")) {
                    String name = RECIPES.relativize(path).toString().replace('\\', '/');
                    actual.add(name.substring(0, name.length() - ".json".length()));
                }
            }
        }
        assertEquals(expected, actual);
    }

    private static JsonObject engineeringRecipe(String id, String part) throws IOException {
        var recipe = read(id);
        assertEquals(ENGINEERING, recipe.get("type").getAsString(), id);
        var conditions = recipe.getAsJsonArray("conditions");
        assertEquals(1, conditions.size(), id);
        var toggle = conditions.get(0).getAsJsonObject();
        assertEquals("gt_shanhai:recipe_enabled", toggle.get("type").getAsString(), id);
        assertEquals("gt_shanhai:" + id, toggle.get("recipeId").getAsString(), id);
        assertTrue(toggle.get("defaultEnabled").getAsBoolean(), id);
        var inputs = recipe.getAsJsonObject("inputs");
        int items = inputs.getAsJsonArray("item").size();
        assertTrue(items > 0 && items <= 16, id);
        assertTrue(!inputs.has("fluid") || inputs.getAsJsonArray("fluid").size() <= 4, id);
        var outputs = recipe.getAsJsonObject("outputs");
        assertEquals(1, outputs.getAsJsonArray("item").size(), id);
        assertTrue(!outputs.has("fluid") || outputs.getAsJsonArray("fluid").size() == 0, id);
        var content = output(recipe);
        var result = content.has("ingredient") ? content.getAsJsonObject("ingredient") : content;
        assertEquals("gt_shanhai:millennium_" + part, result.get("item").getAsString(), id);
        assertTrue(energy(recipe) > 0 && recipe.get("duration").getAsInt() > 0, id);
        return recipe;
    }

    private static JsonObject read(String id) throws IOException {
        return JsonParser.parseString(Files.readString(RECIPES.resolve(id + ".json"))).getAsJsonObject();
    }

    private static int energy(JsonObject recipe) {
        return recipe.getAsJsonObject("tickInputs").getAsJsonArray("eu").get(0).getAsJsonObject().get("content").getAsInt();
    }

    private static JsonObject output(JsonObject recipe) {
        return recipe.getAsJsonObject("outputs").getAsJsonArray("item").get(0).getAsJsonObject().getAsJsonObject("content");
    }
}
