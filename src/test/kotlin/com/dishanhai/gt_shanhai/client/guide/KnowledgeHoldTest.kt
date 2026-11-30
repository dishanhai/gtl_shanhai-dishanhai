package com.dishanhai.gt_shanhai.client.guide

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class KnowledgeHoldTest {
    @Test fun targetChangeCancelsTheCurrentPressUntilRelease() {
        val hold = KnowledgeHold()
        fun at(ms: Long, down: Boolean, subject: String?) = hold.sample(ms * 1_000_000L, down, true, subject, 450)
        assertFalse(at(0, true, "iron"))
        assertFalse(at(225, true, "iron"))
        assertEquals(.5f, hold.progress)
        assertFalse(at(300, true, "steel"))
        assertEquals(0f, hold.progress)
        assertFalse(at(749, true, "steel"))
        assertFalse(at(750, true, "steel"))
        assertFalse(at(1400, true, "iron"))
        assertFalse(at(1450, false, "iron"))
        assertFalse(at(1600, true, "iron"))
        assertTrue(at(2050, true, "iron"))
        assertFalse(at(2500, true, "iron"))
    }

    @Test fun releasingOnlyTheModifierRequiresReleasingThePrimaryKey() {
        val hold = KnowledgeHold()
        fun at(ms: Long, chord: Boolean, primary: Boolean) =
            hold.sample(ms * 1_000_000L, chord, true, "target", 450, primary)
        assertFalse(at(0, true, true))
        assertFalse(at(440, false, true))
        assertEquals(0f, hold.progress)
        assertFalse(at(460, true, true))
        assertFalse(at(990, true, true))
        assertFalse(at(1000, false, false))
        assertFalse(at(1010, true, true))
        assertTrue(at(1460, true, true))
    }

    @Test fun typingAndUnfocusedFramesDoNotAccumulateHoldTime() {
        val hold = KnowledgeHold()
        assertFalse(hold.sample(0, true, true, "target", 450))
        assertFalse(hold.sample(430_000_000, false, true, "target", 450))
        assertEquals(0f, hold.progress)
        assertFalse(hold.sample(1_000_000_000, true, true, null, 450))
        assertFalse(hold.sample(2_000_000_000, true, false, "target", 450))
        assertFalse(hold.sample(2_800_000_000, true, true, "target", 450))
        assertFalse(hold.sample(2_850_000_000, false, true, "target", 450))
        assertFalse(hold.sample(3_000_000_000, true, true, "target", 450))
        assertTrue(hold.sample(3_450_000_000, true, true, "target", 450))
    }
}
