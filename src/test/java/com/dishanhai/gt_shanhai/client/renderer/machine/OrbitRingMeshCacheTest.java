package com.dishanhai.gt_shanhai.client.renderer.machine;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class OrbitRingMeshCacheTest {
    @Test void malformedModelDoesNotRetryOnEveryFrameAndReloadClearsTheFailure() {
        var cache = new OrbitRingMeshCache();
        var attempts = new AtomicInteger();
        Supplier<String[][][]> unavailable = () -> {
            attempts.incrementAndGet();
            throw new IllegalArgumentException("test invalid ring asset");
        };
        assertNull(cache.get("test", unavailable, ignored -> null));
        for (int i = 0; i < 40; i++) assertNull(cache.get("test", unavailable, ignored -> null));
        assertEquals(1, attempts.get());
        cache.release();
        assertNull(cache.get("test", unavailable, ignored -> null));
        assertEquals(2, attempts.get());
    }
}
