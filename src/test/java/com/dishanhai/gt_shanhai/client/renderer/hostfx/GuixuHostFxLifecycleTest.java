package com.dishanhai.gt_shanhai.client.renderer.hostfx;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ChunkPos;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class GuixuHostFxLifecycleTest {
    @Test
    void samePositionRotationTakesPriorityOverRescanThrottle() {
        var ledger = new HostFxHide.Ledger<String>(Direction.EAST);
        ledger.record(new BlockPos(8, 72, 13), "casing");
        assertEquals(HostFxHide.Scan.REUSE, ledger.scan(Direction.EAST, false, 1000L, 1001L));
        assertEquals(HostFxHide.Scan.ROTATED, ledger.scan(Direction.NORTH, false, 1000L, 1001L));
        assertEquals(HostFxHide.Scan.ROTATED, ledger.scan(Direction.NORTH, true, null, 1001L));
        assertEquals(HostFxHide.Scan.RESCAN, ledger.scan(Direction.EAST, false, 1000L, 3000L));
    }

    @Test
    void chunkUnloadForgetsOnlyThatChunksCellsWithoutRestoringStaleAir() {
        var hostA = new HostFxHide.Ledger<String>(Direction.NORTH);
        var hostB = new HostFxHide.Ledger<String>(Direction.EAST);
        var first = new BlockPos(-1, 70, -16);
        var second = first.above();
        var adjacent = first.east();
        var chunk = ChunkPos.asLong(first);
        hostA.record(first, "bronze");
        hostA.record(second, "ring");
        hostA.record(adjacent, "casing");
        hostB.record(adjacent.above(), "other ship");
        assertFalse(hostB.discardChunk(chunk));
        assertTrue(hostA.discardChunk(chunk));
        assertFalse(hostA.discardChunk(chunk));
        assertEquals(1, hostA.cells.size());
        assertEquals("casing", hostA.cells.get(adjacent.asLong()));
        assertEquals("other ship", hostB.cells.get(adjacent.above().asLong()));
        // A reload with a new solid block and an empty cell must not revive the previous ring.
        hostA.record(first, "new casing");
        assertEquals("new casing", hostA.cells.get(first.asLong()));
        assertFalse(hostA.cells.containsKey(second.asLong()));
        hostA.cells.remove(first.asLong());
        hostA.unindex(first);
        assertFalse(hostA.discardChunk(chunk));
    }

    @Test
    void sameDimensionDifferentObjectCannotInheritBlocksOrReleaseNewWorld() {
        record World(String key) {}
        var a = new World("minecraft:overworld");
        var b = new World("minecraft:overworld");
        var ledger = new HashMap<Long, String>();
        var releases = new AtomicInteger();
        var scope = new HostFxLevelScope<World>(() -> {
            ledger.clear();
            releases.incrementAndGet();
        });
        scope.bind(a);
        ledger.put(12L, "casing");
        scope.bind(a);
        assertTrue(HostFxHidePolicy.needsRestore(true, 1000L, null, 3001L));
        assertFalse(scope.owns(b));
        assertEquals("casing", ledger.get(12L));
        scope.bind(b);
        assertTrue(ledger.isEmpty());
        ledger.put(12L, "new casing");
        scope.unload(a);
        assertTrue(scope.owns(b));
        assertEquals("new casing", ledger.get(12L));
        scope.unload(b);
        scope.unload(b);
        scope.bind(null);
        assertFalse(scope.owns(null));
        assertEquals(2, releases.get());
        assertTrue(ledger.isEmpty());
    }

    @Test
    void alternatingHostsReuseBothMeshesAndCloseOnlyTheInvalidatedOne() {
        var builds = new AtomicInteger();
        var closed = new ArrayList<Integer>();
        var cache = new HostFxCache<Integer>(4, closed::add);
        for (int frame = 0; frame < 120; frame++) {
            assertEquals(1, cache.acquire(1, Direction.NORTH, builds::incrementAndGet));
            assertEquals(2, cache.acquire(2, Direction.NORTH, builds::incrementAndGet));
        }
        assertEquals(2, builds.get());
        assertTrue(closed.isEmpty());
        cache.invalidate(1);
        assertEquals(2, cache.acquire(2, Direction.NORTH, builds::incrementAndGet));
        assertEquals(3, cache.acquire(1, Direction.NORTH, builds::incrementAndGet));
        assertEquals(4, cache.acquire(1, Direction.WEST, builds::incrementAndGet));
        assertEquals(List.of(1, 3), closed);
        cache.clear();
        cache.clear();
        assertEquals(List.of(1, 3, 2, 4), closed);
    }

    @Test
    void evictsLeastRecentlyUsedAndNeverReusesFailedBuildOrPreviousWorld() {
        var closed = new ArrayList<String>();
        var cache = new HostFxCache<String>(2, closed::add);
        var scope = new HostFxLevelScope<Object>(cache::clear);
        scope.bind(new Object());
        cache.acquire(1, Direction.EAST, () -> "A");
        cache.acquire(2, Direction.EAST, () -> "B");
        assertEquals("A", cache.acquire(1, Direction.EAST, () -> fail("cached")));
        cache.acquire(3, Direction.WEST, () -> "C");
        assertEquals(List.of("B"), closed);
        assertThrows(IllegalStateException.class, () -> cache.acquire(3, Direction.NORTH,
                () -> { throw new IllegalStateException("upload failed"); }));
        cache.acquire(3, Direction.NORTH, () -> "D");
        scope.bind(new Object());
        assertEquals(List.of("B", "C", "A", "D"), closed);
        assertEquals("E", cache.acquire(1, Direction.EAST, () -> "E"));
        scope.bind(null);
        assertEquals(5, closed.size());
    }
}
