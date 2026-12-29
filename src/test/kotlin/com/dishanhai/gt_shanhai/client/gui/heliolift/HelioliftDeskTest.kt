package com.dishanhai.gt_shanhai.client.gui.heliolift

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class HelioliftDeskTest {
    @Test fun bridgedControlsRecoverTheEntireHeaderGapWithoutCoveringTheLens() {
        with(HelioliftDesk(640, 400)) {
            assertTrue(bridged && hasRack && hasDial(true))
            assertEquals(1416, (split - viewportX) * 4)
            assertEquals(1212, (dock - head) * 4)
            assertEquals(tierY, headerButtonY)
            assertEquals(cx, actionX(172) + 86)
        }
        for (w in listOf(320, 427, 430, 550, 560, 564, 580, 600, 640, 854, 960, 1088, 1920)) {
            for (h in listOf(174, 214, 244, 299, 300, 314, 334, 360, 400, 480, 521, 720, 1080)) {
                for (slim in listOf(true, false)) with(HelioliftDesk(w, h, slim)) {
                    val msg = "$w × $h · $slim"
                    assertEquals(toolX + toolWidth, toolStart(4) + toolSize + u(1), msg)
                    if (bridged) {
                        assertTrue(toolX + toolWidth + gap <= (if (paired) skyX else statusX), msg)
                        assertTrue(toolX > margin + u(120) && titleEnd < toolX, msg)
                        assertTrue(toolY > margin && toolY + toolSize < indexLine, msg)
                        assertEquals(railTop, head, msg)
                    } else assertTrue(toolY + toolSize < head, msg)
                    for (actions in listOf(u(136), u(172), u(226))) {
                        val room = sourceWidth(actions)
                        val x = actionX(actions)
                        assertTrue(x >= margin + gap + room, msg)
                        assertTrue(x + actions <= width - margin - gap - room, msg)
                        positionInspector(.45f)
                        assertEquals(x, actionX(actions), msg)
                    }
                }
            }
        }
    }

    @Test fun rackAndDialOnlyOccupyVacantRailSpace() {
        for (w in listOf(320, 480, 560, 600, 640, 690, 800, 1024, 1920)) {
            for (h in 174..1100 step 3) with(HelioliftDesk(w, h)) {
                assertFalse(HelioliftDesk(w, h, true).hasRack)
                if (hasDial(hasRack)) assertTrue(labelled && dialY >= rackTop && dialY + dialHeight <= dock)
                if (!hasRack) return@with
                assertTrue(labelled && rackTop > railTop + navHeight && slot >= 19)
                assertTrue(rackTop + rackHeight <= if (hasDial(true)) dialY - gap else dock)
                for (i in 0..15) {
                    val x = partX(i)
                    val y = partY(i)
                    assertTrue(x >= margin + pad && x + slot <= margin + navWidth - pad)
                    assertTrue(y > rackTop + u(12) && y + slot <= rackTop + rackHeight - pad)
                    assertFalse(cameraArea(x + .5, y + .5))
                    if (i % 4 != 3) assertTrue(x + slot < partX(i + 1))
                    if (i < 12) assertTrue(y + slot < partY(i + 4))
                }
            }
        }
    }

    @Test fun cameraScalesReportWrappedOffsetsAndRollbackWithTheCamera() {
        with(HelioliftCamera()) {
            assertEquals(0f, yawOffset)
            assertEquals(0f, pitchOffset)
            turn(PI.toFloat() * 1.5f, -.2f)
            assertEquals(-PI.toFloat() / 2, yawOffset, .00001f)
            assertEquals(-.2f, pitchOffset, .00001f)
            val start = yawOffset to pitchOffset
            begin()
            turn(-.32f, .12f)
            assertNotEquals(start, yawOffset to pitchOffset)
            end(true)
            assertEquals(start, yawOffset to pitchOffset)
            assertEquals(elevationDelta(true), elevationDelta(false), .0001f)
            turn(0f, -9f)
            assertEquals(-1.54, HelioliftLens.View.OVERVIEW.pitch + elevationDelta(false), .00001)
            assertEquals(-1.54, .52 + elevationDelta(true), .00001)
            reset()
            assertEquals(0f, yawOffset)
            assertEquals(0f, pitchOffset)
        }
    }

    @Test fun expandingAnAccountShowsItsLedgerWithoutMovingAnAlreadyVisibleGroup() {
        val p = StationPage.SITE
        with(HelioliftDesk(640, 360)) {
            val rows = productionRows(p)
            assertEquals(12, rows)
            // The account at line 10 fits, but its six lines of detail do not.
            val start = productionOffset(p, 0, 20, 10, 17)
            assertEquals(5, start)
            assertEquals(start, productionOffset(p, start, 20, 10, 17))
            assertEquals(7, productionOffset(p, 7, 20, 10, 17))
            assertEquals(10, productionOffset(p, 16, 20, 11, 18))
        }
    }

    @Test fun navigatingWrappedDetailsKeepsTheRequestedRowReachableAtEverySize() {
        for ((w, h) in listOf(320 to 174, 320 to 180, 360 to 240, 640 to 360, 960 to 540))
            for (p in listOf(StationPage.SITE, StationPage.PATHS)) with(HelioliftDesk(w, h)) {
                val rows = productionRows(p)
                val limit = 45 - rows
                for (at in listOf(0, 7, 17, 44)) for (offset in listOf(0, 5, limit))
                    for (end in listOf(at + 1, minOf(at + 7, 45), 45)) {
                        val top = productionOffset(p, offset, limit, at, end)
                        assertTrue(top in 0..limit)
                        assertTrue(at in top until top + rows)
                        assertTrue(minOf(end, at + rows) <= top + rows)
                        assertEquals(top, productionOffset(p, top, limit, at, end))
                    }
            }
    }

    @Test fun localLampsAndProductionRowsRemainDisjointDuringTheSlide() {
        for ((w, h) in listOf(320 to 174, 320 to 180, 320 to 240, 430 to 245, 480 to 270,
            560 to 300, 640 to 360, 960 to 540, 1920 to 1080)) {
            for (slim in listOf(true, false)) with(HelioliftDesk(w, h, slim)) {
                for (page in listOf(StationPage.SITE, StationPage.PATHS)) {
                    val capacity = productionRows(page)
                    assertTrue(capacity >= 3)
                    assertTrue(productionStep(page) in 1 until capacity)
                    assertTrue(productionY(page, capacity) <= foot - pad)
                    assertTrue(productionY(page, capacity + 1) > foot - pad)
                    assertEquals(channelEnd(page) + button + pad, productionY(page, 0))
                    for (i in 0..20) {
                        positionInspector(i / 20f)
                        assertNull(channelAt(page, 8, left.toDouble(), productionTop(page).toDouble()))
                        assertFalse(inScene(left.toDouble(), productionTop(page).toDouble()))
                    }
                }
                val maxActions = width - 2 * (margin + gap + button)
                for (bar in listOf(100, 120, maxActions)) {
                    val src = sourceWidth(bar)
                    assertTrue(src >= button)
                    assertTrue((width - bar) / 2 + bar + gap <= width - margin - src)
                }
            }
        }
    }

    @Test fun inspectorSlidesWithoutMovingTheModeKeysOrReflowingTheReadings() {
        for (w in listOf(320, 351, 352, 360, 429, 430, 435, 436, 480, 559, 560, 835, 960, 1920)) {
            for (h in listOf(174, 210, 240, 245, 270, 300, 334, 540, 1080)) for (slim in listOf(false, true)) {
                val desk = HelioliftDesk(w, h, slim)
                val open = desk.split
                val textWidth = desk.span
                val original = desk.diameter
                val middle = (desk.head + desk.dock) / 2.0
                fun modes() = StationPage.entries.indices.map { Triple(desk.modeX(it), desk.modeY(it), desk.modeWidth) }
                val fixedModes = modes()
                val directory = desk.directoryX to desk.directoryY
                val toggle = desk.toggleX
                val tools = (0..4).map(desk::toolStart)
                for (step in 0..20) with(desk) {
                    positionInspector(step / 20f)
                    val frame = "$w × $h, slim=$slim, step=$step"
                    assertEquals(textWidth, right - left, frame)
                    assertEquals(split + gap, paneX, frame)
                    assertEquals(paneX + pad, left, frame)
                    assertEquals(fixedModes, modes(), frame)
                    assertEquals(directory, directoryX to directoryY, frame)
                    assertEquals(toggle, toggleX, frame)
                    assertEquals(tools, (0..4).map { toolStart(it) }, frame)
                    assertEquals((viewportX + split) / 2, cx, frame)
                    assertEquals((head + dock) / 2, cy, frame)
                    assertTrue(split in open..width && diameter >= original, frame)
                    val extent = minOf(split - viewportX, dock - head)
                    assertEquals(extent - u(4), diameter, frame)
                    assertTrue(skyDiameter in extent * .998f..extent * 1.012f, frame)
                    assertTrue(inScene(split - .01, middle), frame)
                    assertFalse(inScene(split.toDouble(), middle), frame)
                    assertFalse(inReadout(split.toDouble(), body - .01), frame)
                    assertFalse(inReadout(split.toDouble(), foot.toDouble()), frame)
                    assertFalse(inReadout(width.toDouble(), middle), frame)
                    assertEquals(split < width, inReadout(split.toDouble(), middle), frame)
                    assertFalse(cameraArea(toolX + .5, toolY + .5), frame)
                    assertFalse(cameraArea(toggleX + .5, indexY + .5), frame)
                    assertTrue(cameraArea(cx.toDouble(), cy.toDouble()), frame)
                    assertTrue(toolX > viewportX, frame)
                    val toolBottom = toolY + toolSize + u(1)
                    val toolRight = toolX + toolWidth
                    if (bridged) {
                        assertTrue(titleEnd < toolX && toolBottom < railTop, frame)
                        if (paired) assertTrue(toolBottom < tierY && toolRight < skyX, frame)
                        else assertTrue(toolRight < statusX && toolRight < split, frame)
                    } else assertTrue(toolRight < split && toolBottom < head, frame)
                    assertFalse(inReadout(toolRight - .5, toolBottom - .5), frame)
                    assertFalse(cameraArea(toolRight - .5, toolBottom - .5), frame)
                    assertTrue(actionY > foot && actionY + actionHeight <= height - margin, frame)
                }
                assertEquals(open, desk.split)
                desk.positionInspector(1.1f)
                assertEquals(open, desk.split)
                desk.positionInspector(-.1f)
                assertEquals(w, desk.split)
            }
        }
    }

    @Test fun pageKeysLeaveOneWholeLineVisibleAcrossEveryScrollBoundary() {
        for (w in listOf(320, 360, 480, 854, 1920, 3840)) {
            for (h in listOf(174, 200, 210, 240, 249, 270, 334, 540, 1080)) with(HelioliftDesk(w, h)) {
                for (page in StationPage.entries) {
                    val area = foot - detailTop(page)
                    val step = pageStep(page)
                    assertTrue(step in 1..u(52))
                    val row = u(20)
                    for (start in 0..area) {
                        val before = start + row <= area
                        val after = start >= step && start - step + row <= area
                        assertTrue(before || after, "$page row at $start lost across a page break in $w × $h")
                    }
                }
            }
        }
    }

    @Test fun fixedInstrumentsLeaveSpaceForTheDiagnosticRows() {
        assertFalse(HelioliftDesk(320, 174).pinMeter)
        assertTrue(HelioliftDesk(320, 240).pinMeter)
        for (w in listOf(320, 436, 480, 854, 1920)) for (h in 174..560) with(HelioliftDesk(w, h)) {
            val site = StationPage.SITE
            val paths = StationPage.PATHS
            val meter = meterHeight + paneGap
            assertEquals(body + siteRail, channelTop(site))
            assertEquals(body, channelTop(paths))
            assertTrue(channelTop(paths) + button < detailTop(paths))
            assertEquals(channelEnd(paths), detailTop(paths))
            assertEquals(channelEnd(paths) + siteRail, channelEnd(site))
            assertEquals(foot - channelEnd(site) - meter >= u(40), pinMeter, "$w × $h")
            assertEquals(detailTop(paths) + siteRail + (if (pinMeter) meter else 0), detailTop(site))
            assertTrue(foot - detailTop(site) >= u(40), "$w × $h")
            assertTrue(pageStep(site) >= u(20), "$w × $h")
            for (page in listOf(StationPage.STARS, StationPage.PLAN, StationPage.THEORY)) {
                assertEquals(body, detailTop(page))
                assertNull(channelAt(page, 8, left + .5, body + .5))
            }
        }
    }

    @Test fun opticalSelectorsRespectTheirGuttersAndFixedBounds() {
        for (w in listOf(320, 360, 436, 480, 854, 1920)) for (count in listOf(6, 8)) {
            val d = HelioliftDesk(w, 270)
            for (i in 0 until count) {
                val x = d.channelStart(i, count)
                val end = d.channelStart(i + 1, count) - d.channelGap
                assertTrue(end - x >= 16)
                for (page in listOf(StationPage.SITE, StationPage.PATHS)) {
                    val top = d.channelTop(page)
                    assertEquals(i, d.channelAt(page, count, x.toDouble(), top.toDouble()))
                    assertEquals(i, d.channelAt(page, count, end - .01, top + d.button - .01))
                    assertNull(d.channelAt(page, count, end.toDouble(), top.toDouble()))
                    assertNull(d.channelAt(page, count, x.toDouble(), top + d.button.toDouble()))
                    assertNull(d.channelAt(page, count, x.toDouble(), top - .1))
                    assertNull(d.channelAt(page, count, x.toDouble(), d.detailTop(page) + .1))
                }
            }
        }
    }

    @Test fun pointerSelectionRevealsTheWholeSpectrumAndNeverSelectsTheFootnote() {
        val d = HelioliftDesk(360, 210)
        val x = d.left + 10.0
        val y = d.body + d.u(13)
        for (s in ReferenceStar.entries) {
            val top = y + s.ordinal * d.spectrumPitch
            val scroll = d.reveal(s)
            assertEquals(s, d.starAt(x, top + .1 - scroll, scroll))
            assertTrue(top + d.spectrumPitch - scroll <= d.foot)
        }
        assertNull(d.starAt(x, y - .1, 0))
        assertNull(d.starAt(x, y + .1, d.spectrumPitch * 7))
        assertNull(d.starAt(d.left - .01, y + .1, 0))
        assertNull(d.starAt(x, d.foot.toDouble(), 0))
    }

    @Test fun firstConfirmedFaultTakesPriorityOverAnUnloadedPath() {
        fun selection(vararg states: HelioliftSurvey.Status) =
            firstDiagnostic(states.map { HelioliftSurvey.Channel(it, null) })
        assertEquals(0, selection(HelioliftSurvey.Status.CLEAR))
        assertEquals(1, selection(HelioliftSurvey.Status.CLEAR, HelioliftSurvey.Status.UNLOADED))
        assertEquals(2, selection(HelioliftSurvey.Status.CLEAR, HelioliftSurvey.Status.UNLOADED,
            HelioliftSurvey.Status.LENS, HelioliftSurvey.Status.BLOCKED))
        assertEquals(1, selection(HelioliftSurvey.Status.UNLOADED, HelioliftSurvey.Status.BLOCKED))
    }

    private fun contrast(a: Int, b: Int): Double {
        fun luminance(rgb: Int): Double {
            fun channel(shift: Int): Double {
                val n = ((rgb ushr shift) and 255) / 255.0
                return if (n <= .04045) n / 12.92 else ((n + .055) / 1.055).pow(2.4)
            }
            return .2126 * channel(16) + .7152 * channel(8) + .0722 * channel(0)
        }
        val x = luminance(a)
        val y = luminance(b)
        return (maxOf(x, y) + .05) / (minOf(x, y) + .05)
    }

    @Test fun readingsAndKeyLabelsStayLegibleAndGainContrastInAccessibilityMode() {
        val normal = HelioliftPalette(false)
        val high = HelioliftPalette(true)
        assertEquals(0xff171826.toInt(), normal.screen)
        assertEquals(0xff000000.toInt(), high.screen)
        val labels = listOf(HelioliftPalette::text, HelioliftPalette::dim, HelioliftPalette::accent,
            HelioliftPalette::warning, HelioliftPalette::pending, HelioliftPalette::clear, HelioliftPalette::disabled)
        val surfaces = listOf(HelioliftPalette::screen, HelioliftPalette::chassis, HelioliftPalette::face,
            HelioliftPalette::selected, HelioliftPalette::hot)
        for (surface in surfaces) {
            for (color in labels) {
                val standard = contrast(surface(normal), color(normal))
                val enhanced = contrast(surface(high), color(high))
                assertTrue(standard >= 4.5 && enhanced >= 7.0 && enhanced > standard,
                    "${color.name} on ${surface.name}: $standard / $enhanced")
            }
        }
    }

    @Test fun highContrastIncreasesSeparationForEveryMeterFill() {
        val fills = Tier.entries.map(HelioliftArt::accent) + ReferenceStar.entries.map { it.color }
        for (fill in fills) {
            fun ratio(high: Boolean) = contrast(fill, meterTrack(high))
            assertTrue(ratio(false) >= 3.0 && ratio(true) >= 5.0 && ratio(true) > ratio(false),
                "Meter ${fill.toUInt().toString(16)}: ${ratio(false)} / ${ratio(true)}")
        }
    }

    @Test fun blueprintSelectorsFitTheHeaderAndKeepTheirGutters() {
        for (w in 320..965) for (h in listOf(174, 213, 214, 240, 245, 299, 300, 540)) {
            with(HelioliftDesk(w, h)) {
                val size = "$w × $h"
                val boundaries = (0..Tier.entries.size).map { tierStart(it) }
                assertEquals(statusX, boundaries.first(), size)
                assertTrue(boundaries.last() <= statusEnd && boundaries.last() < skyX, size)
                assertTrue(tierY >= margin && tierY + button <= indexLine, size)
                assertTrue(titleEnd - (margin + pad) >= u(91), size)
                if (paired) {
                    assertEquals(margin + pad, statusX, size)
                    assertEquals(closeX + button, statusEnd, size)
                    assertTrue(tierY > indexY, size)
                } else {
                    assertTrue(statusEnd < skyX, size)
                    assertEquals(margin + (headerHeight - button) / 2, tierY, size)
                }
                val keys = boundaries.zipWithNext { a, b -> b - a - u(2) }
                assertTrue(keys.first() >= u(50) && keys.all { it >= u(40) }, size)
                assertTrue(keys.first() > keys[1] && abs(keys[1] - keys[2]) <= 1, size)
                if (h == 240) {
                    val bottom = body + u(13) + ReferenceStar.entries.size * spectrumPitch
                    assertTrue(bottom + u(3) + 2 * u(11) <= foot, size)
                }
            }
        }
    }

    @Test fun navigationChangesAtBothWidthAndHeightBreakpointsAndCanAlwaysCollapse() {
        val single = listOf(320 to 174, 429 to 245, 430 to 244, 480 to 240, 960 to 240)
        val paired = listOf(430 to 245, 435 to 270, 436 to 251, 436 to 252, 436 to 260, 436 to 306,
            480 to 270, 559 to 540, 960 to 299)
        val labelled = listOf(560 to 300, 643 to 383, 960 to 540, 1920 to 1080)
        for ((w, h) in single + paired + labelled) {
            val size = "$w × $h"
            val expanded = HelioliftDesk(w, h)
            val collapsed = HelioliftDesk(w, h, slim = true)
            assertEquals((w to h) in single, expanded.narrow, size)
            assertEquals((w to h) in paired, expanded.grid, size)
            assertEquals((w to h) in labelled, expanded.labelled, size)
            assertFalse(collapsed.grid || collapsed.labelled, size)
            assertEquals(expanded.panelX, collapsed.panelX, size)
            assertEquals(expanded.span, collapsed.span, size)
            assertEquals(expanded.head, collapsed.head, size)
            assertEquals(expanded.dock, collapsed.dock, size)
            if (expanded.narrow) assertEquals(expanded.viewportX, collapsed.viewportX, size)
            else assertTrue(collapsed.viewportX < expanded.viewportX, size)
            assertTrue(collapsed.diameter >= expanded.diameter, size)
        }
    }

    @Test fun selectedSpectrumIsReadableEvenAtTheShortestHeight() {
        for ((w, h) in listOf(320 to 174, 360 to 210, 320 to 240, 480 to 270, 960 to 540, 1920 to 1080)) {
            val d = HelioliftDesk(w, h)
            for (star in ReferenceStar.entries) {
                val row = d.body + d.u(13) + d.spectrumPitch * star.ordinal - d.reveal(star)
                assertTrue(row >= d.body && row + d.spectrumPitch <= d.foot, "$star $w × $h")
            }
        }
    }

    @Test fun previewAndReadingsStayInSeparatePanesAcrossScaleAndWidthTransitions() {
        val widths = listOf(320, 351, 352, 360, 427, 429, 430, 435, 436, 437, 480, 559, 560, 561, 659, 660,
            661, 720, 854, 923, 924, 960, 1088, 1089, 1090, 1920, 2560)
        val heights = listOf(174, 213, 214, 240, 244, 245, 259, 260, 270, 299, 300, 305, 306, 333, 334,
            335, 367, 368, 369, 420, 480, 540, 551, 552, 607, 608, 720, 1080)
        for (w in widths) for (h in heights) for (slim in listOf(false, true)) {
            val size = "$w × $h, slim=$slim"
            with(HelioliftDesk(w, h, slim)) {
                assertEquals(w < 430 || h < 245, narrow, size)
                assertEquals(h < 214, short, size)
                assertEquals(w < 560 || h < 300, paired, size)
                assertTrue(indexLine < railTop && railTop < body, size)
                assertTrue(foot - body >= u(100), size)
                assertEquals(foot, dock, size)
                assertTrue(foot < actionY && actionY + actionHeight <= h - margin, size)
                if (bridged) {
                    assertTrue(!narrow && toolY > margin && toolY + toolSize < indexLine, size)
                    if (paired) {
                        assertTrue(toolY + toolSize + u(1) < tierY, size)
                        assertTrue(toolX + toolWidth + gap <= skyX, size)
                    } else assertTrue(toolX + toolWidth + gap <= statusX, size)
                    assertEquals(railTop, head, size)
                } else {
                    assertTrue(body < head && railTop < toolY && toolY + toolSize < head, size)
                }
                assertTrue(split < left && right < w && span == right - left, size)
                assertEquals(w - margin - pad, right, size)
                assertTrue(paneWidth in u(156)..u(232) && span >= u(148), size)
                assertTrue(diameter >= u(79), size)
                val inset = u(4) / 2
                assertTrue(cx - diameter / 2 >= viewportX + inset && cx + (diameter + 1) / 2 <= split - inset, size)
                assertTrue(cy - diameter / 2 >= head + inset && cy + (diameter + 1) / 2 <= dock - inset, size)
            }
        }
    }

    @Test fun mediumHeaderGivesTheCameraItsOwnRowWithoutShrinkingTheLens() {
        with(HelioliftDesk(480, 270)) {
            assertTrue(paired && bridged)
            assertEquals(166, dock - head)
            assertEquals(headerButtonY, toolY)
        }
        for (w in 320..560) for (h in listOf(174, 213, 214, 244, 245, 270, 299)) {
            for (slim in listOf(false, true)) with(HelioliftDesk(w, h, slim)) {
                assertEquals(!narrow, bridged)
                assertTrue(emblemY(false) + emblemSize < tierY)
                assertTrue(titleEnd - emblemX - emblemSize >= u(100))
                if (bridged) {
                    assertTrue(toolY + toolSize + u(1) < tierY)
                    assertTrue(toolX + toolWidth + gap <= skyX)
                }
            }
        }
    }

    @Test fun theShorterAxisLimitsScaleAndLargeDisplaysStopAtTheCap() {
        assertEquals(100, HelioliftDesk(320, 240).u(100))
        assertEquals(100, HelioliftDesk(560, 334).u(100))
        assertEquals(100, HelioliftDesk(660, 368).u(100))
        assertEquals(106, HelioliftDesk(700, 720).u(100))
        assertEquals(125, HelioliftDesk(825, 720).u(100))
        assertEquals(136, HelioliftDesk(1024, 501).u(100))
        assertEquals(150, HelioliftDesk(1024, 552).u(100))
        assertEquals(165, HelioliftDesk(2560, 1080).u(100))
    }

    @Test fun fivePagesAndDirectoryFitTheNavigationRailInReadingOrder() {
        assertEquals(listOf("site", "paths", "plan", "stars", "theory"), StationPage.entries.map { it.key })
        for (w in 320..965) for (h in listOf(174, 240, 245, 270, 300, 306, 540)) for (slim in listOf(false, true)) {
            val size = "$w × $h, slim=$slim"
            with(HelioliftDesk(w, h, slim)) {
                assertEquals(margin + navWidth + gap, viewportX, size)
                assertTrue(railTop + navHeight <= dock, size)
                assertTrue(directoryY >= railTop && directoryY + directoryHeight <= railTop + navHeight, size)
                assertTrue(modeHeight >= u(15) && modeWidth >= u(18), size)
                if (grid) {
                    assertEquals(modeHeight, modeWidth, size)
                    assertEquals(modeX(1), directoryX, size)
                    assertEquals(modeY(4), directoryY, size)
                    assertEquals(modeHeight, directoryHeight, size)
                } else {
                    assertEquals(modeX(0), directoryX, size)
                    assertTrue(directoryY + directoryHeight < modeY(0), size)
                    if (labelled) assertTrue(modeWidth >= u(80), size)
                    else assertTrue(modeWidth <= u(24), size)
                }
                for (i in StationPage.entries.indices) {
                    assertTrue(modeX(i) > margin && modeX(i) + modeWidth < margin + navWidth, size)
                    assertTrue(modeY(i) > railTop && modeY(i) + modeHeight < railTop + navHeight, size)
                    if (grid && i % 2 == 1) {
                        assertTrue(modeX(i - 1) + modeWidth < modeX(i), size)
                        assertEquals(modeY(i - 1), modeY(i), size)
                    } else {
                        assertEquals(modeX(0), modeX(i), size)
                        if (i > 0) assertTrue(modeY(i - 1) + modeHeight < modeY(i), size)
                    }
                }
            }
        }
    }

    @Test fun fourViewKeysZoomControlsAndReturnRemainSeparateAtEveryScale() {
        for (width in 320..1290) for (height in listOf(174, 214, 245, 270, 300, 540, 960)) {
            with(HelioliftDesk(width, height)) {
                val starts = (0..3).map(::viewX) + (0..3).map(::viewToolX) + viewBackX
                assertTrue(viewTitleWidth >= u(96), "title at $width × $height")
                assertTrue(starts.zipWithNext().all { (a, b) -> b - a > button })
                assertTrue(viewToolX(3) - percentWidth > viewToolX(2) + button)
                assertTrue(viewBarX >= margin && viewBarX + viewBarWidth <= width - margin)
                for (x in starts) {
                    assertTrue(viewBarAt(x.toDouble(), indexY.toDouble()))
                    assertTrue(viewBarAt(x + button - .001, indexY + button - .001))
                }
                assertFalse(viewBarAt(viewBackX.toDouble(), viewBarEnd.toDouble()))
                assertFalse(viewBarAt(viewBarX - .01, indexY.toDouble()))
            }
        }
    }

    @Test fun cancellingRestoresTheLastReleasedPoseAndDraggingDisablesWheelZoom() {
        val camera = HelioliftCamera()
        fun pose() = Triple(camera.yaw, camera.pitch, camera.zoom)
        val initial = pose()
        camera.magnify(1.5)
        assertEquals(1.18f, camera.zoom, .00001f)
        camera.begin()
        camera.turn(.23f, -.71f)
        val dragged = pose()
        assertTrue(camera.dragging)
        assertEquals(initial.first + .23f, camera.yaw, .00001f)
        assertEquals(initial.second - .71f, camera.pitch, .00001f)
        camera.magnify(-4.0)
        camera.end(cancel = false)
        assertFalse(camera.dragging)
        assertEquals(dragged, pose())
        camera.end(cancel = true)
        assertEquals(dragged, pose())

        camera.begin()
        camera.turn(-1.4f, 2f)
        assertNotEquals(dragged, pose())
        camera.end(cancel = true)
        assertFalse(camera.dragging)
        assertEquals(dragged, pose())
        camera.begin()
        camera.turn(1f, 1f)
        camera.reset()
        camera.end(cancel = true)
        assertFalse(camera.dragging)
        assertEquals(initial, pose())
    }

    @Test fun orbitWrapsInBothDirectionsAndZoomRejectsInvalidSteps() {
        for (direction in listOf(-1, 1)) {
            val camera = HelioliftCamera()
            val expected = camera.yaw + direction * .25f
            camera.turn(direction * (20 * PI + .25).toFloat(), direction * 10f)
            assertTrue(abs(camera.yaw) < 2 * PI)
            assertEquals(sin(expected), sin(camera.yaw), .00001f)
            assertEquals(cos(expected), cos(camera.yaw), .00001f)
            assertEquals(direction * 1.54f, camera.pitch)
            camera.magnify(direction * 100.0)
            assertEquals(direction < 0, camera.canZoomIn())
            assertEquals(direction > 0, camera.canZoomOut())
            val limit = if (direction > 0) 2.35f else .68f
            assertEquals(limit, camera.zoom)
            for (step in listOf(Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY)) {
                camera.magnify(step)
                assertEquals(limit, camera.zoom)
            }
            camera.magnify(-direction * .5)
            assertTrue(camera.canZoomIn() && camera.canZoomOut())
            assertEquals(limit - direction * .06f, camera.zoom, .00001f)
            val yaw = camera.yaw
            val pitch = camera.pitch
            camera.turn(Float.NaN, .83f)
            camera.turn(.65f, Float.POSITIVE_INFINITY)
            assertEquals(yaw, camera.yaw)
            assertEquals(pitch, camera.pitch)
        }
    }

    @Test fun stageFiveReferenceKeepsSevenSpectraAndFractionalUpkeepDistinctFromTheThreeBlueprints() {
        val expected = linkedMapOf(
            "M" to Triple(Tier.STANDARD, 1000, "75"),
            "K" to Triple(Tier.STANDARD, 1500, "112.5"),
            "G" to Triple(Tier.STANDARD, 2000, "150"),
            "F" to Triple(Tier.STANDARD, 2500, "187.5"),
            "A" to Triple(Tier.AB, 3000, "225"),
            "B" to Triple(Tier.AB, 5000, "375"),
            "O" to Triple(Tier.O, 10000, "750")
        )
        assertEquals(expected.keys.toList(), ReferenceStar.entries.map { it.name })
        for (star in ReferenceStar.entries) {
            assertEquals(expected.getValue(star.name), Triple(star.tier, star.minerals, star.upkeep), star.name)
        }
        assertEquals(ReferenceStar.G, ReferenceStar.representative(Tier.STANDARD))
        assertEquals(ReferenceStar.B, ReferenceStar.representative(Tier.AB))
        assertEquals(ReferenceStar.O, ReferenceStar.representative(Tier.O))
    }
}
