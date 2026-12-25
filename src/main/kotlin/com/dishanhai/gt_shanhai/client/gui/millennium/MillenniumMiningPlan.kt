package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTelemetry.Snapshot
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.Tag

internal data class MiningOrder(val key: String, val action: String, val value: Int, val revision: Long) {
    val purchase get() = action.startsWith("buy")
    val needsReview get() = purchase || action == "enable" && value == 1

    fun current(tag: CompoundTag) = revision >= 0 && revision < Long.MAX_VALUE - 1 &&
        tag.contains("Revision", Tag.TAG_LONG.toInt()) && tag.getLong("Revision") == revision &&
        tag.getString("Status").let { it.isNotBlank() && it != "damaged" }

    fun allowed(sample: Snapshot) = sample.canControl() && sample.research().access() == "write" &&
        current(sample.mining())
}

/** One review and one receipt per menu. A new block, higher balance or newer sample is not an acknowledgement. */
internal class MillenniumMiningPlan {
    var review: MiningOrder? = null
        private set
    var feedback = ""
        private set
    var submitted: MiningOrder? = null
        private set
    private var number = 0
    private var sent = 0L
    private var tick = 0L
    private var displayUntil = 0L
    val pending get() = number > 0 && feedback != "timeout"
    fun showFeedback(now: Long) = pending || feedback.isNotEmpty() && now < displayUntil

    fun cancel() { review = null }

    fun act(order: MiningOrder, confirm: Boolean, sampleTick: Long, now: Long, send: (MiningOrder) -> Int) {
        if (pending || review != null && review != order) return
        if (confirm && review != order) return
        if (order.needsReview && !confirm) {
            review = order
            feedback = ""
            submitted = null
            number = 0
            return
        }
        review = null
        submitted = order
        tick = sampleTick
        sent = now
        number = send(order)
        feedback = if (number > 0) "pending" else "unsent"
        displayUntil = now + 4_000
    }

    fun update(tag: CompoundTag, access: Boolean, sampleTick: Long, now: Long) {
        val proposal = review
        if (proposal != null && (!access || !proposal.current(tag))) {
            review = null
            feedback = if (access) "stale" else "denied"
            displayUntil = now + 4_000
        }
        if (number <= 0) return
        val result = tag.getString("Result")
        if (number == tag.getInt("Request") && result.isNotEmpty()) {
            feedback = when (result) {
                "ok", "denied", "stale", "funds" -> result
                else -> "invalid"
            }
            number = 0
            displayUntil = now + 4_000
        } else if (now - sent > 5_000 && sampleTick > tick) {
            // Leave the old number alive for a late reply until a new request or review replaces it.
            if (feedback != "timeout") displayUntil = now + 4_000
            feedback = "timeout"
        }
    }
}

/** Powers of two from the smallest payable hash to the hatch ceiling, plus a zero draw setting. */
internal fun miningLimit(limit: Long, raise: Boolean): Int {
    if (raise && limit < 131_072) return 131_072
    if (!raise && limit <= 131_072) return 0
    return if (raise) minOf(536_870_912L, limit.coerceAtMost(536_870_912).takeHighestOneBit() * 2).toInt()
    else (limit - 1).takeHighestOneBit().coerceAtMost(536_870_912).toInt()
}

/** Star positions 03, 07 and 11 form the high, middle and low ternary digits. */
internal fun miningColors(id: Int) = listOf(id / 9, id / 3 % 3, id % 3)
