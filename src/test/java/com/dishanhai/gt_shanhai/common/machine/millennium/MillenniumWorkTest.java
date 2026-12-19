package com.dishanhai.gt_shanhai.common.machine.millennium;

import com.dishanhai.gt_shanhai.network.MillenniumSyncPacket;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MillenniumWorkTest {
    @Test void theCoreFinishesConstructionBeforeAllSixAdditionalStudies() {
        int[] expected = {1, 2, 2, 2, 3, 3, 3, 4, 4, 4, 5, 5, 5, 6, 6, 6, 6, 6, 6, 6};
        assertEquals(expected.length, MillenniumTech.nodes().size() + 1);
        for (int i = 0; i < expected.length; i++) {
            assertEquals(expected[i], MillenniumWork.gradeFor(i));
            assertEquals(expected[Math.min(i + 1, 19)], MillenniumWork.next(expected[i], i));
            if (i >= 13) assertEquals(30, MillenniumWork.duration(6, i));
        }
        assertEquals(100, MillenniumWork.duration(5, 12));
        assertEquals(5, MillenniumWork.next(5, 0));
        assertThrows(IllegalArgumentException.class, () -> MillenniumWork.gradeFor(-1));
        assertThrows(IllegalArgumentException.class, () -> MillenniumWork.gradeFor(20));
    }

    @Test void sixthGradeResearchKeepsTheCompletedShellAndTuningInWorldPackets() {
        var buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            for (String node : List.of("g5", "g6", "c5", "c6", "s5", "s6")) {
                var tech = MillenniumTech.before(node).tune("g").revised();
                var work = MillenniumWork.begin(6, tech, node);
                assertTrue(work.busy());
                assertEquals(30, work.duration());
                for (String state : List.of("running", "paused", "offline", "blocked")) {
                    var order = work.at(29, state, "", 0);
                    new MillenniumSyncPacket(new ResourceLocation("minecraft:overworld"), BlockPos.ZERO,
                            Direction.NORTH, 42, order).encode(buffer);
                    var projection = new MillenniumSyncPacket(buffer).work();
                    assertEquals(order, projection);
                    assertFalse(buffer.isReadable());
                    buffer.clear();
                    assertEquals("g", projection.profile());
                    assertTrue(projection.hasInclinedBelts());
                    assertFalse(projection.building());
                    assertEquals(0f, projection.forming());
                    assertEquals(1f, projection.constructionFront());
                }
            }
        } finally { buffer.release(); }
    }

    @Test void sixthGradeOrdersRejectConstructionAndMismatchedNodes() {
        assertThrows(IllegalArgumentException.class, () ->
                new MillenniumWork(6, 7, "g5", 0, 60, "running", 14, "", 0, "off"));
        assertThrows(IllegalArgumentException.class, () ->
                new MillenniumWork(6, 6, "g5", 0, 30, "material", 14, "rim", 1, "off"));
        assertThrows(IllegalArgumentException.class, () ->
                new MillenniumWork(5, 6, "g5", 0, 100, "running", 14, "", 0, "off"));
        assertThrows(IllegalArgumentException.class, () ->
                new MillenniumWork(6, 6, "x", 0, 30, "running", 14, "", 0, "off"));
        assertThrows(IllegalArgumentException.class, () ->
                new MillenniumWork(6, 6, "s6", 0, 100, "running", 14, "", 0, "off"));
    }
}
