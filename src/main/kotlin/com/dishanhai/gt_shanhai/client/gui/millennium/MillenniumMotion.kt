package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea
import com.dishanhai.sh_better_ui.client.gui.scaled.InterruptibleAnimation
import com.dishanhai.sh_better_ui.client.gui.scaled.InterruptibleAnimation.BlendCurve.SMOOTHSTEP
import com.dishanhai.sh_better_ui.client.gui.scaled.Spring
import com.dishanhai.sh_better_ui.client.gui.scaled.SpringTable
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences
import kotlin.math.roundToInt

/** Lens coordinates retain the rebasing trajectory. Selection paint uses only actual endpoint cells. */
internal class MillenniumMotion(private val travelMillis: Long = 180L) {
    /** One-shot UI accent, keyed by the selection or layer, never by the telemetry tick. */
    class Cue<T : Any>(private val duration: Long) {
        private var target: T? = null
        private var started = 0L

        fun reset() { target = null }

        fun frame(key: T, nowMillis: Long, reduced: Boolean): Float {
            if (key != target) {
                target = key
                started = nowMillis
            }
            if (reduced) started = nowMillis - duration
            val t = ((nowMillis - started).toFloat() / duration).coerceIn(0f, 1f)
            return t * t * (3f - 2f * t)
        }
    }

    /** Time starts with the first painted frame, so a cold shader compile can't eat the opening. */
    class Entrance {
        private var last = -1L
        private var skipRequested = false
        var elapsed = 0L
            private set
        val active get() = elapsed < MillenniumOpening.DURATION_MS

        // Keep consuming input until the first uncovered frame, even on double-click.
        fun requestSkip() { skipRequested = true }
        fun skip() { elapsed = MillenniumOpening.DURATION_MS }
        fun pause() { last = -1L }
        fun frame(nowMillis: Long, reduced: Boolean) {
            if (reduced || skipRequested) skip()
            if (!active) return
            if (last >= 0L) elapsed = (elapsed + (nowMillis - last).coerceAtLeast(0L))
                .coerceAtMost(MillenniumOpening.DURATION_MS)
            last = nowMillis
        }
    }

    private val travel = InterruptibleAnimation(Spring.INDICATOR)
    private val press = InterruptibleAnimation(Spring.INDICATOR)
    private var destination: WorkbenchArea? = null
    private var previous: WorkbenchArea? = null
    private var previousWeight = 0f
    private var rail: WorkbenchArea? = null
    private lateinit var start: WorkbenchArea
    lateinit var lens: WorkbenchArea
        private set
    val ready get() = destination != null
    val moving get() = travel.running() || press.running()
    val pressure get() = press.value()
    var pressIndex = -1
        private set

    fun weight(cell: WorkbenchArea): Float {
        val fading = if (travel.running()) previousWeight * (1f - travel.value()) else 0f
        return when (cell) {
            destination -> 1f - fading
            previous -> fading
            else -> 0f
        }
    }

    fun reset() {
        previous = null
        rail = null
        destination = null
        travel.snapTo(0f)
        press.snapTo(0f)
        pressIndex = -1
    }

    /** Map the last pose into a resized grid before the next frame, without advancing its clock. */
    fun rebase(old: WorkbenchArea, new: WorkbenchArea) {
        val target = destination ?: return
        if (old == new) return
        fun map(box: WorkbenchArea): WorkbenchArea {
            fun x(edge: Int) = new.x + ((edge - old.x) * new.width.toFloat() / old.width).roundToInt()
            fun y(edge: Int) = new.y + ((edge - old.y) * new.height.toFloat() / old.height).roundToInt()
            val left = x(box.x)
            val top = y(box.y)
            return WorkbenchArea(left, top, x(box.right) - left, y(box.bottom) - top)
        }
        lens = map(lens)
        previous = previous?.let(::map)
        if (travel.running()) {
            start = map(start)
            destination = map(target)
        } else {
            destination = lens
        }
    }

    fun frame(layout: MillenniumLayout, selected: Int, pressed: Int, reducedMotion: Boolean, nowNanos: Long) {
        rail?.let { rebase(it, layout.navigation) }
        rail = layout.navigation
        frame(layout.tabs[selected], reducedMotion, nowNanos)
        val nextIndex = when {
            reducedMotion -> -1
            pressed >= 0 -> pressed
            else -> pressIndex // retain the release highlight until it settles
        }
        if (nextIndex != pressIndex) {
            press.snapTo(0f)
            pressIndex = nextIndex
        }
        if (pressIndex >= 0) {
            press.step(pressed >= 0, false, nowNanos, 80L, 160L)
            if (pressed < 0 && !press.running()) pressIndex = -1
        }
    }

    fun frame(target: WorkbenchArea, reducedMotion: Boolean, nowNanos: Long): WorkbenchArea {
        if (!ready || reducedMotion) {
            if (travel.running()) travel.snapTo(1f)
            previous = null
            destination = target
            lens = target
        } else if (target != destination) {
            // Retarget from the last displayed rectangle, not from a previous page's endpoint.
            // The new page is visible immediately. A fast second press cannot resurrect a
            // faded endpoint or let its tint sweep through an unrelated row.
            previousWeight = weight(requireNotNull(destination)).coerceAtMost(.68f)
            previous = destination
            start = lens
            destination = target
            travel.snapTo(0f)
            if (start != target) travel.blendTo(1f, nowNanos / 1_000_000L, 0, travelMillis, SMOOTHSTEP)
        }
        if (!travel.running()) {
            // A rounded intermediate pose can already coincide with the new compact
            // tab. Adopt its actual hit rectangle even when there is no travel left.
            lens = target
            destination = target
        } else {
            val t = travel.sample(nowNanos / 1_000_000L)
            fun mix(a: Int, b: Int) = a + ((b - a) * t).roundToInt()
            val x = mix(start.x, target.x)
            val y = mix(start.y, target.y)
            lens = if (t == 1f) target else WorkbenchArea(x, y, mix(start.right, target.right) - x,
                mix(start.bottom, target.bottom) - y)
        }
        return lens
    }

    /**
     * Track the moving seam without making two pages' content visible together.
     * A change of destination revokes page input until its first complete, steady frame.
     * Retarget from the last displayed seam; navigation itself remains available.
     */
    class Pages {
        companion object { const val DURATION_MS = 168L }

        private val edges = FloatArray(MillenniumOpsPage.entries.size - 1)
        private val from = edges.copyOf()
        private val travel = InterruptibleAnimation(Spring.INDICATOR)
        private var selected = -1
        val moving get() = travel.running()
        private var presentedPage = -1

        fun invalidate() { presentedPage = -1 }

        fun present(page: Int, available: Boolean) {
            presentedPage = if (available && !moving && selected == page) page else -1
        }

        fun accepts(page: Int) = page >= 0 && page == presentedPage && page == selected && !moving

        fun reset() {
            invalidate()
            selected = -1
            travel.snapTo(1f)
        }

        fun frame(page: Int, reduced: Boolean, nowNanos: Long) {
            val now = nowNanos / 1_000_000L
            if (page != selected) invalidate()
            if (selected < 0 || reduced) {
                travel.snapTo(1f)
            } else if (page != selected) {
                edges.copyInto(from)
                travel.snapTo(0f)
                travel.blendTo(1f, now, 0, DURATION_MS, SMOOTHSTEP)
            } else if (!moving) return
            selected = page
            val t = travel.sample(now)
            for (i in edges.indices) {
                val end = if (i < page) 1f else 0f
                edges[i] = from[i] + (end - from[i]) * t
            }
        }

        fun clip(index: Int, bounds: WorkbenchArea): WorkbenchArea {
            fun edge(i: Int) = (edges[i] * bounds.height).roundToInt()
            val top = if (index == edges.size) 0 else edge(index)
            val bottom = if (index == 0) bounds.height else edge(index - 1)
            return bounds.copy(y = bounds.y + top, height = bottom - top)
        }

        // The glass and the controls lift together. Keep the model projection fixed.
        fun lift(clip: WorkbenchArea, bounds: WorkbenchArea): Int {
            val distance = minOf(8, bounds.height / 11)
            return ((clip.y - bounds.y + clip.bottom - bounds.bottom) * distance.toFloat() / bounds.height).roundToInt()
        }
    }

    /** Mechanical feedback only. Never infer success or change a hit box from a spring. */
    class Touch {
        private val hover = SpringTable<String>(Spring.HOVER)
        private val pressure = SpringTable<String>(Spring.INDICATOR)
        private var time = 0L
        var animateHover = true
            private set
        var animatePress = true
            private set
        private var nextSweep = 0L

        fun beginConfigured(now: Long, reduced: Boolean) {
            val feedback = UiPreferences.configured().feedback()
            begin(now, reduced, feedback.hoverAnimation(), feedback.pressAnimation())
        }

        fun begin(now: Long, reduced: Boolean, hoverMotion: Boolean = true, pressMotion: Boolean = true) {
            time = now / 1_000_000L
            if (animateHover && (reduced || !hoverMotion)) hover.clear()
            if (animatePress && (reduced || !pressMotion)) pressure.clear()
            animateHover = !reduced && hoverMotion
            animatePress = !reduced && pressMotion
            if (time >= nextSweep) {
                hover.sweep(time)
                pressure.sweep(time)
                nextSweep = time + 1500L
            }
        }

        fun clear() {
            hover.clear()
            pressure.clear()
        }

        fun value(id: String, hot: Boolean, down: Boolean): Float {
            val light = if (!animateHover) (if (hot) 1f else 0f) else if (hot || hover.contains(id))
                hover.follow(id, if (hot) 1f else 0f, time).coerceIn(0f, 1f) else 0f
            if (!animatePress) return maxOf(if (hot) .24f else 0f, light)
            if (down && !pressure.contains(id)) pressure.start(id, 1f, 1f, time, 0)
            val depth = if (down || pressure.contains(id))
                pressure.follow(id, if (down) 1f else 0f, time).coerceIn(0f, 1f) else 0f
            return maxOf(if (hot) .24f else 0f, light) + if (down) 1f else depth
        }
    }

    /** One instance per drawer. While closing the visible strip occludes input but owns no actions. */
    class Panel(private val opening: Long = 190L, private val closing: Long = 170L) {
        private val reveal = InterruptibleAnimation(Spring.STAGGER)
        private var last = 0L
        private var clock = 0L
        private var until = 0L
        val value get() = reveal.value()
        // Readouts enter after their sampled substrate and withdraw before it vanishes.
        val readingInk get() = ((value - .24f) / .76f).coerceIn(0f, 1f)
        val moving get() = reveal.running()
        val speed get() = reveal.velocity()
        fun reset() = reveal.snapTo(0f)
        fun frame(open: Boolean, reducedMotion: Boolean, nowNanos: Long): Float {
            val now = nowNanos / 1_000_000L
            val goal = if (open) 1f else 0f
            val elapsed = (now - last).coerceAtLeast(0L)
            last = now
            if (reducedMotion) {
                reveal.snapTo(goal)
            } else if (goal != reveal.target()) {
                // Do not advance an unseen frame on reversal. UUK's REVERSE turns the last sampled
                // velocity toward the new goal without restarting from rest or replaying an endpoint.
                val duration = if (open) opening else closing
                until = clock + duration
                if (goal == value) reveal.snapTo(goal)
                else if (moving) reveal.transitionTo(goal, clock, InterruptibleAnimation.Policy.REVERSE, 0)
                else reveal.blendTo(goal, clock, 0, duration, SMOOTHSTEP)
            } else if (moving) {
                clock += elapsed
                if (clock >= until) reveal.finish()
                else if (reveal.sample(clock) !in 0f..1f) reveal.finish()
            }
            return value
        }

        /** The whole sheet translates. The aperture and hit tests use its clipped pose. */
        fun right(area: WorkbenchArea) = area.moved(area.width - (area.width * value).roundToInt(), 0)
        fun up(area: WorkbenchArea) = area.moved(0, area.height - (area.height * value).roundToInt())

        fun visible(area: WorkbenchArea, fromRight: Boolean): WorkbenchArea? {
            val w = (area.width * value).roundToInt()
            if (w <= 0) return null
            if (w == area.width) return area
            return area.copy(x = if (fromRight) area.right - w else area.x, width = w)
        }
    }
}

private fun InterruptibleAnimation.step(open: Boolean, reduced: Boolean, nowNanos: Long,
                                        opening: Long, closing: Long): Float {
    val goal = if (open) 1f else 0f
    val now = nowNanos / 1_000_000L
    if (reduced) {
        if (running() || value() != goal) snapTo(goal)
    } else if (goal != target()) {
        // blendTo samples the previous target at 'now'. Don't show an unseen endpoint after a stall.
        if (running()) snapTo(value())
        if (goal != value()) blendTo(goal, now, 0, if (open) opening else closing, SMOOTHSTEP)
    }
    return if (running()) sample(now) else value()
}
