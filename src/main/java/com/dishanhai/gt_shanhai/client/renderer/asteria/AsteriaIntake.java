package com.dishanhai.gt_shanhai.client.renderer.asteria;

/** Presentation only. A receipt can clear the bay; only an acknowledged next job can refill it. */
public final class AsteriaIntake {
    private boolean sampled, vacant, paid;
    private long lastReceipt;
    private double since = Double.NEGATIVE_INFINITY;
    private double span = 1;

    public void clear() {
        sampled = vacant = paid = false;
        since = Double.NEGATIVE_INFINITY;
    }

    public void sample(boolean hasBatch, long receipt, int duration, double tick) {
        if (sampled && hasBatch && (vacant || lastReceipt != receipt)) {
            since = tick;
            span = Math.clamp(duration * .10, 1, 6);
        } else if (!hasBatch) {
            since = Double.NEGATIVE_INFINITY;
        }
        sampled = true;
        paid = hasBatch;
        vacant = !hasBatch && receipt >= 0;
        lastReceipt = receipt;
    }

    public float amount(double tick, boolean reduced) {
        if (vacant) return 0;
        if (!paid || reduced) return 1;
        float t = (float) Math.clamp((tick - since) / span, 0, 1);
        return t * t * (3 - 2 * t);
    }
}
