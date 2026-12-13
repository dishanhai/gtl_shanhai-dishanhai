package com.dishanhai.gt_shanhai.common.machine.starlifter

internal data class WorkbenchArea(val x: Int, val y: Int, val width: Int, val height: Int) {
    fun moved(dx: Int, dy: Int) = copy(x = x + dx, y = y + dy)
    val right get() = x + width
    val bottom get() = y + height
    fun contains(px: Double, py: Double) = px >= x && px < right && py >= y && py < bottom
    fun overlaps(other: WorkbenchArea) = width > 0 && height > 0 && other.width > 0 && other.height > 0 &&
        x < other.right && right > other.x && y < other.bottom && bottom > other.y
    fun contains(other: WorkbenchArea) = other.x >= x && other.y >= y && other.right <= right && other.bottom <= bottom
    fun inset(padding: Int) = WorkbenchArea(x + padding, y + padding,
        (width - padding * 2).coerceAtLeast(0), (height - padding * 2).coerceAtLeast(0))
}

/** The same unobstructed area drives camera framing, picking, guides and wheel input. */
internal data class ObservationLayout(val model: WorkbenchArea, val readings: WorkbenchArea?) {
    companion object {
        fun measure(body: WorkbenchArea, hasReadings: Boolean, toolsOpen: Boolean = false): ObservationLayout {
            val readings = if (hasReadings && body.width >= 210 && body.height >= 100) {
                val width = minOf(body.width, 396)
                WorkbenchArea(body.x + (body.width - width) / 2, body.bottom - 30, width, 30)
            } else null
            val top = body.y + if (toolsOpen) 42 else 21
            val bottom = readings?.let { it.y - 3 } ?: body.bottom
            return ObservationLayout(WorkbenchArea(body.x, top, body.width, (bottom - top).coerceAtLeast(0)), readings)
        }
    }
}

/** The extraction preview and native item hit areas share the space below the recipe meter. */
internal data class ExtractionLayout(val model: WorkbenchArea?, val grid: WorkbenchArea) {
    companion object {
        const val MODE_HEIGHT = 20
        const val WARNING_HEIGHT = 33
        const val FILTER_HEIGHT = 38

        fun measure(body: WorkbenchArea, warning: Boolean, preview: Boolean): ExtractionLayout {
            val y = body.y + MODE_HEIGHT + FILTER_HEIGHT + if (warning) WARNING_HEIGHT else 0
            val remaining = WorkbenchArea(body.x, y, body.width, (body.bottom - y).coerceAtLeast(0))
            if (!preview || remaining.height < 24) return ExtractionLayout(null, remaining)
            if (remaining.height < 90 && remaining.width >= 300) {
                val w = minOf(remaining.height * 3 / 2, remaining.width - 228 - 5)
                return ExtractionLayout(remaining.copy(width = w), remaining.copy(
                    x = remaining.x + w + 5, width = remaining.width - w - 5))
            }
            // At minimum GUI size the preview toggle temporarily replaces the material grid.
            val h = if (remaining.height < 84) remaining.height else (remaining.height / 3).coerceIn(38, 112)
            val gap = if (h == remaining.height) 0 else 4
            return ExtractionLayout(remaining.copy(height = h), remaining.copy(
                y = y + h + gap, height = remaining.height - h - gap))
        }
    }
}

/** The list pins its density control above the pages. In pairs it occupies the last service slot. */
internal enum class NavigationRail(val top: Int, val step: Int, private val columns: Int, rows: Int) {
    LIST(20, 20, 1, 11),
    PAIRS(3, 22, 2, 6);

    val contentHeight = top + rows * step + 5 - 2
    val height = contentHeight + 4
    val cellHeight get() = step - 2

    fun offset(index: Int, service: Boolean = false) = index / columns * step + if (service) 5 else 0

    fun cell(panel: WorkbenchArea, index: Int, y: Int): WorkbenchArea {
        val left = if (this == PAIRS) 3 + index % columns * step else 4
        val width = if (this == PAIRS) cellHeight else panel.width - 7
        return WorkbenchArea(panel.x + left, panel.y + top + y, width, cellHeight)
    }

    fun reveal(panel: WorkbenchArea, scroll: Int, offset: Int): Int {
        val end = (contentHeight - panel.height).coerceAtLeast(0)
        val high = minOf(end, offset)
        val low = (offset + cellHeight + top - panel.height).coerceIn(0, high)
        return scroll.coerceIn(low, high)
    }
}

/** Geometry in GUI coordinates. The model renderer converts the viewport to framebuffer pixels. */
internal data class StellarWorkbenchLayout(
    val header: WorkbenchArea,
    val navigation: WorkbenchArea,
    val workspace: WorkbenchArea,
    val inspector: WorkbenchArea?,
    val dock: WorkbenchArea,
    val inventory: WorkbenchArea,
    val labels: Boolean,
    val inspectorDrawer: Boolean,
    val inspectorHandle: WorkbenchArea?,
    // Text is shaped against the fully open pane; only the visible strip changes during a reveal.
    val inspectorContentWidth: Int,
    val rail: NavigationRail = NavigationRail.LIST,
) {
    /** All widgets, native slots and pointer targets share absolute GUI coordinates. */
    fun at(origin: WorkbenchArea): StellarWorkbenchLayout {
        if (origin.x == 0 && origin.y == 0) return this
        fun WorkbenchArea.shift() = moved(origin.x, origin.y)
        return copy(header = header.shift(), navigation = navigation.shift(), workspace = workspace.shift(),
            inspector = inspector?.shift(), dock = dock.shift(), inventory = inventory.shift(),
            inspectorHandle = inspectorHandle?.shift())
    }

    /** Remove the actual native toast footprint from overlapping panels, instead of moving or consuming toasts. */
    fun excluding(native: WorkbenchArea): StellarWorkbenchLayout {
        fun free(a: WorkbenchArea, minWidth: Int, minHeight: Int): WorkbenchArea {
            if (!a.overlaps(native)) return a
            val left = a.copy(width = (native.x - a.x - 3).coerceIn(0, a.width))
            val top = (native.bottom + 3).coerceIn(a.y, a.bottom)
            val below = a.copy(y = top, height = a.bottom - top)
            fun fits(r: WorkbenchArea) = r.width >= minWidth && r.height >= minHeight
            return when {
                fits(left) && (!fits(below) || left.width.toLong()*left.height >= below.width.toLong()*below.height) -> left
                fits(below) -> below
                else -> a.copy(width = 0, height = 0)
            }
        }
        val fullPane = inspector?.let { it.copy(x = it.right - inspectorContentWidth, width = inspectorContentWidth) }
        val work = free(workspace, 60, 42)
        val pane = inspector?.let { free(it, 100, 50) }?.takeIf { it.width > 0 }
        return copy(header = free(header, 116, 24), navigation = free(navigation, navigation.width, 16),
            inspectorContentWidth = fullPane?.let { free(it, 100, 50).width } ?: 0,
            workspace = work, inspector = pane,
            dock = free(dock, 90, 18), inventory = free(inventory, 120, 32),
            inspectorHandle = handleBetween(work, pane))
    }

    private fun handleBetween(work: WorkbenchArea, pane: WorkbenchArea?): WorkbenchArea? {
        val handle = inspectorHandle ?: return null
        if (pane == null || handle.x != work.right || handle.right != pane.x) return null
        val top = maxOf(work.y, pane.y)
        val height = minOf(work.bottom, pane.bottom) - top
        return if (height < 24) null else handle.copy(y = top, height = height)
    }

    /** Reserve an actual strip, not an overlay: native advancement toasts retain their five top-right slots. */
    fun cultureNotice(width: Int, lineHeight: Int): WorkbenchArea? {
        val pane = inspector?.takeUnless { inspectorDrawer } ?: workspace
        val h = 32 + lineHeight * (if (pane.height >= 240) 4 else 2)
        if (pane.width < 120 || pane.height < h + 92) return null
        val y = pane.bottom - h
        val available = if (y >= 168) pane.width else minOf(pane.width, width - 168 - pane.x)
        if (available < 120) return null
        return WorkbenchArea(pane.x, y, available.coerceAtMost(244), h)
    }

    fun withCultureNotice(slot: WorkbenchArea): StellarWorkbenchLayout {
        fun shortened(p: WorkbenchArea) = p.copy(height = (slot.y - p.y - 4).coerceAtLeast(0))
        return if (inspector != null && !inspectorDrawer) {
            val pane = shortened(inspector)
            copy(inspector = pane, inspectorHandle = handleBetween(workspace, pane))
        } else copy(workspace = shortened(workspace))
    }

    companion object {
        fun bounds(width: Int, height: Int, expanded: Boolean): WorkbenchArea {
            if (expanded) return WorkbenchArea(0, 0, width, height)
            val w = (width * 3 / 4).coerceIn(406, 684).coerceAtMost((width - 12).coerceAtLeast(0))
            val h = (height * 3 / 4).coerceIn(250, 416).coerceAtMost((height - 12).coerceAtLeast(0))
            return WorkbenchArea((width - w) / 2, (height - h) / 2, w, h)
        }

        @JvmOverloads
        fun measure(width: Int, height: Int, compact: Boolean, showInspector: Boolean, inventoryHeight: Int,
                    focus: Boolean = false, navigationWidth: Int = if (compact) 28 else 124,
                    navigationHeight: Int = NavigationRail.LIST.height, inspectorWidth: Int = 0, minimumWorkspace: Int = 264,
                    dockWidth: Int = 272, inventoryWidth: Int = 248, inventoryOverlay: Boolean = false,
                    inspectorReveal: Float = 1f): StellarWorkbenchLayout {
            val margin = if (width >= 430 && height >= 248) 10 else 5
            val gap = if (width >= 430 && height >= 248) 8 else 5
            val headerHeight = if (focus) 26 else if (width >= 575) 37 else 46
            val dockHeight = 24
            val top = margin + headerHeight + gap
            val dockTop = (height - margin - dockHeight).coerceAtLeast(top)
            val inventoryExtent = inventoryHeight.coerceIn(0, (dockTop - gap - top).coerceAtLeast(0))
            val inventoryTop = dockTop - gap - inventoryExtent
            // The plasma selector needs 115 GUI units plus the two workspace insets.
            val split = inventoryExtent > 0 && !inventoryOverlay && inventoryTop - gap - top >= 115 + 6
            val bottom = (if (split) inventoryTop - gap else dockTop - gap).coerceAtLeast(top)
            val innerWidth = (width - 2 * margin).coerceAtLeast(0)
            // Opening the inventory must not reflow the pages or move a pressed navigation target sideways.
            val paired = !focus && dockTop - gap - top < navigationHeight
            val rail = if (paired) NavigationRail.PAIRS else NavigationRail.LIST
            val labels = !paired && width >= 525 && !compact
            val navWidth = when {
                focus -> 0
                paired -> 48
                width >= 525 -> navigationWidth
                else -> 28
            }
            val nav = WorkbenchArea(margin, top, navWidth.coerceIn(0, innerWidth),
                minOf(dockTop - gap - top, if (paired) rail.height else navigationHeight))
            val start = (nav.right + if (focus) 0 else gap).coerceAtMost(width - margin)
            val available = (width - margin - start).coerceAtLeast(0)
            val sideBySide = showInspector && !focus && (!paired || width >= 575) && available >= minimumWorkspace + 132 + gap
            val preferredInspector = if (inspectorWidth == 0) (width / 4).coerceIn(132, 244) else inspectorWidth
            val targetPane = if (sideBySide) preferredInspector.coerceIn(132, available - minimumWorkspace - gap)
                else maxOf(224, preferredInspector).coerceAtMost(available)
            val paneWidth = (targetPane * inspectorReveal).toInt()
            val sideGap = if (sideBySide) (gap * inspectorReveal).toInt() else 0
            val workWidth = if (sideBySide) available - paneWidth - sideGap else available
            val work = WorkbenchArea(start, top, workWidth, bottom - top)
            val inspector = if (showInspector && !focus && paneWidth >= 30)
                WorkbenchArea(width - margin - paneWidth, top, paneWidth, bottom - top) else null
            val handle = if (sideBySide && inspectorReveal >= .99f && work.height > 0)
                WorkbenchArea(work.right, top, sideGap, work.height) else null
            val dock = dockWidth.coerceIn(0, innerWidth)
            val inventory = inventoryWidth.coerceIn(0, minOf(innerWidth, available))
            val inventoryX = maxOf(start, (width - inventory) / 2)
            return StellarWorkbenchLayout(
                WorkbenchArea(margin, margin, innerWidth, headerHeight), nav, work, inspector,
                WorkbenchArea((width - dock) / 2, dockTop, dock, dockHeight),
                WorkbenchArea(inventoryX, inventoryTop, inventory, inventoryExtent),
                labels, inspector != null && !sideBySide, handle, if (inspector == null) 0 else targetPane, rail,
            )
        }
    }
}
