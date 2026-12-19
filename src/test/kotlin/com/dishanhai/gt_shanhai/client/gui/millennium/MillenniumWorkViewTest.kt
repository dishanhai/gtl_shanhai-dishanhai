package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.client.gui.millennium.MillenniumOpsPage.*
import com.dishanhai.gt_shanhai.client.gui.millennium.MillenniumWorkView.*
import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class MillenniumWorkViewTest {
    @Test
    fun wideReadingsBorrowUnusedSourceWidthBeforeWrapping() {
        val columns = requireNotNull(BudgetColumns.fit(378, 59, 154, 66))
        assertTrue(columns.reading >= 160)
        assertEquals(378, columns.name + columns.reading + columns.source)
        for (width in 120..680) {
            val sample = BudgetColumns.fit(width, 72, 161, 94)
            if (width < 348) assertNull(sample) else {
                val fit = requireNotNull(sample)
                assertTrue(fit.name >= 81 && fit.reading >= 167 && fit.source >= 100)
                assertEquals(width, fit.name + fit.reading + fit.source)
            }
        }
    }

    @Test
    fun eachExistingSubpageHasOneDistinctPresentationWithoutCreatingRoutes() {
        val expected = mapOf(
            JOB to listOf(BATCH_TIMELINE, INPUT_MATRIX, OUTPUT_LEDGER, RECIPE_DIRECTORY),
            RESOURCES to listOf(COMPUTE_BUDGET, POWER_REGISTER, SOURCE_LINKS),
            IO to listOf(CANDIDATE_HATCHES, ITEM_TRAY, FLUID_RACK, STOCK_CHECK),
            STRUCTURE to listOf(STRUCTURE_ANCHOR, SHELL_TREE, LIVE_FACE, LOCATION_CHECK, DESIGN_FACE),
            DIAGNOSTICS to listOf(EVIDENCE_STACK, DIAGNOSIS_CHECK),
            CONTROL to listOf(MACHINE_COMMANDS, TERMINAL_PREFERENCES),
        )
        val routed = expected.flatMap { (page, views) ->
            assertNull(millenniumWorkView(page, -1))
            assertNull(millenniumWorkView(page, views.size))
            views.mapIndexed { index, view ->
                assertEquals(view, millenniumWorkView(page, index))
                requireNotNull(millenniumWorkView(page, index))
            }
        }
        assertEquals(20, routed.size)
        assertEquals(MillenniumWorkView.entries.toSet(), routed.toSet())
        assertNull(millenniumWorkView(OVERVIEW, 0))
        assertNull(millenniumWorkView(OBSERVATION, 0))
    }

    @Test
    fun optionalFiguresNeverUseTheOnlyReadingRowAndCellsDoNotOverlap() {
        for (view in MillenniumWorkView.entries)
            for (width in listOf(137, 179, 235, 319, 320, 420, 520))
                for (height in listOf(36, 72, 109, 144, 200, 312))
                    for (dense in listOf(false, true)) {
                        val feature = view.featureHeight(height, view.compact)
                        assertTrue(feature == 0 || height - feature >= view.compact + 4)
                        val h = height - feature
                        val row = view.rowHeight(h, width < 300, dense)
                        val col = view.columns(width, 83, true)
                        val shown = h / row
                        val body = WorkbenchArea(7, 53, width, shown * row)
                        val cells = (0 until shown * col).map { view.rowBox(body, it, col, row) }
                        assertTrue(cells.all { it.width > 0 && it.height > 0 && body.contains(it) })
                        assertTrue(cells.withIndex().all { (i, a) -> cells.drop(i + 1).none(a::overlaps) })
                    }
    }

    @Test
    fun spatialPagesPreserveTheActualFrontFaceAndFlattenOnlyTheCandidateList() {
        for (view in listOf(LIVE_FACE, DESIGN_FACE)) for (height in listOf(33, 65, 109, 220)) {
            val row = view.rowHeight(height, true, dense = true)
            assertTrue(row * 3 <= height)
            val body = WorkbenchArea(11, 51, 188, row * 3)
            val cells = (0..8).map { view.rowBox(body, it, view.columns(188, 130, false), row) }
            assertEquals(cells[1].x, cells[4].x)
            assertEquals(cells[3].y, cells[4].y)
            assertEquals(row, cells[7].y - cells[4].y)
        }
        assertEquals(1, CANDIDATE_HATCHES.columns(319, 0, true))
        assertEquals(2, CANDIDATE_HATCHES.columns(320, 0, true))
        assertEquals(1, CANDIDATE_HATCHES.columns(520, 180, false))
        assertEquals(3, ITEM_TRAY.columns(235, 52, false))
        assertEquals(1, ITEM_TRAY.columns(137, 180, false))
    }
}
