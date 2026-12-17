package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.client.gui.millennium.MillenniumOpsPage.*
import com.dishanhai.gt_shanhai.client.gui.millennium.MillenniumWorkView.*
import com.dishanhai.gt_shanhai.client.renderer.preview.MillenniumOptics
import org.joml.Matrix4f
import org.joml.Vector3f
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import kotlin.math.cos
import kotlin.math.sin

class MillenniumWorkMotionTest {
    private fun ms(t: Int) = (1000L + t) * 1_000_000L

    @Test fun modelToolsLeaveRoomForReadingsAndNeverShareAHitTarget() {
        for ((w, h) in listOf(320 to 240, 427 to 240, 480 to 270, 560 to 330, 640 to 400, 900 to 500, 1280 to 800)) {
            for (small in listOf(false, true)) for (rail in listOf(false, true)) {
                val a = MillenniumLayout(w, h, windowed = small, railFolded = rail)
                val metrics = MillenniumWorkHome.kpis(a.overviewKpis)
                for (upgrade in listOf(false, true)) for (grade in 0..6) {
                    val area = if (upgrade) MillenniumStageLayout(a).model else a.overviewModel
                    val strip = MillenniumCameraStrip(area, !a.sideBySide, grade, upgrade)
                    assertTrue(strip.side in 16..20)
                    assertTrue(area.contains(strip.tools) && area.contains(strip.zoom))
                    assertTrue(strip.tools.right + 4 <= strip.zoom.x)
                    assertTrue(strip.zoom.width >= 2 * strip.side)
                    assertEquals(strip.group * strip.side, strip.tools.width)
                    assertFalse(strip.parts && upgrade)
                    if (!upgrade) {
                        for (box in metrics + a.overviewInfo + a.taskBar) {
                            assertFalse(box.overlaps(strip.tools) || box.overlaps(strip.zoom))
                        }
                    }
                }
            }
        }
    }

    @Test fun scaleSixDropsThePercentageBeforeAnyOfTheFourShellSelectors() {
        val a = MillenniumLayout(427, 240)
        for (grade in 4..6) {
            val strip = MillenniumCameraStrip(a.overviewModel, !a.sideBySide, grade, false)
            assertTrue(strip.parts && strip.observe)
            assertEquals(9, strip.group)
            assertEquals(0, strip.percent)
            assertEquals(3 * strip.side, strip.zoom.width)
        }
    }

    @Test fun scaleFourKeepsTwoLinesOfStatusWithoutStretchingToTheDock() {
        val a = MillenniumLayout(640, 400)
        val cards = MillenniumWorkHome(a.overviewInfo, BooleanArray(3))
        val strip = MillenniumCameraStrip(a.overviewModel, !a.sideBySide, 5, false)
        assertTrue(strip.parts && strip.observe && strip.percent > 0)
        assertTrue(strip.side in 16..18)
        assertTrue(cards.head in 16..19)
        assertTrue(cards.groups[0].height - cards.head >= 90)
        assertTrue(cards.groups.drop(1).all { it.height - cards.head in 44..58 })
        assertTrue(cards.groups.last().bottom + 20 <= a.overviewInfo.bottom)
        assertTrue(MillenniumWorkHome.kpis(a.overviewKpis).all { it.width >= 104 && it.height >= 25 })
    }

    @Test fun readingsRevealInOrderWithBothColumnsFullyLegibleAtTheEnd() {
        for (row in 0..7) {
            assertEquals(0f, millenniumReadingInk(0f, row))
            assertEquals(1f, millenniumReadingInk(1f, row), .00001f)
            if (row > 0) assertTrue(millenniumReadingInk(.5f, row - 1) > millenniumReadingInk(.5f, row))
        }
    }

    @Test fun serviceClocksIgnorePollingAndSnapWithoutReplayingWhenMotionReturns() {
        val m = MillenniumWorkMotion()
        val views = mutableSetOf<MillenniumWorkView>()
        var start = 0
        for (page in MillenniumOpsPage.entries) for (tab in 0..4) {
            val view = millenniumWorkView(page, tab) ?: continue
            views.add(view)
            m.frame(page, view, 0, ms(start), false, false)
            assertEquals(0f, m.reveal())
            m.frame(page, view, 0, ms(start + 171), false, true)
            assertTrue(m.reveal() > 0f && m.reveal() < 1f)
            m.frame(page, view, 0, ms(start + 192), false, false)
            assertTrue(m.reveal() > 0f)
            m.frame(page, view, 0, ms(start + 195), true, true)
            assertNull(m.highlight(180))
            m.frame(page, view, 0, ms(start + 202), false, false)
            assertEquals(1f, m.reveal(19))
            start += 300
        }
        assertEquals(MillenniumWorkView.entries.toSet(), views)
    }

    @Test fun facesGrowOutFromTheControllerWhileControlPairsAdvanceTogether() {
        val m = MillenniumWorkMotion()
        m.frame(IO, LIVE_FACE, 0, ms(0), false, false)
        m.frame(IO, LIVE_FACE, 0, ms(152), false, false)
        assertTrue(m.reveal(4) > m.reveal(1) && m.reveal(1) > m.reveal(0))
        assertEquals(m.reveal(0), m.reveal(8))
        m.frame(IO, LIVE_FACE, 1, ms(160), false, false)
        assertEquals(0f, m.reveal(4))
        m.frame(CONTROL, MACHINE_COMMANDS, 0, ms(180), false, false)
        m.frame(CONTROL, MACHINE_COMMANDS, 0, ms(318), false, false)
        assertEquals(m.reveal(0), m.reveal(1))
        assertTrue(m.reveal(1) > m.reveal(2))
        m.leave()
        m.frame(CONTROL, MACHINE_COMMANDS, 0, ms(333), false, false)
        assertEquals(0f, m.reveal())
    }

    @Test fun paidBatchReflectionCannotRunAheadOrContinueAfterStopping() {
        val m = MillenniumWorkMotion()
        for (t in 0..4500 step 16) {
            m.frame(JOB, BATCH_TIMELINE, 0, ms(t), false, true)
            assertNull(m.highlight(0))
            m.highlight(136)?.let { assertTrue(it in 0 until 136) }
        }
        assertNotNull(m.highlight(136))
        m.frame(JOB, BATCH_TIMELINE, 0, ms(4502), false, false)
        assertNull(m.highlight(136))
    }

    @Test fun interruptedFoldsKeepThreeNonOverlappingHeadersAndRespectResizing() {
        for ((w, h) in listOf(320 to 240, 480 to 270, 640 to 400, 960 to 540)) {
            val area = MillenniumLayout(w, h).overviewInfo
            val cards = MillenniumHomeMotion()
            val folded = BooleanArray(3)
            var home = MillenniumWorkHome(area, folded)
            cards.frame(area, home, ms(0), false)
            for (t in 1..900 step 8) {
                if (t in listOf(1, 65, 113, 193, 337, 465, 529)) {
                    val i = (t / 8) % 3
                    folded[i] = !folded[i]
                    home = MillenniumWorkHome(area, folded)
                }
                cards.frame(area, home, ms(t), false)
                val boxes = List(3, cards::card)
                assertTrue(boxes.all { area.contains(it) && it.height >= home.head })
                assertTrue(boxes.zipWithNext().all { (a, b) -> a.bottom + home.gap == b.y })
            }
            assertEquals(home.groups, List(3, cards::card))
            folded[0] = !folded[0]
            cards.frame(area, MillenniumWorkHome(area, folded), ms(901), false)
            assertTrue(cards.moving(0))
            val resized = area.copy(width = area.width + 12)
            val next = MillenniumWorkHome(resized, folded)
            cards.frame(resized, next, ms(919), false)
            assertEquals(next.groups, List(3, cards::card))
            assertFalse(cards.moving(0))
            cards.frame(area, home, ms(938), true)
            assertEquals(home.groups, List(3, cards::card))
        }
    }

    @Test fun wheelRetargetsFromTheDisplayedValueAndDragOwnsAnInterruptedReset() {
        val c = MillenniumBenchCamera()
        val initial = c.pose(ms(0), false, 5)
        c.magnify(1.0)
        c.magnify(1.0)
        val middle = c.pose(ms(73), false, 5)
        assertTrue(middle.zoom > initial.zoom && c.zoom < 1.32f)
        c.magnify(-1.0)
        assertEquals(middle.zoom, c.pose(ms(73), false, 5).zoom, .0001f)
        c.pose(ms(260), false, 5)
        assertEquals(1.22f, c.zoom, .0001f)
        c.begin(20.0, 20.0)
        c.drag(105.0, 47.0)
        c.finish(false)
        val manual = c.pose(ms(264), false, 5)
        c.reset()
        val returning = c.pose(ms(366), false, 5)
        assertTrue(returning.yaw > initial.yaw && returning.yaw < manual.yaw)
        c.begin(80.0, 80.0)
        c.drag(100.0, 95.0)
        assertEquals(returning.yaw + .24f, c.pose(ms(500), false, 5).yaw, .0001f)
        c.finish(true)
        assertEquals(returning, c.pose(ms(600), false, 5))
        c.focus(6)
        val approaching = c.pose(ms(680), false, 5)
        assertTrue(approaching.zoom < c.pose(ms(890), false, 5).zoom)
        c.focus(0)
        assertEquals(initial, c.pose(ms(895), true, 5))
        assertEquals(initial, c.pose(ms(920), false, 5))
    }

    @Test fun fullyDeployedRadiatorsClearTheReadoutAtTheDefaultBenchAngle() {
        val camera = MillenniumBenchCamera().pose(ms(0), true, 5)
        for ((w, h) in listOf(320 to 240, 640 to 400, 960 to 540)) {
            val area = MillenniumLayout(w, h).overviewModel
            val projection = MillenniumOptics.project(Matrix4f(), area.width.toFloat() / area.height,
                area.previewZoom(camera.zoom)).translate(0f, 0f, -MillenniumOptics.DISTANCE)
                .mul(MillenniumOptics.view(camera.yaw, camera.pitch, 0f))
            // Envelope of the central radiator leaf, rounded outward to include its beam.
            for (angle in 17..68 step 3) for (azimuth in 0..355 step 5) {
                val tilt = Math.toRadians(angle.toDouble())
                val az = Math.toRadians(azimuth.toDouble())
                val reach = 150 + 34 * cos(tilt)
                for (sign in listOf(-1, 1)) {
                    val p = Vector3f((reach * cos(az)).toFloat(), (sign * (3 + 34 * sin(tilt))).toFloat(),
                        (reach * sin(az)).toFloat())
                    projection.transformProject(p)
                    assertTrue(p.y in -0.94f..0.94f && p.x in -0.94f..0.94f, "$w × $h, $p")
                }
            }
        }
    }
}
