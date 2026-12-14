package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea
import com.dishanhai.sh_better_ui.client.gui.scaled.InterruptibleAnimation
import com.dishanhai.sh_better_ui.client.gui.scaled.InterruptibleAnimation.BlendCurve.SMOOTHSTEP
import com.dishanhai.sh_better_ui.client.gui.scaled.Spring
import kotlin.math.roundToInt

/** Only the decorative lens travels. The host updates the actual page and hit rectangles immediately. */
internal class MillenniumMotion {
    private val travel = InterruptibleAnimation(Spring.INDICATOR)
    private val press = InterruptibleAnimation(Spring.INDICATOR)
    private var destination: WorkbenchArea? = null
    private var rail: WorkbenchArea? = null
    private lateinit var start: WorkbenchArea
    lateinit var lens: WorkbenchArea
        private set
    val ready get() = destination != null
    val moving get() = travel.running() || press.running()
    val pressure get() = press.value()
    var pressIndex = -1
        private set

    fun reset() {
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
            destination = target
            lens = target
        } else if (target != destination) {
            // Retarget from the last displayed rectangle, not from a previous page's endpoint.
            start = lens
            destination = target
            travel.snapTo(0f)
            if (start != target) travel.blendTo(1f, nowNanos / 1_000_000L, 0, 220L, SMOOTHSTEP)
        }
        if (travel.running()) {
            val t = travel.sample(nowNanos / 1_000_000L)
            fun mix(a: Int, b: Int) = a + ((b - a) * t).roundToInt()
            val x = mix(start.x, target.x)
            val y = mix(start.y, target.y)
            lens = if (t == 1f) target else WorkbenchArea(x, y, mix(start.right, target.right) - x,
                mix(start.bottom, target.bottom) - y)
        }
        return lens
    }

    /** One instance per drawer. While closing the visible strip occludes input but owns no actions. */
    class Panel {
        private val reveal = InterruptibleAnimation(Spring.PANEL)
        val value get() = reveal.value()
        val moving get() = reveal.running()
        fun reset() = reveal.snapTo(0f)
        fun frame(open: Boolean, reducedMotion: Boolean, nowNanos: Long) =
            reveal.step(open, reducedMotion, nowNanos, 260L, 240L)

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
