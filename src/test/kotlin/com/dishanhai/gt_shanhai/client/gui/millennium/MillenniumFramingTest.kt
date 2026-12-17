package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.client.gui.millennium.MillenniumOpsPage.*
import com.dishanhai.gt_shanhai.client.renderer.preview.MillenniumOptics
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumRing
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTelemetry.Snapshot
import org.joml.Matrix4f
import org.joml.Vector3f
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.lwjgl.glfw.GLFW.*

class MillenniumFramingTest {
    private val grids = listOf(320 to 240, 480 to 270, 640 to 360, 640 to 480, 720 to 450, 960 to 540)
    private fun ObservationControls.shown() = MillenniumCameraPose(shownYaw, shownPitch, shownZoom)
    private fun ObservationControls.at(time: Long, page: MillenniumOpsPage, reduced: Boolean = false) {
        cameraFrame((12_000L + time) * 1_000_000L, reduced, page)
    }
    private fun ObservationControls.settle(page: MillenniumOpsPage, after: Long) {
        for (t in after..after + 512 step 16) at(t, page)
    }
    private fun ObservationControls.modelPoint(): Pair<Double, Double> =
        model.x + model.width / 2.0 to model.y + model.height / 2.0

    @Test
    fun everyEnteredPageGetsItsOwnFramingFromThePreviouslyRenderedPose() {
        for ((w, h) in grids) for (source in MillenniumOpsPage.entries) for (destination in MillenniumOpsPage.entries) {
            if (source == destination) continue
            val c = ObservationControls({}) { _, _ -> fail() }
            val layout = MillenniumLayout(w, h)
            c.arrange(layout)
            c.present(true)
            c.at(0, source)
            val visible = c.shown()
            assertEquals(source.framing(), visible)
            c.at(16, destination)
            assertEquals(visible, c.shown())
            c.at(106, destination)
            assertNotEquals(visible, c.shown())
            assertNotEquals(destination.framing(), c.shown())
            c.settle(destination, 122)
            assertEquals(destination.framing(), c.shown())
            assertSame(layout.observationModel, c.model)
        }
    }

    @Test
    fun rapidThreeWayReversalOnlyRetargetsThePoseActuallyDrawnAndCanDisableAnimationInstantly() {
        val c = ObservationControls({}) { _, _ -> fail() }
        c.arrange(MillenniumLayout(640, 480))
        c.present(true)
        c.at(0, OVERVIEW)
        c.at(16, IO)
        c.at(96, IO)
        val first = c.shown()
        c.at(900, STRUCTURE)
        assertEquals(first, c.shown())
        c.at(966, STRUCTURE)
        val second = c.shown()
        assertNotEquals(first, second)
        c.at(982, OVERVIEW)
        assertEquals(second, c.shown())
        c.at(1000, CONTROL, reduced = true)
        assertEquals(CONTROL.framing(), c.shown())
        assertEquals(0f, c.glint)
        c.at(1016, CONTROL)
        assertEquals(CONTROL.framing(), c.shown())
    }

    @Test
    fun aDragAndWheelDuringAGlideOwnTheShownPoseThenRoutesRestoreTheManualView() {
        for ((w, h) in grids) {
            val c = ObservationControls({}) { _, _ -> fail() }
            c.arrange(MillenniumLayout(w, h))
            c.present(true)
            c.at(0, CONTROL)
            c.at(16, OBSERVATION)
            c.at(100, OBSERVATION)
            val before = c.shown()
            val (x, y) = c.modelPoint()
            assertTrue(c.press(x, y, GLFW_MOUSE_BUTTON_LEFT))
            c.at(180, OBSERVATION)
            assertEquals(before, c.shown())
            assertTrue(c.drag(x + 17.0, y - 6.0, GLFW_MOUSE_BUTTON_LEFT))
            c.at(196, OBSERVATION)
            val held = c.shown()
            assertEquals(before.yaw + 17 * .013f, held.yaw, .000001f)
            assertEquals(before.pitch - 6 * .013f, held.pitch, .000001f)
            assertEquals(before.zoom, held.zoom)
            assertTrue(c.release(x + 17.0, y - 6.0, GLFW_MOUSE_BUTTON_LEFT))
            assertTrue(c.scroll(x, y, 1.0))
            c.settle(OBSERVATION, 212)
            val manual = c.shown()
            assertEquals(held.zoom * 1.2f, manual.zoom, .000001f)
            c.settle(STRUCTURE, 740)
            assertEquals(STRUCTURE.framing(), c.shown())
            c.settle(OBSERVATION, 1268)
            assertEquals(manual, c.shown())
            assertTrue(c.key(GLFW_KEY_R))
            c.settle(OBSERVATION, 1796)
            assertEquals(OBSERVATION.framing(), c.shown())
        }
    }

    @Test
    fun openingAnInspectorOrReflowingItsPanelsDoesNotReframeAnEstablishedPose() {
        val c = ObservationControls({}) { _, _ -> 4 }
        val layout = MillenniumLayout(640, 480)
        c.arrange(layout)
        c.present(true)
        c.at(0, OBSERVATION)
        val (x, y) = c.modelPoint()
        assertTrue(c.press(x, y, 0))
        assertTrue(c.release(x + 17, y - 15, 0))
        c.at(16, OBSERVATION)
        val before = c.shown()
        assertTrue(c.key(GLFW_KEY_I))
        assertTrue(c.drawer)
        c.settle(OBSERVATION, 32)
        assertEquals(before, c.shown())
        c.arrange(MillenniumLayout(320, 240))
        c.at(560, OBSERVATION)
        assertEquals(before, c.shown())
        assertTrue(c.key(GLFW_KEY_I))
        c.settle(OBSERVATION, 576)
        assertEquals(before, c.shown())
    }

    @Test
    fun noSceneCaptureOutsideObservationAndNoHiddenNavigationInsideIt() {
        for ((w, h) in grids) {
            var depthReads = 0
            val c = ObservationControls({}) { _, _ -> depthReads++; -1 }
            val layout = MillenniumLayout(w, h)
            c.arrange(layout)
            c.present(true)
            val (x, y) = c.modelPoint()
            for (page in MillenniumOpsPage.entries) {
                c.at(0, page, true)
                assertEquals(page == OVERVIEW || page == OBSERVATION, page.hasModel)
                if (page != OBSERVATION) {
                    val pose = c.shown()
                    assertFalse(c.press(x, y, 0))
                    assertFalse(c.scroll(x, y, .25))
                    for (key in listOf(GLFW_KEY_R, GLFW_KEY_RIGHT, GLFW_KEY_I, GLFW_KEY_PAGE_UP))
                        assertFalse(c.key(key))
                    assertEquals(pose, c.shown())
                }
            }
            c.at(0, OBSERVATION, true)
            // A navigation cell from the non-observation skin must not become clickable here.
            val hidden = layout.tabs.first { !layout.modelBlocked(it.x + .5, it.y + .5) }
            assertTrue(c.press(hidden.x + .5, hidden.y + .5, 0))
            assertTrue(c.release(hidden.x + .5, hidden.y + .5, 0))
            assertEquals(1, depthReads)
            for (i in 0 until 20) {
                assertTrue(c.scroll(x, y, .25))
                assertTrue(c.scroll(x, y, -.25))
                assertTrue(c.press(x, y, 0))
                assertTrue(c.drag(x + 3.0, y, 0))
                assertTrue(c.release(w + 1.0, h + 1.0, 0))
                assertEquals(-1, c.held)
                assertFalse(c.release(x, y, 0))
            }
        }
    }

    @Test
    fun oneApertureAndAContinuousPoseAcrossActiveAndReadOnlyRoutes() {
        for ((w, h) in grids) {
            val c = ObservationControls({}) { _, _ -> fail() }
            val layout = MillenniumLayout(w, h)
            fun frame(t: Long, page: MillenniumOpsPage, snap: Boolean = false, passive: Boolean = false) =
                c.sceneFrame((1000 + t) * 1_000_000L, snap, page, passive).also { c.present(page.hasModel) }
            fun switch() {
                c.resize(transfer = true)
                c.arrange(layout)
            }
            c.arrange(layout)
            val stage = frame(0, OVERVIEW)
            assertEquals(layout.sceneAnchor, stage)
            switch()
            assertEquals(stage, frame(10, OBSERVATION))
            assertEquals(OVERVIEW.framing(), c.shown())
            assertEquals(stage, frame(94, OBSERVATION))
            assertTrue(c.shownZoom in 1.01f..1.11f)
            val midway = c.shown()
            switch()
            assertEquals(stage, frame(101, JOB, passive = true))
            assertEquals(midway, c.shown())
            assertEquals(stage, frame(191, JOB, passive = true))
            assertNotEquals(JOB.framing(), c.shown())
            assertEquals(stage, frame(281, JOB, passive = true))
            assertEquals(JOB.framing(), c.shown())
            val (x, y) = c.modelPoint()
            assertFalse(c.press(x, y, GLFW_MOUSE_BUTTON_LEFT))
            assertFalse(c.scroll(x, y, 1.0))
            switch()
            assertEquals(stage, frame(282, OBSERVATION, true))
            assertTrue(c.scroll(x, y, 10.0))
            frame(283, OBSERVATION, true)
            assertEquals(4f, c.shownZoom)
            switch()
            assertEquals(stage, frame(284, OVERVIEW))
            assertEquals(4f, c.shownZoom)
            assertTrue(c.dense)
            frame(368, OVERVIEW)
            assertTrue(c.shownZoom > OBSERVATION.framing().zoom && c.shownZoom < 4f)
            frame(464, OVERVIEW)
            assertEquals(OVERVIEW.framing(), c.shown())
            assertFalse(c.dense)
            switch()
            assertEquals(stage, frame(465, JOB)) // low display tier: sky only
            switch()
            assertEquals(stage, frame(466, OBSERVATION))
            assertEquals(4f, c.shownZoom)
            assertTrue(c.dense)
            switch()
            frame(468, OVERVIEW)
            frame(553, OVERVIEW)
            c.resize()
            val smaller = MillenniumLayout(480, 270)
            c.arrange(smaller)
            assertEquals(smaller.sceneAnchor, frame(554, OVERVIEW))
            assertFalse(c.dense)
            assertEquals(OVERVIEW.framing(), c.shown())
        }
    }

    @Test
    fun inputFreezesTheLastShownOrbitEvenWhenTheApertureStaysStill() {
        val c = ObservationControls({}) { _, _ -> fail() }
        val layout = MillenniumLayout(640, 360)
        c.arrange(layout)
        c.present(true)
        fun frame(ms: Long, page: MillenniumOpsPage) = c.sceneFrame(ms * 1_000_000L, false, page)
        val stage = frame(0, OVERVIEW)
        assertEquals(stage, frame(1, OBSERVATION))
        assertEquals(stage, frame(501, OBSERVATION))
        val partial = c.shown()
        assertNotEquals(OBSERVATION.framing(), partial)
        val (x, y) = c.modelPoint()
        assertTrue(c.press(x, y, 0))
        assertEquals(stage, frame(801, OBSERVATION))
        assertEquals(partial, c.shown())
        c.cancelGesture()
        assertEquals(stage, frame(801 + MillenniumMotion.Pages.DURATION_MS - 100, OBSERVATION))
        assertEquals(OBSERVATION.framing(), c.shown())
    }

    @Test
    fun passiveBackdropNeedsFormedLoadedTruthAndNeverEnablesPicking() {
        fun world(formed: Boolean = true, enabled: Boolean = true, unloaded: Boolean = false) =
            Snapshot(20, formed, enabled, "idle", 0, false, null, emptyList(), 0, 0, 0,
                null, null, unloaded, emptyList(), false, true)
        assertEquals(world().research().work().grade(), world().liveModelGrade(false))
        assertEquals(0, null.liveModelGrade(false))
        assertEquals(0, world().liveModelGrade(true))
        assertEquals(0, world(formed = false).liveModelGrade(false))
        assertEquals(0, world(enabled = false).liveModelGrade(false))
        assertEquals(0, world(unloaded = true).liveModelGrade(false))
        for (page in MillenniumOpsPage.entries) {
            assertEquals(0f, page.readTone(world(), false, 0))
            assertEquals(0f, page.readTone(null, false, 2))
            assertEquals(0f, page.readTone(world(), true, 2))
            assertEquals(0f, page.readTone(world(formed = false), false, 2))
            assertEquals(0f, page.readTone(world(enabled = false), false, 2))
            assertEquals(0f, page.readTone(world(unloaded = true), false, 2))
            assertEquals(!page.hasModel, page.readTone(world(), false, 2) > 0f)
            assertEquals(page.readTone(world(), false, 1), page.readTone(world(), false, 2))
        }
        assertTrue(STRUCTURE.readTone(world(), false, 2) < DIAGNOSTICS.readTone(world(), false, 2))
        assertTrue(DIAGNOSTICS.readTone(world(), false, 2) < JOB.readTone(world(), false, 2))
    }

    @Test
    fun readingShieldFollowsOnlyTheLiveMagnifiedModel() {
        val c = ObservationControls({}) { _, _ -> fail() }
        c.arrange(MillenniumLayout(320, 240))
        c.present(true)
        c.at(0, OBSERVATION, true)
        assertFalse(c.dense)
        assertTrue(c.key(GLFW_KEY_PAGE_UP))
        assertFalse(c.dense) // The wheel target alone cannot change an already presented frame.
        c.at(1, OBSERVATION, true)
        assertTrue(c.dense)
        c.present(false)
        assertFalse(c.dense)
        c.present(true)
        c.at(2, JOB, true)
        assertFalse(c.dense)
        c.at(3, OBSERVATION, true)
        assertTrue(c.dense)
        assertTrue(c.key(GLFW_KEY_R))
        c.at(4, OBSERVATION, true)
        assertFalse(c.dense)
    }

    @Test
    fun twentyCyclesAtDefaultAndFourTimesZoomKeepExactOpticsAndNeverSliceType() {
        for ((w, h) in grids) for (reduced in listOf(false, true)) for (magnified in listOf(false, true)) {
            val c = ObservationControls({}) { _, _ -> fail() }
            val a = MillenniumLayout(w, h)
            c.arrange(a)
            c.present(true)
            c.at(0, OBSERVATION, true)
            val (x, y) = c.modelPoint()
            if (magnified) assertTrue(c.scroll(x, y, 10.0))
            c.at(1, OBSERVATION, true)
            val pose = c.shown()
            assertEquals(if (magnified) 4f else OBSERVATION.framing().zoom, pose.zoom)
            val area = MillenniumOptics.viewport(a.sceneAnchor, w, h, 2560, 1440)
            fun projection() = MillenniumOptics.fullFrame(Matrix4f(), area, 2560, 1440, a.sceneAnchor.previewZoom(c.shownZoom))
            val matrix = projection()
            var now = 2L
            repeat(20) {
                for (show in listOf(true, false)) {
                    assertTrue(c.key(GLFW_KEY_I))
                    repeat(23) {
                        c.at(now, OBSERVATION, reduced)
                        c.frame((12_000L + now) * 1_000_000L, reduced)
                        assertSame(a.observationModel, c.model)
                        assertEquals(pose, c.shown())
                        assertEquals(matrix, projection())
                        assertEquals(magnified, c.dense)
                        if (reduced) assertEquals(if (show) 1f else 0f, c.reveal)
                        if (c.ink > 0f) {
                            val mask = requireNotNull(c.visible)
                            assertTrue(c.tasks.all(mask::contains))
                            assertTrue(c.parts.all(mask::contains))
                        }
                        assertFalse(c.press(c.panel.right - .5, c.panel.bottom - .5, 0))
                        assertFalse(c.scroll(c.panel.right - .5, c.panel.bottom - .5, -.25))
                        if (magnified) assertFalse(c.scroll(x, y, 1.0))
                        now += 10
                    }
                    assertEquals(show, c.actionable)
                    assertEquals(if (show) c.panel else null, c.visible)
                }
            }
        }
    }

    @Test
    fun allFourInstallationsFrameTheActualControllerSideRatherThanAWorldCompassDirection() {
        for ((w, h) in grids) {
            val area = MillenniumLayout(w, h).observationModel
            val aspect = area.width.toFloat() / area.height
            val overall = OVERVIEW.framing()
            for (heading in listOf(0f, 90f, -90f, 180f)) {
                val r = Math.toRadians(heading.toDouble()).toFloat()
                fun views(pose: MillenniumCameraPose) = MillenniumOptics.view(pose.yaw, pose.pitch, heading).rotateY(r)
                val clips = listOf(IO, CONTROL).map { p ->
                    val pose = p.framing()
                    val view = views(pose)
                    // The actual +X mounting sockets are a foreground subject, not the far side of the ring.
                    val east = MillenniumRing.STATION.first().center()
                    val local = view.transformPosition(Vector3f(east))
                    val overview = views(overall).transformPosition(Vector3f(east))
                    assertTrue(local.z > 100f && local.z - overview.z > 125f)
                    val clip = MillenniumOptics.project(Matrix4f(), aspect, pose.zoom)
                        .translate(0f, 0f, -MillenniumOptics.DISTANCE).mul(view).transformProject(east)
                    assertTrue(clip.x in -.8f.. .8f && clip.y in -.8f.. .8f)
                    clip
                }
                assertTrue(clips[0].distance(clips[1]) > .2f)
            }
        }
    }
}
