package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.client.renderer.preview.MillenniumObservationSite
import com.dishanhai.gt_shanhai.client.renderer.preview.MillenniumOptics as Optics
import com.dishanhai.gt_shanhai.client.renderer.preview.MillenniumRouteLight
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumGeometry as Geometry
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumWorld.Installation
import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import org.joml.Matrix4f
import org.joml.Vector3f
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.lwjgl.glfw.GLFW.*
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

class MillenniumObservationTest {
    @Test
    fun onlyInstalledShellsAndTheOriginalCoreCanBeSelectedOrRestored() {
        var hit = 2
        val controls = ObservationControls({}) { _, _ -> hit }
        controls.arrange(MillenniumLayout(640, 480))
        controls.installedGrade(1)
        controls.present(true)
        fun click() {
            assertTrue(controls.press(396.0, 235.0, 0))
            assertTrue(controls.release(396.0, 235.0, 0))
        }
        click()
        assertEquals(-1, controls.pickedLayer)
        controls.selectPart(1)
        assertEquals(0, controls.selected)
        assertTrue(controls.key(GLFW_KEY_RIGHT))
        assertEquals(4, controls.selected)
        assertTrue(controls.key(GLFW_KEY_LEFT))
        assertEquals(0, controls.selected)
        assertTrue(controls.key(GLFW_KEY_LEFT))
        assertEquals(5, controls.selected)
        controls.installedGrade(3)
        click()
        assertEquals(2, controls.pickedLayer)
        val saved = controls.bookmark()
        controls.installedGrade(2)
        assertEquals(-1, controls.pickedLayer)
        controls.restore(saved)
        assertEquals(0, controls.selected)
        assertEquals(-1, controls.pickedLayer)
        for (grade in 1..6) {
            controls.installedGrade(grade)
            for (index in 0..5) {
                hit = index
                click()
                assertEquals(if (index < grade || index >= 4) index else -1, controls.pickedLayer)
            }
            hit = 6
            click()
            assertEquals(-1, controls.pickedLayer)
        }
    }

    @Test
    fun radialBandsFollowTheActualFrontsBacksBevelsStrutsAndInscribedStar() {
        for ((i, layer) in Geometry.LAYERS.withIndex()) for (panel in layer.panels) {
            val center = panel.center()
            assertEquals(i, Optics.partAtRadius(center.length()))
            assertEquals(i, Optics.partAtRadius(center.length() - panel.thickness))
            for (vertex in panel.corners) {
                assertEquals(i, Optics.partAtRadius(vertex.length()))
                assertEquals(i, Optics.partAtRadius(Vector3f(vertex).lerp(center, Geometry.BEVEL_INSET).length()))
                assertEquals(i, Optics.partAtRadius(Vector3f(vertex).fma(-Geometry.BEVEL_DEPTH, panel.normal).length()))
                assertEquals(i, Optics.partAtRadius(Vector3f(vertex).fma(-panel.thickness, panel.normal).length()))
            }
        }
        for (edge in Geometry.CAGE) {
            for (axis in listOf(edge.u(), edge.v())) for (sign in listOf(-1f, 1f)) {
                assertEquals(4, Optics.partAtRadius(Vector3f(edge.from).fma(sign, axis).length()))
                assertEquals(4, Optics.partAtRadius(Vector3f(edge.from).lerp(edge.to, .5f).fma(sign, axis).length()))
            }
        }
        assertEquals(5, Optics.partAtRadius(Geometry.CORE_RADIUS))
        assertEquals(5, Optics.partAtRadius(Geometry.CORE_RADIUS - .02f))
        for (gap in listOf(0f, 17f, 34f, 52f, 70f, 100f, 122f, Float.NaN)) assertEquals(-1, Optics.partAtRadius(gap))
    }

    @Test
    fun realPoseAndProjectionRoundTripQuantisedFrontAndRearSurfaceDepthWithoutReportingTheBackground() {
        val poses = listOf(.2f to -1.52f, .2f to .18f, .2f to 1.52f, .13f to .12f)
        for (heading in listOf(0f, 90f, 180f, -90f)) for ((yaw, pitch) in poses) {
            val view = Optics.view(yaw, pitch, heading)
            val eye = Optics.eye(view)
            assertTrue(eye.length() < 512f && eye.length() > Geometry.SWEEP_RADIUS)
            view.translate(-eye.x, -eye.y, -eye.z)
            val origin = view.transformPosition(Vector3f())
            assertEquals(0f, origin.x, .0001f)
            assertEquals(0f, origin.y, .0001f)
            assertEquals(-Optics.DISTANCE, origin.z, .0001f)
            for (aspect in listOf(.45f, 1f, 1.72f, 2.55f)) for (zoom in listOf(.75f, 1f, 4f)) {
                val projection = Optics.project(Matrix4f(), aspect, zoom)
                val inverse = Matrix4f(projection).translate(0f, 0f, -Optics.DISTANCE).invert()
                val clip = Matrix4f(projection).mul(view)
                val samples = Geometry.LAYERS.map { it.panels.first().center().length() } +
                    listOf(Geometry.CAGE_RADIUS, Geometry.CORE_RADIUS)
                for ((i, radius) in samples.withIndex()) for (sign in listOf(1f, -1f)) {
                    val point = Vector3f(eye).normalize(radius * sign)
                    val depth = clip.transformProject(point).z * .5f + .5f
                    val quantised = (depth * 16_777_215).roundToInt() / 16_777_215f
                    assertEquals(i, Optics.part(inverse, 100, 60, 201, 121, quantised))
                }
                for (z in listOf(-.1f, 0f, 1f, Float.NaN)) assertEquals(-1, Optics.part(inverse, 100, 60, 201, 121, z))
                assertEquals(-1, Optics.part(inverse, 201, 60, 201, 121, .8f))
            }
        }
    }

    @Test
    fun nearestDepthPixelUsesTheShownBlitScaleAndBottomOrigin() {
        for (bad in listOf(Double.NaN, Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY)) {
            assertEquals(-1, Optics.pixel(bad, 0, 100, 2.0, 100, true))
            assertEquals(-1, Optics.pixel(10.0, 0, 100, bad, 100, false))
        }
        for (scale in listOf(1.0, 1.25, 2.0, 2.67, 4.0)) {
            val left = (17 * scale).roundToInt()
            val right = (679 * scale).roundToInt()
            val width = right - left
            val texture = minOf(960, width)
            for (i in 0 until width) {
                val pointer = (left + i + .5) / scale
                assertEquals(((2 * i + 1) * texture) / (2 * width), Optics.pixel(pointer, 17, 679, scale, texture, false))
                assertEquals(((2 * (width - i) - 1) * texture) / (2 * width), Optics.pixel(pointer, 17, 679, scale, texture, true))
            }
            assertEquals(-1, Optics.pixel((left - .5) / scale, 17, 679, scale, texture, false))
            assertEquals(-1, Optics.pixel((right + .5) / scale, 17, 679, scale, texture, true))
        }
    }

    @Test
    fun controlSlotsReflowAndDrawerIsNotASecondCameraOrClickThrough() {
        val c = ObservationControls({ fail<Unit>() }) { _, _ -> fail<Int>() }
        for (width in listOf(320, 321, 348, 427, 480, 524, 525, 600, 640, 720, 960, 1272, 1440))
            for (height in listOf(240, 270, 279, 280, 450, 480, 530, 531, 563, 720, 900)) {
            val area = WorkbenchArea(0, 0, width, height)
            val frame = MillenniumLayout(width, height)
            c.arrange(frame)
            c.present(true)
            val scene = c.model
            val cells = c.buttons + c.title + c.scale
            for ((i, a) in cells.withIndex()) {
                val minSide = if (i == 5) 18 else 24
                assertTrue(area.contains(a) && a.width >= minSide && a.height >= minOf(20, minSide))
                // Only Details belongs to the action stripe. The other five controls and part name
                // have their own anchored tool strip, floating on tall windows or above a short dock.
                if (i == 5) {
                    assertSame(frame.observationInspect, a)
                    assertTrue(frame.dock.contains(a))
                } else {
                    assertTrue(frame.tools.contains(a))
                    assertEquals(!frame.toolsTop, frame.observationDock.contains(a))
                }
                assertFalse(a.overlaps(c.detailArea()))
                assertFalse(a.overlaps(frame.close) || a.overlaps(frame.dockObservation) ||
                    a.overlaps(frame.dockSettings) || a.overlaps(frame.sky) || a.overlaps(frame.secondary) ||
                    a.overlaps(frame.action) || a.overlaps(frame.observationModel) || a.overlaps(frame.bar))
                assertFalse(cells.drop(i + 1).any(a::overlaps))
            }
            assertTrue(area.contains(scene) && area.contains(c.panel))
            assertSame(frame.observationModel, scene)
            assertSame(frame.observationDetails, c.panel)
            assertFalse(c.detailArea().contains(scene.x + scene.width / 2.0, scene.y + scene.height / 2.0))
            assertTrue(c.title.width >= 62)
            assertTrue(c.buttons[5].width >= 18)
            assertEquals(6, c.buttons.size)
            val angles = listOf(c.yaw, c.pitch, c.zoom)
            assertTrue(c.key(GLFW_KEY_I))
            c.frame(0L, true)
            assertTrue(c.drawer)
            assertSame(scene, c.model)
            assertEquals(cells, c.buttons + c.title + c.scale)
            assertFalse(c.press(c.panel.x + 1.0, c.panel.y + 1.0, 0))
            assertFalse(c.scroll(c.panel.x + 1.0, c.panel.y + 1.0, 1.0))
            assertTrue(c.key(GLFW_KEY_ESCAPE))
            c.frame(0L, true)
            assertEquals(angles, listOf(c.yaw, c.pitch, c.zoom))
            assertFalse(c.drawer)
            assertFalse(c.key(GLFW_KEY_ESCAPE))
            assertSame(scene, c.model)
            // The clear sky reserved for the inspector is not an invisible pick extension.
            assertFalse(c.panel.overlaps(scene))
            assertFalse(c.press(c.panel.x + 1.0, c.panel.y + 1.0, 0))
            assertTrue(c.press(scene.x + .5, scene.y + .5, 0))
            c.cancelGesture()
        }
    }

    @Test
    fun inspectorRespectsGestureOriginAtBothScales() {
        var picks = 0
        val c = ObservationControls({}) { _, _ -> picks++; 5 }
        for ((w, h) in listOf(640 to 480, 320 to 240)) {
            c.arrange(MillenniumLayout(w, h))
            c.present(true)
            assertTrue(c.key(GLFW_KEY_R))
            val model = c.model
            val cx = model.x + model.width / 2.0
            val cy = model.y + model.height / 2.0
            val dx = c.panel.x + 12.0
            val dy = c.panel.y + 12.0
            val count = picks
            assertTrue(c.press(cx, cy, 0))
            assertTrue(c.release(cx, cy, 0))
            assertTrue(c.picked)
            assertFalse(c.drawer)
            assertEquals(5, c.selected)
            assertTrue(c.key(GLFW_KEY_I))
            c.frame(0L, true)
            val yaw = c.yaw
            assertTrue(c.press(cx, cy, 0))
            assertTrue(c.drag(dx, dy, 0))
            assertNotEquals(yaw, c.yaw)
            assertTrue(c.release(cx, cy, 0))
            assertEquals(count + 1, picks)
            assertTrue(c.press(cx, cy, 0))
            assertTrue(c.release(dx, dy, 0))
            val after = c.yaw
            assertNotEquals(yaw, after)
            assertFalse(c.press(dx, dy, 0))
            assertFalse(c.drag(cx, cy, 0))
            assertFalse(c.release(cx, cy, 0))
            assertEquals(after, c.yaw)
            val before = c.zoom
            for (y in listOf(c.detailArea().y.toDouble(), dy, c.detailArea().bottom - .01))
                for (wheel in listOf(-1.0, 1.0)) assertFalse(c.scroll(dx, y, wheel))
            assertEquals(before, c.zoom)
            assertTrue(c.key(GLFW_KEY_ESCAPE))
            c.frame(0L, true)
            assertFalse(c.key(GLFW_KEY_ESCAPE))
            assertSame(model, c.model)
            // Once closed, an actual scene pixel is no longer obscured by a phantom card.
            assertEquals(model.contains(dx, dy), c.scroll(dx, dy, 1.0))
            assertTrue(c.scroll(cx, cy, 1.0))
            assertEquals(count + 1, picks)
        }
    }

    @Test
    fun onePickOnClickNeverOnDragMissCancellationOrMissingFrame() {
        var reads = 0
        var changes = 0
        val c = ObservationControls({ changes++ }) { _, _ -> if (++reads == 1) 4 else -1 }
        val area = MillenniumLayout(320, 240)
        c.arrange(area)
        assertFalse(c.press(183.0, 100.0, 0))
        assertFalse(c.scroll(183.0, 100.0, 1.0))
        c.present(true)
        assertFalse(c.press(183.0, 100.0, 1))
        assertTrue(c.press(183.0, 100.0, 0))
        assertTrue(c.release(184.0, 101.0, 0))
        assertFalse(c.release(184.0, 101.0, 0))
        assertEquals(4, c.selected)
        assertTrue(c.picked)
        c.press(183.0, 100.0, 0)
        c.release(183.0, 100.0, 0)
        assertFalse(c.picked)
        assertEquals(4, c.selected)
        c.press(183.0, 100.0, 0)
        c.drag(189.0, 100.0, 0)
        c.release(183.0, 100.0, 0)
        c.press(183.0, 100.0, 0)
        c.release(191.0, 116.0, 0)
        assertTrue(changes >= 2)
        val oldYaw = c.yaw
        c.press(183.0, 100.0, 0)
        c.drag(218.0, 100.0, 0)
        assertNotEquals(oldYaw, c.yaw)
        c.leave()
        assertEquals(oldYaw, c.yaw)
        assertFalse(c.release(183.0, 100.0, 0))
        assertFalse(c.key(GLFW_KEY_R))
        c.arrange(area)
        c.present(true)
        c.press(183.0, 100.0, 0)
        c.present(false)
        assertFalse(c.release(183.0, 100.0, 0))
        c.present(true)
        assertTrue(c.key(GLFW_KEY_I))
        val oldPitch = c.pitch
        assertTrue(c.press(183.0, 100.0, 0))
        assertTrue(c.drag(218.0, 116.0, 0))
        assertNotEquals(oldPitch, c.pitch)
        c.present(false)
        c.present(true)
        assertFalse(c.release(183.0, 100.0, 0))
        assertTrue(c.drawer)
        assertEquals(oldYaw, c.yaw)
        assertEquals(oldPitch, c.pitch)
        assertEquals(2, reads)
    }

    @Test
    fun invalidPointerAndCancelledDragAreNotSceneInput() {
        val c = ObservationControls({}) { _, _ -> fail<Int>() }
        val frame = MillenniumLayout(640, 480)
        c.arrange(frame)
        c.present(true)
        val pose = listOf(c.yaw, c.pitch, c.zoom)
        for (bad in listOf(Double.NaN, Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY, Double.MAX_VALUE)) {
            assertFalse(c.press(bad, 200.0, 0))
            assertTrue(c.press(300.0, 200.0, 0))
            assertTrue(c.drag(324.0, 207.0, 0))
            assertTrue(c.release(bad, 207.0, 0))
            assertEquals(-1, c.held)
            assertEquals(pose, listOf(c.yaw, c.pitch, c.zoom))
            if (!bad.isFinite()) assertFalse(c.scroll(300.0, 200.0, bad))
        }
    }

    @Test
    fun freshAndResetCamerasShareOneFixedView() {
        val c = ObservationControls({}) { _, _ -> -1 }
        c.arrange(MillenniumLayout(320, 240))
        c.present(true)
        val home = listOf(.13f, .12f, 1f)
        assertEquals(home, listOf(c.yaw, c.pitch, c.zoom))
        assertTrue(c.press(120.0, 110.0, 0))
        assertTrue(c.release(140.0, 130.0, 0))
        assertTrue(c.key(GLFW_KEY_PAGE_UP))
        assertNotEquals(home, listOf(c.yaw, c.pitch, c.zoom))
        assertTrue(c.key(GLFW_KEY_R))
        assertEquals(home, listOf(c.yaw, c.pitch, c.zoom))
    }

    @Test
    fun cancellingAnOrbitOnlyUndoesTheGestureNotTheOpenInspectorOrPick() {
        var changes = 0
        val c = ObservationControls({ changes++ }) { _, _ -> 2 }
        c.arrange(MillenniumLayout(320, 240))
        c.present(true)
        assertTrue(c.press(182.0, 92.0, 0))
        assertTrue(c.release(182.0, 92.0, 0))
        assertTrue(c.key(GLFW_KEY_I))
        val yaw = c.yaw
        val pitch = c.pitch
        assertTrue(c.press(182.0, 92.0, 0))
        assertTrue(c.drag(211.0, 112.0, 0))
        c.cancelGesture()
        assertEquals(2, changes)
        assertEquals(yaw, c.yaw)
        assertEquals(pitch, c.pitch)
        assertTrue(c.ready && c.drawer && c.picked)
        assertEquals(2, c.selected)
        assertFalse(c.release(211.0, 112.0, 0))
        assertTrue(c.key(GLFW_KEY_ESCAPE))
        assertFalse(c.drawer)
    }

    @Test
    fun returningFromOverviewKeepsTheCameraButNotAStaleSurfaceOrPress() {
        val c = ObservationControls({}) { _, _ -> 4 }
        for ((width, height) in listOf(320 to 240, 480 to 270, 640 to 480, 960 to 540)) {
            val frame = MillenniumLayout(width, height)
            c.arrange(frame)
            c.present(true)
            assertEquals(34, c.scale.width, "Percent slot at ${width}×${height}")
            assertTrue(c.buttons.take(5).all { it.width == 24 && !it.overlaps(c.scale) })
            val x = c.model.x + c.model.width / 2.0
            val y = c.model.y + c.model.height / 2.0
            assertTrue(c.press(x, y, 0))
            assertTrue(c.release(x + 16, y - 9, 0))
            assertTrue(c.key(GLFW_KEY_PAGE_UP))
            val view = listOf(c.yaw, c.pitch, c.zoom)
            assertTrue(c.press(x, y, 0))
            assertTrue(c.release(x, y, 0))
            assertTrue(c.picked)
            assertTrue(c.key(GLFW_KEY_I))
            assertTrue(c.picked)
            assertTrue(c.key(GLFW_KEY_RIGHT))
            assertFalse(c.picked)
            assertTrue(c.press(x, y, 0))
            assertTrue(c.release(x, y, 0))
            assertTrue(c.picked)
            assertTrue(c.press(x, y, 0))
            assertTrue(c.drag(x + 14, y + 2, 0))
            c.leave()
            c.arrange(frame)
            c.present(true)
            assertFalse(c.release(x, y, 0))
            assertFalse(c.drawer || c.picked)
            assertEquals(view, listOf(c.yaw, c.pitch, c.zoom))
            assertSame(frame.observationModel, c.model)
            for (cell in listOf(frame.bar, frame.sky, frame.action, frame.secondary, frame.close,
                frame.dockObservation, frame.dockSettings, c.title, c.scale)) {
                assertFalse(c.press(cell.x + .5, cell.y + .5, 0))
                assertFalse(c.scroll(cell.right - .5, cell.bottom - .5, 1.0))
            }
            for ((i, cell) in c.buttons.withIndex()) {
                assertTrue(c.press(cell.x.toDouble(), cell.y.toDouble(), 0))
                assertEquals(i, c.held)
                assertTrue(c.release(cell.right.toDouble(), cell.y.toDouble(), 0))
            }
            assertEquals(view, listOf(c.yaw, c.pitch, c.zoom))
            assertFalse(c.drawer)
            assertTrue(c.key(GLFW_KEY_R))
        }
    }

    @Test
    fun catalogueRouteSelectsOnlyARealPartWithoutReframingTheCamera() {
        val layout = MillenniumLayout(320, 240)
        val c = ObservationControls({}) { _, _ -> -1 }
        c.arrange(layout)
        c.present(true)
        assertTrue(c.key(GLFW_KEY_PAGE_UP))
        val centerX = c.model.x + c.model.width / 2.0
        val centerY = c.model.y + c.model.height / 2.0
        assertTrue(c.press(centerX, centerY, 0))
        assertTrue(c.drag(centerX + 12, centerY + 7, 0))
        assertTrue(c.release(centerX + 12, centerY + 7, 0))
        val pose = listOf(c.yaw, c.pitch, c.zoom)
        for (part in 0..5) {
            c.selectPart(part)
            assertEquals(part, c.selected)
            assertTrue(c.drawer)
            assertFalse(c.picked) // catalogue navigation is not a false surface click
            assertSame(layout.observationModel, c.model)
            assertEquals(pose, listOf(c.yaw, c.pitch, c.zoom))
        }
        c.selectPart(-1)
        c.selectPart(6)
        assertEquals(5, c.selected)
        assertTrue(c.key(GLFW_KEY_ESCAPE))
        assertFalse(c.drawer)
        assertEquals(pose, listOf(c.yaw, c.pitch, c.zoom))
    }

    @Test
    fun staticReferenceRemainsNavigableWithoutTelemetryAndZoomRespectsBounds() {
        val c = ObservationControls({}) { _, _ -> fail<Int>() }
        c.arrange(MillenniumLayout(320, 240))
        assertTrue(c.key(GLFW_KEY_LEFT))
        assertEquals(5, c.selected)
        assertTrue(c.key(GLFW_KEY_RIGHT))
        assertEquals(0, c.selected)
        val next = c.buttons[1]
        assertTrue(c.press(next.x + 1.0, next.y + 1.0, 0))
        assertTrue(c.release(next.right.toDouble(), next.y + 1.0, 0))
        assertEquals(0, c.selected)
        assertTrue(c.press(next.x.toDouble(), next.y.toDouble(), 0))
        assertTrue(c.release(next.x.toDouble(), next.y.toDouble(), 0))
        assertEquals(1, c.selected)
        assertFalse(c.key(GLFW_KEY_PAGE_UP))
        c.present(true)
        repeat(30) { c.key(GLFW_KEY_PAGE_UP) }
        assertEquals(4f, c.zoom)
        repeat(30) { c.scroll(183.0, 100.0, -1.0) }
        assertEquals(.75f, c.zoom)
        assertTrue(c.key(GLFW_KEY_R))
        assertEquals(1f, c.zoom)
        for (key in listOf(GLFW_KEY_HOME, GLFW_KEY_DOWN, GLFW_KEY_1, GLFW_KEY_TAB)) assertFalse(c.key(key))
    }

    @Test
    fun inspectorExcludesMaximumProjectedCoreAndKeepsEveryActionReachable() {
        val c = ObservationControls({ fail<Unit>() }) { _, _ -> fail<Int>() }
        for (width in listOf(320, 321, 329, 330, 350, 419, 420, 428, 465, 480, 524, 525, 559, 560, 640, 720, 960, 1440))
            for (height in listOf(240, 270, 280, 339, 340, 379, 420, 450, 480, 531, 720, 900)) {
                val frame = MillenniumLayout(width, height)
                c.arrange(frame)
                val panel = c.panel
                assertFalse(panel.overlaps(frame.bar) || panel.overlaps(frame.tools))
                assertFalse(panel.overlaps(frame.observationModel) || panel.overlaps(frame.observationDock))
                val fallback = c.unavailableArea(frame)
                assertTrue(c.model.contains(fallback) && fallback.width >= 146 && fallback.height >= 24,
                    "$width × $height: status clipped at $fallback")
                for (obstacle in listOf(panel, frame.bar, frame.tools, frame.observationDock))
                    assertFalse(fallback.overlaps(obstacle), "$width × $height: $fallback overlaps $obstacle")
                for (cells in listOf(c.tasks, c.parts)) for ((i, cell) in cells.withIndex()) {
                    assertTrue(panel.contains(cell) && cell.width >= 24 && cell.height >= 20,
                        "$width × $height: $panel -> $cell")
                    assertFalse(cells.drop(i + 1).any(cell::overlaps))
                    if (cells !== c.tasks) assertTrue(c.fields.contains(cell))
                }
                val gui = frame.sceneAnchor
                val texW = minOf(2 * width + 1, Optics.maxEdge(width, height))
                val texH = (texW.toDouble() * height / width).roundToInt()
                val viewport = Optics.viewport(gui, width, height, texW, texH)
                val projection = Optics.fullFrame(Matrix4f(), viewport, texW, texH, gui.previewZoom(4f))
                val radius = Geometry.CORE_RADIUS
                val near = sqrt(Optics.DISTANCE * Optics.DISTANCE - radius * radius)
                val r = .5 * projection.m00() * radius / near * width
                val x = (1.0 - projection.m20()) * width / 2
                assertTrue(panel.right <= x - r || panel.x >= x + r,
                    "$width × $height: panel $panel intersects projected core $x ± $r")
            }
    }

    @Test
    fun activeToastReservesOnlyItsOwnRowsWithoutReauthoringTheCameraOrClickingThrough() {
        val controls = ObservationControls({}) { _, _ -> fail<Int>() }
        for ((w, h) in listOf(320 to 240, 480 to 270, 640 to 480, 720 to 450, 1024 to 768)) {
            val original = MillenniumLayout(w, h)
            controls.arrange(original)
            controls.present(true)
            assertTrue(controls.key(GLFW_KEY_R))
            assertTrue(controls.key(GLFW_KEY_PAGE_UP))
            controls.selectPart(4)
            val pose = listOf(controls.yaw, controls.pitch, controls.zoom)
            for (height in listOf(32, 64, 96, 128, 160)) {
                val toast = WorkbenchArea(w - 160, 0, 160, height)
                val layout = MillenniumLayout(w, h, toast)
                assertEquals(original.sceneAnchor, layout.sceneAnchor)
                controls.arrange(layout)
                assertEquals(original.sceneAnchor, controls.scene)
                assertFalse(controls.model.overlaps(layout.observationDetails))
                controls.present(true)
                controls.frame(0L, true)
                assertEquals(pose, listOf(controls.yaw, controls.pitch, controls.zoom))
                assertEquals(4, controls.selected)
                assertFalse(controls.press(toast.x + .5, toast.bottom - .5, 0))
                assertFalse(controls.scroll(toast.x + .5, toast.bottom - .5, 1.0))
                if (layout.observationDeferred) {
                    assertNull(controls.visible)
                    assertTrue(controls.tasks.isEmpty() && controls.parts.isEmpty())
                    assertFalse(controls.actionable)
                    assertFalse(controls.key(GLFW_KEY_RIGHT_BRACKET))
                    assertFalse(controls.key(GLFW_KEY_LEFT_BRACKET))
                } else {
                    assertEquals(3, controls.tasks.size)
                    assertEquals(6, controls.parts.size)
                    assertTrue(controls.actionable)
                }
                if (layout.deferSheet) {
                    assertFalse(controls.key(GLFW_KEY_R))
                    assertFalse(controls.press(w * .5, h * .5, 0))
                } else {
                    for (box in controls.buttons + controls.title + controls.panel + controls.unavailableArea(layout))
                        assertFalse(box.overlaps(toast), "$w × $h: $box overlaps $toast")
                }
            }
        }
    }

    @Test
    fun listDepthAndKeyboardShareOneIdentityAcrossTabChangesResizeAndLostSurface() {
        var hit = 0
        var reads = 0
        val c = ObservationControls({}) { _, _ -> reads++; hit }
        fun click(box: WorkbenchArea) {
            val x = box.x + box.width * .5
            val y = box.y + box.height * .5
            assertTrue(c.press(x, y, 0))
            assertTrue(c.release(x, y, 0))
        }
        fun pose() = listOf(c.yaw, c.pitch, c.zoom)
        c.arrange(MillenniumLayout(320, 240))
        c.present(true)
        assertTrue(c.key(GLFW_KEY_PAGE_UP))
        val original = pose()
        assertFalse(c.key(GLFW_KEY_LEFT_BRACKET))
        c.selectPart(0)
        c.frame(0L, true)
        assertEquals(1, c.task)
        click(c.tasks[0])
        val ids = Geometry.LAYERS.map { "shell:${it.radius}" } + listOf("cage", "core")
        for ((index, id) in ids.withIndex()) {
            click(c.parts[index])
            assertEquals(id, c.selectedId)
            assertFalse(c.picked)
            hit = (index + 1) % ids.size
            click(c.model)
            assertEquals(ids[hit], c.selectedId)
            assertTrue(c.picked)
            assertEquals(0, c.task)
            assertTrue(c.key(GLFW_KEY_LEFT))
            assertEquals(index, c.selected)
            assertFalse(c.picked)
        }
        hit = ids.lastIndex
        click(c.model)
        assertEquals(ids.size + 1, reads)
        assertTrue(c.key(GLFW_KEY_RIGHT_BRACKET))
        assertEquals(1, c.task)
        assertTrue(c.key(GLFW_KEY_RIGHT_BRACKET))
        assertEquals(2, c.task)
        assertTrue(c.key(GLFW_KEY_RIGHT_BRACKET))
        assertEquals(0, c.task)
        assertTrue(c.key(GLFW_KEY_LEFT_BRACKET))
        assertEquals(2, c.task)
        // View is explanatory: the complete field is inert, even where a second set of tools used to be.
        val field = c.fields
        for (x in field.x until field.right step 7) {
            assertFalse(c.press(x + .5, field.bottom - 4.0, 0))
            assertFalse(c.scroll(x + .5, field.bottom - 4.0, 1.0))
        }
        val stale = c.buttons[3]
        assertTrue(c.press(stale.x + 1.0, stale.y + 1.0, 0))
        c.resize()
        assertNull(c.visible)
        assertFalse(c.release(stale.x + 1.0, stale.y + 1.0, 0))
        c.arrange(MillenniumLayout(720, 450))
        c.present(true)
        c.frame(1L, true)
        assertTrue(c.drawer && c.picked)
        assertEquals(c.presentedPanel, c.visible)
        assertEquals(2, c.task)
        assertEquals("core", c.selectedId)
        assertEquals(original, pose())
        click(c.buttons[3])
        assertTrue(c.zoom > original[2])
        click(c.buttons[2])
        assertEquals(original, pose())
        click(c.buttons[4])
        assertEquals(1f, c.zoom)
        c.present(false)
        assertFalse(c.picked)
        assertEquals("core", c.selectedId)
        for (cell in c.buttons.subList(2, 5)) assertFalse(c.press(cell.x + 1.0, cell.y + 1.0, 0))
        click(c.tasks[0])
        click(c.parts[0])
        assertEquals(ids[0], c.selectedId)
        assertEquals(ids.size + 1, reads)
    }

    @Test
    fun viewUsesShortGlassWithoutCreatingAnInvisiblePickLane() {
        var read = 0
        val c = ObservationControls({}) { _, _ -> read++; 0 }
        for ((w, h) in listOf(640 to 360, 320 to 240)) {
            c.leave()
            val frame = MillenniumLayout(w, h)
            c.arrange(frame)
            c.present(true)
            val scene = c.sceneFrame(0L, true, MillenniumOpsPage.OBSERVATION)
            assertEquals(frame.sceneAnchor, scene)
            fun click(a: WorkbenchArea) {
                val x = a.x + a.width * .5
                val y = a.y + a.height * .5
                assertTrue(c.press(x, y, GLFW_MOUSE_BUTTON_LEFT))
                assertTrue(c.release(x, y, GLFW_MOUSE_BUTTON_LEFT))
            }
            val expected = read + 1
            repeat(12) { c.key(GLFW_KEY_PAGE_UP) }
            c.cameraFrame(1_000_000L, true)
            assertEquals(4f, c.shownZoom)
            // The projection anchor is fixed independently of the available pointer canvas.
            click(c.model)
            val picked = listOf(c.selected, c.opticalTarget)
            assertTrue(c.key(GLFW_KEY_I))
            c.frame(1_000_000L, true)
            assertEquals(c.panel, c.visible)
            val pose = listOf(c.shownYaw, c.shownPitch, c.shownZoom)
            val tabs = c.tasks
            // A previous pane survives the reflow. Begin at Parameters in both windows.
            click(tabs[1])
            assertEquals(1, c.task)
            assertTrue(c.key(GLFW_KEY_RIGHT_BRACKET))
            c.frame(2_000_000L, true)
            assertEquals(2, c.task)
            val face = requireNotNull(c.visible)
            assertSame(tabs, c.tasks)
            assertTrue(face.contains(c.viewFields))
            assertTrue(tabs.all(face::contains))
            assertEquals(c.presentedPanel, face)
            assertTrue(face.height < c.panel.height && c.viewFields.height >= 48)
            assertEquals(scene, c.sceneFrame(2_000_000L, true, MillenniumOpsPage.OBSERVATION))
            val releasedX = face.x + .5
            val releasedY = face.bottom + .5
            assertTrue(c.panel.contains(releasedX, releasedY))
            assertFalse(c.press(releasedX, releasedY, GLFW_MOUSE_BUTTON_LEFT))
            assertFalse(c.scroll(releasedX, releasedY, 1.0))
            assertEquals(expected, read)
            click(c.tasks[0])
            c.frame(3_000_000L, true)
            assertSame(c.panel, c.visible)
            assertEquals(picked, listOf(c.selected, c.opticalTarget))
            assertEquals(pose, listOf(c.shownYaw, c.shownPitch, c.shownZoom))
        }
    }

    @Test
    fun radiusRulerUsesOneGeometryScaleRatherThanPerPartPercentages() {
        val radii = Geometry.LAYERS.map { it.radius } + listOf(Geometry.CAGE_RADIUS, Geometry.CORE_RADIUS)
        for ((top, bottom) in listOf(49 to 120, 80 to 300)) {
            val bound = radii.max()
            val marks = radii.map { observationRadiusMark(top, bottom, it, bound) }
            assertEquals(bottom, observationRadiusMark(top, bottom, 0f, bound))
            assertEquals(top, marks.first())
            assertTrue(marks.zipWithNext().all { (a, b) -> a < b })
            assertTrue(marks.all { it in top until bottom })
            assertTrue(abs(marks.last() - (bottom - (bottom - top) * Geometry.CORE_RADIUS / bound)) <= .5f)
        }
    }

    @Test
    fun reflowRebasesMovingLensesWithoutChangingSidesOrMovingTheInk() {
        val c = ObservationControls({ fail<Unit>() }) { _, _ -> fail<Int>() }
        fun frame(ms: Int) = c.frame(ms * 1_000_000L, false)
        fun reflow(width: Int, height: Int, time: Int) {
            c.resize()
            c.arrange(MillenniumLayout(width, height))
            c.present(true)
            frame(time)
            assertTrue(c.panel.contains(c.taskFocus))
            assertTrue(c.fields.contains(c.partFocus))
        }
        fun normalized() = (c.taskFocus.x - c.tasks.first().x).toDouble() /
            (c.tasks.last().right - c.tasks.first().x)
        c.arrange(MillenniumLayout(640, 480))
        c.present(true)
        c.selectPart(0)
        c.frame(1_000_000_000L, true)
        assertTrue(c.key(GLFW_KEY_LEFT_BRACKET))
        frame(1010)
        frame(1120)
        val progress = normalized()
        assertTrue(progress in 0.1..0.25)
        reflow(720, 450, 1120)
        assertEquals(progress, normalized(), .02)
        assertTrue(c.key(GLFW_KEY_RIGHT))
        frame(1130)
        frame(1240)
        assertTrue(c.partFocus.y in c.parts[0].y + 1 until c.parts[1].y)
        reflow(320, 240, 1240)
        assertEquals(c.parts[1], c.partFocus)
        assertTrue(c.key(GLFW_KEY_I))
        frame(1300)
        frame(1420)
        assertEquals(c.panel.right, c.visible!!.right)
        val inset = c.visible!!.x - c.panel.x
        assertTrue(inset in 1..8)
        reflow(640, 480, 1420)
        assertEquals(c.panel.right, c.visible!!.right)
        assertEquals(inset, c.visible!!.x - c.panel.x)
        assertEquals(1, c.selected)
        assertFalse(c.drawer)
    }

    @Test
    fun onlyTheShownMaskBlocksPicksAndWheelThroughBothDirectionsOfReversal() {
        for ((w, h) in listOf(320 to 240, 480 to 270, 640 to 480, 720 to 450))
            for (fraction in listOf(.32635, .5, .67365)) {
                val layout = MillenniumLayout(w, h)
                val c = ObservationControls({ fail<Unit>() }) { _, _ -> fail<Int>() }
                c.arrange(layout)
                c.present(true)
                fun draw(ms: Int) = c.frame((1000L + ms) * 1_000_000, false)
                // At wide sizes the inspector starts alongside the top toolbar; compare the
                // masking seam on a common row below the tools and tab capture, not above the canvas.
                fun commonRow() = maxOf(c.panel.y + 6, c.model.y + 2, c.tasks.last().bottom + 2).toDouble()
                fun checkClip() {
                    val clip = requireNotNull(c.visible)
                    assertTrue(clip.width in 1 until c.panel.width)
                    val y = commonRow()
                    assertTrue(y < minOf(c.model.bottom, clip.bottom))
                    val inside = if (layout.detailsOnRight) clip.x + .5 else clip.right - .5
                    val outside = if (layout.detailsOnRight) clip.x - .5 else clip.right + .5
                    assertFalse(c.press(inside, y, 0))
                    assertFalse(c.scroll(inside, y, 1.0))
                    assertFalse(c.press(outside, y, 0))
                    assertFalse(c.scroll(outside, y, 1.0))
                    assertTrue(c.press(c.model.right - .5, y, 0))
                    assertEquals(6, c.held)
                    c.cancelGesture()
                    for (tab in c.tasks) {
                        val x = if (layout.detailsOnRight) tab.right - .5 else tab.x + .5
                        if (!clip.contains(x, tab.y + .5)) continue
                        assertEquals(c.actionable && clip.contains(tab), c.press(x, tab.y + .5, 0))
                        c.cancelGesture()
                    }
                }
                assertTrue(c.key(GLFW_KEY_I))
                draw(0)
                val at = (190 * fraction).roundToInt()
                draw(at)
                checkClip()
                val opening = c.visible
                assertTrue(c.key(GLFW_KEY_ESCAPE))
                draw(at)
                assertEquals(opening, c.visible)
                checkClip()
                draw(at + 170)
                assertNull(c.visible)
                assertFalse(c.press(c.panel.x + 1.0, commonRow(), 0))
                assertTrue(c.press(c.model.right - .5, commonRow(), 0))
                c.cancelGesture()
                assertTrue(c.key(GLFW_KEY_I))
                draw(500)
                draw(760)
                assertEquals(c.panel, c.visible)
                assertTrue(c.key(GLFW_KEY_I))
                draw(800)
                val back = 800 + (170 * fraction).roundToInt()
                draw(back)
                checkClip()
                val closing = c.visible
                assertTrue(c.key(GLFW_KEY_I))
                draw(back)
                assertEquals(closing, c.visible)
                checkClip()
                draw(back + 190)
                assertEquals(c.panel, c.visible)
                assertSame(layout.observationModel, c.model)
            }
    }
    @Test
    fun precisionWheelUsesDistanceRatherThanAnEventCount() {
        fun zoom(vararg deltas: Double): Float {
            val c = ObservationControls({}) { _, _ -> fail<Int>() }
            c.arrange(MillenniumLayout(640, 480))
            c.present(true)
            for (d in deltas) c.scroll(396.0, 235.0, d)
            return c.zoom
        }
        val tenTenths = DoubleArray(10) { .1 }
        assertEquals(1.2f, zoom(*tenTenths), .000001f)
        assertEquals(zoom(1.0, 1.0, 1.0), zoom(3.0), .000001f)
        assertEquals(1f, zoom(.25, .75, -1.0), .000001f)
        assertEquals(4f, zoom(Double.MAX_VALUE))
        assertEquals(.75f, zoom(-Double.MAX_VALUE))
    }

    @Test
    fun leavingTheCanvasEvenByHalfATexelDisarmsTheClickButNotAnOrbit() {
        var reads = 0
        val c = ObservationControls({}) { _, _ -> reads++; 3 }
        c.arrange(MillenniumLayout(640, 360))
        c.present(true)
        val x = c.model.right - .25
        val y = c.model.y + c.model.height * .5
        val before = c.yaw
        assertTrue(c.press(x, y, 0))
        assertTrue(c.drag(x + .5, y, 0))
        assertTrue(c.release(x, y, 0))
        assertEquals(0, reads)
        assertEquals(before, c.yaw)
        assertTrue(c.press(x, y, 0))
        assertTrue(c.drag(x + .5, y, 0))
        assertTrue(c.release(x + 6, y, 0))
        assertNotEquals(before, c.yaw)
        assertEquals(0, reads)
        assertTrue(c.press(x, y, 0))
        assertTrue(c.release(x, y, 0))
        assertEquals(1, reads)
    }

    @Test
    fun catalogueAndContactUseDistinctChannelsOnEachActualSurfaceOnlyInObservation() {
        var hit = 0
        val c = ObservationControls({}) { _, _ -> hit }
        c.arrange(MillenniumLayout(640, 360))
        c.present(true)
        c.cameraFrame(0L, true, MillenniumOpsPage.OBSERVATION)
        val x = c.model.x + c.model.width * .5
        val y = c.model.y + c.model.height * .5
        val original = listOf(c.yaw, c.pitch, c.zoom)
        for (index in 0 until Geometry.LAYERS.size + 2) {
            c.selectPart(index)
            c.frame(0L, true)
            assertEquals(-index - 1, c.opticalTarget)
            assertEquals(-1, c.pickedLayer)
            hit = index
            assertTrue(c.press(x, y, 0))
            assertTrue(c.release(x, y, 0))
            assertEquals(index + 1, c.opticalTarget)
            assertEquals(index, c.pickedLayer)
            assertTrue(c.key(GLFW_KEY_RIGHT))
            assertEquals(-c.selected - 1, c.opticalTarget)
            assertEquals(original, listOf(c.yaw, c.pitch, c.zoom))
        }
        c.cameraFrame(1L, true, MillenniumOpsPage.OVERVIEW)
        assertEquals(0, c.opticalTarget)
    }

    @Test
    fun physicsPickAndCatalogueNeverShareTheShaderAccent() {
        var result = 5
        val c = ObservationControls({}) { _, _ -> result }
        c.arrange(MillenniumLayout(640, 480))
        c.present(true)
        fun click() {
            assertTrue(c.press(396.0, 235.0, 0))
            assertTrue(c.release(396.0, 235.0, 0))
        }
        assertEquals(-1, c.pickedLayer)
        click()
        assertEquals(5, c.pickedLayer)
        assertTrue(c.key(GLFW_KEY_I))
        assertEquals(5, c.pickedLayer)
        assertTrue(c.key(GLFW_KEY_LEFT))
        assertEquals(-1, c.pickedLayer)
        result = 0
        click()
        assertEquals(0, c.pickedLayer)
        result = -1
        click()
        assertEquals(-1, c.pickedLayer)
        result = 4
        click()
        c.present(false)
        assertEquals(-1, c.pickedLayer)
    }

    @Test
    fun pointerUpAtTheLastDrawnOrbitDoesNotRetireASecondDepthFrame() {
        var changes = 0
        val c = ObservationControls({ changes++ }) { _, _ -> fail<Int>() }
        c.arrange(MillenniumLayout(640, 480))
        c.present(true)
        val yaw = c.yaw
        val pitch = c.pitch
        assertTrue(c.press(396.0, 235.0, 0))
        assertTrue(c.drag(474.0, 235.0, 0))
        assertEquals(yaw + 78 * .013f, c.yaw, .000001f)
        assertEquals(pitch, c.pitch)
        c.present(true)
        assertTrue(c.release(474.0, 235.0, 0))
        assertEquals(1, changes)
        assertTrue(c.key(GLFW_KEY_R))
        assertEquals(yaw, c.yaw)
        assertEquals(pitch, c.pitch)
    }

    @Test
    fun precisionWheelStopsAtTheVisibleMaskAndRetainsUnitSteps() {
        val c = ObservationControls({}) { _, _ -> -1 }
        for ((w, h) in listOf(320 to 240, 480 to 270, 640 to 480, 720 to 450)) {
            val a = MillenniumLayout(w, h)
            c.arrange(a)
            c.present(true)
            c.key(GLFW_KEY_R)
            assertFalse(c.scroll(a.observationModel.x - .5, a.observationModel.y + 40.0, .25))
            assertTrue(c.key(GLFW_KEY_I))
            c.frame(0L, true)
            assertFalse(c.scroll(c.panel.x + 5.0, c.panel.y + 5.0, -.1))
            assertEquals(1f, c.zoom)
            val x = a.observationModel.x + a.observationModel.width / 2.0
            val y = a.observationModel.y + a.observationModel.height / 2.0
            repeat(3) { assertTrue(c.scroll(x, y, 1.0)) }
            assertEquals(1.728f, c.zoom, .000001f)
            assertTrue(c.scroll(x, y, -3.0))
            assertEquals(1f, c.zoom, .000001f)
            assertTrue(c.key(GLFW_KEY_ESCAPE))
        }
    }

    @Test
    fun draggingOffResetCannotRearmItButTheNextCleanPressStillWorks() {
        for ((w, h) in listOf(320 to 240, 480 to 270, 640 to 480, 720 to 450)) {
            val c = ObservationControls({}) { _, _ -> fail<Int>() }
            c.arrange(MillenniumLayout(w, h))
            c.present(true)
            assertTrue(c.key(GLFW_KEY_PAGE_UP))
            val reset = c.buttons[4]
            val x = reset.x + reset.width / 2.0
            val y = reset.y + reset.height / 2.0
            assertTrue(c.press(x, y, 0))
            assertTrue(c.drag(reset.right + 1.0, y, 0))
            assertFalse(c.release(x, y, 0))
            assertEquals(1.2f, c.zoom)
            assertTrue(c.press(x, y, 0))
            assertTrue(c.release(x, y, 0))
            assertEquals(1f, c.zoom)
        }
    }

    @Test
    fun aPausedOrReducedPreviewDoesNotCatchUpWhenItBecomesVisible() {
        val first = Optics.pose(0.0, Double.NaN, 105.25, false)
        assertEquals(105.25, first)
        val moving = Optics.pose(first, 105.25, 105.75, true)
        assertEquals(105.75, moving)
        val still = Optics.pose(moving, 105.75, 831.25, false)
        assertEquals(moving, still)
        assertEquals(still, Optics.pose(still, 831.25, 831.0, false))
        assertEquals(still + .125, Optics.pose(still, 831.25, 831.375, true))
    }

    @Test
    fun wheelBeforeRedrawAndUnavailableReadbackDoNotPretendToHitEmptySky() {
        var result = 4
        val c = ObservationControls({}) { _, _ -> result }
        val layout = MillenniumLayout(640, 480)
        c.arrange(layout)
        c.present(true)
        fun click() {
            assertTrue(c.press(396.0, 235.0, 0))
            assertTrue(c.release(396.0, 235.0, 0))
        }
        click()
        assertEquals(4, c.pickedLayer)
        assertTrue(c.scroll(396.0, 235.0, 1.0))
        result = Optics.UNAVAILABLE
        click()
        assertEquals(4, c.pickedLayer)
        c.resize()
        c.arrange(layout)
        assertEquals(4, c.pickedLayer, "the first new draw must already carry the previous selection")
        c.present(true)
        result = -1
        click()
        assertEquals(-1, c.pickedLayer)
        assertEquals("cage", c.selectedId)
    }

    @Test
    fun visibleCameraMovesBetweenWheelStopsAndRetargetsFromTheLastFrame() {
        for ((w, h) in listOf(320 to 240, 480 to 270, 640 to 480, 720 to 450)) {
            val c = ObservationControls({}) { _, _ -> 0 }
            c.arrange(MillenniumLayout(w, h))
            c.present(true)
            val x = c.model.x + c.model.width / 2.0
            val y = c.model.y + c.model.height / 2.0
            fun sample(ms: Int): Float {
                c.cameraFrame(ms * 1_000_000L, false)
                return c.shownZoom
            }
            assertEquals(1f, sample(0))
            assertTrue(c.scroll(x, y, 1.0))
            val first = sample(36)
            assertTrue(first > 1f && first < 1.2f)
            assertTrue(c.scroll(x, y, 2.0))
            assertEquals(first, sample(36), .000001f)
            val next = sample(88)
            assertTrue(next > first && next < 1.728f)
            assertTrue(c.scroll(x, y, -3.0))
            assertEquals(next, sample(88), .000001f)
            var previous = next
            for (ms in 104..480 step 16) {
                val z = sample(ms)
                assertTrue(z <= previous + .000001f && z >= .999999f, "zoom reverse at $ms: $previous to $z")
                previous = z
            }
            assertEquals(c.zoom, c.shownZoom)
            repeat(3) { c.scroll(x, y, 1.0) }
            c.cameraFrame(500_000_000L, true)
            assertEquals(1.728f, c.shownZoom, .000001f)
            assertEquals(0f, c.glint)
            assertEquals(c.zoom, sample(520))
        }
    }

    @Test
    fun resettingUsesTheShortArcAndADragTakesOverWithoutJumpingToHome() {
        val c = ObservationControls({}) { _, _ -> fail<Int>() }
        c.arrange(MillenniumLayout(640, 480))
        c.present(true)
        fun frame(ms: Long) = c.cameraFrame(ms * 1_000_000L, false)
        frame(0)
        assertTrue(c.press(396.0, 235.0, 0))
        assertTrue(c.release(856.0, 265.0, 0))
        frame(16)
        val initial = c.shownYaw
        assertEquals(c.yaw, initial)
        assertTrue(c.key(GLFW_KEY_R))
        frame(96)
        assertTrue(c.shownYaw > initial && c.shownYaw < initial + .31f)
        val partial = c.shownYaw
        val elevation = c.shownPitch
        assertTrue(c.press(396.0, 235.0, 0))
        frame(104)
        assertEquals(partial, c.shownYaw)
        assertEquals(elevation, c.shownPitch)
        assertTrue(c.drag(400.0, 231.0, 0))
        frame(112)
        assertEquals(partial + 4f * .013f, c.shownYaw)
        assertEquals(elevation - 4f * .013f, c.shownPitch)
        c.cancelGesture()
        frame(128)
        assertEquals(partial, c.shownYaw)
        assertEquals(elevation, c.shownPitch)
        assertTrue(c.key(GLFW_KEY_R))
        for (ms in 144L..560L step 16) frame(ms)
        assertEquals(.13f, c.shownYaw)
        assertEquals(.12f, c.shownPitch)
        assertEquals(0f, c.glint)
    }

    @Test
    fun scenePulseOnlyFollowsRealHitsAndNeverCatchesUpAfterPauseOrReducedMotion() {
        val c = ObservationControls({}) { _, _ -> 3 }
        c.arrange(MillenniumLayout(640, 480))
        c.present(true)
        fun sample(ms: Long, reduced: Boolean = false) = c.cameraFrame(ms * 1_000_000L, reduced)
        fun lock() {
            assertTrue(c.press(396.0, 235.0, 0))
            assertTrue(c.release(396.0, 235.0, 0))
            assertEquals(0f, c.wave)
        }
        sample(0)
        lock()
        sample(90)
        assertTrue(c.wave > 0f && c.wave < .2f)
        val partial = c.wave
        c.pause()
        sample(30000)
        assertEquals(partial, c.wave)
        lock()
        sample(30050)
        assertTrue(c.wave < partial)
        assertTrue(c.key(GLFW_KEY_LEFT))
        assertEquals(1f, c.wave)
        lock()
        sample(30100, true)
        sample(30116)
        assertEquals(1f, c.wave)
        assertEquals(3, c.pickedLayer)
        for (ms in 30132L..30916L step 16) sample(ms)
        assertEquals(1f, c.wave)
    }

    @Test
    fun idleCadenceKeepsItsPhaseWithoutRenderingABurstAfterSuspension() {
        for (rate in listOf(59, 60, 72, 120, 144, 165)) {
            var due = 0L
            var draws = 0
            for (frame in 0 until rate * 10) {
                val now = frame * 1_000_000_000L / rate
                if (now >= due) {
                    draws++
                    due = Optics.deadline(now, due)
                }
            }
            assertTrue(draws in 299..301, "$rate Hz caused $draws draws")
            assertEquals(60_033_333_333L, Optics.deadline(60_000_000_000L, due))
        }
    }

    @Test
    fun foregroundModelsFollowPresentationsWhileReadingPagesKeepTheirBudget() {
        for (rate in listOf(45, 59, 60, 90, 144)) {
            for (page in MillenniumOpsPage.entries) {
                var due = 0L
                var draws = 0
                repeat(rate * 10) { frame ->
                    val now = frame * 1_000_000_000L / rate
                    assertFalse(Optics.animationDue(now, due, page, true, 1, true))
                    assertFalse(Optics.animationDue(now, due, page, false, 2, false))
                    if (Optics.animationDue(now, due, page, true, 1, false)) {
                        draws++
                        due = Optics.deadline(now, due)
                    }
                }
                if (page == MillenniumOpsPage.OVERVIEW || page == MillenniumOpsPage.OBSERVATION)
                    assertEquals(rate * 10, draws)
                else assertTrue(draws in 299..301)
            }
        }
    }

    @Test
    fun pickedContactFollowsTheRotorAndNotTheCameraOrAStaleScreenPosition() {
        for (layer in 0..5) for (heading in listOf(0f, 90f, -90f, 180f)) {
            val radius = when (layer) {
                4 -> Geometry.CAGE_RADIUS
                5 -> Geometry.CORE_RADIUS
                else -> Geometry.LAYERS[layer].panels.first().center().length()
            }
            val a = Optics.view(.13f, .12f, heading)
            val b = Optics.view(-1.17f, .8f, heading)
            val eye = Optics.eye(a).normalize(radius)
            val clip = Optics.project(Matrix4f(), 1.4f, 1.5f).translate(0f, 0f, -Optics.DISTANCE).mul(a)
            val depth = clip.transformProject(Vector3f(eye)).z * .5f + .5f
            val point = Vector3f()
            assertEquals(layer, Optics.part(clip.invert(), 100, 60, 201, 121, depth, point))
            assertTrue(point.distance(eye) < .002f)
            val anchor = Optics.rotor(layer, heading, 246.25).transformInverse(point).normalize()
            val moved = Optics.rotor(layer, heading, 252.75).transform(Vector3f(anchor))
            assertEquals(1f, moved.length(), .00001f)
            assertTrue(moved.distance(eye.normalize()) < .12f)
            assertTrue(moved.distance(Optics.eye(b).normalize()) > .5f)
            if (layer == 5) assertTrue(moved.distance(eye) < .00001f)
            else assertTrue(moved.distance(eye) > .001f)
        }
    }

    @Test
    fun observationDepthRetiresOnlyWhenTheObservedInstallationChanges() {
        val observed = MillenniumObservationSite()
        val pos = BlockPos(10, 70, 20)
        val front = Direction.EAST
        val active = Installation(pos, front, 1L)
        val other = Installation(pos.north(512), front, 2L)
        val sites = listOf(active, other)
        assertTrue(observed.update(sites, pos, front))
        assertFalse(observed.update(sites, pos, front))
        assertFalse(observed.update(listOf(Installation(other.controller(), front, 3L), active), pos, front))
        assertFalse(observed.update(listOf(active), pos, front))
        assertSame(active, observed.visible)

        val replacement = Installation(pos, front, 4L)
        val changed = listOf(replacement, other)
        assertTrue(observed.update(changed, pos, front))
        assertSame(replacement, observed.visible)
        assertTrue(observed.update(changed, pos, Direction.NORTH))
        assertNull(observed.visible)
        assertTrue(observed.update(changed, other.controller(), front))
        assertSame(other, observed.visible)
        assertTrue(observed.update(emptyList(), other.controller(), front))
        assertNull(observed.visible)
        assertTrue(observed.update(changed, pos, front))
        observed.clear()
        assertNull(observed.visible)
        assertTrue(observed.update(changed, pos, front))
    }

    @Test
    fun routeLightRetainsSubMillisecondTimeAndStartsOnTheHandoffFrame() {
        val page = MillenniumOpsPage.OBSERVATION
        for (rate in listOf(60, 144, 240)) {
            val light = MillenniumRouteLight()
            light.sample(MillenniumOpsPage.OVERVIEW, -16_000_000L, false)
            light.sample(page, 0L, false)
            assertEquals(0f, light.phases[page.ordinal])
            var frame = 1L
            for (ms in listOf(150L, 300L, 430L, 860L)) {
                val now = ms * 1_000_000L
                while (frame * 1_000_000_000L / rate < now) {
                    light.sample(page, frame * 1_000_000_000L / rate, false)
                    frame++
                }
                light.sample(page, now, false)
                assertEquals(if (ms == 150L) .5f else 1f, light.weights[page.ordinal])
                assertEquals(ms / 860f, light.phases[page.ordinal])
            }
            assertFalse(light.sample(page, 900_000_000L, false))
        }
    }

    @Test
    fun everyPhysicalRouteTakesOverItsOwnLaneWithoutAJumpOrLateSweep() {
        val pages = MillenniumOpsPage.entries
        assertEquals(listOf("overview", "job", "resources", "io", "structure", "diagnostics", "control", "observation"),
            pages.map { it.key })
        for (source in pages) for (target in pages) if (source != target) {
            val focus = MillenniumRouteLight()
            fun frame(page: MillenniumOpsPage, ms: Long, reduced: Boolean = false) =
                focus.sample(page, ms * 1_000_000L, reduced)
            assertFalse(frame(MillenniumOpsPage.OVERVIEW, 0))
            assertTrue(focus.weights.all { it == 0f })
            if (source == MillenniumOpsPage.OVERVIEW) {
                frame(MillenniumOpsPage.JOB, 0)
                frame(source, 80)
            } else frame(source, 0)
            for (t in 100L..1200L step 20) frame(source, t)
            assertEquals(1f, focus.weights[source.ordinal])
            assertTrue(focus.phases.all { it == 1f })

            val atHandoff = focus.weights.copyOf()
            assertTrue(frame(target, 1216))
            assertArrayEquals(atHandoff, focus.weights)
            assertTrue(frame(target, 1316))
            assertTrue(focus.weights[target.ordinal] in .01f.. .5f)
            assertTrue(focus.weights[source.ordinal] in .5f.. .99f)
            assertEquals(1f, focus.weights.sum(), .00001f)
            for (t in 1336L..2216L step 20) frame(target, t)
            assertEquals(1f, focus.weights[target.ordinal])
            assertEquals(1f, focus.weights.sum())
            assertTrue(focus.phases.all { it == 1f })
            assertFalse(frame(target, 2232))
        }
    }

    @Test
    fun rapidPageReversalKeepsThePartLightingAlreadyOnScreenAndNeverRestartsAnActiveWave() {
        val f = MillenniumRouteLight()
        fun frame(page: MillenniumOpsPage, ms: Long, reduced: Boolean = false) =
            f.sample(page, ms * 1_000_000L, reduced)
        val job = MillenniumOpsPage.JOB
        val io = MillenniumOpsPage.IO
        val diag = MillenniumOpsPage.DIAGNOSTICS
        frame(job, 0)
        frame(job, 90)
        assertTrue(f.phases[job.ordinal] > 0f)
        val snapshot = f.weights.copyOf()
        frame(io, 105)
        assertArrayEquals(snapshot, f.weights)
        frame(io, 131)
        val intermediate = f.weights.copyOf()
        val advancing = f.phases[job.ordinal]
        assertTrue(intermediate[job.ordinal] > 0f && intermediate[io.ordinal] > 0f)
        frame(job, 147)
        assertArrayEquals(intermediate, f.weights)
        assertTrue(f.phases[job.ordinal] >= advancing)
        frame(diag, 170, true)
        assertEquals(1f, f.weights[diag.ordinal])
        assertEquals(1f, f.weights.sum())
        assertTrue(f.phases.all { it == 1f })
        assertFalse(frame(diag, 185))
    }

    @Test
    fun routeWaveTimeDoesNotCatchUpWhileTheModelIsHidden() {
        val f = MillenniumRouteLight()
        val control = MillenniumOpsPage.CONTROL
        f.sample(control, 0, false)
        f.sample(control, 100_000_000L, false)
        val pose = f.weights.copyOf()
        val phases = f.phases.copyOf()
        f.pause()
        assertFalse(f.sample(control, 20_000_000_000L, false))
        assertArrayEquals(pose, f.weights)
        assertArrayEquals(phases, f.phases)
        assertTrue(f.sample(control, 20_016_000_000L, false))
        assertTrue(f.phases[control.ordinal] > phases[control.ordinal])
    }
}
