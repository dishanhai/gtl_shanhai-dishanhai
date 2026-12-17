package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.client.gui.millennium.MillenniumWorkView.*
import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea
import com.dishanhai.sh_better_ui.client.gui.scaled.InterruptibleAnimation
import com.dishanhai.sh_better_ui.client.gui.scaled.InterruptibleAnimation.BlendCurve.SMOOTHSTEP
import com.dishanhai.sh_better_ui.client.gui.scaled.Spring
import net.minecraft.client.gui.GuiGraphics
import kotlin.math.abs
import kotlin.math.roundToInt

internal fun millenniumReadingInk(reveal: Float, row: Int): Float {
    val t = ((reveal - row * .06f) / .58f).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/** One entrance per service or direction change. Polling, list scrolling and cursor movement
 * never replay it. The animation decorates the instruments, never the measured quantities. */
internal class MillenniumWorkMotion {
    private var page: MillenniumOpsPage? = null
    private var view: MillenniumWorkView? = null
    private var direction = 0
    private var start = 0L
    private var elapsed = 0L
    private var live = false

    fun leave() { page = null }

    fun frame(page: MillenniumOpsPage, view: MillenniumWorkView?, direction: Int, now: Long,
              reduced: Boolean, working: Boolean): Boolean {
        val changed = page != this.page || view != this.view || direction != this.direction
        if (changed) {
            this.page = page
            this.view = view
            this.direction = direction
            start = now
        }
        // Switching accessibility preferences off must not bring back a retired entrance.
        if (reduced) start = now - 500_000_000L
        elapsed = (now - start).coerceAtLeast(0L) / 1_000_000L
        live = working && !reduced
        return changed
    }

    fun reveal(index: Int = 0): Float {
        if (elapsed >= 480) return 1f
        val delay = when (view) {
            LIVE_FACE, DESIGN_FACE -> (abs(index / 3 - 1) + abs(index % 3 - 1)) * 58
            MACHINE_COMMANDS -> index / 2 * 46
            ITEM_TRAY, CANDIDATE_HATCHES -> index * 17
            EVIDENCE_STACK, DIAGNOSIS_CHECK -> index * 37
            null -> index * 61
            else -> index * 26
        }
        val t = ((elapsed - minOf(158, delay)) / 300f).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    // A short reflection can only travel over the already-paid section, including at wrap.
    fun highlight(width: Int): Int? {
        if (!live || width < 5) return null
        val position = (elapsed % 2100L) / 1650f
        return if (position >= 1f) null else ((width - 1) * position).roundToInt()
    }

    fun highlight(g: GuiGraphics, x: Int, y: Int, width: Int, height: Int) {
        val center = highlight(width) ?: return
        val radius = minOf(16, width / 3)
        for (i in 1..3) {
            val half = i * radius / 3
            val left = maxOf(center - half, 0)
            val right = minOf(center + half + 1, width)
            g.fill(x + left, y, x + right, y + height, 0x4dffffff)
        }
    }
}

/** One track for the shared card edges. A second fold can leave a neighbour's target
 * unchanged but must retime it too, otherwise the adjacent headers can overlap. */
internal class MillenniumHomeMotion {
    private val travel = InterruptibleAnimation(Spring.STAGGER, 1f)
    private var from = emptyList<WorkbenchArea>()
    private var cards = emptyList<WorkbenchArea>()
    private var target = emptyList<WorkbenchArea>()
    private var bounds: WorkbenchArea? = null
    fun frame(area: WorkbenchArea, home: MillenniumWorkHome, now: Long, reduced: Boolean) {
        val time = now / 1_000_000L
        if (reduced || bounds != area) {
            bounds = area
            target = home.groups
            travel.snapTo(1f)
        } else if (target != home.groups) {
            from = cards
            target = home.groups
            travel.snapTo(0f)
            if (from != target) travel.blendTo(1f, time, 0, 195L, SMOOTHSTEP)
        }
        val t = if (travel.running()) travel.sample(time) else 1f
        if (!travel.running()) {
            cards = target
            return
        }
        fun edge(i: Int) = from[i].bottom + ((target[i].bottom - from[i].bottom) * t).roundToInt()
        cards = List(target.size) { i ->
            val top = if (i == 0) area.y else edge(i - 1) + home.gap
            target[i].copy(y = top, height = edge(i) - top)
        }
    }

    fun card(i: Int) = cards[i]
    fun moving(i: Int) = travel.running() && from[i] != target[i]
}
