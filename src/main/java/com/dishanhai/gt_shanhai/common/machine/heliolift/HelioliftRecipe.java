package com.dishanhai.gt_shanhai.common.machine.heliolift;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Ordered Heliolift catalogue. Each output is for one group, before parallelism. */
public record HelioliftRecipe(String id, Family family, Tier minimum, int beams, List<Product> outputs) {
    public enum Family {
        SEPARATION(1), SMELTING(1), RECONSTRUCTION(2), CONFINEMENT(4), RING(8);

        private final int beams;

        Family(int beams) { this.beams = beams; }
    }

    /** Registry IDs include the namespace. Amounts are item counts or millibuckets. */
    public record Product(String id, boolean fluid, long amount) {
        public Product {
            if (amount <= 0 || id.indexOf(':') <= 0 || id.endsWith(":") || ResourceLocation.tryParse(id) == null)
                throw new IllegalArgumentException("Invalid Heliolift product " + id);
        }
    }

    public HelioliftRecipe {
        Objects.requireNonNull(minimum);
        outputs = List.copyOf(outputs);
        if (!id.matches("[a-z][a-z0-9_]*") || beams != family.beams || outputs.isEmpty()
                || outputs.stream().map(Product::id).distinct().count() != outputs.size())
            throw new IllegalArgumentException("Invalid Heliolift recipe " + id);
    }

    private static HelioliftRecipe separate(String id, long amount, String... materials) {
        return new HelioliftRecipe(id, Family.SEPARATION, Tier.STANDARD, Family.SEPARATION.beams,
                Arrays.stream(materials).map(name -> item("gtceu:" + name + "_dust", amount)).toList());
    }

    private static HelioliftRecipe recipe(String id, Family family, Tier tier, Product... products) {
        return new HelioliftRecipe(id, family, tier, family.beams, List.of(products));
    }

    private static Product item(String id, long count) { return new Product(id, false, count); }
    private static Product fluid(String id, long mb) { return new Product(id, true, mb); }

    private static final List<HelioliftRecipe> ALL = List.of(
            separate("refractory_metals", 1L << 24,
                    "tungsten", "molybdenum", "niobium", "tantalum", "rhenium", "hafnium", "zirconium"),
            separate("platinum_group", 1L << 24,
                    "platinum", "palladium", "rhodium", "ruthenium", "iridium", "osmium", "silver"),
            separate("rare_earths", 1L << 23,
                    "lanthanum", "cerium", "praseodymium", "neodymium", "samarium", "europium",
                    "gadolinium", "terbium", "dysprosium", "holmium", "erbium", "thulium",
                    "ytterbium", "lutetium", "scandium", "yttrium", "promethium"),
            separate("naquadah", 1L << 23, "naquadah", "enriched_naquadah", "naquadria", "trinium"),
            separate("superheavy_elements", 1L << 22,
                    "actinium", "thorium", "uranium", "plutonium", "americium", "curium", "berkelium", "californium"),
            separate("exotic_metals", 1L << 22,
                    "taranium", "mithril", "orichalcum", "infuscolium", "vibranium", "adamantine", "draconium", "starmetal"),

            recipe("armor", Family.SMELTING, Tier.STANDARD,
                    item("gtceu:double_tritanium_plate", 1_048_576L),
                    item("gtceu:double_neutronium_plate", 524_288L),
                    item("gtceu:hssg_frame", 524_288L),
                    item("gtceu:graphene_plate", 524_288L)),
            recipe("superheavy_alloys", Family.SMELTING, Tier.AB,
                    item("gtceu:superheavy_l_alloy_ingot", 1L << 22),
                    item("gtceu:superheavy_h_alloy_ingot", 1L << 22),
                    item("gtceu:adamantium_ingot", 1L << 22),
                    item("gtceu:astraltitanium_ingot", 1L << 22)),
            recipe("cosmic_metals", Family.SMELTING, Tier.AB,
                    item("gtceu:cosmicneutronium_ingot", 1L << 21),
                    item("gtceu:neutronium_ingot", 1L << 21),
                    item("gtceu:draconiumawakened_ingot", 1L << 21),
                    item("gtceu:starmetal_ingot", 1L << 21)),
            recipe("electronics", Family.SMELTING, Tier.AB,
                    fluid("gtceu:quantum_dots", 65_536_000L),
                    fluid("gtceu:super_mutated_living_solder", 65_536_000L),
                    fluid("gtceu:indalloy_140", 65_536_000L),
                    fluid("gtceu:euv_photoresist", 65_536_000L)),

            // GTLCore registers both dwarf materials with the spelling "mtter".
            recipe("dwarf_matter", Family.RECONSTRUCTION, Tier.STANDARD,
                    fluid("gtceu:white_dwarf_mtter", 65_536_000L),
                    fluid("gtceu:black_dwarf_mtter", 65_536_000L),
                    fluid("gtceu:spacetime", 6_553_600L),
                    fluid("gtceu:transcendentmetal", 6_553_600L)),
            recipe("stellar_refining", Family.RECONSTRUCTION, Tier.STANDARD,
                    fluid("gtceu:raw_star_matter_plasma", 1L << 28),
                    fluid("gtceu:heavy_lepton_mixture", 1L << 27)),
            recipe("cosmic_matter", Family.RECONSTRUCTION, Tier.AB,
                    fluid("gtceu:cosmic_element", 1_440_000_000L),
                    fluid("gtceu:raw_star_matter_plasma", 163_840_000L)),
            recipe("dense_matter", Family.RECONSTRUCTION, Tier.AB,
                    fluid("gtladditions:proto_halkonite", 72_000_000L),
                    fluid("gtceu:cosmicneutronium", 288_000_000L),
                    fluid("gtceu:liquid_degenerate_rhenium", 72_000_000L)),
            recipe("spacetime", Family.RECONSTRUCTION, Tier.AB,
                    fluid("gtceu:spacetime", 288_000_000L),
                    fluid("gtceu:spatialfluid", 288_000_000L),
                    fluid("gtceu:temporalfluid", 288_000_000L),
                    fluid("gtceu:transcendentmetal", 288_000_000L)),
            recipe("primordial_matter", Family.RECONSTRUCTION, Tier.AB,
                    fluid("gtceu:primordialmatter", 576_000_000L),
                    fluid("gtceu:infinity", 576_000_000L),
                    fluid("gtceu:shirabon", 144_000_000L)),

            recipe("stellar_confinement", Family.CONFINEMENT, Tier.O,
                    fluid("gtceu:magnetohydrodynamicallyconstrainedstarmatter", 1_843_200_000L),
                    fluid("gtceu:transcendentmetal", 1_843_200_000L)),
            recipe("chaos", Family.CONFINEMENT, Tier.O,
                    fluid("gtceu:chaos", 1_280_000_000L),
                    fluid("gtladditions:phonon_medium", 400_000_000L)),
            recipe("supercritical_matter", Family.CONFINEMENT, Tier.O,
                    fluid("gtceu:magmatter", 288_000_000L),
                    fluid("gtceu:eternity", 288_000_000L),
                    fluid("gtceu:primordialmatter", 1_152_000_000L)),
            recipe("superconductors", Family.CONFINEMENT, Tier.O,
                    fluid("gtceu:cosmic_superconductor", 921_600_000L),
                    fluid("gtladditions:phonon_crystal_solution", 460_800_000L)),

            recipe("spacetime_torrent", Family.RING, Tier.O,
                    fluid("gtceu:transcendentmetal", 16_000_000_000L),
                    fluid("gtceu:cosmic_superconductor", 9_216_000_000L)),
            recipe("stellar_torrent", Family.RING, Tier.O,
                    fluid("gtceu:magnetohydrodynamicallyconstrainedstarmatter", 16_000_000_000L),
                    fluid("gtceu:raw_star_matter_plasma", 32_000_000_000L)),
            recipe("cosmic_torrent", Family.RING, Tier.O,
                    fluid("gtceu:cosmic_element", 32_000_000_000L),
                    fluid("gtceu:primordialmatter", 16_000_000_000L),
                    fluid("gtceu:infinity", 8_000_000_000L)),

            // Append new processes after the original 23 to keep the established catalogue order.
            separate("foundry_metals", 1L << 24, "iron", "copper", "nickel", "titanium"),
            separate("light_alloys", 1L << 24, "aluminium", "magnesium", "manganese", "chromium"),
            separate("semiconductors", 1L << 23, "silicon", "gallium", "arsenic", "germanium"),

            recipe("shell_panels", Family.SMELTING, Tier.STANDARD,
                    item("gtceu:titanium_plate", 16_384L),
                    item("gtceu:nickel_plate", 8_192L),
                    item("gtceu:copper_plate", 8_192L)),
            recipe("heat_shields", Family.SMELTING, Tier.STANDARD,
                    item("gtceu:tungsten_carbide_plate", 4_096L),
                    item("gtceu:niobium_titanium_plate", 4_096L),
                    item("gtceu:carbon_fiber_plate", 16_384L)),
            // Scale construction inputs by the number of assembly runs supplied by a single group.
            recipe("orbital_trusses", Family.SMELTING, Tier.AB,
                    item("gtceu:astraltitanium_frame", 32 * 4_096L),
                    item("gtceu:orichalcum_ring", 64 * 4_096L),
                    item("gtceu:orichalcum_gear", 64 * 4_096L)),
            recipe("dwarf_armor", Family.SMELTING, Tier.AB,
                    item("gtceu:double_black_dwarf_mtter_plate", 8 * 8_192L),
                    item("gtceu:double_white_dwarf_mtter_plate", 8 * 8_192L),
                    item("gtceu:infinity_frame", 4 * 8_192L)),

            recipe("coolant_loop", Family.RECONSTRUCTION, Tier.STANDARD,
                    fluid("gtceu:liquid_helium", 128_000 * 1_024L),
                    fluid("gtceu:sodium_potassium", 32_000 * 1_024L),
                    fluid("gtceu:trinium", 9_216 * 1_024L)),
            recipe("matrix_feed", Family.RECONSTRUCTION, Tier.STANDARD,
                    fluid("gtceu:crystalmatrix", 9_216 * 1_024L),
                    fluid("gtceu:mutated_living_solder", 2_304 * 1_024L),
                    fluid("gtceu:uu_matter", 64_000 * 1_024L)),
            recipe("coil_feed", Family.RECONSTRUCTION, Tier.AB,
                    fluid("gtceu:infinity", 147_456 * 1_024L),
                    fluid("gtceu:trinium", 147_456 * 1_024L),
                    fluid("gtceu:super_mutated_living_solder", 36_864 * 1_024L),
                    fluid("gtceu:liquid_helium", 512_000 * 1_024L)),
            recipe("hull_seal", Family.RECONSTRUCTION, Tier.AB,
                    fluid("gtceu:indalloy_140", 9_216 * 4_096L),
                    fluid("gtceu:polybenzimidazole", 18_432 * 4_096L)),

            recipe("stellar_cores", Family.CONFINEMENT, Tier.O,
                    fluid("gtceu:raw_star_matter_plasma", 4_096 * 262_144L),
                    fluid("gtceu:magnetohydrodynamicallyconstrainedstarmatter", 2_304 * 262_144L),
                    fluid("gtceu:super_mutated_living_solder", 2_304 * 262_144L)),
            recipe("time_reversal", Family.CONFINEMENT, Tier.O,
                    fluid("gtceu:temporalfluid", 46_080_000 * 16L),
                    fluid("gtceu:primordialmatter", 46_080_000 * 16L),
                    fluid("gtceu:magnetohydrodynamicallyconstrainedstarmatter", 46_080_000 * 16L),
                    fluid("gtceu:chaos", 46_080_000 * 16L)),
            recipe("chronal_bond", Family.CONFINEMENT, Tier.O,
                    fluid("gtceu:spacetime", 576 * 524_288L),
                    fluid("gtceu:spatialfluid", 2_000 * 524_288L),
                    fluid("gtceu:temporalfluid", 2_000 * 524_288L),
                    fluid("gtceu:super_mutated_living_solder", 1_152 * 524_288L)),

            recipe("phase_torrent", Family.RING, Tier.O,
                    fluid("gtceu:raw_star_matter_plasma", 6_911_413 * 512L),
                    fluid("gtceu:starmetal_plasma", 18_597_326 * 512L),
                    fluid("gtceu:starmetal", 12_163_694 * 512L),
                    fluid("gtceu:super_mutated_living_solder", 36_174_061 * 512L)),
            recipe("millennium_torrent", Family.RING, Tier.O,
                    fluid("gtceu:spatialfluid", 64_000 * 262_144L),
                    fluid("gtceu:temporalfluid", 64_000 * 262_144L),
                    fluid("gtceu:super_mutated_living_solder", 36_864 * 262_144L),
                    fluid("gtceu:raw_star_matter_plasma", 32_000 * 262_144L)),
            recipe("harvester_torrent", Family.RING, Tier.O,
                    fluid("gtceu:spacetime", 576 * 4_194_304L),
                    fluid("gtceu:spatialfluid", 2_000 * 4_194_304L),
                    fluid("gtceu:temporalfluid", 2_000 * 4_194_304L),
                    fluid("gtceu:magnetohydrodynamicallyconstrainedstarmatter", 4_000 * 4_194_304L)),

            separate("ion_sort_a", 1L << 24, "iron", "nickel", "palladium"),
            separate("ion_sort_b", 1L << 24, "titanium", "aluminium", "magnesium"),
            separate("isotope_a", 1L << 23, "gadolinium", "samarium", "enriched_naquadah"),
            separate("isotope_b", 1L << 24, "zirconium", "niobium", "iron"),

            recipe("ceramics_a", Family.SMELTING, Tier.STANDARD,
                    item("gtceu:tungsten_carbide_plate", 32 * 128L),
                    item("gtceu:niobium_titanium_plate", 16 * 128L),
                    item("gtceu:double_tritanium_plate", 8 * 128L)),
            recipe("ceramics_b", Family.SMELTING, Tier.STANDARD,
                    item("gtceu:carbon_fiber_plate", 32 * 512L),
                    item("gtceu:titanium_plate", 16 * 512L),
                    item("gtceu:double_neutronium_plate", 8 * 512L)),
            recipe("microfab_a", Family.SMELTING, Tier.STANDARD,
                    item("gtceu:copper_plate", 16 * 512L),
                    item("gtceu:carbon_fiber_plate", 8 * 512L),
                    item("gtceu:double_neutronium_plate", 8 * 512L)),
            recipe("microfab_b", Family.SMELTING, Tier.STANDARD,
                    item("gtceu:copper_plate", 32 * 256L),
                    item("gtceu:titanium_plate", 16 * 256L),
                    item("gtceu:double_tritanium_plate", 8 * 256L)),

            recipe("cryogenics_a", Family.RECONSTRUCTION, Tier.STANDARD,
                    fluid("gtceu:liquid_helium", 128_000 * 1_024L),
                    fluid("gtceu:sodium_potassium", 32_000 * 1_024L),
                    fluid("gtceu:crystalmatrix", 9_216 * 1_024L)),
            recipe("cryogenics_b", Family.RECONSTRUCTION, Tier.STANDARD,
                    fluid("gtceu:liquid_helium", 128_000 * 1_024L),
                    fluid("gtceu:trinium", 9_216 * 1_024L),
                    fluid("gtceu:mutated_living_solder", 2_304 * 1_024L)),
            recipe("crystal_a", Family.RECONSTRUCTION, Tier.STANDARD,
                    fluid("gtceu:spacetime", 10_000 * 512L),
                    fluid("gtceu:uu_matter", 10_000 * 512L),
                    fluid("gtceu:crystalmatrix", 9_216 * 512L)),
            recipe("crystal_b", Family.RECONSTRUCTION, Tier.STANDARD,
                    fluid("gtceu:trinium", 2_304 * 4_096L),
                    fluid("gtceu:spacetime", 576 * 4_096L),
                    fluid("gtceu:mutated_living_solder", 576 * 4_096L)),

            recipe("superconductor_a", Family.SMELTING, Tier.AB,
                    item("gtceu:astraltitanium_frame", 4 * 512L),
                    item("gtceu:orichalcum_ring", 16 * 512L),
                    item("gtceu:niobium_titanium_plate", 8 * 512L)),
            recipe("superconductor_b", Family.SMELTING, Tier.AB,
                    item("gtceu:orichalcum_ring", 8 * 256L),
                    item("gtceu:nickel_plate", 32 * 256L),
                    item("gtceu:titanium_plate", 16 * 256L)),
            recipe("photonics_a", Family.SMELTING, Tier.AB,
                    item("gtceu:astraltitanium_frame", 8 * 256L),
                    item("gtceu:titanium_plate", 32 * 256L),
                    item("gtceu:tungsten_carbide_plate", 16 * 256L)),
            recipe("photonics_b", Family.SMELTING, Tier.AB,
                    item("gtceu:orichalcum_ring", 8 * 256L),
                    item("gtceu:carbon_fiber_plate", 16 * 256L),
                    item("gtceu:copper_plate", 32 * 256L)),

            recipe("gravity_a", Family.RECONSTRUCTION, Tier.AB,
                    fluid("gtceu:white_dwarf_mtter", 576 * 65_536L),
                    fluid("gtceu:black_dwarf_mtter", 576 * 65_536L),
                    fluid("gtceu:primordialmatter", 500 * 65_536L)),
            recipe("gravity_b", Family.RECONSTRUCTION, Tier.AB,
                    fluid("gtceu:infinity", 10_000 * 32L),
                    fluid("gtceu:liquid_degenerate_rhenium", 480_000 * 32L),
                    fluid("gtceu:super_mutated_living_solder", 860_000 * 32L)),
            recipe("wormhole_a", Family.RECONSTRUCTION, Tier.AB,
                    fluid("gtceu:infinity", 100_000 * 512L),
                    fluid("gtceu:spacetime", 100_000 * 512L),
                    fluid("gtceu:uu_matter", 100_000 * 512L)),
            recipe("wormhole_b", Family.RECONSTRUCTION, Tier.AB,
                    fluid("gtceu:infinity", 2_140_000 * 128L),
                    fluid("gtceu:spacetime", 2_140_000 * 128L),
                    fluid("gtceu:spatialfluid", 2_140_000 * 128L)),

            recipe("plasma_a", Family.CONFINEMENT, Tier.O,
                    fluid("gtceu:spacetime", 144 * 2_097_152L),
                    fluid("gtceu:raw_star_matter_plasma", 288 * 2_097_152L),
                    fluid("gtceu:super_mutated_living_solder", 288 * 2_097_152L)),
            recipe("singularity_a", Family.CONFINEMENT, Tier.O,
                    fluid("gtceu:magmatter", 2_140_000 * 128L),
                    fluid("gtceu:spacetime", 2_140_000 * 128L),
                    fluid("gtceu:spatialfluid", 2_140_000 * 128L)),

            recipe("pulsar_a", Family.RING, Tier.O,
                    fluid("gtceu:spacetime", 1_000 * 2_097_152L),
                    fluid("gtceu:super_mutated_living_solder", 244 * 2_097_152L),
                    fluid("gtceu:magnetohydrodynamicallyconstrainedstarmatter", 144 * 2_097_152L)),
            recipe("cosmogenesis_a", Family.RING, Tier.O,
                    fluid("gtceu:infinity", 1_000 * 2_097_152L),
                    fluid("gtceu:spacetime", 1_000 * 2_097_152L),
                    fluid("gtceu:magnetohydrodynamicallyconstrainedstarmatter", 1_000 * 2_097_152L)));

    private static final Map<String, HelioliftRecipe> BY_ID = ALL.stream()
            .collect(Collectors.toUnmodifiableMap(HelioliftRecipe::id, Function.identity()));

    public static List<HelioliftRecipe> all() { return ALL; }

    public static @Nullable HelioliftRecipe find(String id) {
        return id == null ? null : BY_ID.get(id);
    }

    public String translationKey() { return "gt_shanhai.heliolift.recipe." + id; }
}
