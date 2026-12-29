package com.dishanhai.gt_shanhai.common.machine.starfall;

import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;

import static org.junit.jupiter.api.Assertions.*;

class StarfallSupplyLayoutTest {
    private record Pos(int x, int y, int z) {}

    @Test
    void consoleIncludesBothTankOptionsAndAllFiveInterfacesAreExposed() {
        var cells = new HashMap<Pos, Character>();
        StarfallSupplyLayout.visit((x, y, z, role) -> assertNull(cells.put(new Pos(x, y, z), role)));
        assertEquals(27, cells.size());
        assertEquals(21, Collections.frequency(cells.values(), 'C'));
        assertEquals('~', cells.get(new Pos(0, 0, 0)));
        assertEquals('I', cells.get(new Pos(-1, 0, 0)));
        assertEquals('E', cells.get(new Pos(1, 0, 0)));
        assertEquals('F', cells.get(new Pos(-1, 0, 1)));
        assertEquals('f', cells.get(new Pos(1, 0, 1)));
        assertEquals('M', cells.get(new Pos(0, 1, 1)));
        assertEquals('C', cells.get(new Pos(0, 0, 1)));
    }

    @Test
    void consoleAndCablesClearEveryActualSpearBlockAndRequiredAirCell() {
        int z = -StarfallSupplyLayout.DISTANCE;
        assertEquals(-6, z);
        var occupied = new HashSet<Pos>();
        StarfallSupplyLayout.visit((x, y, depth, role) -> occupied.add(new Pos(x, y, z + depth)));
        occupied.add(new Pos(-1, 0, z - 1));
        occupied.add(new Pos(1, 0, z - 1));
        occupied.add(new Pos(-2, 0, z + 1));
        occupied.add(new Pos(2, 0, z + 1));
        occupied.add(new Pos(0, 2, z + 1));
        assertEquals(32, occupied.size());
        StarfallSpearLayout.Visitor noOverlap = (x, y, depth, role) -> {
            var pos = new Pos(x, y, depth);
            assertFalse(occupied.contains(pos), pos::toString);
        };
        StarfallSpearLayout.forEach(noOverlap);
        StarfallSpearLayout.forEachClear(noOverlap);
    }
}
