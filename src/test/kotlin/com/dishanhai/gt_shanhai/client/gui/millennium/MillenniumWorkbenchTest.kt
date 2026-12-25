package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumBuildOrders
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumOrderFrame
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTech
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTelemetry.Research
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTelemetry.Snapshot
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumWork
import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea
import net.minecraft.network.chat.Component
import java.util.UUID
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class MillenniumWorkbenchTest {
    @Test fun liveSupplyPlanReopensOnItsOwnStageAndSubmissionNeverRearmsOnTimeout() {
        val tech = MillenniumTech.empty()
        val sample = Research(tech, tech, "write", 0, "", MillenniumWork.idle(1, "off"))
        val preview = MillenniumStageView()
        val planning = MillenniumOrderFrame(4, "planning", 0, 0, emptyList())
        val offer = MillenniumOrderFrame(4, "offer", UUID(1, 1), 2, 2, emptyList(), emptyList(), emptyList())
        val submitted = MillenniumOrderFrame(4, "submitted", 2, 2, emptyList())
        for (reply in listOf(planning, offer)) {
            preview.open(sample, "g1", reply)
            assertEquals(4, preview.grade)
        }
        val send = MillenniumBuildRequest(MillenniumBuildOrders.SUBMIT, 4, offer, 7, 100L)
        assertFalse(send.timedOut(25_100L))
        assertTrue(send.timedOut(25_101L))
        assertTrue(send.waiting(offer, 7))
        assertTrue(send.waiting(null, 7))
        assertFalse(send.waiting(submitted, 7))
        assertFalse(send.waiting(null, 8))
        val cancel = MillenniumBuildRequest(MillenniumBuildOrders.CANCEL, 4, planning, 7, 100L)
        assertTrue(cancel.waiting(offer, 7))
        assertFalse(cancel.waiting(MillenniumOrderFrame(4, "cancelled", 0, 0, emptyList()), 7))
        preview.open(sample, "g1", submitted)
        assertEquals(2, preview.grade)
    }

    @Test fun partialAndUnverifiedSupplyReceiptsKeepTheirWarning() {
        val warning = listOf(Component.literal("unloaded"))
        for (accepted in 0..2) {
            assertEquals(accepted == 2, MillenniumOrderFrame(2, "submitted", accepted, 2, emptyList()).completeSupply())
        }
        assertFalse(MillenniumOrderFrame(2, "submitted", 0, 0, emptyList()).completeSupply())
        assertFalse(MillenniumOrderFrame(2, "submitted", 2, 2, warning).completeSupply())
        assertFalse(MillenniumOrderFrame(2, "covered", 0, 0, warning).completeSupply())
        assertTrue(MillenniumOrderFrame(2, "covered", 0, 0, emptyList()).completeSupply())
    }

    @Test fun guiScaleFourHasRoomForSixStarThumbnailsAndLiveStatus() {
        val stages = MillenniumStageLayout(MillenniumLayout(480, 270)).stages
        assertEquals(6, stages.size)
        assertTrue(stages.all { it.width >= 32 && it.height >= 35 })
    }

    @Test fun materialPauseWaitsForItsOwnReceiptEvenAfterTimeout() {
        val tech = MillenniumTech.empty()
        val work = MillenniumWork(1, 2, "g1", 31, 60, "material", 8, "lining", 10829, "off")
        val record = Research(tech, tech, "write", 0, "", work)
        val pause = MillenniumProposal("pause", work.node(), tech.revision(), work.id())
        val plan = MillenniumTechPlan()
        plan.review(pause, record)
        plan.confirm(10, 100) { 0 }
        assertEquals("unsent", plan.result)
        plan.review(pause, record)
        plan.confirm(10, 200) { 3 }
        val paused = MillenniumWork(1, 2, "g1", 31, 60, "paused", 8, "", 0, "off")
        fun reply(number: Int) = Snapshot(11, true, true, "idle", 0, true, null, emptyList(), -1, -1,
            0, null, null, false, emptyList(), false, true,
            Research(tech, tech, "write", number, "paused", paused))
        plan.update(reply(2), 300)
        assertTrue(plan.pending)
        plan.update(null, 5_201)
        assertEquals("timeout", plan.result)
        assertTrue(plan.pending)
        plan.update(reply(3), 5_300)
        assertFalse(plan.pending)
        assertEquals("paused", plan.result)
    }

    @Test fun creativePlacementSuppressesTheFrozenOrderAcrossAllSixPreviews() {
        val held = MillenniumWork(1, 2, "g1", 31, 60, "material", 8, "lining", 10829, "off")
        val placing = MillenniumOrderFrame(6, "building", 314, 1000, emptyList())
        for (selected in 1..6) {
            val normal = MillenniumStageStatus(selected, held, null)
            assertEquals(if (selected == 2) "lining" else null, normal.shortage)
            val requested = MillenniumStageStatus(selected, held, null, pendingCreative = 6)
            assertTrue(requested.busy)
            assertNull(requested.percent)
            assertNull(requested.order)
            val building = MillenniumStageStatus(selected, held, placing)
            assertTrue(building.busy)
            assertEquals(6, building.destination)
            assertEquals(31, building.percent)
            assertNull(building.order)
            assertNull(building.shortage)
        }
        assertEquals(31, held.ticks())
        assertEquals(10829, held.remaining())
    }

    @Test fun finalChecksAndCertificationAreDistinctAndFailureRestoresTheOrder() {
        val held = MillenniumWork(1, 2, "g1", 31, 60, "material", 8, "lining", 10829, "off")
        fun status(state: String, count: Int, total: Int) =
            MillenniumStageStatus(2, held, MillenniumOrderFrame(2, state, count, total, emptyList()))
        assertNull(status("building", 0, 0).percent)
        assertEquals(0, status("building", 0, 40000).percent)
        assertEquals(99, status("building", 40000, 40000).percent)
        assertTrue(status("built", 8000, 0).syncing)
        assertNull(status("built", 8000, 0).shortage)
        val updated = MillenniumStageStatus(2, MillenniumWork.idle(2, "off"),
            MillenniumOrderFrame(2, "built", 8000, 0, emptyList()))
        assertFalse(updated.busy)
        for (state in listOf("blocked", "unloaded", "target_changed")) {
            assertFalse(status(state, 8000, 0).busy)
            assertEquals("lining", status(state, 8000, 0).shortage)
        }
    }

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

    @Test fun cameraGestureStacksOnlyWhenItsSingleRowCrossesTheCompactLens() {
        val compact = MillenniumLayout(480, 270)
        val wide = MillenniumLayout(960, 540)
        assertTrue(compact.stackObservationGesture(textWidth = 178, lineHeight = 9))
        assertFalse(wide.stackObservationGesture(textWidth = 178, lineHeight = 9))
        assertFalse(compact.stackObservationGesture(textWidth = 100, lineHeight = 9))
        assertFalse(compact.stackObservationGesture(textWidth = 178, lineHeight = 32))
    }

    @Test fun cameraReleaseUsesTheFinalPointerOnlyForAnAvailableUncancelledModel() {
        for (ready in listOf(false, true)) for (cancel in listOf(false, true)) {
            val camera = MillenniumBenchCamera()
            val initial = camera.pose(0, false, 2)
            camera.begin(10.0, 50.0)
            camera.drag(12.0, 48.0)
            assertNotEquals(initial, camera.pose(10_000_000, false, 2))
            camera.release(50.0, 25.0, cameraReady = ready, cancel = cancel)
            assertFalse(camera.dragging)
            val result = camera.pose(20_000_000, false, 2)
            if (ready && !cancel) {
                assertEquals(initial.yaw + .48f, result.yaw, .00001f)
                assertEquals(initial.pitch - .30f, result.pitch, .00001f)
                assertEquals(initial.zoom, result.zoom)
            } else assertEquals(initial, result)
        }
    }

    @Test fun invalidCameraSamplesRevokeCaptureAndRestoreTheLastDisplayedPose() {
        val camera = MillenniumBenchCamera()
        camera.magnify(1.0)
        val initial = camera.pose(0, true, 4)
        for (invalid in listOf(Double.NaN, Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY, Double.MAX_VALUE)) {
            for ((x, y) in listOf(invalid to 32.0, 48.0 to invalid)) {
                camera.begin(x, y)
                assertFalse(camera.dragging)
                camera.begin(30.0, 40.0)
                camera.drag(70.0, 50.0)
                camera.drag(x, y)
                assertFalse(camera.dragging)
                camera.release(70.0, 50.0, cameraReady = true, cancel = false)
                assertEquals(initial, camera.pose(1, false, 4))
                camera.begin(30.0, 40.0)
                camera.drag(70.0, 50.0)
                camera.release(x, y, cameraReady = true, cancel = false)
                assertFalse(camera.dragging)
                assertEquals(initial, camera.pose(2, false, 4))
            }
        }
    }

    @Test fun reducedMotionSuspendsAutomaticRotationWhileManualRotationStillWorks() {
        val camera = MillenniumBenchCamera()
        assertFalse(camera.rotating(reduced = false))
        camera.spinning = true
        assertTrue(camera.rotating(reduced = false))
        val initial = camera.pose(0, false, 1)
        assertFalse(camera.rotating(reduced = true))
        assertEquals(initial, camera.pose(500_000_000, true, 1))
        camera.begin(0.0, 0.0)
        camera.release(10.0, 0.0, cameraReady = true, cancel = false)
        val manual = camera.pose(510_000_000, true, 1)
        assertEquals(initial.yaw + .12f, manual.yaw, .00001f)
        assertTrue(camera.rotating(reduced = false))
        assertEquals(manual.yaw + .0017f, camera.pose(520_000_000, false, 1).yaw, .00001f)
    }

    @Test fun missingGradePreservesTheIsolatedShellUntilAConfirmedDowngrade() {
        val camera = MillenniumBenchCamera()
        val assembly = camera.pose(0, true, 4)
        camera.focus(4)
        val isolated = camera.pose(1, true, 4)
        assertTrue(isolated.zoom > assembly.zoom)
        for (grade in listOf(0, -1, 7, 0, 4)) {
            assertEquals(isolated, camera.pose(2, true, grade))
            assertEquals(4, camera.isolate)
        }
        assertEquals(assembly, camera.pose(3, true, 3))
        assertEquals(0, camera.isolate)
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
