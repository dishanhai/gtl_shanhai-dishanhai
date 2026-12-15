package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.client.gui.millennium.MillenniumOpsPage.*
import com.dishanhai.gt_shanhai.client.renderer.preview.MillenniumOptics
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumRing
import org.joml.Matrix4f
import org.joml.Vector3f
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.lwjgl.glfw.GLFW.*

class MillenniumFramingTest {
    private val grids = listOf(320 to 240, 480 to 270, 640 to 480, 720 to 450)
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
            assertSame(layout.content, c.model)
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
    fun allFourInstallationsFrameTheActualControllerSideRatherThanAWorldCompassDirection() {
        for ((w, h) in grids) {
            val area = MillenniumLayout(w, h).content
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
