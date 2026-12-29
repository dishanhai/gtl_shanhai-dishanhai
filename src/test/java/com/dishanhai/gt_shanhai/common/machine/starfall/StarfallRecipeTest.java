package com.dishanhai.gt_shanhai.common.machine.starfall;

import com.dishanhai.gt_shanhai.common.item.StarfallRecovery;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class StarfallRecipeTest {
    private static final Path RESOURCES = Path.of("src/main/resources");
    private static final Path ASSETS = RESOURCES.resolve("assets/gt_shanhai");
    private static final String SPEAR = "gt_shanhai:starfall_spear";

    private static JsonObject json(Path path) throws IOException {
        return JsonParser.parseString(Files.readString(path)).getAsJsonObject();
    }

    private static JsonObject recipe(String path, int ticks, int circuit) throws IOException {
        var recipe = json(RESOURCES.resolve("data/gt_shanhai/recipes/" + path + ".json"));
        var type = path.substring(0, path.indexOf('/'));
        assertEquals("gtceu:" + type, recipe.get("type").getAsString());
        var condition = recipe.getAsJsonArray("conditions").get(0).getAsJsonObject();
        assertEquals("gt_shanhai:recipe_enabled", condition.get("type").getAsString());
        assertEquals("gt_shanhai:" + path, condition.get("recipeId").getAsString());
        assertTrue(condition.get("defaultEnabled").getAsBoolean());
        boolean assembler = type.equals("assembler");
        assertEquals(assembler ? 9 : 13, recipe.getAsJsonObject("data").get("euTier").getAsInt());
        assertEquals(ticks, recipe.get("duration").getAsInt());
        assertEquals(assembler ? 2_097_152 : 503_316_480, recipe.getAsJsonObject("tickInputs")
                .getAsJsonArray("eu").get(0).getAsJsonObject().get("content").getAsInt());
        int found = 0;
        for (var raw : recipe.getAsJsonObject("inputs").getAsJsonArray("item")) {
            var entry = raw.getAsJsonObject();
            var content = entry.getAsJsonObject("content");
            if (!"gtceu:circuit".equals(content.get("type").getAsString())) continue;
            assertEquals(0, entry.get("chance").getAsInt());
            assertEquals(circuit, content.get("configuration").getAsInt());
            found++;
        }
        assertEquals(circuit == 0 ? 0 : 1, found);
        return recipe;
    }

    private static Map<String, Integer> items(JsonObject recipe, String side) {
        var items = new HashMap<String, Integer>();
        for (var raw : recipe.getAsJsonObject(side).getAsJsonArray("item")) {
            var entry = raw.getAsJsonObject();
            var content = entry.getAsJsonObject("content");
            if ("gtceu:circuit".equals(content.get("type").getAsString())) continue;
            assertFalse(entry.has("chance"));
            assertEquals("gtceu:sized", content.get("type").getAsString());
            var id = content.getAsJsonObject("ingredient").get("item").getAsString();
            items.merge(id, content.get("count").getAsInt(), Integer::sum);
        }
        return items;
    }

    private static Map<String, Integer> fluids(JsonObject recipe, String side) {
        var fluids = new HashMap<String, Integer>();
        for (var raw : recipe.getAsJsonObject(side).getAsJsonArray("fluid")) {
            var entry = raw.getAsJsonObject();
            assertFalse(entry.has("chance"));
            var content = entry.getAsJsonObject("content");
            var id = content.getAsJsonArray("value").get(0).getAsJsonObject().get("fluid").getAsString();
            fluids.merge(id, content.get("amount").getAsInt(), Integer::sum);
        }
        return fluids;
    }

    @Test
    void fabricationCoversTheMainArrayBothControllersAndEitherConsoleConfiguration() throws IOException {
        var controller = recipe("assembler/starfall_spear", 1200, 30);
        var console = recipe("suprachronal_assembly_line/starfall_console", 1200, 0);
        assertEquals(Map.of(SPEAR, 1), items(controller, "outputs"));
        assertEquals(Map.of("gt_shanhai:starfall_console", 1), items(console, "outputs"));
        var cost = items(controller, "inputs");
        items(console, "inputs").forEach((key, count) -> cost.merge(key, count, Integer::sum));
        record Part(String name, char role, int ticks, int circuit, int yield, int batches) {}
        for (var part : List.of(new Part("casing", 'C', 100, 26, 64, 305),
                new Part("ring", 'R', 160, 27, 32, 269), new Part("emitter", 'E', 240, 28, 16, 88),
                new Part("obelisk", 'O', 200, 29, 32, 88))) {
            var id = SPEAR + "_" + part.name();
            var recipe = recipe("assembler/starfall_spear_" + part.name(), part.ticks(), part.circuit());
            assertEquals(Map.of(id, part.yield()), items(recipe, "outputs"));
            int total = StarfallSpearLayout.count(part.role()) + cost.get(id);
            assertEquals(part.batches() * part.yield(), total);
        }
        var supply = new HashMap<Character, Integer>();
        StarfallSupplyLayout.visit((x, y, z, role) -> supply.merge(role, 1, Integer::sum));
        int extra = 306 * 64 - StarfallSpearLayout.count('C') - cost.get(SPEAR + "_casing") - supply.get('C');
        assertEquals(43, extra);
        assertEquals(42, extra - supply.get('f'));
    }

    @Test
    void theThreeIndustrialRoutesConsumeOneRecoveryWithTheirOwnHostCosts() throws IOException {
        var debris = recipe("asteria_mining/focused_starfall_debris", 480, 0);
        assertEquals(Map.of("gt_shanhai:starfall_debris", 1), items(debris, "inputs"));
        assertEquals(Map.of("gtceu:lubricant", 16_000, "gtceu:liquid_helium", 4_000), fluids(debris, "inputs"));
        assertEquals(Map.of("gtceu:raw_platinum", 256, "gtceu:raw_monazite", 128, "gtceu:raw_naquadah", 64,
                "gtceu:cosmicneutronium_plate", 4), items(debris, "outputs"));
        var singularity = recipe("guixu_matter_decompression/starfall_singularity", 600, 24);
        assertEquals(Map.of("gt_shanhai:starfall_singularity", 1), items(singularity, "inputs"));
        assertEquals(Map.of("gtceu:spacetime", 16_000), fluids(singularity, "inputs"));
        assertEquals(Map.of("gtladditions:black_hole_seed", 1), items(singularity, "outputs"));
        var shroud = recipe("spacetime_distortion/starfall_shroud", 600, 25);
        assertEquals(Map.of("gt_shanhai:starfall_shroud", 1), items(shroud, "inputs"));
        assertEquals(Map.of("gtceu:spacetime", 4_000), fluids(shroud, "inputs"));
        assertEquals(Map.of("gtceu:infinity", 4_608, "gtceu:cosmicneutronium", 4_608), fluids(shroud, "outputs"));
    }

    @Test
    void allRecoveryModelsTexturesAndLabelsResolve() throws IOException {
        var names = List.of("debris", "singularity", "neutron", "shroud", "relic", "prediction");
        for (var name : names) {
            var model = json(ASSETS.resolve("models/item/starfall_" + name + ".json"));
            assertEquals("gt_shanhai:item/starfall_" + name, model.getAsJsonObject("textures").get("layer0").getAsString());
            var icon = ImageIO.read(ASSETS.resolve("textures/item/starfall_" + name + ".png").toFile());
            assertEquals(16, icon.getWidth());
            assertEquals(16, icon.getHeight());
            assertTrue(icon.getColorModel().hasAlpha());
        }
        for (var locale : List.of("zh_cn", "zh_tw", "en_us")) {
            var language = json(ASSETS.resolve("lang/" + locale + ".json"));
            var operation = "gt_shanhai.asteria.ui.focused_starfall_debris";
            assertTrue(language.has(operation) && !language.get(operation).getAsString().isBlank(), locale + "/" + operation);
            for (var name : names) {
                var key = "item.gt_shanhai.starfall_" + name;
                assertTrue(language.has(key) && !language.get(key).getAsString().isBlank(), locale + "/" + key);
                assertTrue(language.has(key + ".tooltip") && !language.get(key + ".tooltip").getAsString().isBlank(),
                        locale + "/" + key + ".tooltip");
            }
            for (var result : StarfallRecovery.Result.values()) {
                var key = "gt_shanhai.starfall.recovery." + result.name().toLowerCase(Locale.ROOT);
                assertTrue(language.has(key) && !language.get(key).getAsString().isBlank(), locale + "/" + key);
            }
        }
    }
}
