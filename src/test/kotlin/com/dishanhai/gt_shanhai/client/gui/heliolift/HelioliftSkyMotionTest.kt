package com.dishanhai.gt_shanhai.client.gui.heliolift

import com.dishanhai.gt_shanhai.client.gui.heliolift.SkyStyle.*
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class HelioliftSkyMotionTest {
    private val styles = SkyStyle.entries.filterNot { it == AUTO }

    private fun only(style: SkyStyle) = FloatArray(styles.size) { if (it == style.id) 1f else 0f }

    @Test fun onlyStableSkiesReuseTheGlassAndSettledFramesAreNeverLost() {
        val m = HelioliftSkyMotion()
        val desk = HelioliftDesk(640, 360)
        fun sample(t: Long, style: SkyStyle, still: Boolean, contrast: Boolean = false): Int {
            m.sample(t, style, ReferenceStar.G, still)
            return m.captureRate(desk, still, contrast)
        }
        assertEquals(0, sample(10, CLOUDS, false))
        assertEquals(40, sample(20, CLOUDS, false))
        assertEquals(0, sample(40, GRID, false))
        assertEquals(0, sample(280, GRID, false))
        assertEquals(0, sample(540, GRID, false))
        assertEquals(40, sample(560, GRID, false))
        assertEquals(0, sample(580, GRID, true))
        assertEquals(-1, sample(600, GRID, true))
        assertEquals(0, sample(610, GRID, true, true))
        assertEquals(0, sample(620, ARCS, true, true))
        m.sample(630, ARCS, ReferenceStar.O, true)
        assertEquals(0, m.captureRate(desk, true, true))
        assertEquals(-1, m.captureRate(desk, true, true))
        desk.positionInspector(.5f)
        assertEquals(0, m.captureRate(desk, true, true))
        assertEquals(0, m.captureRate(HelioliftDesk(800, 460), true, true))
    }

    @Test fun automaticSelectionMustBeResolvedBeforeSampling() {
        val m = HelioliftSkyMotion()
        m.sample(0, GRID, ReferenceStar.G, false)
        assertThrows(IllegalArgumentException::class.java) { m.sample(1, AUTO, ReferenceStar.G, false) }
        assertArrayEquals(only(GRID), m.weights)
    }

    @Test fun everyDirectionStartsAtTheOldImageAndSettlesInHalfASecond() {
        for (source in styles) for (dest in styles) {
            if (source == dest) continue
            val m = HelioliftSkyMotion()
            m.sample(100, source, ReferenceStar.G, false)
            assertArrayEquals(only(source), m.weights)
            m.sample(200, dest, ReferenceStar.O, false)
            assertEquals(dest.id, m.target)
            assertArrayEquals(only(source), m.weights)
            m.sample(450, dest, ReferenceStar.O, false)
            assertArrayEquals(FloatArray(styles.size) { if (it == source.id || it == dest.id) .5f else 0f }, m.weights)
            assertEquals(2f, m.tones[source.id])
            assertEquals(6f, m.tones[dest.id])
            m.sample(700, dest, ReferenceStar.O, false)
            assertArrayEquals(only(dest), m.weights)
        }
    }

    @Test fun retargetingBetweenFramesPreservesEveryVisibleStrokeAndItsTone() {
        val m = HelioliftSkyMotion()
        val uninterrupted = HelioliftSkyMotion()
        val route = styles + CLOUDS
        val stars = ReferenceStar.entries
        for ((index, style) in route.withIndex()) {
            val now = index * 80L
            val star = if (index == route.lastIndex) ReferenceStar.O else stars[index % stars.size]
            m.sample(now, style, star, false)
            if (index > 0) {
                // The old trajectory advances even if the next input arrives before its next render.
                uninterrupted.sample(now, route[index - 1], stars[(index - 1) % stars.size], false)
                assertArrayEquals(uninterrupted.weights, m.weights)
                assertEquals(1f, m.weights.sum(), 1e-6f)
                for (i in m.weights.indices) if (m.weights[i] > 0f) assertEquals(uninterrupted.tones[i], m.tones[i])
            }
            uninterrupted.sample(now, style, star, false)
        }
        assertTrue(m.weights.all { it > 0f })
        val previous = m.weights.copyOf()
        val end = only(CLOUDS)
        val lastChange = route.lastIndex * 80L
        m.sample(lastChange + 250, CLOUDS, ReferenceStar.O, false)
        for (i in previous.indices) assertEquals((previous[i] + end[i]) / 2f, m.weights[i], 1e-6f)
        assertEquals(3f, m.tones[CLOUDS.id])
        m.sample(lastChange + 500, CLOUDS, ReferenceStar.O, false)
        assertArrayEquals(end, m.weights)
        assertEquals(6f, m.tones[CLOUDS.id])
    }

    @Test fun reversingWithinOneFrameDoesNotSnapToANewTone() {
        val m = HelioliftSkyMotion()
        m.sample(0, BANDS, ReferenceStar.M, false)
        m.sample(1, LIMB, ReferenceStar.G, false)
        m.sample(1, BANDS, ReferenceStar.O, false)
        assertArrayEquals(only(BANDS), m.weights)
        assertEquals(0f, m.tones[BANDS.id])
        m.sample(251, BANDS, ReferenceStar.O, false)
        assertEquals(3f, m.tones[BANDS.id])
    }

    @Test fun changingTheSelectedStarIsImmediateAndDoesNotRestartTheTransition() {
        val m = HelioliftSkyMotion()
        m.sample(0, GRID, ReferenceStar.O, false)
        m.sample(10, BANDS, ReferenceStar.B, false)
        for ((index, star) in ReferenceStar.entries.withIndex()) {
            m.sample(50 + index * 60L, BANDS, star, false)
            assertEquals(star.ordinal.toFloat(), m.reference)
            assertEquals(m.reference, m.tones[BANDS.id])
            assertEquals(6f, m.tones[GRID.id])
        }
        m.sample(510, BANDS, ReferenceStar.O, false)
        assertArrayEquals(only(BANDS), m.weights)
    }

    @Test fun reducedMotionCancelsActiveStrokesWithoutReplayingThemOnResume() {
        val m = HelioliftSkyMotion()
        m.sample(0, CLOUDS, ReferenceStar.M, false)
        m.sample(10, ARCS, ReferenceStar.G, false)
        m.sample(120, ARCS, ReferenceStar.G, true)
        assertArrayEquals(only(ARCS), m.weights)
        assertEquals(0f, m.phase)
        m.sample(130, LIMB, ReferenceStar.B, true)
        assertArrayEquals(only(LIMB), m.weights)
        assertEquals(5f, m.tones[LIMB.id])
        assertEquals(0f, m.phase)
        m.sample(140, LIMB, ReferenceStar.B, false)
        assertArrayEquals(only(LIMB), m.weights)
        assertTrue(m.phase > 0f)
    }

    @Test fun phaseWrapAtLargeTimesDoesNotWrapTheTransitionClock() {
        for (seam in listOf(18_000L, (Long.MAX_VALUE / 18_000 - 1) * 18_000)) {
            val m = HelioliftSkyMotion()
            m.sample(seam - 300, GRID, ReferenceStar.K, false)
            m.sample(seam - 250, LIMB, ReferenceStar.M, false)
            m.sample(seam, LIMB, ReferenceStar.M, false)
            assertEquals(0f, m.phase)
            assertEquals(.5f, m.weights[LIMB.id])
            m.sample(seam + 250, LIMB, ReferenceStar.M, false)
            assertArrayEquals(only(LIMB), m.weights)
            assertTrue(m.phase > 0f)
        }
    }
}
