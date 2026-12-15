package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumRing;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static com.dishanhai.gt_shanhai.client.renderer.preview.MillenniumFixtures.*;
import static com.dishanhai.gt_shanhai.client.renderer.preview.MillenniumFixtures.Paint.*;
import static com.dishanhai.gt_shanhai.client.renderer.preview.MillenniumGirders.*;
import static com.dishanhai.gt_shanhai.client.renderer.preview.MillenniumMiniaturePose.*;
import static org.junit.jupiter.api.Assertions.*;

class MillenniumPedestalTest {
    private record Vertex(Paint paint, double x, double y, double z) {}

    private static List<Vertex> pedestal(boolean detail) {
        var vertices = new ArrayList<Vertex>();
        Paint[] paints = Paint.values();
        MillenniumPedestal.emit(new Model((x, y, z, u, v, part, finish, id, edge, color) ->
                vertices.add(new Vertex(paints[finish], x, y, z)), Kind.GIRDER, 0), detail);
        return vertices;
    }

    @Test
    void bothDetailsKeepTheBlockScaleLightsAndProjectionGap() {
        var near = pedestal(true);
        var far = pedestal(false);
        assertTrue(far.size() < near.size() && near.size() <= 450 * 3);
        double scale = SOCKET_SCALE / BLOCK_SCALE;
        assertEquals(BLOCK_HEIGHT * scale, DISPLAY_HEIGHT - MillenniumRing.HALF_HEIGHT, 1e-5);
        for (var mesh : List.of(near, far)) {
            var y = mesh.stream().mapToDouble(Vertex::y).summaryStatistics();
            assertEquals(MillenniumRing.HALF_HEIGHT, y.getMin(), 1e-5);
            assertEquals(2.99 * scale / 16, y.getMax() - y.getMin(), 1e-5);
            assertTrue(DISPLAY_HEIGHT - 121 * SOCKET_SCALE - y.getMax() > .6);
            assertEquals(6.98 * scale / 16, mesh.stream().mapToDouble(Vertex::x).max().orElseThrow(), 1e-5);
            assertEquals(4 * 6, mesh.stream().filter(v -> v.paint == AMBER).count());
            assertEquals(2 * 8 * 6, mesh.stream().filter(v -> v.paint == VIOLET).count());
        }
        for (var paint : List.of(ICE, VIOLET, GLASS, AMBER)) {
            assertEquals(near.stream().filter(v -> v.paint == paint).toList(),
                    far.stream().filter(v -> v.paint == paint).toList());
        }
    }

    @Test
    void bothDisplaysSitOnTheirFixedSockets() {
        for (boolean detail : new boolean[]{false, true}) {
            int[] counts = new int[2];
            MillenniumGirders.emit(new Model((x, y, z, u, v, part, finish, id, edge, color) -> {
                double angle = Math.copySign(DISPLAY_ANGLE, -z);
                double r = x * Math.cos(angle) - z * Math.sin(angle);
                double offset = x * Math.sin(angle) + z * Math.cos(angle);
                if (Math.abs(offset) > 3.2 || r < 129 || r > MillenniumRing.RADIUS) return;
                assertTrue(y >= MillenniumRing.HALF_HEIGHT);
                assertTrue(Math.abs(r - DISPLAY_RADIUS) < 2.9 && Math.abs(offset) < 2.9);
                counts[z < 0 ? 0 : 1]++;
            }, Kind.GIRDER, 0), detail);
            int expected = pedestal(detail).size();
            assertArrayEquals(new int[]{expected, expected}, counts);
        }
    }
}
