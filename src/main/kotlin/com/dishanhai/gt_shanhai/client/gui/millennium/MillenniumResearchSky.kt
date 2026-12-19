package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.MillenniumSkies
import kotlin.random.Random

/** One render-thread timeline for the terminal and its research board. Times are monotonic milliseconds. */
object MillenniumResearchSky {
    private val cycle = MillenniumSkyCycle(Random.Default)

    @JvmStatic fun enter(now: Long) = cycle.enter(now)
    @JvmStatic fun change(now: Long, force: Boolean) = cycle.change(now, force)
    @JvmStatic fun update(mode: Int, now: Long, reduced: Boolean, busy: Boolean): Int =
        cycle.update(mode, now, reduced, busy)
    @JvmStatic fun previous(): Int = cycle.previous
    @JvmStatic fun transition(): Float = cycle.transition
    @JvmStatic fun style(): Int = cycle.style
}

internal class MillenniumSkyCycle(private val random: Random) {
    private companion object {
        const val FADE_MS = 1_600L
        const val PAGE_MS = 8_000L
        const val DWELL_MS = 45_000L
        const val STYLES = 5
    }

    private var opening: Long? = null
    private var requested = false
    private var applied = -1
    private var target = MillenniumSkies.DARK
    private var lastTheme = -1
    private var lastStyle = -1
    private var started = 0L
    private var settled = 0L
    var previous = target
        private set
    var transition = 1f
        private set
    val style get() = lastStyle.coerceAtLeast(0)

    fun enter(now: Long) {
        opening = now
        requested = false
    }

    fun change(now: Long, force: Boolean) {
        if (force || now - (opening ?: started) >= PAGE_MS) requested = true
    }

    /** Route an index around the excluded position without retrying or biasing either neighbour. */
    private fun draw(count: Int, exclude: Int): Int {
        if (exclude < 0) return random.nextInt(count)
        val choice = random.nextInt(count - 1)
        return if (choice < exclude) choice else choice + 1
    }

    private fun start(mode: Int, now: Long, reduced: Boolean, from: Int) {
        applied = mode
        started = now
        val themes = MillenniumSkies.THEMES
        target = if (mode == MillenniumSkies.AUTO) themes[draw(themes.size, themes.indexOf(lastTheme))] else mode
        if (target != MillenniumSkies.DARK) lastTheme = target
        if (reduced || from == target) {
            settle(now)
        } else {
            previous = from
            transition = 0f
            lastStyle = draw(STYLES, lastStyle)
        }
    }

    private fun settle(now: Long) {
        previous = target
        transition = 1f
        settled = now
    }

    fun update(mode: Int, now: Long, reduced: Boolean, busy: Boolean): Int {
        val preference = if (mode in 0..MillenniumSkies.LAST) mode else MillenniumSkies.AUTO
        if (preference != MillenniumSkies.AUTO) requested = false
        val entry = opening
        if (entry != null || applied < 0) {
            opening = null
            start(preference, minOf(now, entry ?: now), reduced, MillenniumSkies.DARK)
        }
        if (reduced || now < started) {
            // Do not catch up on timed changes when motion is enabled again.
            if (now < started) started = now
            settle(now)
        } else if (transition < 1f) {
            val elapsed = now - started
            if (elapsed < FADE_MS) {
                val t = elapsed.toFloat() / FADE_MS
                transition = t * t * (3f - 2f * t)
                return target
            }
            settle(started + FADE_MS)
        }

        // Keep both textures and the effect stable throughout a fade. At its boundary
        // use the latest explicit setting, or at most one queued Auto request.
        val due = !reduced && now - settled >= DWELL_MS
        if (preference != applied || preference == MillenniumSkies.AUTO && !busy && (requested || due)) {
            requested = false
            start(preference, now, reduced, target)
        }
        return target
    }
}
