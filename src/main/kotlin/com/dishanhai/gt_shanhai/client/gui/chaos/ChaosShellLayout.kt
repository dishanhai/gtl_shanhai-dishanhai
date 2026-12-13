package com.dishanhai.gt_shanhai.client.gui.chaos

import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarWorkbenchLayout
import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea

/** One logical-coordinate contract for rendering, hit testing and focus. No knowledge of machine state. */
internal object ChaosShellLayout {
    enum class Density { WIDE, COMPACT, RAIL, MINIMAL }
    fun density(w: Int, h: Int) = when {
        w < 320 || h < 240 -> Density.MINIMAL
        w >= 560 && h >= 254 && w - 120 - 8 >= 320 -> Density.WIDE
        w >= 360 -> Density.COMPACT
        else -> Density.RAIL
    }

    private const val ARCHIVE_INDEX_MIN=120
    private const val ARCHIVE_PAPER_MIN=250
    private const val ARCHIVE_EVIDENCE_MIN=150
    private const val ARCHIVE_GAP=8

    fun solve(w: Int, h: Int, inspector: Boolean, fullscreen: Boolean, minNavText: Int,
              archive: Boolean = false): StellarWorkbenchLayout {
        val mode = density(w,h)
        val margin = minOf(if (mode == Density.WIDE) 8 else 6, w.coerceAtLeast(0)/4, h.coerceAtLeast(0)/4)
        val gap = if(mode == Density.WIDE) 8 else 6
        val inner = (w-2*margin).coerceAtLeast(0)
        val empty=WorkbenchArea(margin,margin,0,0)
        val brand=WorkbenchArea(margin,margin,minOf(inner,if(mode==Density.WIDE)152 else 132),minOf(28,(h-margin).coerceAtLeast(0)))
        val navWidth = when(mode) {
            Density.WIDE -> minNavText.coerceIn(104,144)
            Density.COMPACT -> 34
            Density.RAIL, Density.MINIMAL -> 26
        }.coerceAtMost(inner)
        val showLabels = mode == Density.WIDE
        val dockH = minOf(if (showLabels) 28 else 24,(h-2*margin).coerceAtLeast(0))
        val dockY = h-margin-dockH
        val top = if(fullscreen) 0 else minOf(brand.bottom+gap,dockY)
        val left = if(fullscreen) margin else minOf(margin+navWidth+gap,margin+inner)
        val areaW=(w-margin-left).coerceAtLeast(0)
        val bottom=(dockY-if(showLabels)10 else 8).coerceAtLeast(top)
        val paneDefault=when(mode) {
            Density.WIDE -> readoutWidth(areaW)
            else -> areaW
        }.coerceAtMost(areaW)
        // The archive owns stable chapter/paper columns. Reserve an evidence track only
        // when it fits; otherwise the evidence floats over the existing reading surface.
        val archiveSpare=areaW-ARCHIVE_INDEX_MIN-ARCHIVE_PAPER_MIN-2*ARCHIVE_GAP
        val separate=showLabels && if(archive) archiveSpare>=ARCHIVE_EVIDENCE_MIN && bottom-top>=118
            else areaW-paneDefault-gap>=264
        val paneW=if(archive && separate)
            minOf((areaW/4).coerceIn(ARCHIVE_EVIDENCE_MIN,paneDefault),archiveSpare) else paneDefault
        // The action dock begins to the right of the rail. Use its height for the last
        // two destinations on short windows, without shrinking or scrolling the icons.
        val nav=if(fullscreen) empty else WorkbenchArea(margin,top,navWidth,(h-margin-top).coerceAtLeast(0))
        val work=if(fullscreen) WorkbenchArea(0,0,w,h) else WorkbenchArea(left,top,
            if((inspector || archive) && separate) areaW-paneW-gap else areaW,bottom-top)
        val side=if(inspector && !fullscreen) WorkbenchArea(w-margin-paneW,top,paneW,bottom-top) else null
        return StellarWorkbenchLayout(brand,nav,work,side,WorkbenchArea(left,dockY,areaW,dockH),
            empty,showLabels,side!=null && !separate,null,if(side!=null)paneW else 0)
    }

    data class Rail(val rows: Int, val step: Int, val heading: Int, val gap: Int, val padding: Int)

    fun rail(area: WorkbenchArea, pages: Int, labels: Boolean): Rail {
        val heading = if (labels) 15 else 11
        val step = if (labels) 28 else 25
        if (area.width < 20) return Rail(0, step, 0, 0, 0)
        if (area.height >= pages * step + 3 * heading + 18)
            return Rail(pages, step, heading, 6, 3)
        // 320×240 leaves exactly 194 units below the brand.
        val pitch = ((area.height - 2) / pages).coerceIn(24, step)
        return Rail(((area.height - 2) / pitch).coerceIn(0, pages), pitch, 0, 0, 1)
    }

    private fun readoutWidth(width: Int) = (width / 3).coerceIn(176, 208)

    /** Same raster and projection with or without the inspector. It shares the lower
     * right track with the queue summary, or covers only the model on small windows. */
    data class Overview(val scene: WorkbenchArea, val readings: WorkbenchArea, val inspector: WorkbenchArea) {
        val sideBySide get() = readings.x > scene.x
    }

    fun overview(area: WorkbenchArea): Overview {
        if (area.width >= 476 && area.height >= 248) {
            val w = readoutWidth(area.width)
            val strip = WorkbenchArea(area.right - w, area.y, w, 140)
            val side = strip.copy(y = strip.bottom + 7, height = area.bottom - strip.bottom - 7)
            return Overview(area.copy(width = area.width - w - 8), strip, side)
        }
        val h = minOf(if (area.width >= 390) 58 else 60, (area.height - 50).coerceAtLeast(0))
        val strip = area.copy(y = area.bottom - h, height = h)
        val scene = area.copy(height = if (h == 0) area.height else area.height - h - 5)
        return Overview(scene, strip, scene)
    }

    fun archiveIndex(layout: StellarWorkbenchLayout): WorkbenchArea? {
        val work=layout.workspace
        // The dock spans the full pane budget, unaffected by showing evidence.
        if(!layout.labels || layout.navigation.width==0 || layout.dock.width<408 || work.height<118) return null
        val w=minOf(138,work.width-ARCHIVE_PAPER_MIN-ARCHIVE_GAP)
        return if(w>=ARCHIVE_INDEX_MIN) work.copy(width=w) else null
    }

    /** Preserve a menu's first row, only moving to keep its returning action visible after a resize. */
    fun toolWindowOffset(offset: Int, count: Int, visible: Int, target: Int = -1): Int {
        val max=(count-visible).coerceAtLeast(0)
        val clamped=offset.coerceIn(0,max)
        if(target !in 0 until count || visible<=0) return clamped
        return clamped.coerceIn((target-visible+1).coerceAtLeast(0),target).coerceAtMost(max)
    }

    /** Only the transient pane may move below a real Toast. Neither the camera nor primary moves. */
    fun avoid(area: WorkbenchArea, notice: WorkbenchArea?): WorkbenchArea {
        if(notice == null || !area.overlaps(notice)) return area
        val y=(notice.bottom+2).coerceIn(area.y,area.bottom)
        val below=area.copy(y=y,height=area.bottom-y)
        if(below.height>=66) return below
        // Several stacked Toasts may reach the bottom of the workspace. Try a readable
        // side strip first; this affects only the transient surface, never the raster or dock.
        val left=(notice.x-2-area.x).coerceIn(0,area.width)
        val right=(notice.right+2).coerceIn(area.x,area.right)
        val sides=listOf(area.copy(width=left),area.copy(x=right,width=area.right-right))
        return sides.filter { it.width>=96 && it.height>=54 }.maxByOrNull { it.width } ?: below
    }

    /** Fixed lead width per logical size, independent of selection, translation or status. */
    fun leadWidth(dock: WorkbenchArea, wide: Boolean): Int {
        val desired=if(wide) (dock.width/4).coerceIn(112,160) else 100
        return minOf(desired,(dock.width-32).coerceAtLeast(0))
    }

    /** Includes More when any secondary action overflows. Buttons never become fractional-width targets. */
    fun visibleSecondary(dock: WorkbenchArea, wide: Boolean): Int =
        ((dock.width-leadWidth(dock,wide)-8)/24).coerceIn(0,if (wide) 6 else 3)
}
