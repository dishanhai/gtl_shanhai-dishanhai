package com.dishanhai.gt_shanhai.common.machine.starfall;

import org.junit.jupiter.api.Test;

import static com.dishanhai.gt_shanhai.common.machine.starfall.StarfallSpearPulse.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StarfallSpearPulseTest {
    @Test
    void onlyAFormedControllerCanStartEvenAtWorldTickZero() {
        assertEquals(Request.UNFORMED, request(false, IDLE, 0));
        assertEquals(Request.START, request(true, IDLE, 0));
        assertEquals(0, activeStart(0, 0));
        assertEquals(Request.BUSY, request(true, 0, 0));
        assertEquals(Request.UNFORMED, request(false, 0, 10));
    }

    @Test
    void repeatedRequestsCannotRestartChargingOrExtendTheBeam() {
        assertEquals(20, BEAM_TICK);
        assertEquals(30, GATE_TICK);
        assertEquals(100, DURATION_TICKS);
        long start = 2_900_000_000L;
        for (int age = 0; age < DURATION_TICKS; age++) {
            assertEquals(start, activeStart(start, start + age));
            assertEquals(Request.BUSY, request(true, start, start + age));
        }
        assertEquals(IDLE, activeStart(start, start + DURATION_TICKS));
        assertEquals(Request.START, request(true, start, start + DURATION_TICKS));
    }

    @Test
    void staleAndResetClocksNeverDisplayAnOldPulse() {
        assertEquals(IDLE, activeStart(IDLE, 1));
        assertEquals(IDLE, activeStart(20, 19));
        assertEquals(IDLE, activeStart(0, Long.MAX_VALUE));
        assertEquals(IDLE, activeStart(Long.MIN_VALUE, 0));
        assertEquals(Long.MAX_VALUE - 1, activeStart(Long.MAX_VALUE - 1, Long.MAX_VALUE));
        assertEquals(Request.START, request(true, IDLE, 1));
    }

    @Test
    void lateCooldownSyncCannotRelightTheJetsAfterThePulseFades() {
        for (long start : new long[]{0, 2_900_000_000L, Long.MAX_VALUE - 102}) {
            assertTrue(chargeVisible(start, start));
            assertTrue(chargeVisible(start, start + 99));
            assertFalse(chargeVisible(start, start + 100));
            assertFalse(chargeVisible(start, start + 102));
            assertTrue(chargeVisible(IDLE, start + 102));
            assertTrue(chargeVisible(start + 102, start + 102));
        }
    }

    @Test
    void paidChargeSurvivesPausesAndClientClockLagBeforeIgnition() {
        assertTrue(chargeVisible(IDLE, 0));
        assertTrue(chargeVisible(IDLE, Long.MAX_VALUE));
        assertTrue(chargeVisible(20, 19));
        assertEquals(IDLE, activeStart(20, 19));
        assertFalse(chargeVisible(Long.MIN_VALUE, 0));
    }
}
