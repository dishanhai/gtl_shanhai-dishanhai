package com.dishanhai.gt_shanhai.common.machine.asteria;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class AsteriaSurveyTest {
    private static final Path ROOT = Path.of("src/main/resources/data/gt_shanhai/recipes");
    private static final ResourceLocation RARE = id("deep_mine_rare");
    private static final ResourceLocation HEAVY = id("deep_mine_heavy");
    private static final ResourceLocation PROBE = id("deep_survey_rare");
    private static final ResourceLocation HEAVY_PROBE = id("deep_survey_heavy");

    private static ResourceLocation id(String leaf) {
        return new ResourceLocation("gt_shanhai", "asteria_mining/" + leaf);
    }

    @Test
    void onlyOneSettledProbeOpensADepositAndASeparateTargetCanBeResumed() {
        var ledger = new AsteriaSurvey();
        assertEquals(0, ledger.capacity(RARE));
        assertEquals(1, ledger.capacity(PROBE));
        assertFalse(ledger.delivered(PROBE, 2));
        assertFalse(ledger.delivered(RARE, 1));
        assertTrue(ledger.delivered(PROBE, 1));
        assertEquals(0, ledger.capacity(PROBE));
        assertEquals(64, ledger.capacity(RARE));
        assertFalse(ledger.delivered(RARE, 65));
        assertFalse(ledger.delivered(RARE, -1));
        assertTrue(ledger.delivered(RARE, 47));
        assertFalse(ledger.delivered(PROBE, 1));
        assertTrue(ledger.delivered(HEAVY_PROBE, 1));
        assertEquals(32, ledger.remaining(HEAVY));

        var loaded = new AsteriaSurvey();
        loaded.load(ledger.save());
        assertEquals(17, loaded.capacity(RARE));
        assertTrue(loaded.delivered(RARE, 17));
        assertFalse(loaded.delivered(RARE, 1));
        assertEquals(1, loaded.capacity(PROBE));
        assertTrue(loaded.delivered(PROBE, 1));
        assertEquals(64, loaded.remaining(RARE));
        assertEquals(32, loaded.remaining(HEAVY));
    }

    @Test
    void badSavesDoNotGrantResourcesAndOrdinaryRecipesRemainUnrestricted() {
        var ledger = new AsteriaSurvey();
        for (var id : List.of(id("platinum_core"), id("deep_mine_rare_copy"),
                new ResourceLocation("other", RARE.getPath()))) {
            assertEquals(Long.MAX_VALUE, ledger.capacity(id));
            assertEquals(0, AsteriaSurvey.minimumCwu(id));
        }
        var invalid = ledger.save();
        invalid.putLong("Heavy", Long.MAX_VALUE);
        ledger.load(invalid);
        assertEquals(0, ledger.capacity(HEAVY));
        assertEquals(0, ledger.capacity(HEAVY_PROBE));
        assertEquals(invalid, ledger.save());
        invalid.putInt("Schema", 2);
        ledger.load(invalid);
        assertEquals(0, ledger.capacity(PROBE));
        assertEquals(invalid, ledger.save());
        assertEquals(Long.MAX_VALUE, ledger.capacity(id("focused_silver")));
        ledger.load(new CompoundTag());
        assertEquals(1, ledger.capacity(PROBE));
    }

    @Test
    void probesConsumeSensorsAndReserveRealComputationWithoutInventingAnOutput() throws IOException {
        for (var id : List.of(PROBE, HEAVY_PROBE, RARE, HEAVY)) {
            var job = recipe(id.getPath());
            assertEquals(id.getPath().substring("asteria_mining/".length()),
                    job.getAsJsonObject("data").get("asteriaSurvey").getAsString());
            assertEquals(64, AsteriaSurvey.minimumCwu(id));
            assertEquals(id.equals(RARE) || id.equals(PROBE) ? 64 : 32, AsteriaSurvey.total(id));
            var energy = job.getAsJsonObject("tickInputs").getAsJsonArray("eu").get(0).getAsJsonObject();
            assertEquals(id.equals(PROBE) ? 2_097_152 : 8_388_608, energy.get("content").getAsLong());
            if (id.equals(PROBE) || id.equals(HEAVY_PROBE)) {
                var sensor = job.getAsJsonObject("inputs").getAsJsonArray("item").get(0).getAsJsonObject();
                assertFalse(sensor.has("chance"));
                assertEquals(id.equals(PROBE) ? "gtceu:uhv_sensor" : "gtceu:uev_sensor",
                        sensor.getAsJsonObject("content").get("item").getAsString());
                assertFalse(job.has("outputs"));
            } else assertFalse(products(job).isEmpty());
        }
    }

    @Test
    void directedRecipesConsumeASecondFluidAndRedistributeTheSameNumberOfItems() throws IOException {
        var platinum = recipe(id("focused_platinum").getPath());
        var silver = recipe(id("focused_silver").getPath());
        assertEquals(Map.of("gtceu:lubricant", 4_000, "gtceu:tritium", 1_000), fluids(platinum));
        assertEquals(Map.of("gtceu:lubricant", 1_000, "gtceu:deuterium", 1_000), fluids(silver));
        assertEquals(Map.of("gtceu:raw_platinum", 72, "minecraft:raw_gold", 52, "gtceu:raw_silver", 52,
                "minecraft:amethyst_shard", 32), products(platinum));
        assertEquals(Map.of("gtceu:raw_silver", 48, "minecraft:raw_gold", 32), products(silver));
        for (var pair : Map.of("platinum_core", platinum, "auriferous_asteroid", silver).entrySet()) {
            var base = recipe(id(pair.getKey()).getPath());
            var focus = pair.getValue();
            assertEquals(base.get("duration"), focus.get("duration"));
            assertEquals(base.get("tickInputs"), focus.get("tickInputs"));
            assertEquals(base.getAsJsonObject("inputs").get("item"), focus.getAsJsonObject("inputs").get("item"));
            assertEquals(products(base).values().stream().mapToInt(Integer::intValue).sum(),
                    products(focus).values().stream().mapToInt(Integer::intValue).sum());
        }
    }

    @Test
    void regularTargetsHaveUniqueToolsAndComputeJobsProduceNoElectricity() throws IOException {
        var tools = new java.util.HashSet<String>();
        for (String target : List.of("auriferous_asteroid", "platinum_core", "iron_nickel", "carbonaceous", "icy_comet")) {
            var job = recipe(id(target).getPath());
            var tool = job.getAsJsonObject("inputs").getAsJsonArray("item").get(0).getAsJsonObject();
            assertTrue(tools.add(tool.getAsJsonObject("content").get("item").getAsString()));
            assertTrue(fluids(job).get("gtceu:lubricant") > 0);
            assertTrue(products(job).size() <= 4);
        }
        for (String element : List.of("helium", "oxygen")) {
            var job = recipe("millennium_generation/compute_" + element);
            assertEquals(200, job.get("duration").getAsInt());
            assertEquals(Map.of("gtceu:" + element + "_plasma", 4_096), fluids(job));
            assertFalse(job.has("outputs") || job.has("tickOutputs") || job.has("tickInputs"));
        }
    }

    private static JsonObject recipe(String path) throws IOException {
        var job = JsonParser.parseString(Files.readString(ROOT.resolve(path + ".json"))).getAsJsonObject();
        assertEquals("gtceu:" + path.substring(0, path.indexOf('/')), job.get("type").getAsString());
        var condition = job.getAsJsonArray("conditions").get(0).getAsJsonObject();
        assertEquals("gt_shanhai:recipe_enabled", condition.get("type").getAsString());
        assertEquals("gt_shanhai:" + path, condition.get("recipeId").getAsString());
        assertTrue(condition.get("defaultEnabled").getAsBoolean());
        return job;
    }

    private static Map<String, Integer> products(JsonObject job) {
        var outputs = new HashMap<String, Integer>();
        for (var item : job.getAsJsonObject("outputs").getAsJsonArray("item")) {
            var content = item.getAsJsonObject().getAsJsonObject("content");
            outputs.put(content.getAsJsonObject("ingredient").get("item").getAsString(), content.get("count").getAsInt());
        }
        return outputs;
    }

    private static Map<String, Integer> fluids(JsonObject job) {
        var inputs = new HashMap<String, Integer>();
        for (var fluid : job.getAsJsonObject("inputs").getAsJsonArray("fluid")) {
            var content = fluid.getAsJsonObject().getAsJsonObject("content");
            inputs.put(content.getAsJsonArray("value").get(0).getAsJsonObject().get("fluid").getAsString(),
                    content.get("amount").getAsInt());
        }
        return inputs;
    }
}
