package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumRing;
import org.joml.Vector3f;

import static com.dishanhai.gt_shanhai.client.renderer.preview.MillenniumFixtures.*;
import static com.dishanhai.gt_shanhai.client.renderer.preview.MillenniumFixtures.Paint.*;

/** 将微缩方块的八角展台并入固定梁批次。截面尺寸沿用方块模型的 1/16 格单位。 */
final class MillenniumPedestal {
    static final float SCALE = MillenniumMiniaturePose.SOCKET_SCALE / MillenniumMiniaturePose.BLOCK_SCALE;
    private static final double UNIT = SCALE / 16.;

    // 从底足向内扫到投影镜头。远景跳过细槽，两圈灯带、肩部和镜头保留原来的尺寸。
    private record Step(double radius, double height, Paint paint, boolean fine) {}
    private static final Step[] PROFILE = {
            new Step(6.52, .34, INSET, true),
            new Step(6.52, .64, ARMOR, false),
            new Step(6.43, .70, INSET, false),
            new Step(6.43, .99, VIOLET, false),
            new Step(6.61, 1.13, INSET, true),
            new Step(6.61, 1.39, ARMOR, false),
            new Step(6.43, 1.57, SILVER, false),
            new Step(5.06, 1.57, ARMOR, true),
            new Step(4.85, 1.77, SILVER, true),
            new Step(4.60, 1.77, INSET, false),
            new Step(4.34, 1.77, VIOLET, false),
            new Step(4.12, 1.77, INSET, true),
            new Step(3.72, 2.30, ARMOR, false),
            new Step(3.27, 2.30, SILVER, true),
            new Step(3.10, 2.14, INSET, true),
            new Step(2.63, 2.14, ARMOR, false),
            new Step(2.39, 2.62, GLASS, false),
            new Step(2.12, 2.73, ICE, false),
            new Step(1.94, 2.73, INSET, true),
            new Step(1.73, 2.99, SILVER, false)
    };

    private MillenniumPedestal() {}

    static void emit(Model m, boolean detail) {
        // 底面完全贴在承座上，不提交共面的底盖。
        var a = octagon(5.72, 0);
        for (var step : PROFILE) {
            if (step.fine && !detail) continue;
            var b = octagon(step.radius, step.height);
            for (int i = 0; i < 8; i++) {
                int j = (i + 1) % 8;
                m.quad(step.paint, a[j], a[i], b[i], b[j]);
            }
            a = b;
        }
        m.quad(ICE, a[3], a[2], a[1], a[0]);
        m.quad(ICE, a[7], a[6], a[5], a[4]);
        m.quad(ICE, a[7], a[4], a[3], a[0]);
        for (int side = 0; side < 4; side++) latch(m, side);
    }

    private static Vector3f[] octagon(double r, double y) {
        var points = new Vector3f[8];
        double half = r * (Math.sqrt(2) - 1);
        for (int side = 0; side < 4; side++) {
            points[2 * side] = point(side, r, y, -half);
            points[2 * side + 1] = point(side, r, y, half);
        }
        return points;
    }

    private static Vector3f point(int side, double x, double y, double z) {
        int c = switch (side) { case 0 -> 1; case 2 -> -1; default -> 0; };
        int s = switch (side) { case 1 -> 1; case 3 -> -1; default -> 0; };
        return new Vector3f((float) ((c * x - s * z) * UNIT), (float) (MillenniumRing.HALF_HEIGHT + y * UNIT),
                (float) ((s * x + c * z) * UNIT));
    }

    private static final double[] RADII = {5.25, 6.64, 6.98, 6.98, 6.58, 5.75, 5.52, 4.98};
    private static final double[] HEIGHTS = {.22, .22, .60, 1.50, 1.94, 1.94, 1.94, 1.69};
    private static final Paint[] TRIM = {ARMOR, SILVER, ARMOR, SILVER, SILVER, AMBER, ARMOR, ARMOR};

    private static void latch(Model m, int side) {
        var left = new Vector3f[8];
        var right = new Vector3f[8];
        for (int i = 0; i < 8; i++) {
            left[i] = point(side, RADII[i], HEIGHTS[i], -.89);
            right[i] = point(side, RADII[i], HEIGHTS[i], .89);
        }
        for (int i = 0; i < 8; i++) {
            int j = (i + 1) % 8;
            m.quad(TRIM[i], left[i], left[j], right[j], right[i]);
        }
        m.quad(ARMOR, left[3], left[2], left[1], left[0]);
        m.quad(ARMOR, left[6], left[5], left[3], left[0]);
        m.tri(ARMOR, left[7], left[6], left[0]);
        m.tri(ARMOR, left[5], left[4], left[3]);
        m.quad(ARMOR, right[0], right[1], right[2], right[3]);
        m.quad(ARMOR, right[0], right[3], right[5], right[6]);
        m.tri(ARMOR, right[0], right[6], right[7]);
        m.tri(ARMOR, right[3], right[4], right[5]);
    }
}
