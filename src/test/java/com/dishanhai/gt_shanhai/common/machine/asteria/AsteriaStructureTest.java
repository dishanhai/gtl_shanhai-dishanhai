package com.dishanhai.gt_shanhai.common.machine.asteria;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

import java.util.BitSet;
import java.util.HashMap;

import static org.junit.jupiter.api.Assertions.*;

class AsteriaStructureTest {
    @Test void northPreviewDefaultsToPlatingAndTheMatcherRetainsOnlyExposedLegacyTrim() {
        var seen = new BitSet();
        var panel = new HashMap<BlockPos, Integer>();
        var anchor = new BlockPos(128, 140, 8);
        var layout = AsteriaLayout.at(anchor, Direction.NORTH);
        var cursor = new BlockPos.MutableBlockPos();
        AsteriaStructure.visit((x,y,z,id,original) -> {
            assertTrue(x >= 0 && x < 257 && y >= 0 && y < 303 && z >= 0 && z < 301);
            int index = (x * 303 + y) * 301 + z;
            assertFalse(seen.get(index));
            seen.set(index);
            cursor.set(x,y,z);
            int expected = layout.material(cursor);
            if (expected >= 0) {
                assertEquals(expected, id);
                assertEquals(-1, original);
            } else if (cursor.equals(anchor)) {
                assertEquals(AsteriaStructure.CONTROLLER, id);
                assertEquals(-1, original);
            } else {
                assertEquals(19, id);
                assertTrue(original >= 0);
                panel.put(cursor.immutable(), original);
            }
        });
        assertEquals(333934, seen.cardinality());
        assertEquals(26, panel.size());
        assertFalse(panel.containsKey(anchor));
        for (var side : new Direction[]{Direction.EAST, Direction.WEST, Direction.DOWN, Direction.UP}) {
            assertEquals(19, panel.get(anchor.relative(side)));
        }
        assertEquals(18, panel.values().stream().filter(id -> id == 19).count());
        assertEquals(6, panel.values().stream().filter(id -> id == 26).count());
        assertEquals(2, panel.values().stream().filter(id -> id == 22).count());
        for (var side : new Direction[]{Direction.EAST, Direction.WEST}) {
            assertEquals(26, panel.get(anchor.relative(side, 4).above().north()));
            assertEquals(19, panel.get(anchor.relative(side, 4).below()));
            assertEquals(22, panel.get(anchor.relative(side, 3).north()));
            assertFalse(panel.containsKey(anchor.relative(side, 3)));
            assertEquals(26, layout.material(anchor.relative(side, 3)));
        }
    }
}
