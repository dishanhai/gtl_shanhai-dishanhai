package com.dishanhai.gt_shanhai.client.gui.recipe;

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumGeometry;
import org.joml.Vector3fc;

/** Stereographic shell in RGBA, plus an orthographic wire cage in the unused top-left corner. */
public final class MillenniumRecipeAtlas {
    public static final int SIZE = 1024;
    private static final int CAGE_SIZE = 144;
    private static final float CAGE_SCALE = 68f / MillenniumGeometry.CAGE_RADIUS;

    private MillenniumRecipeAtlas() {}

    /** Row zero is v=0. RG encode the panel normal's XZ, B the edge inset and A the panel kind. */
    public static byte[] bake() {
        byte[] pixels = new byte[SIZE * SIZE * 4];
        for (var panel : MillenniumGeometry.LAYERS.getFirst().panels()) {
            var normal = panel.normal();
            var center = project(normal);
            var previous = project(panel.corners().getLast());
            byte r = unorm(.5f + .5f * normal.x()), g = unorm(.5f + .5f * normal.z());
            byte kind = (byte) (panel.hub() ? 255 : 128);
            for (var corner : panel.corners()) {
                var next = project(corner);
                triangle(pixels, center, previous, next, r, g, kind);
                previous = next;
            }
        }
        for (var strut : MillenniumGeometry.CAGE) cage(pixels, strut.from(), strut.to());
        return pixels;
    }

    private record Point(float x, float y) {}

    private static Point project(Vector3fc p) {
        // Divide by the length once in the projection denominator, leaving shared geometry untouched.
        float scale = SIZE * .47f / (p.length() - p.y());
        return new Point(SIZE * .5f + p.x() * scale, SIZE * .5f + p.z() * scale);
    }

    private static byte unorm(float value) {
        return (byte) Math.round(Math.clamp(value, 0f, 1f) * 255);
    }

    private static void triangle(byte[] pixels, Point center, Point a, Point b, byte r, byte g, byte kind) {
        int left = Math.max(0, (int) Math.min(center.x, Math.min(a.x, b.x)));
        int right = Math.min(SIZE - 1, (int) Math.max(center.x, Math.max(a.x, b.x)));
        int top = Math.max(0, (int) Math.min(center.y, Math.min(a.y, b.y)));
        int bottom = Math.min(SIZE - 1, (int) Math.max(center.y, Math.max(a.y, b.y)));
        float ax = a.x - center.x, ay = a.y - center.y;
        float bx = b.x - center.x, by = b.y - center.y;
        float inverse = 1f / (ax * by - ay * bx);
        for (int y = top; y <= bottom; y++) {
            float dy = y + .5f - center.y;
            for (int x = left; x <= right; x++) {
                float dx = x + .5f - center.x;
                float u = (dx * by - dy * bx) * inverse;
                float v = (dy * ax - dx * ay) * inverse;
                // The center's barycentric weight reaches zero only at the outer edge of the fan.
                float inset = 1f - u - v;
                if (u < 0 || v < 0 || inset < 0) continue;
                int index = (y * SIZE + x) * 4;
                pixels[index] = r;
                pixels[index + 1] = g;
                pixels[index + 2] = unorm(inset);
                pixels[index + 3] = kind;
            }
        }
    }

    private static void cage(byte[] pixels, Vector3fc a, Vector3fc b) {
        float ax = 72 + a.x() * CAGE_SCALE, ay = 72 + a.y() * CAGE_SCALE;
        float bx = 72 + b.x() * CAGE_SCALE, by = 72 + b.y() * CAGE_SCALE;
        if (a.z() * b.z() < 0) {
            float t = a.z() / (a.z() - b.z());
            float x = ax + t * (bx - ax), y = ay + t * (by - ay);
            segment(pixels, ax, ay, x, y, a.z() >= 0 ? 0 : 1);
            segment(pixels, x, y, bx, by, b.z() >= 0 ? 0 : 1);
        } else {
            segment(pixels, ax, ay, bx, by, a.z() + b.z() >= 0 ? 0 : 1);
        }
    }

    /** Front (+Z) and back (-Z) coverage are independent, with a one-pixel antialiasing ramp. */
    private static void segment(byte[] pixels, float ax, float ay, float bx, float by, int channel) {
        int left = Math.max(0, (int) Math.min(ax, bx) - 1);
        int right = Math.min(CAGE_SIZE - 1, (int) Math.max(ax, bx) + 1);
        int top = Math.max(0, (int) Math.min(ay, by) - 1);
        int bottom = Math.min(CAGE_SIZE - 1, (int) Math.max(ay, by) + 1);
        float dx = bx - ax, dy = by - ay;
        float lengthSquared = dx * dx + dy * dy;
        for (int y = top; y <= bottom; y++) {
            for (int x = left; x <= right; x++) {
                float px = x + .5f - ax, py = y + .5f - ay;
                float t = lengthSquared == 0 ? 0 : Math.clamp((px * dx + py * dy) / lengthSquared, 0f, 1f);
                px -= t * dx;
                py -= t * dy;
                byte coverage = unorm(.625f + .5f - (float) Math.sqrt(px * px + py * py));
                int index = (y * SIZE + x) * 4 + channel;
                if (Byte.toUnsignedInt(coverage) > Byte.toUnsignedInt(pixels[index])) pixels[index] = coverage;
            }
        }
    }
}
