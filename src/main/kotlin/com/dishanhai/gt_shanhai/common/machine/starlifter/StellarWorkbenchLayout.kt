package com.dishanhai.gt_shanhai.common.machine.starlifter

internal data class WorkbenchArea(val x: Int, val y: Int, val width: Int, val height: Int) {
    val right get() = x + width
    val bottom get() = y + height
    fun contains(px: Double, py: Double) = px >= x && px < right && py >= y && py < bottom
    fun overlaps(other: WorkbenchArea) = width > 0 && height > 0 && other.width > 0 && other.height > 0 &&
        x < other.right && right > other.x && y < other.bottom && bottom > other.y
    fun inset(padding: Int) = WorkbenchArea(x + padding, y + padding,
        (width - padding * 2).coerceAtLeast(0), (height - padding * 2).coerceAtLeast(0))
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
) {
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
        return copy(header = free(header, 116, 24), navigation = free(navigation, 20, 16),
            inspectorContentWidth = fullPane?.let { free(it, 100, 50).width } ?: 0,
            workspace = free(workspace, 60, 42), inspector = inspector?.let { free(it, 100, 50) }?.takeIf { it.width > 0 },
            dock = free(dock, 90, 18), inventory = free(inventory, 120, 32),
            inspectorHandle = inspectorHandle?.let { free(it, 1, 16) }?.takeIf { it.width > 0 })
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
        return if (inspector != null && !inspectorDrawer) copy(inspector = shortened(inspector))
            else copy(workspace = shortened(workspace))
    }

    companion object {
        @JvmOverloads
        fun measure(width: Int, height: Int, compact: Boolean, showInspector: Boolean, inventoryHeight: Int,
                    focus: Boolean = false, navigationWidth: Int = if (compact) 28 else 124,
                    navigationHeight: Int = 220, inspectorWidth: Int = 0, minimumWorkspace: Int = 264,
                    dockWidth: Int = 272, inventoryWidth: Int = 248, inventoryOverlay: Boolean = false,
                    inspectorReveal: Float = 1f): StellarWorkbenchLayout {
            val margin = if (width >= 430) 10 else 5
            val gap = if (width >= 430) 8 else 5
            val headerHeight = if (focus) 26 else if (width >= 575) 37 else 46
            val dockHeight = 24
            val top = margin + headerHeight + gap
            val dockTop = (height - margin - dockHeight).coerceAtLeast(top)
            val inventoryExtent = inventoryHeight.coerceIn(0, (dockTop - gap - top).coerceAtLeast(0))
            val inventoryTop = dockTop - gap - inventoryExtent
            val bottom = (if (inventoryExtent > 0 && !inventoryOverlay) inventoryTop - gap else dockTop - gap).coerceAtLeast(top)
            val innerWidth = (width - 2 * margin).coerceAtLeast(0)
            val labels = width >= 525 && !compact
            val navWidth = if (focus) 0 else if (width >= 525) navigationWidth else 28
            val nav = WorkbenchArea(margin, top, navWidth.coerceIn(0, innerWidth), (bottom - top).coerceAtMost(navigationHeight))
            val start = (nav.right + if (focus) 0 else gap).coerceAtMost(width - margin)
            val available = (width - margin - start).coerceAtLeast(0)
            val sideBySide = showInspector && !focus && available >= minimumWorkspace + 132 + gap
            val preferredInspector = if (inspectorWidth == 0) (width / 4).coerceIn(132, 244) else inspectorWidth
            val targetPane = if (sideBySide) preferredInspector.coerceIn(132, available - minimumWorkspace - gap)
                else preferredInspector.coerceIn(0, available)
            val paneWidth = (targetPane * inspectorReveal).toInt()
            val sideGap = if (sideBySide) (gap * inspectorReveal).toInt() else 0
            val workWidth = if (sideBySide) available - paneWidth - sideGap else available
            val work = WorkbenchArea(start, top, workWidth, bottom - top)
            val inspector = if (showInspector && !focus && paneWidth >= 30)
                WorkbenchArea(width - margin - paneWidth, top, paneWidth, bottom - top) else null
            val handle = if (sideBySide && inspectorReveal >= .99f && work.height > 0)
                WorkbenchArea(work.right, top, sideGap, work.height) else null
            val dock = dockWidth.coerceIn(0, innerWidth)
            val inventory = inventoryWidth.coerceIn(0, innerWidth)
            return StellarWorkbenchLayout(
                WorkbenchArea(margin, margin, innerWidth, headerHeight), nav, work, inspector,
                WorkbenchArea((width - dock) / 2, dockTop, dock, dockHeight),
                WorkbenchArea((width - inventory) / 2, inventoryTop, inventory, inventoryExtent),
                labels, inspector != null && !sideBySide, handle, if (inspector == null) 0 else targetPane,
            )
        }
    }
}
