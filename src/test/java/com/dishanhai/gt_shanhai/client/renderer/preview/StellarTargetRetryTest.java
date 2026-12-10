package com.dishanhai.gt_shanhai.client.renderer.preview;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class StellarTargetRetryTest {
    @Test
    void failureRetriesAtTheSameDimensionsWithoutChurningEveryFrame() {
        var retry = new StellarTargetRetry();
        assertTrue(retry.due(true, false, 100));
        retry.result(false, 100); // Both requested and lower-resolution targets failed.
        for (long t = 116; t < 3_100; t += 16) assertFalse(retry.due(false, false, t));
        assertTrue(retry.due(false, false, 3_100));
        retry.result(true, 3_100);
        assertFalse(retry.due(false, true, 20_000));
        assertTrue(retry.due(false, false, 20_000));
    }

    @Test
    void actualConfigurationChangeCanAllocateDuringFailureCooldown() {
        var retry = new StellarTargetRetry();
        retry.result(false, 100);
        assertTrue(retry.due(true, false, 101));
        assertFalse(retry.due(false, false, 101));
        retry.result(true, 101); // A valid fallback is also considered ready.
        assertFalse(retry.due(false, true, 3_100));
    }
}
