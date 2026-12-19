package com.dishanhai.gt_shanhai.client.gui.asteria

import com.dishanhai.gt_shanhai.client.gui.millennium.MillenniumMotion
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalScroll
import com.dishanhai.gt_shanhai.common.machine.asteria.AsteriaTelemetry.Job
import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea as Box
import org.lwjgl.glfw.GLFW.*
import java.util.IdentityHashMap
import kotlin.math.roundToInt

/** One viewport per menu. Rows and track are in the console's local coordinates. */
internal class ConsoleList {
    val track = TerminalScroll()
    var first = 0
        private set
    var limit = 0
        private set
    var visible = 1
        private set
    private var fraction = 0.0
    private val glide = MillenniumMotion.Cue<Int>(148L)
    private var destination: Int? = null
    private var from = 0f
    private var shown = 0f

    fun reset(start: Int = 0) {
        track.hide()
        first = start
        destination = null
        limit = 0
        fraction = 0.0
    }

    fun layout(area: Box, rows: Int, pitch: Int) {
        val oldLimit = limit
        visible = (area.height / pitch).coerceAtLeast(1)
        limit = (rows - visible).coerceAtLeast(0)
        first = track.bind(Box(area.right - 9, area.y, 9, visible * pitch - 3), first, visible, limit)
        if (oldLimit != limit || track.dragging) destination = null
    }

    /** Return a pixel offset from the destination. Draw at most one extra clipped row at either end. */
    fun offset(pitch: Int, now: Long, reduced: Boolean): Int {
        val snap = reduced || destination == null || track.dragging
        if (destination != first) {
            from = shown.coerceIn(first - 1f, first + 1f)
            destination = first
        }
        val t = glide.frame(first, now, snap)
        shown = from + (first - from) * t
        return ((first - shown) * pitch).roundToInt()
    }

    // On the first glide frame the departing row may still be entirely visible and clickable.
    fun returnPosition(index: Int) = first.coerceIn(index - visible + 1, index).coerceIn(0, limit)

    fun wheel(delta: Double) {
        if (!delta.isFinite() || limit == 0) return
        fraction = (fraction - delta).coerceIn(-first.toDouble(), (limit - first).toDouble())
        val steps = fraction.toInt()
        first += steps
        fraction -= steps
    }

    fun key(key: Int): Boolean {
        first = when (key) {
            GLFW_KEY_HOME -> 0
            GLFW_KEY_END -> limit
            GLFW_KEY_UP -> first - 1
            GLFW_KEY_DOWN -> first + 1
            GLFW_KEY_PAGE_UP -> first - visible
            GLFW_KEY_PAGE_DOWN -> first + visible
            else -> return false
        }.coerceIn(0, limit)
        fraction = 0.0
        return true
    }

    fun grab(x: Double, y: Double): Boolean {
        if (!track.press(x, y)) return false
        destination = null
        first = track.position
        fraction = 0.0
        return true
    }

    fun drag(y: Double, release: Boolean = false) { if (track.dragging) first = track.drag(y, release) }
    fun cancel() {
        if (track.dragging) {
            first = track.cancel()
            destination = null
        }
    }
}

/** The server replaces this immutable sample list on a catalog refresh, independently of the live tick. */
internal class MiningCatalog {
    private val labels = IdentityHashMap<Job, CatalogLabel>()
    private var source: List<Job> = emptyList()
    private var mining: List<Job> = emptyList()
    private var collection: List<Job> = emptyList()
    var filter = -1

    fun rows(jobs: List<Job>, mode: Int = filter): List<Job> {
        if (jobs !== source) {
            labels.clear()
            source = jobs
            mining = jobs.filter { it.mode() == 0 }
            collection = jobs.filter { it.mode() == 1 }
        }
        return when (mode) { 0 -> mining; 1 -> collection; else -> source }
    }

    fun label(job: Job): CatalogLabel = labels.getOrPut(job) { CatalogLabel(job) }
}
