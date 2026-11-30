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
        assertEquals(Access.FIRST_ACCESS, choose(confirmed = "2", session = true, policy = NexusOpening.FULL))
    }

    @Test fun usesDistinctEditsAndStableFrameBoundaries() {
        val cues = mutableListOf<NexusCue>()
        NexusSequence { cues.add(it) }.use { sequence ->
            sequence.open(Access.FIRST_ACCESS, 1000, 100, anchored = false)
            assertEquals(State.ACTIVATING, sequence.state)
            for (elapsed in longArrayOf(170, 500, 1230, 1890)) {
                assertEquals(0f, sequence.sample(1000 + elapsed, false).reader)
            }
            assertTrue(sequence.sample(4000, false).dock in .1f.. .95f)
            assertEquals(State.EXPANDING, sequence.state)
            assertTrue(sequence.sample(4530, false).reader in .1f.. .95f)
            assertEquals(State.REVEALING, sequence.state)
            assertEquals(NexusSequence.ONLINE, sequence.sample(4800, false))
            assertEquals(State.INTERACTIVE, sequence.state)
            assertEquals(listOf(NexusCue.ACTIVATION, NexusCue.LOGO, NexusCue.NETWORK, NexusCue.IDENTITY,
                NexusCue.SPATIAL_EXPAND), cues)
        }
        assertEquals(450f, Access.SESSION_FIRST_ACCESS.filmTime(150f / 1800), .01f)
        assertEquals(1850f, Access.VERSION_UPGRADE.filmTime(1530f / 3000), .01f)
    }

    @Test fun skipAndReopenPreserveCurrentFrameEvenWhenFramesAreLate() {
        NexusSequence {}.use { sequence ->
            sequence.open(Access.FIRST_ACCESS, 1000, 100, false)
            val origin = sequence.sample(1950, false)
            assertTrue(sequence.skip(1950))
            assertEquals(origin, sequence.sample(1950, false))
            val partial = sequence.sample(2070, false)
            assertTrue(partial.reader in .1f.. .9f)
            assertEquals(origin.film, partial.film)
            sequence.suspend(2070, false)
            assertEquals(partial, sequence.sample(2070, false))
            val collapsing = sequence.sample(2140, false)
            assertTrue(collapsing.reader < partial.reader)
            assertTrue(sequence.reopen(2140, false))
            assertEquals(collapsing, sequence.sample(2140, false))
            assertEquals(NexusSequence.ONLINE, sequence.sample(2600, false))
            sequence.suspend(2600, false)
            sequence.sample(2780, false)
            assertEquals(State.CLOSED, sequence.state)
        }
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
            assertTrue(sequence.sample(2140, true).source in .4f.. .6f)
            assertEquals(NexusSequence.ONLINE, sequence.sample(2280, true))
        }
    }
}
