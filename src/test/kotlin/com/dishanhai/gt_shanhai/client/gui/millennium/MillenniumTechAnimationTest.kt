package com.dishanhai.gt_shanhai.client.gui.millennium

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MillenniumTechAnimationTest {
    private fun light(now: Long) = requireNotNull(MillenniumChartLight.frame(now, reduced = false, contrast = false))

    @Test
    fun reducedMotionAndHighContrastKeepStaticSelection() {
        assertNull(MillenniumChartLight.frame(4321L, reduced = true, contrast = false))
        assertNull(MillenniumChartLight.frame(4321L, reduced = false, contrast = true))
        assertNull(MillenniumChartLight.frame(4321L, reduced = true, contrast = true))
    }

    @Test
    fun orbitalAnglesRemainContinuousAcrossFramesAndClockWraps() {
        fun check(period: Long, direction: Int, angle: (MillenniumChartLight) -> Double) {
            val expected = direction * 2 * PI * 16 / period
            for (start in listOf(0L, period - 8, period * 1_000_000 - 8)) {
                val previous = angle(light(start))
                val next = angle(light(start + 16))
                assertEquals(sin(previous + expected), sin(next), 1e-10)
                assertEquals(cos(previous + expected), cos(next), 1e-10)
            }
        }
        check(24_000L, 1) { it.dialAngle }
        check(6_400L, 1) { it.focusAngle }
        check(4_800L, -1) { it.coreAngle }
        for (now in 0L..3_600L step 13) assertTrue(light(now).breath in 0.0..1.0)
    }

    @Test
    fun glintSplitsAndRejoinsOnlyOnSelectedConfirmedLinks() {
        fun glint(time: Long, rank: Char) = light(time).glint(true, true, false, false, rank)
        assertEquals(.5, glint(700, '1'))
        assertNull(glint(700, '2'))
        assertNull(glint(2_100, '1'))
        assertEquals(.5, glint(2_100, '2'))
        assertEquals(.5, glint(2_100, '3'))
        assertEquals(.5, glint(3_500, '4'))
        for (rank in '1'..'4') assertNull(glint(4_500, rank))
        assertEquals(.5, glint(5_500, '1'))
        fun extended(time: Long, rank: Char) = light(time).glint(true, true, false, false, rank, true)
        assertEquals(.5, extended(4_900, 'x'))
        assertEquals(.5, extended(6_300, '5'))
        assertNull(extended(6_300, '1'))
        assertEquals(.5, extended(8_300, '1'))
        val frame = light(700)
        assertNull(frame.glint(false, true, false, false, '1'))
        assertNull(frame.glint(true, false, false, false, '1'))
        assertNull(frame.glint(true, true, true, false, '1'))
        assertNull(frame.glint(true, true, false, true, '1'))
    }
}
