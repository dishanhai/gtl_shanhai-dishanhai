package com.dishanhai.gt_shanhai.common.machine.asteria;

import org.joml.Matrix4f;

/** R5 model space, before applying the controller facing. Only completed work ticks move the rings. */
public final class AsteriaRotation {
    private AsteriaRotation() {}

    public static float yaw(double ticks) {
        return (float) (ticks % 3600 * Math.PI / 1800);
    }

    public static float orbit(double ticks) {
        // Frame equality distinguishes signed zero. Give the stationary preview and full turns one pose.
        double phase = ticks % 1440;
        return phase == 0 ? 0f : (float) (-phase * Math.PI / 720);
    }

    public static Matrix4f oblique(float orbit) {
        return new Matrix4f().rotation(orbit, -.70062927f, .5f, -.50903696f);
    }
}
