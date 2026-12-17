package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalViewport
import com.dishanhai.gt_shanhai.client.renderer.preview.MillenniumOptics as Optics
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumGeometry as Geometry
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumRing
import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea
import org.joml.Matrix4f
import org.joml.Vector3f
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import kotlin.math.roundToInt
import kotlin.math.sqrt

class MillenniumRasterTest {
    @Test
    fun skyDoesNotBuyItsCoverageByUndersamplingTheMachine() {
        fun check(pw: Int, ph: Int, gw: Int, gh: Int, area: WorkbenchArea, previous: Int, expected: WorkbenchArea? = null) {
            val cap = Optics.maxEdge(pw, ph)
            val scale = Optics.rasterScale(pw, ph, 2)
            val w = (pw * scale).toInt()
            val h = (ph * scale).toInt()
            assertTrue(w <= pw && h <= ph && maxOf(w, h) <= cap)
            val model = Optics.viewport(area, gw, gh, w, h)
            assertTrue(WorkbenchArea(0, 0, w, h).contains(model))
            assertTrue(minOf(model.width, model.height) >= previous)
            if (expected != null) assertEquals(expected, model)
        }
        val wide = WorkbenchArea(164, 34, 464, 402)
        val narrow = WorkbenchArea(48, 24, 266, 174)
        check(1280, 960, 640, 480, wide, 804, WorkbenchArea(328, 88, 928, 804))
        check(1280, 960, 320, 240, narrow, 696, WorkbenchArea(192, 168, 1064, 696))
        check(640, 480, 320, 240, narrow, 306, WorkbenchArea(96, 84, 532, 348))
        check(320, 240, 320, 240, narrow, 153, WorkbenchArea(48, 42, 266, 174))
        check(1440, 900, 720, 450, WorkbenchArea(164, 34, 544, 372), 512)
        check(1920, 1080, 480, 270, WorkbenchArea(48, 24, 426, 204), 414)
        check(2560, 1600, 640, 400, WorkbenchArea(95, 72, 370, 248), 992,
            WorkbenchArea(380, 320, 1480, 992))
        check(1280, 1280, 320, 320, WorkbenchArea(48, 24, 266, 254), 847)
        check(1280, 1408, 320, 352, WorkbenchArea(48, 24, 266, 286), 956)
    }

    @Test
    fun sharpTierKeepsNativePixelsAtAllGuiScalesAndBoundsOversizedWindows() {
        for ((w, h) in listOf(719 to 451, 1280 to 960, 1365 to 767, 1440 to 900, 1920 to 1080, 1080 to 1920,
            2560 to 1440, 2560 to 1600, 1600 to 2560, 1920 to 1920, 2048 to 2048))
            assertEquals(1.0, Optics.rasterScale(w, h, 2), "native ${w}x$h")
        for ((w, h) in listOf(2560 to 1660, 3840 to 2160, 2160 to 3840, 5120 to 1440, 2304 to 2304)) {
            var previous = 0
            for (quality in 0..2) {
                val scale = Optics.rasterScale(w, h, quality)
                val rw = (w * scale).toInt()
                val rh = (h * scale).toInt()
                val cap = when (quality) {
                    0 -> 768 * 768
                    1 -> 1_048_576
                    else -> 4_194_304
                }
                assertTrue(maxOf(rw, rh) <= 3072)
                assertTrue(rw < w && rh < h && rw * rh <= cap && rw * rh > previous)
                assertEquals(w.toDouble() / h, rw.toDouble() / rh, .011, "aspect ${w}x$h tier $quality")
                previous = rw * rh
            }
        }
    }

    @Test
    fun exactFullFrameTexelEntersTheLocalProjectionOnceAndSkyNeverPicks() {
        for (scale in listOf(2, 4)) {
            val area = if (scale == 2) WorkbenchArea(164, 34, 464, 402) else WorkbenchArea(48, 24, 266, 174)
            val model = Optics.viewport(area, 1280 / scale, 960 / scale, 1040, 780)
            val x = Optics.pixel(area.x + area.width * .5, 0, 1280 / scale, scale.toDouble(), 1040, false)
            val y = Optics.pixel(area.y + area.height * .5, 0, 960 / scale, scale.toDouble(), 780, true)
            val localX = x - model.x
            val localY = y - model.y
            assertEquals(model.width * .5, localX + .5, .5)
            assertEquals(model.height * .5, localY + .5, .5)
            for (zoom in listOf(.75f, 1f, 1.728f, 4f)) {
                val clip = Optics.project(Matrix4f(), model.width.toFloat() / model.height, zoom)
                    .translate(0f, 0f, -Optics.DISTANCE)
                val inverse = Matrix4f(clip).invert()
                val star = clip.transformProject(Vector3f(0f, 0f, Geometry.CORE_RADIUS))
                val depth = ((star.z * .5f + .5f) * 16_777_215).roundToInt() / 16_777_215f
                assertEquals(5, Optics.part(inverse, localX, localY, model.width, model.height, depth))
                assertNotEquals(5, Optics.part(inverse, x, y, model.width, model.height, depth))
                assertEquals(-1, Optics.part(inverse, localX, localY, model.width, model.height, 1f))
            }
        }
    }

    @Test
    fun extendingTheFrustumPreservesEveryPositionDepthAndPickAtAllQualityLevels() {
        val sizes = listOf(320 to 240, 480 to 270, 640 to 480, 720 to 450, 320 to 540, 1280 to 720)
        var beyondContent = false
        val full = Matrix4f()
        for ((gw, gh) in sizes) for (quality in 0..2) {
            val area = MillenniumLayout(gw, gh).content
            val cap = Optics.maxEdge(gw, gh, quality)
            val density = TerminalViewport.rasterDensity(gw, gh, gw, gh, 2 * gw + 1, 2 * gh + 1, cap)
            val w = (gw * density).roundToInt()
            val h = (gh * density).roundToInt()
            assertTrue(maxOf(w, h) <= cap)
            assertTrue(Optics.maxEdge(gw, gh, 0) < Optics.maxEdge(gw, gh, 1))
            assertTrue(Optics.maxEdge(gw, gh, 1) < Optics.maxEdge(gw, gh, 2))
            val model = Optics.viewport(area, gw, gh, w, h)
            for (zoom in listOf(.75f, 1f, 2.48832f, 4f)) {
                val local = Optics.project(Matrix4f(), model.width.toFloat() / model.height, zoom)
                Optics.fullFrame(full, model, w, h, zoom)
                val localInverse = Matrix4f(local).translate(0f, 0f, -Optics.DISTANCE).invert()
                val inverse = Matrix4f(full).translate(0f, 0f, -Optics.DISTANCE).invert()
                for (layer in Geometry.LAYERS) for (panel in layer.panels) {
                    val v = panel.center().sub(0f, 0f, Optics.DISTANCE)
                    val a = local.transformProject(Vector3f(v))
                    val b = full.transformProject(v)
                    val x = (1f + b.x) * .5f * w
                    val y = (1f + b.y) * .5f * h
                    assertEquals(model.x + (1f + a.x) * .5f * model.width, x, .001f)
                    assertEquals(model.y + (1f + a.y) * .5f * model.height, y, .001f)
                    assertEquals(a.z, b.z, .000001f)
                    if (x in 0f..<w.toFloat() && y in 0f..<h.toFloat() &&
                        !model.contains(x.toDouble(), y.toDouble())) beyondContent = true
                }
                // Inverse projection uses the actual full target texel, not one cropped to content.
                val cx = model.width / 2
                val cy = model.height / 2
                val dx = ((2 * cx + 1f) / model.width - 1f) / local.m00()
                val dy = ((2 * cy + 1f) / model.height - 1f) / local.m11()
                val slope = dx * dx + dy * dy
                val rr = Geometry.CORE_RADIUS * Geometry.CORE_RADIUS
                val d = Optics.DISTANCE
                val distance = (d - sqrt(rr - slope * (d * d - rr))) / (1f + slope)
                val z = full.transformProject(Vector3f(dx * distance, dy * distance, -distance)).z
                val depth = ((z * .5f + .5f) * 16_777_215).roundToInt() / 16_777_215f
                val expected = Optics.part(localInverse, cx, cy, model.width, model.height, depth)
                assertEquals(5, expected)
                assertEquals(expected, Optics.part(inverse, model.x + cx, model.y + cy, w, h, depth))
                assertEquals(-1, Optics.part(inverse, model.x + cx, model.y + cy, w, h, 1f))
            }
        }
        assertTrue(beyondContent)
    }

    @Test
    fun equatorialRingFitsAtResetAndNeverAliasesAnInspectablePart() {
        val points = (MillenniumRing.STATION + MillenniumRing.ROTOR).flatMap { it.top() }
        for (aspect in listOf(754f / 654, 865f / 566, 1f, 266f / 414)) {
            val clip = Optics.project(Matrix4f(), aspect, 1f)
            for (pitch in listOf(.12f, 1.15f, -1.15f, 1.52f)) {
                val view = Optics.view(.13f, pitch, 0f)
                val eye = Optics.eye(view)
                val transform = Matrix4f(clip).mul(view.translate(-eye.x, -eye.y, -eye.z))
                val v = Vector3f()
                for (point in points) {
                    assertEquals(-1, Optics.partAtRadius(point.length()))
                    transform.transformProject(v.set(point))
                    assertTrue(v.x in -1f..1f && v.y in -1f..1f && v.z in -1f..1f)
                }
            }
        }
    }
}
