package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class MillenniumUpgradeLayoutTest {
    @Test fun materialListAndStageRailNeverCoverControlsEvenWithNotice() {
        for (width in listOf(310, 396, 420, 468, 548, 584, 585, 936))
            for (height in listOf(192, 202, 258, 332, 334, 510))
                for (rows in listOf(0, 5, 6)) {
                    val frame = WorkbenchArea(5, 35, width, height)
                    val a = MillenniumUpgradeLayout(frame, rows)
                    assertTrue(frame.contains(a.dialog))
                    val fixed = listOf(a.head, a.task, a.view, a.footer)
                    val titles = listOf(a.heading, a.stellar, a.shield)
                    assertTrue(titles.all { a.head.contains(it) && it.width >= 88 })
                    assertTrue(titles.zipWithNext().all { (x, y) -> x.right < y.x })
                    assertTrue(fixed.all { a.dialog.contains(it) && it.width > 0 && it.height > 0 })
                    assertTrue(fixed.zipWithNext().all { (x, y) -> x.bottom <= y.y })
                    val bottom = maxOf(0, a.contentHeight - a.view.height)
                    for (offset in listOf(0, bottom)) {
                        val rail = a.rail(offset)
                        val list = a.list(offset)
                        assertFalse(rail.overlaps(list))
                        assertTrue(minOf(rail.x, list.x) >= a.view.x && maxOf(rail.right, list.right) <= a.view.right)
                        assertTrue(list.width >= 222)
                    }
                    assertTrue(maxOf(a.rail(bottom).bottom, a.list(bottom).bottom) <= a.view.bottom)
                    if (width == 936 && height == 510) assertEquals(0, bottom)
                }
    }
}
