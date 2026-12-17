package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumGeometry;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumLatitude;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumRing;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class MillenniumAssemblyTest {
    @Test
    void plateSkinsEdgesAndBacksCarryOnePivotAndRecoverTheOriginalUVs() {
        int[] expected = new int[256];
        int[] seen = new int[4 * 256];
        int index = 0;
        for (var panel : MillenniumGeometry.LAYERS.getFirst().panels()) {
            expected[index * 73 & 255] = index++;
        }
        float[] source = new float[2];
        var encoded = MillenniumAssembly.plates((x, y, z, u, v, layer, material, seed, edge, color) -> {
            if (layer >= 4) {
                assertEquals(source[0], u);
                assertEquals(source[1], v);
                return;
            }
            int a = Math.round(.25f * u), d = Math.round(.25f * v);
            assertEquals(source[0], u - 4 * a, .00007f);
            assertEquals(source[1], v - 4 * d, .00007f);
            int key = 256 * layer + seed;
            int id = 1024 * d + a + 512;
            if (seen[key] != 0) assertEquals(seen[key], id);
            seen[key] = id;
            var normal = MillenniumGeometry.LAYERS.get(layer).panels().get(expected[seed]).normal();
            double azimuth = a * Math.PI / 256, theta = d * Math.PI / 512;
            var axis = new Vector3f((float) (Math.cos(azimuth) * Math.sin(theta)),
                    (float) -Math.cos(theta), (float) (Math.sin(azimuth) * Math.sin(theta)));
            assertTrue(axis.distance(normal) < .007f);
        });
        MillenniumMesh.emitOpaque((x, y, z, u, v, layer, material, seed, edge, color) -> {
            source[0] = u;
            source[1] = v;
            encoded.put(x, y, z, u, v, layer, material, seed, edge, color);
        });
        assertEquals(504, java.util.Arrays.stream(seen).filter(id -> id != 0).count());
    }

    @Test
    void eachRigidRingPieceUsesOneAngularPivotIncludingItsEnds() {
        for (var piece : Stream.concat(MillenniumRing.STATION.stream(), MillenniumRing.ROTOR.stream()).toList()) {
            var pivots = new HashSet<Integer>();
            MillenniumAssembly.ring((x, y, z, u, v, part, face, id, edge, color) -> pivots.add(id), piece);
            assertEquals(1, pivots.size());
            int id = pivots.iterator().next();
            var center = piece.center();
            double angle = Math.atan2(-center.z, center.x);
            assertTrue(Math.abs(Math.IEEEremainder(angle - Math.TAU * id / 256, Math.TAU)) <= Math.PI / 256 + 1e-6);
        }
        int[] count = new int[MillenniumLatitude.SEGMENTS];
        MillenniumLatitudeMesh.emit((x, y, z, u, v, part, face, id, edge, color) -> count[id]++, true);
        for (int n : count) assertEquals(2 * 8 * 6, n);
    }
}
