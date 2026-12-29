package com.dishanhai.gt_shanhai.common.machine.heliolift;

import com.dishanhai.gt_shanhai.common.recipe.DShanhaiRecipeEnabledCondition;
import com.dishanhai.gt_shanhai.common.recipe.binary.RecipeBinaryArchive;
import com.dishanhai.gt_shanhai.common.recipe.binary.RecipeBinarySchema;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class StellarMiniatureRecipesTest {
    @Test
    void assemblerArchiveSuppliesOneHelioliftDisplayAndKeepsItsCircuit() throws IOException {
        checkAssembler("assembler/heliolift_miniature", 21, 13, 503_316_480,
                Map.of("gt_shanhai:heliolift_frame", 1, "gt_shanhai:heliolift_armor", 1,
                        "gt_shanhai:heliolift_node", 1, "gt_shanhai:heliolift_flare", 1));
    }

    @Test
    void assemblerArchiveSuppliesOneStarfallSpearDisplayAndKeepsItsCircuit() throws IOException {
        checkAssembler("assembler/starfall_spear_miniature", 31, 9, 2_097_152,
                Map.of("gt_shanhai:starfall_spear_casing", 1, "gt_shanhai:starfall_spear_ring", 1,
                        "gt_shanhai:starfall_spear_emitter", 1, "gt_shanhai:starfall_spear_obelisk", 1));
    }

    private void checkAssembler(String path, int circuit, int tier, int eu, Map<String, Integer> parts) throws IOException {
        try (var input = getClass().getResourceAsStream("/data/gt_shanhai/recipe_binary/recipes.bin")) {
            assertNotNull(input);
            var archive = RecipeBinaryArchive.decode(RecipeBinaryArchive.readBytes(input), RecipeBinarySchema.ADAPTER);
            var record = archive.find("gt_shanhai:" + path);
            assertNotNull(record, path);
            assertEquals("gtceu:assembler", record.machineType());
            var recipe = archive.read(record);
            assertEquals(tier, recipe.getAsJsonObject("data").get("euTier").getAsInt());
            assertEquals(40, recipe.get("duration").getAsInt());
            assertEquals(eu, recipe.getAsJsonObject("tickInputs")
                    .getAsJsonArray("eu").get(0).getAsJsonObject().get("content").getAsInt());
            checkRecipe(recipe, path, circuit, parts, Map.of("gtceu:indalloy_140", 144));
        }
    }

    @Test
    void guixuCanBuildTheStarHarvesterDisplayBeforeLinkingAStar() throws IOException {
        String path = "star_lifting/star_lifter_miniature";
        try (var input = getClass().getResourceAsStream("/data/gt_shanhai/recipes/" + path + ".json")) {
            assertNotNull(input, path);
            var recipe = JsonParser.parseReader(new InputStreamReader(input, StandardCharsets.UTF_8)).getAsJsonObject();
            assertTrue(recipe.getAsJsonObject("data").get("star_lifter_construction").getAsBoolean());
            checkRecipe(recipe, path, 0, Map.of("gt_shanhai:star_lifter_beam", 16, "gt_shanhai:star_lifter_armor", 16,
                    "gt_shanhai:star_lifter_socket", 8, "gt_shanhai:star_lifter_stellar", 1),
                    Map.of("gtceu:spacetime", 144, "gtceu:magnetohydrodynamicallyconstrainedstarmatter", 144));
        }
    }

    private static void checkRecipe(JsonObject recipe, String path, int circuit,
                                    Map<String, Integer> parts, Map<String, Integer> fluids) {
        String[] route = path.split("/");
        assertEquals("gtceu:" + route[0], RecipeBinarySchema.type(recipe));
        var gates = recipe.getAsJsonArray("conditions");
        assertEquals(1, gates.size());
        var gate = gates.get(0).getAsJsonObject();
        assertEquals(DShanhaiRecipeEnabledCondition.ID.toString(), gate.get("type").getAsString());
        assertEquals("gt_shanhai:" + path, gate.get("recipeId").getAsString());
        assertTrue(gate.get("defaultEnabled").getAsBoolean());

        var inputs = recipe.getAsJsonObject("inputs");
        var items = inputs.getAsJsonArray("item");
        assertEquals(parts.size() + (circuit == 0 ? 0 : 1), items.size());
        var consumed = new HashMap<String, Integer>();
        for (var item : items) {
            var entry = item.getAsJsonObject();
            var content = entry.getAsJsonObject("content");
            if ("gtceu:circuit".equals(RecipeBinarySchema.type(content))) {
                assertEquals(circuit, content.get("configuration").getAsInt());
                assertEquals(0, entry.get("chance").getAsInt());
            } else {
                assertFalse(entry.has("chance"));
                assertNull(consumed.put(itemId(content), content.get("count").getAsInt()));
            }
        }
        assertEquals(parts, consumed);
        var required = new HashMap<String, Integer>();
        for (var fluid : inputs.getAsJsonArray("fluid")) {
            var content = fluid.getAsJsonObject().getAsJsonObject("content");
            var values = content.getAsJsonArray("value");
            assertEquals(1, values.size());
            var id = values.get(0).getAsJsonObject().get("fluid").getAsString();
            assertNull(required.put(id, content.get("amount").getAsInt()));
        }
        assertEquals(fluids, required);

        var outputs = recipe.getAsJsonObject("outputs").getAsJsonArray("item");
        assertEquals(1, outputs.size());
        var output = outputs.get(0).getAsJsonObject();
        assertFalse(output.has("chance"));
        var result = output.getAsJsonObject("content");
        assertEquals("gt_shanhai:" + route[1], itemId(result));
        assertEquals(1, result.get("count").getAsInt());
    }

    private static String itemId(JsonObject content) {
        assertEquals("gtceu:sized", RecipeBinarySchema.type(content));
        return content.getAsJsonObject("ingredient").get("item").getAsString();
    }
}
