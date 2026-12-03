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
) {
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
                labels, inspector != null && !sideBySide, handle,
            )
        }
    }
}
