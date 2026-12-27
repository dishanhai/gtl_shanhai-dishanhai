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
                    fluid("gtceu:infinity", 8_000_000_000L)));

    private static final Map<String, HelioliftRecipe> BY_ID = ALL.stream()
            .collect(Collectors.toUnmodifiableMap(HelioliftRecipe::id, Function.identity()));

    public static List<HelioliftRecipe> all() { return ALL; }

    public static @Nullable HelioliftRecipe find(String id) {
        return id == null ? null : BY_ID.get(id);
    }

    public String translationKey() { return "gt_shanhai.heliolift.recipe." + id; }
}
