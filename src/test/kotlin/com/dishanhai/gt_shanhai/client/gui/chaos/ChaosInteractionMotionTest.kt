package com.dishanhai.gt_shanhai.client.gui.chaos

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ChaosInteractionMotionTest {
    @Test
    fun hoverReversesWithoutJumping() {
        val hover = ChaosInteractionMotion.Hover()
        assertEquals(0f, hover.level(1f, 1000L, false))
        val midway = hover.level(1f, 1040L, false)
        assertTrue(midway in 0.01f..0.99f)
        assertEquals(midway, hover.level(0f, 1040L, false))
        assertTrue(hover.level(0f, 1080L, false) < midway)
        assertEquals(0f, hover.level(0f, 1200L, false))
    }

    @Test
    fun reducedMotionSnaps() {
        val hover = ChaosInteractionMotion.Hover()
        hover.level(1f, 1000L, false)
        assertEquals(1f, hover.level(1f, 1030L, true))
        assertEquals(1f, hover.level(0f, 1050L, false))
        assertEquals(0f, hover.level(0f, 1070L, true))
    }

    @Test
    fun pressDecaysAndCanBeRetriggered() {
        assertEquals(0f, ChaosInteractionMotion.press(1000L, -1L))
        assertEquals(1f, ChaosInteractionMotion.press(1000L, 1000L))
        assertTrue(ChaosInteractionMotion.press(1040L, 1000L) in 0.01f..0.99f)
        assertEquals(1f, ChaosInteractionMotion.press(1040L, 1040L))
        assertEquals(0f, ChaosInteractionMotion.press(1250L, 1040L))
    }

    @Test
    fun revealFollowsIdentityAndClearsWhileHidden() {
        val reveal = ChaosInteractionMotion.Reveal()
        assertEquals(0f, reveal.frame("overview", 1000L, false))
        assertTrue(reveal.frame("overview", 1030L, false) in 0.01f..0.99f)
        assertEquals(0f, reveal.frame("schedule", 1030L, false))
        assertEquals(1f, reveal.frame("schedule", 1260L, false))
        reveal.hideIf(true)
        assertEquals(0f, reveal.frame("schedule", 1300L, false))
    }

    @Test
    fun reducedRevealDoesNotRestart() {
        val reveal = ChaosInteractionMotion.Reveal()
        assertEquals(0f, reveal.frame(false, 1000L, false))
        assertEquals(1f, reveal.frame(false, 1030L, true))
        assertEquals(1f, reveal.frame(false, 1031L, false))
    }
}
