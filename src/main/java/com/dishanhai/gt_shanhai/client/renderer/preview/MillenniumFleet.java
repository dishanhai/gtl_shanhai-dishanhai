package com.dishanhai.gt_shanhai.client.renderer.preview;

import org.joml.Vector3f;

import static com.dishanhai.gt_shanhai.client.renderer.preview.MillenniumFixtures.*;
import static com.dishanhai.gt_shanhai.client.renderer.preview.MillenniumFixtures.Paint.*;

/** 常驻维护机。保留巡检机原有机身，前端局部 -Z 指向装配场，机腹保留光学镜头。 */
final class MillenniumFleet {
    private MillenniumFleet() {}

    static void emit(MillenniumMesh.Sink out, boolean detail) {
        emit(out, 1, detail);
    }

    static void emit(MillenniumMesh.Sink out, int grade, boolean detail) {
        for (int i = 0; i < 12; i++) {
            var m = new Model(out, Kind.DRONE, i);
            drone(m, detail);
            if (grade > 1) upgrade(m, grade, detail);
        }
    }

    private static void drone(Model m, boolean detail) {
        hull(m, ARMOR, SILVER, INSET,
                section(0, .03, -1.28, .43, .28),
                section(0, .12, -.42, .89, .69),
                section(0, .17, .93, .55, .42));
        m.box(SILVER, 0, .29, .23, 3.54, .24, .65);
        hull(m, COPPER, SILVER, SCAN,
                section(0, 0, -1.19, .46, .44), section(0, 0, -1.58, .31, .29));
        m.box(ICE, 0, 0, -1.62, .39, .34, .09);
        lens(m, detail ? 10 : 6);
        for (int side = -1; side <= 1; side += 2) {
            double x = 1.77 * side;
            hull(m, ARMOR, SILVER, ICE,
                    section(x, .37, -.66, .26, .23),
                    section(x, .37, 1.08, .39, .38));
            m.box(COPPER, x, .37, -.68, .51, .46, .13);
            m.box(ICE, x, .37, -.78, .27, .23, .12);
            if (!detail) continue;
            m.beam(VIOLET, side * .74, .40, .22, x, .40, .22, .11, .15);
            m.box(INSET, x, .37, 1.02, .67, .65, .20);
            m.box(ICE, x, .37, 1.14, .42, .36, .12);
            m.beam(SILVER, x, .60, .53, x, 1.01, 1.22, .12, .30);
        }
        if (detail) {
            m.box(GLASS, 0, .67, -.65, .7, .23, .48);
            m.box(AMBER, 0, .69, -.9, .56, .09, .09);
            m.beam(INSET, 0, .78, -.41, 0, .61, .76, .16, .38);
        }
    }

    private static void upgrade(Model m, int grade, boolean detail) {
        Paint lamp = grade == 6 ? CORE : ICE;
        for (int side = -1; side <= 1; side += 2) {
            // 双侧悬浮感应镜。没有伸缩机械末端或直线光束。
            double x = side * (grade >= 4 ? 1.61 : 1.38);
            m.beam(ARMOR, side * 1.33, .38, .12, side * 1.92, -.49, -.79, .39, .32);
            m.beam(SILVER, side * 1.92, -.49, -.79, x, -.50, -1.92, .38, .28);
            hull(m, COPPER, INSET, lamp, section(x, -.5, -1.73, .37, .37), section(x, -.5, -2.16, .29, .29));
            m.box(lamp, x, -.5, -2.17, .33, .33, .13);
            if (detail) arc(m, lamp, x, -.5, -2.24, .43, .43, 0, 0, Math.TAU, 8, .069);
            if (grade < 3) continue;
            // 一对后掠翼，四级增设下翼并抬高主翼。
            for (int bank = 1; bank >= (grade == 3 ? 1 : -1); bank -= 2) {
                double tip = side * (grade == 3 ? 3.48 : 3.06);
                double y = .34 + bank * (grade == 3 ? .46 : 1.56);
                m.beam(ARMOR, side * 1.63, .34, .39, tip, y, 1.18, 1.04, .21);
                m.beam(SILVER, side * 1.64, .34, -.13, tip, y, .89, .32, .27);
                m.beam(COPPER, side * 1.8, .39, .79, tip, y, 1.42, .13, .17);
                m.beam(lamp, tip, y, .69, tip, y, 1.53, .21, .23);
            }
            if (grade < 5) continue;
            // 装配架的两段独立弧轨逐级延伸。六级加装倾斜双轴的悬浮星核。
            double spread = grade == 6 ? 1.28 : .82;
            double start = (side > 0 ? 0 : Math.PI) - spread;
            m.beam(COPPER, side * 1.77, .34, .04, side * 3.37, .3, -.26, .26, .29);
            arc(m, ARMOR, 0, 0, -.26, 3.37, 3.37, 0, start, 2 * spread, 8, .34);
            arc(m, lamp, 0, 0, -.46, 3.37, 3.37, 0, start, 2 * spread, 8, .12);
            if (detail) arc(m, SILVER, 0, 0, -.26, 3.59, 3.59, 0, start, 2 * spread, 8, .125);
            for (int k = -1; k <= 1; k += 2) {
                double px = side * 3.37 * Math.cos(spread), py = k * 3.37 * Math.sin(spread);
                m.box(SILVER, px, py, -.24, .56, .57, .83);
                m.box(AMBER, px, py, -.72, .39, .34, .14);
            }
            if (grade == 6) {
                m.beam(COPPER, side * .45, .54, .44, side * .88, 1.96, .60, .25, .24);
                arc(m, lamp, 0, 1.96, .60, 1.05, .74, side * .74, 0, Math.TAU, detail ? 16 : 10, .11);
            }
        }
        if (grade == 6) hull(m, COPPER, ARMOR, CORE, section(0, 1.96, 1.01, .32, .32),
                section(0, 1.96, .56, .62, .62), section(0, 1.96, .08, .38, .38));
    }

    private static void arc(Model m, Paint paint, double x, double y, double z, double rx, double ry,
                            double rz, double start, double span, int segments, double width) {
        for (int i = 0; i < segments; i++) {
            double a = start + i * span / segments, b = start + (i + 1) * span / segments;
            m.beam(paint, x + rx * Math.cos(a), y + ry * Math.sin(a), z + rz * Math.sin(a),
                    x + rx * Math.cos(b), y + ry * Math.sin(b), z + rz * Math.sin(b), width, width);
        }
    }

    private static void lens(Model m, int sides) {
        var mount = new Vector3f[sides];
        var bezel = new Vector3f[sides];
        var glass = new Vector3f[sides];
        var center = new Vector3f(0, -1.04f, -.36f);
        for (int i = 0; i < sides; i++) {
            double a = i * Math.TAU / sides;
            float x = (float) Math.cos(a), z = (float) Math.sin(a);
            mount[i] = new Vector3f(.46f * x, -.21f, .46f * z + center.z);
            bezel[i] = new Vector3f(.35f * x, -.90f, .35f * z + center.z);
            glass[i] = new Vector3f(.24f * x, center.y, .24f * z + center.z);
        }
        for (int i = 0; i < sides; i++) {
            int j = (i + 1) % sides;
            m.quad(INSET, mount[i], mount[j], bezel[j], bezel[i]);
            m.quad(SCAN, bezel[i], bezel[j], glass[j], glass[i]);
            m.tri(SCAN, center, glass[i], glass[j]);
        }
    }

    /** 以沿切线的八边形截面拼接倒角和锥形装甲。截面从 +Z 观察为逆时针。 */
    private static Vector3f[] section(double x, double y, double z, double w, double h) {
        float cx = (float) x, cy = (float) y, cz = (float) z;
        float rx = (float) w, ry = (float) h;
        float dx = .69f * rx, dy = .61f * ry;
        return new Vector3f[]{
                new Vector3f(cx - dx, cy - ry, cz), new Vector3f(cx + dx, cy - ry, cz),
                new Vector3f(cx + rx, cy - dy, cz), new Vector3f(cx + rx, cy + dy, cz),
                new Vector3f(cx + dx, cy + ry, cz), new Vector3f(cx - dx, cy + ry, cz),
                new Vector3f(cx - rx, cy + dy, cz), new Vector3f(cx - rx, cy - dy, cz)
        };
    }

    private static void hull(Model m, Paint panel, Paint bevel, Paint end, Vector3f[]... sections) {
        var start = sections[0];
        var finish = sections[sections.length - 1];
        boolean forward = finish[0].z > start[0].z;
        for (int k = 1; k < sections.length; k++) {
            var a = forward ? sections[k - 1] : sections[k];
            var b = forward ? sections[k] : sections[k - 1];
            for (int i = 0; i < 8; i++) {
                int j = (i + 1) % 8;
                m.quad((i & 1) == 0 ? panel : bevel, a[i], a[j], b[j], b[i]);
            }
        }
        var front = forward ? finish : start;
        var back = forward ? start : finish;
        for (int i = 1; i < 7; i++) {
            m.tri(forward ? end : panel, front[0], front[i], front[i + 1]);
            m.tri(forward ? panel : end, back[0], back[i + 1], back[i]);
        }
    }
}
