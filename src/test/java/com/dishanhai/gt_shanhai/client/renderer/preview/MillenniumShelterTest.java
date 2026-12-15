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
                    assertEquals(part == SHIELD ? 11 : 16, a.length(), 1e-5);
                    assertTrue(new Vector3f(b).sub(a).cross(new Vector3f(c).sub(a)).dot(a) > 0);
                    assertTrue(edges.add(new Edge(a, b)));
                }
            }
            for (var edge : edges) assertTrue(edges.contains(new Edge(edge.b, edge.a)));
        }
    }

    @Test
    void orbitStartsAcrossTheEntranceAndClearsEveryWingAtAnyAngle() {
        assertEquals(2400, PERIOD);
        var start = orbit(new Matrix4f(), 0);
        assertTrue(start.getTranslation(new Vector3f()).equals(new Vector3f(0, HEIGHT, -ORBIT), 1e-4f));
        var opposite = orbit(new Matrix4f(), PERIOD / 2.);
        assertTrue(opposite.getTranslation(new Vector3f()).equals(new Vector3f(0, HEIGHT, ORBIT), 1e-4f));
        var quarter = new Matrix4f().rotationY((float) Math.PI / 2);
        double phase = PERIOD / 8. + .25;
        assertTrue(orbit(quarter, phase).equals(orbit(new Matrix4f(), PERIOD / 4. + phase), 1e-4f));
        assertTrue(orbit(new Matrix4f(), .25).equals(orbit(new Matrix4f(), 1e6 * PERIOD + .25), 1e-5f));
        assertEquals(-ORBIT * Math.sin(Math.TAU * .25 / PERIOD), orbit(new Matrix4f(), .25).m30(), 1e-5);
        assertTrue(Math.hypot(ORBIT, HEIGHT) + 16 < MillenniumFixtures.EXTENT);
        for (boolean detail : new boolean[]{false, true}) {
            MillenniumFixtures.emit((x, y, z, u, v, layer, part, id, edge, color) -> {
                if (layer == 5 + MillenniumFixtures.Kind.WING.ordinal()) {
                    assertTrue(2 + Math.hypot(x, Math.abs(y) - 2) < HEIGHT - 16);
                }
            }, detail);
        }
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
                    assertTrue(Math.hypot(p.x, p.y) > MillenniumGeometry.SWEEP_RADIUS);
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
