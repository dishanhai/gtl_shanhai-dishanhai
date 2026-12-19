package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumGeometry;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumRing;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import java.util.List;

/** 世界与加载页共用几何、绕序、UV 和材质编号，各自持有 GPU 资源。 */
public final class MillenniumMesh {
    public static final List<String> TRANSFORMS = List.of("Outer", "Middle", "Inner", "Veil");
    public static final List<String> MATERIALS = List.of("armor", "reflector", "rim", "joint", "lattice", "signal");
    private static final int LATITUDES = 48;

    private MillenniumMesh() {}

    @FunctionalInterface
    public interface Sink {
        void put(double x, double y, double z, float u, float v, int layer, int material, int seed, int edge, int fallback);
    }

    /** 同一静态批次内先画外甲与侧边，再画光笼和星核。壳内视角让近处内壁优先写入深度。 */
    static void emitOpaque(Sink out) {
        emitOpaque(out, TRANSFORMS.size());
    }

    static void emitOpaque(Sink out, int layers) {
        for (int i = 0; i < layers; i++) emitPlates(out, i, true, false);
        emitLayer(out, TRANSFORMS.size());
        for (int i = layers - 1; i >= 0; i--) emitPlates(out, i, false, true);
    }

    /** 加载页和纯色回退保留原有的逐板双面顺序。 */
    public static void emitLayer(Sink out, int index) {
        if (index < TRANSFORMS.size()) {
            emitPlates(out, index, true, true);
        } else {
            emitCage(out);
            emitCore(out);
        }
    }

    private static void emitPlates(Sink out, int layer, boolean exterior, boolean interior) {
        int seed = 0;
        for (var panel : MillenniumGeometry.LAYERS.get(layer).panels()) {
            plate(out, panel, layer, seed++ * 73 & 255, exterior, interior);
        }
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

    private static void plate(Sink out, MillenniumGeometry.Panel panel, int layer, int seed,
                              boolean exterior, boolean interior) {
        var n = panel.normal();
        var center = panel.center();
        var points = panel.corners();
        float radius = points.getFirst().distance(center);
        var u = new Vector3f(points.getFirst()).sub(center).normalize();
        var v = n.cross(u, new Vector3f());
        int outside = panel.hub() ? 3 : 0;
        int inside = panel.hub() ? 8 : 1;
        var back = interior ? new Vector3f(center).fma(-panel.thickness(), n) : null;
        // 每条边的终点是下一条边的起点。内壁无需生成倒角，侧边仍需背部角点。
        var a = points.getLast();
        var delta = new Vector3f(a).sub(center);
        float ax = u.dot(delta) / radius, ay = v.dot(delta) / radius;
        var p = exterior ? new Vector3f(a).lerp(center, MillenniumGeometry.BEVEL_INSET) : null;
        var e = exterior ? new Vector3f(a).fma(-MillenniumGeometry.BEVEL_DEPTH, n) : null;
        var h = new Vector3f(a).fma(-panel.thickness(), n);
        var q = exterior ? new Vector3f() : null;
        var f = exterior ? new Vector3f() : null;
        var k = new Vector3f();
        for (Vector3fc b : points) {
            delta.set(b).sub(center);
            float bx = u.dot(delta) / radius, by = v.dot(delta) / radius;
            k.set(b).fma(-panel.thickness(), n);
            if (exterior) {
                q.set(b).lerp(center, MillenniumGeometry.BEVEL_INSET);
                f.set(b).fma(-MillenniumGeometry.BEVEL_DEPTH, n);
                vertex(out, center, 0, 0, layer, outside, seed, 0);
                vertex(out, p, ax, ay, layer, outside, seed, 255);
                vertex(out, q, bx, by, layer, outside, seed, 255);
            }
            if (interior) {
                vertex(out, back, 0, 0, layer, inside, seed, 0);
                vertex(out, k, bx, by, layer, inside, seed, 255);
                vertex(out, h, ax, ay, layer, inside, seed, 255);
            }
            if (exterior) {
                band(out, p, e, f, q, layer, 7, seed);
                band(out, e, h, k, f, layer, 2, seed);
                p.set(q);
                e.set(f);
            }
            h.set(k);
            ax = bx;
            ay = by;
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

    /** 承座和两道纬环共用固定批次。 */
    public static void emitStation(Sink out) {
        for (var piece : MillenniumRing.STATION) emitRing(out, piece);
        MillenniumLatitudeMesh.emit(out);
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
