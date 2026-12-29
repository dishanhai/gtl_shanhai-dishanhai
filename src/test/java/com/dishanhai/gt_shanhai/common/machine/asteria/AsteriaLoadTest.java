package com.dishanhai.gt_shanhai.common.machine.asteria;

import com.dishanhai.gt_shanhai.common.machine.StellarLoad;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AsteriaLoadTest {
    @Test void threadsSumWithinOneTickAndDeliveryIsAnIndependentImpulse() {
        var sample = new AsteriaLoad();
        assertTrue(sample.paid(11, 16, 64));
        assertFalse(sample.paid(11, 16, 128));
        assertTrue(sample.paid(12, 8, 0));
        assertEquals(StellarLoad.mining(32, 192, 0), sample.drain());
        sample.delivered(42);
        assertEquals(StellarLoad.mining(0, 0, 42), sample.drain());
        assertSame(StellarLoad.NONE, sample.drain());
        assertFalse(sample.paid(12, 8, 0));
        assertTrue(sample.paid(25, 8, 0));
    }

    @Test void saturatedTotalsNeverWrapOrCarryOverAfterRemoval() {
        var sample = new AsteriaLoad();
        for (int i = 0; i < 2; i++) {
            sample.paid(1, Long.MAX_VALUE, Long.MAX_VALUE);
            sample.delivered(Long.MAX_VALUE);
        }
        var peak = sample.drain();
        assertEquals(1, peak.parallel());
        assertEquals(1, peak.transfer());
        assertEquals(1, peak.delivery());
        sample.paid(2, 1, 0);
        sample.clear();
        assertSame(StellarLoad.NONE, sample.drain());
    }
}
