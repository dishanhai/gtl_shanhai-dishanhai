package com.dishanhai.gt_shanhai.client.gui.asteria

import com.dishanhai.gt_shanhai.common.machine.asteria.AsteriaTelemetry.Job
import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea
import net.minecraft.resources.ResourceLocation
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.lwjgl.glfw.GLFW.*

class ConsoleListTest {
    private val area = WorkbenchArea(20, 90, 300, 222)

    @Test fun scrollResumesFromLastPaintedRowAndNeverSlidesDuringThumbDrag() {
        val list = ConsoleList()
        list.layout(area,18,37)
        assertEquals(0,list.offset(37,0,false))
        list.wheel(-1.0)
        assertEquals(37,list.offset(37,10,false))
        assertEquals(0,list.returnPosition(0))
        assertEquals(1,list.returnPosition(1))
        assertEquals(2,list.returnPosition(7))
        val partial = list.offset(37,70,false)
        assertTrue(partial in 1..36)
        list.wheel(1.0)
        assertEquals(partial-37,list.offset(37,70,false))
        assertEquals(0,list.offset(37,220,false))
        list.wheel(-1.0)
        assertEquals(0,list.offset(37,230,true))
        assertEquals(0,list.offset(37,240,false))
        list.layout(area,18,37)
        assertTrue(list.grab(315.0,125.0))
        list.drag(270.0)
        assertEquals(0,list.offset(37,260,false))
        list.cancel()
        assertEquals(1,list.first)
        assertEquals(0,list.offset(37,270,false))
    }

    @Test fun touchpadAccumulatesUntilAWholeRowAndStopsAtBothEdges() {
        val list = ConsoleList()
        list.layout(area, 18, 37)
        list.wheel(4.0)
        repeat(3) { list.wheel(-.25) }
        assertEquals(0, list.first)
        list.wheel(-.25)
        assertEquals(1, list.first)
        list.wheel(Double.NaN)
        list.wheel(-99.0)
        assertEquals(12, list.first)
        list.wheel(1.0)
        assertEquals(11, list.first)
    }

    @Test fun pageKeysFollowVisibleRowsAndClampAfterResizeOrFiltering() {
        val list = ConsoleList()
        list.layout(area, 32, 37)
        assertTrue(list.key(GLFW_KEY_PAGE_DOWN))
        assertEquals(6, list.first)
        list.layout(area.copy(height = 111), 32, 37)
        list.key(GLFW_KEY_PAGE_UP)
        assertEquals(3, list.first)
        list.key(GLFW_KEY_END)
        assertEquals(29, list.first)
        list.key(GLFW_KEY_UP)
        assertEquals(28, list.first)
        list.layout(area, 2, 37)
        assertEquals(0, list.first)
        assertFalse(list.grab(315.0, 121.0))
        assertFalse(list.key(GLFW_KEY_ENTER))
    }

    @Test fun trackDragKeepsTheOriginalGrabAndEscapeRollsBackAfterRedraw() {
        val list = ConsoleList()
        list.reset(3)
        list.layout(area, 18, 37)
        assertFalse(list.grab(310.0, 150.0))
        assertTrue(list.grab(315.0, 150.0))
        assertEquals(3, list.first)
        list.drag(800.0)
        assertEquals(12, list.first)
        list.layout(area, 18, 37)
        list.cancel()
        assertEquals(3, list.first)
        assertFalse(list.track.dragging)
        assertTrue(list.grab(315.0, 290.0))
        list.drag(-8.0, release = true)
        list.cancel()
        assertEquals(0, list.first)
        assertFalse(list.track.dragging)
    }

    @Test fun liveCatalogResizeRollsBackTheDragBeforeClampingTheOldPosition() {
        val list = ConsoleList()
        for ((rows, restored) in listOf(22 to 3, 8 to 2, 1 to 0)) {
            list.reset(3)
            list.layout(area, 18, 37)
            assertTrue(list.grab(315.0, 150.0))
            list.drag(0.0)
            assertEquals(0, list.first)
            list.layout(area, rows, 37)
            assertFalse(list.track.dragging)
            list.drag(800.0, release = true)
            assertEquals(restored, list.first)
        }
    }

    @Test fun browsingDoesNotChangeLiveSamplesAndANewCatalogRetiresOldCosts() {
        fun job(i: Int, power: Long) = Job(ResourceLocation("test", "sample_$i"), i % 2, -1, 120,
            power, emptyList(), emptyList())
        val samples = List(32) { job(it, 500) }
        val catalog = MiningCatalog()
        assertSame(samples, catalog.rows(samples))
        catalog.filter = 1
        val visible = catalog.rows(samples)
        assertEquals(16, visible.size)
        assertTrue(visible.all { it.mode() == 1 })
        assertSame(visible, catalog.rows(samples))
        assertTrue(catalog.rows(samples, 0).all { it.mode() == 0 })
        assertEquals(1, catalog.filter)
        val before = catalog.label(visible[0])
        assertSame(before, catalog.label(visible[0]))
        val replacement = catalog.rows(listOf(job(1, 9223372036854775807)))
        assertEquals(1, replacement.size)
        val after = catalog.label(replacement.single())
        assertNotSame(before, after)
        assertEquals("9,223,372,036,854,775,807 EU/t", after.power.string)
    }
}
