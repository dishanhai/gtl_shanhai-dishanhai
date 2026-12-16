package com.dishanhai.gt_shanhai.common.machine.millennium;

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumAssembly.Refusal;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumStructure.Cell;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.fail;

class MillenniumAssemblyTest {
    @Test void onlyInstalledButInaccessibleInputsBlockConstruction() {
        assertEquals(Refusal.MATERIAL, Refusal.shortage(false, false));
        assertEquals(Refusal.BLOCKED, Refusal.shortage(true, false));
        assertEquals(Refusal.MATERIAL, Refusal.shortage(true, true));
    }

    @Test void shortageCountsOnlyVisibleUnfinishedCellsOfTheCurrentMaterial() {
        var plan = List.of(new Cell(-1, 0, 0, 'B'), new Cell(0, 0, 0, 'B'), new Cell(1, 0, 0, 'C'),
                new Cell(2, 1, 0, 'B'), new Cell(18, 0, 0, 'B'), new Cell(34, 0, 0, 'B'));
        var host = new BlockPos(8, 64, 8);
        for (var front : Direction.Plane.HORIZONTAL) {
            var installed = plan.get(3).world(host, front);
            var unloaded = plan.get(4).world(host, front);
            var reads = new ArrayList<BlockPos>();
            assertEquals(2, MillenniumAssembly.remaining(plan, 1, host, front,
                    at -> !at.equals(unloaded), at -> {
                        reads.add(at);
                        return at.equals(installed);
                    }));
            assertEquals(List.of(host, installed, plan.get(5).world(host, front)), reads);
            assertEquals(3, MillenniumAssembly.remaining(plan, 1, host, front, at -> true, installed::equals));
            assertEquals(0, MillenniumAssembly.remaining(plan, 1, host, front,
                    at -> false, at -> fail("Read an unloaded block at " + at)));
        }
    }
}
