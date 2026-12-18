package com.dishanhai.gt_shanhai.client.renderer.preview;

import org.joml.Vector3f;

import static com.dishanhai.gt_shanhai.client.renderer.preview.MillenniumFixtures.*;

/** 管道、抱箍和灯座共用控制舱朝向。所有顶点在上传时已变换到星心坐标。 */
final class MillenniumConduit {
    private static final double RADIUS = 145.48;
    private static final int SIDES = 8;
    // 每个象限绕开 22.5° 和 67.5° 的翼座、45° 的塔座，以及控制舱左右的承座。
    private static final double[] CLAMPS = {0, 7.5, 37.5, 52.5, 82.5};
    private static final double[] LIGHTS = {17.5, 30, 40, 50, 60, 72.5};

    private MillenniumConduit() {}

    static float sweep(double tick) {
        return (float) (Math.TAU * (tick % 120) / 120);
    }

    static void emit(MillenniumMesh.Sink out, boolean detail) {
        tube(out, detail ? 288 : 144);
        var pipe = new Model(out, Kind.PIPE, 0);
        for (int quadrant = 0; quadrant < 4; quadrant++) {
            for (double angle : CLAMPS) collar(pipe, quadrant * 90 + angle, detail);
            for (int i = 0; i < LIGHTS.length; i++) {
                double a = Math.toRadians(quadrant * 90 + LIGHTS[i]);
                double c = Math.cos(a), s = Math.sin(a);
                MillenniumMesh.Sink local = (x, y, z, u, v, layer, paint, id, edge, fallback) ->
                        out.put((146.05 + x) * c + z * s, y + MillenniumGirders.DECK_HEIGHT, z * c - (146.05 + x) * s,
                                u, v, layer, paint, id, edge, fallback);
                beacon(new Model(local, Kind.BEACON, quadrant * LIGHTS.length + i), detail);
            }
        }
    }

    // 正面 ±5° 平直下穿，至 ±17.5° 平滑升回环面。截面随纵坡倾斜，弯处不压扁。
    private static double ramp(double degrees) {
        return Math.clamp((Math.abs(Math.IEEEremainder(degrees, 360)) - 5) / 12.5, 0., 1.);
    }

    private static double height(double t) {
        return -11 + 11 * t * t * (3 - 2 * t);
    }

    private static Vector3f[] profile(double degrees, double width, double rise) {
        double a = Math.toRadians(Math.IEEEremainder(degrees, 360));
        double c = Math.cos(a), s = Math.sin(a), t = ramp(degrees);
        double slope = Math.copySign(66 * t * (1 - t) / (RADIUS * Math.toRadians(12.5)), a);
        double vertical = rise / Math.hypot(1, slope);
        var ring = new Vector3f[SIDES];
        for (int i = 0; i < SIDES; i++) {
            double angle = Math.TAU * (i + .5) / SIDES;
            double r = RADIUS + width * Math.cos(angle), dy = vertical * Math.sin(angle);
            ring[i] = new Vector3f((float) (r * c + s * dy * slope), (float) (height(t) + dy),
                    (float) (-r * s + c * dy * slope));
        }
        return ring;
    }

    private static void tube(MillenniumMesh.Sink out, int segments) {
        double step = 360. / segments, span = Math.TAU * RADIUS / segments;
        double[] arc = new double[segments + 1];
        for (int i = 0; i < segments; i++) {
            double dy = height(ramp((i + 1) * step)) - height(ramp(i * step));
            arc[i + 1] = arc[i] + Math.hypot(span, dy);
        }
        // U 按中线弧长递增。V 从径向外侧转向上方 22.5° 处起算，首尾共享位置但各用自己的 UV。
        var first = profile(0, .55, .66);
        var a = first;
        for (int i = 0; i < segments; i++) {
            var b = i + 1 == segments ? first : profile((i + 1) * step, .55, .66);
            float u0 = (float) (arc[i] / arc[segments]), u1 = (float) (arc[i + 1] / arc[segments]);
            for (int j = 0; j < SIDES; j++) {
                int k = (j + 1) % SIDES;
                float v0 = (float) j / SIDES, v1 = (float) (j + 1) / SIDES;
                flow(out, a[j], u0, v0);
                flow(out, b[j], u1, v0);
                flow(out, b[k], u1, v1);
                flow(out, a[j], u0, v0);
                flow(out, b[k], u1, v1);
                flow(out, a[k], u0, v1);
            }
            a = b;
        }
    }

    private static void flow(MillenniumMesh.Sink out, Vector3f p, float u, float v) {
        out.put(p.x, p.y, p.z, u, v, 5 + Kind.PIPE.ordinal(), Paint.FLOW.ordinal(), 0, 255, 0);
    }

    private static void collar(Model m, double a, boolean detail) {
        var start = profile(a - .30, .69, .85);
        var end = profile(a + .30, .69, .85);
        if (detail) {
            var left = profile(a - .08, .69, .85);
            var right = profile(a + .08, .69, .85);
            band(m, Paint.SILVER, start, left);
            band(m, Paint.VIOLET, left, right);
            band(m, Paint.SILVER, right, end);
        } else {
            band(m, Paint.SILVER, start, end);
        }
        caps(m, start, end);
    }

    private static void beacon(Model m, boolean detail) {
        if (detail) {
            m.box(Paint.ARMOR, -.29, .40, 0, 1.42, .90, 2.14);
            m.box(Paint.VIOLET, .43, .41, 0, .08, .15, 1.65);
            m.box(Paint.INSET, 0, 1.16, 0, .56, 1.13, .58);
            for (int sign = -1; sign <= 1; sign += 2) {
                m.beam(Paint.SILVER, 0, .75, sign * .87, 0, 1.76, sign * .23, .36, .27);
            }
        } else {
            m.box(Paint.ARMOR, -.15, .84, 0, .86, 1.76, 1.12);
        }
        int n = detail ? 8 : 6;
        var foot = lens(n, 1.54, .41);
        var lower = lens(n, 1.92, .73);
        var belt = lens(n, 2.40, .73);
        var rim = lens(n, 2.60, .73);
        var upper = lens(n, 3.68, .73);
        var cap = lens(n, 3.95, .37);
        band(m, Paint.SILVER, foot, lower);
        band(m, Paint.WHITE, lower, belt);
        band(m, Paint.INSET, belt, rim);
        band(m, Paint.RED, rim, upper);
        band(m, Paint.SILVER, upper, cap);
        caps(m, foot, cap);
    }

    private static Vector3f[] lens(int sides, double y, double radius) {
        var ring = new Vector3f[sides];
        for (int i = 0; i < sides; i++) {
            double a = Math.TAU * (i + .5) / sides;
            ring[i] = new Vector3f((float) (radius * Math.cos(a)), (float) y, (float) (radius * Math.sin(a)));
        }
        return ring;
    }

    private static void band(Model m, Paint paint, Vector3f[] a, Vector3f[] b) {
        for (int i = 0; i < a.length; i++) {
            int j = (i + 1) % a.length;
            m.quad(paint, a[i], b[i], b[j], a[j]);
        }
    }

    private static void caps(Model m, Vector3f[] a, Vector3f[] b) {
        for (int i = 1; i < a.length - 1; i++) {
            m.tri(Paint.ARMOR, a[0], a[i], a[i + 1]);
            m.tri(Paint.ARMOR, b[0], b[i + 1], b[i]);
        }
    }
}
