package com.dishanhai.gt_shanhai.client.gui.terminal

import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea as Box

/** One space for painting, pointer picking and keyboard focus. */
internal object ProductionLayout {
    const val WIDTH = 590
    const val HEIGHT = 342
    val content = Box(165, 55, 407, 232)
    val back = Box(501, 13, 71, 26)
    val confirm = Box(373, 246, 187, 32)
    val cancel = Box(177, 246, 187, 32)
    // Queue removal starts in a list row. All other Millennium reviews start in the bottom action bar.
    fun reviewButton(accept: Boolean, star: Boolean, action: String): Box {
        val box = if (accept) confirm else cancel
        return if (star && action != "remove") box.copy(y = 214) else box
    }
    val reviewParameters = Box(181, 113, 376, 52)
    val reviewNote = Box(181, 166, 376, 42)
    val previous = Box(12, 193, 58, 23)
    val next = Box(76, 193, 58, 23)
    fun tab(index: Int) = Box(10, 55 + index * 33, 126, 29)
    fun scale(w: Int, h: Int) = minOf(w / (WIDTH + 20f), h / (HEIGHT + 20f)).coerceIn(.01f, 1.45f)

    /** First pair is the job and its policy. Remaining fields fill two columns in reading order. */
    fun field(index: Int, count: Int): Box {
        require(count in 2..7 && index in 0 until count)
        val first = index < 2
        val split = if (first) 214 else 199
        val single = index == count - 1 && index % 2 == 0
        val x = if (index % 2 == 0) content.x else content.x + split + 9
        val w = if (single || index % 2 == 1) content.right - x else split
        if (first) return Box(x, content.y, w, 54)
        val rows = (count - 1) / 2
        val pitch = minOf(54, 108 / rows)
        return Box(x, 117 + (index / 2 - 1) * pitch, w, pitch - 6)
    }

    fun action(index: Int, count: Int): Box {
        // A finished queue still exposes loop, start, stop (return to auto) and clear.
        require(count in 1..4 && index in 0 until count)
        val pitch = (content.width + 8) / count
        val x = content.x + pitch * index
        return Box(x, 254, if (index == count - 1) content.right - x else pitch - 8, 32)
    }

    fun capacity(actions: Boolean) = if (actions) 7 else 9
    fun sampleAt(x: Double, y: Double, count: Int): Int {
        if (x < 263 || x >= 563 || y < 200 || y >= 285 || y >= 240 && y < 245) return -1
        return (count - 1 - (562 - x.toInt()) / 5).coerceAtLeast(-1)
    }

    fun line(index: Int, visible: Int, actions: Boolean, history: Boolean = false): Box {
        require(visible in 1..capacity(actions) && index in 0 until visible)
        val available = when {
            history -> 140
            actions -> 191
            else -> 234
        }
        val pitch = minOf(36, available / visible)
        return Box(content.x, content.y + index * pitch, content.width, pitch - 2)
    }
}
