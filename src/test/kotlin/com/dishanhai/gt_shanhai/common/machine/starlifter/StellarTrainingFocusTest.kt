package com.dishanhai.gt_shanhai.common.machine.starlifter

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class StellarTrainingFocusTest {
    @Test
    fun keepsEveryActionAndItsReadingContextVisible() {
        val screen = ResearchArea(0.0, 0.0, 28.0, 22.0)
        val primary = ResearchArea(2.0, 7.0, 11.0, 11.0)
        val secondary = ResearchArea(6.5, 9.0, 14.0, 14.0)
        val adjacent = ResearchArea(14.0, 9.0, 17.0, 14.0)
        val explanation = ResearchArea(17.0, -2.0, 31.0, 17.0)
        val hidden = ResearchArea(-8.0, 1.0, -2.0, 8.0)
        val visible = listOf(primary, secondary, adjacent, explanation, hidden)
        val shade = StellarTrainingFocus.shadeRegions(screen, visible)

        for (row in 0 until 22) {
            for (column in 0 until 56) {
                val x = column / 2.0 + .25
                val y = row + .5
                val expected = if (visible.any { it.contains(x, y) }) 0 else 1
                assertEquals(expected, shade.count { it.contains(x, y) }, "Shade at ($x, $y)")
            }
        }
    }
}
