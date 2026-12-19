package com.dishanhai.gt_shanhai.common.machine.asteria;

import com.dishanhai.gt_shanhai.common.machine.StellarLoad;

/** Sum simultaneous native recipe threads, then retain the busiest paid tick in the sample window. */
final class AsteriaLoad {
    private long tick, lanes, received, peakLanes, peakReceived, delivered;

    void paid(long now, long parallel, long cwu) {
        if (tick != now) {
            tick = now;
            lanes = received = 0;
        }
        lanes = AsteriaLedger.sum(lanes, parallel);
        received = AsteriaLedger.sum(received, cwu);
        peakLanes = Math.max(peakLanes, lanes);
        peakReceived = Math.max(peakReceived, received);
    }

    void delivered(long items) {
        delivered = AsteriaLedger.sum(delivered, items);
    }

    StellarLoad drain() {
        var result = StellarLoad.mining(peakLanes, peakReceived, delivered);
        clear();
        return result;
    }

    void clear() {
        lanes = received = peakLanes = peakReceived = delivered = 0;
    }
}
