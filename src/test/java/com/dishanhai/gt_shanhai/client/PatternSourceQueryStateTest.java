package com.dishanhai.gt_shanhai.client;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class PatternSourceQueryStateTest {
    private final PatternSourceQueryState<String, String> cache = new PatternSourceQueryState<>();

    @Test
    void aMissingReplyCanRetryAndItsLateReplyCannotFillTheRetry() {
        assertTrue(cache.shouldPoll(0));
        long old = cache.start(List.of("iron"), 0);
        assertFalse(cache.shouldPoll(ms(1999)));
        assertTrue(cache.shouldPoll(ms(2000)));
        long retry = cache.start(List.of("iron"), ms(2000));
        cache.finish(old, Map.of("iron", "old"), ms(2001));
        assertNull(cache.get("iron", ms(2001)));
        cache.finish(retry, Map.of("iron", "new"), ms(2002));
        assertEquals("new", cache.get("iron", ms(2003)));
    }

    @Test
    void switchingScopeDiscardsMatchesPendingAndOldReplies() {
        assertTrue(cache.shouldPoll(0));
        long a = cache.start(List.of("iron"), 0);
        cache.finish(a, Map.of("iron", "old"), ms(1));
        assertTrue(cache.shouldPoll(ms(350)));
        long b = cache.start(List.of("copper"), ms(350));

        cache.reset();
        assertNull(cache.get("iron", ms(351)));
        assertTrue(cache.shouldPoll(ms(351)));
        long c = cache.start(List.of("copper"), ms(351));
        assertNotEquals(b, c);
        cache.finish(b, Map.of("copper", "wrong world"), ms(352));
        assertNull(cache.get("copper", ms(352)));
        cache.finish(c, Map.of("copper", "current world"), ms(353));
        assertEquals("current world", cache.get("copper", ms(353)));
    }

    @Test
    void partialRepliesBackOffMissesWithoutTreatingUnrequestedKeysAsHits() {
        assertTrue(cache.shouldPoll(0));
        long id = cache.start(List.of("iron", "copper"), 0);
        cache.finish(id, Map.of("copper", "here", "tungsten", "unexpected"), ms(1));
        assertTrue(cache.known("iron", ms(3000)));
        assertNull(cache.get("iron", ms(3000)));
        assertFalse(cache.known("iron", ms(3001)));
        assertFalse(cache.known("tungsten", ms(1)));
        assertEquals("here", cache.get("copper", ms(3001)));
        assertNull(cache.get("copper", ms(30001)));
    }

    @Test
    void visitingMoreThanCacheCapacityDropsOlderCoordinates() {
        for (int batch = 0; batch <= 8; batch++) {
            long now = ms(batch * 350L);
            assertTrue(cache.shouldPoll(now));
            Map<String, String> matches = new HashMap<>();
            for (int i = 0; i < 128; i++) {
                String key = Integer.toString(batch * 128 + i);
                matches.put(key, key);
            }
            cache.finish(cache.start(List.copyOf(matches.keySet()), now), matches, now);
        }
        assertNull(cache.get("0", ms(2800)));
        assertEquals("1024", cache.get("1024", ms(2800)));
    }

    private static long ms(long value) {
        return TimeUnit.MILLISECONDS.toNanos(value);
    }
}
