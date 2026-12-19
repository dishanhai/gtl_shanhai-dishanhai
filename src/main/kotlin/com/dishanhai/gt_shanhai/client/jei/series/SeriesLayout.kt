package com.dishanhai.gt_shanhai.client.jei.series

import mezz.jei.common.util.ImmutableRect2i
import kotlin.math.min

internal object SeriesLayout {
    fun full(width: Int, height: Int) = width >= 92 && height >= 108

    fun header(full: Boolean, search: Boolean, tabs: Boolean) =
        if (full) 31 + (if (search) 21 else 0) + (if (tabs) 14 else 0) else 21

    fun drawer(native: ImmutableRect2i, gx: Int, gy: Int, gw: Int, gh: Int,
               width: Int, height: Int, exclusions: Set<ImmutableRect2i>, bookmarks: Boolean): ImmutableRect2i {
        val right = native.x + native.width
        val lower = height - 26
        val leftEdge = gx + gw + 4
        val gap = native.x - leftEdge - 4
        val drawerWidth = min(gap, 190)
        val candidates = listOfNotNull(
            region(right + 4, 4, width - right - 8, lower - 4),
            region(native.x - drawerWidth - 4, 4, drawerWidth, lower - 4),
            if (bookmarks) null else region(4, 4, gx - 8, lower - 4),
            region(gx, 4, min(gw, 190), gy - 8),
            region(gx, gy + gh + 4, min(gw, 190), lower - gy - gh - 4)
        )
        return candidates.firstOrNull { candidate -> exclusions.none(candidate::intersects) }
            ?: ImmutableRect2i.EMPTY
    }

    private fun region(x: Int, y: Int, width: Int, height: Int): ImmutableRect2i? =
        if (width >= 110 && height >= 106) ImmutableRect2i(x, y, min(width, 190), min(height, 190)) else null

    fun inline(area: ImmutableRect2i, exclusions: Set<ImmutableRect2i>,
               search: Boolean = true, tabs: Boolean = true): ImmutableRect2i {
        if (area.width < 62 || area.height < 43) return ImmutableRect2i.EMPTY
        var segments = listOf(area)
        for (blocked in exclusions) {
            segments = segments.flatMap { segment ->
                val expanded = full(segment.width, segment.height)
                if (!segment.keepTop(header(expanded, search, tabs)).intersects(blocked) &&
                    (!expanded || !segment.keepBottom(22).intersects(blocked))) listOf(segment)
                else listOfNotNull(
                    segment.keepLeft((blocked.x - segment.x).coerceIn(0, segment.width)).takeIf { it.width >= 62 },
                    segment.cropLeft((blocked.x + blocked.width - segment.x).coerceIn(0, segment.width)).takeIf { it.width >= 62 }
                )
            }
        }
        return segments.maxByOrNull { it.width } ?: ImmutableRect2i.EMPTY
    }
}
