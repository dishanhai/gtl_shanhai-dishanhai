package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.client.renderer.preview.MillenniumFixtures.Kind;
import com.dishanhai.gt_shanhai.client.renderer.preview.MillenniumFixtures.Model;
import com.dishanhai.gt_shanhai.client.renderer.preview.MillenniumFixtures.Paint;
import org.joml.Vector3f;

import static com.dishanhai.gt_shanhai.client.renderer.preview.MillenniumFixtures.Paint.*;

/** 两极共用一个局部模型。南极绕 Z 轴翻转，保持绕序，镜面、磁轭和线圈仍绕各自的轴运动。 */
final class MillenniumPoles {
    static final int LAYER = 17;
    static final float HEIGHT = 130, SCALE = .88f;
    private static final int FIXED = 0, BEARING = 1, MIRROR = 2, CLAMP = 3, FIELD = 4, COIL = 5;

    // UV.x is a rigid assembly's order, UV.y is distance along the bus. Paint and joint use separate bytes.
    private final Model model;
    private float order;
    private int joint;

    private MillenniumPoles(MillenniumMesh.Sink out) {
        model = new Model((x, y, z, u, v, layer, paint, index, edge, color) ->
                out.put(x, y, z, order, (float) ((x + 60) / 120), LAYER, paint, joint, 255, 0), Kind.GIRDER, 0);
    }

    static void emit(MillenniumMesh.Sink out) {
        var platform = new MillenniumPoles(out);
        platform.keel();
        platform.processor();
        platform.control();
        platform.constraint();
        platform.amplifier();
    }

    // Legacy texture packs cannot position or tint the layer-17 vertices themselves.
    static void emitFallback(MillenniumMesh.Sink out) {
        emit((x, y, z, u, v, layer, paint, joint, edge, color) ->
                out.put(x, y, z, u, v, layer, paint, joint, edge, fallback(paint)));
    }

    private static int fallback(int paint) {
        if (paint == ICE.ordinal() || paint == WHITE.ordinal() || paint == SILVER.ordinal()) return 0xffc6d7eb;
        if (paint == CORE.ordinal() || paint == VIOLET.ordinal() || paint == GLASS.ordinal()) return 0xffa899d2;
        if (paint == AMBER.ordinal() || paint == COPPER.ordinal()) return 0xffc99163;
        return 0xff424c61;
    }

    // All mechanical rates are integer multiples of one 160 s period, including 36 pulses per cycle.
    static float phase(double tick, boolean fast, boolean reduced) {
        if (reduced) return 0;
        double period = 3200 / (fast ? 1.46 : 1);
        return (float) (Math.TAU * (tick % period) / period);
    }

    private void stage(double rank, int motion) {
        order = (float) rank;
        joint = motion;
    }

    private void keel() {
        stage(0, FIXED);
        box(0, -5.9, 0, 28, 2.4, 18, FIN, INSET, 4);
        stage(.032, FIXED);
        box(0, -4.8, -1, 74, 2.6, 14, ARMOR, FIN, 4);
        stage(.09, FIXED);
        box(0, -2.9, -1, 112, 4, 22, FIN, ARMOR, 5);
        for (int s = -1; s <= 1; s += 2) {
            stage(.043, FIXED);
            box(s * 30, -4.5, 0, 14, 4.5, 19, FIN, ARMOR, 3);
            box(s * 31, -6.9, 0, 10, 1.6, 14, COPPER, INSET, 2);
            stage(.12, FIXED);
            for (int h = -1; h <= 1; h += 2) {
                model.beam(SILVER, s * 11, -1, h * 11, s * 30, -1, h * 8, 1.8, 3.2);
                model.beam(COPPER, s * 11, .7, h * 11, s * 30, .7, h * 8, .56, .56);
            }
            for (int j = -1; j <= 1; j++) {
                stage(.17 + .02 * j, FIXED);
                model.box(ARMOR, s * 24, -.3, j * 4 - 1, 17, 2.1, 2.8);
                model.box(s < 0 ? ICE : AMBER, s * 24, .87, j * 4 - 1, 16, .38, .84);
            }
        }
    }

    private void processor() {
        stage(.19, FIXED);
        box(-41, -1.3, -2, 33, 4.5, 31, SILVER, ARMOR, 4);
        box(-41, .9, -2, 31, 1.6, 29, INSET, FIN, 3);
        model.box(ICE, -41, 2, -2, 30, .7, 1.35);
        // Front access panel and recessed end stops.
        model.box(SILVER, -41, -1.3, 13.51, 24.6, 3.85, .18);
        for (int side = -1; side <= 1; side += 2) {
            double z = -2 + side * 7.6;
            model.box(COPPER, -41 + 11.8 * side, -1.3, 13.64, .62, 2.68, .19);
            box(-41, 2.4, -2 + side * 14.1, 27, 2.8, 1.65, WHITE, ARMOR, .5);
            model.box(ICE, -41, 3.94, -2 + side * 14.1, 21, .4, .71);
            for (int i = 0; i < 5; i++) {
                stage(.24 + .04 * i + .016 * side, FIXED);
                double x = -52.5 + i * 5.75, h = 4.1 + 1.35 * (2 - Math.abs(i - 2));
                box(x, 1.6 + h / 2, z, 5.1, h, 11.1, SILVER, FIN, .75);
                box(x, 1.95 + h, z, 4.1, .86, 9.8, ARMOR, INSET, .8);
                box(x, 2.51 + h, z, 2.8, .48, 4.5, ICE, FIN, .34);
                for (int d = -1; d <= 1; d += 2) model.box(WHITE, x, 2.48 + h, z + d * 3.8, 3, .36, .75);
                for (int j = 0; j < 3; j++) {
                    model.box(j == 0 ? ICE : INSET, x, 2.5 + j * 1.1, z + side * 5.6, 3.4, .4, .48);
                }
            }
        }
        for (int i = 0; i < 5; i++) box(-57.2, 1.1, -11 + i * 4.5, 4.4, 1.65, 2.8, FIN, ARMOR, .5);
    }

    private void control() {
        stage(.27, FIXED);
        bearing(-.9, 10, 18, 5, FIN, ARMOR);
        bearing(1.8, 17.8, 2.1, 1.4, WHITE, COPPER);
        bearing(2.4, 11, 10.9, 1.8, INSET, FIN);
        bearing(3.6, 12, .8, .55, VIOLET, VIOLET);
        for (int i = 0; i < 12; i++) {
            stage(.32 + i * .012, FIXED);
            double a = i * Math.TAU / 12;
            arc(0, 3.8, 0, 15, 4.5, 2.9, i % 3 == 0 ? WHITE : SILVER, ARMOR, a + .025, .465, false, 4);
            arc(0, 5.37, 0, 15.8, 1, .35, i % 3 == 0 ? VIOLET : FIN, FIN, a + .08, .35, false, 3);
            arc(0, .38, 0, 19.1, .7, .75, i % 2 == 0 ? VIOLET : COPPER, VIOLET, a + .04, .39, false, 3);
        }
        for (int i = 0; i < 8; i++) {
            stage(.46 + .012 * i, BEARING);
            double a = i * Math.TAU / 8;
            arc(0, 4.85, 0, 9.7, 2.8, 2.95, COPPER, ARMOR, a + .03, .72, false, 6);
            arc(0, 6.6, 0, 9.6, 1.7, .65, WHITE, SILVER, a + .04, .58, false, 5);
            arc(0, 6.91, 0, 9.7, .66, .22, VIOLET, VIOLET, a + .07, .22, false, 2);
        }
        stage(.57, MIRROR);
        var tip = new Vector3f(0, 10.5f, 0);
        for (int i = 0; i < 36; i++) {
            double a = i * Math.TAU / 36, b = (i + 1) * Math.TAU / 36;
            model.quad(GLASS, lens(a, 7.65, 6.2), lens(a, 5, 9), lens(b, 5, 9), lens(b, 7.65, 6.2));
            model.tri(CORE, lens(a, 5, 9), tip, lens(b, 5, 9));
        }
        bearing(6.2, 7.4, 1.05, 1.2, VIOLET, FIN);
        bearing(9.1, 5, .45, .42, WHITE, VIOLET);
        bearing(10.28, 1.7, .57, .35, WHITE, WHITE);
    }

    private void constraint() {
        stage(.42, FIXED);
        box(0, -2.1, 22, 55, 3.5, 7, FIN, ARMOR, 2);
        for (int s = -1; s <= 1; s += 2) {
            stage(.45, FIXED);
            model.beam(SILVER, s * 10, -2, 8, s * 30, -2, 22, 5, 3.8);
            model.beam(FLOW, s * 10, .1, 8, s * 30, .1, 22, 1, 1);
            box(s * 29, 1.25, 22, 6, 7, 12, SILVER, FIN, 1.6);
            model.box(COPPER, s * 29, 4.98, 22, 2, .6, 7);
            box(s * 20, 1.3, 22, 14, 3.2, 9, ARMOR, INSET, 1.5);
            for (int j = 0; j < 3; j++) {
                stage(.68 - j * .052, CLAMP);
                double x = s * (14.5 + j * 4.2);
                coil(x, 5, 22, 4.75, 2.28, 3.15, ARMOR, FIN, 12);
                coil(x - s * 1.64, 5, 22, 4.85, 1.15, .46, FLOW, FLOW, 16);
                arc(x, 5, 22, 5.88, .73, 1.05, WHITE, SILVER, .22, 4.38, true, 9);
            }
        }
        stage(.745, FIELD);
        for (int j = 0; j < 3; j++) {
            Paint paint = j == 0 ? FLOW : j == 1 ? ICE : VIOLET;
            for (int i = 0; i < 36; i++) {
                double a = Math.TAU * (i * 1.22 / 36 + j / 3.), b = a + Math.TAU * 1.22 / 36;
                model.beam(paint, 28 * i / 36. - 14, 5 + 2.3 * Math.cos(a), 22 + 2.3 * Math.sin(a),
                        28 * (i + 1) / 36. - 14, 5 + 2.3 * Math.cos(b), 22 + 2.3 * Math.sin(b), .52, .52);
            }
        }
    }

    private void amplifier() {
        stage(.59, FIXED);
        box(42, -1.1, -2, 36, 4.2, 21, SILVER, ARMOR, 4);
        box(42, 1, -2, 33, 1.7, 18, INSET, FIN, 2);
        for (int s = -1; s <= 1; s += 2) {
            box(42, 1.94, -2 + s * 9.8, 32, 2.65, 2.3, FIN, ARMOR, .8);
            model.box(AMBER, 42, 3.46, -2 + s * 9.8, 27, .5, .74);
        }
        stage(.645, FIXED);
        model.beam(ARMOR, 26, 6.4, -2, 57, 6.4, -2, 4, 4);
        for (int i = 0; i < 6; i++) {
            double a = i * Math.TAU / 6, y = 6.4 + 2.2 * Math.cos(a), z = -2 + 2.2 * Math.sin(a);
            model.beam(AMBER, 25, y, z, 56, y, z, .89, .89);
        }
        for (int j = 0; j < 5; j++) {
            stage(.68 + .075 * j, FIXED);
            double x = 28.2 + j * 6.68, r = 5 + j * .84;
            coil(x, 6.4, -2, r, 2.92, 3.48, FIN, ARMOR, 20);
            coil(x + .25, 6.4, -2, r + 1.5, .8, 1.22, COPPER, COPPER, 20);
            for (int s = -1; s <= 1; s += 2) {
                coil(x + s * 1.85, 6.4, -2, r, 1.2, .6, AMBER, AMBER, 24);
                box(x, 2.3, -2 + s * 7, 3.3, 3.9, 2.5, SILVER, FIN, .56);
            }
            stage(.7 + .075 * j, COIL);
            for (int k = 0; k < 4; k++) {
                arc(x, 6.4, -2, r + 1.9, 1.5, 4.5, WHITE, SILVER, Math.TAU * k / 4 + .29 * j, .38, true, 2);
            }
        }
    }

    private static Vector3f lens(double angle, double radius, double y) {
        return new Vector3f((float) (radius * Math.cos(angle)), (float) y, (float) (radius * Math.sin(angle)));
    }

    private void box(double x, double y, double z, double w, double h, double d, Paint top, Paint wall, double bevel) {
        double a = w / 2, b = d / 2;
        double[] xs = {-a + bevel, a - bevel, a, a, a - bevel, -a + bevel, -a, -a};
        double[] zs = {-b, -b, -b + bevel, b - bevel, b, b, b - bevel, -b + bevel};
        var low = new Vector3f[8];
        var high = new Vector3f[8];
        for (int i = 0; i < 8; i++) {
            low[i] = new Vector3f((float) (x + xs[i]), (float) (y - h / 2), (float) (z + zs[i]));
            high[i] = new Vector3f(low[i]).add(0, (float) h, 0);
        }
        for (int i = 1; i < 7; i++) {
            model.tri(top, high[0], high[i + 1], high[i]);
            model.tri(wall, low[0], low[i], low[i + 1]);
        }
        for (int i = 0; i < 8; i++) {
            int j = (i + 1) % 8;
            model.quad(wall, low[i], high[i], high[j], low[j]);
        }
    }

    private void bearing(double y, double r, double w, double h, Paint top, Paint side) {
        arc(0, y, 0, r, w, h, top, side, 0, Math.TAU, false, 48);
    }

    private void coil(double x, double y, double z, double r, double w, double h, Paint top, Paint side, int count) {
        arc(x, y, z, r, w, h, top, side, 0, Math.TAU, true, count);
    }

    // Swap Y with X and reverse the angular direction together to keep front faces pointing out.
    private void arc(double x, double y, double z, double r, double w, double h, Paint top, Paint side,
                     double start, double span, boolean horizontal, int count) {
        Vector3f[] a = null;
        for (int i = 0; i <= count; i++) {
            double angle = start + span * i / count;
            var b = new Vector3f[4];
            for (int j = 0; j < 4; j++) {
                double radius = r + (j == 0 || j == 3 ? -.5 : .5) * w;
                double height = (j < 2 ? -.5 : .5) * h;
                double radial = radius * Math.cos(angle), axial = radius * Math.sin(angle);
                b[j] = horizontal ? new Vector3f((float) (x + height), (float) (y + radial), (float) (z - axial))
                        : new Vector3f((float) (x + radial), (float) (y + height), (float) (z + axial));
            }
            if (i == 0) {
                if (span < Math.TAU) model.quad(side, b[0], b[3], b[2], b[1]);
            } else {
                for (int j = 0; j < 4; j++) {
                    int k = (j + 1) % 4;
                    model.quad(j == 2 ? top : side, a[j], a[k], b[k], b[j]);
                }
                if (i == count && span < Math.TAU) model.quad(side, b[0], b[1], b[2], b[3]);
            }
            a = b;
        }
    }
}
