package com.dishanhai.gt_shanhai.common.machine.starlifter;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.math.BigInteger;
import java.util.UUID;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;

import static org.junit.jupiter.api.Assertions.*;

class StellarPlasmaSpectrumTest {
    private static final Path DATA = Path.of("src/main/resources/data/gt_shanhai/recipes");

    private static JsonObject recipe(String path) throws IOException {
        return JsonParser.parseString(Files.readString(DATA.resolve(path + ".json"))).getAsJsonObject();
    }

    @Test
    void allAndOnlyHorizonPlasmasHaveSingleDeterministicNonCircularRecipes() throws IOException {
        var source = recipe("distort/distort_black_hole_event_horizon_stripping_2");
        var expected = new HashSet<String>();
        for (var raw : source.getAsJsonObject("outputs").getAsJsonArray("fluid")) {
            var fluid = fluidId(raw.getAsJsonObject().getAsJsonObject("content"));
            if (fluid.endsWith("_plasma")) expected.add(fluid);
        }
        assertEquals(35, expected.size());
        var actual = new HashSet<String>();
        for (var entry : StellarPlasmaSpectrum.ENTRIES) {
            var data = recipe(entry.recipe().getPath());
            assertEquals("gtceu:stellar_plasma_spectroscopy", data.get("type").getAsString());
            assertEquals(entry.duration(), data.get("duration").getAsInt());
            var outputs = data.getAsJsonObject("outputs").getAsJsonArray("fluid");
            assertEquals(1, outputs.size());
            var output = outputs.get(0).getAsJsonObject().getAsJsonObject("content");
            var id = fluidId(output);
            assertEquals(entry.fluid().toString(), id);
            assertEquals(entry.amount(), output.get("amount").getAsInt());
            assertTrue(actual.add(id));
            for (var input : data.getAsJsonObject("inputs").getAsJsonArray("fluid")) {
                assertNotEquals(id, fluidId(input.getAsJsonObject().getAsJsonObject("content")));
            }
        }
        assertEquals(expected, actual);
    }

    @Test
    void sharedSelectionReopensAtServerQueuedTargetAndUsesServerAvailability() {
        var list = StellarPlasmaSpectrum.ENTRIES;
        var last = list.get(list.size() - 1);
        var data = new CompoundTag();
        data.putString("harvestId", StellarHarvestRecipe.ID.toString());
        data.putString("plasmaQueued", last.recipe().toString());
        data.putLong("plasmaAvailable", 1L << (list.size() - 1));
        var selection = new StellarPlasmaSpectrum.Selection();
        selection.show(data);
        assertSame(last, selection.target());
        assertTrue(selection.available(data));
        selection.changeTarget(1);
        assertEquals(1, selection.position());
        assertFalse(selection.available(data));
        selection.changeGroup(1);
        assertEquals(StellarPlasmaSpectrum.Group.BASIC, selection.group());
    }

    @Test
    void stagesPreserveTheOriginalRecipeAndCannotLowerTheSpectrumGate() {
        var data = new JsonObject();
        var edits = new JsonObject();
        var last = StellarPlasmaSpectrum.ENTRIES.get(34);
        edits.addProperty(last.recipe().toString(), 0);
        data.add("harvest_recipes", edits);
        var stages = StellarEvolutionConfig.parseHarvests(data, 15);
        assertEquals(0, stages.get(StellarHarvestRecipe.ID));
        assertEquals(36, stages.size());
        assertEquals(14, stages.get(last.recipe()));
    }

    @Test
    void runningBatchQueuesAndCancelsWhilePausedBatchSwitchesWithoutDiscardingStock() {
        var target = StellarPlasmaSpectrum.ENTRIES.getFirst().recipe();
        var site = new StellarEvolutionSavedData.Site(UUID.randomUUID(), UUID.randomUUID(), new StellarBatchLedger<>());
        site.progress = 60;
        site.stock.depositEnergy(120);
        assertTrue(StellarEvolutionRuntime.selectHarvest(site, target, true));
        assertEquals(StellarHarvestRecipe.ID, site.harvestRecipe);
        assertEquals(target, site.pendingHarvestRecipe);
        assertEquals(60, site.progress);

        assertTrue(StellarEvolutionRuntime.selectHarvest(site, StellarHarvestRecipe.ID, true));
        assertNull(site.pendingHarvestRecipe);
        assertEquals(60, site.progress);

        assertTrue(StellarEvolutionRuntime.selectHarvest(site, target, false));
        assertEquals(target, site.harvestRecipe);
        assertEquals(0, site.progress);
        assertNull(site.pendingHarvestRecipe);
        assertEquals(BigInteger.valueOf(120), site.stock.energy());
    }

    private static String fluidId(JsonObject content) {
        return content.getAsJsonArray("value").get(0).getAsJsonObject().get("fluid").getAsString();
    }
}
