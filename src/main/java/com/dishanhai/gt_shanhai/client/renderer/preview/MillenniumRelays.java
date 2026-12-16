package com.dishanhai.gt_shanhai.client.renderer.preview;

import org.joml.Vector3f;

import static com.dishanhai.gt_shanhai.client.renderer.preview.MillenniumFixtures.*;
import static com.dishanhai.gt_shanhai.client.renderer.preview.MillenniumFixtures.Paint.*;

/** 星环外缘的固定夹座、双极中继塔和折叠散热翼。坐标以夹座为原点，+X 向环外。 */
final class MillenniumRelays {
    // 与顶点着色器共享的双极转心。内、外线圈之间始终留出半径 5.35 的分界球面。
    private static final double AXIS = 4;
    private static final double HUB = 15.5;

    private MillenniumRelays() {}

    static void emit(MillenniumMesh.Sink out, boolean detail) {
        for (int i = 0; i < 4; i++) {
            var tower = new Model(out, Kind.TOWER, i);
            var coil = new Model(out, Kind.COIL, i);
            mount(tower, true, detail);
            for (int sign = -1; sign <= 1; sign += 2) {
                pylon(tower, sign, detail);
                core(coil, sign * HUB, detail);
                winding(coil, sign * HUB, 4.35, 53 * sign, false, detail);
                winding(coil, sign * HUB, 6.28, -26 * sign, true, detail);
            }
        }
        for (int i = 0; i < 8; i++) {
            var hinge = new Model(out, Kind.HINGE, i);
            var radiator = new Model(out, Kind.WING, i);
            mount(hinge, false, detail);
            for (int sign = -1; sign <= 1; sign += 2) {
                axle(hinge, 2 * sign, detail);
                MillenniumRadiators.wing(radiator, sign, detail);
            }
        }
    }

    private static void mount(Model m, boolean tower, boolean detail) {
        // 管线止于 r=146 以内，夹爪向内延伸至 142.3，净高 1.4。
        double front = tower ? 9 : .6;
        m.box(ARMOR, (front - 3.8) * .5, 0, 0, front + 3.8, 4.7, tower ? 11.6 : 7.2);
        for (int s = -1; s <= 1; s += 2) {
            m.box(SILVER, -5.7, 1.8 * s, 0, 4, .8, 6.3);
            if (detail) m.box(INSET, -5.9, 2.22 * s, 0, 2.7, .12, 4.75);
        }
        m.box(INSET, front, 0, 0, .32, 1.6, 6.55);
        m.box(VIOLET, front + .18, 0, 0, .12, .35, 5.3);
    }

    // 从轴心向两端扫出同一条截面，避免方形抱箍与轴肩互穿。折叠不会改变活动件的 Z。
    private record Step(double z, double radius, Paint paint, boolean fine) {}
    private static final Step[] AXLE = {
            new Step(4.14, .78, SILVER, false),
            new Step(4.36, 1.23, ARMOR, false),
            new Step(4.88, 1.23, INSET, true),
            new Step(5.12, 1.23, VIOLET, true),
            new Step(5.64, 1.23, INSET, false),
            new Step(5.86, .78, ARMOR, false),
            // 锁扣外缘为 11.41。到 11.58 之后才扩大轴径，两档均留出 0.17 格。
            new Step(11.58, .78, SILVER, false),
            new Step(11.80, 1.10, INSET, false),
            new Step(12.63, 1.10, ARMOR, false),
            new Step(12.85, .94, SILVER, false),
            new Step(12.85, .70, INSET, true),
            new Step(13.09, .60, COPPER, false),
            new Step(13.09, .38, COPPER, true),
            new Step(13.00, .29, INSET, true)
    };

    private static void axle(Model m, int y, boolean detail) {
        int sides = detail ? 8 : 6;
        for (int s = -1; s <= 1; s += 2) {
            // 两头分别收进夹爪和转轴，避免露出斜梁的截面。
            m.beam(ARMOR, -2.55, y * .81, s * 2.80, -.08, y, s * 9.35, .82, .82);
            var a = profile(y, s, sides, 0, .78);
            for (var step : AXLE) {
                if (step.fine && !detail) continue;
                var b = profile(y, s, sides, step.z, step.radius);
                for (int i = 0; i < sides; i++) {
                    int j = (i + 1) % sides;
                    m.quad(step.paint, a[i], a[j], b[j], b[i]);
                }
                a = b;
            }
            // 端盖共用平面 UV，三角形内部不再各画一圈描边。
            float diameter = 2 * a[0].distance(0, y, a[0].z);
            for (int i = 1; i < sides - 1; i++) {
                for (int j : new int[]{0, i, i + 1}) {
                    m.vertex(detail ? VIOLET : INSET, a[j], .5f + a[j].x / diameter, .5f + (a[j].y - y) / diameter);
                }
            }
        }
    }

    private static Vector3f[] profile(int y, int sign, int sides, double z, double radius) {
        var points = new Vector3f[sides];
        for (int i = 0; i < sides; i++) {
            // 负端绕 X 轴翻转，两个端盖保持相同的向外绕序。
            double a = ((sign > 0 ? i : sides - 1 - i) + .5) * Math.TAU / sides;
            points[i] = new Vector3f((float) (radius * Math.cos(a)),
                    (float) (y + radius * Math.sin(a)), z == 0 ? 0 : (float) (sign * z));
        }
        return points;
    }

    private static void pylon(Model m, int sign, boolean detail) {
        // 八边形阶梯基座，两端分别埋入鞍座和电极底板。
        for (int i = 0; i < 8; i++) {
            double a = (i + .5) * Math.TAU / 8;
            double b = a + Math.TAU / 8;
            var foot = polar(5.4, sign * 2.28, a);
            var crown = polar(2.43, sign * 6.38, a);
            var nextFoot = polar(5.4, sign * 2.28, b);
            var nextCrown = polar(2.43, sign * 6.38, b);
            var paint = i % 2 == 0 ? SILVER : ARMOR;
            if (sign > 0) m.quad(paint, foot, crown, nextCrown, nextFoot);
            else m.quad(paint, nextFoot, nextCrown, crown, foot);
        }
        m.box(INSET, AXIS, sign * 6.25, 0, 5.84, .68, 5.84);
        m.box(VIOLET, AXIS, sign * 6.93, 0, 4.73, .72, 4.73);
        m.box(SILVER, AXIS, sign * 7.5, 0, 3.9, .51, 3.9);
        m.box(CORE, AXIS, sign * 10.55, 0, .55, 5.68, .55);
        for (int s = -1; s <= 1; s += 2) {
            // 外侧承力弓与内侧能量轨，中间留出悬浮和反向自转空间。
            m.beam(ARMOR, AXIS, 1.8 * sign, 4.7 * s, AXIS, 10.4 * sign, 9.6 * s, 3.77, 3.15);
            m.box(SILVER, AXIS, 15.7 * sign, 9.6 * s, 2.85, 11.7, 2.18);
            m.box(VIOLET, AXIS, 15.6 * sign, 8.48 * s, 1.52, 10.94, .25);
            m.beam(ARMOR, AXIS, 20.7 * sign, 9.6 * s, AXIS, 26.9 * sign, 4.55 * s, 2.52, 2.31);
            m.box(SILVER, AXIS, 27.21 * sign, 4.53 * s, 1.84, 4.42, 1.75);
            m.box(CORE, AXIS, 28.26 * sign, 3.62 * s, .72, 2.32, .32);
            if (!detail) continue;
            m.box(INSET, AXIS, 10.4 * sign, 9.6 * s, 4.02, 1.76, 3.23);
            m.box(ARMOR, AXIS, 15.57 * sign, 10.91 * s, 1.91, 8.56, 1.05);
            m.box(INSET, AXIS, 20.8 * sign, 9.6 * s, 3.05, 1.81, 2.94);
            m.box(AMBER, AXIS, 29.57 * sign, 4.53 * s, 1.29, .31, 1.24);
            for (int side = -1; side <= 1; side += 2) {
                double x = AXIS + 1.97 * side;
                m.beam(COPPER, x, 2.26 * sign, 4.7 * s, x, 10.2 * sign, 9.6 * s, .49, .67);
                m.box(INSET, AXIS + 1.43 * side, 15.55 * sign, 9.6 * s, .18, 8.2, 1.44);
                m.box(VIOLET, AXIS + 1.53 * side, 15.55 * sign, 9.6 * s, .16, 6.78, .43);
            }
        }
    }

    private static Vector3f polar(double radius, double y, double a) {
        return new Vector3f((float) (AXIS + radius * Math.cos(a)), (float) y, (float) (radius * Math.sin(a)));
    }

    private static void core(Model m, double y, boolean detail) {
        int slices = detail ? 16 : 8;
        int stacks = detail ? 10 : 6;
        for (int j = 0; j < stacks; j++) {
            for (int i = 0; i < slices; i++) {
                if (j > 0) {
                    plasma(m, y, i, j, slices, stacks);
                    plasma(m, y, i, j + 1, slices, stacks);
                    plasma(m, y, i + 1, j, slices, stacks);
                }
                if (j + 1 < stacks) {
                    plasma(m, y, i + 1, j, slices, stacks);
                    plasma(m, y, i, j + 1, slices, stacks);
                    plasma(m, y, i + 1, j + 1, slices, stacks);
                }
            }
        }
    }

    private static void plasma(Model m, double y, int i, int j, int slices, int stacks) {
        double latitude = Math.PI * ((double) j / stacks - .5);
        double r = j == 0 || j == stacks ? 0 : 2.85 * Math.cos(latitude);
        m.vertex(PLASMA, polar(r, y + 2.85 * Math.sin(latitude), Math.TAU * (i % slices) / slices),
                (float) i / slices, (float) j / stacks);
    }

    // 每道线圈由三段带端盖的弧形母排组成。绕 X 轴刚性倾斜，保持两道球壳互不相交。
    private static void winding(Model m, double y, double radius, double tilt, boolean outer, boolean detail) {
        int steps = detail ? 7 : 3;
        for (int i = 0; i < 3; i++) {
            double start = Math.TAU * i / 3;
            for (int j = 0; j < steps; j++) {
                double a = start + Math.toRadians(102) * j / steps;
                double b = start + Math.toRadians(102) * (j + 1) / steps;
                var base = turn(radius + .45, y, tilt, -.39, a);
                var next = turn(radius + .45, y, tilt, -.39, b);
                var in = turn(radius - .45, y, tilt, -.39, a);
                var nextIn = turn(radius - .45, y, tilt, -.39, b);
                var top = turn(radius + .45, y, tilt, .39, a);
                var nextTop = turn(radius + .45, y, tilt, .39, b);
                var inner = turn(radius - .45, y, tilt, .39, a);
                var nextInner = turn(radius - .45, y, tilt, .39, b);
                m.quad(outer ? VIOLET : CORE, base, top, nextTop, next);
                m.quad(outer ? CORE : VIOLET, in, nextIn, nextInner, inner);
                m.quad(SILVER, top, inner, nextInner, nextTop);
                m.quad(SILVER, base, next, nextIn, in);
                if (j == 0) m.quad(ICE, in, inner, top, base);
                if (j == steps - 1) m.quad(ICE, next, nextTop, nextInner, nextIn);
            }
        }
    }

    private static Vector3f turn(double radius, double y, double tilt, double h, double angle) {
        return polar(radius, h, angle).sub((float) AXIS, 0, 0).rotateX((float) Math.toRadians(tilt))
                .add((float) AXIS, (float) y, 0);
    }
}
