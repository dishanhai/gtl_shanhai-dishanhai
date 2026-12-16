package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumGeometry;
import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;

import static com.dishanhai.gt_shanhai.client.renderer.preview.MillenniumFacetMap.SIZE;
import static org.junit.jupiter.api.Assertions.*;

class MillenniumFacetMapTest {
    private static final float[] DATA = MillenniumFacetMap.pixels();
    private static final float EPS = 1e-5f;

    @Test
    void everyTexelHasTheThreeNearestDistinctNormalsInOrder() {
        var panels = MillenniumGeometry.LAYERS.getFirst().panels();
        assertEquals(4 * SIZE * (SIZE + panels.size()), DATA.length);
        for (int y = 0; y < SIZE; y++) for (int x = 0; x < SIZE; x++) {
            float u = ((x + .5f) / SIZE - .5f) / .42f;
            float v = ((y + .5f) / SIZE - .5f) / .42f;
            var ray = new Vector3f(2 * u, u * u + v * v - 1, 2 * v).normalize();
            int p = 4 * (y * SIZE + x);
            float previous = Float.POSITIVE_INFINITY;
            for (int j = 0; j < 3; j++) {
                int id = (int) DATA[p + j];
                assertEquals(id, DATA[p + j]);
                for (int k = 0; k < j; k++) assertNotEquals(id, DATA[p + k]);
                float dot = panels.get(id).normal().dot(ray);
                assertTrue(dot <= previous + 1e-6f);
                previous = dot;
            }
            for (int i = 0; i < panels.size(); i++) {
                if (DATA[p] == i || DATA[p + 1] == i || DATA[p + 2] == i) continue;
                assertTrue(panels.get(i).normal().dot(ray) <= previous + 1e-6f);
            }
        }
    }

    @Test
    void allFourLayersRecoverMeshUvsAndExactPolygonEdgesFromRays() {
        for (int layerIndex = 0; layerIndex < MillenniumGeometry.LAYERS.size(); layerIndex++) {
            var layer = MillenniumGeometry.LAYERS.get(layerIndex);
            // 外甲面扇形三角形的 UV 已按倒角前的全板归一化。
            var mesh = new ArrayList<Vector2f>();
            MillenniumMesh.emitLayer((x, y, z, u, v, l, material, seed, edge, fallback) -> {
                if (material == 0 || material == 3) mesh.add(new Vector2f(u, v));
            }, layerIndex);
            int vertex = 0;
            for (int i = 0; i < layer.panels().size(); i++) {
                var panel = layer.panels().get(i);
                int row = 4 * SIZE * (SIZE + i);
                assertEquals(panel.hub(), DATA[row + 7] < 0);
                assertEquals(1f, vector(row).length(), EPS);
                assertEquals(1f, vector(row + 4).length(), EPS);
                checkHit(layer, i, panel.center(), mesh.get(vertex), 0);
                var a = panel.corners().getLast();
                for (var b : panel.corners()) {
                    var uvA = mesh.get(vertex + 1);
                    var uvB = mesh.get(vertex + 2);
                    for (int j = 0; j <= 4; j++) {
                        float t = .25f * j;
                        checkHit(layer, i, new Vector3f(a).lerp(b, t), new Vector2f(uvA).lerp(uvB, t), 1);
                    }
                    checkHit(layer, i, panel.center().lerp(b, .5f), new Vector2f(uvB).mul(.5f), .5f);
                    vertex += 3;
                    a = b;
                }
            }
            assertEquals(mesh.size(), vertex);
        }
    }

    @Test
    void realCollectorRaysReachFurtherShellsThroughExistingOpenings() {
        assertCollectorHit(640, new Vector3f(4.056973f, -11.522746f, 16.749636f), 2, 46.78774f);
        assertCollectorHit(1300, new Vector3f(-6.574677f, 6.706824f, 20.699140f), 1, 92.51623f);
    }

    private static void assertCollectorHit(int tick, Vector3f eye, int expectedLayer, float distance) {
        // Main collector 0, blade 0. The sampled point is inside the actual upper wing.
        var pose = MillenniumSwarm.orbit(new Matrix4f(), tick).translate(MillenniumSwarm.RADIUS, 0f, -.22f)
                .rotateY(.24f);
        var origin = pose.transformPosition(1.22f, .05f, .085f, new Vector3f());
        var normal = pose.transformDirection(new Vector3f(0, 0, 1)).normalize();
        var eyeRay = new Vector3f(origin).sub(eye).normalize();
        assertTrue(eyeRay.dot(normal) < 0f);
        var reflected = eyeRay.reflect(normal);
        for (int layer = 3; layer > expectedLayer; layer--) {
            assertEquals(Float.POSITIVE_INFINITY, nearLining(origin, reflected, tick, layer));
        }
        assertEquals(distance, nearLining(origin, reflected, tick, expectedLayer), .003f);
    }

    private static float nearLining(Vector3fc origin, Vector3fc ray, int tick, int layerIndex) {
        var layer = MillenniumGeometry.LAYERS.get(layerIndex);
        var inverse = layer.orientation(tick).conjugate();
        var p = inverse.transform(new Vector3f(origin));
        var d = inverse.transform(new Vector3f(ray));
        float closest = Float.POSITIVE_INFINITY;
        for (int i = 0; i < layer.panels().size(); ++i) {
            int row = 4 * SIZE * (SIZE + i);
            var panel = layer.panels().get(i);
            var n = vector(row);
            float along = n.dot(d);
            if (along <= .045f) continue;
            float depth = DATA[row + 3] * layer.radius() - panel.thickness();
            float t = (depth - n.dot(p)) / along;
            if (t <= 0f || t >= closest) continue;
            var hit = new Vector3f(p).fma(t,d);
            var u = vector(row + 4);
            var v = n.cross(u,new Vector3f());
            float scale = Math.abs(DATA[row + 7]) * layer.radius();
            float x = hit.dot(u) / scale, y = hit.dot(v) / scale;
            float edge = Float.NEGATIVE_INFINITY;
            for (int j = row + 8; j < row + 20; j += 2) edge = Math.max(edge, x * DATA[j] + y * DATA[j + 1]);
            if (edge <= 1f) closest = t;
        }
        return closest;
    }

    @Test
    void obliqueLouverFootprintKeepsResolvedColumnsWithoutSharpeningTheOtherAxis() {
        // One-pixel reflected ray steps at 70 degrees / 1000 pixels. Tangent projections
        // compare against actual intersections of neighbouring rays, not an atlas derivative.
        var origin = new Vector3f(56.300326f, -93.597484f, -43.367439f);
        var eye = new Vector3f(52.85316f, -89.35120f,-45.60647f);
        var normal = new Vector3f(-.47907017f,.79643876f,.36902178f);
        var layer = MillenniumGeometry.LAYERS.get(1);
        var inverse = layer.orientation(1300).conjugate();
        var ray = new Vector3f(origin).sub(eye).normalize();
        var d = inverse.transform(new Vector3f(ray).reflect(normal));
        var p = inverse.transform(new Vector3f(origin));
        // Match the actual plane by its best interior UV hit, not the insertion ID.
        int chosen = -1;
        float nearest = Float.POSITIVE_INFINITY;
        for (int i = 0; i < layer.panels().size(); ++i) {
            int row = 4 * SIZE * (SIZE + i);
            var n = vector(row);
            float incidence = n.dot(d);
            if (incidence >= -.045f) continue;
            float t = (DATA[row + 3] * layer.radius() - n.dot(p)) / incidence;
            if (t <= 0 || t >= nearest) continue;
            var u = vector(row + 4); var v = n.cross(u,new Vector3f());
            var hit = new Vector3f(p).fma(t,d);
            float scale = layer.radius() * Math.abs(DATA[row + 7]);
            float x = hit.dot(u) / scale, y = hit.dot(v) / scale;
            if (!(Math.abs(x) < .455f * .895f && Math.abs(y) < .222f * .895f)) continue;
            chosen = row; nearest = t;
        }
        assertTrue(chosen >= 0);
        assertEquals(71.6927f, nearest, .006f);
        var n = vector(chosen); var u = vector(chosen + 4); var v = n.cross(u,new Vector3f());
        float scale = Math.abs(DATA[chosen + 7]) * layer.radius() * .895f;
        var east = ray.cross(new Vector3f(0,1,0), new Vector3f()).normalize();
        var up = east.cross(ray, new Vector3f()).normalize();
        float step = (float) (2 * Math.tan(Math.toRadians(35)) / 1000);
        var spans = new Vector2f();
        for (var direction : new Vector3f[] {east,up}) {
            var varied = new Vector3f(ray).fma(step, direction).normalize();
            float eyeToSurface = new Vector3f(origin).sub(eye).dot(normal) / varied.dot(normal);
            var shiftedP = inverse.transform(new Vector3f(eye).fma(eyeToSurface,varied));
            var shiftedR = inverse.transform(varied.reflect(normal));
            var shift = new Vector3f(shiftedP).sub(p).fma(nearest, new Vector3f(shiftedR).sub(d));
            var projected = shift.fma(-n.dot(shift) / n.dot(d),d);
            var actual = shiftedP.fma((DATA[chosen + 3] * layer.radius()-n.dot(shiftedP))/n.dot(shiftedR),shiftedR)
                    .sub(new Vector3f(p).fma(nearest,d));
            assertEquals(actual.dot(u) / scale, projected.dot(u) / scale, .0007f);
            assertEquals(actual.dot(v) / scale, projected.dot(v) / scale, .0007f);
            spans.add(Math.abs(projected.dot(u) / scale),Math.abs(projected.dot(v) / scale));
        }
        assertTrue(.58f * spans.x < .014f);
        assertTrue(.58f * spans.y > .067f);
    }

    private static Vector3f vector(int p) {
        return new Vector3f(DATA[p], DATA[p + 1], DATA[p + 2]);
    }

    private static void checkHit(MillenniumGeometry.Layer layer, int i, Vector3fc point, Vector2f uv, float edge) {
        var ray = point.normalize(new Vector3f());
        int x = (int) (SIZE * (.5f + .42f * ray.x / (1 - ray.y)));
        int y = (int) (SIZE * (.5f + .42f * ray.z / (1 - ray.y)));
        assertTrue(x >= 0 && x < SIZE && y >= 0 && y < SIZE);
        int p = 4 * (y * SIZE + x);
        assertTrue(DATA[p] == i || DATA[p + 1] == i || DATA[p + 2] == i);

        int row = 4 * SIZE * (SIZE + i);
        var n = vector(row);
        var u = vector(row + 4);
        var v = n.cross(u, new Vector3f());
        float depth = DATA[row + 3] * layer.radius();
        float scale = Math.abs(DATA[row + 7]) * layer.radius();
        var hit = ray.mul(depth / n.dot(ray));
        assertTrue(hit.distance(point) < 5e-5f);
        var delta = hit.fma(-depth, n);
        float a = u.dot(delta) / scale, b = v.dot(delta) / scale;
        assertEquals(uv.x, a, EPS);
        assertEquals(uv.y, b, EPS);
        float max = Float.NEGATIVE_INFINITY;
        for (int j = row + 8; j < row + 20; j += 2) max = Math.max(max, a * DATA[j] + b * DATA[j + 1]);
        assertEquals(edge, max, EPS);
    }
}
