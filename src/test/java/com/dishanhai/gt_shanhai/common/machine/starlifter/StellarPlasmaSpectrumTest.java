package com.dishanhai.gt_shanhai.common.machine.starlifter;

import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEKey;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.contents.TranslatableContents;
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
    void jeiTitleAndChannelResolveInAllThreeLanguages() throws IOException {
        var lang = Path.of("src/main/resources/assets/gt_shanhai/lang");
        var channel = recipe(StellarPlasmaSpectrum.ID.getPath()).getAsJsonObject("data").get("channel").getAsString();
        for (String locale : List.of("zh_cn", "zh_tw", "en_us")) {
            var labels = JsonParser.parseString(Files.readString(lang.resolve(locale + ".json"))).getAsJsonObject();
            var title = labels.get("gtceu.stellar_plasma_spectroscopy");
            assertEquals(labels.get("gtceu.recipe_type.stellar_plasma_spectroscopy"), title, locale);
            assertFalse(title.getAsString().isBlank());
            assertFalse(labels.get(channel).getAsString().isBlank());
        }
    }

    @Test
    void stagesAccumulateEveryHorizonPlasmaWithoutChangingItsYield() throws IOException {
        var source = recipe("distort/distort_black_hole_event_horizon_stripping_2");
        var expected = new HashSet<String>();
        for (var raw : source.getAsJsonObject("outputs").getAsJsonArray("fluid")) {
            var fluid = fluidId(raw.getAsJsonObject().getAsJsonObject("content"));
            if (fluid.endsWith("_plasma")) expected.add(fluid);
        }
        var actual = new HashSet<String>();
        for (var entry : StellarPlasmaSpectrum.ENTRIES) {
            assertEquals(StellarPlasmaSpectrum.ID, StellarPlasmaSpectrum.canonical(entry.legacyId()));
            assertTrue(actual.add(entry.fluid().toString()));
        }
        assertEquals(expected, actual);
        for (int stage = 0; stage <= 14; stage++) {
            var group = StellarPlasmaSpectrum.unlocked(stage);
            if (stage < 4) {
                assertNull(group);
                continue;
            }
            int index = stage < 8 ? 0 : stage < 13 ? 1 : stage == 13 ? 2 : 3;
            assertEquals(List.of(160, 240, 320, 480).get(index), group.duration(480));
            assertEquals(503_316_480L << index, group.power(4_026_531_840L));
            assertEquals(List.of(160_000L, 160_000L, 320_000L, 640_000L).get(index), group.requiredRaw(640_000));
            assertEquals(List.of(7L, 20L, 27L, 35L).get(index), StellarPlasmaSpectrum.ENTRIES.stream()
                    .filter(e -> StellarPlasmaSpectrum.firstStage(e.fluid()).stage <= group.stage).count());
        }
    }

    @Test
    void browsingLockedProductsDoesNotChangeTheSingleAvailableRecipe() {
        var data = new CompoundTag();
        data.putLong("plasmaAvailable", 1);
        data.putInt("plasmaGate", 4);
        data.putBoolean("plasmaNatural", true);
        data.putInt("operating", 4);
        data.putInt("ticks", 160);
        var amounts = new CompoundTag();
        amounts.putString("gtceu:argon_plasma", "819200");
        data.put("plasmaYields", amounts);
        var selection = new StellarPlasmaSpectrum.Selection();
        assertArrayEquals(new Object[]{"8", "819200"}, ((TranslatableContents) selection.detail(data).getContents()).getArgs());
        selection.changeGroup(-1);
        assertEquals(StellarPlasmaSpectrum.Group.CORE, selection.group());
        assertTrue(selection.available(data));
        assertTrue(((TranslatableContents) selection.detail(data).getContents()).getKey().endsWith(".plasma.locked"));
        selection.changeGroup(1);
        selection.changeTarget(-1);
        assertEquals(selection.size(), selection.position());
        assertTrue(((TranslatableContents) selection.detail(data).getContents()).getKey().endsWith(".no_recipe"));
    }

    @Test
    void stagesPreserveDefaultAndDoNotRegisterRetiredRecipeIds() {
        var data = new JsonObject();
        var edits = new JsonObject();
        var id = StellarPlasmaSpectrum.ID;
        edits.addProperty(id.toString(), 0);
        edits.addProperty(StellarPlasmaSpectrum.ENTRIES.getFirst().legacyId().toString(), 12);
        data.add("harvest_recipes", edits);
        assertEquals(Map.of(StellarHarvestRecipe.ID, 0, id, 4), StellarEvolutionConfig.parseHarvests(data, 15));
        edits.addProperty(id.toString(), 8);
        assertEquals(8, StellarEvolutionConfig.parseHarvests(data, 15).get(id));
        assertEquals(Map.of(StellarHarvestRecipe.ID, 0), StellarEvolutionConfig.parseHarvests(new JsonObject(), 4));
    }

    @Test
    void runningBatchQueuesAndCancelsWhilePausedBatchSwitchesWithoutDiscardingStock() {
        var target = StellarPlasmaSpectrum.ID;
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
        var plasma = StellarPlasmaSpectrum.ID;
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
    void terminalCatalogReadsOneReloadedRecipeAndNeverLooksUpLockedStages() {
        var id = StellarPlasmaSpectrum.ID;
        var data = new CompoundTag();
        var gates = Map.of(id, 4);
        for (int stage : new int[]{3, 8}) {
            assertEquals(0L, StellarPlasmaSpectrum.writeCatalog(data, stage, stage == 3, gates,
                    () -> { throw new AssertionError("locked lookup"); }));
        }
        assertEquals(0L, StellarPlasmaSpectrum.writeCatalog(data, 8, true, gates, () -> null));
        var source = new GTRecipe(null, id, Map.of(), Map.of(), Map.of(), Map.of(),
                Map.of(), Map.of(), Map.of(), Map.of(), List.of(), List.of(), new CompoundTag(), 420, false);
        var plan = new StellarHarvestRecipe(source, new StellarBatchLedger.Recipe<AEKey>(
                Map.of(), Map.of(AEFluidKey.of(Fluids.WATER), BigInteger.TEN.pow(24)),
                BigInteger.ONE, BigInteger.ONE, BigInteger.ZERO), List.of());
        assertEquals(1L, StellarPlasmaSpectrum.writeCatalog(null, 8, true, gates, () -> plan));
        assertEquals(1L, StellarPlasmaSpectrum.writeCatalog(data, 8, true, gates, () -> plan));
        assertEquals(210, data.getInt("ticks"));
        assertTrue(data.getCompound("plasmaYields").isEmpty());
        assertThrows(IllegalArgumentException.class, () -> StellarPlasmaSpectrum.validate(plan));
    }

    private static String fluidId(JsonObject content) {
        return content.getAsJsonArray("value").get(0).getAsJsonObject().get("fluid").getAsString();
    }
}
