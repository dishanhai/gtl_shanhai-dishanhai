package com.dishanhai.gt_shanhai.client.gui.millennium

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class MillenniumTerminalMotionTest {
    @Test fun twoSkipClicksInOneFrameCannotActivateAnUnseenAction() {
        val boot = MillenniumMotion.Entrance()
        boot.frame(120, false)
        repeat(2) {
            boot.requestSkip()
            assertTrue(boot.active)
        }
        boot.frame(160, false)
        assertFalse(boot.active)
    }

    @Test fun openingUsesVisibleTimeAndSkipIsFinal() {
        val boot = MillenniumMotion.Entrance()
        boot.frame(9000, false)
        assertEquals(0L, boot.elapsed)
        boot.frame(9400, false)
        boot.pause()
        boot.frame(44000, false)
        assertEquals(400L, boot.elapsed)
        boot.frame(44050, false)
        assertEquals(450L, boot.elapsed)
        boot.skip()
        boot.frame(45000, false)
        assertFalse(boot.active)
        val reduced = MillenniumMotion.Entrance()
        reduced.frame(300, true)
        reduced.frame(301, false)
        assertFalse(reduced.active)
        val cold = MillenniumMotion.Entrance()
        cold.frame(0, false)
        cold.frame(MillenniumOpening.DURATION_MS, false)
        assertFalse(cold.active)
    }

    @Test fun animationsRespondToRealLayerChangesAndNeverReplayOnPreferenceChange() {
        val cue = MillenniumMotion.Cue<String>(180L)
        assertEquals(0f, cue.frame("chart", 4, false))
        assertEquals(.5f, cue.frame("chart", 94, false))
        assertEquals(0f, cue.frame("readings", 96, false))
        assertEquals(1f, cue.frame("readings", 97, true))
        assertEquals(1f, cue.frame("readings", 98, false))
        cue.reset()
        assertEquals(0f, cue.frame("readings", 99, false))
        assertEquals(1f, cue.frame("readings", 279, false))
    }

    @Test fun intermediateWindowFramesKeepFourSlotsWithinTheSameDeck() {
        for ((w, h) in listOf(320 to 240, 480 to 270, 640 to 360, 640 to 400, 960 to 540, 1280 to 800)) {
            var last = -1
            for (step in 0..32) {
                val a = MillenniumLayout(w, h, windowed = true, windowAmount = step / 32f)
                assertTrue(a.bar.x >= last)
                last = a.bar.x
                assertEquals(4, a.commands.size)
                assertTrue(a.commands.all { a.taskBar.contains(it) && it.width > 0 })
                assertTrue(a.commands.zipWithNext().all { (l, r) -> l.right < r.x })
                assertFalse(a.taskBar.overlaps(a.workspace))
            }
        }
    }
}
