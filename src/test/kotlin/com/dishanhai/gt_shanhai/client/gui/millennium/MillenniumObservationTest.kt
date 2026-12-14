package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.client.renderer.preview.MillenniumOptics as Optics
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumGeometry as Geometry
import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea
import org.joml.Matrix4f
import org.joml.Vector3f
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.lwjgl.glfw.GLFW.*
import kotlin.math.roundToInt
import kotlin.math.sqrt

class MillenniumObservationTest {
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
            val cells = c.buttons + c.title
            for ((i, a) in cells.withIndex()) {
                assertTrue(area.contains(a) && a.width >= 24 && a.height >= 20)
                // A two-row dock may overlay the old scene rectangle; it must not reframe it.
                assertTrue(frame.observationDock.contains(a))
                assertFalse(a.overlaps(c.detailArea()))
                assertTrue(frame.tools.contains(a))
                assertFalse(a.overlaps(frame.back) || a.overlaps(frame.sky))
                assertFalse(a.overlaps(WorkbenchArea(width - 160, 0, 160, 160)))
                assertFalse(cells.drop(i + 1).any(a::overlaps))
            }
            assertTrue(area.contains(scene) && area.contains(c.panel))
            assertSame(frame.content, scene)
            assertSame(frame.observationDetails, c.panel)
            assertFalse(c.detailArea().contains(scene.x + scene.width / 2.0, scene.y + scene.height / 2.0))
            assertTrue(c.title.width >= 62)
            assertTrue(c.buttons[5].width >= 46)
            assertEquals(6, c.buttons.size)
            val angles = listOf(c.yaw, c.pitch, c.zoom)
            assertTrue(c.key(GLFW_KEY_I))
            c.frame(0L, true)
            assertTrue(c.drawer)
            assertSame(scene, c.model)
            assertEquals(cells, c.buttons + c.title)
            assertFalse(c.press(c.panel.x + 1.0, c.panel.y + 1.0, 0))
            assertFalse(c.scroll(c.panel.x + 1.0, c.panel.y + 1.0, 1.0))
            assertTrue(c.key(GLFW_KEY_ESCAPE))
            c.frame(0L, true)
            assertEquals(angles, listOf(c.yaw, c.pitch, c.zoom))
            assertFalse(c.drawer)
            assertFalse(c.key(GLFW_KEY_ESCAPE))
            assertSame(scene, c.model)
            var hiddenOverlap: Pair<Double, Double>? = null
            val card = c.detailArea()
            for (x in maxOf(scene.x, card.x) until minOf(scene.right, card.right))
                for (y in maxOf(scene.y, card.y) until minOf(scene.bottom, card.bottom))
                    if (hiddenOverlap == null && !frame.modelBlocked(x + .5, y + .5)) hiddenOverlap = x + .5 to y + .5
            hiddenOverlap?.let { (x, y) ->
                assertTrue(c.press(x, y, 0))
                c.cancelGesture()
            }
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
            assertSame(frame.content, c.model)
            for (cell in frame.tabs + frame.sky + frame.back + c.title) {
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
            assertSame(layout.content, c.model)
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
    fun inspectorExcludesDefaultProjectedCoreAndToastAndKeepsEveryActionReachable() {
        val c = ObservationControls({ fail<Unit>() }) { _, _ -> fail<Int>() }
        for (width in listOf(320, 321, 329, 330, 350, 419, 420, 428, 465, 480, 524, 525, 559, 560, 640, 720, 960, 1440))
            for (height in listOf(240, 270, 280, 339, 340, 379, 420, 450, 480, 531, 720, 900)) {
                val frame = MillenniumLayout(width, height)
                c.arrange(frame)
                val panel = c.panel
                assertFalse(panel.overlaps(WorkbenchArea(width - 160, 0, 160, 160)))
                assertFalse(panel.overlaps(frame.navigation) || panel.overlaps(frame.observationDock))
                val fallback = c.unavailableArea(frame)
                assertTrue(c.model.contains(fallback) && fallback.width >= 146 && fallback.height >= 24,
                    "$width × $height: status clipped at $fallback")
                for (obstacle in listOf(panel, frame.bar, frame.navigation, frame.returnOrigin,
                    frame.observationDock, WorkbenchArea(width - 160, 0, 160, 160)))
                    assertFalse(fallback.overlaps(obstacle), "$width × $height: $fallback overlaps $obstacle")
                for (cells in listOf(c.tasks, c.parts, c.viewButtons)) for ((i, cell) in cells.withIndex()) {
                    assertTrue(panel.contains(cell) && cell.width >= 24 && cell.height >= 20,
                        "$width × $height: $panel -> $cell")
                    assertFalse(cells.drop(i + 1).any(cell::overlaps))
                    if (cells !== c.tasks) assertTrue(c.fields.contains(cell))
                }
                val gui = c.model
                val texW = minOf(2 * width + 1, Optics.maxEdge(width, height))
                val texH = (texW.toDouble() * height / width).roundToInt()
                val viewport = Optics.viewport(gui, width, height, texW, texH)
                val projection = Optics.project(Matrix4f(), viewport.width.toFloat() / viewport.height, 1f)
                val radius = Geometry.CORE_RADIUS
                val near = sqrt(Optics.DISTANCE * Optics.DISTANCE - radius * radius)
                val r = .5 * viewport.width * projection.m00() * radius / near * width / texW
                val x = (viewport.x + .5 * viewport.width) * width / texW
                assertTrue(panel.right <= x - r || panel.x >= x + r,
                    "$width × $height: panel $panel intersects projected core $x ± $r")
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
        val stale = c.viewButtons[1]
        assertTrue(c.press(stale.x + 1.0, stale.y + 1.0, 0))
        c.resize()
        assertNull(c.visible)
        assertFalse(c.release(stale.x + 1.0, stale.y + 1.0, 0))
        c.arrange(MillenniumLayout(720, 450))
        c.present(true)
        c.frame(1L, true)
        assertTrue(c.drawer && c.picked)
        assertEquals(c.panel, c.visible)
        assertEquals(2, c.task)
        assertEquals("core", c.selectedId)
        assertEquals(original, pose())
        click(c.viewButtons[1])
        assertTrue(c.zoom > original[2])
        click(c.viewButtons[0])
        assertEquals(original, pose())
        click(c.viewButtons[2])
        assertEquals(1f, c.zoom)
        c.present(false)
        assertFalse(c.picked)
        assertEquals("core", c.selectedId)
        for (cell in c.viewButtons) assertFalse(c.press(cell.x + 1.0, cell.y + 1.0, 0))
        click(c.tasks[0])
        click(c.parts[0])
        assertEquals(ids[0], c.selectedId)
        assertEquals(ids.size + 1, reads)
    }

    @Test
    fun reflowRebasesMovingLensesAndKeepsTheRevealedFractionAcrossSides() {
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
        assertEquals(c.panel.x, c.visible!!.x)
        val fraction = c.visible!!.width.toDouble() / c.panel.width
        reflow(640, 480, 1420)
        assertEquals(c.panel.right, c.visible!!.right)
        assertEquals(fraction, c.visible!!.width.toDouble() / c.panel.width, .02)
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
                fun checkClip() {
                    val clip = requireNotNull(c.visible)
                    assertTrue(clip.width in 1 until c.panel.width)
                    val y = clip.y + 6.0
                    val inside = if (layout.detailsOnRight) clip.x + .5 else clip.right - .5
                    val outside = if (layout.detailsOnRight) clip.x - .5 else clip.right + .5
                    assertFalse(c.press(inside, y, 0))
                    assertFalse(c.scroll(inside, y, 1.0))
                    assertTrue(c.press(outside, y, 0))
                    assertEquals(6, c.held)
                    c.cancelGesture()
                    for (tab in c.tasks) {
                        val x = if (layout.detailsOnRight) tab.right - .5 else tab.x + .5
                        if (!clip.contains(x, tab.y + .5)) continue
                        assertEquals(c.drawer && clip.contains(tab), c.press(x, tab.y + .5, 0))
                        c.cancelGesture()
                    }
                }
                assertTrue(c.key(GLFW_KEY_I))
                draw(0)
                val at = (260 * fraction).roundToInt()
                draw(at)
                checkClip()
                val opening = c.visible
                assertTrue(c.key(GLFW_KEY_ESCAPE))
                draw(at)
                assertEquals(opening, c.visible)
                checkClip()
                draw(at + 240)
                assertNull(c.visible)
                assertTrue(c.press(c.panel.x + 1.0, c.panel.y + 6.0, 0))
                c.cancelGesture()
                assertTrue(c.key(GLFW_KEY_I))
                draw(500)
                draw(760)
                assertEquals(c.panel, c.visible)
                assertTrue(c.key(GLFW_KEY_I))
                draw(800)
                val back = 800 + (240 * fraction).roundToInt()
                draw(back)
                checkClip()
                val closing = c.visible
                assertTrue(c.key(GLFW_KEY_I))
                draw(back)
                assertEquals(closing, c.visible)
                checkClip()
                draw(back + 260)
                assertEquals(c.panel, c.visible)
                assertSame(layout.content, c.model)
            }
    }
}
