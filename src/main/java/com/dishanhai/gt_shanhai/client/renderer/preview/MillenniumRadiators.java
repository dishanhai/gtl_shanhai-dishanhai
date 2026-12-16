package com.dishanhai.gt_shanhai.client.renderer.preview;

import org.joml.Vector3f;

import static com.dishanhai.gt_shanhai.client.renderer.preview.MillenniumFixtures.*;
import static com.dishanhai.gt_shanhai.client.renderer.preview.MillenniumFixtures.Paint.*;

/** 三组独立铰接的散热匣。每匣的双纵梁从铰轴接出，包住两段内凹的散热芯。 */
final class MillenniumRadiators {
    private MillenniumRadiators() {}

    static void wing(Model m, int sign, boolean detail) {
        // 顶点着色器按 Z 分别开合三匣。匣间净空 1.90 格，所有管路和包边都留在各自匣内。
        double y = 2 * sign;
        cassette(m, y, -9.35, 24.1, 3.40, detail);
        cassette(m, y, 0, 33.15, 4.05, detail);
        cassette(m, y, 9.35, 26.8, 3.40, detail);
    }

    private static void cassette(Model m, double y, double z, double length, double halfWidth, boolean detail) {
        double end = length - 2.6;
        for (int s = -1; s <= 1; s += 2) {
            // 从双插脚展开至全宽，末端再斜切收口。两根梁之间的豁口贯穿上下两面。
            double hip = halfWidth - 1.55;
            var foot = section(0, y, z, s, .75, hip, .56);
            var joint = section(2, y, z, s, .75, hip, .91);
            var shoulder = section(4.8, y, z, s, halfWidth - 1.2, halfWidth, .72);
            var elbow = section(end, y, z, s, halfWidth - 1.2, halfWidth, .72);
            var tip = section(length, y, z, s, .65, hip, .49);
            m.quad(INSET, foot.a, foot.b, foot.c, foot.d);
            rail(m, foot, joint, INSET, SILVER);
            rail(m, joint, shoulder, ARMOR, SILVER);
            rail(m, shoulder, elbow, ARMOR, ARMOR);
            rail(m, elbow, tip, SILVER, ARMOR);
            m.quad(VIOLET, tip.d, tip.c, tip.b, tip.a);

            if (!detail) continue;
            // 端部锁扣、高出梁面的护边、斜切端下的嵌条。
            double lock = z + s * (hip + .75) * .5;
            m.box(ARMOR, 1.47, y, lock, .98, 1.94, hip - .44);
            m.box(SILVER, 1.79, y, lock, .22, 2.06, hip - .33);
            m.box(SILVER, (end + 5) * .5, y, z + s * (halfWidth - .25), end - 5, 1.60, .20);
            m.beam(INSET, end, y, z + s * (halfWidth - .67),
                    length - .28, y, z + s * (hip - .55), .41, 1.54);
            // 铜管两头埋入纵梁和末端压条。仅根部正反两道窄面透光，侧壁保留金属。
            double pipe = halfWidth - 1.54;
            var inlet = section(2.2, y, z, s, pipe - .09, pipe + .09, .37);
            var split = section(length * .5, y, z, s, pipe - .09, pipe + .09, .37);
            var outlet = section(end - .4, y, z, s, pipe - .09, pipe + .09, .37);
            rail(m, inlet, split, HEAT, COPPER);
            rail(m, split, outlet, COPPER, COPPER);
        }
        double span = halfWidth - 1.06;
        double gap = .46 * length;
        m.box(COPPER, (end - .4) * .5, y, z, end - .4, .83, .35);
        slab(m, ARMOR, INSET, y, z, 4.6, 5.35, span, .54);
        // 端面分成两枚热窗，中间给纵向铜管让位。斜边接到暗色底板，不叠加共面亮片。
        for (int s = -1; s <= 1; s += 2) {
            var slot = section(4.47, y, z, s, .44, halfWidth - 2.05, .085);
            var frame = section(4.6, y, z, s, .25, halfWidth - 1.90, .29);
            rail(m, slot, frame, COPPER, COPPER);
            m.quad(HEAT, slot.a, slot.b, slot.c, slot.d);
        }
        slab(m, FIN, INSET, y, z, 5.28, gap - .62, span, .24);
        slab(m, FIN, COPPER, y, z, gap + .62, end, span, .24);
        if (detail) slab(m, INSET, COPPER, y, z, end - .71, end - .20, span, .45);
    }

    // 左右梁相差绕 X 轴旋转 180°，截面绕序保持一致。a、d 为朝向散热芯的一边。
    private record Section(Vector3f a, Vector3f b, Vector3f c, Vector3f d) {}

    private static Section section(double x, double y, double z, int side, double inner, double outer, double height) {
        double low = y - side * height, high = y + side * height;
        double in = z + side * inner, out = z + side * outer;
        return new Section(point(x, low, in), point(x, low, out), point(x, high, out), point(x, high, in));
    }

    private static void rail(Model m, Section p, Section q, Paint face, Paint edge) {
        m.quad(face, p.d, p.c, q.c, q.d);
        m.quad(face, p.b, p.a, q.a, q.b);
        m.quad(edge, p.b, q.b, q.c, p.c);
        m.quad(INSET, p.a, p.d, q.d, q.a);
    }

    // 芯板两侧嵌入纵梁。正反面均让 U 沿 Z、V 沿 +X，长条鳍片从根部延伸到梢部。
    private static void slab(Model m, Paint face, Paint edge, double y, double z,
                             double x0, double x1, double span, double height) {
        var a = point(x0, y + height, z - span);
        var b = point(x0, y + height, z + span);
        var c = point(x1, y + height, z + span);
        var d = point(x1, y + height, z - span);
        var e = point(x0, y - height, z - span);
        var f = point(x0, y - height, z + span);
        var g = point(x1, y - height, z + span);
        var h = point(x1, y - height, z - span);
        m.quad(face, a, b, c, d);
        m.quad(face, f, e, h, g);
        m.quad(edge, e, f, b, a);
        m.quad(edge, g, h, d, c);
    }

    private static Vector3f point(double x, double y, double z) {
        return new Vector3f((float) x, (float) y, (float) z);
    }
}
