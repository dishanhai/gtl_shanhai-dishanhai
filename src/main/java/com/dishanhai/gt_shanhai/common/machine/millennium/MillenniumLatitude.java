package com.dishanhai.gt_shanhai.common.machine.millennium;

import org.joml.Vector3f;
import org.joml.Vector3fc;

import java.util.ArrayList;
import java.util.List;

/** 两道固定纬环。渲染和双端接触共用同一组弦端点。 */
public final class MillenniumLatitude {
    public static final int SEGMENTS = 192;
    public static final float RADIUS = 120, HEIGHT = 42, HALF_WIDTH = 1.25f, HALF_HEIGHT = .625f;

    /** 从 +Y 看，顶面依次为当前内、外沿和下一站外、内沿。底面沿 -Y 平移两倍半高。 */
    public record Segment(List<Vector3fc> top) {}

    /** 先上环，再下环。每圈从主控一侧的 +X 朝 -Z 排列。 */
    public static final List<Segment> SECTIONS = segments();

    private MillenniumLatitude() {}

    private static List<Segment> segments() {
        var segments = new ArrayList<Segment>(2 * SEGMENTS);
        for (float y : new float[]{HEIGHT + HALF_HEIGHT, -HEIGHT + HALF_HEIGHT}) {
            var inner = new Vector3f[SEGMENTS];
            var outer = new Vector3f[SEGMENTS];
            for (int i = 0; i < SEGMENTS; i++) {
                double angle = Math.TAU * i / SEGMENTS;
                double x = Math.cos(angle), z = -Math.sin(angle);
                inner[i] = new Vector3f((float) ((RADIUS - HALF_WIDTH) * x), y, (float) ((RADIUS - HALF_WIDTH) * z));
                outer[i] = new Vector3f((float) ((RADIUS + HALF_WIDTH) * x), y, (float) ((RADIUS + HALF_WIDTH) * z));
            }
            for (int i = 0; i < SEGMENTS; i++) {
                int next = (i + 1) % SEGMENTS;
                segments.add(new Segment(List.of(inner[i], outer[i], outer[next], inner[next])));
            }
        }
        return List.copyOf(segments);
    }
}
