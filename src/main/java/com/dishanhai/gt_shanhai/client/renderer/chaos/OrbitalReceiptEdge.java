package com.dishanhai.gt_shanhai.client.renderer.chaos;

/** Bounded one-shots are observations, not deferred rewards. Do not replay a backlog on reconnect. */
final class OrbitalReceiptEdge {
    private OrbitalReceiptEdge() {}
    static boolean isSingleStep(long previous, long next, long observedInterval) {
        return previous >= 0 && next > previous && next - previous == 1
                && observedInterval > 0 && observedInterval <= 10;
    }
}
