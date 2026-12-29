package com.dishanhai.gt_shanhai.client.gui.starfall

import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea as Box
import kotlin.math.min
import kotlin.math.roundToInt

/** The artwork uses terminal units. Vanilla widgets use the projected edges of those exact areas. */
internal class StarfallLayout(guiWidth: Int, guiHeight: Int) {
    private val w = guiWidth.coerceAtLeast(1)
    private val h = guiHeight.coerceAtLeast(1)
    private val fit = min(w / 360f, h / 342f).coerceAtMost(1f)
    val drawer = w / fit < 510f
    val scale = if (drawer) min(w / 360f, h / 386f).coerceAtMost(1f)
        else maxOf(fit, min(w / 680f, h / 400f))
    val width = (w / scale).roundToInt().coerceAtMost(960)
    val height = (h / scale).roundToInt().coerceAtMost(572)
    val ox = ((w - width * scale) * .5f).coerceAtLeast(0f)
    val oy = ((h - height * scale) * .5f).coerceAtLeast(0f)
    fun project(box: Box): Box {
        val x = (ox + scale * box.x).roundToInt()
        val y = (oy + scale * box.y).roundToInt()
        return Box(x, y, (ox + scale * box.right).roundToInt() - x,
            (oy + scale * box.bottom).roundToInt() - y)
    }

    val frame = Box(9, 7, width - 18, height - 14)
    val close = Box(frame.right - 25, frame.y + 2, 25, 25)
    private val rail = if (drawer) Box(frame.x, frame.y + 30, frame.width, 23)
        else Box(close.x - 6 - min(276, frame.width * 43 / 100), frame.y + 2, min(276, frame.width * 43 / 100), 25)
    val nameplate = Box(frame.x, frame.y, (if (drawer) close.x else rail.x) - frame.x - 3, 29)
    fun tab(index: Int) = rail.column(index, 3, 3)
    val dock = Box(frame.x, frame.bottom - 28, frame.width, 28)
    private val top = rail.bottom + 9
    val body = Box(frame.x, top, frame.width, dock.y - top - if (drawer) 35 else 9)
    private val inspectorWidth = (frame.width * 39 / 100).coerceIn(207, 288)
    val map = if (drawer) body else body.copy(width = body.width - inspectorWidth - 9)
    val inspector = if (drawer) body else Box(map.right + 9, body.y, inspectorWidth, body.height)
    val inner = inspector.inset(10)
    val mapTitle = Box(map.x + 7, map.y + 2, map.width - 14, 23)
    val tools = Box(map.x + 5, map.bottom - 31, map.width - 10, 26)
    val sky = Box(map.x + 5, mapTitle.bottom + 1, map.width - 10, tools.y - mapTitle.bottom - 4)
    val actions = if (drawer) dock else Box(dock.right - inspectorWidth, dock.y, inspectorWidth, dock.height)
    val flightDetails = actions.column(0, 3)
    val flightPause = actions.column(1, 3)
    val flightAbort = actions.column(2, 3)
    val feedback = if (drawer) Box(frame.x, dock.y - 28, frame.width, 24)
        else dock.copy(width = map.width)
    val sheet = Box((width - min(500, frame.width)) / 2, (height - min(336, frame.height)) / 2,
        min(500, frame.width), min(336, frame.height))
    val dialog = sheet.inset(12)
    val decision = Box(dialog.x, dialog.bottom - 27, dialog.width, 27)
    val prompt = Box(dialog.x, dialog.y + 33, dialog.width, decision.y - dialog.y - 41)
    val compact = prompt.width < 425
    val targetPicker = 76 + (inner.height - 225).coerceAtLeast(0) / 3
    val targetRow = inner.strip(targetPicker + 31, 26)
    val rangeRow = inner.strip(targetPicker + 62, 21)
    val selectionTop = inner.height - 39
    val recallTitle = prompt.strip(0, 23)
    val recallList = prompt.strip(29, 110)
    val recallWarning = prompt.strip(149, prompt.height - 149)

    fun recallSystem(index: Int, count: Int): Box {
        val row = index / 3
        return recallList.row(row, (count + 2) / 3, 5).column(index % 3, min(3, count - row * 3), 5)
    }

    /** A repeated click on the review button must never fire the shot. */
    fun confirmation(fire: Boolean): Box {
        val count = if (compact) 3 else 2
        return decision.column(if (fire) 0 else count - 1, count)
    }

    // The short warning dialog sits above both the archive tools and the flight controls.
    val warningSheet = sheet.copy(y = sheet.y + 72, height = sheet.height - 144)
    val warningPrompt = prompt.copy(y = prompt.y + 72, height = prompt.height - 144)
    val warningDecision = decision.moved(0, -72)

    /** The three rows follow one continuous route. Clicking the caption also selects the star. */
    fun node(id: Int): Box {
        val row = id / 3
        val col = if (row == 1) 2 - id % 3 else id % 3
        val pitch = sky.width / 3
        val rise = sky.height / 3
        val dx = when (id) { 0, 4, 8 -> -1; 1, 3, 6 -> 1; else -> 0 }
        val dy = when (id) { 0, 3, 5, 7 -> 1; 1, 4, 8 -> -1; else -> 0 }
        val x = sky.x + (2 * col + 1) * sky.width / 6 + dx * (pitch / 12)
        val y = sky.y + (2 * row + 1) * sky.height / 6 + dy * (rise / 11)
        val radiusX = min(44, (pitch - pitch / 5) / 2)
        val radiusY = min(28, (rise - rise / 5) / 2)
        return Box(x - radiusX, y - radiusY, 2 * radiusX, 2 * radiusY)
    }

    fun research(id: Int) = sky.column(id % 2, 2, 5).row(id / 2, 3, 5)
    fun program(id: Int) = prompt.column(id % 2, 2, 6).row(id / 2, 4, 5)
}

internal fun Box.column(index: Int, count: Int, gap: Int = 4): Box {
    val left = (width + gap) * index / count
    return Box(x + left, y, (width + gap) * (index + 1) / count - left - gap, height)
}

internal fun Box.row(index: Int, count: Int, gap: Int = 4): Box {
    val top = (height + gap) * index / count
    return Box(x, y + top, width, (height + gap) * (index + 1) / count - top - gap)
}

internal fun Box.strip(dy: Int, h: Int) = Box(x, y + dy, width, h)
