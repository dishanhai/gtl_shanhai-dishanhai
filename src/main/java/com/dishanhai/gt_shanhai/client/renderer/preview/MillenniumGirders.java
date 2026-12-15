package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumRing;
import org.joml.Vector3f;

import static com.dishanhai.gt_shanhai.client.renderer.preview.MillenniumFixtures.*;
import static com.dishanhai.gt_shanhai.client.renderer.preview.MillenniumFixtures.Paint.*;

/** 固定环架。内外梁夹住转动轨道，外梁之间留出供能管槽，承座正面的间隙贯通。 */
final class MillenniumGirders {
    static final double DECK_HEIGHT = 5.30;
    static final float DISPLAY_RADIUS = 136.5f;
    static final float DISPLAY_ANGLE = (float) Math.toRadians(9);
    static final float DISPLAY_HEIGHT = MillenniumRing.HALF_HEIGHT
            + MillenniumMiniaturePose.BLOCK_HEIGHT * MillenniumPedestal.SCALE;
    private static final double BAY = 3.75;

    private MillenniumGirders() {}

    static void emit(Model model, boolean detail) {
        // 分段端面共享截面。两档使用相同曲率，切换时灯座、管夹和支架不会错位。
        for (int i = 4; i < 92; i++) {
            double a = i * BAY;
            for (int sign = -1; sign <= 1; sign += 2) {
                band(model, a, sign, 141.85, 148.1, 2.05, DECK_HEIGHT);
                band(model, a, sign, 125.4, 130.24, 1.63, 4.79);
            }
            int slope = (i & 1) == 0 ? 1 : -1;
            diagonal(model, a, 147.32, 2.42 * slope, .74, SILVER);
            diagonal(model, a, 127.12, -2.13 * slope, 1.05, ARMOR);
            var frame = local(model, Math.toRadians(a), 0);
            if (i % 3 == 0) {
                frame.box(ARMOR, 147.31, 0, 0, 1.62, 7.74, 1.40);
                frame.box(INSET, 128, 0, 0, 3.54, 7.1, 1.72);
                if (i % 6 == 3) crossTie(frame, detail);
            }
            if (detail && (i & 1) == 1) {
                for (int side = -1; side <= 1; side += 2) {
                    frame.box(ARMOR, 144.93, 3.88 * side, 0, 6.86, 3.45, .87);
                    frame.box(SILVER, 144.78, 5.59 * side, 0, 5.4, .27, .57);
                    frame.box(INSET, 127.83, 3.44 * side, 0, 5.22, 3.38, .83);
                }
            }
        }
        for (int i = 1; i <= 15; i++) {
            if (i % 4 == 0) continue;
            saddle(local(model, Math.toRadians(i * 22.5), 150), i % 2 == 0, detail);
        }
        for (int side = -1; side <= 1; side += 2) {
            end(model, side);
            MillenniumPedestal.emit(local(model, DISPLAY_ANGLE * side, DISPLAY_RADIUS), detail);
        }
    }

    private static Model local(Model model, double angle, double radius) {
        double c = Math.cos(angle), s = Math.sin(angle);
        return new Model((x, y, z, u, v, kind, paint, id, edge, color) ->
                model.out().put((radius + x) * c + z * s, y, z * c - (radius + x) * s,
                        u, v, kind, paint, id, edge, color), model.kind(), model.index());
    }

    private static Vector3f point(double a, double r, double h) {
        double rad = Math.toRadians(a);
        return new Vector3f((float) (r * Math.cos(rad)), (float) h, (float) (-r * Math.sin(rad)));
    }

    private static Vector3f[] section(double a, int sign, double inner, double outer, double bottom, double top) {
        return new Vector3f[]{point(a, inner, bottom * sign), point(a, outer - .51, bottom * sign),
                point(a, outer, (bottom + .51) * sign), point(a, outer, (top - .62) * sign),
                point(a, outer - .62, top * sign), point(a, inner + .54, top * sign),
                point(a, inner, (top - .54) * sign)};
    }

    private static void band(Model m, double a, int sign, double inner, double outer, double low, double high) {
        var left = section(a, sign, inner, outer, low, high);
        var right = section(a + BAY, sign, inner, outer, low, high);
        var p = sign > 0 ? left : right;
        var q = sign > 0 ? right : left;
        for (int i = 0; i < p.length; i++) {
            int j = (i + 1) % p.length;
            var paint = switch (i) {
                case 0 -> INSET;
                case 2, 6 -> GIRDER_PLATE;
                case 4 -> DECK;
                case 3, 5 -> SILVER;
                default -> ARMOR;
            };
            m.quad(paint, p[i], q[i], q[j], p[j]);
        }
        if (a != 15 && a + BAY != 345) return;
        for (int i = 1; i < p.length - 1; i++) {
            if ((a == 15) == (sign > 0)) m.tri(ARMOR, p[0], p[i], p[i + 1]);
            else m.tri(ARMOR, q[0], q[i + 1], q[i]);
        }
    }

    private static void diagonal(Model m, double a, double r, double y, double width, Paint paint) {
        var p = point(a, r, -y);
        var q = point(a + BAY, r, y);
        m.beam(paint, p.x, p.y, p.z, q.x, q.y, q.z, width, width);
    }

    // 过轨横撑只设在无人机扫描点之间，保留轨面上下净空。
    private static void crossTie(Model m, boolean detail) {
        for (int sign = -1; sign <= 1; sign += 2) {
            m.box(ARMOR, 136, 4.33 * sign, 0, 15.92, 1.67, 2.84);
            m.box(SILVER, 136, 5.13 * sign, 0, 13, .35, 2.08);
            if (detail) {
                m.box(INSET, 136, 5.32 * sign, 0, 10, .21, 1.52);
                m.box(VIOLET, 136, 5.44 * sign, 0, 8.25, .17, .23);
            }
        }
    }

    private static void saddle(Model m, boolean tower, boolean detail) {
        double span = tower ? 9.2 : 11.7;
        for (int side = -1; side <= 1; side += 2) {
            for (int sign = -1; sign <= 1; sign += 2) {
                m.beam(ARMOR, -6.4, 4 * sign, span * side, tower ? 2.5 : -.95, 2.2 * sign,
                        (tower ? 4.7 : 3.8) * side, 2.62, 2.42);
                if (detail) {
                    m.beam(COPPER, -5.9, 5.12 * sign, span * side, tower ? 2.5 : -1.5,
                            3.4 * sign, (tower ? 4.7 : 4.3) * side, .42, .42);
                }
            }
        }
    }

    // 最后一跨在两座固定承座上收束，管道从外梁底部向下引出。
    private static void end(Model m, int side) {
        for (int sign = -1; sign <= 1; sign += 2) {
            for (int edge = 0; edge <= 1; edge++) {
                // 接在承座端面内，梁底避开活动板和导轨，梁顶不从承座表面穿出。
                var p = point(12.08 * side, edge == 0 ? 130.4 : 143, 1.62 * sign);
                var q = point(15.3 * side, edge == 0 ? 128 : 143.1, 3.54 * sign);
                m.beam(ARMOR, p.x, p.y, p.z, q.x, q.y, q.z, 2.58, .88);
            }
        }
    }
}
