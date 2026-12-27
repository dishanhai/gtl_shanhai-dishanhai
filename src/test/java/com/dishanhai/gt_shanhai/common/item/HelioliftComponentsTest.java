package com.dishanhai.gt_shanhai.common.item;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class HelioliftComponentsTest {
    private static final Path JAVA = Path.of("src/main/java/com/dishanhai/gt_shanhai");
    private static final Path ASSETS = Path.of("src/main/resources/assets/gt_shanhai");
    private static final Path RECIPES = Path.of("src/main/resources/data/gt_shanhai/recipes");
    private static final List<String> IDS = List.of("heliolift_coil", "heliolift_matrix",
            "heliolift_stabilizer", "heliolift_sync_core");

    @Test
    void addonRegistersEachComponentOnceWithASeparateModelAndLocalizedUsage() throws IOException {
        assertTrue(Files.readString(JAVA.resolve("GTDishanhaiGTAddon.java")).contains("DShanhaiItems.init();"));
        String items = Files.readString(JAVA.resolve("common/item/DShanhaiItems.java"));
        int start = items.indexOf("private static void registerHelioliftComponent(String id)");
        assertTrue(start >= 0);
        String registrationBody = items.substring(start, items.indexOf('}', start));
        assertTrue(registrationBody.contains("REGISTRATE.item(id, ComponentItem::create)"));
        assertTrue(registrationBody.contains("Component.translatable(stack.getDescriptionId() + \".tooltip\")"));
        assertTrue(registrationBody.contains(".register();"));
        var models = new HashSet<JsonObject>();
        for (String id : IDS) {
            String registration = "registerHelioliftComponent(\"" + id + "\");";
            assertEquals(1, items.lines().filter(line -> line.contains(registration)).count(), id);
            var model = read(ASSETS.resolve("models/item/" + id + ".json"));
            assertEquals("minecraft:item/generated", model.get("parent").getAsString());
            var textures = model.getAsJsonObject("textures");
            assertTrue(models.add(textures), id);
            assertTrue(textures.has("layer0"));
            for (var layer : textures.entrySet()) {
                String texture = layer.getValue().getAsString();
                assertTrue(texture.startsWith("gt_shanhai:item/"), texture);
                assertTrue(Files.size(ASSETS.resolve("textures/" + texture.split(":")[1] + ".png")) > 0);
            }
        }
        for (String locale : List.of("zh_cn", "zh_tw", "en_us")) {
            var lang = read(ASSETS.resolve("lang/" + locale + ".json"));
            for (String id : IDS) {
                String key = "item.gt_shanhai." + id;
                assertFalse(lang.get(key).getAsString().isBlank(), locale + " " + key);
                assertFalse(lang.get(key + ".tooltip").getAsString().isBlank(), locale + " " + key);
            }
        }
    }

    @Test
    void initialCoilAndFullRingCoreHaveSeparateSuprachronalRecipes() throws IOException {
        checkRecipe("suprachronal_assembly_line", "heliolift_coil", 1, 13, 503_316_480, 1200,
                Map.of("gtlcore:compressed_fusion_coil_mk2", 32, "gtlcore:advanced_stellar_containment_casing", 16,
                        "gtceu:opv_field_generator", 8, "gtceu:uxv_emitter", 16,
                        "gtceu:gravitation_engine_unit", 8, "gtceu:normal_optical_pipe", 64),
                Map.of("gtceu:infinity", 147_456, "gtceu:trinium", 147_456,
                        "gtceu:super_mutated_living_solder", 36_864, "gtceu:liquid_helium", 512_000));
        checkRecipe("suprachronal_assembly_line", "heliolift_sync_core", 1, 14, 2_147_483_647, 2400,
                Map.of("gtlcore:spacetimebendingcore", 8, "gtlcore:ultimate_stellar_containment_casing", 16,
                        "gtlcore:max_sensor", 16, "gtlcore:max_emitter", 16, "gtlcore:max_field_generator", 8,
                        "gtceu:gravitation_engine_unit", 32, "gtceu:normal_optical_pipe", 64),
                Map.of("gtceu:spatialfluid", 1_024_000, "gtceu:temporalfluid", 1_024_000,
                        "gtceu:spacetime", 294_912, "gtceu:super_mutated_living_solder", 147_456));
    }

    @Test
    void matrixIsBlankAndFitsTheFourPrecisionAssemblerInputs() throws IOException {
        checkRecipe("precision_assembler", "heliolift_matrix", 1, 12, 125_829_120, 400,
                Map.of("gtlcore:infinity_glass", 4, "gtceu:uxv_sensor", 4,
                        "gtceu:uxv_emitter", 4, "gtceu:quantum_eye", 16),
                Map.of("gtceu:crystalmatrix", 9_216, "gtceu:mutated_living_solder", 2_304,
                        "gtceu:uu_matter", 64_000));
    }

    @Test
    void qftProducesEightStabilizersWithThreeFluids() throws IOException {
        checkRecipe("qft", "heliolift_stabilizer", 8, 12, 125_829_120, 240,
                Map.of("gtceu:quantum_star", 8, "gtceu:uhv_field_generator", 8, "gtceu:uhv_sensor", 16),
                Map.of("gtceu:liquid_helium", 128_000, "gtceu:sodium_potassium", 32_000, "gtceu:trinium", 9_216));
    }

    private static void checkRecipe(String type, String id, int count, int tier, int eut, int ticks,
                                    Map<String, Integer> items, Map<String, Integer> fluids) throws IOException {
        String path = type + "/" + id;
        var recipe = read(RECIPES.resolve(path + ".json"));
        assertEquals("gtceu:" + type, recipe.get("type").getAsString());
        assertEquals(tier, recipe.getAsJsonObject("data").get("euTier").getAsInt());
        assertEquals(ticks, recipe.get("duration").getAsInt());
        assertEquals(eut, recipe.getAsJsonObject("tickInputs").getAsJsonArray("eu")
                .get(0).getAsJsonObject().get("content").getAsInt());
        var gate = recipe.getAsJsonArray("conditions").get(0).getAsJsonObject();
        assertEquals("gt_shanhai:recipe_enabled", gate.get("type").getAsString());
        assertEquals("gt_shanhai:" + path, gate.get("recipeId").getAsString());
        assertTrue(gate.get("defaultEnabled").getAsBoolean());
        var inputs = recipe.getAsJsonObject("inputs");
        assertEquals(items, readItems(inputs));
        var actual = new HashMap<String, Integer>();
        for (var entry : inputs.getAsJsonArray("fluid")) {
            assertFalse(entry.getAsJsonObject().has("chance"));
            var fluid = entry.getAsJsonObject().getAsJsonObject("content");
            var values = fluid.getAsJsonArray("value");
            assertEquals(1, values.size());
            assertNull(actual.put(values.get(0).getAsJsonObject().get("fluid").getAsString(),
                    fluid.get("amount").getAsInt()));
        }
        assertEquals(fluids, actual);
        var outputs = recipe.getAsJsonObject("outputs");
        assertEquals(Set.of("item"), outputs.keySet());
        assertEquals(Map.of("gt_shanhai:" + id, count), readItems(outputs));
    }

    private static Map<String, Integer> readItems(JsonObject side) {
        var result = new HashMap<String, Integer>();
        for (var entry : side.getAsJsonArray("item")) {
            assertFalse(entry.getAsJsonObject().has("chance"));
            var item = entry.getAsJsonObject().getAsJsonObject("content");
            assertEquals("gtceu:sized", item.get("type").getAsString());
            var ingredient = item.getAsJsonObject("ingredient");
            assertEquals(Set.of("item"), ingredient.keySet());
            assertNull(result.put(ingredient.get("item").getAsString(), item.get("count").getAsInt()));
        }
        return result;
    }

    private static JsonObject read(Path path) throws IOException {
        return JsonParser.parseString(Files.readString(path)).getAsJsonObject();
    }
}
