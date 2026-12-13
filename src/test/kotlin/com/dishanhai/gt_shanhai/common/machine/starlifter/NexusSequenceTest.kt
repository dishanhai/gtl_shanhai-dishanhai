// Author: dishanhai
package com.dishanhai.gt_shanhai.common.machine.starlifter

import com.dishanhai.gt_shanhai.common.machine.starlifter.NexusSequence.Access
import com.dishanhai.gt_shanhai.common.machine.starlifter.NexusSequence.State
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.NexusOpening
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class NexusSequenceTest {
    @Test fun choosesDistinctAccessPaths() {
        fun choose(confirmed: String? = null, version: String = "2", session: Boolean = false,
                   direct: Boolean = false, reduced: Boolean = false, policy: NexusOpening = NexusOpening.AUTO) =
            NexusSequence.choose(direct, policy, false, reduced, confirmed, version, session)
        assertEquals(Access.FIRST_ACCESS, choose())
        assertEquals(Access.VERSION_UPGRADE, choose(confirmed = "1", session = true))
        assertEquals(Access.SESSION_FIRST_ACCESS, choose(confirmed = "2"))
        assertEquals(Access.QUICK_ACCESS, choose(confirmed = "2", session = true))
        assertEquals(Access.DIRECT_ACCESS, choose(direct = true, policy = NexusOpening.FULL))
        assertEquals(Access.REDUCED_MOTION, choose(direct = true, reduced = true))
        assertEquals(Access.DISABLED, choose(reduced = true, policy = NexusOpening.OFF))
        assertEquals(Access.QUICK_ACCESS, choose(policy = NexusOpening.QUICK))
        assertEquals(Access.FULL_ACCESS, choose(confirmed = "2", session = true, policy = NexusOpening.FULL))
    }

    @Test fun usesDistinctEditsAndStableFrameBoundaries() {
        val cues = mutableListOf<NexusCue>()
        NexusSequence { cues.add(it) }.use { sequence ->
            sequence.open(Access.FULL_ACCESS, 1000, 100, anchored = false)
            assertEquals(State.ACTIVATING, sequence.state)
            for (elapsed in longArrayOf(100, 320, 700, 1250)) {
                assertEquals(0f, sequence.sample(1000 + elapsed, false).reader)
            }
            assertTrue(sequence.sample(2580, false).dock in .1f.. .95f)
            assertEquals(State.EXPANDING, sequence.state)
            assertTrue(sequence.sample(2940, false).reader in .1f.. .95f)
            assertEquals(State.REVEALING, sequence.state)
            assertEquals(NexusSequence.ONLINE, sequence.sample(3100, false))
            assertEquals(State.INTERACTIVE, sequence.state)
            assertEquals(listOf(NexusCue.ACTIVATION, NexusCue.LOGO, NexusCue.NETWORK, NexusCue.IDENTITY,
                NexusCue.SPATIAL_EXPAND), cues)
        }
        assertEquals(450f, Access.FIRST_ACCESS.filmTime(180f / 2100), .01f)
        assertEquals(1850f, Access.VERSION_UPGRADE.filmTime(261f / 820), .01f)
        NexusSequence {}.use { sequence ->
            sequence.open(Access.FIRST_ACCESS, 1000, 100, false)
            assertTrue(sequence.sample(2940, false).reader in .1f.. .95f)
            assertEquals(NexusSequence.ONLINE, sequence.sample(3100, false))
            sequence.open(Access.SESSION_FIRST_ACCESS, 4000, 100, false)
            assertEquals(NexusSequence.ONLINE, sequence.sample(4360, false))
        }
    }

    @Test fun skipAndReopenPreserveCurrentFrameEvenWhenFramesAreLate() {
        NexusSequence {}.use { sequence ->
            sequence.open(Access.FIRST_ACCESS, 1000, 100, false)
            val origin = sequence.sample(1450, false)
            assertTrue(sequence.skip(1450))
            assertEquals(origin, sequence.sample(1450, false))
            val partial = sequence.sample(1570, false)
            assertTrue(partial.reader in .1f.. .9f)
            assertEquals(origin.film, partial.film)
            sequence.suspend(1570, false)
            assertEquals(partial, sequence.sample(1570, false))
            val collapsing = sequence.sample(1640, false)
            assertTrue(collapsing.reader < partial.reader)
            assertTrue(sequence.reopen(1640, false))
            assertEquals(collapsing, sequence.sample(1640, false))
            assertEquals(NexusSequence.ONLINE, sequence.sample(2600, false))
            sequence.suspend(2600, false)
            sequence.sample(2780, false)
            assertEquals(State.CLOSED, sequence.state)
        }
    }

    @Test fun reopenSurvivesTheLastRenderedFrameBeforeTheScreenIsRemoved() {
        for (mode in listOf(Access.QUICK_ACCESS, Access.REDUCED_MOTION)) {
            NexusSequence {}.use { sequence ->
                assertFalse(sequence.reopen(900, false))
                sequence.open(mode, 1000, 100, false)
                sequence.sample(2000, false)
                sequence.suspend(2000, false)
                val lastFrame = sequence.sample(2330, false)
                assertEquals(State.CLOSED, sequence.state)
                assertTrue(sequence.awaitingRemoval)
                assertTrue(sequence.reopen(2331, false), mode.name)
                assertFalse(sequence.awaitingRemoval)
                assertEquals(lastFrame, sequence.sample(2331, false))
                assertEquals(NexusSequence.ONLINE, sequence.sample(3000, false))
                assertFalse(sequence.reopen(3001, false))
            }
        }
    }

    @Test fun instantCloseAndDisposedScreensHaveNoPendingFrame() {
        val sequence = NexusSequence {}
        sequence.use {
            it.open(Access.DISABLED, 1000, 100, false)
            it.suspend(1100, false)
            assertFalse(it.awaitingRemoval)
            assertFalse(it.reopen(1101, false))
            it.open(Access.QUICK_ACCESS, 2000, 100, false)
            it.suspend(2500, false)
            it.sample(2700, false)
            assertTrue(it.awaitingRemoval)
        }
        assertFalse(sequence.awaitingRemoval)
        assertFalse(sequence.reopen(2701, false))
    }

    @Test fun reducedMotionOnlyChangesOpacityAndDirectModeKeepsItsSourceUntilArrival() {
        NexusSequence {}.use { sequence ->
            sequence.open(Access.REDUCED_MOTION, 1000, 35, true)
            val partial = sequence.sample(1040, true)
            assertEquals(1f, partial.horizontal)
            assertEquals(.5f, partial.veil, .001f)
            assertEquals(0f, partial.source)
            assertEquals(NexusSequence.ONLINE, sequence.sample(1080, true))
            sequence.open(Access.DIRECT_ACCESS, 2000, 100, true)
            assertEquals(1f, sequence.frame.source)
            assertTrue(sequence.sample(2180, true).source in .4f.. .6f)
            assertEquals(NexusSequence.ONLINE, sequence.sample(2360, true))
        }
    }
}
