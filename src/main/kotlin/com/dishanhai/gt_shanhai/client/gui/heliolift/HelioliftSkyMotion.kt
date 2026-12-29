package com.dishanhai.gt_shanhai.client.gui.heliolift

/** One clock per terminal. All visible strokes survive a change of destination, even mid-transition. */
internal class HelioliftSkyMotion {
    val weights = FloatArray(SkyStyle.entries.size - 1) // AUTO resolves to one of the illustrated layers.
    val tones = FloatArray(weights.size)
    private val from = FloatArray(weights.size)
    private var fromTone = 0f
    private var started = 0L
    private var moving = false

    var target = -1
        private set
    var reference = 0f
        private set
    var phase = 0f
        private set

    // Only the slow sky uses the glass texture's clock. Redraw transitions, layout changes and
    // pointer-driven selections immediately, including the first settled frame after a crossfade.
    private var previousDesk: HelioliftDesk? = null
    private var previousSplit = -1
    private var previousTarget = -1
    private var previousTone = -1f
    private var previousContrast = false
    private var previousQuiet = false
    private var wasMoving = false

    fun captureRate(desk: HelioliftDesk, quiet: Boolean, contrast: Boolean): Int {
        val redraw = moving || wasMoving || previousDesk !== desk || previousSplit != desk.split ||
            previousTarget != target || previousTone != reference || previousQuiet != quiet || previousContrast != contrast
        previousDesk = desk
        previousSplit = desk.split
        previousTarget = target
        previousTone = reference
        previousQuiet = quiet
        previousContrast = contrast
        wasMoving = moving
        return when {
            redraw -> 0
            quiet -> -1
            else -> 40
        }
    }

    fun sample(millis: Long, style: SkyStyle, star: ReferenceStar, quiet: Boolean) {
        val next = style.id
        require(next in weights.indices) { "Resolve automatic sky before sampling" }
        phase = helioliftPhase(millis, quiet)
        val tone = star.ordinal.toFloat()
        if (target < 0 || quiet) {
            target = next
            reference = tone
            tones.fill(tone)
            settle()
            return
        }

        // Advance the old trajectory first. A second click starts at this exact image.
        if (moving) {
            val elapsed = millis - started
            if (elapsed !in 0L until DURATION_MS) settle()
            else {
                val u = elapsed.toFloat() / DURATION_MS
                val progress = u * u * (3f - 2f * u)
                for (i in weights.indices) weights[i] = from[i] * (1f - progress)
                weights[target] += progress
                tones[target] = fromTone + (reference - fromTone) * progress
            }
        }
        if (next != target) {
            target = next
            reference = tone
            weights.copyInto(from)
            if (weights[next] == 0f) tones[next] = tone
            fromTone = tones[next]
            started = millis
            moving = true
        } else if (tone != reference) {
            // The highlight on the spectrum page follows the actual selection immediately.
            reference = tone
            fromTone = tone
            tones[next] = tone
        }
    }

    private fun settle() {
        weights.fill(0f)
        weights[target] = 1f
        tones[target] = reference
        moving = false
    }

    private companion object {
        const val DURATION_MS = 500L
    }
}
