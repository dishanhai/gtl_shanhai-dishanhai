package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.client.renderer.preview.MillenniumFixtures.Paint;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import static com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumLatitude.*;

/** 上下小环共用一个削角截面，平顶和侧壁沿碰撞弦段连续扫出。 */
final class MillenniumLatitudeMesh {
    private static final int PITCH = 8;
    private static final Paint[] PROFILE = {
            Paint.LATITUDE_DECK, Paint.LATITUDE_BEVEL, Paint.LATITUDE_WALL, Paint.LATITUDE_BEVEL
    };

    private MillenniumLatitudeMesh() {}

    static void emit(MillenniumMesh.Sink out) {
        emit(out, false);
    }

    static void emit(MillenniumMesh.Sink sink, boolean staged) {
        for (int ring = 0; ring < 2; ring++) {
            int first = ring * SEGMENTS;
            var start = profile(first);
            var current = start;
            for (int i = 0; i < SEGMENTS; i++) {
                var out = staged ? MillenniumAssembly.indexed(sink, i) : sink;
                var next = i + 1 == SEGMENTS ? start : profile(first + i + 1);
                // 上下环的浅金接缝错半个节距。U 每段递增 1，V 横跨一个切面。
                int u = (i + ring * PITCH / 2) % PITCH;
                for (int k = 0; k < current.length; k++) {
                    int end = (k + 1) % current.length;
                    var paint = PROFILE[k % PROFILE.length];
                    vertex(out, paint, current[k], u, 0);
                    vertex(out, paint, current[end], u, 1);
                    vertex(out, paint, next[end], u + 1, 1);
                    vertex(out, paint, current[k], u, 0);
                    vertex(out, paint, next[end], u + 1, 1);
                    vertex(out, paint, next[k], u + 1, 0);
                }
                current = next;
            }
        }
    }

    private static Vector3f[] profile(int index) {
        var top = SECTIONS.get(index).top();
        var inner = top.get(0);
        var outer = top.get(1);
        float inset = .18f / (2 * HALF_WIDTH);
        float drop = .16f;
        float depth = 2 * HALF_HEIGHT;
        var a = new Vector3f(inner).lerp(outer, inset);
        var b = new Vector3f(outer).lerp(inner, inset);
        return new Vector3f[]{
                a, b, new Vector3f(outer).sub(0, drop, 0), new Vector3f(outer).sub(0, depth - drop, 0),
                new Vector3f(b).sub(0, depth, 0), new Vector3f(a).sub(0, depth, 0),
                new Vector3f(inner).sub(0, depth - drop, 0), new Vector3f(inner).sub(0, drop, 0)
        };
    }

    private static void vertex(MillenniumMesh.Sink out, Paint paint, Vector3fc p, int u, int v) {
        int color = switch (paint) {
            case LATITUDE_DECK -> 0xff625885;
            case LATITUDE_BEVEL -> 0xffc1bfe0;
            default -> 0xff413658;
        };
        out.put(p.x(), p.y(), p.z(), u, v, MillenniumFixtures.Kind.GIRDER.layer(), paint.ordinal(), 0, 255, color);
    }
}
