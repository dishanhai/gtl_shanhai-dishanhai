package com.dishanhai.gt_shanhai.client.gui.terminal

import com.dishanhai.gt_shanhai.client.gui.millennium.MillenniumMotion
import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea

/** Visual state belongs to this open desk. Input and server receipts never wait for an animation. */
internal class ProductionMotion {
    val rail = MillenniumMotion(190L)
    val touch = MillenniumMotion.Touch()
    private val route = MillenniumMotion.Cue<String>(280L)
    private val reading = MillenniumMotion.Cue<Long>(260L)
    private val response = MillenniumMotion.Cue<String>(420L)
    private var now = 0L
    private var still = false
    private var reveal = 1f
    var sampleLight = 0f
        private set

    fun frame(tab: WorkbenchArea, page: String, sample: Long, millis: Long, reduced: Boolean) {
        now = millis
        still = reduced
        rail.frame(tab, reduced, now * 1_000_000L)
        reveal = route.frame(page, now, reduced)
        sampleLight = if (sample == Long.MIN_VALUE) 0f else 1f - reading.frame(sample, now, reduced)
    }

    // Stagger only the reflected edge. Labels and filled hit areas appear in full on the first frame.
    fun sheen(row: Int): Float {
        val t = (reveal * 1.45f - row.coerceIn(0, 8) * .055f).coerceIn(0f, 1f)
        return 4f * t * (1f - t)
    }

    fun receipt(state: String): Float {
        val settled = response.frame(state, now, still)
        return if (state == "accepted" || state == "rejected" || state == "invalid") 1f - settled else 0f
    }
}
