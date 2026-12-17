package com.dishanhai.gt_shanhai.common.machine.asteria;

import com.gregtechceu.gtceu.api.machine.trait.RecipeLogic.Status;

/** Map server recipe state to the two clocks in the ring snapshot. */
final class AsteriaProgress {
    private AsteriaProgress() {}

    static int progress(int elapsed, int duration) {
        return Math.max(0, Math.min(elapsed, duration));
    }

    static boolean working(boolean ready, Status status, int elapsed, int duration) {
        // A full progress bar can still be blocked on output. Only the delivery path can issue a receipt.
        return ready && status == Status.WORKING && elapsed >= 0 && elapsed < duration;
    }

    static boolean advanced(Status status, int before, int after) {
        return status == Status.WORKING && after > 0 && after == before + 1;
    }
}
