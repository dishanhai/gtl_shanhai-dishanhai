package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumGeometry;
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
