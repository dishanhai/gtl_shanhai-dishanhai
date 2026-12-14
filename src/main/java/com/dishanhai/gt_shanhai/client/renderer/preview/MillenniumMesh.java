package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumGeometry;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumRing;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import java.util.List;

/** 世界与加载页按同一顶点顺序、UV、倒角和材质编号构建。两者各自持有 GPU 资源。 */
public final class MillenniumMesh {
    public static final List<String> TRANSFORMS = List.of("Outer", "Middle", "Inner", "Veil");
    public static final List<String> MATERIALS = List.of("armor", "reflector", "rim", "joint", "lattice", "signal");
    private static final int LATITUDES = 48;

    private MillenniumMesh() {}

    @FunctionalInterface
    public interface Sink {
        void put(double x, double y, double z, float u, float v, int layer, int material, int seed, int edge, int fallback);
    }

    public static void emitLayer(Sink out, int index) {
        if (index < TRANSFORMS.size()) {
            int seed = 0;
            for (var panel : MillenniumGeometry.LAYERS.get(index).panels()) {
                plate(out, panel, index, seed++ * 73 & 255);
            }
            return;
        }
        emitCage(out);
        emitCore(out);
    }

    public static void emitCage(Sink out) {
        int seed = 0;
        for (var edge : MillenniumGeometry.CAGE) strut(out, edge, seed++ * 47 & 255);
    }

    public static void emitCore(Sink out) {
        for (int j = 0; j < LATITUDES; j++) for (int i = 0; i < 2 * LATITUDES; i++) {
            // 球面纬线到达极点时只提交一枚三角形。
            if (j > 0) {
                star(out, i, j);
                star(out, i, j + 1);
                star(out, i + 1, j);
            }
            if (j + 1 < LATITUDES) {
                star(out, i + 1, j);
                star(out, i, j + 1);
                star(out, i + 1, j + 1);
            }
        }
    }

    private static void plate(Sink out, MillenniumGeometry.Panel panel, int layer, int seed) {
        var n = panel.normal();
        var center = panel.center();
        var points = panel.corners();
        float radius = points.getFirst().distance(center);
        var u = new Vector3f(points.getFirst()).sub(center).normalize();
        var v = n.cross(u, new Vector3f());
        var back = new Vector3f(center).fma(-panel.thickness(), n);
        Vector3fc a = points.getLast();
        for (Vector3fc b : points) {
            var p = new Vector3f(a).lerp(center, MillenniumGeometry.BEVEL_INSET);
            var q = new Vector3f(b).lerp(center, MillenniumGeometry.BEVEL_INSET);
            var e = new Vector3f(a).fma(-MillenniumGeometry.BEVEL_DEPTH, n);
            var f = new Vector3f(b).fma(-MillenniumGeometry.BEVEL_DEPTH, n);
            var h = new Vector3f(a).fma(-panel.thickness(), n);
            var k = new Vector3f(b).fma(-panel.thickness(), n);
            float ax = u.dot(new Vector3f(a).sub(center)) / radius, ay = v.dot(new Vector3f(a).sub(center)) / radius;
            float bx = u.dot(new Vector3f(b).sub(center)) / radius, by = v.dot(new Vector3f(b).sub(center)) / radius;
            int outside = panel.hub() ? 3 : 0;
            vertex(out, center, 0, 0, layer, outside, seed, 0);
            vertex(out, p, ax, ay, layer, outside, seed, 255);
            vertex(out, q, bx, by, layer, outside, seed, 255);
            int inside = panel.hub() ? 8 : 1;
            vertex(out, back, 0, 0, layer, inside, seed, 0);
            vertex(out, k, bx, by, layer, inside, seed, 255);
            vertex(out, h, ax, ay, layer, inside, seed, 255);
            band(out, p, e, f, q, layer, 7, seed);
            band(out, e, h, k, f, layer, 2, seed);
            a = b;
        }
    }

    private static void strut(Sink out, MillenniumGeometry.Strut edge, int seed) {
        var a = edge.from();
        var b = edge.to();
        var u = edge.u();
        var v = edge.v();
        var prev = new Vector3f(u);
        for (var axis : List.of(v, new Vector3f(u).negate(), new Vector3f(v).negate(), u)) {
            band(out, new Vector3f(a).add(prev), new Vector3f(a).add(axis),
                    new Vector3f(b).add(axis), new Vector3f(b).add(prev), 4, 4, seed);
            prev = axis;
        }
    }

    private static void star(Sink out, int i, int j) {
        double a = Math.PI * i / LATITUDES, b = Math.PI * ((double) j / LATITUDES - .5);
        double r = Math.cos(b) * MillenniumGeometry.CORE_RADIUS;
        out.put(Math.cos(a) * r, Math.sin(b) * MillenniumGeometry.CORE_RADIUS, Math.sin(a) * r,
                0, 0, 5, 5, 0, 255, 0xffdf00ff | (115 + j * 128 / LATITUDES) << 8);
    }

    private static void band(Sink out, Vector3fc a, Vector3fc b, Vector3fc c, Vector3fc d,
                             int layer, int material, int seed) {
        vertex(out, a, 0, 0, layer, material, seed, 0);
        vertex(out, b, 0, 1, layer, material, seed, 255);
        vertex(out, c, 1, 1, layer, material, seed, 255);
        vertex(out, a, 0, 0, layer, material, seed, 0);
        vertex(out, c, 1, 1, layer, material, seed, 255);
        vertex(out, d, 1, 0, layer, material, seed, 0);
    }

    private static void vertex(Sink out, Vector3fc p, float x, float y, int layer,
                               int material, int seed, int radius) {
        out.put(p.x(), p.y(), p.z(), x, y, layer, material, seed, radius, switch (material) {
            case 0 -> 0xff1c2031;
            case 1 -> 0xffd2c9ed;
            case 3, 8 -> 0xffa1274a;
            case 4 -> 0xff9766d4;
            default -> 0xff484863;
        });
    }

    public static void emitRing(Sink out, MillenniumRing.Piece piece) {
        var center = piece.center();
        var points = piece.top();
        float height = piece.height() * .5f;
        // Face UV axes follow the tangent and the radius. The sockets mirror towards the fixed host.
        float length = center.length();
        float x = center.x / length, z = center.z / length;
        float sign = piece.part() == MillenniumRing.Part.SOCKET || piece.part() == MillenniumRing.Part.ARM
                ? Math.signum(-center.z) : 1;
        float left = Float.POSITIVE_INFINITY, right = -left, inner = left, outer = -left;
        for (Vector3fc p : points) {
            float u = sign * (p.x() * z - p.z() * x), v = p.x() * x + p.z() * z;
            left = Math.min(left, u);
            right = Math.max(right, u);
            inner = Math.min(inner, v);
            outer = Math.max(outer, v);
        }
        var a = points.getLast();
        float midU = -left / (right - left), midV = (length - inner) / (outer - inner);
        for (var b : points) {
            float u = (sign * (a.x() * z - a.z() * x) - left) / (right - left);
            float v = (a.x() * x + a.z() * z - inner) / (outer - inner);
            float t = (sign * (b.x() * z - b.z() * x) - left) / (right - left);
            float w = (b.x() * x + b.z() * z - inner) / (outer - inner);
            var part = piece.part();
            vertex(out, part, center, height, midU, midV, 0, 0);
            vertex(out, part, a, height, u, v, 0, 255);
            vertex(out, part, b, height, t, w, 0, 255);
            vertex(out, part, center, -height, midU, midV, 1, 0);
            vertex(out, part, b, -height, t, w, 1, 255);
            vertex(out, part, a, -height, u, v, 1, 255);
            int side = Math.abs(t - u) > Math.abs(w - v) ? 2 : 3;
            vertex(out, part, a, height, 0, 1, side, 255);
            vertex(out, part, a, -height, 0, 0, side, 255);
            vertex(out, part, b, -height, 1, 0, side, 255);
            vertex(out, part, a, height, 0, 1, side, 255);
            vertex(out, part, b, -height, 1, 0, side, 255);
            vertex(out, part, b, height, 1, 1, side, 255);
            a = b;
        }
    }

    private static void vertex(Sink out, MillenniumRing.Part part, Vector3fc point, float y,
                               float u, float v, int face, int edge) {
        out.put(point.x(), y, point.z(), u, v, part.ordinal(), face, 0, edge, switch (part) {
            case PLATE -> face < 2 ? 0xff455276 : 0xff242a41;
            case RAIL -> face < 2 ? 0xffac99e4 : 0xff8177bd;
            case LINK -> 0xff353b54;
            case SOCKET -> face < 2 ? 0xffd4dde9 : 0xffaba183;
            case ARM -> 0xff8796af;
        });
    }
}
