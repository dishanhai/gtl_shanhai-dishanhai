package com.dishanhai.gt_shanhai.client.renderer.preview;

/** Retry a failed scene or model allocation without rebuilding targets on every frame. */
final class StellarTargetRetry {
    private static final long COOLDOWN_MS = 3_000;
    private long nextAttempt = Long.MIN_VALUE;

    boolean due(boolean changed, boolean ready, long now) {
        return changed || !ready && now >= nextAttempt;
    }

    void result(boolean ready, long now) {
        nextAttempt = ready ? Long.MIN_VALUE : now + COOLDOWN_MS;
    }
}
