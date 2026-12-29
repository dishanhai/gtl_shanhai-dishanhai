package com.dishanhai.gt_shanhai.client.renderer.hostfx;

import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class GuixuHostFxAdmissionTest {
    @Test
    void fifthVisibleControllerKeepsRealBlocksUntilOneLedgerRetires() {
        var builds = new AtomicInteger();
        var closed = new ArrayList<Integer>();
        var cache = new HostFxCache<Integer>(4, closed::add);
        int real = 0;
        for (int frame = 0; frame < 120; frame++) {
            for (int host = 1; host <= 5; host++) {
                if (cache.admits(host)) {
                    assertEquals(host, cache.acquire(host, Direction.NORTH, builds::incrementAndGet));
                } else {
                    assertEquals(5, host);
                    real++;
                }
            }
        }
        assertEquals(120, real);
        assertEquals(4, builds.get());
        assertTrue(closed.isEmpty());
        cache.invalidate(2);
        assertTrue(cache.admits(5));
        assertEquals(5, cache.acquire(5, Direction.NORTH, builds::incrementAndGet));
        assertEquals(List.of(2), closed);
        assertFalse(cache.admits(2));
        cache.clear();
        assertTrue(cache.admits(2));
        assertEquals(5, closed.size());
    }
}
