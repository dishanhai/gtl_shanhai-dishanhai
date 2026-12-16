package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumGeometry;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import java.util.Arrays;

/** 四层共用的局部方向索引和板面方程。RGBA32F，按行排列，着色器以整数坐标读取。 */
final class MillenniumFacetMap {
    static final int SIZE = 128;

    private MillenniumFacetMap() {}

    static float[] pixels() {
        var layer = MillenniumGeometry.LAYERS.getFirst();
        int count = layer.panels().size();
        float[] pixels = new float[SIZE * (SIZE + count) * 4];
        var normals = new Vector3fc[count];
        for (int i = 0; i < count; i++) {
            var panel = layer.panels().get(i);
            normals[i] = panel.normal();
            writePanel(pixels, (SIZE + i) * SIZE * 4, panel, layer.radius());
        }

        // Inverse of panelMask's stereographic projection. Common length cancels in the ranking.
        float[] best = new float[3];
        for (int y = 0; y < SIZE; y++) {
            float t = (y + .5f - SIZE * .5f) / (.42f * SIZE);
            for (int x = 0; x < SIZE; x++) {
                float s = (x + .5f - SIZE * .5f) / (.42f * SIZE);
                int p = (y * SIZE + x) * 4;
                Arrays.fill(best, Float.NEGATIVE_INFINITY);
                for (int i = 0; i < count; i++) {
                    float dot = normals[i].dot(2 * s, s * s + t * t - 1, 2 * t);
                    if (dot <= best[2]) continue;
                    int slot = 2;
                    while (slot > 0 && dot > best[slot - 1]) {
                        best[slot] = best[slot - 1];
                        pixels[p + slot] = pixels[p + slot - 1];
                        slot--;
                    }
                    best[slot] = dot;
                    pixels[p + slot] = i;
                }
            }
        }
        return pixels;
    }

    private static void writePanel(float[] data, int row, MillenniumGeometry.Panel panel, float radius) {
        var center = panel.center();
        var corners = panel.corners();
        var n = panel.normal();
        var u = new Vector3f(corners.getFirst()).sub(center);
        float scale = u.length();
        u.normalize();
        var v = n.cross(u, new Vector3f());
        data[row] = n.x();
        data[row + 1] = n.y();
        data[row + 2] = n.z();
        data[row + 3] = center.length() / radius;
        data[row + 4] = u.x;
        data[row + 5] = u.y;
        data[row + 6] = u.z;
        data[row + 7] = (panel.hub() ? -scale : scale) / radius;

        // Solve dot(side, a) = dot(side, b) = 1 in MillenniumMesh.plate's full-width UV frame.
        var delta = new Vector3f(corners.getLast()).sub(center);
        float ax = u.dot(delta) / scale, ay = v.dot(delta) / scale;
        int k = row + 8;
        for (var corner : corners) {
            delta.set(corner).sub(center);
            float bx = u.dot(delta) / scale, by = v.dot(delta) / scale;
            float det = ax * by - ay * bx;
            data[k++] = (by - ay) / det;
            data[k++] = (ax - bx) / det;
            ax = bx;
            ay = by;
        }
        if (panel.hub()) System.arraycopy(data, row + 8, data, k, 2);
    }
}
