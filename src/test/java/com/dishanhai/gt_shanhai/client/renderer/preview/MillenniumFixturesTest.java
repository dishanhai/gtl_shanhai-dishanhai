package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumGeometry;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumOrbit;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumRing;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumWork;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.dishanhai.gt_shanhai.client.renderer.preview.MillenniumFixtures.*;
import static com.dishanhai.gt_shanhai.client.renderer.preview.MillenniumFixtures.Paint.*;
import static org.junit.jupiter.api.Assertions.*;

class MillenniumFixturesTest {
    private record Instance(Kind kind, int id) {}
    private record Vertex(Instance instance, Paint paint, Vector3f p, float u, float v) {}

    private static List<Vertex> mesh(boolean detail) {
        var result = new ArrayList<Vertex>();
        var kinds = Kind.values();
        var paints = Paint.values();
        emit((x, y, z, u, v, layer, material, seed, edge, fallback) -> {
            var p = new Vector3f((float) x, (float) y, (float) z);
            assertTrue(p.isFinite() && Float.isFinite(u) && Float.isFinite(v));
            result.add(new Vertex(new Instance(kinds[layer - 5], seed), paints[material], p, u, v));
        }, detail);
        return result;
    }

    private static Map<Instance, Integer> inspect(boolean detail) {
        var vertices = mesh(detail);
        assertEquals(0, vertices.size() % 3);
        var counts = new HashMap<Instance, Integer>();
        var finishes = new HashMap<Instance, EnumSet<Paint>>();
        for (int i = 0; i < vertices.size(); i += 3) {
            var a = vertices.get(i);
            var b = vertices.get(i + 1);
            var c = vertices.get(i + 2);
            assertEquals(a.instance, b.instance);
            assertEquals(a.instance, c.instance);
            assertEquals(a.paint, b.paint);
            assertEquals(a.paint, c.paint);
            var ab = new Vector3f(b.p).sub(a.p);
            var ac = new Vector3f(c.p).sub(a.p);
            assertTrue(ab.cross(ac).lengthSquared() > 1e-12f, () -> "Degenerate face at " + a);
            counts.merge(a.instance, 1, Integer::sum);
            finishes.computeIfAbsent(a.instance, k -> EnumSet.noneOf(Paint.class)).add(a.paint);
        }
        for (var kind : Kind.values()) {
            int expected = switch (kind) {
                case TOWER, COIL -> 4;
                case HINGE, WING -> 8;
                case PIPE, GIRDER -> 1;
                case DRONE -> 12;
                case BEACON -> 24;
            };
            assertEquals(expected, counts.keySet().stream().filter(k -> k.kind == kind).count());
            var required = switch (kind) {
                case TOWER -> EnumSet.of(ARMOR, SILVER, VIOLET, CORE);
                case HINGE -> EnumSet.of(ARMOR, SILVER, VIOLET, INSET);
                case COIL -> EnumSet.of(PLASMA, CORE, VIOLET, SILVER, ICE);
                case WING -> EnumSet.of(ARMOR, SILVER, COPPER, FIN, HEAT, VIOLET);
                case PIPE -> EnumSet.of(ARMOR, SILVER, FLOW);
                case DRONE -> EnumSet.of(ARMOR, SILVER, COPPER, SCAN, ICE);
                case BEACON -> EnumSet.of(ARMOR, SILVER, RED, WHITE);
                case GIRDER -> EnumSet.of(ARMOR, SILVER, INSET, GIRDER_PLATE);
            };
            for (int id = 0; id < expected; id++) {
                var key = new Instance(kind, id);
                var materials = finishes.get(key);
                assertNotNull(materials, key::toString);
                assertTrue(materials.containsAll(required), () -> key + " has " + materials);
                assertFalse(materials.contains(RAY), "Field assembly never emits a straight inspection beam");
            }
        }
        return counts;
    }

    @Test
    void detailAddsGeometryWithoutChangingInstanceIds() {
        var far = inspect(false);
        var near = inspect(true);
        assertEquals(far.keySet(), near.keySet());
        far.forEach((key, count) -> assertTrue(near.get(key) > count, key::toString));
    }

    @Test
    void localEnvelopesClearTheTrackAndStayInsideTheWorldCullRadius() {
        // These are the placement and hinge pivots used by millennium_ring.vsh.
        for (boolean detail : new boolean[]{false, true}) for (var vertex : mesh(detail)) {
            var p = vertex.p;
            double x = Math.abs(p.x), y = Math.abs(p.y), z = Math.abs(p.z);
            switch (vertex.instance.kind) {
                case TOWER, HINGE -> {
                    assertTrue(p.x >= -7.701 && Math.hypot(Math.hypot(150 + p.x, z), y) < EXTENT);
                    if (150 + p.x < 144.75) assertTrue(y >= 1.399);
                }
                case COIL -> {
                    double radius = coilRadius(p);
                    assertTrue(154 - radius > 144.75 && 15.5 - radius - .30 > 2.125);
                    assertTrue(Math.hypot(154, 15.5 + .30) + radius < EXTENT);
                }
                case WING -> {
                    assertTrue(p.x >= 0 && Math.abs(y - 2) <= 1.3 && z <= 13);
                    // Conservative for every opening angle, including angles between frames.
                    double radius = Math.hypot(150, 2) + Math.hypot(Math.hypot(x, y - 2), z);
                    assertTrue(radius < EXTENT);
                    assertTrue(150 + p.x * Math.cos(Math.toRadians(68)) - Math.abs(y - 2) > 144.75);
                }
                case PIPE -> assertTrue(Math.hypot(x, z) > 144.75 && p.length() < EXTENT);
                case BEACON -> {
                    assertTrue(Math.hypot(x, z) > 144.75 && p.length() < EXTENT);
                    assertTrue(p.y >= 5.25 - 1e-4 && p.y <= 9.25 + 1e-4, vertex::toString);
                }
                case GIRDER -> {
                    double radius = Math.hypot(x, z);
                    assertTrue(radius > 123.5 && radius < 154 && y < 7.5 && p.length() < EXTENT, vertex::toString);
                    double angle = Math.abs(Math.toDegrees(Math.atan2(-p.z, p.x)));
                    assertTrue(angle > 7.5, vertex::toString);
                    // The pedestal sits atop the socket. The two end braces meet its side below the deck.
                    if (angle < 11) assertTrue(p.y >= MillenniumRing.HALF_HEIGHT, vertex::toString);
                    if (angle >= 11 && angle < 13) {
                        assertTrue(y > 1.125 && y < MillenniumRing.HALF_HEIGHT, vertex::toString);
                    }
                }
                case DRONE -> {
                    assertTrue(9.5 - .46 - .65 - y > 5);
                    assertTrue(Math.hypot(138 + x, z) < 141);
                }
            }
        }
    }

    @Test
    void bothGirderRimsKeepTheirUpperAndLowerDecksAroundTheRing() {
        assertEquals(12, 5 + Kind.GIRDER.ordinal());
        record Deck(int quadrant, boolean outer, boolean upper) {}
        for (boolean detail : new boolean[]{false, true}) {
            var decks = new HashSet<Deck>();
            for (var v : mesh(detail)) {
                if (v.instance.kind != Kind.GIRDER) continue;
                var p = v.p;
                double angle = Math.toDegrees(Math.atan2(-p.z, p.x));
                // Only sample the main span. The ends can step inward to meet the fixed sockets.
                if (Math.abs(angle) < 15 || Math.abs(p.y) <= 4.5) continue;
                double radius = Math.hypot(p.x, p.z);
                boolean outer = radius >= 141.3 - 1e-4;
                if (!outer && (radius < 124.8 - 1e-4 || radius > 130.8 + 1e-4)) continue;
                int quadrant = (int) ((angle < 0 ? angle + 360 : angle) / 90);
                decks.add(new Deck(quadrant, outer, p.y > 0));
            }
            assertEquals(4 * 2 * 2, decks.size(), decks::toString);
        }
    }

    private static double coilRadius(Vector3f p) {
        return Math.hypot(Math.hypot(p.x - 4, p.z), Math.abs(p.y) - 15.5);
    }

    // Exactly one shader transform must apply to every triangle, including the upper/lower split.
    private static int movingPart(Vertex v) {
        int sign = v.p.y > 0 ? 1 : -1;
        if (v.instance.kind == Kind.WING) {
            double z = v.p.z;
            assertTrue(Math.abs(z) <= 4.5 || Math.abs(z) >= 5.5);
            return sign * (z < -5 ? 1 : z > 5 ? 3 : 2);
        }
        double radius = coilRadius(v.p);
        if (v.paint == PLASMA) {
            assertEquals(2.85, radius, 1e-4);
            return sign;
        }
        boolean inner = radius < 5.35;
        assertTrue(inner ? radius >= 3.88 && radius <= 4.84 : radius >= 5.77 && radius <= 6.82,
                () -> v + " at radius " + radius);
        return sign * (inner ? 2 : 3);
    }

    @Test
    void trianglesStayOnOneCassetteOrCoilAndAllSixPartsSurviveDetailChanges() {
        for (boolean detail : new boolean[]{false, true}) {
            var vertices = mesh(detail);
            var parts = new HashMap<Instance, Set<Integer>>();
            for (int i = 0; i < vertices.size(); i += 3) {
                var a = vertices.get(i);
                if (a.instance.kind != Kind.WING && a.instance.kind != Kind.COIL) continue;
                int part = movingPart(a);
                assertEquals(part, movingPart(vertices.get(i + 1)), a::toString);
                assertEquals(part, movingPart(vertices.get(i + 2)), a::toString);
                parts.computeIfAbsent(a.instance, k -> new HashSet<>()).add(part);
            }
            assertEquals(12, parts.size());
            parts.forEach((key, ids) -> assertEquals(Set.of(-3, -2, -1, 1, 2, 3), ids, key::toString));
        }
    }

    @Test
    void flowWrapsBothUvSeamsWithoutAGapOrBackwardSegment() {
        int profile = 8 * 6;
        for (boolean detail : new boolean[]{false, true}) {
            var flow = mesh(detail).stream().filter(v -> v.paint == FLOW).toList();
            assertEquals((detail ? 288 : 144) * profile, flow.size());
            assertEquals(0f, flow.getFirst().u);
            for (int i = 0; i < flow.size(); i += 6) {
                var a = flow.get(i);
                var b = flow.get(i + 1);
                var c = flow.get(i + 2);
                var d = flow.get(i + 5);
                assertEquals(a, flow.get(i + 3));
                assertEquals(c, flow.get(i + 4));
                assertTrue(a.u < b.u && a.u == d.u && b.u == c.u);
                assertEquals((i % profile) / (float) profile, a.v);
                assertTrue(b.v == a.v && c.v == d.v && d.v == a.v + 1f / 8);
                var next = flow.get((i + profile) % flow.size());
                assertEquals(b.p, next.p);
                assertEquals(i + profile >= flow.size() ? 1f : next.u, b.u);
                int around = i - i % profile + (i + 6) % profile;
                assertEquals(a.u, flow.get(around).u);
                assertEquals(d.p, flow.get(around).p);
                assertEquals(c.p, flow.get(around + 1).p);
            }
        }
    }

    @Test
    void conduitDipsBelowBothSocketsAndRunsLevelPastTheApproach() {
        for (boolean detail : new boolean[]{false, true}) for (var v : mesh(detail)) {
            if (v.instance.kind != Kind.PIPE) continue;
            double angle = Math.abs(Math.toDegrees(Math.atan2(-v.p.z, v.p.x)));
            if (angle <= 5) assertEquals(-11, v.p.y, .85);
            if (angle <= 12.2) assertTrue(v.p.y < -2.125);
            if (angle >= 17.5) assertEquals(0, v.p.y, .85);
        }
    }

    @Test
    void eachBeaconHasRedAboveWhiteAtItsAssignedBearing() {
        double[] degrees = {17.5, 30, 40, 50, 60, 72.5};
        for (boolean detail : new boolean[]{false, true}) {
            var lights = new HashMap<Integer, EnumSet<Paint>>();
            for (var v : mesh(detail)) {
                if (v.paint != RED && v.paint != WHITE) continue;
                assertEquals(Kind.BEACON, v.instance.kind);
                int id = v.instance.id;
                double a = Math.toRadians(90 * (id / 6) + degrees[id % 6]);
                assertEquals(.73, Math.hypot(v.p.x - 146.05 * Math.cos(a), v.p.z + 146.05 * Math.sin(a)), 1e-4);
                double height = v.p.y - 5.30;
                assertTrue(v.paint == RED ? height >= 2.60 - 1e-4 && height <= 3.68 + 1e-4
                        : height >= 1.92 - 1e-4 && height <= 2.40 + 1e-4, v::toString);
                lights.computeIfAbsent(id, k -> EnumSet.noneOf(Paint.class)).add(v.paint);
            }
            assertEquals(24, lights.size());
            lights.forEach((id, colors) -> assertEquals(EnumSet.of(RED, WHITE), colors));
        }
    }

    @Test
    void inclinedBeltAndTrimInterpolateWithinTheirOwnArcAcrossTheAtanSeam() {
        for (int ring = 0; ring < 2; ring++) {
            MillenniumOrbitMesh.emit((x, y, z, u, v, layer, face, seed, edge, color) -> {
                double halfArc = Math.PI / (face < 4 ? MillenniumOrbit.SEGMENTS : 36);
                double centre = -2 * halfArc * (face < 4 ? seed + .5 : seed);
                double angle = Math.atan2(z, x);
                double phase = angle + Math.TAU * Math.floor((centre - angle) / Math.TAU + .5);
                assertTrue(Math.abs(phase - centre) <= halfArc + 1e-6);
                assertEquals(Math.cos(8 * angle), Math.cos(8 * phase), 1e-12);
            }, ring);
        }
    }

    private record DroneFrame(Vector3f axis, Vector3f right) {}

    // The two bisector reflections in millennium_ring.vsh, for drone 11 at its neutral patrol angle.
    private static DroneFrame steer(Vector3f aim, float flight) {
        float diagonal = (float) Math.sqrt(.5);
        var axis = new Vector3f(diagonal, -.42f, diagonal).normalize();
        var right = new Vector3f(0, 1, 0).cross(axis).normalize();
        var pole = new Vector3f(0, 0, -1);
        var approach = new Vector3f(aim).fma(aim.length(), pole);
        if (flight == 0 || approach.lengthSquared() <= 1e-8f) return new DroneFrame(axis, right);
        var departure = new Vector3f(axis).add(pole).normalize();
        approach.normalize();
        var midpoint = new Vector3f(departure).add(approach).normalize();
        var steer = new Vector3f(departure).lerp(approach, flight).fma(2 * flight * (1 - flight), midpoint).normalize();
        return new DroneFrame(pole.negate().reflect(steer), right.reflect(departure).reflect(steer));
    }

    @Test
    void deployedDroneKeepsItsWingsLevelAcrossTheFormerVerticalCutoff() {
        var order = new MillenniumWork(1, 2, "g1", 39, 60, "running", 1, "", 0, "off");
        double advance = (order.constructionFront() - .18) / .68;
        double az = 11 * Math.PI / 6 - .17 * Math.sin(5 * advance);
        double radius = 19.8 * Math.sin(advance * Math.PI / 2) + 12;
        var aim = new Vector3f((float) (radius * Math.cos(az)), (float) (-19.8 * Math.cos(advance * Math.PI / 2)),
                (float) (radius * Math.sin(az)));
        var shell = MillenniumGeometry.LAYERS.get(1);
        var before = steer(shell.orientation(302).transform(new Vector3f(aim)), 1);
        var after = steer(shell.orientation(302 + 1. / 3).transform(aim), 1);
        assertTrue(before.axis.dot(after.axis) > .9999f);
        assertTrue(before.right.dot(after.right) > .9999f);
    }

    @Test
    void oppositeHeadingsAndDegenerateAimPreserveARigidDroneFrame() {
        var patrol = steer(new Vector3f(), 0);
        assertEquals(patrol, steer(new Vector3f(), .5f));
        assertEquals(patrol, steer(new Vector3f(0, 0, 1), 1));
        var opposite = new Vector3f(patrol.axis).negate();
        var previous = patrol;
        for (int step = 1; step <= 100; step++) {
            var frame = steer(opposite, step / 100f);
            assertEquals(1f, frame.axis.length(), 1e-5f);
            assertEquals(1f, frame.right.length(), 1e-5f);
            assertEquals(0f, frame.axis.dot(frame.right), 1e-5f);
            assertTrue(frame.right.dot(previous.right) > .995f);
            previous = frame;
        }
        assertTrue(previous.axis.distance(opposite) < 1e-5f);
    }

    @Test
    void clockWrapsAtTheFullOrbitAndFreezesForReducedMotion() {
        assertEquals(0f, phase(1800, false));
        assertEquals((float) Math.PI, phase(900, false), 1e-6f);
        assertEquals(phase(30.25, false), phase(1800L * 10_000_000 + 30.25, false));
        assertNotEquals(phase(0, false), phase(30, false));
        assertEquals(0f, phase(900, true));
    }

    @Test
    void detailFollowsTheNearestPointOnTheRing() {
        assertFalse(detailed(0, 0, 0));
        assertTrue(detailed(0, 0, -148));
        assertTrue(detailed(45, 0, 0));
        assertTrue(detailed(251, 0, 0));
        assertFalse(detailed(252, 0, 0));
        assertFalse(detailed(148, -104, 0));
        assertFalse(detailed(228, 80, 0));
    }
}
