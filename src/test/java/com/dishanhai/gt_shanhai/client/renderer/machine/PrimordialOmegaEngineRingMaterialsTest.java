package com.dishanhai.gt_shanhai.client.renderer.machine;

import com.dishanhai.gt_shanhai.client.ShanhaiRingHelper;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class PrimordialOmegaEngineRingMaterialsTest {
    @Test
    void animatedCellsMatchTheCorrespondingPhysicalRingBlocks() throws Exception {
        var host = JsonParser.parseString(Files.readString(Path.of(
                "src/main/resources/assets/gt_shanhai/multiblock/primordial_omega_engine.json")))
                .getAsJsonObject().getAsJsonArray("aisles");
        var hostMaterials = Map.of('B', "bronze_machine_casing", 'C', "bronze_pipe_casing",
                'D', "firebricks", 'E', "industrial_steam_casing", 'F', "coke_oven_bricks",
                'G', "bronze_pipe_casing", 'H', "firebricks", 'I', "bronze_pipe_casing",
                'K', "bronze_brick_casing");
        int cells = 0;
        for (String[][] ring : ShanhaiRingHelper.ringPatterns()) {
            int center = ring.length == 94 ? 124 : 123;
            for (int d = 0; d < ring.length; d++) {
                var layer = host.get(center + d - ring.length / 2).getAsJsonArray();
                for (int y = 0; y < ring[d].length; y++) {
                    String row = ring[d][y];
                    String actual = layer.get(14 + y - ring[d].length / 2).getAsString();
                    for (int x = 0; x < row.length(); x++) {
                        char symbol = row.charAt(x);
                        if (symbol == ' ') continue;
                        char physical = actual.charAt(63 + x - row.length() / 2);
                        assertTrue(hostMaterials.containsKey(physical), () -> "not a host ring: " + physical);
                        assertEquals(hostMaterials.get(physical), PrimordialRingMaterials.BY_CELL.get(symbol),
                                () -> "BIN " + symbol + ", host " + physical);
                        cells++;
                    }
                }
            }
        }
        assertEquals(18334, cells);
    }
}
