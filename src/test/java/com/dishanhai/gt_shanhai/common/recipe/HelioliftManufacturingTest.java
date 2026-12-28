package com.dishanhai.gt_shanhai.common.recipe;

import com.dishanhai.gt_shanhai.common.recipe.binary.RecipeBinarySchema;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class HelioliftManufacturingTest {
    private static final Path DATA = Path.of("src/main/resources/data/gt_shanhai");
    private static final Path ASSEMBLER = DATA.resolve("recipes/assembler/heliolift");
    private static final String CONTROLLER = "heliolift_controller";
    private static final String COUPLER = "stellar_lift_coupler";

    @Test
    void allStructuralBlocksAndOnlyTheCurrentControllerCanBeManufactured() throws IOException {
        var expected = new HashSet<String>();
        for (var block : read(DATA.resolve("tags/blocks/heliolift_structure.json")).getAsJsonArray("values")) {
            expected.add(block.getAsString());
        }
        assertEquals(18, expected.size());
        expected.add("gt_shanhai:" + CONTROLLER);
        expected.add("gt_shanhai:" + COUPLER);
        assertTrue(Files.isDirectory(ASSEMBLER), "Missing Heliolift manufacturing recipes");
        try (var paths = Files.list(ASSEMBLER)) {
            assertEquals(expected, paths.filter(path -> path.toString().endsWith(".json"))
                    .map(path -> "gt_shanhai:" + path.getFileName().toString().replace(".json", ""))
                    .collect(Collectors.toSet()));
        }

        var circuits = new HashSet<Integer>();
        for (String id : expected) {
            String name = id.substring(id.indexOf(':') + 1);
            var recipe = read(ASSEMBLER.resolve(name + ".json"));
            assertNull(RecipeBinarySchema.rejection(recipe), id);
            assertEquals("gtceu:assembler", recipe.get("type").getAsString());
            var conditions = recipe.getAsJsonArray("conditions");
            assertEquals(1, conditions.size(), id);
            var gate = conditions.get(0).getAsJsonObject();
            assertEquals("gt_shanhai:recipe_enabled", gate.get("type").getAsString());
            assertEquals("gt_shanhai:assembler/heliolift/" + name, gate.get("recipeId").getAsString());
            assertTrue(gate.get("defaultEnabled").getAsBoolean(), id);
            boolean controller = name.equals(CONTROLLER);
            assertEquals(13, recipe.getAsJsonObject("data").get("euTier").getAsInt(), id);
            assertEquals(503_316_480, recipe.getAsJsonObject("tickInputs")
                    .getAsJsonArray("eu").get(0).getAsJsonObject().get("content").getAsInt(), id);
            assertTrue(recipe.get("duration").getAsInt() > 0, id);

            var outputs = recipe.getAsJsonObject("outputs");
            assertEquals(Set.of("item"), outputs.keySet(), id);
            assertEquals(1, outputs.getAsJsonArray("item").size(), id);
            var result = outputs.getAsJsonArray("item").get(0).getAsJsonObject();
            assertEquals(id, item(result));
            int batch = count(result);
            assertTrue(controller ? batch == 1 : batch >= 8, id);

            var inputs = recipe.getAsJsonObject("inputs");
            var stacks = inputs.getAsJsonArray("item");
            assertTrue(stacks.size() <= 9, id);
            var ingredients = new HashMap<String, Integer>();
            int program = 0;
            for (var stack : stacks) {
                var entry = stack.getAsJsonObject();
                var content = entry.getAsJsonObject("content");
                if ("gtceu:circuit".equals(content.get("type").getAsString())) {
                    assertEquals(0, program, id);
                    assertEquals(0, entry.get("chance").getAsInt(), id);
                    program = content.get("configuration").getAsInt();
                    assertTrue(program >= 1 && program <= 32, id);
                } else {
                    String input = item(entry);
                    assertTrue(input.startsWith("gtceu:") || input.startsWith("gtlcore:")
                            || input.startsWith("minecraft:"), input);
                    assertNull(ingredients.put(input, count(entry)), input);
                }
            }
            assertTrue(program != 0 && circuits.add(program), id);
            assertFalse(ingredients.isEmpty(), id);
            if (controller) {
                assertEquals(1, ingredients.get("gtceu:opv_machine_hull"));
                assertEquals(2, ingredients.get("gtceu:opv_field_generator"));
                assertEquals(4, ingredients.get("gtlcore:advanced_stellar_containment_casing"));
            }
            if (name.equals("heliolift_flare")) assertEquals(1, ingredients.get("gtceu:opv_emitter"));
            if (name.equals("heliolift_port")) assertEquals(1, ingredients.get("gtceu:opv_electric_pump"));
            if (name.equals("heliolift_node")) assertEquals(1, ingredients.get("gtceu:opv_field_generator"));
            if (name.equals(COUPLER)) {
                assertEquals(Map.of("gtceu:titanium_ingot", 4 * batch, "minecraft:copper_ingot", 4 * batch,
                        "minecraft:glass", batch, "gtceu:normal_optical_pipe", batch), ingredients);
            }
            var fluids = inputs.getAsJsonArray("fluid");
            assertEquals(1, fluids.size(), id);
            var fluid = fluids.get(0).getAsJsonObject().getAsJsonObject("content");
            assertTrue(fluid.get("amount").getAsInt() > 0, id);
            assertEquals(1, fluid.getAsJsonArray("value").size(), id);
            assertEquals("gtceu:indalloy_140", fluid.getAsJsonArray("value").get(0).getAsJsonObject()
                    .get("fluid").getAsString());
        }
    }

    @Test
    void aSingleCouplerCanStillBeCraftedBeforeBuildingTheAssembler() throws IOException {
        var recipe = read(DATA.resolve("recipes/heliolift/coupler.json"));
        assertEquals("minecraft:crafting_shaped", recipe.get("type").getAsString());
        assertEquals(JsonParser.parseString("[\"TCT\",\"CGC\",\"TCT\"]"), recipe.get("pattern"));
        var key = recipe.getAsJsonObject("key");
        assertEquals("gtceu:titanium_ingot", key.getAsJsonObject("T").get("item").getAsString());
        assertEquals("minecraft:copper_ingot", key.getAsJsonObject("C").get("item").getAsString());
        assertEquals("minecraft:glass", key.getAsJsonObject("G").get("item").getAsString());
        assertEquals("gt_shanhai:" + COUPLER, recipe.getAsJsonObject("result").get("item").getAsString());
        assertEquals(1, recipe.getAsJsonObject("result").get("count").getAsInt());
    }

    private static JsonObject read(Path file) throws IOException {
        return JsonParser.parseString(Files.readString(file)).getAsJsonObject();
    }

    private static String item(JsonObject entry) {
        assertFalse(entry.has("chance"));
        var content = entry.getAsJsonObject("content");
        assertEquals("gtceu:sized", content.get("type").getAsString());
        var ingredient = content.getAsJsonObject("ingredient");
        assertEquals(Set.of("item"), ingredient.keySet());
        return ingredient.get("item").getAsString();
    }

    private static int count(JsonObject entry) {
        int count = entry.getAsJsonObject("content").get("count").getAsInt();
        assertTrue(count >= 1 && count <= 64);
        return count;
    }
}
