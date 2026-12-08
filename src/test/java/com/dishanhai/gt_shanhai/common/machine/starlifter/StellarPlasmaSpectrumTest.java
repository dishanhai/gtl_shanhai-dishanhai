package com.dishanhai.gt_shanhai.common.machine.starlifter;

import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEKey;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.math.BigInteger;
import java.util.List;
import java.util.Map;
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
            assertEquals(switch (entry.stage()) { case 4 -> 160; case 8 -> 240; case 13 -> 320; case 14 -> 480; default -> throw new AssertionError(); },
                    data.get("duration").getAsInt());
            var outputs = data.getAsJsonObject("outputs").getAsJsonArray("fluid");
            assertEquals(1, outputs.size());
            var output = outputs.get(0).getAsJsonObject().getAsJsonObject("content");
            var id = fluidId(output);
            assertEquals(entry.fluid().toString(), id);
            assertEquals(switch (entry.stage()) { case 4 -> 819200; case 8 -> 409600; case 13 -> 204800; case 14 -> 102400; default -> throw new AssertionError(); },
                    output.get("amount").getAsInt());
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

    @Test
    void fullBatchUsesTheActiveRecipeEvenWhenAnotherIsQueued() {
        var site = new StellarEvolutionSavedData.Site(UUID.randomUUID(), UUID.randomUUID(), new StellarBatchLedger<>());
        var plasma = StellarPlasmaSpectrum.ENTRIES.getFirst().recipe();
        site.userLimit = 64;
        site.requireFullBatch = true;
        site.pendingHarvestRecipe = plasma;
        assertEquals(64, site.minimumBatch());
        var stock = new StellarBatchLedger<String>(Map.of("feed", BigInteger.TEN), Map.of(), BigInteger.TEN, 0);
        var recipe = new StellarBatchLedger.Recipe<>(Map.of("feed", BigInteger.ONE), Map.of("product", BigInteger.ONE),
                BigInteger.ONE, BigInteger.ONE, BigInteger.ZERO);
        var targets = List.of(new StellarBatchLedger.Target(new StellarReserve(BigInteger.valueOf(1000)), 1));
        var ledger = new StellarResearchLedger();
        assertEquals(0, stock.predict(recipe, 1, site.minimumBatch(), BigInteger.TEN, targets, ledger, site.priority).result().parallel());
        site.harvestRecipe = plasma;
        site.pendingHarvestRecipe = StellarHarvestRecipe.ID;
        assertEquals(1, site.minimumBatch());
        assertEquals(1, stock.predict(recipe, 1, site.minimumBatch(), BigInteger.TEN, targets, ledger, site.priority).result().parallel());
        assertEquals(1, stock.execute(1, recipe, 1, site.minimumBatch(), BigInteger.TEN, targets, ledger).parallel());
        site.requireFullBatch = false;
        assertEquals(1, site.minimumBatch());
        site.harvestRecipe = StellarHarvestRecipe.ID;
        assertEquals(1, site.minimumBatch());
    }

    @Test
    void catalogMeasuresOnlyTheSelectedFluidOfTheActiveSettlement() {
        var id = StellarPlasmaSpectrum.ENTRIES.getFirst().recipe();
        var source = new GTRecipe(null, id, Map.of(), Map.of(), Map.of(), Map.of(),
                Map.of(), Map.of(), Map.of(), Map.of(), List.of(), List.of(), new CompoundTag(), 210, false);
        var water = AEFluidKey.of(Fluids.WATER);
        var lava = AEFluidKey.of(Fluids.LAVA);
        var amount = BigInteger.TEN.pow(24);
        var recipe = new StellarHarvestRecipe(source, new StellarBatchLedger.Recipe<AEKey>(
                Map.of(water, BigInteger.ONE), Map.of(water, amount, lava, BigInteger.valueOf(99)),
                BigInteger.ONE, BigInteger.ONE, BigInteger.ZERO), List.of());
        var target = new StellarPlasmaSpectrum.Entry(id, new ResourceLocation("minecraft", "water"), 4);
        assertEquals(new StellarPlasmaSpectrum.Yield(210, amount), StellarPlasmaSpectrum.Yield.from(target, recipe));
        assertEquals(BigInteger.ZERO, StellarPlasmaSpectrum.Yield.from(StellarPlasmaSpectrum.ENTRIES.getFirst(), recipe).millibuckets());
    }

    @Test
    void bothTerminalsReadReloadedRecipeValuesAndDistinguishMissingFromLocked() {
        var selection = new StellarPlasmaSpectrum.Selection();
        var id = selection.target().recipe();
        var data = new CompoundTag();
        data.putInt("operating", 8);
        var gates = Map.of(id, 8);
        var edited = new StellarPlasmaSpectrum.Yield(210, BigInteger.valueOf(409600));
        data.putLong("plasmaAvailable", StellarPlasmaSpectrum.writeCatalog(data, 8, true, gates, e -> edited, (e, v) -> v));
        assertTrue(selection.available(data));
        var desc = (TranslatableContents) selection.detail(data).getContents();
        assertTrue(desc.getKey().endsWith(".plasma.stats"));
        assertArrayEquals(new Object[] {"10.5", "409600"}, desc.getArgs());
        assertEquals(1L, StellarPlasmaSpectrum.writeCatalog(null, 8, true, gates, e -> edited,
                (e, v) -> { throw new AssertionError("Jade must not build a terminal catalog"); }));
        var changed = new StellarPlasmaSpectrum.Yield(160, BigInteger.TEN.pow(24));
        data.putLong("plasmaAvailable", StellarPlasmaSpectrum.writeCatalog(data, 8, true, gates, e -> changed, (e, v) -> v));
        desc = (TranslatableContents) selection.detail(data).getContents();
        assertArrayEquals(new Object[] {"8", "1000000000000000000000000"}, desc.getArgs());

        data.putLong("plasmaAvailable", StellarPlasmaSpectrum.writeCatalog(data, 8, true, gates, e -> (StellarPlasmaSpectrum.Yield) null, (e, v) -> v));
        assertFalse(selection.available(data));
        assertTrue(((TranslatableContents) selection.detail(data).getContents())
                .getKey().endsWith(".no_recipe"));
        for (boolean natural : new boolean[] {true, false}) {
            int stage = natural ? 4 : 8;
            data.putInt("operating", stage);
            data.putLong("plasmaAvailable", StellarPlasmaSpectrum.writeCatalog(data, stage, natural, gates, e -> { throw new AssertionError("locked lookup"); }, (e, v) -> { throw new AssertionError(); }));
            assertFalse(selection.available(data));
            desc = (TranslatableContents) selection.detail(data).getContents();
            assertTrue(desc.getKey().endsWith(".plasma.locked"));
            assertArrayEquals(new Object[] {"T8"}, desc.getArgs());
        }
    }

    private static String fluidId(JsonObject content) {
        return content.getAsJsonArray("value").get(0).getAsJsonObject().get("fluid").getAsString();
    }
}
