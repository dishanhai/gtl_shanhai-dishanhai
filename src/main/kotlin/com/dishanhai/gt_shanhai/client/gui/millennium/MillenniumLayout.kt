package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalViewport
import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea

/** One set of GUI-unit rectangles for painting, focus and hit testing. The last target is GT, not a page. */
internal class MillenniumLayout(width: Int, height: Int) {
    private val view = TerminalViewport(width, height)
    // The original framing also sets the sky's origin. Never derive it from the new chrome.
    val compact = view.compact() || width - height < view.units(110)
    private val margin = if (compact) 6 else view.margin()
    private val gap = if (compact) 4 else view.units(10)
    private val span = width - margin * 2
    private val rail = if (compact) 38 else view.units(142)
    private val top = if (compact) 24 else view.units(34)
    private val bottom = height - if (compact) 42 else view.units(44)
    val panel = WorkbenchArea(margin + rail + gap, top, span - rail - gap, bottom - top)
    val content = panel

    // Leave the rightmost 160 GU to the native toast column, including the status text.
    val padding = if (compact) 6 else view.units(10)
    private val space = if (compact || width < 540) 4 else view.units(6)
    private val button = if (compact) 22 else view.units(24)
    // Reserve one row for the three independent states, not just the recipe phase.
    val stacked = width < 480
    val bar = WorkbenchArea(margin, if (compact) 2 else view.units(6), span - 160,
        if (stacked) 34 else if (compact) 22 else view.units(28))
    private val inner = bar.width - 2 * padding
    private val stateWidth = minOf(view.units(254), inner / 2)
    val header = WorkbenchArea(bar.x + padding, bar.y,
        if (stacked) 60 else minOf(view.units(128), inner - stateWidth - 54 - 2 * space),
        if (stacked) 18 else bar.height)
    val state = if (stacked) WorkbenchArea(header.x, header.bottom, inner, bar.bottom - header.bottom)
        else WorkbenchArea(bar.right - padding - stateWidth, bar.y, stateWidth, bar.height)
    val pageTitle = WorkbenchArea(header.right + space, bar.y,
        (if (stacked) state.right else state.x - space) - header.right - space, header.height)

    // Keep sky and native panel on the same baseline on both pages. Wrap only the observation
    // controls, whose full uncompressed widths are 252 / 346 GU in ObservationControls.arrange.
    private val rim = if (compact) 2 else view.units(4)
    private val rowY = height - button - if (compact) 4 else margin
    val dock = WorkbenchArea(margin, rowY - rim, span, button + 2 * rim)
    private val backWidth = if (compact) (54 + (width - 320) / 10).coerceIn(54, 68)
        else minOf(view.units(82), 54 + (span - 501) / 3)
    val back = WorkbenchArea(dock.right - rim - backWidth, rowY, backWidth, button)
    private val strip = if (compact) 252 + 2 * 4 else 346 + 2 * 3
    private val maxSky = back.x - dock.x - rim - 2 * space - strip
    private val wrap = maxSky < 78
    val sky = WorkbenchArea(dock.x + rim, rowY, if (wrap) 78 else minOf(view.units(136), maxSky), button)
    private val middle = back.x - sky.right - 2 * space
    private val actionWidth = minOf(view.units(124), (middle - space) / 2)
    val action = WorkbenchArea(back.x - space - actionWidth, rowY, actionWidth, button)
    private val reportWidth = minOf(view.units(108), action.x - sky.right - 2 * space)
    val report = WorkbenchArea(action.x - space - reportWidth, rowY, reportWidth, button)
    val tools = if (wrap) WorkbenchArea(sky.x, rowY - button - space, span - rim * 2, button)
        else WorkbenchArea(sky.right + space, rowY, middle, button)
    val observationDock = if (wrap) dock.copy(y = tools.y - rim, height = dock.height + button + space) else dock
    // Fixed navigation, one independently scrollable work area. Only the observer uses the
    // projected content rectangle. Both it and the sky keep their original GUI-to-pixel mapping.
    val twoColumn = width < 560 || height < 340
    private val railWidth = if (twoColumn) 74 else view.units(94)
    val workspace = WorkbenchArea(margin + railWidth + space, bar.bottom + space,
        span - railWidth - space, dock.y - bar.bottom - 2 * space)
    private val columns = if (twoColumn) 2 else 1
    private val rows = MillenniumOpsPage.entries.size / columns
    // At 320 GU only 160 GU remain before a toast. Pack the rail, not the model or font.
    private val edgeRail = width < 330
    private val inset = if (edgeRail) 1 else if (twoColumn) 2 else 4
    private val columnGap = if (edgeRail) 1 else 2
    private val rowGap = if (twoColumn) 3 else 2
    private val groupGap = if (twoColumn) 6 else view.units(9)
    private val gaps = (rows - 1) * rowGap + groupGap + 2 * inset
    private val tabHeight = minOf(if (twoColumn) 26 else view.units(28), (observationDock.y - workspace.y - gaps - 24) / rows)
    val navigation = WorkbenchArea(if (edgeRail) 1 else margin, workspace.y,
        if (edgeRail) 71 else railWidth, tabHeight * rows + gaps)
    val returnOrigin = WorkbenchArea(navigation.x, navigation.bottom + 2, navigation.width, 20)
    val tabs = Array(MillenniumOpsPage.entries.size) { i ->
        val w = (navigation.width - 2 * inset - (columns - 1) * columnGap) / columns
        val x = navigation.x + inset + (i % columns) * (w + columnGap)
        val y = navigation.y + inset + i / columns * (tabHeight + rowGap) + if (i >= 4) groupGap else 0
        WorkbenchArea(x, y, w, tabHeight)
    }
    val sideBySide = workspace.width >= 480 && workspace.height >= 250
    val inspector = WorkbenchArea(workspace.right - minOf(202, workspace.width / 3), workspace.y,
        minOf(202, workspace.width / 3), workspace.height)
    val table = if (sideBySide) workspace.copy(width = inspector.x - space - workspace.x) else workspace
    val drawer = if (sideBySide) inspector else workspace.copy(
        x = workspace.right - minOf(workspace.width, 242), width = minOf(workspace.width, 242))

    // Reserve the right-hand inspector below the toast lane only if the full toolset fits.
    // Its placement is fixed for this layout, never a function of the open/close progress.
    private val axis = content.x + content.width / 2
    private val shortSide = minOf(content.width, content.height)
    private val rightWidth = minOf(view.units(178), workspace.right - axis - shortSide / 5)
    private val rightTop = 160 + space
    private val rightRoom = observationDock.y - space - rightTop
    val detailsOnRight = !twoColumn && rightWidth >= 142 && rightRoom >= 140
    val observationDetails = if (detailsOnRight) {
        WorkbenchArea(workspace.right - rightWidth, rightTop, rightWidth, minOf(view.units(244), rightRoom))
    } else {
        val left = minOf(workspace.x, width - 160 - 86)
        // The default star projects to ~3.73% of the short side. Leave one GU beyond 4%.
        val clearance = maxOf(11, (shortSide + 24) / 25 + 1)
        WorkbenchArea(left, workspace.y, minOf(view.units(154), axis - left - clearance, width - 160 - left),
            minOf(if (edgeRail) 132 else view.units(176), observationDock.y - space - workspace.y))
    }
    val details = observationDetails

    fun modelBlocked(x: Double, y: Double) =
        bar.contains(x, y) || navigation.contains(x, y) || observationDock.contains(x, y)
    fun hit(x: Double, y: Double) = if (back.contains(x, y)) tabs.size else tabs.indexOfFirst { it.contains(x, y) }
}
