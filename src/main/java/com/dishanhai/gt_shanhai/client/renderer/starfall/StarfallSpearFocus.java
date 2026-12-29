package com.dishanhai.gt_shanhai.client.renderer.starfall;

/** Right-handed rotations about +X in radians, then signed travel in model units. */
record StarfallSpearFocus(float bigAngle, float smallAngle, float bigOffset, float smallOffset) {
    private static final StarfallSpearFocus REST = new StarfallSpearFocus(0, 0, 0, 0);
    // The source ring makes two turns in 499/24 seconds. The two mounts play at 0.5x and 1.5x.
    private static final int SPAN = 499;
    private static final double RADIANS = 4.0 * Math.PI / SPAN;

    static StarfallSpearFocus sample(long tick, float partial, boolean reduced) {
        if (reduced) return REST;
        // In 2495 ticks the mounts finish 3 and 9 clips. Reduce before converting long world
        // times to floating point. The independent 240 s plasma clock would jump mid-turn.
        double time = Math.floorMod(tick, 5 * SPAN) + (double) partial;
        double big = (time * 3 / 5) % SPAN;
        double small = (time * 9 / 5) % SPAN;
        return new StarfallSpearFocus((float) (big * RADIANS), (float) (small * RADIANS),
                travel(big, .30), travel(small, .15));
    }

    private static float travel(double u, double scale) {
        // ring_2 moves inward at 0..124 and 249..374, easing to rest at each reversal.
        // The model is already anchored in the bind pose. Only apply the delta from it.
        double leg = u < 124 ? u / 124 : 1 + (u - 124) / 125;
        double t = 1 - Math.abs(leg % 2 - 1);
        return t == 0 ? 0 : (float) (-scale * 1.15688 * t * t * (3 - 2 * t));
    }
}
