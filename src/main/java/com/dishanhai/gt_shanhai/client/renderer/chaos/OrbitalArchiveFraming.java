package com.dishanhai.gt_shanhai.client.renderer.chaos;

/** Extents of the real archive surface in the reset pose, measured on the mesh worker. */
record OrbitalArchiveFraming(float horizontal, float vertical) {
    static final float YAW = -.53f;
    static final float PITCH = .42f;
    static final float DISTANCE = 460f;
    private static final float SAFE_X = .88f;
    private static final float SAFE_Y = .86f;

    float halfAngleTan(float aspect) {
        // Keep the scale stable while orbiting. Only the viewport, not mouse motion, changes the reset fit.
        return Math.max(.12f, Math.max(horizontal / (SAFE_X * aspect), vertical / SAFE_Y));
    }

    static final class Measure {
        private final float cy = (float) Math.cos(YAW), sy = (float) Math.sin(YAW);
        private final float cp = (float) Math.cos(PITCH), sp = (float) Math.sin(PITCH);
        private float horizontal, vertical;

        void include(float x, float y, float z) {
            float rx = cy * x + sy * z;
            float rz = -sy * x + cy * z;
            float ry = cp * y - sp * rz;
            float depth = DISTANCE - sp * y - cp * rz;
            if (depth <= 0) return;
            horizontal = Math.max(horizontal, Math.abs(rx) / depth);
            vertical = Math.max(vertical, Math.abs(ry) / depth);
        }

        OrbitalArchiveFraming finish() {
            return new OrbitalArchiveFraming(horizontal, vertical);
        }
    }
}
