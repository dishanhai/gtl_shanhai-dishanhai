package com.dishanhai.gt_shanhai.client.culture

import com.dishanhai.gt_shanhai.common.culture.MIDPOINT_MS
import com.dishanhai.gt_shanhai.common.culture.NewYearWindow
import com.dishanhai.gt_shanhai.common.culture.NewYearWindow.*
import com.dishanhai.gt_shanhai.common.culture.SHOW_MS
import com.dishanhai.gt_shanhai.common.culture.TURN_MS
import com.dishanhai.gt_shanhai.common.culture.TURN_START_MS

/** Client times are monotonic offsets. No local calendar can select or unlock a page. */
internal class NewYearPlayback {
    var window = CLOSED
        private set
    private var deadline = 0L
    private var started = 0L
    var playing = CLOSED
        private set

    fun receive(next: NewYearWindow, remaining: Long, now: Long) {
        if (next != window && !(playing == LEAD_IN && next == DAY)) playing = CLOSED
        deadline = now + remaining
        window = next
    }

    fun reset() {
        window = CLOSED
        playing = CLOSED
    }

    fun advance(now: Long, ready: Boolean, seenNight: Boolean, seenDay: Boolean) {
        if (window == CLOSED) return
        if (now >= deadline + (if (window == LEAD_IN) TURN_MS else 0) ||
            playing != CLOSED && now - started >= SHOW_MS) {
            reset()
            return
        }
        if (playing != CLOSED) return
        // Discard a duplicate instead of polling the HUD for the rest of the four-day window.
        val alreadySeen = if (window == EVE) seenNight else seenDay
        if (alreadySeen) return reset()
        if (!ready || now >= deadline) return
        // Leave room for the midnight performance. A late login gets one uninterrupted show.
        if (window == EVE && deadline - now < SHOW_MS + MIDPOINT_MS) return
        started = now
        playing = window
    }

    fun elapsed(now: Long) = (now - started).coerceIn(0L, SHOW_MS)
    fun day(now: Long) = playing == DAY || playing == LEAD_IN && window == DAY && elapsed(now) >= MIDPOINT_MS
    fun turn(now: Long): Float {
        val progress = (elapsed(now) - TURN_START_MS).toFloat() / TURN_MS
        // Hold the fold at its midpoint until the server confirms midnight.
        return progress.coerceIn(0f, if (window == LEAD_IN) .5f else 1f)
    }
}
