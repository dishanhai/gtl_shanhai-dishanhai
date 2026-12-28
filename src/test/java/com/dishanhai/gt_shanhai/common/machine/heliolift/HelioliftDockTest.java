package com.dishanhai.gt_shanhai.common.machine.heliolift;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.HashSet;

import static org.junit.jupiter.api.Assertions.*;

class HelioliftDockTest {
    @Test void oneShellRetainsOriginalOpticsAndAcceptsOptionalBays() {
        var core = HelioliftLayout.unified();
        var full = HelioliftLayout.expanded();
        var original = HelioliftLayout.of(HelioliftLayout.Tier.O);
        assertTrue(core.buildSize() > original.buildSize() + 10000);
        assertTrue(full.buildSize() > core.buildSize() + 3000);
        assertEquals(core.buildSize(), full.dockStart());
        assertEquals(original.beams(), full.beams());
        assertEquals(original.anchor(), full.anchor());
        assertEquals(original.controller(), full.controller());
        var reserved = new HashSet<>(full.walkway());
        full.beams().forEach(b -> reserved.addAll(b.path()));
        reserved.add(full.controller());
        for (var port : HelioliftSite.Port.values()) {
            var socket = port.host(original.tier()).relative(port.outside);
            reserved.add(socket);
            reserved.add(socket.relative(port.outside));
        }
        int sockets = 0;
        for (int i = 0; i < full.buildSize(); i++) {
            var pos = new BlockPos(full.x(i), full.y(i), full.z(i));
            assertTrue(reserved.add(pos), pos::toString);
            assertEquals(i, full.findBuild(pos));
            if (i < core.buildSize()) assertEquals(i, core.findBuild(pos));
            if (i < original.buildSize()) {
                assertEquals(i, original.findBuild(pos));
                assertEquals(original.material(i), full.material(i));
            }
            if (full.hatch(i)) {
                sockets++;
                assertEquals(-1, full.findBuild(pos.east()));
                assertFalse(reserved.contains(pos.east()));
            }
        }
        assertEquals(34, sockets);
        assertEquals("port", full.material(full.dockStart()));
        assertEquals(full.dockStart(), full.findBuild(full.dockKey()));
        var site = new HelioliftSite(new ResourceLocation("minecraft", "overworld"),
                new BlockPos(0, 120, 0), original.tier(), true);
        assertTrue(site.unified);
        assertThrows(IllegalArgumentException.class, () ->
                new HelioliftSite(site.dimension, site.center, HelioliftLayout.Tier.AB, true));
    }

    @Test void oldWallsAcceptHatchesWithoutEditingTheOriginalShell() {
        for (var tier : HelioliftLayout.Tier.values()) {
            var shape = HelioliftLayout.of(tier);
            int sockets = 0;
            for (int i = 0; i < shape.buildSize(); i++) if (shape.hatch(i)) {
                assertTrue(i >= shape.size());
                sockets++;
            }
            assertEquals(10, sockets);
            assertFalse(shape.hatch(-1));
            assertFalse(shape.hatch(shape.buildSize()));
        }
    }
}
