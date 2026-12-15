package com.dishanhai.gt_shanhai.client.renderer.preview;

import org.joml.Matrix4f;

/** 将显示模型缩到展台尺寸，同时让星体着色器在原有的局部长度单位下求光照和遮挡。 */
final class MillenniumMiniaturePose {
    static final float BLOCK_SCALE = .47f / MillenniumFixtures.EXTENT;
    static final float SOCKET_SCALE = 3.1f / MillenniumFixtures.EXTENT;
    static final float BLOCK_HEIGHT = .59f;

    private MillenniumMiniaturePose() {}

    static boolean visible(Matrix4f center, Matrix4f projection) {
        float x = center.m30(), y = center.m31(), z = center.m32();
        return x * x + y * y + z * z <= 80 * 80 && projection.testSphere(x, y, z, 3.1f);
    }

    static Matrix4f socket(Matrix4f base, Matrix4f heading, int side) {
        return new Matrix4f(base).mul(heading).rotateY(side * MillenniumGirders.DISPLAY_ANGLE)
                .translate(MillenniumGirders.DISPLAY_RADIUS, MillenniumGirders.DISPLAY_HEIGHT, 0);
    }

    static Matrix4f modelView(Matrix4f center, float scale, double tick) {
        // P S [R | t/s] 与 P [R | t] S 等价。法线、球壳半径、耀斑宽度不需要分别缩放。
        return new Matrix4f(center).setTranslation(center.m30() / scale, center.m31() / scale, center.m32() / scale)
                .rotateX((float) Math.toRadians(12)).rotateY((float) (.34 + Math.TAU * (tick % 1200) / 1200));
    }
}
