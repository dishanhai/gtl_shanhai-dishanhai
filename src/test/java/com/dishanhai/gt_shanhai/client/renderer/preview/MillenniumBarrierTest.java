package com.dishanhai.gt_shanhai.client.renderer.preview;

import org.joml.Intersectionf;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

import static com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumGeometry.CAGE_RADIUS;
import static org.junit.jupiter.api.Assertions.*;

class MillenniumBarrierTest {
    private record Vertex(Vector3f p, float u, float v, int seed, int edge) {}
    private record Edge(Vector3f from, Vector3f to) {}

    private final List<Vertex> shell = new ArrayList<>(), steam = new ArrayList<>(), beams = new ArrayList<>();

    MillenniumBarrierTest() {
        MillenniumShelter.emitBarrier((x, y, z, u, v, layer, material, seed, edge, color) -> {
            assertEquals(10, layer);
            var vertex = new Vertex(new Vector3f((float) x, (float) y, (float) z), u, v, seed, edge);
            assertTrue(vertex.p.isFinite());
            switch (material) {
                case 21 -> shell.add(vertex);
                case 22 -> steam.add(vertex);
                case 27 -> beams.add(vertex);
                default -> fail("Unexpected barrier material " + material);
            }
        });
    }

    private static Vector3f normal(Vector3f a, Vector3f b, Vector3f c) {
        return new Vector3f(b).sub(a).cross(new Vector3f(c).sub(a));
    }

    @Test
    void outwardClosedBarrierCatchesEveryRotatingBeamEvenBetweenVertices() {
        assertFalse(shell.isEmpty());
        var edges = new HashSet<Edge>();
        float inradius = CAGE_RADIUS;
        for (int i = 0; i < shell.size(); i += 4) {
            for (int j = 0; j < 4; j++) {
                var a = shell.get(i + j).p;
                var b = shell.get(i + (j + 1) % 4).p;
                var c = shell.get(i + (j + 2) % 4).p;
                assertEquals(CAGE_RADIUS, a.length(), 1e-5);
                assertTrue(edges.add(new Edge(a, b)));
                float depth = normal(a, b, c).normalize().dot(a);
                assertTrue(depth > 0);
                if (j % 2 == 0) inradius = Math.min(inradius, depth);
            }
        }
        for (var edge : edges) assertTrue(edges.contains(new Edge(edge.to, edge.from)));
        // 光路旋转，球面网格固定。端环进入实际三角面的内切球，才能消除所有姿态下的悬空缝隙。
        for (var beam : beams) {
            if (beam.v == 0) assertTrue(beam.p.length() < inradius, beam::toString);
            else assertTrue(beam.p.length() > CAGE_RADIUS);
        }
    }

    @Test
    void sixProjectorsConnectOutwardWoundTubesToTheirOwnLensAndThreeClaws() {
        var lights = new ArrayList<Vertex>();
        MillenniumStabilizers.emit((x, y, z, u, v, layer, material, seed, edge, color) -> {
            if (material == 26) lights.add(new Vertex(new Vector3f((float) x, (float) y, (float) z), u, v, seed, edge));
        });
        int tubeSize = 8 * 4;
        assertEquals(6 * 2 * 3 * tubeSize, beams.size());
        for (int axis = 0; axis < 6; axis++) for (int branch = 0; branch < 2; branch++) {
            int id = axis, kind = branch;
            var path = beams.stream().filter(p -> p.seed == id && p.u == kind).toList();
            var contacts = lights.stream().filter(p -> p.seed == id && p.edge == (kind == 0 ? 255 : 128)).toList();
            assertEquals(3 * tubeSize, path.size());
            var ports = new HashSet<Integer>();
            for (int i = 0; i < path.size(); i += tubeSize) {
                var end = new Vector3f();
                for (int j = 0; j < tubeSize; j += 4) end.add(path.get(i + j).p);
                end.div(8);
                assertEquals(kind == 0 ? .28 : 1.13, Math.hypot(end.x, end.y), .02);
                assertTrue(ports.add((int) Math.round(Math.atan2(end.y, end.x) * 3 / Math.TAU)));
                for (int j = 0; j < tubeSize; j += 4) {
                    var a = path.get(i + j);
                    var b = path.get(i + j + 1);
                    var c = path.get(i + j + 2);
                    var d = path.get(i + j + 3);
                    assertTrue(a.v == 0 && b.v == 0 && c.v == 1 && d.v == 1);
                    int next = i + (j + 4) % tubeSize;
                    assertTrue(b.p.equals(path.get(next).p, 1e-6f));
                    assertTrue(c.p.equals(path.get(next + 3).p, 1e-6f));
                    var outward = new Vector3f(a.p).sub(end);
                    assertTrue(normal(a.p, b.p, c.p).dot(outward) > 0);
                    assertTrue(normal(a.p, c.p, d.p).dot(outward) > 0);
                    assertTrue(touchesLight(project(a), project(d), contacts), d::toString);
                }
            }
        }
    }

    // 与顶点着色器的轴向变换一致。光束和稳定器随后共用同一光笼旋转。
    private static Vector3f project(Vertex vertex) {
        var p = new Vector3f(vertex.p);
        if (vertex.seed % 2 == 1) p.mul(-1, 1, -1);
        return switch (vertex.seed / 2) {
            case 0 -> new Vector3f(p.z, p.x, p.y);
            case 1 -> new Vector3f(p.y, p.z, p.x);
            default -> p;
        };
    }

    private static boolean touchesLight(Vector3f from, Vector3f to, List<Vertex> contacts) {
        var tip = new Vector3f(from).lerp(to, 1.001f);
        for (int i = 0; i < contacts.size(); i += 3) {
            if (Intersectionf.testLineSegmentTriangle(from, tip, contacts.get(i).p,
                    contacts.get(i + 1).p, contacts.get(i + 2).p, 1e-7f)) return true;
        }
        return false;
    }

    @Test
    void steamBillboardsStartAtDistinctUpperHemisphereRainContacts() {
        var anchors = new HashSet<Vector3f>();
        int[] bands = new int[4];
        assertEquals(576 * 4, steam.size());
        for (int i = 0; i < steam.size(); i += 4) {
            var anchor = steam.get(i);
            var p = anchor.p;
            assertTrue(anchors.add(p));
            assertTrue(p.y > 0);
            assertEquals(CAGE_RADIUS, p.length(), 1e-5);
            bands[(int) (4 * (p.x * p.x + p.z * p.z) / (CAGE_RADIUS * CAGE_RADIUS))]++;
            for (int j = 0; j < 4; j++) {
                assertEquals(new Vertex(p, j == 1 || j == 2 ? 1 : -1, j < 2 ? -1 : 1,
                        anchor.seed, anchor.edge), steam.get(i + j));
            }
        }
        assertArrayEquals(new int[]{144, 144, 144, 144}, bands);
    }
}
