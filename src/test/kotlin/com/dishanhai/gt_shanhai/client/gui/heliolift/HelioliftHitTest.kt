package com.dishanhai.gt_shanhai.client.gui.heliolift

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class HelioliftHitTest {
    private fun acrossFrames(checkFrame: HelioliftDesk.(String) -> Unit) {
        val sizes = listOf(320 to 174, 320 to 213, 320 to 214, 320 to 240, 351 to 259, 352 to 260,
            429 to 245, 430 to 244, 430 to 245, 435 to 305, 436 to 251, 436 to 252, 436 to 306, 480 to 270,
            559 to 300, 560 to 299, 560 to 300, 560 to 334, 660 to 368, 700 to 420, 854 to 480, 960 to 540,
            1280 to 720, 1280 to 1024, 1920 to 1080, 3440 to 1440, 3840 to 2160)
        for ((w, h) in sizes) for (slim in listOf(false, true)) with(HelioliftDesk(w, h, slim)) {
            val panel = width - panelX
            // 依次露出栏间距、内边距、第一列，再反向收起。
            val inset = gap + pad
            for (visible in intArrayOf(0, 1, pad, pad + 1, gap, inset, inset + 1, panel / 2, panel - 1,
                panel, panel / 3, 0)) {
                positionInspector(visible.toFloat() / panel)
                val frame = "$w × $h, slim=$slim, visible=$visible"
                assertEquals(width - visible, split, frame)
                checkFrame(frame)
            }
        }
    }

    @Test fun fixedChannelEdgesMatchEveryPaintedColumn() = acrossFrames { frame ->
        for (page in listOf(StationPage.SITE, StationPage.PATHS)) {
            val top = if (page == StationPage.SITE) body + siteRail else body
            assertNull(channelAt(page, 0, left + .5, top + .5), frame)
            assertTrue(top + button <= detailTop(page), frame)
            for (count in 6..8) {
                val edges = (0..count).map { channelStart(it, count) }
                assertEquals(left, edges.first(), frame)
                assertEquals(right, edges.last() - channelGap, frame)
                val widths = edges.zipWithNext { a, b -> b - a - channelGap }
                assertTrue(widths.min() > 0 && widths.max() - widths.min() <= 1, frame)
                // 以绘制区间为准，独立检查反推列号的整数舍入、分隔缝和屏幕裁剪。
                for (x in left - 1..right) {
                    val expected = (0 until count).firstOrNull { i ->
                        x < width && x >= edges[i] && x < edges[i + 1] - channelGap
                    }
                    for (y in doubleArrayOf(top.toDouble(), top + button - .01)) {
                        assertEquals(expected, channelAt(page, count, x + .99, y)) {
                            "$frame, $page, count=$count, x=$x, y=$y"
                        }
                    }
                }
                assertNull(channelAt(page, count, left + .5, top - .01), frame)
                assertNull(channelAt(page, count, left + .5, top + button.toDouble()), frame)
            }
        }
    }

    @Test fun cameraAndReadingColumnMeetAtThePaintedEdgeWithoutDeadStrips() = acrossFrames { frame ->
        // 逐列检查摄像区两侧边界。模式键、键间空隙和上下边框均不参与拖动。
        val rows = doubleArrayOf(indexY + .5, tierY + .5, head - .01, head.toDouble(), head + u(7) + .5,
            body - .01, body.toDouble(), cy + .5, foot - .01, foot.toDouble(), dock - u(7) - .5, dock - .01,
            dock.toDouble(), toolY + .5, actionY + .5)
        for (column in -1..width) {
            val x = column + .99
            for (y in rows) {
                val picture = column in viewportX until split && y >= head && y < dock
                val reading = column in split until width && y >= body && y < foot
                assertEquals(picture, inScene(x, y), frame)
                assertEquals(picture, cameraArea(x, y), frame)
                assertEquals(reading, inReadout(x, y), frame)
            }
        }
        assertFalse(cameraArea(viewportX - .01, head.toDouble()), frame)
        assertTrue(cameraArea(viewportX.toDouble(), head.toDouble()), frame)
        assertFalse(cameraArea(split.toDouble(), head.toDouble()), frame)
        assertFalse(cameraArea(viewportX.toDouble(), dock.toDouble()), frame)
    }

    @Test fun headerControlsCameraToolsAndBottomActionsStayInSeparateBands() = acrossFrames { frame ->
        assertTrue(indexY >= margin && indexY + button <= indexLine, frame)
        assertTrue(tierY >= margin && tierY + button <= indexLine, frame)
        assertTrue(tierStart(Tier.entries.size) < skyX, frame)
        assertTrue(skyX + button < toggleX && toggleX + button < closeX, frame)
        assertEquals(width - margin - pad, closeX + button, frame)
        assertTrue(headerButtonY >= margin && headerButtonY + button <= indexLine, frame)
        assertTrue(indexLine < railTop && toolY + toolSize < head, frame)
        if (bridged) {
            assertTrue(toolY - u(1) >= margin && toolY + toolSize + u(1) <= indexLine, frame)
            if (paired) {
                assertTrue(toolX + toolWidth < skyX && toolY + toolSize < tierY, frame)
            } else assertTrue(toolX + toolWidth < tierStart(0), frame)
            assertTrue(cameraArea(cx + .5, railTop + .5), frame)
        } else assertTrue(railTop <= toolY, frame)
        for (i in 0..4) for (x in listOf(toolStart(i) + .01, toolStart(i) + toolSize - .01)) {
            assertFalse(cameraArea(x, toolY + .01), frame)
            assertFalse(cameraArea(x, toolY + toolSize - .01), frame)
        }
        assertTrue(toolX > viewportX, frame)
        assertTrue(toolX + toolWidth < (if (bridged && paired) skyX else split), frame)
        assertTrue(toolStart(0) > toolX && toolStart(4) + toolSize < toolX + toolWidth, frame)
        assertTrue(toolStart(3) + toolSize < toolStart(4), frame)
        assertTrue(toolStart(0) + toolSize < toolStart(1), frame)
        assertTrue(toolStart(1) + toolSize < toolStart(2), frame)
        assertTrue(toolStart(2) + toolSize + percentWidth < toolStart(3), frame)
        assertTrue(dock < actionY && actionY + actionHeight <= height - margin, frame)
        for (x in listOf(viewportX, cx, split - 1, width - 1)) {
            for (y in doubleArrayOf(actionY.toDouble(), actionY + actionHeight - .01)) {
                assertFalse(cameraArea(x + .5, y), frame)
                assertFalse(inReadout(x + .5, y), frame)
            }
        }
    }

    @Test fun allFourCornersOfEachModeAndDirectoryKeyRemainOutsideTheSceneAndReadings() = acrossFrames { frame ->
        val keys = StationPage.entries.indices.map { Triple(modeX(it), modeY(it), modeHeight) } +
            Triple(directoryX, directoryY, directoryHeight)
        fun hits(x: Double, y: Double) = keys.filter { (left, top, height) ->
            x >= left && x < left + modeWidth && y >= top && y < top + height
        }
        for (key in keys) {
            val (left, top, height) = key
            val x = left.toDouble()
            val y = top.toDouble()
            val xEnd = x + modeWidth
            val yEnd = y + height
            for (px in doubleArrayOf(x, xEnd - .01)) for (py in doubleArrayOf(y, yEnd - .01)) {
                assertEquals(listOf(key), hits(px, py), frame)
                assertFalse(cameraArea(px, py), frame)
                assertFalse(inReadout(px, py), frame)
            }
            assertTrue(hits(x - .01, y).isEmpty(), frame)
            assertTrue(hits(x, y - .01).isEmpty(), frame)
            assertTrue(hits(x, yEnd).isEmpty(), frame)
            assertTrue(hits(xEnd, y).isEmpty(), frame)
        }
    }

    @Test fun adjacentPhysicalPixelsPickDifferentSidesOfSceneAndChannelEdges() {
        for ((w, h) in listOf(1280 to 720, 1920 to 1080, 3440 to 1440)) {
            for (scale in 1..4) for (slim in listOf(false, true)) {
                val frame = "$w × $h, GUI scale=$scale, slim=$slim"
                with(HelioliftDesk((w + scale - 1) / scale, (h + scale - 1) / scale, slim)) {
                    // 将分界线两侧的物理像素中心换算为鼠标坐标，包含宽度不能被缩放整除的窗口。
                    fun adjacent(edge: Int, logical: Int, physical: Int): Pair<Double, Double> {
                        val first = kotlin.math.ceil(edge.toDouble() * physical / logical - .5)
                        return (first - .5) * logical / physical to (first + .5) * logical / physical
                    }
                    val (rail, scene) = adjacent(viewportX, width, w)
                    val (picture, pane) = adjacent(split, width, w)
                    val (toolbar, top) = adjacent(head, height, h)
                    val (bottom, footer) = adjacent(dock, height, h)
                    assertFalse(cameraArea(rail, top), frame)
                    assertFalse(cameraArea(scene, toolbar), frame)
                    assertTrue(cameraArea(scene, top), frame)
                    assertTrue(cameraArea(picture, bottom), frame)
                    assertFalse(cameraArea(pane, bottom), frame)
                    assertFalse(cameraArea(picture, footer), frame)
                    assertFalse(inReadout(picture, bottom), frame)
                    assertTrue(inReadout(pane, bottom), frame)
                    assertFalse(inReadout(pane, footer), frame)
                    for (page in listOf(StationPage.SITE, StationPage.PATHS)) for (count in listOf(6, 8)) {
                        val (above, first) = adjacent(channelTop(page), height, h)
                        val (last, below) = adjacent(channelTop(page) + button, height, h)
                        for (i in 0 until count) {
                            val (before, start) = adjacent(channelStart(i, count), width, w)
                            val (end, after) = adjacent(channelStart(i + 1, count) - channelGap, width, w)
                            assertNull(channelAt(page, count, before, first), frame)
                            assertNull(channelAt(page, count, start, above), frame)
                            assertEquals(i, channelAt(page, count, start, first), frame)
                            assertEquals(i, channelAt(page, count, end, last), frame)
                            assertNull(channelAt(page, count, after, last), frame)
                            assertNull(channelAt(page, count, end, below), frame)
                        }
                    }
                }
            }
        }
    }

    @Test fun readoutAndSpectrumClipToTheCurrentFrameWhileScrolling() = acrossFrames { frame ->
        val edge = width - .01
        assertFalse(inReadout(edge, body - .01), frame)
        assertEquals(split < width, inReadout(edge, body.toDouble()), frame)
        assertEquals(split < width, inReadout(edge, foot - .01), frame)
        assertFalse(inReadout(split - .01, body + .5), frame)
        // With the drawer fully closed the wide lens reaches both the top rail and the last column.
        assertEquals(bridged && split == width, cameraArea(edge, body + .5), frame)
        assertFalse(cameraArea(edge, head - .01), frame)
        assertEquals(split == width, cameraArea(edge, head + .5), frame)
        val end = minOf(right, width).toDouble()
        for (star in ReferenceStar.entries) {
            val scroll = u(13) + (star.ordinal + 1) * spectrumPitch - 1
            val expected = star.takeIf { left < end }
            assertEquals(expected, starAt(end - .01, body + .99, scroll), frame)
            assertEquals(ReferenceStar.entries.getOrNull(star.ordinal + 1)?.takeIf { left < end },
                starAt(end - .01, body + 1.0, scroll), frame)
            assertNull(starAt(end, body + .5, scroll), frame)
            assertNull(starAt(end - .01, body - .01, scroll), frame)
        }
    }

    @Test fun revealOnlyMovesByTheClippedPixelsDuringResize() {
        // 最小支持高度也能容纳七行。继续缩短模拟裁剪，检查每一个像素的滚动量。
        val last = ReferenceStar.entries.last()
        assertTrue(HelioliftDesk(320, 160).reveal(last) > 0)
        assertEquals(0, HelioliftDesk(320, 174).reveal(last))
        assertEquals(0, HelioliftDesk(320, 240).reveal(last))
        for (h in 160..240) with(HelioliftDesk(320, h)) {
            val bottom = body + u(13) + ReferenceStar.entries.size * spectrumPitch
            val scroll = reveal(last)
            assertEquals(maxOf(0, bottom - foot), scroll, "height=$h")
            assertEquals(last, starAt(left + .5, bottom - scroll - .01, scroll), "height=$h")
            if (scroll > 0) assertNull(starAt(left + .5, bottom - scroll + .99, scroll - 1), "height=$h")
        }
    }
}
