package com.dishanhai.gt_shanhai.client.gui.heliolift

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class HelioliftModelViewportTest {
    @Test fun movingDrawerUsesOnlyTheTwoNativeTargetSizes() {
        for ((height, scale, pixels) in listOf(Triple(400, 4, 1212), Triple(360, 3, 789))) {
            val desk = HelioliftDesk(640, height)
            val widths = mutableListOf<Int>()
            for (step in (200 downTo 0) + (1..200)) {
                desk.positionInspector(step / 200f)
                val model = requireNotNull(desk.modelViewport())
                val w = (model.split - model.viewportX) * scale
                if (widths.lastOrNull() != w) widths.add(w)
                assertEquals(pixels, (model.dock - model.head) * scale)
                if (desk.split == desk.panelX || desk.split == desk.width) assertSame(desk, model)
            }
            assertEquals(listOf(354 * scale, 528 * scale, 354 * scale), widths)
        }
    }

    @Test fun reversalsPreserveTheMovingCentreAndLeaveControlsAlone() {
        for ((width, height) in listOf(320 to 174, 320 to 360, 430 to 245, 560 to 300, 643 to 383, 961 to 501))
            for (slim in listOf(false, true)) {
                val desk = HelioliftDesk(width, height, slim)
                val start = desk.viewportX
                val span = desk.split - start
                val tool = desk.toolStart(1)
                var saved: HelioliftDesk? = null
                for (step in (1..80) + (79 downTo 10) + (11..99)) {
                    desk.positionInspector(step / 100f)
                    val split = desk.split
                    val model = requireNotNull(desk.modelViewport())
                    if (saved == null) saved = model else assertSame(saved, model)
                    assertEquals(desk.cx, model.cx)
                    assertEquals(desk.cy, model.cy)
                    assertEquals(span, model.split - model.viewportX)
                    assertTrue(model.viewportX >= start && model.split <= split)
                    assertTrue(model.inScene(model.cx.toDouble(), model.cy.toDouble()))
                    assertFalse(model.inScene(model.split.toDouble(), model.cy.toDouble()))
                    assertEquals(start, desk.viewportX)
                    assertEquals(split, desk.split)
                    assertEquals(tool, desk.toolStart(1))
                    assertTrue(desk.inReadout(split.toDouble(), desk.body.toDouble()))
                }
            }
    }

    @Test fun defaultLensAndBeamPickingFollowTheTranslatedViewport() {
        val camera = HelioliftCamera()
        val desk = HelioliftDesk(640, 400)
        fun projected(d: HelioliftDesk): Pair<Double, Double> {
            val w = d.split - d.viewportX
            val h = d.dock - d.head
            val lens = HelioliftLens()
            lens.update(w * 4, h * 4, HelioliftLens.View.OVERVIEW, HelioliftLens.Spectrum.G, camera)
            val axis = HelioliftProjection.axis(lens, HelioliftProjection.outlet(6, 0), 1.061, .5)
            val x = axis.x * w
            val y = axis.y * h
            assertEquals(0, HelioliftBeamPicker.nearest(lens, 6, 1, w, h, x.toInt(), y.toInt(), 3))
            return d.viewportX + x.toDouble() to d.head + y.toDouble()
        }
        for (step in 0..100) {
            desk.positionInspector(step / 100f)
            val expected = projected(desk)
            val actual = projected(requireNotNull(desk.modelViewport()))
            assertEquals(expected.first, actual.first, .501)
            assertEquals(expected.second, actual.second, .001)
        }
    }

    @Test fun tinyWindowsCannotCreateAnEmptyTargetAndRecoverWhenTheDrawerCloses() {
        val short = HelioliftDesk(320, 60)
        val narrow = HelioliftDesk(180, 174)
        for (open in listOf(1f, .5f, 0f)) {
            short.positionInspector(open)
            assertNull(short.modelViewport())
        }
        assertNull(narrow.modelViewport())
        narrow.positionInspector(0f)
        assertSame(narrow, narrow.modelViewport())
        narrow.positionInspector(1f)
        assertNull(narrow.modelViewport())
    }
}
