package com.dishanhai.gt_shanhai.client.gui.chaos

/** Wall-clock UI transitions, independent of world ticks and telemetry repainting. */
internal object ChaosInteractionMotion {
    private fun ease(now: Long, start: Long, duration: Float): Float {
        val remaining = 1f - ((now - start) / duration).coerceIn(0f, 1f)
        return 1f - remaining * remaining * remaining
    }

    fun reveal(now: Long, start: Long): Float = if (start < 0L) 1f else ease(now, start, 230f)
    fun press(now: Long, start: Long): Float = if (start < 0L) 0f else 1f - ease(now, start, 210f)

    fun tint(from: Int, to: Int, weight: Float): Int {
        if (weight <= 0f) return from
        if (weight >= 1f) return to
        fun byte(shift: Int): Int {
            val a = (from ushr shift) and 255
            val b = (to ushr shift) and 255
            return (a + (b - a) * weight).toInt() shl shift
        }
        return byte(24) or byte(16) or byte(8) or byte(0)
    }

    class Hover {
        private var start = 0L
        private var from = 0f
        private var goal = 0f

        fun level(target: Float, now: Long, reduced: Boolean): Float {
            if (reduced) {
                from = target
                goal = target
                return target
            }
            val current = from + (goal - from) * ease(now, start, 145f)
            if (target != goal) {
                from = current
                goal = target
                start = now
            }
            return current
        }
    }

    class Reveal {
        private var shown: Any? = null
        private var start = -1L

        fun frame(identity: Any, now: Long, reduced: Boolean): Float {
            if (identity != shown) {
                shown = identity
                start = now
            }
            if (reduced) start = -1L
            return reveal(now, start)
        }

        fun hideIf(hidden: Boolean) {
            if (hidden) shown = null
        }
    }
}
