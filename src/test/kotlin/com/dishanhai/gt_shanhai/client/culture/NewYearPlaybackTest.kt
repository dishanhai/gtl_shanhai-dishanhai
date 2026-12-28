package com.dishanhai.gt_shanhai.client.culture

import com.dishanhai.gt_shanhai.common.culture.NewYearWindow
import com.dishanhai.gt_shanhai.common.culture.NewYearWindow.*
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
import org.junit.jupiter.params.provider.ValueSource

class NewYearPlaybackTest {
    private val show = NewYearPlayback()
    private val start = 93_000L

    private fun tick(offset: Long, ready: Boolean = true, seenNight: Boolean = false, seenDay: Boolean = false) {
        show.advance(start + offset, ready, seenNight, seenDay)
    }

    @ParameterizedTest
    @EnumSource(NewYearWindow::class, names = ["EVE", "DAY"])
    fun `same date keeps its greeting across a 3200 ms turn and closes at 26 seconds`(window: NewYearWindow) {
        show.receive(window, 90_000, start)
        for (offset in listOf(0L, 10_400L, 11_999L, 12_000L, 13_600L, 25_999L)) {
            tick(offset)
            assertEquals(window, show.playing)
            assertEquals(window == DAY, show.day(start + offset))
            assertEquals(offset, show.elapsed(start + offset))
        }
        assertEquals(0f, show.turn(start + 10_400))
        assertTrue(show.turn(start + 10_401) > 0f)
        assertEquals(.5f, show.turn(start + 12_000), .0001f)
        assertTrue(show.turn(start + 13_599) < 1f)
        assertEquals(1f, show.turn(start + 13_600))
        tick(26_000)
        assertEquals(CLOSED, show.playing)
    }

    @Test
    fun `server midnight turns the night page without restarting the performance`() {
        show.receive(LEAD_IN, 12_000, start)
        tick(0, seenNight = true)
        assertFalse(show.day(start + 11_999))
        show.receive(DAY, 345_600_000, start + 12_000)
        tick(12_000, seenNight = true)
        assertTrue(show.day(start + 12_000))
        assertEquals(.5f, show.turn(start + 12_000), .0001f)
        tick(25_999, seenNight = true, seenDay = true)
        assertTrue(show.day(start + 25_999))
        tick(26_000, seenNight = true, seenDay = true)
        assertEquals(CLOSED, show.playing)
    }

    @Test
    fun `client clock alone cannot reveal the new greeting when confirmation is late`() {
        show.receive(LEAD_IN, 12_000, start)
        tick(0)
        tick(12_300)
        assertFalse(show.day(start + 12_300))
        show.receive(DAY, 345_599_700, start + 12_300)
        tick(12_300)
        assertTrue(show.day(start + 12_300))
        assertEquals(12_300L, show.elapsed(start + 12_300))
    }

    @Test
    fun `missing midnight packet never unlocks a day page`() {
        show.receive(LEAD_IN, 12_000, start)
        tick(0)
        tick(13_600)
        assertFalse(show.day(start + 13_600))
        tick(26_000)
        assertEquals(CLOSED, show.playing)
    }

    @Test
    fun `a busy HUD at midnight drops the pending night page and starts a full day show`() {
        show.receive(LEAD_IN, 12_000, start)
        tick(0, ready = false)
        show.receive(DAY, 345_600_000, start + 12_000)
        tick(12_000, ready = false)
        assertEquals(CLOSED, show.playing)
        tick(17_000)
        assertTrue(show.day(start + 17_000))
        tick(42_999)
        assertEquals(DAY, show.playing)
        tick(43_000)
        assertEquals(CLOSED, show.playing)
    }

    @ParameterizedTest
    @ValueSource(booleans = [false, true])
    fun `expiry cancels pending and visible greetings even with the HUD hidden`(ready: Boolean) {
        show.receive(DAY, 8_000, start)
        tick(0, ready)
        tick(7_999, ready)
        assertEquals(if (ready) DAY else CLOSED, show.playing)
        tick(8_000, ready = false)
        assertEquals(CLOSED, show.playing)
        tick(8_001)
        assertEquals(CLOSED, show.playing)
    }

    @Test
    fun `late login merges with midnight instead of truncating a night show`() {
        show.receive(EVE, 37_999, start)
        tick(0)
        assertEquals(CLOSED, show.playing)
        show.receive(LEAD_IN, 12_000, start + 25_999)
        tick(25_999)
        assertEquals(LEAD_IN, show.playing)
        show.receive(DAY, 345_600_000, start + 37_999)
        tick(37_999)
        assertTrue(show.day(start + 37_999))
        tick(51_998)
        assertEquals(LEAD_IN, show.playing)
        tick(51_999)
        assertEquals(CLOSED, show.playing)
    }

    @Test
    fun `the ten timed reports follow their bursts and never replay the opening one`() {
        val fireworks = Fireworks()
        val cues = (1L..26_000L).filter { fireworks.popBetween(it - 1, it) }
        assertEquals(listOf(1570L, 3410L, 5360L, 8110L, 10320L, 12550L, 14060L, 16920L, 19010L, 20350L), cues)
    }

    @Test
    fun `duplicate packets never rewind playback or replay a seen greeting`() {
        show.receive(EVE, 90_000, start)
        tick(0)
        show.receive(EVE, 87_000, start + 3_000)
        tick(3_000, seenNight = true)
        assertEquals(EVE, show.playing)
        assertEquals(3_000L, show.elapsed(start + 3_000))
        tick(26_000, seenNight = true)
        show.receive(EVE, 60_000, start + 30_000)
        tick(30_000, seenNight = true)
        assertEquals(CLOSED, show.playing)
        show.receive(DAY, 90_000, start + 90_000)
        tick(90_000, ready = false)
        tick(91_000, seenDay = true)
        assertEquals(CLOSED, show.playing)
    }
}
