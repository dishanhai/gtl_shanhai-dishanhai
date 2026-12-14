package com.dishanhai.gt_shanhai.common.machine.millennium;

import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;

/** 共用板面用于建筑取整、客户端网格和服务端碰撞。原点在星核格心，正东为主机方向。 */
public final class MillenniumGeometry {
    public static final int SWEEP_RADIUS = 121;
    public static final int CONTROLLER_OFFSET = SWEEP_RADIUS + 7;
    public static final float CORE_RADIUS = 12f;
    public static final float CAGE_RADIUS = 24f;
    public static final float STRUT_RADIUS = .28f;
    public static final float BEVEL_INSET = .105f;
    public static final float BEVEL_DEPTH = .36f;

    public record Panel(Vector3fc normal, List<Vector3fc> corners, float thickness) {
        public boolean hub() { return corners.size() == 5; }

        public Vector3f center() {
            return new Vector3f(normal).mul(normal.dot(corners.getFirst()));
        }
    }

    public record Layer(float radius, int period, int phase, int tilt, int roll, List<Panel> panels) {
        /** 保持开口沿本地 Z 轴转动，倾角让观察者能从正面看见背板。 */
        public Quaternionf orientation(double ticks) {
            float angle = (float) (Math.toRadians(phase) + Math.TAU * (ticks % period) / period);
            return new Quaternionf().rotationZ(angle).rotateX((float) Math.toRadians(tilt))
                    .rotateY((float) Math.toRadians(roll));
        }
    }

    /** 光笼杆的四棱截面沿 ±u、±v 展开，网格与碰撞共用顶点。 */
    public record Strut(Vector3fc from, Vector3fc to) {
        public Vector3f u() { return from.cross(to, new Vector3f()).normalize(STRUT_RADIUS); }
        public Vector3f v() { return new Vector3f(from).add(to).normalize(STRUT_RADIUS); }
    }

    private static final List<Cell> CELLS = dual(5).stream().filter(c -> c.site.y < 0).toList();
    public static final List<Layer> LAYERS = List.of(
            layer(120, 1.52f, 1200, 22, 14, 12),
            layer(84, 1.48f, -900, 211, 17, -24),
            layer(60, 1.44f, 720, 84, 16, 28),
            layer(42, 1.40f, -480, 300, 18, 0));
    public static final List<Strut> CAGE = cage();

    private MillenniumGeometry() {}

    public static Quaternionf cageOrientation(double ticks) {
        return new Quaternionf().rotationY((float) (Math.TAU * (ticks % 660) / 660))
                .rotateX((float) (Math.TAU * (ticks % 960) / 960));
    }

    private static Layer layer(float radius, float thickness, int period, int phase, int tilt, int roll) {
        float distance = radius * .992f;
        List<Panel> panels = new ArrayList<>();
        for (Cell cell : CELLS) {
            // 相邻平面的交线是共边。把顶点向各自板心收回，留下真实贯通的狭缝。
            List<Vector3fc> corners = new ArrayList<>();
            for (Vector3f p : cell.corners) {
                corners.add(new Vector3f(p).mul(distance / p.dot(cell.site))
                        .lerp(new Vector3f(cell.site).mul(distance), .124f));
            }
            panels.add(new Panel(cell.site, List.copyOf(corners), thickness));
        }
        return new Layer(radius, period, phase, tilt, roll, List.copyOf(panels));
    }

    private static List<Strut> cage() {
        List<Strut> struts = new ArrayList<>();
        for (Cell cell : dual(2)) {
            Vector3f a = cell.corners.getLast();
            for (Vector3f b : cell.corners) {
                // 共享边在相邻面中顺序相反。
                if (a.x < b.x || a.x == b.x && (a.y < b.y || a.y == b.y && a.z < b.z)) {
                    struts.add(new Strut(new Vector3f(a).mul(CAGE_RADIUS), new Vector3f(b).mul(CAGE_RADIUS)));
                }
                a = b;
            }
        }
        return List.copyOf(struts);
    }

    private record Cell(Vector3f site, List<Vector3f> corners) {
        void sort() {
            var u = Math.abs(site.y) > .99f ? new Vector3f(1, 0, 0) : new Vector3f(0, 1, 0);
            var v = site.cross(u, new Vector3f()).normalize();
            u.set(v).cross(site);
            corners.sort(Comparator.comparingDouble(p -> Math.atan2(p.dot(v), p.dot(u))));
        }
    }

    /** 每张三角面分成 n² 个小三角形。其外接圆圆心组成对偶多边形。 */
    private static List<Cell> dual(int n) {
        var poles = new ArrayList<Vector3f>();
        poles.add(new Vector3f(0, 1, 0));
        poles.add(new Vector3f(0, -1, 0));
        for (int i = 0; i < 10; i++) {
            double a = Math.PI * i / 5;
            poles.add(new Vector3f(2 * (float) Math.cos(a), i % 2 == 0 ? 1 : -1, 2 * (float) Math.sin(a)).normalize());
        }
        var cells = new LinkedHashMap<Long, Cell>();
        float angle = (float) Math.acos(1 / Math.sqrt(5));
        for (int i = 0; i < 12; i++) for (int j = i + 1; j < 12; j++) for (int k = j + 1; k < 12; k++) {
            Vector3f p = poles.get(i), q = poles.get(j), r = poles.get(k);
            if (p.dot(q) < 0 || p.dot(r) < 0 || q.dot(r) < 0) continue;
            Cell[][] face = new Cell[n + 1][n + 1];
            for (int a = 0; a <= n; a++) for (int b = 0; a + b <= n; b++) {
                int c = n - a - b;
                // 重心坐标按全局顶点编号去重，避免依赖浮点三维坐标相等。
                long key = ((long) a << (4 * i)) | ((long) b << (4 * j)) | ((long) c << (4 * k));
                var site = new Vector3f(p).mul((float) Math.sin(angle * a / n))
                        .fma((float) Math.sin(angle * b / n), q).fma((float) Math.sin(angle * c / n), r).normalize();
                face[a][b] = cells.computeIfAbsent(key, unused -> new Cell(site, new ArrayList<>()));
            }
            for (int a = 0; a < n; a++) for (int b = 0; a + b < n; b++) {
                triangle(face[a][b], face[a + 1][b], face[a][b + 1]);
                if (a + b + 1 < n) triangle(face[a + 1][b + 1], face[a][b + 1], face[a + 1][b]);
            }
        }
        cells.values().forEach(Cell::sort);
        return List.copyOf(cells.values());
    }

    private static void triangle(Cell a, Cell b, Cell c) {
        Vector3f vertex = new Vector3f(b.site).sub(a.site).cross(new Vector3f(c.site).sub(a.site)).normalize();
        if (vertex.dot(a.site) < 0) vertex.negate();
        a.corners.add(vertex);
        b.corners.add(vertex);
        c.corners.add(vertex);
    }
}
