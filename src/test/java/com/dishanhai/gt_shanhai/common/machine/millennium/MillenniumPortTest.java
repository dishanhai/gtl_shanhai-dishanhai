package com.dishanhai.gt_shanhai.common.machine.millennium;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MillenniumPortTest {
    private static final BlockPos HOST = new BlockPos(-16, 150, 31);

    @Test
    void installedPartDefinesTheSkinInEverySocketAndOrientation() {
        for (var front : Direction.Plane.HORIZONTAL) {
            int sockets = 0;
            for (int y = -1; y <= 1; y++) {
                for (int right = -1; right <= 1; right++) {
                    if (y == 0 && right == 0) continue;
                    var pos = HOST.above(y).relative(front.getClockWise(), right);
                    char socket = MillenniumStructure.symbolAt(HOST, front, pos);
                    assertTrue(MillenniumStructure.port(socket));
                    sockets++;
                    for (char role : "KLMNOPQR".toCharArray()) {
                        assertEquals(role, MillenniumControlPanel.skinRole(socket, role));
                    }
                }
            }
            assertEquals(8, sockets);
        }
    }

    @Test
    void controllerDockShellAndClearanceCannotActAsSockets() {
        for (char cell : "~JBCDEFGHIR. ".toCharArray()) {
            assertFalse(MillenniumStructure.port(cell));
            assertEquals(' ', MillenniumControlPanel.skinRole(cell, 'K'));
            assertEquals(' ', MillenniumControlPanel.skinRole(cell, 'P'));
        }
    }
}
