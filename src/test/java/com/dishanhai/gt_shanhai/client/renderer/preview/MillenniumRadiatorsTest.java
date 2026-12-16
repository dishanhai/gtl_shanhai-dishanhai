package com.dishanhai.gt_shanhai.client.renderer.preview;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

import static com.dishanhai.gt_shanhai.client.renderer.preview.MillenniumFixtures.*;
import static org.junit.jupiter.api.Assertions.*;

class MillenniumRadiatorsTest {
    private record Vertex(Kind kind, Paint paint, Vector3f p) {}

    private static List<Vertex> assembly(boolean detail) {
        var result = new ArrayList<Vertex>();
        var kinds = Kind.values();
        var paints = Paint.values();
        MillenniumRelays.emit((x, y, z, u, v, layer, material, id, edge, fallback) -> {
            var kind = kinds[layer - 5];
            if (id == 0 && (kind == Kind.HINGE || kind == Kind.WING)) {
                result.add(new Vertex(kind, paints[material], new Vector3f((float) x, (float) y, (float) z)));
            }
        }, detail);
        return result;
    }

    private static float span(float a, float b, float c) {
        return Math.max(a, Math.max(b, c)) - Math.min(a, Math.min(b, c));
    }

    @Test
    void onlyNarrowSlotsAndPipeTopsEmitHeat() {
        for (boolean detail : new boolean[]{false, true}) {
            var mesh = assembly(detail);
            int slots = 0, pipes = 0;
            for (int i = 0; i < mesh.size(); i += 3) {
                if (mesh.get(i).paint != Paint.HEAT) continue;
                var a = mesh.get(i).p;
                var b = mesh.get(i + 1).p;
                var c = mesh.get(i + 2).p;
                var normal = new Vector3f(b).sub(a).cross(new Vector3f(c).sub(a));
                if (a.x == b.x && b.x == c.x) {
                    assertTrue(normal.x < 0 && span(a.y, b.y, c.y) < .18 && span(a.z, b.z, c.z) < 1.60);
                    slots++;
                } else {
                    assertTrue(normal.y * (a.y - Math.copySign(2, a.y)) > 0);
                    assertTrue(a.y == b.y && b.y == c.y && span(a.z, b.z, c.z) < .19);
                    pipes++;
                }
            }
            assertEquals(6 * 2 * 2, slots);
            assertEquals(detail ? 6 * 2 * 2 * 2 : 0, pipes);
        }
    }

    @Test
    void bothOuterLocksClearTheirFixedSleevesAtEveryOpeningAngle() {
        // The wing shader rotates XY only. The lock's axial range and radial clearance are invariant.
        for (boolean detail : new boolean[]{false, true}) {
            var mesh = assembly(detail);
            for (int end : new int[]{-1, 1}) {
                double lockEdge = 0, sleeveStart = Double.POSITIVE_INFINITY;
                for (var v : mesh) {
                    var p = v.p;
                    double z = end * p.z;
                    if (v.kind == Kind.WING && z > 9.35 && p.x <= 2) {
                        lockEdge = Math.max(lockEdge, z);
                    } else if (v.kind == Kind.HINGE && z > 11) {
                        sleeveStart = Math.min(sleeveStart, z);
                        assertTrue(Math.hypot(p.x, Math.abs(p.y) - 2) < 1.11);
                    }
                }
                assertTrue(lockEdge > 11 && sleeveStart < 12 && sleeveStart - lockEdge > .15);
            }
        }
    }

    @Test
    void facetedEndCapsAreClosedAndFaceOutward() {
        record Edge(Vector3f from, Vector3f to) {}
        for (boolean detail : new boolean[]{false, true}) {
            var mesh = assembly(detail);
            var boundary = new HashSet<Edge>();
            int caps = 0;
            for (int i = 0; i < mesh.size(); i += 3) {
                if (mesh.get(i).kind != Kind.HINGE) continue;
                var a = mesh.get(i).p;
                var b = mesh.get(i + 1).p;
                var c = mesh.get(i + 2).p;
                if (Math.min(Math.abs(a.z), Math.min(Math.abs(b.z), Math.abs(c.z))) < 11) continue;
                if (a.z == b.z && b.z == c.z && Math.abs(a.z) > 12.9) {
                    assertTrue(new Vector3f(b).sub(a).cross(new Vector3f(c).sub(a)).z * a.z > 0);
                    caps++;
                }
                for (var edge : List.of(new Edge(a, b), new Edge(b, c), new Edge(c, a))) {
                    if (!boundary.remove(new Edge(edge.to, edge.from))) assertTrue(boundary.add(edge));
                }
            }
            // All internal edges cancel, leaving only the four openings onto the spindle.
            assertTrue(caps >= 4 * 4);
            assertEquals(4 * (detail ? 8 : 6), boundary.size());
            for (var edge : boundary) assertEquals(11.58, Math.abs(edge.from.z), 1e-5);
        }
    }
}
