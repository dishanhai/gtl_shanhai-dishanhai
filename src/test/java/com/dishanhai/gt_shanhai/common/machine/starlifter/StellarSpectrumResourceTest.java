package com.dishanhai.gt_shanhai.common.machine.starlifter;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StellarSpectrumResourceTest {
    private static final Path DATA = Path.of("src/main/resources/data");
    private static final Path SPECTRUM = DATA.resolve(
            "gt_shanhai/recipes/stellar_deconstruction/plasma/heavy_quark_degenerate_matter.json");
    private static final String TYPE = "gtceu:stellar_plasma_spectroscopy";

    private static JsonObject spectrum() throws IOException {
        return JsonParser.parseString(Files.readString(SPECTRUM)).getAsJsonObject();
    }

    @Test
    void onlyTheStableIdRegistersSpectroscopy() throws IOException {
        var found = new ArrayList<Path>();
        try (var namespaces = Files.list(DATA)) {
            for (var recipes : namespaces.map(path -> path.resolve("recipes")).filter(Files::isDirectory).toList()) {
                try (var paths = Files.walk(recipes)) {
                    for (var path : paths.filter(p -> p.toString().endsWith(".json")).toList()) {
                        String json = Files.readString(path);
                        if (json.contains(TYPE) && TYPE.equals(JsonParser.parseString(json)
                                .getAsJsonObject().get("type").getAsString())) {
                            found.add(path);
                        }
                    }
                }
            }
        }
        assertEquals(List.of(SPECTRUM), found);
        assertEquals("gt_shanhai.stellar_deconstruction.plasma_spectrum",
                spectrum().getAsJsonObject("data").get("channel").getAsString());
    }

    @Test
    void fullSpectrumConsumesChargesAndBothFluidsWithoutCircuitOrWater() throws IOException {
        var recipe = spectrum();
        assertEquals(480, recipe.get("duration").getAsInt());
        assertEquals(JsonParser.parseString("""
                {"eu":[{"content":4026531840}]}
                """), recipe.get("tickInputs"));
        assertEquals(JsonParser.parseString("""
                {
                  "item": [{"content": {"type":"gtceu:sized", "count":16,
                    "ingredient":{"item":"kubejs:quantum_chromodynamic_charge"}}}],
                  "fluid": [
                    {"content":{"amount":640000,"value":[{"fluid":"gtceu:raw_star_matter_plasma"}]}},
                    {"content":{"amount":640000,"value":[{"fluid":"gtceu:spacetime"}]}}
                  ]
                }
                """), recipe.get("inputs"));
    }

    @Test
    void fullSpectrumPreservesAllYieldsInStageOrderIncludingRawStarMatter() throws IOException {
        var outputs = spectrum().getAsJsonObject("outputs");
        assertEquals(Set.of("fluid"), outputs.keySet());
        var fluids = outputs.getAsJsonArray("fluid");
        assertEquals(35, fluids.size());
        assertEquals(fluids.size(), StellarPlasmaSpectrum.ENTRIES.size());
        var seen = new HashSet<String>();
        for (int i = 0; i < fluids.size(); i++) {
            var entry = StellarPlasmaSpectrum.ENTRIES.get(i);
            var slot = fluids.get(i).getAsJsonObject();
            assertEquals(Set.of("content"), slot.keySet());
            var content = slot.getAsJsonObject("content");
            var values = content.getAsJsonArray("value");
            assertEquals(1, values.size());
            var id = values.get(0).getAsJsonObject().get("fluid").getAsString();
            assertEquals(entry.fluid().toString(), id);
            assertTrue(seen.add(id), id);
            int amount = switch (entry.stage()) {
                case 4 -> 819_200;
                case 8 -> 409_600;
                case 13 -> 204_800;
                case 14 -> 102_400;
                default -> throw new AssertionError(entry);
            };
            assertEquals(amount, content.get("amount").getAsInt(), id);
        }
        assertTrue(seen.contains("gtceu:raw_star_matter_plasma"));
    }
}
