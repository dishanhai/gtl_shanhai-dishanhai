package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalViewport
import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea
import kotlin.math.roundToInt

/** Foreground coordinates are shared by drawing, keyboard focus and pointer hit tests.
 * Never re-fit the scene to a drawer, sheet, navigation change or incoming native toast. */
internal class MillenniumLayout @JvmOverloads constructor(width: Int, height: Int, val notice: WorkbenchArea? = null) {
    private val view = TerminalViewport(width, height)
    val compact = view.compact() || width - height < view.units(110)
    private val sceneMargin = if (compact) 6 else view.margin()
    private val sceneX = sceneMargin + if (compact) 42 else view.units(142) + view.units(10)
    private val sceneY = if (compact) 24 else view.units(34)
    val panel = WorkbenchArea(sceneX, sceneY, width - sceneX - sceneMargin,
        height - sceneY - if (compact) 42 else view.units(44))
    val content = panel
    private val axis = content.x + content.width / 2
    private val shortSide = minOf(content.width, content.height)
    private val clearance = maxOf(11, (shortSide + 24) / 25 + 1)

    private val margin = if (compact) 4 else view.margin()
    private val gap = if (compact) 4 else view.units(8)
    private val span = width - 2 * margin
    private val safeRight = (notice?.x ?: width) - margin
    private val stripWidth = safeRight - margin
    val stacked = stripWidth < 296
    val padding = if (compact || stacked) 5 else view.units(10)
    private val headerY = if (compact) 4 else view.units(8)
    val bar = WorkbenchArea(margin, headerY, stripWidth.coerceAtLeast(144),
        if (stacked) 36 else if (compact) 24 else view.units(34))
    private val inner = bar.width - padding * 2
    private val hWidth = when {
        stacked -> 60
        compact -> minOf(88, inner / 4)
        else -> minOf(view.units(130), inner / 4)
    }
    val header = WorkbenchArea(bar.x + padding, bar.y, hWidth, if (stacked) 19 else bar.height)
    private val locationWidth = if (!stacked && inner >= 540) minOf(view.units(170), inner / 4) else 0
    val location = WorkbenchArea(bar.right - padding - locationWidth, bar.y, locationWidth, bar.height)
    private val stateWidth = minOf(view.units(280), ((inner - locationWidth) / 2).coerceAtLeast(146))
    val state = if (stacked) WorkbenchArea(header.x, header.bottom, inner, bar.bottom - header.bottom)
        else WorkbenchArea(location.x - stateWidth, bar.y, stateWidth, bar.height)
    val pageTitle = WorkbenchArea(header.right + 4, bar.y,
        (if (stacked) state.right else state.x - 4) - header.right - 4, header.height)

    // Five stable slots. The high-emphasis action always has one owner, even while awaiting a reply.
    private val dockWidth = minOf(span, view.units(554))
    private val dockHeight = if (compact) 26 else view.units(34)
    val dock = WorkbenchArea((width - dockWidth) / 2, height - margin - dockHeight, dockWidth, dockHeight)
    private val rim = if (compact) 1 else view.units(4)
    private val space = if (compact) 2 else view.units(5)
    private val free = dock.width - rim * 2 - space * 4
    private fun dockSlot(index: Int, from: Int, to: Int) = WorkbenchArea(
        dock.x + rim + free * from / 100 + index * space, dock.y + rim,
        free * to / 100 - free * from / 100, dock.height - rim * 2)
    val sky = dockSlot(0, 0, 16)
    val report = dockSlot(1, 16, 37)
    val secondary = dockSlot(2, 37, 57)
    val action = dockSlot(3, 57, 83)
    val back = dockSlot(4, 83, 100)

    val twoColumn = width < 560 || height < 340
    private val columns = if (twoColumn) 2 else 1
    private val rows = MillenniumOpsPage.entries.size / columns
    private val inset = if (twoColumn) 2 else 4
    private val groupGap = if (twoColumn) 4 else view.units(8)
    private val railWidth = if (twoColumn) 50 else view.units(102)
    private val firstY = bar.bottom + gap
    private val toolH = if (compact) 22 else view.units(24)
    private val reserve = if (notice == null) 0 else toolH + 4 + rim
    private val tabHeight = if (twoColumn) 22 else minOf(view.units(29),
        (dock.y - reserve - firstY - gap - 2 * inset - groupGap - 2 * (rows - 1)) / rows)
    val navigation = WorkbenchArea(margin, firstY, railWidth,
        rows * tabHeight + (rows - 1) * 2 + 2 * inset + groupGap)
    val railToggle = WorkbenchArea(margin, navigation.bottom + 4, railWidth, 22)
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

    private fun tiles(rail: WorkbenchArea) = Array(MillenniumOpsPage.entries.size) { i ->
        val w = (rail.width - inset * 2 - (columns - 1) * 2) / columns
        val x = rail.x + inset + i % columns * (w + 2)
        val y = rail.y + inset + i / columns * (tabHeight + 2) + if (i >= 4) groupGap else 0
        WorkbenchArea(x, y, w, tabHeight)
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
    // The sheet may lift above its resting position on a route change. Keep the native
    // toast rows out of the travelling foreground unless the sheet already sits left of it.
    val foreground = (if (useLeft) bar.bottom else lowerY - gap).coerceAtLeast(bar.bottom)
        .let { top -> WorkbenchArea(0, top, width, dock.y - top) }
    val workspace = WorkbenchArea(startX, if (useLeft) firstY else lowerY,
        (if (useLeft && !deferSheet) safeRight else width - margin) - startX,
        endY - if (useLeft) firstY else lowerY)
    val sideBySide = workspace.width >= 480 && workspace.height >= 250
    private val inspectorWidth = (workspace.width / 3).coerceIn(184, 230)
    val inspector = WorkbenchArea(workspace.right - inspectorWidth, workspace.y, inspectorWidth, workspace.height)
    val table = if (sideBySide) workspace.copy(width = inspector.x - gap - startX) else workspace
    val drawer = if (sideBySide) inspector else workspace.copy(
        x = workspace.right - minOf(workspace.width, 242), width = minOf(workspace.width, 242))

    // At reset the star occupies 3.73% of the scene's short side on either side of the axis.
    // Protect its inner corona, not just the centre pixel. The lens itself never moves.
    private fun batchClearance(zoom: Float) =
        kotlin.math.ceil(shortSide * maxOf(.0625, .03725 * 1.35 * zoom)).toInt() + 8

    fun batchSheet(docked: Boolean, zoom: Float = 1f): WorkbenchArea {
        val sheet = if (docked) table else workspace
        val available = axis - batchClearance(zoom) - sheet.x
        return if (sideBySide && available in 180 until sheet.width) sheet.copy(width = available) else sheet
    }

    fun batchDrawer(zoom: Float): WorkbenchArea {
        val left = axis + batchClearance(zoom)
        return if (left > drawer.x && drawer.right - left >= 138)
            drawer.copy(x = left, width = drawer.right - left) else drawer
    }

    // A single table cannot fit on either side at 320/480. Keep its tabs together above the star
    // and partition the rows into matching name/value lanes, with no hot area in the aperture.
    fun batchWindow(sheet: WorkbenchArea, top: Int, zoom: Float = 1f): WorkbenchArea? {
        val margin = batchClearance(zoom)
        val left = axis - margin
        val right = axis + margin
        if (left - sheet.x < 96 || sheet.right - right < 96 ||
            top > content.y + content.height / 2 - margin) return null
        return WorkbenchArea(left, top, right - left, sheet.bottom - top)
    }

    private val coreMargin = maxOf(clearance, (shortSide * 16 + 99) / 100 + 1)
    private val rightSpace = workspace.right - axis - coreMargin
    private val infoLeft = rightSpace < 120 && axis - startX - coreMargin >= 120
    private val infoWidth = if (sideBySide) minOf(inspectorWidth, rightSpace)
        else minOf(156, 126 + (width - 320) / 4, workspace.width - 86,
            if (infoLeft) axis - startX - coreMargin else rightSpace)
    val overviewInfo = WorkbenchArea(if (infoLeft) startX else workspace.right - infoWidth, workspace.y, infoWidth,
        if (sideBySide) workspace.height else minOf(102, maxOf(78, workspace.height - 98)))
    val overviewOpen = WorkbenchArea(if (infoLeft) overviewInfo.right + gap else startX, workspace.y,
        if (twoColumn) 60 else view.units(86),
        if (twoColumn) 22 else view.units(24))
    val overviewStructure = overviewOpen.moved(overviewOpen.width + gap, 0)
    val showStructure = overviewStructure.right + gap <= if (infoLeft) workspace.right else overviewInfo.x
    private val signatureHeight = if (sideBySide) view.units(44) else 30
    val signature = WorkbenchArea(startX, endY - signatureHeight,
        if (sideBySide) minOf(view.units(236), overviewInfo.x - startX - gap) else minOf(294, workspace.width),
        signatureHeight)

    // Keep inspection tools above the model when there is room. At 320×240 they get a separate
    // row immediately above the dock. In both cases the model projection is the one calculated above.
    private val minTools = if (compact) 210 else 288
    val toolsTop = height >= 264 && workspace.width >= minTools && workspace.height >= 184 &&
        workspace.y + toolH + gap < content.y + content.height / 2 - clearance
    val tools = if (toolsTop) WorkbenchArea(startX, workspace.y,
        minOf(workspace.width, if (compact) 230 else 316), toolH)
        else WorkbenchArea((width - maxOf(minTools, dockWidth - 2 * rim)) / 2, dock.y - toolH - 4,
            maxOf(minTools, dockWidth - 2 * rim), toolH)
    val observationDock = if (toolsTop) dock else dock.copy(y = tools.y - rim, height = dock.bottom - tools.y + rim)
    private val rightWidth = minOf(view.units(190), workspace.right - axis - shortSide / 5)
    val detailsOnRight = !twoColumn && rightWidth >= 142 && workspace.height >= 180
    private val panelX = if (detailsOnRight) workspace.right - rightWidth else startX
    private val panelY = if (toolsTop && tools.right + gap > panelX) tools.bottom + gap else workspace.y
    val observationDetails = WorkbenchArea(panelX, panelY,
        if (detailsOnRight) rightWidth else minOf(view.units(154),
            axis - panelX - coreMargin),
        minOf(if (detailsOnRight) view.units(244) else view.units(176), observationDock.y - gap - panelY))
    val details = observationDetails

    fun modelBlocked(x: Double, y: Double) =
        (notice?.contains(x, y) == true) || (!deferHeader && bar.contains(x, y)) ||
            (hasRail && navigation.contains(x, y)) || (canExpand && railToggle.contains(x, y)) ||
            observationDock.contains(x, y) || tools.contains(x, y)

    fun hit(x: Double, y: Double, expanded: Boolean = false,
            painted: Array<WorkbenchArea> = if (expanded) expandedTabs else tabs): Int = when {
        notice?.contains(x, y) == true -> -1
        !expanded && back.contains(x, y) -> tabs.size
        !hasRail || expanded && !canExpand -> -1
        else -> painted.indexOfFirst { it.contains(x, y) }
    }
}
