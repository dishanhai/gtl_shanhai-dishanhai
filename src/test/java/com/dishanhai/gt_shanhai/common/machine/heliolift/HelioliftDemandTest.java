package com.dishanhai.gt_shanhai.common.machine.heliolift;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftRecipe.Product;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class HelioliftDemandTest {
    private static final Path RECIPES = Path.of("src/main/resources/data/gt_shanhai/recipes");
    private static final String LINE = "suprachronal_assembly_line/";

    @ParameterizedTest
    @CsvSource({
            "coolant_loop, 1024, qft/heliolift_stabilizer",
            "matrix_feed, 1024, precision_assembler/heliolift_matrix",
            "coil_feed, 1024, " + LINE + "heliolift_coil",
            "hull_seal, 4096, " + LINE + "millennium_stars/millennium_armor",
            "stellar_cores, 262144, " + LINE + "millennium_stars/millennium_core",
            "time_reversal, 16, " + LINE + "advanced/suprachronal_assembly_line_time_reversal_protocol",
            "chronal_bond, 524288, " + LINE + "guixu_millennium_module",
            "chronal_bond, 524288, " + LINE + "guixu_star_lifting_module",
            "phase_torrent, 512, " + LINE + "aetherophasic/aetherophasic_engine_preview",
            "millennium_torrent, 262144, " + LINE + "millennium_stars/millennium_stars",
            "harvester_torrent, 4194304, assembly_line/eye_of_harmony_star_lifter"
    })
    void oneGroupMatchesTheEntireDownstreamFluidBill(String id, long runs, String consumer) throws IOException {
        var inputs = inputs(consumer);
        assertFalse(inputs.getAsJsonArray("item").isEmpty(), consumer);
        var expected = new HashMap<String, Long>();
        for (var entry : inputs.getAsJsonArray("fluid")) {
            var content = entry.getAsJsonObject().getAsJsonObject("content");
            var fluids = content.getAsJsonArray("value");
            assertEquals(1, fluids.size(), consumer);
            var fluid = fluids.get(0).getAsJsonObject().get("fluid").getAsString();
            expected.merge(fluid, Math.multiplyExact(content.get("amount").getAsLong(), runs), Math::addExact);
        }
        var outputs = outputs(id);
        assertEquals(expected.size(), outputs.size());
        for (var product : outputs) {
            assertTrue(product.fluid(), id);
            assertEquals(expected.get(product.id()), product.amount(), product.id());
        }
    }

    @Test
    void orbitalAndDwarfKitsSupplyOnlyTheSpecifiedConstructionParts() throws IOException {
        parts("orbital_trusses", "millennium_stars/millennium_joint", 4_096,
                Set.of("gtceu:astraltitanium_frame", "gtceu:orichalcum_ring", "gtceu:orichalcum_gear"));
        for (var consumer : List.of("guixu_millennium_module", "guixu_star_lifting_module")) {
            parts("dwarf_armor", consumer, 8_192, Set.of("gtceu:double_black_dwarf_mtter_plate",
                    "gtceu:double_white_dwarf_mtter_plate", "gtceu:infinity_frame"));
        }
    }

    private static void parts(String id, String consumer, long runs, Set<String> required) throws IOException {
        var parts = new HashMap<String, Long>();
        for (var entry : inputs(LINE + consumer).getAsJsonArray("item")) {
            var content = entry.getAsJsonObject().getAsJsonObject("content");
            var ingredient = content.getAsJsonObject("ingredient");
            if (!ingredient.has("item")) continue;
            String part = ingredient.get("item").getAsString();
            if (required.contains(part)) {
                var count = content.get(content.has("actualAmount") ? "actualAmount" : "count").getAsLong();
                parts.merge(part, Math.multiplyExact(runs, count), Math::addExact);
            }
        }
        assertEquals(required, parts.keySet(), consumer);
        assertEquals(required.size(), outputs(id).size(), id);
        for (var part : outputs(id)) {
            assertFalse(part.fluid(), id);
            assertEquals(parts.get(part.id()), part.amount(), part.id());
        }
    }

    @Test
    void shellMetalAndInsulationSupplyDistinctPlateSets() {
        assertEquals(List.of(new Product("gtceu:titanium_plate", false, 16_384),
                new Product("gtceu:nickel_plate", false, 8_192),
                new Product("gtceu:copper_plate", false, 8_192)), outputs("shell_panels"));
        assertEquals(List.of(new Product("gtceu:tungsten_carbide_plate", false, 4_096),
                new Product("gtceu:niobium_titanium_plate", false, 4_096),
                new Product("gtceu:carbon_fiber_plate", false, 16_384)), outputs("heat_shields"));
    }

    private static JsonObject inputs(String name) throws IOException {
        return JsonParser.parseString(Files.readString(RECIPES.resolve(name + ".json")))
                .getAsJsonObject().getAsJsonObject("inputs");
    }

    private static List<Product> outputs(String id) {
        var process = HelioliftRecipe.find(id);
        assertNotNull(process, id);
        return process.outputs();
    }
}
