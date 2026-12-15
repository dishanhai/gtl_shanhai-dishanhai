package com.dishanhai.gt_shanhai.client.renderer.preview;

import org.joml.Vector3f;

import static com.dishanhai.gt_shanhai.client.renderer.preview.MillenniumFixtures.*;
import static com.dishanhai.gt_shanhai.client.renderer.preview.MillenniumFixtures.Paint.*;

/** 维护无人机的局部 -Y 朝向轨面，Z 沿轨道切线。上下两侧共用几何。 */
final class MillenniumFleet {
    private MillenniumFleet() {}

    static void emit(MillenniumMesh.Sink out, boolean detail) {
        for (int i = 0; i < 12; i++) drone(new Model(out, Kind.DRONE, i), detail);
    }

    private static void drone(Model m, boolean detail) {
        hull(m, ARMOR, SILVER, INSET,
                section(0, .03, -1.28, .43, .28),
                section(0, .12, -.42, .89, .69),
                section(0, .17, .93, .55, .42));
        m.box(SILVER, 0, .29, .23, 3.54, .24, .65);
        lens(m, detail ? 10 : 6);
        for (int side = -1; side <= 1; side += 2) {
            double x = 1.77 * side;
            hull(m, ARMOR, SILVER, ICE,
                    section(x, .37, -.66, .26, .23),
                    section(x, .37, 1.08, .39, .38));
            m.beam(SILVER, side * .52, -.17, -.66, side * .91, -.79, -1.16, .20, .22);
            m.beam(COPPER, side * .91, -.79, -1.16, side * .64, -1.32, -1.24, .15, .16);
            if (!detail) continue;
            m.box(INSET, side * .91, -.79, -1.16, .32, .29, .31);
            m.beam(SILVER, side * .65, -1.29, -1.24, side * .47, -1.33, -1.10, .14, .14);
            m.beam(VIOLET, side * .74, .40, .22, x, .40, .22, .11, .15);
            m.box(INSET, x, .37, 1.02, .67, .65, .20);
            m.box(ICE, x, .37, 1.14, .42, .36, .12);
            m.beam(SILVER, x, .60, .53, x, 1.01, 1.22, .12, .30);
        }
        if (detail) {
            m.box(GLASS, 0, .05, -1.28, .63, .32, .16);
            m.box(AMBER, 0, .06, -1.37, .41, .11, .09);
            m.beam(INSET, 0, .78, -.41, 0, .61, .76, .16, .38);
            m.beam(RAY, 0, -1.04, -.36, 0, -8.4, -.36, .038, .038);
        }
    }

    /** 扫描光由 (0, -1.04, -.36) 射向轨面。夹爪位于光路前方，固定镜筒嵌入腹部。 */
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
