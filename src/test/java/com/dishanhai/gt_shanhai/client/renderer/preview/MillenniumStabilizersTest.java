package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumGeometry;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class MillenniumStabilizersTest {
    private record Vertex(Vector3f p, int axis, int material, int edge) {}
    private static final List<Vector3f> AXES = List.of(
            new Vector3f(1, 0, 0), new Vector3f(-1, 0, 0),
            new Vector3f(0, 1, 0), new Vector3f(0, -1, 0),
            new Vector3f(0, 0, 1), new Vector3f(0, 0, -1));

    private static List<Vertex> mesh() {
        var vertices = new ArrayList<Vertex>();
        int[] counts = new int[AXES.size()];
        MillenniumStabilizers.emit((x, y, z, u, v, layer, material, seed, edge, color) -> {
            assertEquals(11, layer);
            assertTrue(seed >= 0 && seed < AXES.size());
            assertTrue(u >= 0 && u <= 1 && v >= 0 && v <= 1);
            assertTrue(edge == 255 || material == 26 && (edge == 128 || edge == 190));
            var point = new Vector3f((float) x, (float) y, (float) z);
            assertTrue(point.isFinite());
            counts[seed]++;
            vertices.add(new Vertex(point, seed, material, edge));
        });
        for (int count : counts) {
            assertEquals(0, count % 3);
            assertEquals(counts[0], count);
            assertTrue(count > 0 && count <= 4000 * 3);
        }
        return vertices;
    }

    @Test
    void sixLensesTrackTheirOwnCageNodes() {
        var mesh = mesh();
        assertEquals(mesh, mesh());
        for (int i = 0; i < AXES.size(); i++) {
            var axis = AXES.get(i);
            var lens = new Vector3f(axis).mul(24.5f);
            var node = new Vector3f(axis).mul(MillenniumGeometry.CAGE_RADIUS);
            var materials = new HashSet<Integer>();
            float width = 0, tail = 0;
            int count = 0;
            for (int j = 0; j < mesh.size(); j += 3) {
                var vertex = mesh.get(j);
                if (vertex.axis != i) continue;
                var a = vertex.p;
                var b = mesh.get(j + 1).p;
                var c = mesh.get(j + 2).p;
                materials.add(vertex.material);
                width = Math.max(width, a.cross(axis, new Vector3f()).length());
                tail = Math.max(tail, a.dot(axis));
                if (lens.distanceSquared(a) > 1e-8f) continue;
                count++;
                assertEquals(26, vertex.material);
                assertEquals(255, vertex.edge);
                var normal = new Vector3f(b).sub(a).cross(new Vector3f(c).sub(a)).normalize();
                for (double tick : new double[]{0, 160.25, 1300}) {
                    var pose = MillenniumGeometry.cageOrientation(tick);
                    var hit = new Vector3f(a).rotate(pose).fma(.5f, new Vector3f(normal).rotate(pose));
                    assertTrue(hit.distance(new Vector3f(node).rotate(pose)) < 1e-4f);
                }
            }
            assertEquals(Set.of(23, 24, 25, 26, 28), materials);
            assertTrue(count >= 6);
            assertEquals(29.5f, tail);
            assertTrue(width > 2.5f && width < 3);
        }
    }

    @Test
    void eachProjectorHasThreeMatchingContactsAndOneEmitter() {
        var vertices = mesh();
        for (int i = 0; i < AXES.size(); i++) {
            var axis = AXES.get(i);
            var tangential = AXES.get((i / 2 + 2) % 3 * 2);
            var radial = tangential.cross(axis, new Vector3f());
            int[] contacts = new int[3];
            int lens = 0;
            for (var v : vertices) {
                if (v.axis != i || v.material != 26) continue;
                float z = v.p.dot(axis);
                float x = v.p.dot(radial), y = v.p.dot(tangential);
                if (v.edge == 255) {
                    assertEquals(24.50f, z, 1e-5f);
                    if (x * x + y * y > 0) assertEquals(.44, Math.hypot(x, y), 1e-5);
                    lens++;
                }
                if (Math.abs(z - 24.46f) > 1e-5f) continue;
                assertEquals(128, v.edge);
                for (int j = 0; j < 3; j++) {
                    double angle = j * Math.TAU / 3;
                    double r = x * Math.cos(angle) + y * Math.sin(angle);
                    double t = y * Math.cos(angle) - x * Math.sin(angle);
                    if (Math.abs(r - 1.65) <= .09001 && Math.abs(t) <= .11501) contacts[j]++;
                }
            }
            assertTrue(lens > 0);
            assertArrayEquals(new int[]{18, 18, 18}, contacts);
        }
    }

    @Test
    void closedPartsHaveOutwardWindingAndNoDegenerateFaces() {
        var vertices = mesh();
        var edges = new HashMap<Vector3f, Set<Vector3f>>();
        var volumes = new HashMap<Vector3f, Double>();
        for (int i = 0; i < vertices.size(); i += 3) {
            var a = vertices.get(i).p;
            var b = vertices.get(i + 1).p;
            var c = vertices.get(i + 2).p;
            var normal = new Vector3f(b).sub(a).cross(new Vector3f(c).sub(a));
            assertTrue(normal.lengthSquared() > 1e-8f);
            volumes.merge(a, a.dot(normal) / 6., Double::sum);
            for (int k = 0; k < 3; k++) {
                var from = vertices.get(i + k);
                var to = vertices.get(i + (k + 1) % 3);
                assertEquals(from.axis, to.axis);
                assertEquals(from.material, to.material);
                assertEquals(from.edge, to.edge);
                assertTrue(edges.computeIfAbsent(from.p, p -> new HashSet<>()).add(to.p));
            }
        }
        // Check every connected surface separately so a reversed small fin cannot hide in the hull's volume.
        var seen = new HashSet<Vector3f>();
        var queue = new ArrayDeque<Vector3f>();
        for (var start : edges.keySet()) {
            if (!seen.add(start)) continue;
            queue.add(start);
            double volume = 0;
            while (!queue.isEmpty()) {
                var point = queue.remove();
                volume += volumes.getOrDefault(point, 0.);
                for (var next : edges.get(point)) {
                    assertTrue(edges.get(next).contains(point));
                    if (seen.add(next)) queue.add(next);
                }
            }
            assertTrue(volume > 0);
        }
    }

    @Test
    void allTriangleInteriorsStayBeyondCollectorsAndInsideTheInnermostShell() {
        float[] extent = {0};
        MillenniumMesh.Sink collect = (x, y, z, u, v, layer, material, seed, edge, color) ->
                extent[0] = Math.max(extent[0], (float) Math.sqrt(x * x + y * y + z * z));
        MillenniumSwarm.emit(collect);
        MillenniumSwarm.emitEscorts(collect);
        // Bound the square-section strut by its half-diagonal, even at an endpoint.
        double cage = MillenniumGeometry.CAGE_RADIUS + Math.sqrt(2.) * MillenniumGeometry.STRUT_RADIUS;
        double shell = MillenniumGeometry.LAYERS.getLast().panels().stream()
                .mapToDouble(p -> p.center().length() - p.thickness()).min().orElseThrow();
        // A linear projection bounds the inside. A sphere bounds the outside under any rigid rotation.
        for (var v : mesh()) {
            float axial = v.p.dot(AXES.get(v.axis));
            assertTrue(axial >= 24.25f && axial > cage && axial > extent[0]);
            assertTrue(v.p.length() <= 32 && v.p.length() < shell);
        }
    }
}
