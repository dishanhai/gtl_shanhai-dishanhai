package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumGeometry;
import org.joml.Vector3f;

/** 四层球壳共用同一组角方向。以南极为中心做球极投影，保留伸过赤道的板尖。 */
final class MillenniumPanelMap {
    static final int SIZE = 512;
    private static final float SCALE = SIZE * .42f;
    private static final float FACE = 1f - MillenniumGeometry.BEVEL_INSET;

    private MillenniumPanelMap() {}

    static int[] pixels() {
        int[] pixels = new int[SIZE * SIZE];
        int index = 0;
        for (var panel : MillenniumGeometry.LAYERS.getFirst().panels()) {
            draw(pixels, panel, index++ * 73 & 255);
        }
        return pixels;
    }

    private static void draw(int[] pixels, MillenniumGeometry.Panel panel, int seed) {
        var n = panel.normal();
        var center = panel.center();
        var corners = panel.corners();
        var u = new Vector3f(corners.getFirst()).sub(center);
        float radius = u.length() * FACE;
        u.normalize();
        var v = n.cross(u, new Vector3f());
        var sides = new Vector3f[corners.size()];
        int x0 = SIZE, x1 = 0, y0 = SIZE, y1 = 0;
        var a = corners.getLast();
        for (int i = 0; i < sides.length; i++) {
            var b = corners.get(i);
            // Each supporting line is 1 at its edge and 0 at the panel centre.
            var side = new Vector3f(b).sub(a).cross(n);
            sides[i] = side.div(side.dot(b));
            float scale = SCALE / (b.length() - b.y());
            int x = (int) (SIZE * .5f + b.x() * scale);
            int y = (int) (SIZE * .5f + b.z() * scale);
            x0 = Math.min(x0, x);
            x1 = Math.max(x1, x);
            y0 = Math.min(y0, y);
            y1 = Math.max(y1, y);
            a = b;
        }

        // Invert the projection only within this panel's bounds. Pad for curved edges and filtering.
        float distance = n.dot(center);
        var ray = new Vector3f();
        for (int y = Math.max(0, y0 - 2); y <= Math.min(SIZE - 1, y1 + 2); y++) {
            float t = (y + .5f - SIZE * .5f) / SCALE;
            for (int x = Math.max(0, x0 - 2); x <= Math.min(SIZE - 1, x1 + 2); x++) {
                float s = (x + .5f - SIZE * .5f) / SCALE;
                ray.set(2 * s, s * s + t * t - 1, 2 * t);
                float depth = distance / ray.dot(n);
                ray.mul(depth);
                float edge = 0f;
                for (var side : sides) edge = Math.max(edge, ray.dot(side));
                float width = 2 * depth / (SCALE * radius);
                float coverage = filter(edge - 1f, width);
                if (coverage <= 0f) continue;
                float px = ray.dot(u) / radius, py = ray.dot(v) / radius;
                float bevel = filter(FACE - edge, width);
                float groove = filter(Math.abs(edge / FACE - .742f) - .022f, width);
                float lamp;
                if (panel.hub()) {
                    float r = (float) Math.sqrt(px * px + py * py);
                    lamp = filter(Math.min(r - .14f, Math.abs(r - .37f) - .045f), width);
                } else {
                    lamp = filter(Math.max(Math.abs(px) - .17f, Math.abs(Math.abs(py) - .344f) - .026f), width);
                }
                float light = Math.clamp(.50f + seed * (.40f / 255f) + .08f * px - .06f * py, .4f, 1f);
                int mask = Math.round(255 * coverage);
                pixels[y * SIZE + x] = mask | Math.round(mask * Math.max(bevel, groove)) << 8
                        | Math.round(mask * lamp) << 16 | Math.round(mask * light) << 24;
            }
        }
    }

    private static float filter(float distance, float width) {
        return Math.clamp(.5f - distance / width, 0f, 1f);
    }
}
