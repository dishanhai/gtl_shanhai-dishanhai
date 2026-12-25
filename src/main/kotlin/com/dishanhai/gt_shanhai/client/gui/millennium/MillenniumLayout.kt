package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalViewport
import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea
import kotlin.math.roundToInt

/** Keep a full caption row when the icon and the label share a compact navigation tile. */
internal fun WorkbenchArea.railCaption(): WorkbenchArea {
    val iconHeight = minOf(13, height - 10)
    return copy(y = y + iconHeight, height = height - iconHeight - 1)
}

internal fun WorkbenchArea.railSideCaption(): WorkbenchArea {
    val shift = if (width < 64) 14 else 19
    return copy(x = x + shift, width = width - shift - 1)
}

/** Foreground coordinates are shared by drawing, keyboard focus and pointer hit tests.
 * Never re-fit the scene to a drawer, sheet, navigation change or incoming native toast. */
internal class MillenniumLayout @JvmOverloads constructor(width: Int, height: Int, val notice: WorkbenchArea? = null,
                                                       windowed: Boolean = false, railFolded: Boolean = false,
                                                       windowAmount: Float = if (windowed) 1f else 0f) {
    private val view = TerminalViewport(width, height)
    val compact = view.compact() || width - height < view.units(110)
    private val sceneMargin = if (compact) 6 else view.margin()
    private val sceneX = sceneMargin + if (compact) 42 else view.units(142) + view.units(10)
    private val sceneY = if (compact) 24 else view.units(34)
    val panel = WorkbenchArea(sceneX, sceneY, width - sceneX - sceneMargin,
        height - sceneY - if (compact) 42 else view.units(44))
    val content = panel

    private val outer = (minOf((width - 480) / 4, (height - 300) / 4, height / 14).coerceAtLeast(0) *
        windowAmount.coerceIn(0f, 1f)).roundToInt()
    private val margin = outer + if (width < 480 || height < 280) 5 else (width / 84).coerceIn(8, 18)
    private val gap = if (width < 480 || height < 280) 5 else (width / 90).coerceIn(7, 12)
    private val span = width - 2 * margin
    private val safeRight = (notice?.x ?: width) - margin
    private val stripWidth = safeRight - margin
    val stacked = stripWidth < 430
    val padding = if (compact || stacked) 6 else view.units(9)
    private val headerY = margin
    val bar = WorkbenchArea(margin, headerY, stripWidth.coerceAtLeast(144),
        if (stacked) 42 else (height / 14).coerceIn(30, 38))
    private val labelRow = if (stacked) 13 else bar.height / 2 - 1
    private val headTool = if (stacked) 17 else bar.height / 2 + 1
    private val headToolGap = 3
    val headerTools = List(4) { index ->
        WorkbenchArea(bar.right - padding - (4 - index) * headTool - (3 - index) * headToolGap,
            bar.y + (if (stacked) 4 else (bar.height - headTool) / 2), headTool, headTool)
    }
    val close = headerTools.last()
    private val textLeft = bar.x + padding
    private val textRight = headerTools.first().x - gap
    private val rightWidth = if (stacked) textRight - textLeft else
        minOf(textRight - textLeft, (bar.width * .42f).roundToInt()).coerceAtLeast(110)
    private val stateX = if (stacked) textLeft else textRight - rightWidth
    private val identityWidth = if (stacked) maxOf(1, textRight - textLeft) else stateX - textLeft - gap
    val header = WorkbenchArea(textLeft, bar.y + 3, identityWidth, labelRow)
    val state = WorkbenchArea(stateX, if (stacked) bar.y + 17 else bar.y + 3,
        maxOf(1, textRight - stateX), labelRow)
    val context = WorkbenchArea(if (stacked) textLeft else state.x,
        state.bottom + 1, state.width, (bar.bottom - state.bottom - 2).coerceAtLeast(0))
    val location = WorkbenchArea(header.x, header.bottom + 1, if (stacked) 0 else minOf(identityWidth * 3 / 5, 170),
        (bar.bottom - header.bottom - 2).coerceAtLeast(0))
    val pageTitle = WorkbenchArea(
        if (stacked) header.x + minOf(103, header.width * 2 / 3) else location.right + gap,
        if (stacked) header.y else location.y,
        if (stacked) header.width - minOf(103, header.width * 2 / 3) else
            (header.right - location.right - gap).coerceAtLeast(0),
        if (stacked) labelRow else location.height)

    // A single labeled task and five icon cells, fixed across pages. In particular a review
    // never arms confirmation in the trailing cell that opened it.
    private val dockHeight = if (width < 540) 25 else (height / 16).coerceIn(26, 30)
    private val rim = 3
    private val space = 3
    private val toolSide = dockHeight - 2 * rim
    private val primaryWidth = minOf((span * .15f).roundToInt().coerceIn(90, 116),
        span - 2 * rim - 5 * (toolSide + space))
    private val dockWidth = primaryWidth + 5 * (toolSide + space) + 2 * rim
    val dock = WorkbenchArea((width - dockWidth) / 2, height - margin - dockHeight, dockWidth, dockHeight)
    private fun dockSlot(x: Int, w: Int) = WorkbenchArea(x, dock.y + rim, w, dock.height - rim * 2)
    val action = dockSlot(dock.x + rim, primaryWidth)
    private fun utility(i: Int) = dockSlot(action.right + space + i * (toolSide + space), toolSide)
    val secondary = utility(0)
    val dockObservation = utility(1)
    val observationInspect = utility(2)
    val dockSettings = utility(3)
    val sky = utility(4)
    val settingAction = dockObservation.copy(width = sky.right - dockObservation.x)
    val shortDock = dock.copy(width = dockSettings.right + rim - dock.x)
    val reviewCancel = secondary.copy(width = dockSettings.right - secondary.x)

    private val firstY = bar.bottom + gap
    private val toolH = if (compact) 22 else view.units(24)
    private val railPages = MillenniumOpsPage.OBSERVATION.ordinal
    private val room = dock.y - firstY - gap
    val twoColumn = width < 540 || room < 220 || railFolded
    private val railHeading = if (twoColumn) 15 else 13
    private val columns = if (twoColumn) 2 else 1
    private val inset = if (twoColumn) 2 else 3
    private val groupGap = if (twoColumn) 3 else 4
    private val rowGap = if (twoColumn) 2 else 1
    private val railWidth = if (twoColumn) 49 else (width * .11f).roundToInt().coerceIn(72, 120)
    // The mining workbench has a full row between the eight numbered routes and the two tools.
    private val rows = 10 / columns + 1
    private val railTrim = railHeading + 2 * inset + groupGap + (rows - 1) * rowGap
    private val tabHeight = minOf(if (twoColumn) 24 else (height / 24).coerceIn(17, 25),
        (room - railTrim) / rows)
    private val railH = railTrim + rows * tabHeight
    val navigation = WorkbenchArea(margin, firstY, railWidth, railH)
    val railToggle = WorkbenchArea(navigation.x + 3, navigation.y + 3, navigation.width - 6, railHeading - 3)
    val expandedRail = navigation.copy(width = minOf(248, bar.width))
    val hasRail = notice?.overlaps(navigation) != true
    val canExpand = twoColumn && hasRail && notice?.overlaps(expandedRail) != true
    fun railAt(open: Float): WorkbenchArea {
        if (!canExpand || open <= 0f) return navigation
        if (open >= 1f) return expandedRail
        // Expand the two columns in pairs: the clickable divider never lands between GUI pixels.
        val grow = ((expandedRail.width - navigation.width) * open * .5f).roundToInt() * 2
        return navigation.copy(width = navigation.width + grow)
    }

    // Keep arrow-key pairs contiguous in the compact grid. Observation has its own
    // shortcut and the eighth cell. In the single-column rail it follows Overview.
    private fun slot(rail: WorkbenchArea, i: Int): WorkbenchArea {
        val w = (rail.width - inset * 2 - (columns - 1) * 2) / columns
        val x = rail.x + inset + i % columns * (w + 2)
        val row = i / columns
        val y = rail.y + railHeading + inset + row * (tabHeight + rowGap)
        return WorkbenchArea(x, y + if (i < 8) 0 else groupGap, w, tabHeight)
    }
    private fun tiles(rail: WorkbenchArea) = Array(railPages) { i -> slot(rail, if (twoColumn || i == 0) i else i + 1) }
    fun quick(rail: WorkbenchArea, index: Int) = when (index) {
        0 -> slot(rail, if (twoColumn) 7 else 1)
        3 -> slot(rail, 8).copy(width = rail.width - inset * 2)
        else -> slot(rail, 7 + columns + index)
    }
    val tabs = tiles(navigation)
    val expandedTabs = if (twoColumn) tiles(expandedRail) else tabs
    fun tabsAt(rail: WorkbenchArea) = when (rail) {
        navigation -> tabs
        expandedRail -> expandedTabs
        else -> tiles(rail)
    }
    // A live toast reserves only its occupied rows. Prefer moving sheets down, then left. When
    // neither leaves one viable table, pause the obscured controls rather than dispatch through it.
    private val startX = navigation.right + gap
    private val lowerY = maxOf(firstY, (notice?.bottom ?: 0) + gap)
    private val endY = dock.y - gap
    private val useLeft = notice != null && lowerY > firstY && endY - lowerY < 146
    val deferSheet = useLeft && safeRight - startX < 230
    val deferHeader = stripWidth < 144
    // Keep the route lens out of the native notification area.
    val foreground = (if (useLeft) bar.bottom else lowerY - gap).coerceAtLeast(bar.bottom)
        .let { top -> WorkbenchArea(0, top, width, dock.y - top) }
    val workspace = WorkbenchArea(startX, if (useLeft) firstY else lowerY,
        (if (useLeft && !deferSheet) safeRight else width - margin) - startX,
        endY - if (useLeft) firstY else lowerY)
    val sideBySide = width >= 560 && workspace.width >= 420 && workspace.height >= 214
    private val inspectorWidth = (width * .219f).roundToInt().coerceIn(132, 218)
    val inspector = WorkbenchArea(workspace.right - inspectorWidth, workspace.y, inspectorWidth, workspace.height)
    val table = if (sideBySide) workspace.copy(width = inspector.x - gap - startX) else workspace
    val drawer = if (sideBySide) inspector else workspace
    // The finding and its evidence stay in one right-hand column. The central scene
    // is never a reading or picking surface in this page. Narrow views keep their list.
    val diagnosticBrief = inspector.copy(height = 54)
    val diagnosticEvidence = inspector.copy(y = diagnosticBrief.bottom + gap,
        height = inspector.bottom - diagnosticBrief.bottom - gap)

    // Working pages retain the complete scene behind their surfaces; only observation can pick it.
    // Leave the preview centre fixed when its summary folds. Layer tools belong in Observation.
    private val footerH = if (sideBySide) (height / 16).coerceIn(27, 40) else 27
    private val infoWidth = if (sideBySide) inspectorWidth else
        minOf(156, 112 + (workspace.width - 258).coerceAtLeast(0) / 4, workspace.width / 2)
    val overviewInfo = workspace.copy(x = workspace.right - infoWidth, width = infoWidth,
        height = if (sideBySide) workspace.height else workspace.height - footerH - gap)
    val overviewModel = workspace.copy(width = overviewInfo.x - gap - startX, height = workspace.height - footerH - gap)
    // Give the top radiators clearance below the tools. Only the projection moves.
    val overviewFrame = if (width < 560) overviewModel.moved(0, (overviewModel.height / 15).coerceIn(0, 8)) else overviewModel
    val overviewKpis = WorkbenchArea(startX, overviewModel.bottom + gap, if (sideBySide) overviewModel.width else workspace.width, footerH)

    // The next step has the widest label. Readouts and inspector retain square hit boxes.
    // A second click on power cannot reach the confirmation, even when the model is off-centre.
    private val tight = span < 350
    private val nextWidth = if (tight) primaryWidth else primaryWidth + 12
    private val endWidth = if (tight) 3 * toolSide else (primaryWidth * .8f).roundToInt()
    private val endOffset = rim + nextWidth + 2 * toolSide + 5 * space
    private val deck = endOffset + endWidth + rim
    private val axis = if (sideBySide) overviewKpis.x + overviewKpis.width / 2 else width / 2
    val taskBar = dock.copy(x = maxOf(axis - deck / 2, action.right + space - endOffset), width = deck)
    val commands = listOf(
        dockSlot(taskBar.x + rim, nextWidth),
        dockSlot(taskBar.x + rim + nextWidth + space, toolSide),
        dockSlot(taskBar.x + rim + nextWidth + 2 * space + toolSide, toolSide),
        dockSlot(taskBar.x + endOffset, endWidth)
    )
    private val auxEnd = width - margin - if (tight) 0 else padding
    private val auxWidth = minOf(headTool, (auxEnd - maxOf(dock.right, taskBar.right)) / 3 - space)
    val hasUtilities = auxWidth >= 14
    val utilities = List(3) { i ->
        dockSlot(auxEnd - (3 - i) * (auxWidth + space) + space, auxWidth)
    }
    private val toolSize = if (sideBySide) 22 else 18
    val overviewOpen = WorkbenchArea(startX, workspace.y, toolSize, toolSize)
    val overviewToggle = overviewOpen.moved(toolSize + 3, 0)
    // The aperture positions the real model inside the full-frame render target. It is
    // independent of all left/right cards, tool rows, notifications and inspector reveals.
    val sceneAnchor = WorkbenchArea(width / 32, height / 9, width * 29 / 32, height * 7 / 9)

    // Observation has no navigation rail. Reserve the inspector lane once, even while it is
    // closed; tab changes, toast avoidance and the 8 GU reveal must never move the optical axis.
    val toolsTop = true
    private val toolWidth = if (compact) 224 else 226
    val tools = WorkbenchArea(margin, firstY, toolWidth, toolH)
    val observationDock = dock
    val detailsOnRight = true
    private val lane = if (width < 560) maxOf(112, width / 4) else inspectorWidth
    private val modelTop = tools.bottom + gap
    val observationModel = WorkbenchArea(margin, modelTop, span - lane - gap, endY - modelTop)
    private val panelX = width - margin - lane
    private val panelY = maxOf(if (tools.right > panelX) tools.bottom + gap else firstY, (notice?.bottom ?: 0) + gap)
    val observationDetails = WorkbenchArea(panelX, panelY, lane,
        (endY - panelY).coerceIn(0, maxOf(128, height * 2 / 3)))
    val observationDeferred = deferSheet || observationDetails.height < 118
    val details = observationDetails

    fun hintReadingBottom(page: MillenniumOpsPage, readings: Int) =
        if (page == MillenniumOpsPage.OVERVIEW) maxOf(readings, overviewKpis.bottom) else readings

    fun hintSpace(observing: Boolean, readingBottom: Int, rail: WorkbenchArea): List<WorkbenchArea> {
        if (observing) {
            // The rail is absent. Use only the lower, core-free third of the fixed model aperture,
            // not the live inspector or zoom strip. A stacked native toast narrows only this hint.
            val area = observationModel
            val top = area.y + area.height * 2 / 3 + 2
            val right = if (notice != null && notice.bottom > top) minOf(area.right, notice.x - 2) else area.right
            val band = WorkbenchArea(area.x, top, right - area.x, area.bottom - 1 - top)
            return if (band.width >= 29 && band.height >= 20) listOf(band) else emptyList()
        }
        val end = dock.y - 1
        val left = rail.right + 1
        val right = foreground.right - 1
        val y = maxOf(readingBottom, if (notice != null && right > notice.x) notice.bottom else 0) + 1
        val belowRail = rail.bottom + 4
        // Long/help text prefers the reading-free band. The rail's own footer is a second
        // safe anchor when the reading table or an inspector uses that entire band.
        return listOf(WorkbenchArea(left, y, right - left, end - y),
            WorkbenchArea(navigation.x, belowRail, navigation.width, end - belowRail),
            WorkbenchArea(navigation.x, dock.y, minOf(taskBar.x, dock.x) - navigation.x - 2, dock.height)).filter {
            it.width >= 29 && it.height >= 20 && notice?.overlaps(it) != true
        }
    }

    fun modelBlocked(x: Double, y: Double) =
        !observationModel.contains(x, y) || notice?.contains(x, y) == true ||
            !deferHeader && bar.contains(x, y)

    fun hit(x: Double, y: Double, expanded: Boolean = false,
            painted: Array<WorkbenchArea> = if (expanded) expandedTabs else tabs): Int = when {
        notice?.contains(x, y) == true -> -1
        !hasRail || expanded && !canExpand -> -1
        else -> painted.indexOfFirst { it.contains(x, y) }
    }
}
