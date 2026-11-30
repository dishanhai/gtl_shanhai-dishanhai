package com.dishanhai.gt_shanhai.client.guide

/** Input sampled from the platform. A consumed press stays latched across screen changes. */
internal class KnowledgeHold {
    private var subject: Any? = null
    private var started = 0L
    private var waitRelease = false
    var progress = 0f
        private set

    fun sample(now: Long, down: Boolean, focused: Boolean, target: Any?, durationMs: Int,
               primaryDown: Boolean = down): Boolean {
        if (!focused) {
            cancel()
            return false
        }
        if (!primaryDown) {
            release()
            return false
        }
        if (waitRelease) return false
        if (!down || target == null || subject != null && subject != target) {
            cancel()
            if (down && target == null) waitRelease = true
            return false
        }
        if (subject != target) {
            subject = target
            started = now
        }
        progress = ((now - started).coerceAtLeast(0) / (durationMs * 1_000_000.0)).toFloat().coerceIn(0f, 1f)
        if (progress < 1f) return false
        waitRelease = true
        return true
    }

    fun isTracking(target: Any?) = subject != null && subject == target

    fun cancel() {
        if (subject != null) waitRelease = true
        subject = null
        progress = 0f
    }

    fun release() {
        cancel()
        waitRelease = false
    }
}
