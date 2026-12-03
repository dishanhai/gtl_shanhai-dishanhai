package com.dishanhai.gt_shanhai.common.machine.starlifter

import net.minecraft.core.BlockPos
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class StellarTrainingViewportTest {
    @Test
    fun coversEveryEditableAtlasPositionOnceAcrossTheFourRingsAndFixedFixtures() {
        val structure = StellarTrainingStructure(1)
        val viewport = StellarTrainingViewport()
        val actual = linkedSetOf<Long>()
        var total = 0
        for (ring in 0..StellarTrainingViewport.FIXTURES) {
            viewport.showRing(structure, ring)
            val first = viewport.region
            assertTrue(viewport.regionCount > 1)
            repeat(viewport.regionCount) {
                viewport.selectAll(structure)
                assertTrue(viewport.selection.size <= 8 * 8 * 8)
                total += viewport.selection.size
                actual.addAll(viewport.selection.map(BlockPos::asLong))
                viewport.moveRegion(1)
            }
            assertEquals(first, viewport.region)
        }

        val expected = StarLifterMaterialLayout.positions().keys.toLongArray().filter { address ->
            val point = BlockPos.of(address)
            structure.target(point)?.symbol?.let { it != '~' } == true
        }.toSet()
        assertTrue(expected.isNotEmpty())
        assertEquals(expected.size, total)
        assertEquals(expected, actual)
    }

    @Test
    fun restoresSelectedRegionAndItsRealBlockSelection() {
        val structure = StellarTrainingStructure(1)
        val original = StellarTrainingViewport().apply {
            showRing(structure, 3)
            moveRegion(11)
            selectAll(structure)
        }
        val restore = StellarTrainingViewport().apply { restore(structure, original.save()) }
        assertEquals(original.ring, restore.ring)
        assertEquals(original.region, restore.region)
        assertEquals(original.center, restore.center)
        assertEquals(original.selection, restore.selection)
    }
}

