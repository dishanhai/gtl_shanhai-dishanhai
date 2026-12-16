package com.dishanhai.gt_shanhai.common.machine.millennium;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/** The two inclined belts share their local cross section and world phase with the contact solver. */
public final class MillenniumOrbit {
    public static final int SEGMENTS = 192;
    public static final float HALF_WIDTH = 6.75f, HALF_HEIGHT = 1.15f;
    public static final int REACH = 187;

    private MillenniumOrbit() {}

    public static float radius(int ring) { return ring == 0 ? 163 : 179; }

    public static Quaternionf orientation(int ring, double elapsedTicks) {
        double angle = (ring == 0 ? .122 : -.102) * elapsedTicks / 20;
        return new Quaternionf().rotationX(ring == 0 ? .30f : -.23f)
                .rotateY((float) (angle % Math.TAU)).rotateZ(ring == 0 ? 1f : -1.05f);
    }

    public static List<MillenniumRing.Piece> belt(int ring) {
        var parts = new ArrayList<MillenniumRing.Piece>(SEGMENTS);
        for (int i = 0; i < SEGMENTS; ++i) {
            parts.add(new MillenniumRing.Piece(MillenniumRing.Part.PLATE, List.of(
                    vertex(i, radius(ring) - HALF_WIDTH), vertex(i, radius(ring) + HALF_WIDTH),
                    vertex(i + 1, radius(ring) + HALF_WIDTH), vertex(i + 1, radius(ring) - HALF_WIDTH))));
        }
        return List.copyOf(parts);
    }

    private static Vector3f vertex(int index, float radius) {
        double angle = Math.TAU * (index % SEGMENTS) / SEGMENTS;
        return new Vector3f((float) Math.cos(angle) * radius, HALF_HEIGHT, (float) -Math.sin(angle) * radius);
    }
}
