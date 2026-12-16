package com.dishanhai.gt_shanhai.client.gui.primordial

import java.math.BigInteger

/** Local GUI units, right/bottom exclusive, shared by drawing, hover feedback and LDLib. */
internal object OmegaDeck {
    data class Area(val x: Int, val y: Int, val width: Int, val height: Int) {
        val right get() = x + width
        val bottom get() = y + height
        fun contains(mx: Int, my: Int) = mx >= x && mx < right && my >= y && my < bottom
    }

    val identity = Area(4, 1, 145, 22)
    val core = Area(4, 27, 92, 73)
    val sockets = listOf(Area(195, 80, 18, 18), Area(216, 80, 18, 18))
    val socketLabels = sockets.map { Area(it.x, 69, it.width, 10) }
    val readings = List(4) { Area(100 + it % 2 * 68, 27 + it / 2 * 20, 66, 20) }
    val details = Area(100, 69, 92, 31)
    val switches = List(5) { Area(4 + it * 46, 103, 44, 15) }
    val links = List(5) { Area(4 + it * 46, 122, if (it == 4) 46 else 44, 15) }
    val controls = switches + links

    fun hovered(mx: Int, my: Int) = controls.indexOfFirst { it.contains(mx, my) }

    // GTCEu 1.4.4 VerticalTabsWidget has an 8 GU top inset and a 24 GU button pitch.
    // Leave the native button geometry intact; borrow only the inset above the first tab.
    const val TAB_INSET = 8
    const val TAB_PITCH = 24
    fun tabsY(configTop: Int, tabCount: Int) =
        (configTop - 2 - TAB_INSET - tabCount * TAB_PITCH).coerceIn(-TAB_INSET, 0)

    /** A true zero stays at the baseline; positive subpixel samples retain one pixel. */
    fun bar(value: BigInteger, peak: BigInteger, height: Int): Int {
        if (value.signum() <= 0 || peak.signum() <= 0 || height <= 0) return 0
        return value.min(peak).multiply(BigInteger.valueOf(height.toLong())).divide(peak).toInt().coerceAtLeast(1)
    }

    const val ELEVATION = 35f
    const val AZIMUTH = 24f

    /** Return to the design view by the nearest turn, not by replaying all previous orbits. */
    fun resetAzimuth(angle: Float) = angle + ((AZIMUTH - angle + 180f).mod(360f) - 180f)

    /** Relative steps remain useful at the large initial zoom of an entire ring. LDLib bounds. */
    fun stepZoom(zoom: Float, closer: Boolean) = (if (closer) zoom / 1.2f else zoom * 1.2f).coerceIn(.1f, 999f)

    /** Scheduling selection does not say whether paid work is running or waiting for output. */
    enum class Work { NONE, RUNNING, BLOCKED, MIXED }
    fun work(running: Boolean, blocked: Boolean) = when {
        running && blocked -> Work.MIXED
        blocked -> Work.BLOCKED
        running -> Work.RUNNING
        else -> Work.NONE
    }
}
