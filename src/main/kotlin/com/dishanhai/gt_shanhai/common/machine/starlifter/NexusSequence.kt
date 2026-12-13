// Author: dishanhai
package com.dishanhai.gt_shanhai.common.machine.starlifter

import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.NexusOpening
import com.dishanhai.sh_better_ui.client.api.ShBetterUiApi.motion
import com.dishanhai.sh_better_ui.client.gui.scaled.InterruptibleAnimation.BlendCurve.LINEAR
import com.dishanhai.sh_better_ui.client.gui.scaled.Spring
import kotlin.math.roundToLong

/** Samples all opening and closing channels from one UUK track. Loading never drives this clock. */
internal class NexusSequence(private val cue: (NexusCue) -> Unit) : AutoCloseable {
    enum class State { CLOSED, ACTIVATING, EXPANDING, REVEALING, INTERACTIVE, SUSPENDING }

    enum class Access(val duration: Long, private val edits: IntArray? = null) {
        FIRST_ACCESS(2100),
        FULL_ACCESS(2100),
        SESSION_FIRST_ACCESS(360),
        QUICK_ACCESS(360),
        DIRECT_ACCESS(360),
        VERSION_UPGRADE(820, intArrayOf(0, 84, 165, 261, 366, 647, 820)),
        REDUCED_MOTION(80),
        DISABLED(0);

        val cinematic get() = this == FIRST_ACCESS || this == FULL_ACCESS || edits != null

        /** Each cut has its own length. Shorter sequences preserve the poses and edit the beats. */
        fun filmTime(progress: Float): Float {
            val elapsed = progress * duration
            val cuts = if (this == FIRST_ACCESS || this == FULL_ACCESS) FULL_CUT else edits ?: return elapsed
            val index = (1 until cuts.size).firstOrNull { elapsed <= cuts[it] } ?: return FILM.last().toFloat()
            return mix(FILM[index - 1].toFloat(), FILM[index].toFloat(),
                (elapsed - cuts[index - 1]) / (cuts[index] - cuts[index - 1]))
        }
    }

    data class Frame(
        val dim: Float = 0f,
        val horizontal: Float = 0f,
        val vertical: Float = 0f,
        val header: Float = 0f,
        val tree: Float = 0f,
        val reader: Float = 0f,
        val inspector: Float = 0f,
        val footer: Float = 0f,
        val art: Float = 0f,
        val dock: Float = 0f,
        val mark: Float = 0f,
        val source: Float = 0f,
        val veil: Float = 0f,
        val film: Float = 0f
    ) {
        fun interpolate(to: Frame, amount: Float) = Frame(
            mix(dim, to.dim, amount), mix(horizontal, to.horizontal, amount), mix(vertical, to.vertical, amount),
            mix(header, to.header, amount), mix(tree, to.tree, amount), mix(reader, to.reader, amount),
            mix(inspector, to.inspector, amount), mix(footer, to.footer, amount), mix(art, to.art, amount),
            mix(dock, to.dock, amount), mix(mark, to.mark, amount), mix(source, to.source, amount),
            mix(veil, to.veil, amount), film
        )
    }

    private val track = motion().animation(Spring.PANEL, 0f)
    private var from: Frame? = null
    private var target = ONLINE
    private var speed = 100
    private var lastBeat = -1
    private var speedEstimate = 0f
    private var bridgeMomentum = 0f
    private var sampledAt = Long.MIN_VALUE
    var access = Access.DISABLED
        private set
    var state = State.CLOSED
        private set
    var frame = CLOSED
        private set
    // A render can reach the last closing frame before the next client tick pops the screen.
    // Disabled animations pop synchronously and never leave a frame in this state.
    val awaitingRemoval get() = state == State.CLOSED && access != Access.DISABLED
    val canSkip get() = access.cinematic && from == null && state in OPENING

    fun open(mode: Access, now: Long, speedPercent: Int, anchored: Boolean) {
        access = mode
        speed = speedPercent.coerceAtLeast(1)
        lastBeat = -1
        target = ONLINE
        from = null
        sampledAt = Long.MIN_VALUE
        if (mode == Access.DISABLED) {
            frame = ONLINE
            state = State.INTERACTIVE
            return
        }
        val duration = if (mode == Access.REDUCED_MOTION) 80 else duration(mode.duration)
        start(now, duration)
        state = if (mode.cinematic) State.ACTIVATING else State.EXPANDING
        frame = if (mode.cinematic) cinematic(0f) else quick(0f, anchored)
        when (mode) {
            Access.DIRECT_ACCESS -> cue(NexusCue.ARCHIVE_TRANSITION)
            Access.QUICK_ACCESS, Access.SESSION_FIRST_ACCESS -> cue(NexusCue.QUICK_OPEN)
            else -> Unit
        }
    }

    fun sample(now: Long, anchored: Boolean): Frame {
        if (state == State.CLOSED || state == State.INTERACTIVE || now == sampledAt) return frame
        val previous = frame
        val p = track.sample(now).coerceIn(0f, 1f)
        val bridge = from
        frame = when {
            p >= 1f -> target
            bridge != null -> bridge.interpolate(target, ease(p) + bridgeMomentum * p * (1f - p) * (1f - p))
            access.cinematic -> cinematic(access.filmTime(p))
            else -> quick(p, anchored)
        }
        if (sampledAt != Long.MIN_VALUE && now > sampledAt) {
            speedEstimate = (frame.horizontal - previous.horizontal) / (now - sampledAt)
        }
        sampledAt = now
        if (state == State.SUSPENDING) {
            if (p >= 1f) state = State.CLOSED
        } else {
            state = when {
                p >= 1f -> State.INTERACTIVE
                access.cinematic && bridge == null && frame.film < 2600 -> State.ACTIVATING
                frame.reader <= 0f -> State.EXPANDING
                else -> State.REVEALING
            }
            if (access.cinematic && bridge == null) advanceBeat()
        }
        if (p >= 1f) from = null
        return frame
    }

    fun skip(now: Long): Boolean {
        if (!canSkip) return false
        bridge(now, ONLINE, State.REVEALING, duration(250))
        cue(NexusCue.SPATIAL_EXPAND)
        return true
    }

    fun suspend(now: Long, anchored: Boolean) {
        if (state == State.CLOSED || state == State.SUSPENDING) return
        sample(now, anchored)
        cue(NexusCue.CLOSE)
        if (access == Access.DISABLED) {
            state = State.CLOSED
            frame = CLOSED
            return
        }
        val reduced = access == Access.REDUCED_MOTION
        val end = if (reduced) ONLINE.copy(dim = 0f, veil = 1f) else CLOSED.copy(
            dock = frame.dock, film = frame.film, source = if (anchored && frame.source > 0f) 1f else 0f
        )
        bridge(now, end, State.SUSPENDING, if (reduced) 80 else duration(180))
    }

    fun reopen(now: Long, anchored: Boolean): Boolean {
        if (state != State.SUSPENDING && !awaitingRemoval) return false
        sample(now, anchored)
        bridge(now, ONLINE, State.REVEALING, if (access == Access.REDUCED_MOTION) 80 else duration(250))
        cue(NexusCue.QUICK_OPEN)
        return true
    }

    private fun bridge(now: Long, to: Frame, next: State, duration: Long) {
        val travel = kotlin.math.abs(to.horizontal - frame.horizontal)
        bridgeMomentum = if (travel > .001f) (kotlin.math.abs(speedEstimate) * duration / travel).coerceAtMost(2f) else 0f
        from = frame
        target = to
        state = next
        start(now, duration)
    }

    private fun start(now: Long, duration: Long) {
        track.snapTo(0f)
        track.blendTo(1f, now, 0, duration, LINEAR)
    }

    private fun advanceBeat() {
        val beat = when {
            frame.film >= 2600 -> 4
            frame.film >= 1850 -> 3
            frame.film >= 1150 -> 2
            frame.film >= 450 -> 1
            frame.film >= 80 -> 0
            else -> -1
        }
        if (beat > lastBeat) {
            lastBeat = beat
            cue(BEATS[beat])
        }
    }

    private fun duration(base: Long) = (base * 100.0 / speed).roundToLong().coerceAtLeast(1)
    override fun close() {
        state = State.CLOSED
        access = Access.DISABLED
        track.close()
    }

    companion object {
        private val FULL_CUT = intArrayOf(0, 180, 450, 950, 1350, 1800, 2100)
        private val FILM = intArrayOf(0, 450, 1150, 1850, 2600, 3350, 3800)
        private val BEATS = arrayOf(NexusCue.ACTIVATION, NexusCue.LOGO, NexusCue.NETWORK, NexusCue.IDENTITY, NexusCue.SPATIAL_EXPAND)
        private val OPENING = setOf(State.ACTIVATING, State.EXPANDING, State.REVEALING)
        val CLOSED = Frame()
        val ONLINE = Frame(1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, dock = 1f, mark = 1f, film = 3800f)

        fun choose(direct: Boolean, policy: NexusOpening, disabled: Boolean, reduced: Boolean,
                   confirmed: String?, version: String?, session: Boolean): Access = when {
            disabled || policy == NexusOpening.OFF -> Access.DISABLED
            reduced -> Access.REDUCED_MOTION
            direct -> Access.DIRECT_ACCESS
            policy == NexusOpening.FULL -> Access.FULL_ACCESS
            policy == NexusOpening.QUICK -> Access.QUICK_ACCESS
            confirmed == null -> Access.FIRST_ACCESS
            version != null && confirmed != version -> Access.VERSION_UPGRADE
            !session -> Access.SESSION_FIRST_ACCESS
            else -> Access.QUICK_ACCESS
        }

        fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t
        fun ease(t: Float) = t * t * (3f - 2f * t)
        fun section(value: Float, start: Int, end: Int) = ease(((value - start) / (end - start)).coerceIn(0f, 1f))

        private fun cinematic(t: Float) = Frame(
            dim = .83f * section(t, 0, 450) + .17f * section(t, 2550, 3320),
            horizontal = section(t, 2600, 3330), vertical = section(t, 2640, 3350),
            header = section(t, 2740, 3300), tree = section(t, 2840, 3400),
            reader = section(t, 3320, 3760), inspector = section(t, 3080, 3650), footer = section(t, 3440, 3800),
            art = section(t, 0, 390) * (1f - section(t, 3050, 3750)),
            dock = section(t, 2600, 3280), mark = section(t, 450, 570), film = t
        )
    }

    private fun quick(p: Float, anchored: Boolean): Frame {
        if (access == Access.REDUCED_MOTION) return ONLINE.copy(dim = p, veil = 1f - ease(p))
        val time = p * 1000
        return Frame(section(time, 0, 950), section(time, 0, 1000), section(time, 20, 1000),
            section(time, 60, 700), section(time, 200, 850), section(time, 230, 970),
            section(time, 270, 970), section(time, 410, 1000), dock = 1f,
            source = if (anchored) 1f - ease(p) else 0f)
    }
}
