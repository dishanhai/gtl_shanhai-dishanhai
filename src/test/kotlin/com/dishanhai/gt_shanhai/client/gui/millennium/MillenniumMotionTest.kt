package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class MillenniumMotionTest {
    private val layouts = listOf(320 to 240, 480 to 270, 640 to 480, 720 to 450)
        .map { (width, height) -> MillenniumLayout(width, height) }
    private fun ms(t: Int) = (1000L + t) * 1_000_000L

    @Test
    fun aFoldingSummaryKeepsItsReadingsOnGlassAndReversesInPlace() {
        val panel = MillenniumMotion.Panel(200L, 180L)
        panel.frame(true, true, ms(0))
        assertEquals(1f, panel.readingInk)
        panel.frame(false, false, ms(1))
        panel.frame(false, false, ms(84))
        val ink = panel.readingInk
        assertTrue(ink > 0f && ink < panel.value && panel.value < 1f)
        panel.frame(true, false, ms(85))
        assertEquals(ink, panel.readingInk)
        panel.frame(true, false, ms(300))
        assertEquals(1f, panel.readingInk)
        panel.frame(false, true, ms(301))
        assertEquals(0f, panel.readingInk)
        assertFalse(panel.moving)
    }

    @Test
    fun allPageHandoffsCoverEachRowOnceAndLiftWithoutMovingTheScene() {
        for (a in layouts) for (from in a.tabs.indices) for (to in a.tabs.indices) {
            if (from == to) continue
            val route = MillenniumMotion.Pages()
            val bounds = a.foreground
            val model = a.content
            route.frame(from, false, ms(0))
            var last = 0
            for (time in 0..MillenniumMotion.Pages.DURATION_MS.toInt() step 4) {
                route.frame(to, false, ms(1 + time))
                val old = route.clip(from, bounds)
                val next = route.clip(to, bounds)
                assertTrue(bounds.contains(old) && bounds.contains(next))
                assertFalse(old.overlaps(next))
                assertEquals(bounds.height, old.height + next.height)
                assertTrue(next.height >= last)
                last = next.height
                if (time == 0) assertEquals(bounds, old)
                if (time == MillenniumMotion.Pages.DURATION_MS.toInt() / 2) {
                    assertTrue(kotlin.math.abs(old.height - next.height) <= 1)
                    assertTrue(route.lift(old, bounds) * route.lift(next, bounds) < 0)
                }
                assertTrue(kotlin.math.abs(route.lift(next, bounds)) <= 8)
                assertEquals(model, a.content)
            }
            assertEquals(bounds, route.clip(to, bounds))
            assertEquals(0, route.lift(route.clip(to, bounds), bounds))
            assertFalse(route.moving)
        }
    }

    @Test
    fun travellingSurfaceStillRespectsTheNativeToastLane() {
        for (base in layouts) for (count in 1..5) {
            val w = base.foreground.width
            val h = base.dock.bottom + base.bar.x
            val toast = WorkbenchArea(w - 160, 0, 160, count * 32)
            val a = MillenniumLayout(w, h, toast)
            if (a.deferSheet) continue
            val route = MillenniumMotion.Pages()
            route.frame(0, false, ms(0))
            route.frame(2, false, ms(1))
            for (time in 0..MillenniumMotion.Pages.DURATION_MS.toInt() step 4) {
                route.frame(2, false, ms(1 + time))
                val clip = route.clip(2, a.foreground)
                val sheet = a.workspace.moved(0, route.lift(clip, a.foreground))
                assertFalse(sheet.overlaps(toast) && clip.overlaps(toast))
            }
        }
    }

    @Test
    fun interruptedRoutesKeepEveryVisibleSeamEvenThroughReversalResizeAndAStall() {
        val route = MillenniumMotion.Pages()
        val pages = MillenniumOpsPage.entries.indices
        var time = 0
        route.frame(0, false, ms(time))
        for (page in listOf(7, 3, 5, 1, 7, 3, 7, 0, 1, 4, 2, 6, 0)) {
            val a = layouts[page % layouts.size]
            val before = pages.map { route.clip(it, a.foreground) }
            route.frame(page, false, ms(time + 600))
            assertEquals(before, pages.map { route.clip(it, a.foreground) })
            time += 676
            route.frame(page, false, ms(time))
            for (layout in layouts) {
                val clips = pages.map { route.clip(it, layout.foreground) }
                assertEquals(layout.foreground.height, clips.sumOf { it.height })
                assertTrue(clips.all { layout.foreground.contains(it) })
                assertTrue(clips.zipWithNext().all { (a, b) -> a.y == b.bottom })
            }
        }
        route.frame(4, true, ms(time + 1))
        for (a in layouts) assertEquals(a.foreground, route.clip(4, a.foreground))
        assertFalse(route.moving)
        route.reset()
        route.frame(1, false, ms(time + 2))
        for (a in layouts) assertEquals(a.foreground, route.clip(1, a.foreground))
    }

    @Test
    fun everyVisibleRailTileOwnsExactlyItsMovingCornersAndTheGapIsInert() {
        for (layout in layouts) {
            val slide = MillenniumMotion.Panel()
            slide.frame(true, false, ms(0))
            for (time in 0..260 step 2) {
                val rail = layout.railAt(slide.frame(true, false, ms(time)))
                val cells = layout.tabsAt(rail)
                assertTrue((if (layout.canExpand) layout.expandedRail else layout.navigation).contains(rail))
                for ((i, tile) in cells.withIndex()) {
                    assertTrue(rail.contains(tile))
                    assertEquals(i, layout.hit(tile.x + .25, tile.y + .25, layout.canExpand, cells))
                    assertEquals(i, layout.hit(tile.right - .25, tile.bottom - .25, layout.canExpand, cells))
                    assertEquals(-1, layout.hit(tile.right + .25, tile.y + .25, layout.canExpand, cells))
                }
            }
            if (layout.canExpand) assertSame(layout.expandedRail, layout.railAt(slide.value))
            assertSame(layout.navigation, layout.railAt(slide.frame(false, true, ms(261))))
        }
    }

    @Test
    fun narrowRailDelaysAWholeCaptionAndItsOutlineInsteadOfCuttingTheFirstGlyph() {
        for (layout in layouts.filter { it.canExpand }) {
            val full = layout.expandedTabs.first().width
            for (label in listOf(17, 22, 44, 60, 88, 120)) {
                var previous = 0
                for (step in 0..1000) {
                    val tile = layout.tabsAt(layout.railAt(step / 1000f)).first()
                    val ink = tile.railInk(full, label, M_MUTED)
                    if (tile.width < full && tile.width < label + 30) assertEquals(0, ink)
                    if (tile.width == full) assertEquals(M_MUTED, ink)
                    val opacity = ink ushr 24
                    assertTrue(opacity == 0 || opacity >= 20)
                    assertTrue(opacity >= previous)
                    previous = opacity
                }
            }
            val atReversal = layout.tabsAt(layout.railAt(.12101f))
            assertTrue(atReversal.all { it.railInk(full, 22, M_MUTED) == 0 })
        }
    }

    @Test
    fun appearanceKeepsItsOwnLayerAndReversesWithoutAnUnseenJump() {
        for (a in layouts) {
            val slide = MillenniumMotion.Panel()
            val options = a.appearance
            assertEquals(options.right, slide.right(options).x)
            slide.frame(true, false, ms(0))
            slide.frame(true, false, ms(95))
            val halfway = slide.right(options)
            assertEquals(options.width / 2, options.right - halfway.x)
            slide.frame(false, false, ms(680))
            assertEquals(halfway, slide.right(options))
            slide.frame(false, false, ms(721))
            val retracting = slide.right(options)
            assertTrue(retracting.x > halfway.x)
            slide.frame(true, false, ms(722))
            assertEquals(retracting, slide.right(options))
            slide.frame(true, true, ms(723))
            assertEquals(options, slide.right(options))
        }
    }

    @Test
    fun hoverAndPressSettingsAreIndependentAndClearRunningSprings() {
        val touch = MillenniumMotion.Touch()
        touch.begin(ms(0), false, hoverMotion = false)
        assertEquals(1f, touch.value("a", true, false))
        assertTrue(touch.value("a", true, true) > 1f)
        touch.begin(ms(20), false, pressMotion = false)
        assertEquals(0f, touch.value("a", false, false))
        assertTrue(touch.value("a", true, true) in .01f..1f)
        touch.begin(ms(60), true)
        assertEquals(1f, touch.value("a", true, true))
        touch.begin(ms(80), false)
        assertEquals(0f, touch.value("a", false, false))
    }

    @Test
    fun hoverAndPressureAreDistinctAndReducedMotionOwnsNoTail() {
        val touch = MillenniumMotion.Touch()
        touch.begin(ms(0), false)
        assertEquals(0f, touch.value("a", false, false))
        val first = touch.value("a", true, false)
        assertTrue(first in .01f..1f)
        touch.begin(ms(50), false)
        val glow = touch.value("a", true, false)
        assertTrue(glow > first)
        val held = touch.value("a", true, true)
        assertTrue(held > glow)
        assertEquals(0f, touch.value("b", false, false))
        touch.begin(ms(51), false)
        assertTrue(touch.value("a", false, false) > 0f)
        touch.begin(ms(52), true)
        assertEquals(0f, touch.value("a", false, false))
        assertEquals(1f, touch.value("a", true, true))
        touch.begin(ms(60), false)
        assertEquals(0f, touch.value("a", false, false))
    }

    @Test
    fun drawerReversesFromBothDirectionsWithoutStaleOcclusion() {
        val drawer = MillenniumMotion.Panel()
        // Smoothstep reaches 25%, 50%, 75% at these fractions of the full travel time.
        for (percent in listOf(0.32635, 0.5, 0.67365)) {
            drawer.reset()
            assertEquals(0f, drawer.frame(true, false, ms(0)))
            val at = (190 * percent).toInt()
            val opened = drawer.frame(true, false, ms(at))
            assertTrue(opened > 0f && opened < 1f)
            val openingSpeed = drawer.speed
            assertTrue(openingSpeed > 0)
            assertEquals(opened, drawer.frame(false, false, ms(at)))
            assertEquals(-openingSpeed, drawer.speed, .0001f)
            assertTrue(drawer.frame(false, false, ms(at + 60)) in 0f..<opened)
            assertEquals(0f, drawer.frame(false, false, ms(at + 170)))
            assertFalse(drawer.moving)

            assertEquals(1f, drawer.frame(true, true, ms(500)))
            assertEquals(1f, drawer.frame(false, false, ms(501)))
            val back = 501 + (170 * percent).toInt()
            val closed = drawer.frame(false, false, ms(back))
            assertTrue(closed > 0f && closed < 1f)
            val closingSpeed = drawer.speed
            assertTrue(closingSpeed < 0)
            assertEquals(closed, drawer.frame(true, false, ms(back)))
            assertEquals(-closingSpeed, drawer.speed, .0001f)
            assertTrue(drawer.frame(true, false, ms(back + 60)) > closed)
            assertEquals(1f, drawer.frame(true, false, ms(back + 190)))
            assertFalse(drawer.moving)
        }
    }

    @Test
    fun reversalAfterStalledFrameUsesTheDisplayedPoseNotAnUnseenEndpoint() {
        val panel = MillenniumMotion.Panel()
        panel.frame(true, false, ms(0))
        val shown = panel.frame(true, false, ms(130))
        assertEquals(shown, panel.frame(false, false, ms(600)))
        val fading = panel.frame(false, false, ms(640))
        assertTrue(fading > 0f && fading < shown)
        assertEquals(fading, panel.frame(true, false, ms(910)))
        assertEquals(1f, panel.frame(true, false, ms(1200)))
        panel.reset()
        panel.frame(true, false, ms(1201))
        assertEquals(0f, panel.frame(false, false, ms(1202)))
        assertFalse(panel.moving)
    }

    @Test
    fun renderingAndInputShareOnlyTheVisibleStrip() {
        for (frame in layouts) {
            val drawer = MillenniumMotion.Panel()
            val area = frame.observationDetails
            val right = frame.detailsOnRight
            assertNull(drawer.visible(area, right))
            drawer.frame(true, false, ms(0))
            assertEquals(0.5f, drawer.frame(true, false, ms(95)), 0.001f)
            val clip = requireNotNull(drawer.visible(area, right))
            assertTrue(area.contains(clip))
            assertEquals((area.width + 1) / 2, clip.width)
            if (right) assertEquals(area.right, clip.right) else assertEquals(area.x, clip.x)
            assertEquals(area.height, clip.height)
            assertEquals(1f, drawer.frame(true, true, ms(131)))
            assertSame(area, drawer.visible(area, right))
            assertEquals(0f, drawer.frame(false, true, ms(132)))
            assertNull(drawer.visible(area, right))
            assertFalse(drawer.moving)
        }
    }

    @Test
    fun movingLensCannotDisplaceHotSpotsAndNeverCrossesTheRailOnResize() {
        val motion = MillenniumMotion()
        for (frame in layouts.reversed()) {
            motion.frame(frame, frame.tabs.lastIndex, -1, false, ms(0))
            assertTrue(frame.navigation.contains(motion.lens))
            motion.frame(frame, frame.tabs.lastIndex, -1, false, ms(220))
            assertEquals(frame.tabs.last(), motion.lens)
            motion.frame(frame, 0, -1, false, ms(221))
            motion.frame(frame, 0, -1, false, ms(331))
            val interrupted = motion.lens
            assertNotEquals(frame.tabs.last(), interrupted)
            assertNotEquals(frame.tabs[0], interrupted)
            motion.frame(frame, 2, -1, false, ms(331))
            assertEquals(interrupted, motion.lens)
            frame.tabs.forEachIndexed { i, hit ->
                assertEquals(i, frame.hit(hit.x + 0.5, hit.y + 0.5))
            }
            motion.frame(frame, 2, -1, false, ms(551))
            assertSame(frame.tabs[2], motion.lens)
            assertFalse(motion.moving)
        }
    }

    @Test
    fun reflowMapsTheLastPoseAndKeepsTheRemainingTravelTime() {
        val motion = MillenniumMotion()
        val grid = WorkbenchArea(500, 70, 160, 40)
        val smaller = WorkbenchArea(72, 40, 80, 20)
        val a = grid.copy(width = 40)
        val b = a.copy(x = 620)
        val target = smaller.copy(x = 132, width = 20)
        motion.frame(a, false, ms(0))
        motion.frame(b, false, ms(1))
        assertEquals(a.copy(x = 560), motion.frame(b, false, ms(91)))
        motion.rebase(grid, smaller)
        val half = target.copy(x = 102)
        assertEquals(half, motion.lens)
        assertEquals(half, motion.frame(target, false, ms(91)))
        assertTrue(motion.moving)
        assertEquals(target, motion.frame(target, false, ms(181)))
        assertFalse(motion.moving)
        motion.rebase(smaller, grid)
        assertEquals(b, motion.lens)
        assertFalse(motion.moving)
    }

    @Test
    fun reducedMotionInterruptsPressAndTaskTravelAndResetOwnsNoState() {
        val frame = layouts.first()
        val motion = MillenniumMotion()
        motion.frame(frame, 0, 2, false, ms(0))
        motion.frame(frame, 1, 2, false, ms(80))
        assertEquals(1f, motion.pressure)
        motion.frame(frame, 1, -1, false, ms(81))
        motion.frame(frame, 1, -1, false, ms(161))
        assertEquals(2, motion.pressIndex)
        assertEquals(0.5f, motion.pressure, 0.001f)
        motion.frame(frame, frame.tabs.lastIndex, 3, true, ms(162))
        assertSame(frame.tabs.last(), motion.lens)
        assertEquals(-1, motion.pressIndex)
        assertEquals(0f, motion.pressure)
        assertFalse(motion.moving)
        val tab = WorkbenchArea(0, 0, 52, 21)
        motion.frame(tab, false, ms(163))
        assertTrue(motion.moving)
        motion.reset()
        assertFalse(motion.ready || motion.moving)
        assertSame(tab, motion.frame(tab, false, ms(164)))
        assertSame(tab, motion.frame(tab, false, ms(9000)))
        assertFalse(motion.moving)
    }
}
