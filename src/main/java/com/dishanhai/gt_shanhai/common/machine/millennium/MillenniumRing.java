package com.dishanhai.gt_shanhai.common.machine.millennium;

import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import java.util.ArrayList;
import java.util.List;

/** 赤道环的实体截面。局部正东对准主机，正角从东转向北。 */
public final class MillenniumRing {
    public static final int PITCHES = 60;
    public static final int STEP_TICKS = 30;
    public static final int PERIOD = PITCHES * STEP_TICKS;
    public static final float RADIUS = 146.5f;
    public static final float HALF_HEIGHT = 2.125f;

    public enum Part { PLATE, RAIL, LINK, SOCKET, ARM }

    /** 从上向下挤出相同厚度的凸多边形。顶面按外法线 +Y 排列，底面对称。 */
    public record Piece(Part part, List<Vector3fc> top) {
        public float height() { return 2 * top.getFirst().y(); }
        public Vector3f center() {
            Vector3f result = new Vector3f();
            for (Vector3fc p : top) result.add(p);
            return result.div(top.size()).mul(1, 0, 1);
        }
    }

    public static final List<Piece> ROTOR = plates();
    public static final List<Piece> STATION = station();

    private MillenniumRing() {}

    // 每经过一个节距，整列相同的板片沿用下一片的索引。首尾交接完全藏在两座固定承座内。
    // 推挤要用当前这片的上一刻位置；直接对上一刻取模会把穿过接缝的速度算反。
    public static Quaternionf orientation(double elapsed) {
        return orientation(elapsed, 0);
    }

    static Quaternionf orientation(double elapsed, double offset) {
        double phase = elapsed % STEP_TICKS - STEP_TICKS * .5 + offset;
        return new Quaternionf().rotationY((float) (Math.TAU * phase / PERIOD));
    }

    private static List<Piece> plates() {
        var pieces = new ArrayList<Piece>();
        for (int i = 2; i <= PITCHES - 2; i++) {
            double a = i * 360. / PITCHES;
            pieces.add(polar(Part.PLATE, 1.125f, a,
                    131, -1.87, 132.45, -2.45, 139.6, -2.45, 141, -1.91,
                    141, 2.12, 140.2, 2.45, 131.86, 2.45, 131, 2.10));
            pieces.add(polar(Part.LINK, .4375f, a,
                    140.75, -.57, 142.75, -.57, 142.75, .57, 140.75, .57));
            pieces.add(polar(Part.RAIL, .75f, a,
                    142.5, -2.49, 144.1, -2.49, 144.75, -2.20, 144.75, 2.49, 142.5, 2.49));
        }
        return List.copyOf(pieces);
    }

    private static List<Piece> station() {
        var pieces = new ArrayList<Piece>();
        // 两侧从蓝图控制舱的 ±6.5 格外侧接出。主机正面和全部八个舱口留空。
        for (int side : new int[]{1, -1}) {
            pieces.add(polar(Part.SOCKET, HALF_HEIGHT, side * 9.,
                    129, -3.2, RADIUS, -3.2, RADIUS, 3.2, 129, 3.2));
            var points = new ArrayList<Vector3fc>();
            for (var p : List.of(new Vector3f(124.5f, .5f, -6.5f), new Vector3f(126.5f, .5f, -6.5f),
                    new Vector3f(138, .5f, -14.8f), new Vector3f(130, .5f, -15.5f),
                    new Vector3f(124.5f, .5f, -11.5f))) {
                points.add(p.mul(1, 1, side));
            }
            pieces.add(new Piece(Part.ARM, List.copyOf(side == 1 ? points : points.reversed())));
        }
        return List.copyOf(pieces);
    }

    private static Piece polar(Part part, float height, double angle, double... coordinates) {
        var points = new ArrayList<Vector3fc>(coordinates.length / 2);
        for (int j = 0; j < coordinates.length; j += 2) {
            double a = Math.toRadians(angle + coordinates[j + 1]);
            double r = coordinates[j];
            points.add(new Vector3f((float) (r * Math.cos(a)), height, (float) (-r * Math.sin(a))));
        }
        return new Piece(part, List.copyOf(points));
    }
}
