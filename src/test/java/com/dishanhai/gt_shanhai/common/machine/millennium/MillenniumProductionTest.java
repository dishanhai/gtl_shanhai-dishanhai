package com.dishanhai.gt_shanhai.common.machine.millennium;

import com.google.gson.JsonParser;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.capability.recipe.RecipeCapability;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.content.Content;
import com.gregtechceu.gtceu.api.recipe.content.ContentModifier;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import org.gtlcore.gtlcore.api.machine.trait.RecipeHandlePart;
import org.junit.jupiter.api.Test;
import sun.misc.Unsafe;

import java.nio.file.Files;
import java.nio.file.Path;
import java.math.BigInteger;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumProduction.*;
import static org.junit.jupiter.api.Assertions.*;

class MillenniumProductionTest {
    private static final ResourceLocation GENERATION = new ResourceLocation("gtceu", "millennium_generation");
    private static final ResourceLocation SYNTHESIS = new ResourceLocation("gtceu", "millennium_synthesis");

    @Test
    void builtInIdsModesAndBaseValuesMatchTheActualRecipeFiles() throws Exception {
        var jobs = new java.util.ArrayList<>(List.of("deuterium", "tritium", "research_hatch"));
        MillenniumFuel.ALL.forEach(fuel -> jobs.add(fuel.job()));
        assertEquals(31, jobs.size());
        for (String job : jobs) {
            var generator = MillenniumFuel.find(job);
            boolean power = generator != null;
            var type = power ? GENERATION : SYNTHESIS;
            var id = new ResourceLocation("gt_shanhai", type.getPath() + "/" + job);
            var file = Path.of("src/main/resources/data/gt_shanhai/recipes", id.getPath() + ".json");
            var json = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
            assertEquals(type.toString(), json.get("type").getAsString());
            assertEquals(job, identify(type, id));
            assertEquals("", identify(power ? SYNTHESIS : GENERATION, id));
            assertEquals("", identify(type, new ResourceLocation("other", id.getPath())));
            assertEquals("", identify(type, new ResourceLocation("gt_shanhai", id.getPath() + "/copy")));
            assertEquals(BASE.duration(job), json.get("duration").getAsInt());
            var inputs = json.getAsJsonObject("inputs");
            if (power && generator.rod()) {
                assertEquals(1, inputs.size());
                assertEquals(1, inputs.getAsJsonArray("item").size());
                var rod = inputs.getAsJsonArray("item").get(0).getAsJsonObject().getAsJsonObject("content");
                assertEquals("gtceu:sized", rod.get("type").getAsString());
                assertEquals(1, rod.get("count").getAsInt());
                assertEquals(generator.ingredient(), rod.getAsJsonObject("ingredient").get("item").getAsString());
            } else {
                var fuel = inputs.getAsJsonArray("fluid").get(0).getAsJsonObject().getAsJsonObject("content");
                assertEquals(BASE.fuel(job), fuel.get("amount").getAsInt());
                String plasma = power ? job : job.equals("tritium") ? "oxygen" : "helium";
                assertEquals("gtceu:" + plasma + "_plasma", plasma(id));
                assertEquals("gtceu:" + plasma + "_plasma", fuel.getAsJsonArray("value").get(0)
                        .getAsJsonObject().get("fluid").getAsString());
            }
            if (power) {
                assertFalse(json.has("outputs"));
                if (generator.wireless()) {
                    assertFalse(json.has("tickOutputs"));
                    assertEquals(0L, generator.power("standard"));
                    assertEquals(generator.rate("standard").toString(),
                            json.getAsJsonObject("data").get(MillenniumFuel.WIRELESS_EUT).getAsString());
                    continue;
                }
                assertEquals(job.equals("helium") ? 10 : 11, json.getAsJsonObject("data").get("euTier").getAsInt());
                assertEquals(generator.power("standard"), json.getAsJsonObject("tickOutputs").getAsJsonArray("eu")
                        .get(0).getAsJsonObject().get("content").getAsInt());
            } else {
                var output = json.getAsJsonObject("outputs");
                assertEquals(1, output.size());
                assertEquals(1, output.getAsJsonArray(job.equals("research_hatch") ? "item" : "fluid").size());
            }
        }
    }

    @Test
    void spectrumBatchesMatchTheFourGenerationBudgets() throws Exception {
        var file = Path.of("src/main/resources/data/gt_shanhai/recipes/stellar_deconstruction/plasma",
                "heavy_quark_degenerate_matter.json");
        var spectrum = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
        var amounts = new HashMap<String, Long>();
        for (var entry : spectrum.getAsJsonObject("outputs").getAsJsonArray("fluid")) {
            var content = entry.getAsJsonObject().getAsJsonObject("content");
            String id = content.getAsJsonArray("value").get(0).getAsJsonObject().get("fluid").getAsString();
            assertNull(amounts.put(id, content.get("amount").getAsLong()));
        }
        assertNull(MillenniumFuel.find("raw_star_matter"));
        BigInteger[] generation = new BigInteger[4], economy = new BigInteger[4];
        java.util.Arrays.fill(generation, BigInteger.ZERO);
        java.util.Arrays.fill(economy, BigInteger.ZERO);
        var tuned = MillenniumTech.before("g6").research("g6").tune("g");
        for (var fuel : MillenniumFuel.ALL) {
            assertEquals(fuel.rate("standard").shiftLeft(1), fuel.rate("overdrive"));
            assertEquals(fuel.rate("standard"), fuel.rate("eco").shiftLeft(1));
            var standard = fuel.rate("standard").multiply(BigInteger.valueOf(fuel.ticks()));
            var efficient = fuel.rate("eco").multiply(BigInteger.valueOf(fuel.duration("eco")));
            assertEquals(standard.multiply(BigInteger.valueOf(5)), efficient.shiftLeft(2));
            for (String strategy : List.of("standard", "eco", "overdrive")) {
                assertEquals(strategy, fuel.strategy(fuel.duration(strategy)));
                var job = new MillenniumTelemetry.Job(fuel.id(), 0, 0, fuel.duration(strategy),
                        fuel.power(strategy), List.of(), List.of());
                assertEquals(fuel.rate(strategy), job.rate());
            }
            if (fuel.rod()) continue;
            long supplied = amounts.get(fuel.fluid());
            assertEquals(fuel.amount() * 50L, supplied);
            for (int i = fuel.tier() - 1; i < 4; i++) {
                generation[i] = generation[i].add(standard.multiply(BigInteger.valueOf(50)));
                economy[i] = economy[i].add(efficient.multiply(BigInteger.valueOf(supplied / tuned.fuel(fuel.job()))));
            }
        }
        assertEquals(List.of("1630745395200",
                "5234616001630745395200",
                "6040322405234616001630745395200",
                "1209060453000006040322405234616001630745395200"),
                java.util.Arrays.stream(generation).map(BigInteger::toString).toList());
        assertEquals(List.of("2856404910080",
                "10992693602856404910080",
                "12684677050992693602856404910080",
                "2539026951300012684677050992693602856404910080"),
                java.util.Arrays.stream(economy).map(BigInteger::toString).toList());
    }

    @Test
    void fuelPowersAreDistinctAndRodsKeepTheirExactStageAndGridCredit() {
        var rods = MillenniumFuel.ALL.stream().filter(MillenniumFuel::rod).toList();
        assertEquals(List.of(3, 3, 5, 6, 6, 6), rods.stream().map(MillenniumFuel::grade).toList());
        assertEquals(List.of("1E18", "1E19", "1E28", "1E39", "1E50", "1E60"),
                rods.stream().map(fuel -> MillenniumFuel.format(fuel.rate("standard"))).toList());
        BigInteger previous = BigInteger.ZERO;
        for (var fuel : MillenniumFuel.ALL) {
            assertTrue(fuel.rate("standard").compareTo(previous) > 0, fuel.job());
            previous = fuel.rate("standard");
        }
        var peak = rods.getLast();
        assertEquals(BigInteger.TWO.multiply(BigInteger.TEN.pow(60)), peak.rate("overdrive"));
        assertEquals("2.56E63", MillenniumFuel.format(peak.rate("overdrive")
                .multiply(BigInteger.valueOf(peak.duration("overdrive")))));
    }

    @Test
    void actualWirelessReadingsAreNotNarrowedOrCarriedIntoIdleTicks() {
        var sample = new MillenniumOutputSample();
        var tag = new CompoundTag();
        var chaos = MillenniumFuel.find("chaos");
        assertEquals(BigInteger.TEN.pow(40), chaos.rate("standard"));
        assertEquals("5E39", MillenniumFuel.format(chaos.rate("eco")));
        assertEquals("2E40", MillenniumFuel.format(chaos.rate("overdrive")));
        sample.record(10, 0, 256, chaos.rate("overdrive"));
        sample.record(11, 0, 256, chaos.rate("standard"));
        sample.read(tag, 11);
        assertEquals(BigInteger.TEN.pow(40).shiftLeft(1).toString(), tag.getString("CurrentWirelessEU"));
        assertEquals(0, tag.getLong("CurrentEU"));
        sample.read(tag, 12);
        assertEquals(BigInteger.TEN.pow(40).toString(), tag.getString("CurrentWirelessEU"));
        sample.read(tag, 13);
        assertFalse(tag.contains("CurrentWirelessEU"));
    }

    @Test
    void onlyHigherUnlockedGeneratorsUsingTheSameInputSuppressAnAutomaticRecipe() {
        var oxygen = MillenniumFuel.find("oxygen");
        var upgraded = new MillenniumFuel("oxygen_ii", 2, 320, 12, 0, null, "gtceu:oxygen_plasma");
        var peer = new MillenniumFuel("oxygen_alternate", 1, 350, 0, 12345, null, "gtceu:oxygen_plasma");
        var helium = MillenniumFuel.find("helium");
        var rod = MillenniumFuel.find("draconium_antimatter_fuel_rod");
        var strongerRod = new MillenniumFuel("draconium_iii", 3, 800, 25, 0, rod.item());
        var otherRod = MillenniumFuel.find("neutronium_antimatter_fuel_rod");
        var choices = new AutomaticFuels(List.of(oxygen, upgraded, peer, helium, rod, strongerRod, otherRod));
        assertNotEquals(oxygen.amount(), upgraded.amount());
        assertNotEquals(oxygen.rate("standard"), upgraded.rate("standard"));
        assertTrue(choices.allows(oxygen.id(), 2, id -> true));
        assertFalse(choices.allows(upgraded.id(), 2, id -> true));
        assertFalse(choices.allows(oxygen.id(), 3, id -> true));
        assertFalse(choices.allows(peer.id(), 3, id -> true));
        assertTrue(choices.allows(upgraded.id(), 3, id -> true));
        assertTrue(choices.allows(oxygen.id(), 3, id -> !id.equals(upgraded.id())));
        assertTrue(choices.allows(helium.id(), 6, id -> true));
        assertTrue(choices.allows(rod.id(), 4, id -> true));
        assertFalse(choices.allows(rod.id(), 5, id -> true));
        assertTrue(choices.allows(otherRod.id(), 5, id -> true));
        assertFalse(choices.allows(COMPUTE.getLast(), 6, id -> true));
    }

    @Test
    void automaticRestartResolvesTheCurrentRegistrationEvenWhenTheIdDidNotChange() {
        var id = MillenniumFuel.find("draconium_antimatter_fuel_rod").id();
        var cached = generation(id, 600);
        var registry = new HashMap<ResourceLocation, GTRecipe>();
        registry.put(id, cached);
        assertSame(cached, AUTOMATIC.resolve(cached, registry::get));
        registry.clear();
        assertNull(AUTOMATIC.resolve(cached, registry::get));
        registry.put(id, generation(MillenniumFuel.find("neutronium_antimatter_fuel_rod").id(), 400));
        assertNull(AUTOMATIC.resolve(cached, registry::get));
        var replacement = generation(id, 600);
        registry.put(id, replacement);
        assertSame(replacement, AUTOMATIC.resolve(cached, registry::get));
        assertEquals(600, cached.duration);
        var external = generation(new ResourceLocation("other", id.getPath()), 120);
        assertSame(external, AUTOMATIC.resolve(external, registry::get));
    }

    private static GTRecipe generation(ResourceLocation id, int duration) {
        return new GTRecipe(null, id, new HashMap<>(), new HashMap<>(), Map.of(), Map.of(),
                Map.of(), Map.of(), Map.of(), Map.of(), List.of(), List.of(), new CompoundTag(), duration, false);
    }

    @Test
    void retryOnlyReducedRecipesInTheSelectedModeAndNeverTheHatch() {
        assertEquals(List.of(), discounted(GENERATION, BASE));
        var automatic = MillenniumProduction.fallback(GENERATION, BASE, true);
        assertEquals(28, automatic.size());
        assertTrue(automatic.contains(MillenniumFuel.find("draconium_antimatter_fuel_rod").id()));
        assertTrue(automatic.contains(MillenniumFuel.find("chaos").id()));
        assertTrue(automatic.stream().noneMatch(MillenniumProduction::computation));
        assertEquals(List.of(), discounted(SYNTHESIS, BASE));
        var heat = MillenniumTech.before("g1").research("g1");
        var reduced = discounted(GENERATION, heat);
        assertEquals(22, reduced.size());
        assertTrue(reduced.contains(MillenniumFuel.find("mithril").id()));
        assertFalse(reduced.contains(MillenniumFuel.find("draconium_antimatter_fuel_rod").id()));
        assertEquals(List.of(), discounted(SYNTHESIS, heat));
        assertEquals(List.of(), discounted(SYNTHESIS, MillenniumTech.before("s4")));
        var recycling = MillenniumTech.before("s4").research("s4");
        assertEquals(List.of("deuterium", "tritium"), discounted(SYNTHESIS, recycling).stream()
                .map(id -> identify(SYNTHESIS, id)).toList());
        assertEquals(List.of(), discounted(GENERATION, recycling));
        assertEquals(List.of(), discounted(new ResourceLocation("other", "millennium_synthesis"), recycling));
    }

    @Test
    void onlyTheUnacceptedOutputRemainsOnThePaidRecipeAcrossRetries() {
        var paid = new GTRecipe(null, new ResourceLocation("gt_shanhai", "millennium_synthesis/deuterium"),
                new HashMap<>(), new HashMap<>(), Map.of(), Map.of(), Map.of(), Map.of(), Map.of(), Map.of(),
                List.of(), List.of(), new CompoundTag(), 72, false);
        paid.outputs.put(null, List.of(Quantity.of(4_000)));
        var blocked = deliver(paid, List.of(), List.of(receiver(0)));
        assertNotNull(blocked);
        assertEquals(4_000, blocked.outputs.get(null).get(0).content);
        var partial = deliver(blocked, List.of(), List.of(receiver(500), receiver(2_000)));
        assertNotNull(partial);
        assertNotSame(blocked, partial);
        assertEquals(72, partial.duration);
        assertEquals(1_500, partial.outputs.get(null).get(0).content);
        assertEquals(4_000, paid.outputs.get(null).get(0).content);
        assertNull(deliver(partial, List.of(), List.of(receiver(1_500))));
    }

    @Test
    void retryNeverReissuesTheMainProductWhenOnlyPlasmaWasBlocked() {
        var paid = new GTRecipe(null, new ResourceLocation("gt_shanhai", "millennium_synthesis/fusion/gtceu/europium"),
                new HashMap<>(), new HashMap<>(), Map.of(), Map.of(), Map.of(), Map.of(), Map.of(), Map.of(),
                List.of(), List.of(), new CompoundTag(), 12, false);
        paid.outputs.put(null, List.of(Quantity.of(32), Quantity.of(16)));
        var partial = deliver(paid, List.of(), List.of(new RecipeHandlePart(List.of()) {
            @Override
            public Reference2ObjectOpenHashMap<RecipeCapability<?>, List<Object>> handleRecipe(
                    IO io, GTRecipe recipe, Map<RecipeCapability<?>, List<Object>> contents, boolean simulate) {
                assertEquals(List.of(32, 16), contents.get(null));
                var left = new Reference2ObjectOpenHashMap<RecipeCapability<?>, List<Object>>();
                left.put(null, List.of(6));
                return left;
            }
        }));
        assertNotNull(partial);
        assertEquals(List.of(6), partial.outputs.get(null).stream().map(c -> c.content).toList());
        assertEquals(List.of(32, 16), paid.outputs.get(null).stream().map(c -> c.content).toList());
        assertNull(deliver(partial, List.of(), List.of(receiver(6))));
    }

    private static RecipeHandlePart receiver(int space) {
        return new RecipeHandlePart(List.of()) {
            @Override
            public Reference2ObjectOpenHashMap<RecipeCapability<?>, List<Object>> handleRecipe(
                    IO io, GTRecipe recipe, Map<RecipeCapability<?>, List<Object>> contents, boolean simulate) {
                assertEquals(IO.OUT, io);
                assertFalse(simulate);
                int offered = (int) contents.get(null).get(0);
                var left = new Reference2ObjectOpenHashMap<RecipeCapability<?>, List<Object>>();
                if (offered > space) left.put(null, List.of(offered - space));
                return left;
            }
        };
    }

    // Exercise GTRecipe.copy() and GTL's real handler signature without bootstrapping Forge registries.
    private static final class Quantity extends Content {
        private Quantity() { super(null, 1, 1, 0, null, null); }

        static Quantity of(int amount) {
            try {
                var field = Unsafe.class.getDeclaredField("theUnsafe");
                field.setAccessible(true);
                var result = (Quantity) ((Unsafe) field.get(null)).allocateInstance(Quantity.class);
                result.content = amount;
                return result;
            } catch (ReflectiveOperationException failure) {
                throw new AssertionError(failure);
            }
        }

        @Override public Content copy(RecipeCapability<?> capability, ContentModifier modifier) {
            return of((int) content);
        }
    }
}
