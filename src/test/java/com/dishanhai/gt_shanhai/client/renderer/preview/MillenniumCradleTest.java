package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumGeometry;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumPlatform;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumWork;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MillenniumCradleTest {
    @Test
    void silverTrimStaysClearOfTheTransparentDeckPlane() {
        var heights = new ArrayList<Double>();
        MillenniumCradle.emit((x, y, z, u, v, layer, paint, rank, edge, fallback) -> {
            if (paint == MillenniumFixtures.Paint.SILVER.ordinal()) heights.add(y);
        });
        int trimFaces = 0;
        for (int i = 0; i < heights.size(); i += 3) {
            double y = heights.get(i);
            if (heights.get(i + 1) != y || heights.get(i + 2) != y) continue;
            double gap = MillenniumPlatform.TOP - y;
            assertTrue(Math.abs(gap) >= 1. / 32, "Silver face too close to the deck at y=" + y);
            if (gap > 0 && y > MillenniumPlatform.LEVEL + .45) trimFaces++;
        }
        assertEquals(2 * MillenniumCradle.SECTORS, trimFaces);
    }

    @Test
    void bothPadsMeetRealCabinBlocksAndClearTheOuterShellAndFrontHatches() {
        var bottom = new ArrayList<Vector3f>();
        MillenniumFixtures.emitCabin((x, y, z, u, v, layer, paint, id, edge, fallback) -> {
            if (y < -6.49) bottom.add(new Vector3f((float) x, (float) y, (float) z));
        });
        assertFalse(bottom.isEmpty());
        var ranks = new HashSet<Integer>();
        var pads = new HashSet<Integer>();
        var vertices = new ArrayList<Vector3f>();
        MillenniumCradle.emit((x, y, z, u, v, layer, paint, id, edge, fallback) -> {
            assertEquals(19, layer);
            assertEquals(255, fallback >>> 24);
            assertTrue(x > MillenniumGeometry.SWEEP_RADIUS && x < 139 && Math.abs(z) < 12);
            assertTrue(y >= -8.5 && y <= -6.47);
            if (y > -6.50) {
                assertEquals(255, id);
                assertTrue(bottom.stream().anyMatch(p -> Math.abs(x - p.x) < .03 && Math.abs(z - p.z) < .03));
                pads.add((int) Math.round(x));
            }
            ranks.add(id);
            vertices.add(new Vector3f((float) x, (float) y, (float) z));
        });
        assertTrue(pads.containsAll(List.of(125, 126)));
        assertTrue(ranks.size() > 24);
        assertEquals(0, vertices.size() % 3);
        for (int i = 0; i < vertices.size(); i += 3) {
            var a = vertices.get(i);
            var ab = new Vector3f(vertices.get(i + 1)).sub(a);
            var ac = new Vector3f(vertices.get(i + 2)).sub(a);
            assertTrue(ab.cross(ac).lengthSquared() > 1e-12f);
        }
    }

    @Test
    void mirroredClampsReleaseTogetherAtEveryPossiblePauseTick() {
        record Corner(long x, long y, long z, int paint) {
            Corner mirror() { return new Corner(x, y, -z, paint); }
        }
        var ranks = new HashMap<Corner, Integer>();
        int amber = MillenniumFixtures.Paint.AMBER.ordinal();
        MillenniumCradle.emit((x, y, z, u, v, layer, paint, rank, edge, fallback) -> {
            if (paint == amber || paint == MillenniumFixtures.Paint.COPPER.ordinal()) {
                var corner = new Corner(Math.round(x * 1000), Math.round(y * 1000), Math.round(z * 1000), paint);
                ranks.put(corner, rank);
            }
        });
        assertEquals(12 * 8, ranks.keySet().stream().filter(p -> p.paint() == amber).count());
        ranks.forEach((corner, rank) -> assertEquals(rank, ranks.get(corner.mirror()), corner::toString));
        var route = new MillenniumConstruction.Route(2, 10);
        for (int tick = 0; tick < 80; tick++) {
            var held = new MillenniumWork(4, 5, "c2", tick, 80, "paused", 2, "", 0, "off");
            float front = route.frame(held, 250 + tick, false).front();
            var visible = new HashSet<Corner>();
            ranks.forEach((corner, rank) -> {
                // Same per-sector retirement threshold as millennium_ring.vsh.
                if ((front - .33f - .51f * rank / 255f) / .12f < 1f) visible.add(corner);
            });
            assertTrue(visible.stream().allMatch(p -> visible.contains(p.mirror())), "pause tick " + tick);
        }
    }

    @Test
    void onlyAnEquatorialHandoffRetractsTheCradleAndAStoppedOrderHoldsItsPose() {
        for (int grade = 1; grade <= 6; grade++) {
            var idle = new MillenniumConstruction(MillenniumWork.idle(grade, "off"), 1, 0, 0, 0);
            assertEquals(grade < 5, MillenniumCradle.visible(idle, true));
            assertEquals(grade < 5, MillenniumCradle.visible(idle, false));
        }
        var route = new MillenniumConstruction.Route(2, 10);
        var held = new MillenniumWork(4, 5, "c2", 40, 80, "paused", 2, "", 0, "off");
        var mid = route.frame(held, 55, false);
        assertTrue(MillenniumCradle.visible(mid, true));
        assertTrue(mid.visible(5));
        assertEquals(mid.front(), route.frame(held, 2000, false).front());
        var finalStep = new MillenniumWork(4, 5, "c2", 79, 80, "running", 2, "", 0, "off");
        var last = route.frame(finalStep, 2039, false);
        assertTrue(last.visible(5));
        assertFalse(MillenniumCradle.visible(last, true));
        assertTrue(MillenniumCradle.visible(last, false));
    }
}
