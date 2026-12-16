// Author: dishanhai
package com.dishanhai.gt_shanhai.common.machine.chaos;

import com.dishanhai.gt_shanhai.common.machine.chaos.ChaosDeviceBlock.Device;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

final class OrbitalMaterialLayoutTest {
    private static final BlockPos ORIGIN = new BlockPos(-49, 137, 87);

    @Test
    void pendingArchiveNeverBlocksPacketOrChunkReaders() throws Exception {
        var structure = ChaosStructure.load("orbital_rift_sealed");
        var gate = new CompletableFuture<ChaosStructure>();
        var layout = new OrbitalMaterialLayout(gate);
        var facing = OrbitalOrientation.EAST;
        var controller = facing.world(ORIGIN, 0, 32, 9);
        var mutable = ORIGIN.mutable();
        CompletableFuture<long[]> dirty;
        try {
            dirty = assertTimeoutPreemptively(Duration.ofSeconds(2), () -> {
                var sections = layout.sectionsAsync(mutable, facing);
                assertFalse(sections.isDone());
                assertFalse(layout.containsReady(ORIGIN, controller, Device.CONTROLLER, facing));
                return sections;
            });
            mutable.set(4096, 0, 0);
        } finally {
            gate.complete(structure);
        }
        assertTrue(Arrays.stream(dirty.get(15, TimeUnit.SECONDS)).anyMatch(s -> s == SectionPos.asLong(controller)));
        assertTrue(layout.containsReady(ORIGIN, controller, Device.CONTROLLER, facing));
        assertFalse(layout.containsReady(ORIGIN, controller, Device.LOGIC, facing));
    }

    @Test
    void failedArchiveKeepsStaticMaterialAndSignalsRefreshFailure() {
        var error = new IllegalStateException("unreadable");
        var layout = new OrbitalMaterialLayout(CompletableFuture.failedFuture(error));
        var sections = layout.sectionsAsync(ORIGIN, OrbitalOrientation.NORTH);
        assertSame(error, assertThrows(ExecutionException.class, () -> sections.get(10, TimeUnit.SECONDS)).getCause());
        assertFalse(layout.containsReady(ORIGIN, ORIGIN, Device.CONTROLLER, OrbitalOrientation.NORTH));
    }

    @Test
    void materialAndDirtySectionsMatchEachArchiveAndFacingIncludingSealedCrystalWindows() throws Exception {
        var devices = new HashMap<String, Device>();
        for (var device : Device.values()) if (device.hasAnimatedMaterial()) devices.put("gt_shanhai:chaos_" + device.id(), device);
        var open = OrbitalMaterialLayout.forSite(true, false);
        open.sectionsAsync(ORIGIN, OrbitalOrientation.NORTH).get(15, TimeUnit.SECONDS);
        for (var type : OrbitalLayout.values()) {
            var structure = ChaosStructure.load(type.preset);
            var layout = OrbitalMaterialLayout.forSite(type.rift(), type == OrbitalLayout.SEALED);
            assertSame(layout, OrbitalMaterialLayout.forSite(type.rift(), type == OrbitalLayout.SEALED));
            for (var facing : OrbitalOrientation.values()) {
                var sections = layout.sectionsAsync(ORIGIN, facing).get(15, TimeUnit.SECONDS);
                var expected = new HashSet<Long>();
                int added = 0;
                for (var section : structure.sections) {
                    if (section.stage() == ChaosStructure.CLEARANCE) continue;
                    for (int entry : section.entries()) {
                        var device = devices.get(structure.palette[ChaosStructure.Section.material(entry) - 1]);
                        if (device == null) continue;
                        var pos = ChaosStructure.position(ORIGIN, section, entry, facing);
                        assertTrue(layout.containsReady(ORIGIN, pos, device, facing));
                        expected.add(SectionPos.asLong(pos));
                        if (type == OrbitalLayout.SEALED && !open.containsReady(ORIGIN, pos, device, facing)) {
                            assertEquals(Device.PHASE_CRYSTAL, device);
                            added++;
                        }
                    }
                }
                if (type == OrbitalLayout.SEALED) assertEquals(23, added);
                assertEquals(expected.size(), sections.length);
                for (long section : sections) assertTrue(expected.remove(section));
                assertTrue(expected.isEmpty());
            }
        }
    }
}
