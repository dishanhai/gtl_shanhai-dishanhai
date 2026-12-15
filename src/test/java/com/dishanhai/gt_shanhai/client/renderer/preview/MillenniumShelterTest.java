package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumGeometry;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

import static com.dishanhai.gt_shanhai.client.renderer.preview.MillenniumShelter.*;
import static org.junit.jupiter.api.Assertions.*;

class MillenniumShelterTest {
    private record Vertex(Vector3f p, float u, float v, int part, int side) {}
    private record Edge(Vector3f a, Vector3f b) {}

    private final List<Vertex> vertices = new ArrayList<>();

    MillenniumShelterTest() {
        emit((x, y, z, u, v, layer, part, side, edge, color) -> {
            assertEquals(9, layer);
            assertTrue(side == 0 || side == 255);
            assertTrue(part >= SHIELD && part <= BELT);
            var p = new Vector3f((float) x, (float) y, (float) z);
            assertTrue(p.isFinite());
            vertices.add(new Vertex(p, u, v, part, side));
        });
    }

    private List<Vertex> strip(int side, int part) {
        return vertices.stream().filter(v -> v.part == part && v.side == side).toList();
    }

    @Test
    void bothShieldsAndScatteringEnvelopesAreClosedAndOutward() {
        for (int side : new int[]{0, 255}) for (int part : new int[]{SHIELD, SCATTER}) {
            var shell = strip(side, part);
            int n = part == SHIELD ? 10 : 6;
            assertEquals(6 * n * n * 4, shell.size());
            var edges = new HashSet<Edge>();
            for (int i = 0; i < shell.size(); i += 4) {
                for (int j = 0; j < 4; j++) {
                    var a = shell.get(i + j).p;
                    var b = shell.get(i + (j + 1) % 4).p;
                    var c = shell.get(i + (j + 2) % 4).p;
                    assertEquals(part == SHIELD ? RADIUS : ENVELOPE, a.length(), 1e-5);
                    assertTrue(new Vector3f(b).sub(a).cross(new Vector3f(c).sub(a)).dot(a) > 0);
                    assertTrue(edges.add(new Edge(a, b)));
                }
            }
            for (var edge : edges) assertTrue(edges.contains(new Edge(edge.b, edge.a)));
        }
    }

    @Test
    void inclinedOrbitHasConstantSpeedAndExchangesSidesAtHalfPeriod() {
        assertEquals(1200, PERIOD);
        assertTrue(ORBIT - ENVELOPE > MillenniumGeometry.SWEEP_RADIUS);
        assertTrue(orbit(new Matrix4f(), .25).equals(orbit(new Matrix4f(), 1e6 * PERIOD + .25), 1e-5f));
        for (int i = 0; i < 4; i++) {
            var heading = new Matrix4f().rotationY(i * (float) Math.PI / 2);
            for (int tick = 0; tick < PERIOD; tick++) {
                double t = tick + .25;
                double a = Math.TAU * t / PERIOD;
                float h = (float) (ORBIT * Math.sin(a) / Math.sqrt(2));
                var expected = heading.transformDirection(new Vector3f(-h, h, (float) (-ORBIT * Math.cos(a))));
                var p = orbit(new Matrix4f(heading), t).getTranslation(new Vector3f());
                var other = orbit(new Matrix4f(heading), t + PERIOD / 2.).getTranslation(new Vector3f());
                assertTrue(p.equals(expected, 1e-4f));
                assertTrue(other.equals(p.negate(), 1e-4f));
                assertTrue(Math.abs(p.y) + ENVELOPE < MillenniumGeometry.SWEEP_RADIUS);
            }
        }
    }

    @Test
    void bothGirderMeshesLeaveRoomForTheFullScatteringEnvelope() {
        for (boolean detail : new boolean[]{false, true}) {
            var mesh = new ArrayList<Vector3f>();
            MillenniumGirders.emit(new MillenniumFixtures.Model((x, y, z, u, v, layer, part, id, edge, color) ->
                    mesh.add(new Vector3f((float) x, 0, (float) z)), MillenniumFixtures.Kind.GIRDER, 0), detail);
            assertFalse(mesh.isEmpty());
            // A common separating plane covers the entire triangle, including the
            // chord between two vertices on the curved inner wall.
            for (int i = 0; i < mesh.size(); i += 3) {
                var axis = new Vector3f(mesh.get(i)).add(mesh.get(i + 1)).add(mesh.get(i + 2)).normalize();
                for (int j = i; j < i + 3; j++) assertTrue(axis.dot(mesh.get(j)) > ORBIT + ENVELOPE);
            }
        }
    }

    @Test
    void interferenceTracksTheProjectedCentreWithTheSameDepthOnScaledDisplays() {
        var camera = new Matrix4f().translation(0, 0, -180);
        var projection = new Matrix4f().perspective(1.2f, 1.6f, .05f, 600);
        var orbit = orbit(new Matrix4f(), 0);
        var near = MillenniumInterference.project(camera, projection, orbit, -1, 0, 1280, 800);
        var far = MillenniumInterference.project(camera, projection, orbit, 1, 0, 1280, 800);
        assertNotNull(near);
        assertNotNull(far);
        assertEquals(640, near.x(), .01);
        assertEquals(400, near.y(), .01);
        assertTrue(near.front() < far.front() && near.radius() > far.radius());
        assertTrue(near.dx() > 0 && near.dy() < 0 && far.dx() < 0 && far.dy() > 0);
        assertEquals(.5, near.phase() - far.phase(), 1e-6);
        float scale = MillenniumMiniaturePose.BLOCK_SCALE;
        var miniature = MillenniumInterference.project(camera, new Matrix4f(projection).scale(scale),
                orbit, -1, 60, 1280, 800);
        assertNotNull(miniature);
        assertEquals(near.radius(), miniature.radius(), 1e-4);
        assertTrue(miniature.front() < near.front());
        assertEquals(near.phase(), miniature.phase());
        assertNull(MillenniumInterference.project(new Matrix4f(), projection, orbit, -1, 0, 1280, 800));
        assertNull(MillenniumInterference.project(camera, projection, orbit, 1, 0, 320, 200));
        assertNull(MillenniumInterference.project(new Matrix4f().translation(300, 0, -180),
                projection, orbit, -1, 0, 1280, 800));
    }

    @Test
    void eachSideHasTwoDistinctArcsAndOneContinuousLatitudeBelt() {
        for (int side : new int[]{0, 255}) {
            assertNotEquals(strip(side, ARC).getFirst().p, strip(side, ARC + 1).getFirst().p);
            for (int part : new int[]{ARC, ARC + 1, BELT}) {
                var path = strip(side, part);
                int steps = part == BELT ? 192 : 96;
                assertEquals(4 * steps, path.size());
                var p = path.getFirst().p;
                if (part == BELT) {
                    assertTrue(side == 0 ? p.y > 0 : p.y < 0);
                    assertTrue(Math.hypot(p.x, p.y) - p.z > ORBIT + ENVELOPE);
                } else {
                    assertEquals(ORBIT, p.x);
                    assertEquals(part == ARC ? -GUIDE_OFFSET : GUIDE_OFFSET, p.y);
                    assertTrue(Math.abs(p.y) > RADIUS);
                    assertTrue(Math.abs(p.y) + p.z < ENVELOPE);
                    assertTrue((ORBIT - GUIDE_OFFSET) * Math.cos(Math.PI / (2 * steps))
                            - p.z > MillenniumGeometry.SWEEP_RADIUS);
                }
                for (int i = 0; i < steps; i++) {
                    float from = (float) i / steps, to = (float) (i + 1) / steps;
                    assertEquals(List.of(new Vertex(p, from, -1, part, side), new Vertex(p, to, -1, part, side),
                            new Vertex(p, to, 1, part, side), new Vertex(p, from, 1, part, side)),
                            path.subList(4 * i, 4 * i + 4));
                }
            }
        }
    }
}
