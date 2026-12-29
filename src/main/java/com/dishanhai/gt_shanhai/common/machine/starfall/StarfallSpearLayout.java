package com.dishanhai.gt_shanhai.common.machine.starfall;

import java.util.BitSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 北向格网。建模原点为星心，+X 沿光轴通向星门。对外返回相对主控的格心坐标。 */
public final class StarfallSpearLayout {
    public static final int WIDTH = 350, HEIGHT = 97, DEPTH = 97;
    public static final int CONTROL_X = 125, CONTROL_Y = 23, CONTROL_Z = 16;
    public static final int CENTER_Y = 25, CENTER_Z = 32;
    // 按源实体 @SS_scale = 1.3，再以每单位 2.6 格换算。光路与装甲共用同一比例。
    public static final float SCALE = 3.38f;
    public static final int FOCUS = 36, SECONDARY = 42, GATE = 65;
    public static final List<Axis> AXES = List.of(new Axis(0, 0),
            new Axis(16.1, 26.5), new Axis(16.1, -26.5), new Axis(30, 0), new Axis(-30, 0),
            new Axis(-16.1, 26.5), new Axis(-16.1, -26.5));

    public record Axis(double yaw, double roll) {
        public double x() { return -Math.cos(Math.toRadians(yaw)) * Math.cos(Math.toRadians(roll)); }
        public double y() { return -Math.sin(Math.toRadians(roll)); }
        public double z() { return -Math.sin(Math.toRadians(yaw)) * Math.cos(Math.toRadians(roll)); }
        public boolean primary() { return yaw == 0 && roll == 0; }
        private double lip() { return SCALE * (primary() ? 14.91 : 12.22); }
        private double base() { return SCALE * (primary() ? 17.94 : 13.88); }
    }

    public interface Visitor { void set(int dx, int dy, int dz, char role); }
    public interface PartVisitor { void set(int dx, int dy, int dz, char role, int stage, String part); }

    private record Part(int stage, String name) {}
    private record Cell(int x, int y, int z, char role, Part part) {}
    private static final int HALF_Y = CONTROL_Y + CENTER_Y, HALF_Z = CONTROL_Z + CENTER_Z;
    private static final int LAST_X = WIDTH - CONTROL_X - 1;
    private static final List<Cell> BLOCKS = construct();
    private static final BitSet CLEAR = clearance();

    private StarfallSpearLayout() {}

    /** 仅返回实体格，偏移已扣除主控。预览、认证、遮罩和施工蓝图从这里读取。 */
    public static void forEach(Visitor out) {
        for (var c : BLOCKS) out.set(c.x, c.y + CENTER_Y, c.z + CENTER_Z, c.role);
    }

    /** 与 forEach 使用同一格序和主控原点。阶段为 1 至 4，部件名对应成型模型的 OBJ 对象。 */
    public static void forEachPart(PartVisitor out) {
        for (var c : BLOCKS) out.set(c.x, c.y + CENTER_Y, c.z + CENTER_Z, c.role, c.part.stage, c.part.name);
    }

    /** 只枚举须核验的空气格。施工留白和实体格均不在内。 */
    public static void forEachClear(Visitor out) {
        for (int i = CLEAR.nextSetBit(0); i >= 0; i = CLEAR.nextSetBit(i + 1)) {
            out.set(i % WIDTH - CONTROL_X, i / (WIDTH * DEPTH) - CONTROL_Y, i / WIDTH % DEPTH - CONTROL_Z, ' ');
        }
    }

    public static int count(char role) {
        int count = 0;
        for (var c : BLOCKS) if (c.role == role) count++;
        return count;
    }

    static boolean clear(int dx, int dy, int dz) {
        return dx >= -CONTROL_X && dx <= LAST_X && dy >= -CONTROL_Y && dy < HEIGHT - CONTROL_Y
                && dz >= -CONTROL_Z && dz < DEPTH - CONTROL_Z && CLEAR.get(index(dx, dy - CENTER_Y, dz - CENTER_Z));
    }

    private static int index(int x, int y, int z) {
        return x + CONTROL_X + WIDTH * (z + HALF_Z + DEPTH * (y + HALF_Y));
    }

    private static List<Cell> construct() {
        var grid = new Grid();
        grid.stator();
        for (int i = 0; i < AXES.size(); i++) grid.obelisk(i, AXES.get(i));
        grid.barrel(1);
        grid.barrel(-1);
        grid.optics(new Part(4, "focus_0"), Math.round(FOCUS * SCALE), 11, 14);
        grid.optics(new Part(4, "focus_1"), Math.round(SECONDARY * SCALE), 5.5, 7);
        grid.optics(new Part(4, "gate"), Math.round(GATE * SCALE), 16, 19);
        return List.copyOf(grid.cells.values());
    }

    private static final class Grid {
        private final Map<Integer, Cell> cells = new LinkedHashMap<>();

        /** 同一部件可在蒙皮上嵌入饰条。跨部件相交会破坏增量施工，禁止覆盖。 */
        private void put(Part part, int x, int y, int z, char role) {
            if (x < -CONTROL_X || x > LAST_X || Math.abs(y) > HALF_Y || Math.abs(z) > HALF_Z) {
                throw new IllegalStateException("Outside Starfall Spear bounds: " + part.name + " " + x + "," + y + "," + z);
            }
            var cell = new Cell(x, y, z, role, part);
            var old = cells.put(index(x, y, z), cell);
            if (old != null && old.part != part) throw new IllegalStateException("Overlap: " + old + " / " + cell);
        }

        private void stator() {
            var part = new Part(1, "stator");
            // 源环在 X 两侧各有一条凸缘，每侧取九个径向截面。36 段之间留加劲肋，内腔中空。
            double[] half = {1.25, 1.76, 2.36, 2.85, 2.95, 2.7, 2.18, 1.55, .74};
            for (int y = -42; y <= 42; y++) {
                for (int z = -42; z <= 42; z++) {
                    double r = Math.hypot(y, z);
                    double band = Math.abs(r - 38.55);
                    if (band > 3.1) continue;
                    double phase = Math.abs(Math.IEEEremainder(Math.atan2(y, z), Math.PI / 18)) * r;
                    for (int x = -8; x <= 8; x++) {
                        int a = Math.abs(x);
                        if (band > half[a] || (a > 0 && a < 8 && band < half[a] - 1.25 && phase > .58)) continue;
                        put(part, x, y, z, phase < .58 || a == 0 ? 'C' : 'R');
                    }
                }
            }
            // 四主支架收尖至 97 格外径，四斜支架在双缘之间闭合。
            for (int sy : new int[]{-1, 1}) {
                for (int sz : new int[]{-1, 1}) {
                    for (int x = -6; x <= 6; x++) {
                        for (int t = -2; t <= 2; t++) {
                            for (int r = 26; r <= 29; r++) {
                                if (Math.abs(t) + Math.abs(x) / 3 > 3 || (r < 29 && Math.abs(x) < 3)) continue;
                                put(part, x, sy * (r + t), sz * (r - t), 'C');
                                put(part, x, sy * (r + t), sz * (r - t + 1), 'C');
                            }
                        }
                    }
                }
                for (int r = 39; r <= 48; r++) {
                    int width = 1 + (48 - r) / 3;
                    int length = 1 + (48 - r) / 2;
                    for (int x = -length; x <= length; x++) {
                        for (int t = -width; t <= width; t++) {
                            boolean edge = Math.abs(t) == width || Math.abs(x) == length;
                            if (!edge && x != 0 && r < 47) continue;
                            char role = !edge && t == 0 ? 'R' : 'C';
                            put(part, x, sy * r, t, role);
                            put(part, x, t, sy * r, role);
                        }
                    }
                }
            }
            // 主控面朝北。正前留三格宽、三格深的检修位，脚下踏板比主控低两格。
            for (int x = -3; x <= 3; x++) {
                for (int y = -2; y <= 3; y++) {
                    for (int z = -2; z <= 3; z++) {
                        int i = index(x, y - CENTER_Y, z - CENTER_Z);
                        if (z < 0 && y > -2 && y <= 2 && Math.abs(x) <= 1) cells.remove(i);
                        else if (z >= 0 || y == -2 || Math.abs(x) == 3)
                            put(part, x, y - CENTER_Y, z - CENTER_Z, z == 0 && y == 2 ? 'R' : 'C');
                    }
                }
            }
            put(part, 0, -CENTER_Y, -CENTER_Z, '~');
        }

        private void obelisk(int i, Axis axis) {
            // 与模型一致，先绕局部轴翻滚再偏航。喷口和锥形四棱矛身之间不架桥。
            var core = new Part(2, "obelisk_core_" + i);
            var hull = new Part(2, "obelisk_hull_" + i);
            double cy = Math.cos(Math.toRadians(axis.yaw)), sy = Math.sin(Math.toRadians(axis.yaw));
            double cr = Math.cos(Math.toRadians(axis.roll)), sr = Math.sin(Math.toRadians(axis.roll));
            double ax = axis.x(), ay = axis.y(), az = axis.z();
            double nozzle = SCALE * (axis.primary() ? 12.74 : 11.04);
            double lip = axis.lip(), base = axis.base();
            double tip = SCALE * (axis.primary() ? 36.95 : 24.24);
            double factor = axis.primary() ? 1 : .6 / 1.1;
            for (int x = (int) (tip * ax) - 5; x <= (int) (nozzle * ax) + 5; x++) {
                // 垂直截面只在轴线两侧取样，无需扫描整个包围盒。
                int midY = (int) Math.round(x * ay / ax), midZ = (int) Math.round(x * az / ax);
                for (int y = midY - 5; y <= midY + 5; y++) {
                    for (int z = midZ - 5; z <= midZ + 5; z++) {
                        double d = ax * x + ay * y + az * z;
                        double u = cr * y - sr * (cy * x + sy * z);
                        double v = cy * z - sy * x;
                        if (d >= nozzle - .45 && d <= lip + .45) {
                            double radius = (2.35 + 1.2 * (d - nozzle) / (lip - nozzle)) * factor;
                            double distance = Math.hypot(u, v);
                            if (distance <= radius && (distance >= radius - 1.45 || d >= lip - 1.5))
                                put(core, x, y, z, 'E');
                        }
                        if (d < base - .45 || d > tip + .45) continue;
                        double f = (d - base) / (tip - base);
                        double width = Math.max(1.22, factor * (2.7 - 1.1 * f));
                        double edge = Math.max(Math.abs(u), Math.abs(v + .34 * factor));
                        boolean collar = d - base < 4 * factor || Math.abs(Math.IEEEremainder(f * 4, 1)) < .06;
                        if (edge <= width + (collar ? .35 : 0) && (collar || edge >= width - 1.35))
                            put(hull, x, y, z, 'O');
                    }
                }
            }
        }

        private static int throat(int x) {
            if (x < 24) return 25 + Math.round((24 - x) * .7f);
            if (x < 28) return 25 - (x - 24);
            if (x < 32) return 21 - Math.round((x - 28) * 1.5f);
            if (x < 35) return 15 - (x - 32) * 3;
            if (x < 42) return 6;
            if (x < 80) return 7;
            if (x < 82) return 6 - (x - 80) * 2;
            return 3;
        }

        private void barrel(int sign) {
            var part = new Part(3, sign > 0 ? "barrel_top" : "barrel_bottom");
            // 炮板投影来自原件的斜肩和两级喉口。两面蒙皮间保留空腔，用横隔框和纵梁连接。
            for (int x = 17; x <= 114; x++) {
                int low = Math.max(sign < 0 ? 4 : 3, throat(x));
                int high = x >= 52 && x < 68 || x >= 95 && x < 112 ? 31 : 30;
                int joint = Math.floorMod(x - 25, 14);
                for (int y = low; y <= high; y++) {
                    int dy = sign * y + (sign < 0 ? 1 : 0);
                    boolean rim = x == 17 || x == 114 || y == low || y == high
                            || y < throat(x - 1) || y < throat(x + 1);
                    boolean frame = joint == 0 && (y <= low + 3 || y >= high - 3 || y == 18);
                    boolean channel = y == 12 || y == 23;
                    boolean inset = !rim && joint >= 2 && joint <= 11 && channel;
                    boolean bevel = joint >= 1 && joint <= 12
                            && (Math.abs(y - 12) <= 1 || Math.abs(y - 23) <= 1);
                    for (int z = -4; z <= 4; z++) {
                        int side = Math.abs(z);
                        if (!rim && !frame && !(bevel && side == 3) && side != (inset ? 3 : 4)) continue;
                        boolean emitter = (y == low && side <= 1) || (inset && joint < 5) || (x == 114 && y % 6 == 0);
                        put(part, x, dy, z, emitter ? 'E' : 'C');
                    }
                }
            }
            // 顶缘的仪器架分列两侧，沿原模型的三个高度保留断续轮廓。
            for (int side : new int[]{-1, 1}) {
                for (int x : new int[]{25, 40, 48, side > 0 ? 58 : 65, 73, 81, 88, 100}) {
                    int tip = x == 25 || x == 58 || x == 65 ? 38 : x == 40 || x == 73 ? 34 : 36;
                    for (int y = 30; y <= tip; y++) {
                        int length = 1 + (tip - y) / 3;
                        for (int a = -length; a <= length; a++) {
                            put(part, x + a, sign * y + (sign < 0 ? 1 : 0), side * 3, y == tip ? 'E' : 'C');
                        }
                    }
                }
            }
        }

        private void optics(Part part, int center, double radius, int extent) {
            boolean gate = center == Math.round(GATE * SCALE);
            for (int y = -extent; y <= extent; y++) {
                for (int z = -extent; z <= extent; z++) {
                    double r = Math.hypot(y, z), dist = Math.abs(r - radius);
                    double sector = 2 * Math.PI / (gate ? 32 : 12);
                    double phase = Math.abs(Math.IEEEremainder(Math.atan2(y, z), sector)) * r;
                    if (dist <= (radius < 6 ? .85 : 1.05)) {
                        put(part, center, y, z, 'R');
                        if (radius < 6 ? phase < .55 : phase > .45) {
                            put(part, center - 1, y, z, 'R');
                            put(part, center + 1, y, z, 'R');
                        }
                    }
                    if (!gate && Math.min(Math.abs(y), Math.abs(z)) <= 1 && r >= radius && r <= extent + .15) {
                        put(part, center, y, z, 'R');
                    }
                }
            }
            if (!gate) return;
            // 星门两侧各一对夹持器。最前一层发射器位于 X=224。
            for (int side : new int[]{-1, 1}) {
                for (int sy : new int[]{-1, 1}) {
                    for (int x = -2; x <= 4; x++) {
                        int half = x < 2 ? 2 : 1;
                        for (int t = -half; t <= half; t++) {
                            int top = x == 0 && Math.abs(t) <= 1 ? 19 : 16 + half;
                            for (int r = 16 - half; r <= top; r++) {
                                if (x == 4 && (t != 0 || r != 16)) continue;
                                put(part, center + x, sy * (4 + t), side * r, x >= 3 ? 'E' : 'R');
                            }
                        }
                    }
                }
            }
        }
    }

    private static BitSet clearance() {
        var air = new BitSet(WIDTH * HEIGHT * DEPTH);
        // 仅核验核心、转环轨迹和束道。各部件的实体格优先于净空。
        for (int x = -32; x <= LAST_X; x++) {
            int span = x <= 32 ? 32 : 2;
            if (Math.abs(x - Math.round(FOCUS * SCALE)) <= 1) span = 9;
            if (Math.abs(x - Math.round(SECONDARY * SCALE)) <= 1) span = 4;
            if (Math.abs(x - Math.round(GATE * SCALE)) <= 1) span = 14;
            for (int y = -span; y <= span; y++) {
                for (int z = -span; z <= span; z++) {
                    int radial = y * y + z * z;
                    boolean aperture = x > 32 && radial <= span * span;
                    if (aperture || x >= 0 && radial <= 4 || x * x + radial <= 13 * 13
                            || track(x, radial) || track(y, x * x + z * z) || track(z, x * x + y * y))
                        air.set(index(x, y, z));
                }
            }
        }
        // 喷流位于喷口与矛身之间，逐半格采样以覆盖斜向间隙。
        for (var axis : AXES) {
            for (double d = axis.lip(); d <= axis.base(); d += .5) {
                int x = (int) Math.round(d * axis.x());
                int y = (int) Math.round(d * axis.y());
                int z = (int) Math.round(d * axis.z());
                for (int i = -1; i <= 1; i++) {
                    air.set(index(x + i, y, z));
                    air.set(index(x, y + i, z));
                    air.set(index(x, y, z + i));
                }
            }
        }
        for (int x = -1; x <= 1; x++)
            for (int y = -1; y <= 2; y++)
                for (int z = -3; z <= -1; z++) air.set(index(x, y - CENTER_Y, z - CENTER_Z));
        for (var cell : BLOCKS) air.clear(index(cell.x, cell.y, cell.z));
        return air;
    }

    private static boolean track(int normal, int radiusSquared) {
        return normal == 0 && (radiusSquared >= 26 * 26 && radiusSquared <= 27 * 27
                || radiusSquared >= 30 * 30 && radiusSquared <= 31 * 31);
    }
}
