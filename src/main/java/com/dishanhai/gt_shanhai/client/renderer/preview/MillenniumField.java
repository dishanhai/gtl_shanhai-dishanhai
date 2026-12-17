package com.dishanhai.gt_shanhai.client.renderer.preview;

import static com.dishanhai.gt_shanhai.client.renderer.preview.MillenniumFixtures.*;

/**
 * 装配场的静态参数网格。每架机四条引力弧、三条闭合束缚纹与八枚悬浮六边形。
 * 顶点着色器按任务相位弯曲，十二组共用一个缓冲区。
 */
final class MillenniumField {
    private MillenniumField() {}

    static void emit(MillenniumMesh.Sink out) {
        for (int id = 0; id < 12; id++) {
            var model = new Model(out, Kind.DRONE, id);
            for (int lane = 0; lane < 7; lane++) {
                int segments = lane < 4 ? 20 : 48;
                for (int i = 0; i < segments; i++) {
                    float a = (float) i / segments, b = (float) (i + 1) / segments;
                    edge(model, lane, a, -1);
                    edge(model, lane, b, -1);
                    edge(model, lane, b, 1);
                    edge(model, lane, a, -1);
                    edge(model, lane, b, 1);
                    edge(model, lane, a, 1);
                }
            }
            for (int chip = 0; chip < 8; chip++) {
                for (int i = 0; i < 6; i++) {
                    panel(model, chip, -1);
                    panel(model, chip, i);
                    panel(model, chip, (i + 1) % 6);
                }
            }
        }
    }

    private static void edge(Model m, int lane, float t, float side) {
        m.out().put(t, side, 0, t, side, 15, lane, m.index(), 255, 0);
    }

    private static void panel(Model m, int chip, int corner) {
        double a = corner * Math.TAU / 6;
        float x = corner < 0 ? 0 : (float) Math.cos(a), y = corner < 0 ? 0 : (float) Math.sin(a);
        m.out().put(x, y, 0, x, y, 16, chip, m.index(), 255, 0);
    }
}
