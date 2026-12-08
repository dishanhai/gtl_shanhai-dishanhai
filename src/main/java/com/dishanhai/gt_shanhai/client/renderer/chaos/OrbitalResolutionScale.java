// Author: dishanhai
package com.dishanhai.gt_shanhai.client.renderer.chaos;

/** Selects a bounded world scale from sustained render work. Times are monotonic. */
final class OrbitalResolutionScale {
    private static final double STEP = 1.0 / 16;
    private static final double OVER_BUDGET = 1.08;
    private static final double UNDER_BUDGET = .78;
    private static final long DEGRADE_NS = 1_500_000_000L;
    private static final long RECOVER_NS = 3_000_000_000L;
    private static final long FRAME_GAP_NS = 250_000_000L;

    private double scale = 1, workNs;
    private long lastFrame, outsideBudgetNs;
    private int direction;

    double update(long now, long measuredNs, int targetFps, double minimum, double maximum) {
        scale = Math.clamp(scale, minimum, maximum);
        long elapsed = now - lastFrame;
        lastFrame = now;
        if (measuredNs <= 0 || elapsed <= 0 || elapsed > FRAME_GAP_NS) {
            workNs = Math.max(0, measuredNs);
            outsideBudgetNs = 0;
            direction = 0;
            return scale;
        }
        workNs += (measuredNs - workNs) * -Math.expm1(-elapsed / 350_000_000d);
        double fraction = workNs * targetFps / 1_000_000_000d;
        int nextDirection = fraction > OVER_BUDGET && scale > minimum ? -1
                : fraction < UNDER_BUDGET && scale < maximum ? 1 : 0;
        if (nextDirection == 0 || nextDirection != direction) outsideBudgetNs = 0;
        else outsideBudgetNs += elapsed;
        direction = nextDirection;
        if (outsideBudgetNs >= (direction < 0 ? DEGRADE_NS : RECOVER_NS)) {
            scale = Math.clamp(scale + direction * STEP, minimum, maximum);
            outsideBudgetNs = 0;
        }
        return scale;
    }

    double pause(double minimum, double maximum) {
        lastFrame = 0;
        outsideBudgetNs = 0;
        direction = 0;
        scale = Math.clamp(scale, minimum, maximum);
        return scale;
    }

    void reset() {
        scale = 1;
        workNs = 0;
        pause(1, 1);
    }

    static int pixels(int dimension, double scale) {
        return Math.clamp(Math.round(dimension * scale), 1, dimension);
    }
}
