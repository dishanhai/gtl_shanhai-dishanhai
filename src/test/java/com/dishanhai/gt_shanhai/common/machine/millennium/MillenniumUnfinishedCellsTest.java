package com.dishanhai.gt_shanhai.common.machine.millennium;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MillenniumUnfinishedCellsTest {
    private static final BlockPos HOST = new BlockPos(-173, 141, -69);

    @Test void onlyUncertifiedTemplateCellsAreOfferedInEveryOrientation() {
        int[] counts = {87_260, 36_769, 11_822, 0, 0, 0};
        for (var front : Direction.Plane.HORIZONTAL) {
            for (int grade = 1; grade <= 6; grade++) {
                check(front, MillenniumWork.idle(grade, "off"), counts[grade - 1]);
            }
        }
    }

    @Test void shortageInTheSecondShellStillAllowsPrebuiltInnerLayers() {
        var work = new MillenniumWork(1, 2, "g1", 31, 60, "material", 1,
                "block.gt_shanhai.millennium_reflector", 10_829, "off");
        check(Direction.NORTH, work, 87_260);
    }

    private static void check(Direction front, MillenniumWork work, int count) {
        var site = new MillenniumWorld.Installation(HOST, front, 17, work);
        var center = BlockPos.containing(site.center());
        var seen = new LongOpenHashSet(count);
        site.forEachUnfinishedCell((pos, symbol) -> {
            assertTrue(seen.add(pos.asLong()));
            assertTrue(MillenniumStructure.moving((char) symbol));
            assertEquals((int) MillenniumStructure.symbolAt(HOST, front, pos), symbol);
            assertEquals(' ', MillenniumStructure.symbolAt(HOST, front, pos, work.grade()));
            assertByteOffset(pos.getX() - center.getX());
            assertByteOffset(pos.getY() - center.getY());
            assertByteOffset(pos.getZ() - center.getZ());
        });
        assertEquals(count, seen.size(), front + " grade " + work.grade());
    }

    private static void assertByteOffset(int offset) {
        assertEquals(offset, (int) (byte) offset);
    }
}
