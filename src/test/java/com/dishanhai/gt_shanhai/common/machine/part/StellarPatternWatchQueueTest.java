package com.dishanhai.gt_shanhai.common.machine.part;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class StellarPatternWatchQueueTest {
    @Test void highCardinalityFutureWatchesRemainPendingAndOnlyMaturedOnesAreReturned() {
        var queue = new StellarPatternWatchQueue<Integer, String>();
        for (int i = 0; i < 16_384; i++) queue.put(i, "later", 1_000L);
        queue.put(-1, "first", 40L);
        queue.put(-2, "next", 41L);
        assertEquals(List.of(), queue.ready(39L));
        assertEquals(List.of("first", "next"), queue.ready(41L));
        assertEquals(List.of(), queue.ready(999L));
        assertEquals(16_384, queue.ready(1_000L).size());
        assertTrue(queue.ready(1_001L).isEmpty());
    }

    @Test void replacesOldDeadlineAndRescheduleNeverOverwritesNewWatch() {
        var queue = new StellarPatternWatchQueue<String, String>();
        queue.put("slot", "old", 10L);
        queue.put("slot", "new", 20L);
        queue.putIfAbsent("slot", "stale callback", 11L);
        assertTrue(queue.ready(10L).isEmpty());
        assertTrue(queue.ready(11L).isEmpty());
        assertEquals(List.of("new"), queue.ready(20L));
        queue.putIfAbsent("slot", "retry", 30L);
        assertEquals(List.of("retry"), queue.ready(30L));
        queue.put("slot", "unload", 200L);
        queue.clear();
        assertTrue(queue.ready(1_000L).isEmpty());
    }
}
