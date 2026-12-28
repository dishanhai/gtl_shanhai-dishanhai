package com.dishanhai.gt_shanhai.common.machine.oreline;

import org.junit.jupiter.api.Test;

import static com.dishanhai.gt_shanhai.common.machine.oreline.UvOreProfile.CASCADE;
import static com.dishanhai.gt_shanhai.common.machine.oreline.UvOreProfile.PRISM;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UvOreProfileTest {
    @Test
    void onlyCompleteGroupsAdvanceTheLine() {
        for (int upgraded = 0; upgraded <= 12; upgraded++) {
            assertEquals(65_565 * (1 + upgraded / 3), PRISM.limit(upgraded));
            assertEquals(1_310_022 * (1 + upgraded / 6), CASCADE.limit(upgraded));
            assertEquals(1 << (upgraded / 3), PRISM.divisor(upgraded));
            assertEquals(upgraded < 6 ? 8 : upgraded < 12 ? 16 : 64, CASCADE.divisor(upgraded));
        }
        assertEquals(327_825, PRISM.limit(12));
        assertEquals(3_930_066, CASCADE.limit(12));
    }

    @Test
    void fullThroughputLeavesRoomForPerfectOverclockOnOneUv16AHatch() {
        long power = 16 * 524_288L;
        for (var line : UvOreProfile.values()) {
            long eut = line == PRISM ? 8 : 30;
            for (int n = 0; n <= 12; n++) {
                assertEquals(line.limit(n), line.affordable(eut, power, n));
            }
            assertTrue(line.consumption(eut, line.limit(12), 12) * 4 <= power);
        }
        assertEquals(163_913, PRISM.consumption(8, 327_825, 12));
        assertEquals(1_842_219, CASCADE.consumption(30, 3_930_066, 12));
    }

    @Test
    void partialBatchRoundsUpAndNeverOverdrawsOrRunsFree() {
        assertEquals(0, CASCADE.affordable(30, 0, 12));
        assertEquals(0, PRISM.affordable(0, 8, 0));
        assertEquals(0, PRISM.affordable(8, 7, 0));
        assertEquals(1, CASCADE.consumption(30, 1, 12));
        assertEquals(2, CASCADE.affordable(30, 1, 12));
        for (var line : UvOreProfile.values()) {
            for (int n = 0; n <= 12; n++) {
                for (long eut : new long[]{1, 8, 30, 512, 524_288}) {
                    for (long supply : new long[]{1, 8, 128, 524_288, 8_388_608, Long.MAX_VALUE}) {
                        int count = line.affordable(eut, supply, n);
                        assertTrue(count >= 0 && count <= line.limit(n));
                        if (count > 0) assertTrue(line.consumption(eut, count, n) <= supply);
                        if (count < line.limit(n)) assertTrue(line.consumption(eut, count + 1, n) > supply);
                    }
                }
            }
        }
    }
}
