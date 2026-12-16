package com.dishanhai.gt_shanhai.common.machine.millennium;

import net.minecraft.world.phys.AABB;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import java.util.Arrays;

/** The bright part of each world-space flare is a chain of capsules. No camera or display settings enter this clock. */
public final class MillenniumFlares {
    public static final int LOOPS = 14;
    public static final int SEGMENTS = 32;
    public static final float RADIUS = .46f;
    private static final int PERIOD = 2400;
    private final Vector3f[] points = new Vector3f[LOOPS * (SEGMENTS + 1)];

    public MillenniumFlares() {
        Arrays.setAll(points, i -> new Vector3f());
    }

    public static int seed(int loop) {
        return (loop * 97 + 29) & 255;
    }

    public static Vector3f axis(int loop) {
        double y = (loop + .5) * 2 / LOOPS - 1;
        double azimuth = loop * 2.399963229728653;
        double r = Math.sqrt(1 - y * y);
        return new Vector3f((float) (r * Math.cos(azimuth)), (float) y, (float) (r * Math.sin(azimuth)));
    }

    public Vector3fc point(int loop, int step) {
        return points[loop * (SEGMENTS + 1) + step];
    }

    /** Called once per rendered site or once per server site with a player in the warning zone. */
    public void sample(double tick) {
        double angle = Math.TAU * (tick % PERIOD) / PERIOD;
        var across = new Vector3f();
        var north = new Vector3f();
        for (int loop = 0; loop < LOOPS; loop++) {
            var normal = axis(loop);
            normal.rotateY((float) (2 * angle + normal.y * normal.y * .46));
            double phase = Math.TAU * seed(loop) / 255;
            across.set(normal.z, 0, -normal.x).normalize().rotateAxis((float) phase, normal.x, normal.y, normal.z);
            normal.cross(across, north);
            // Six long prominences stand clear of the core. Their feet and the shorter loops are embedded.
            boolean major = loop % 2 == 0 && loop < 12;
            double lift = (major ? 10.1 : 4.2) + 1.25 * Math.cos(phase + angle * 12);
            double span = (major ? 5.6 : 3.2) + .55 * Math.cos(2 * phase);
            for (int step = 0; step <= SEGMENTS; step++) {
                double u = Math.PI * step / SEGMENTS;
                double bow = Math.sin(u);
                float radial = (float) (MillenniumGeometry.CORE_RADIUS - 1.85 + bow * lift);
                float side = (float) (span * Math.cos(u) + bow * Math.sin(phase + angle * 8));
                float curl = (float) (bow * (1.4 * Math.cos(u) + .62 * Math.sin(phase + 3 * u + angle * 7)));
                points[loop * (SEGMENTS + 1) + step].set(normal).mul(radial).fma(side, across).fma(curl, north);
            }
        }
    }

    boolean touches(AABB local) {
        for (int loop = 0; loop < LOOPS; loop++) {
            for (int step = 0; step < SEGMENTS; step++) {
                if (touches(local, point(loop, step), point(loop, step + 1))) return true;
            }
        }
        return false;
    }

    static boolean touches(AABB box, Vector3fc a, Vector3fc b) {
        if (Math.min(a.x(), b.x()) > box.maxX + RADIUS || Math.max(a.x(), b.x()) < box.minX - RADIUS
                || Math.min(a.y(), b.y()) > box.maxY + RADIUS || Math.max(a.y(), b.y()) < box.minY - RADIUS
                || Math.min(a.z(), b.z()) > box.maxZ + RADIUS || Math.max(a.z(), b.z()) < box.minZ - RADIUS) return false;

        // Squared distance to the box is convex along a segment. Search its derivative only for
        // broad-phase survivors, avoiding the square corners of a simple inflated-box hit test.
        // Promote before subtraction so reversing a tangent segment cannot move the endpoint outside the radius.
        double dx = (double) b.x() - a.x(), dy = (double) b.y() - a.y(), dz = (double) b.z() - a.z();
        double low = 0, high = 1;
        for (int i = 0; i < 22; i++) {
            double t = i < 2 ? i : (low + high) * .5;
            double x = offset(a.x() + t * dx, box.minX, box.maxX);
            double y = offset(a.y() + t * dy, box.minY, box.maxY);
            double z = offset(a.z() + t * dz, box.minZ, box.maxZ);
            if (x * x + y * y + z * z <= (double) RADIUS * RADIUS + 1e-10) return true;
            boolean rising = x * dx + y * dy + z * dz > 0;
            if (i == 0 && rising || i == 1 && !rising) return false;
            if (rising) high = t;
            else low = t;
        }
        return false;
    }

    private static double offset(double value, double min, double max) {
        return value - Math.clamp(value, min, max);
    }
}
