package com.dishanhai.gt_shanhai.common.machine.heliolift;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Beam;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier;
import com.google.gson.JsonParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.zip.CRC32;

import static org.junit.jupiter.api.Assertions.*;

class HelioliftLayoutTest {
    @ParameterizedTest
    @EnumSource(Tier.class)
    void firstAndLastSolidLayersFitTheActualDimension(Tier tier) {
        var layout = HelioliftLayout.of(tier);
        int bottom = layout.y(0), top = layout.y(layout.size() - 1);
        assertEquals(top - bottom + 1, tier.height());
        assertEquals(-64, tier.minCenterY(-64) + bottom);
        assertEquals(319, tier.maxCenterY(320) + top);
        assertEquals(64, tier.minCenterY(64) + bottom);
        assertEquals(tier.minCenterY(0), tier.maxCenterY(top - bottom + 1));
        assertTrue(tier.minCenterY(0) > tier.maxCenterY(top - bottom));
        assertEquals(-1, layout.find(layout.anchor().offset(256, 0, 0)));
        assertEquals(-1, layout.find(layout.anchor().offset(0, -256, 0)));
        assertEquals(-1, layout.find(layout.anchor().offset(0, 0, 256)));
    }

    @ParameterizedTest
    @EnumSource(Tier.class)
    void allCoordinatesMaterialsAndPanelVariantsMatchTheLiteBlueprint(Tier tier) throws IOException {
        var layout = HelioliftLayout.of(tier);
        assertSame(layout, HelioliftLayout.of(tier));
        assertEquals(tier, layout.tier());
        assertEquals(switch (tier) {
            case STANDARD -> 29130;
            case AB -> 45141;
            case O -> 60662;
        }, layout.size());

        // Same logical row checksum as tools/heliolift/layout.py, independent of compression and palette order.
        var crc = new CRC32();
        var variants = new HashMap<String, Set<Integer>>();
        for (int i = 0; i < layout.size(); i++) {
            crc.update(layout.x(i));
            crc.update(layout.y(i));
            crc.update(layout.z(i));
            crc.update(layout.panel(i));
            crc.update(layout.material(i).getBytes(StandardCharsets.US_ASCII));
            crc.update(0);
            variants.computeIfAbsent(layout.material(i), ignored -> new HashSet<>()).add(layout.panel(i));
        }
        assertEquals(switch (tier) {
            case STANDARD -> 0x7cae71b5L;
            case AB -> 0x6cfb4d9eL;
            case O -> 0xd3ee1db6L;
        }, crc.getValue());
        assertEquals(16, variants.size());
        assertEquals(36, variants.values().stream().mapToInt(Set::size).sum());
        assertFalse(variants.containsKey("jet") || variants.containsKey("plasma"));
        for (var entry : variants.entrySet()) {
            String path = "/assets/gt_shanhai/blockstates/heliolift_" + entry.getKey() + ".json";
            try (var file = getClass().getResourceAsStream(path)) {
                assertNotNull(file, path);
                var states = JsonParser.parseReader(new InputStreamReader(file, StandardCharsets.UTF_8))
                        .getAsJsonObject().getAsJsonObject("variants");
                for (int panel : entry.getValue()) {
                    assertTrue(states.has("panel=" + panel) || panel == 0 && states.has(""), path);
                }
            }
        }
    }

    @ParameterizedTest
    @EnumSource(Tier.class)
    void towerAnchorIsSeparateFromTheOpticalPath(Tier tier) {
        var layout = HelioliftLayout.of(tier);
        var world = new HashMap<BlockPos, String>();
        for (int i = 0; i < layout.size(); i++) {
            var pos = new BlockPos(layout.x(i), layout.y(i), layout.z(i));
            assertNull(world.put(pos, layout.material(i)));
            if (i == layout.anchorIndex()) assertEquals(layout.anchor(), pos);
        }
        int y = switch (tier) {
            case STANDARD -> -60;
            case AB -> -73;
            case O -> -86;
        };
        assertEquals(new BlockPos(0, y, 0), layout.anchor());
        assertEquals("flare", layout.material(layout.anchorIndex()));
        for (var side : Direction.Plane.HORIZONTAL) {
            assertEquals("flare", world.get(layout.anchor().relative(side)));
            assertEquals("claret", world.get(layout.anchor().relative(side, 2).above()));
        }
        assertEquals(tier == Tier.STANDARD ? 6 : 8, layout.beams().size());
        var used = new HashSet<BlockPos>();
        used.add(layout.anchor());
        int air = 0;
        for (Beam beam : layout.beams()) {
            assertTrue(used.add(beam.source()));
            assertTrue(used.add(beam.sink()));
            assertEquals("flare", world.get(beam.source()));
            assertEquals("flare", world.get(beam.sink()));
            assertTrue(beam.start().lengthSqr() < beam.end().lengthSqr());
            assertEquals(0.0, beam.start().cross(beam.end()).length(), 1e-5);

            // Sample the open segment independently of the compiler's grid-plane intersections.
            var trace = new ArrayList<BlockPos>();
            for (int step = 0; step < 8192; step++) {
                var point = beam.start().lerp(beam.end(), (step + 0.5) / 8192);
                var pos = BlockPos.containing(point.x + 0.5, point.y + 0.5, point.z + 0.5);
                if (trace.isEmpty() || !trace.getLast().equals(pos)) trace.add(pos);
            }
            assertEquals(trace, beam.path());
            for (var pos : beam.path()) {
                assertTrue(used.add(pos));
                assertFalse(world.containsKey(pos));
                air++;
            }
            assertThrows(UnsupportedOperationException.class, () -> beam.path().clear());
        }
        assertEquals(switch (tier) {
            case STANDARD -> 54;
            case AB -> 132;
            case O -> 172;
        }, air);
        assertThrows(UnsupportedOperationException.class, () -> layout.beams().clear());
    }
}
