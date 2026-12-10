package com.dishanhai.gt_shanhai.client.renderer.chaos;

import org.joml.Vector3f;

/** Bounded acquisition of a fixed or moving target. Input interrupts at the last presented point. */
final class OrbitalFocus {
    private static final long ACQUIRE_NS = 300_000_000;
    private final Vector3f from = new Vector3f();
    private long start;
    private boolean moving;

    void begin(Vector3f current, Vector3f target, long now) {
        from.set(current);
        start = now;
        moving = !current.equals(target);
    }

    boolean interrupt() {
        boolean wasMoving = moving;
        moving = false;
        return wasMoving;
    }

    void sample(Vector3f center, Vector3f target, long now, boolean reduced) {
        if (moving && !reduced && now - start < ACQUIRE_NS) {
            float t = Math.max(0f, (now - start) / (float) ACQUIRE_NS);
            center.set(from).lerp(target, t * t * (3f - 2f * t));
        } else {
            moving = false;
            center.set(target);
        }
    }
}
