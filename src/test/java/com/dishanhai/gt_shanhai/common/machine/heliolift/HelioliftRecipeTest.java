package com.dishanhai.gt_shanhai.common.machine.heliolift;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftRecipe.Family;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftRecipe.Product;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class HelioliftRecipeTest {
    @Test
    void catalogueOrderAndOpticalRequirements() {
        var recipes = HelioliftRecipe.all();
        assertEquals(64, recipes.size());
        segment(0, Family.SEPARATION, Tier.STANDARD, 1, "refractory_metals", "platinum_group", "rare_earths",
                "naquadah", "superheavy_elements", "exotic_metals");
        segment(6, Family.SMELTING, Tier.STANDARD, 1, "armor");
        segment(7, Family.SMELTING, Tier.AB, 1, "superheavy_alloys", "cosmic_metals", "electronics");
        segment(10, Family.RECONSTRUCTION, Tier.STANDARD, 2, "dwarf_matter", "stellar_refining");
        segment(12, Family.RECONSTRUCTION, Tier.AB, 2, "cosmic_matter", "dense_matter", "spacetime", "primordial_matter");
        segment(16, Family.CONFINEMENT, Tier.O, 4, "stellar_confinement", "chaos", "supercritical_matter", "superconductors");
        segment(20, Family.RING, Tier.O, 8, "spacetime_torrent", "stellar_torrent", "cosmic_torrent");
        segment(23, Family.SEPARATION, Tier.STANDARD, 1, "foundry_metals", "light_alloys", "semiconductors");
        segment(26, Family.SMELTING, Tier.STANDARD, 1, "shell_panels", "heat_shields");
        segment(28, Family.SMELTING, Tier.AB, 1, "orbital_trusses", "dwarf_armor");
        segment(30, Family.RECONSTRUCTION, Tier.STANDARD, 2, "coolant_loop", "matrix_feed");
        segment(32, Family.RECONSTRUCTION, Tier.AB, 2, "coil_feed", "hull_seal");
        segment(34, Family.CONFINEMENT, Tier.O, 4, "stellar_cores", "time_reversal", "chronal_bond");
        segment(37, Family.RING, Tier.O, 8, "phase_torrent", "millennium_torrent", "harvester_torrent");
        segment(40, Family.SEPARATION, Tier.STANDARD, 1, "ion_sort_a", "ion_sort_b", "isotope_a", "isotope_b");
        segment(44, Family.SMELTING, Tier.STANDARD, 1, "ceramics_a", "ceramics_b", "microfab_a", "microfab_b");
        segment(48, Family.RECONSTRUCTION, Tier.STANDARD, 2, "cryogenics_a", "cryogenics_b", "crystal_a", "crystal_b");
        segment(52, Family.SMELTING, Tier.AB, 1, "superconductor_a", "superconductor_b", "photonics_a", "photonics_b");
        segment(56, Family.RECONSTRUCTION, Tier.AB, 2, "gravity_a", "gravity_b", "wormhole_a", "wormhole_b");
        segment(60, Family.CONFINEMENT, Tier.O, 4, "plasma_a", "singularity_a");
        segment(62, Family.RING, Tier.O, 8, "pulsar_a", "cosmogenesis_a");
        var products = recipes.stream().flatMap(r -> r.outputs().stream()).toList();
        assertEquals(232, products.size());
        assertEquals(109, products.stream().filter(Product::fluid).count());
        assertEquals(122, products.stream().map(Product::id).distinct().count());
        assertEquals(51, recipes.stream().filter(r -> r.family() != Family.SEPARATION).count());
        for (var recipe : recipes) {
            assertEquals(1, recipe.outputs().stream().map(Product::fluid).distinct().count(), recipe.id());
            if (recipe.family() != Family.SEPARATION) assertTrue(recipe.outputs().size() <= 4, recipe.id());
        }
        for (var product : products) {
            assertFalse(product.id().startsWith("gt_shanhai:heliolift_"), product.id());
            assertNotEquals("gtceu:grade_16_purified_water", product.id());
        }
        assertNull(HelioliftRecipe.find(null));
        assertNull(HelioliftRecipe.find("ARMOR"));
        assertNull(HelioliftRecipe.find("unknown"));
        assertThrows(UnsupportedOperationException.class, recipes::clear);
    }

    @Test
    void childProcessesReuseExistingMediaWithoutRaisingPerBeamYields() {
        var all = HelioliftRecipe.all();
        var original = all.subList(0, 40);
        var children = all.subList(40, all.size());
        var bundles = new HashSet<Set<String>>();
        var samples = new HashSet<String>();
        for (var recipe : original) {
            var ids = productIds(recipe);
            bundles.add(ids);
            if (recipe.family() != Family.SEPARATION) samples.addAll(ids);
        }
        assertEquals(59, samples.size());
        assertEquals(127, HelioliftIndustry.MEDIA.size());
        assertEquals(52, children.stream().mapToInt(HelioliftRecipe::beams).sum());
        for (var child : children) {
            var ids = productIds(child);
            assertEquals(3, ids.size(), child.id());
            assertTrue(bundles.stream().noneMatch(existing -> existing.containsAll(ids)), child.id());
            bundles.add(ids);
            if (child.family() != Family.SEPARATION) assertTrue(samples.containsAll(ids), child.id());
            for (var product : child.outputs()) {
                long limit = original.stream()
                        .filter(r -> r.family() == child.family() && r.beams() == child.beams()
                                && r.minimum().ordinal() <= child.minimum().ordinal())
                        .flatMap(r -> r.outputs().stream())
                        .filter(p -> p.id().equals(product.id()) && p.fluid() == product.fluid())
                        .mapToLong(Product::amount).max().orElse(0L);
                assertTrue(product.amount() <= limit, child.id() + " " + product.id() + " exceeds " + limit);
            }
        }
    }

    private static Set<String> productIds(HelioliftRecipe recipe) {
        return recipe.outputs().stream().map(Product::id).collect(Collectors.toSet());
    }

    private static void segment(int start, Family family, Tier tier, int beams, String... ids) {
        for (String id : ids) {
            var recipe = HelioliftRecipe.all().get(start++);
            assertEquals(id, recipe.id());
            assertSame(recipe, HelioliftRecipe.find(id));
            assertEquals("gt_shanhai.heliolift.recipe." + id, recipe.translationKey());
            assertEquals(family, recipe.family(), id);
            assertEquals(tier, recipe.minimum(), id);
            assertEquals(beams, recipe.beams(), id);
        }
    }

    @Test
    void invalidAndMutableOutputDefinitionsCannotEnterTheCatalogue() {
        var product = new Product("gtceu:tungsten_dust", false, 1);
        var inputs = new ArrayList<>(List.of(product));
        var recipe = new HelioliftRecipe("test", Family.SEPARATION, Tier.STANDARD, 1, inputs);
        inputs.clear();
        assertEquals(List.of(product), recipe.outputs());
        assertThrows(UnsupportedOperationException.class, recipe.outputs()::clear);
        assertThrows(IllegalArgumentException.class, () -> new Product("dust", false, 1));
        assertThrows(IllegalArgumentException.class, () -> new Product("gtceu:", true, 1));
        assertThrows(IllegalArgumentException.class, () -> new Product("gtceu:Bad", false, 1));
        assertThrows(IllegalArgumentException.class, () -> new Product("gtceu:infinity", true, 0));
        assertThrows(IllegalArgumentException.class, () -> new Product("gtceu:infinity", true, -1));
        assertThrows(IllegalArgumentException.class, () ->
                new HelioliftRecipe("test", Family.SEPARATION, Tier.STANDARD, 1, List.of(product, product)));
        assertThrows(IllegalArgumentException.class, () ->
                new HelioliftRecipe("test", Family.RING, Tier.O, 1, List.of(product)));
        assertThrows(IllegalArgumentException.class, () ->
                new HelioliftRecipe("test", Family.RING, Tier.O, 8, List.of()));
    }

    @Test
    void eachSeparatedMaterialGetsTheFullAmount() {
        dusts("refractory_metals", 16_777_216, "tungsten molybdenum niobium tantalum rhenium hafnium zirconium");
        dusts("platinum_group", 16_777_216, "platinum palladium rhodium ruthenium iridium osmium silver");
        dusts("rare_earths", 8_388_608, "lanthanum cerium praseodymium neodymium samarium europium gadolinium " +
                "terbium dysprosium holmium erbium thulium ytterbium lutetium scandium yttrium promethium");
        dusts("naquadah", 8_388_608, "naquadah enriched_naquadah naquadria trinium");
        dusts("superheavy_elements", 4_194_304, "actinium thorium uranium plutonium americium curium berkelium californium");
        dusts("exotic_metals", 4_194_304, "taranium mithril orichalcum infuscolium vibranium adamantine draconium starmetal");
        dusts("foundry_metals", 16_777_216, "iron copper nickel titanium");
        dusts("light_alloys", 16_777_216, "aluminium magnesium manganese chromium");
        dusts("semiconductors", 8_388_608, "silicon gallium arsenic germanium");
        dusts("ion_sort_a", 16_777_216, "iron nickel palladium");
        dusts("ion_sort_b", 16_777_216, "titanium aluminium magnesium");
        dusts("isotope_a", 8_388_608, "gadolinium samarium enriched_naquadah");
        dusts("isotope_b", 16_777_216, "zirconium niobium iron");
    }

    private static void dusts(String id, long quantity, String metals) {
        var expected = new ArrayList<Product>();
        for (String metal : metals.split(" ")) expected.add(new Product("gtceu:" + metal + "_dust", false, quantity));
        assertEquals(expected, recipe(id).outputs());
    }

    @Test
    void smeltingSeparatesItemAndFluidProducts() {
        assertEquals(Map.of("gtceu:double_tritanium_plate", 1_048_576L, "gtceu:double_neutronium_plate", 524_288L,
                "gtceu:hssg_frame", 524_288L, "gtceu:graphene_plate", 524_288L), totals(false, Map.of("armor", 1)));
        assertEquals(Map.of("gtceu:superheavy_l_alloy_ingot", 4_194_304L, "gtceu:superheavy_h_alloy_ingot", 4_194_304L,
                "gtceu:adamantium_ingot", 4_194_304L, "gtceu:astraltitanium_ingot", 4_194_304L),
                totals(false, Map.of("superheavy_alloys", 1)));
        assertEquals(Map.of("gtceu:cosmicneutronium_ingot", 2_097_152L, "gtceu:neutronium_ingot", 2_097_152L,
                "gtceu:draconiumawakened_ingot", 2_097_152L, "gtceu:starmetal_ingot", 2_097_152L),
                totals(false, Map.of("cosmic_metals", 1)));
        assertEquals(Map.of("gtceu:quantum_dots", 65_536_000L, "gtceu:super_mutated_living_solder", 65_536_000L,
                "gtceu:indalloy_140", 65_536_000L, "gtceu:euv_photoresist", 65_536_000L),
                totals(true, Map.of("electronics", 1)));
    }

    // Fluid demands below follow GTLAdditions 3.6.9Custom-fix1. Components and other inputs are still external.
    @Test
    void oneDwarfGroupSuppliesTheSuperParallelHatch() {
        assertEquals(Map.of("gtceu:white_dwarf_mtter", 65_536_000L, "gtceu:black_dwarf_mtter", 65_536_000L,
                "gtceu:spacetime", 6_553_600L, "gtceu:transcendentmetal", 6_553_600L),
                totals(true, Map.of("dwarf_matter", 1)));
    }

    @Test
    void recursiveReverseArrayNeedsExternalMiracleAndKeepsBothByproducts() {
        assertEquals(Map.of("gtceu:cosmic_element", 14_400_000_000L, "gtceu:raw_star_matter_plasma", 1_638_400_000L,
                "gtladditions:proto_halkonite", 144_000_000L, "gtceu:cosmicneutronium", 576_000_000L,
                "gtceu:liquid_degenerate_rhenium", 144_000_000L),
                totals(true, Map.of("cosmic_matter", 10, "dense_matter", 2)));
    }

    @Test
    void twoConfinementProductsSupplyAllFourHeliophaseLeylineCrystallizerFluids() {
        assertEquals(Map.of("gtceu:magnetohydrodynamicallyconstrainedstarmatter", 14_745_600_000L,
                "gtceu:transcendentmetal", 14_745_600_000L, "gtceu:chaos", 20_480_000_000L,
                "gtladditions:phonon_medium", 6_400_000_000L),
                totals(true, Map.of("stellar_confinement", 8, "chaos", 16)));
    }

    @Test
    void stargateCrystalBaseReachesBothFluidTargetsInFiftyThreeWaves() {
        var tariff = HelioliftTariff.of(Tier.O);
        int parallel = tariff.getSlots() / recipe("spacetime_torrent").beams();
        assertEquals(12, parallel);
        int waves = Math.ceilDiv(625, parallel);
        assertEquals(53, waves);
        assertEquals(1, 625 % parallel);
        assertEquals(636 * 20, waves * HelioliftTariff.DURATION);
        assertEquals(Map.of("gtceu:transcendentmetal", 10_000_000_000_000L,
                "gtceu:cosmic_superconductor", 5_760_000_000_000L),
                totals(true, Map.of("spacetime_torrent", 625)));
    }

    @Test
    void otherReconstructionConfinementAndRingOutputsUseExactLongAmounts() {
        assertEquals(Map.of("gtceu:raw_star_matter_plasma", 268_435_456L, "gtceu:heavy_lepton_mixture", 134_217_728L),
                totals(true, Map.of("stellar_refining", 1)));
        assertEquals(Map.of("gtceu:spacetime", 288_000_000L, "gtceu:spatialfluid", 288_000_000L,
                "gtceu:temporalfluid", 288_000_000L, "gtceu:transcendentmetal", 288_000_000L),
                totals(true, Map.of("spacetime", 1)));
        assertEquals(Map.of("gtceu:primordialmatter", 576_000_000L, "gtceu:infinity", 576_000_000L,
                "gtceu:shirabon", 144_000_000L), totals(true, Map.of("primordial_matter", 1)));
        assertEquals(Map.of("gtceu:magmatter", 288_000_000L, "gtceu:eternity", 288_000_000L,
                "gtceu:primordialmatter", 1_152_000_000L), totals(true, Map.of("supercritical_matter", 1)));
        assertEquals(Map.of("gtceu:cosmic_superconductor", 921_600_000L, "gtladditions:phonon_crystal_solution", 460_800_000L),
                totals(true, Map.of("superconductors", 1)));
        assertEquals(Map.of("gtceu:magnetohydrodynamicallyconstrainedstarmatter", 16_000_000_000L,
                "gtceu:raw_star_matter_plasma", 32_000_000_000L), totals(true, Map.of("stellar_torrent", 1)));
        assertEquals(Map.of("gtceu:cosmic_element", 32_000_000_000L, "gtceu:primordialmatter", 16_000_000_000L,
                "gtceu:infinity", 8_000_000_000L), totals(true, Map.of("cosmic_torrent", 1)));
    }

    private static HelioliftRecipe recipe(String id) {
        var recipe = HelioliftRecipe.find(id);
        assertNotNull(recipe, id);
        return recipe;
    }

    private static Map<String, Long> totals(boolean fluid, Map<String, Integer> groups) {
        var totals = new HashMap<String, Long>();
        groups.forEach((id, count) -> {
            for (var output : recipe(id).outputs()) {
                assertEquals(fluid, output.fluid(), output.id());
                totals.merge(output.id(), Math.multiplyExact(output.amount(), count), Math::addExact);
            }
        });
        return totals;
    }
}
