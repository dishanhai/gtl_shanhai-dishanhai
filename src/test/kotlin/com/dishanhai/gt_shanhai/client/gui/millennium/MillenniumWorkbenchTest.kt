package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTech
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTelemetry.Research
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumWork
import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class MillenniumWorkbenchTest {
    @Test fun aPartialCoverHidesExactlyTheCameraGroupsItTouches() {
        for ((w, h) in listOf(427 to 240, 640 to 360, 1280 to 720)) {
            val a = MillenniumLayout(w, h)
            for (preview in listOf(false, true)) {
                val area = if (preview) MillenniumStageLayout(a).model else a.overviewModel
                val strip = MillenniumCameraStrip(area, !a.sideBySide, 5, preview)
                val edge = WorkbenchArea(strip.zoom.right, area.y, 1, 1)
                assertTrue(strip.zoomVisible(edge))
                assertFalse(strip.zoomVisible(edge.moved(-1, 0)))
                assertTrue(strip.toolsVisible(edge.moved(-1, 0)))
                assertFalse(strip.toolsVisible(strip.tools.copy(width = 1)))
                assertTrue(strip.zoomVisible(strip.tools.copy(width = 1)))
                assertFalse(strip.toolsVisible(area))
                assertFalse(strip.zoomVisible(area))
                assertTrue(strip.zoomVisible(null) && strip.toolsVisible(null))
            }
        }
    }

    @Test fun toolsInBothSizesShareThePaintedBoundsWithoutCoveringTheModelOrTheDock() {
        for ((w, h) in listOf(320 to 240, 480 to 270, 540 to 303, 640 to 360, 640 to 400, 720 to 450,
            800 to 480, 960 to 540, 1280 to 720, 1920 to 1080)) {
            for (small in listOf(false, true)) for (folded in listOf(false, true)) {
                val a = MillenniumLayout(w, h, null, small, folded)
                val label = "$w x $h, reduced=$small, icons=$folded"
                fun disjoint(area: WorkbenchArea, targets: List<WorkbenchArea>) {
                    for ((i, t) in targets.withIndex()) {
                        assertTrue(t.width > 0 && t.height > 0 && area.contains(t), "$label: $area / $t")
                        assertFalse(targets.drop(i + 1).any(t::overlaps), "$label: $t")
                    }
                }
                val stage = MillenniumStageLayout(a)
                disjoint(WorkbenchArea(0, 0, w, h), listOf(a.bar, a.navigation, a.workspace, a.taskBar))
                disjoint(a.navigation, listOf(a.railToggle) + a.tabs + (0..2).map { a.quick(a.navigation, it) })
                assertEquals(a.navigation.bottom - if (a.twoColumn) 2 else 3, a.quick(a.navigation, 2).bottom)
                disjoint(a.workspace, listOf(stage.header, stage.details, stage.strip, stage.model))
                disjoint(stage.strip, stage.stages)
                disjoint(a.taskBar, a.commands)
                if (a.hasUtilities) disjoint(WorkbenchArea(0, 0, w, h), listOf(a.taskBar) + a.utilities)
                assertEquals(6, stage.stages.size)
                assertEquals(4, a.commands.size)
                assertEquals(a.taskBar.right - 3, a.commands.last().right)
                assertTrue(stage.stages.all { it.width >= 12 })
            }
        }
    }

    @Test fun draggingCanBeCancelledAndIsolationDropsWhenTheInstallationChanges() {
        val camera = MillenniumBenchCamera()
        val initial = camera.pose(0, true, 3)
        camera.begin(10.0, 10.0)
        camera.drag(90.0, 100.0)
        assertNotEquals(initial, camera.pose(5, true, 3))
        camera.finish(true)
        assertEquals(initial, camera.pose(50, true, 3))
        camera.focus(3)
        assertTrue(camera.pose(100, true, 3).zoom > initial.zoom)
        assertEquals(initial.zoom, camera.pose(200, true, 1).zoom)
        assertEquals(0, camera.isolate)
        camera.spinning = true
        assertEquals(initial, camera.pose(100_000_000, true, 1))
        assertNotEquals(initial, camera.pose(200_000_000, false, 1))
    }

    @Test fun stagePreviewsLeaveTheLegacyInstallationAndTheLiveOrderUntouched() {
        assertEquals(listOf(0, 1, 4, 7, 10, 13), (1..6).map(::studyThreshold))
        val tech = MillenniumTech.empty()
        val old = Research(tech, tech, "read", 0, "", MillenniumWork.idle(5, "off"))
        val next = Research(tech, tech, "write", 0, "", MillenniumWork.idle(1, "off"))
        val preview = MillenniumStageView()
        preview.open(old, null)
        assertEquals(6, preview.grade)
        assertEquals(5, old.work().grade())
        assertEquals(0, old.current().mask())
        preview.open(next, "g1")
        assertEquals(2, preview.grade)
        assertFalse(next.work().busy())
        assertFalse(next.work().shielded())
        assertEquals(1, next.work().grade())
    }
}
