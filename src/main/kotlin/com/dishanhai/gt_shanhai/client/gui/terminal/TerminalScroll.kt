package com.dishanhai.gt_shanhai.client.gui.terminal

import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea
import com.dishanhai.sh_better_ui.kernel.api.layout.VerticalScroll
import net.minecraft.client.gui.GuiGraphics
import kotlin.math.roundToInt

/** Adapter for the UUK thumb in an immediate-mode menu. The page owns the actual row or pixel offset. */
internal class TerminalScroll {
    private val scroll = VerticalScroll()
    private var track: WorkbenchArea? = null
    val dragging get() = scroll.dragging()
    val position get() = scroll.offset().roundToInt()

    fun bind(box: WorkbenchArea, first: Int, visible: Int, limit: Int): Int {
        if (limit <= 0 || visible <= 0 || box.height <= 8) {
            val restored = if (dragging) cancel() else first
            hide()
            return restored.coerceIn(0, limit.coerceAtLeast(0))
        }
        // UUK rolls back a drag when a live update changes the scroll range.
        // Never write the page's transient drag offset back over that rollback.
        val captured = dragging
        track = box
        scroll.resize(visible.toDouble(), visible.toDouble() + limit)
        if (!captured) scroll.scrollTo(first.toDouble())
        return position
    }

    fun hide() {
        scroll.endDrag()
        track = null
    }

    fun hit(x: Double, y: Double) = track?.contains(x, y) == true

    fun press(x: Double, y: Double): Boolean {
        val box = track ?: return false
        return box.contains(x, y) && scroll.beginDrag(y - box.y, box.height)
    }

    fun drag(y: Double, release: Boolean = false): Int {
        track?.let { scroll.dragTo(y - it.y, it.height) }
        if (release) scroll.endDrag()
        return position
    }

    fun cancel(): Int {
        scroll.cancelDrag()
        return position
    }

    fun draw(g: GuiGraphics, hover: Boolean, rail: Int, accent: Int, highlight: Int) {
        val box = track ?: return
        val x = box.x + box.width / 2
        val top = box.y + scroll.thumbTop(box.height)
        val bottom = top + scroll.thumbHeight(box.height)
        val active = dragging || hover
        val half = if (active) 2 else 1
        g.fill(x - 1, box.y, x + 1, box.bottom, rail)
        g.fill(x - half, top, x + half, bottom, if (active) highlight else accent)
        if (bottom - top >= 14) {
            val mid = (top + bottom) / 2
            g.fill(x - half, mid - 2, x + half, mid - 1, 0x77202a42)
            g.fill(x - half, mid + 1, x + half, mid + 2, 0x77202a42)
        }
    }
}
