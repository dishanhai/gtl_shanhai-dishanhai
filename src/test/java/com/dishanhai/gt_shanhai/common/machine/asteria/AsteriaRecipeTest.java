package com.dishanhai.gt_shanhai.common.machine.asteria;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class AsteriaRecipeTest {
    private static final Path ROOT = Path.of("src/main/resources/data/gt_shanhai/recipes");

    @Test
    void controllerHasAStandaloneUevAssemblerRecipe() throws IOException {
        var recipe = read("assembler/asteria", 10, 400, 8_388_608);
        assertEquals(Map.of("gtceu:high_power_casing", 16, "gtceu:uev_emitter", 4, "gtceu:duranium_drill_head", 4),
                items(recipe.getAsJsonObject("inputs")));
        assertEquals(Map.of("gt_shanhai:asteria", 1), items(recipe.getAsJsonObject("outputs")));
    }

    @Test
    void miningUsesDistinctConsumedToolsWithOneFluidAndFitsTheOutputBus() throws IOException {
        var uhv = read("asteria_mining/auriferous_asteroid", 9, 320, 2_097_152);
        assertCost(uhv, "gtceu:titanium_drill_head", 1_000);
        assertEquals(Map.of("minecraft:raw_gold", 48, "gtceu:raw_silver", 32),
                items(uhv.getAsJsonObject("outputs")));

        var uev = read("asteria_mining/platinum_core", 10, 480, 8_388_608);
        assertCost(uev, "gtceu:duranium_drill_head", 4_000);
        assertEquals(Map.of("gtceu:raw_platinum", 48, "minecraft:raw_gold", 64, "gtceu:raw_silver", 64,
                "minecraft:amethyst_shard", 32), items(uev.getAsJsonObject("outputs")));
    }

    private static JsonObject read(String id, int tier, int ticks, int eut) throws IOException {
        var recipe = JsonParser.parseString(Files.readString(ROOT.resolve(id + ".json"))).getAsJsonObject();
        assertEquals("gtceu:" + id.substring(0, id.indexOf('/')), recipe.get("type").getAsString());
        var condition = recipe.getAsJsonArray("conditions").get(0).getAsJsonObject();
        assertEquals("gt_shanhai:recipe_enabled", condition.get("type").getAsString());
        assertEquals("gt_shanhai:" + id, condition.get("recipeId").getAsString());
        assertTrue(condition.get("defaultEnabled").getAsBoolean());
        assertEquals(tier, recipe.getAsJsonObject("data").get("euTier").getAsInt());
        assertEquals(ticks, recipe.get("duration").getAsInt());
        assertEquals(eut, recipe.getAsJsonObject("tickInputs").getAsJsonArray("eu")
                .get(0).getAsJsonObject().get("content").getAsInt());
        return recipe;
    }

    private static void assertCost(JsonObject recipe, String drill, int amount) {
        var inputs = recipe.getAsJsonObject("inputs");
        assertEquals(Map.of(drill, 1), items(inputs));
        var fluids = inputs.getAsJsonArray("fluid");
        assertEquals(1, fluids.size());
        var fluid = fluids.get(0).getAsJsonObject().getAsJsonObject("content");
        assertEquals(amount, fluid.get("amount").getAsInt());
        assertEquals("gtceu:lubricant", fluid.getAsJsonArray("value").get(0).getAsJsonObject()
                .get("fluid").getAsString());
        assertFalse(recipe.getAsJsonObject("outputs").has("fluid"));
    }

    private static Map<String, Integer> items(JsonObject side) {
        var result = new HashMap<String, Integer>();
        for (var item : side.getAsJsonArray("item")) {
            var entry = item.getAsJsonObject();
            assertFalse(entry.has("chance"));
            var content = entry.getAsJsonObject("content");
            if (content.has("item")) result.merge(content.get("item").getAsString(), 1, Integer::sum);
            else {
                assertEquals("gtceu:sized", content.get("type").getAsString());
                String id = content.getAsJsonObject("ingredient").get("item").getAsString();
                result.merge(id, content.get("count").getAsInt(), Integer::sum);
            }
        }
        return result;
    }
}
