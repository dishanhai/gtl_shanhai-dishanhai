package com.dishanhai.gt_shanhai.client.guide

import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveLayout
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveSelectionToolbar
import com.dishanhai.sh_better_ui.client.gui.display.GraphicDisplayLayout.Bounds
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveLayout.Cover
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveLayout.Navigation
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveEngineeringSvg
import com.dishanhai.gt_shanhai.common.machine.starlifter.AppliedFilterState
import com.dishanhai.gt_shanhai.common.machine.starlifter.DraftFilterState
import com.dishanhai.gt_shanhai.common.machine.starlifter.PreviewFilterState
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterGeometry
import com.dishanhai.sh_better_ui.kernel.api.search.FacetedSearch
import com.dishanhai.sh_better_ui.kernel.api.search.FacetedSearch.Facet
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.KnowledgeWidth
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class ArchiveLayoutTest {
    @Test fun `navigation responds to actual translated widths and gives short windows a single row`() {
        val wide = ArchiveLayout.shell(1120, 630, 1f, false, 750)
        assertEquals(Navigation.RAIL, wide.navigation)
        assertTrue(wide.routeTop >= wide.bodyTop)
        assertTrue(wide.routeTop + 7 * (wide.control + 3) + 105 < 630 - wide.footer)
        val medium = ArchiveLayout.shell(720, 450, 1f, false, 700)
        assertEquals(Navigation.TABS, medium.navigation)
        assertTrue(medium.toolTop + medium.control <= medium.header)
        assertEquals(Navigation.MENU, ArchiveLayout.shell(720, 450, 1f, false, 701).navigation)
        assertEquals(Navigation.MENU, ArchiveLayout.shell(1120, 630, 1f, true, 560).navigation)
        for (scale in listOf(1f, 1.25f, 1.5f)) {
            val compact = ArchiveLayout.shell(320, 180, scale, false, 280)
            assertEquals(Navigation.MENU, compact.navigation)
            assertEquals(0, compact.footer)
            assertTrue(180 - compact.bodyTop >= 138)
            assertTrue(compact.toolTop >= 0 && compact.toolTop + compact.control <= compact.header)
            // Logo, current section and the six actions available in a single-pane comparison.
            assertTrue(320 - 2 * compact.margin - compact.title - 6 * compact.tool >= 70)
        }
    }

    @Test fun `the search layer uses the whole viewport and paging respects pinned actions`() {
        for ((w, h) in listOf(320 to 180, 480 to 270, 720 to 450, 1120 to 630)) {
            for (scale in listOf(1f, 1.25f, 1.5f)) {
                val panel = ArchiveLayout.searchPanel(w, h, scale)
                assertTrue(panel.x >= 6 && panel.x + panel.width <= w - 6)
                assertTrue(panel.y >= 6 && panel.y + panel.height <= h - 6)
                assertTrue(panel.height >= 168)
                assertTrue(panel.width >= 308)
                val rowHeight = (20 * scale).toInt()
                val viewport = h - ArchiveLayout.shell(w, h, scale, false, 500).bodyTop
                assertTrue(ArchiveLayout.pageStep(viewport, rowHeight) in 1 until viewport - rowHeight)
            }
        }
        assertEquals(1, ArchiveLayout.pageStep(30, 30))
    }

    @Test fun `filter columns and stacked panels preserve an independent preview and footer`() {
        for ((width, height) in listOf(320 to 180, 425 to 275, 640 to 360, 853 to 480, 1920 to 1080)) {
            val workbench = ArchiveLayout.filterWorkbench(width, height)
            assertTrue(workbench.conditionHeight > 0 && workbench.resultHeight > 0)
            assertTrue(workbench.resultTop + workbench.resultHeight < workbench.footer)
            assertTrue(workbench.footer + 20 <= height)
            assertTrue(workbench.resultX + workbench.resultWidth <= width)
            if (workbench.tabbed) {
                assertEquals(workbench.left, workbench.resultX)
                assertEquals(workbench.top, workbench.resultTop)
                assertTrue(workbench.resultHeight >= 86)
            } else if (workbench.top == workbench.resultTop)
                assertTrue(workbench.left + workbench.conditionWidth < workbench.resultX)
            else assertTrue(workbench.top + workbench.conditionHeight < workbench.resultTop)
        }
    }

    @Test fun `preview applies OR within a dimension and AND across dimensions without mutating the snapshot`() {
        val heavy = Facet("department", "heavy")
        val archives = Facet("department", "archives")
        val public = Facet("access", "public")
        val search = FacetedSearch(listOf(
            FacetedSearch.Entry("public engineering", setOf(heavy, public)),
            FacetedSearch.Entry("public report", setOf(archives, public)),
            FacetedSearch.Entry("restricted report", setOf(archives))
        ))
        val applied = AppliedFilterState(setOf(heavy))
        val draft = DraftFilterState(applied.conditions)
        val preview = PreviewFilterState(search, draft)
        preview.update(draft.toggle(archives).toggle(public))
        assertEquals(listOf("public engineering", "public report"), preview.matches)
        assertEquals(setOf(heavy), applied.conditions)
        preview.update(DraftFilterState(applied.conditions))
        assertEquals(listOf("public engineering"), preview.matches)
        assertEquals(2, preview.counts[archives])
    }

    @Test fun `era connectors stay on the row lanes and point to the next era at every wrap`() {
        for (width in listOf(144, 280, 390, 650)) {
            val nodes = ArchiveLayout.eraNodes(width, 6)
            assertEquals(6, nodes.size)
            assertTrue(nodes.all { it.x >= 0 && it.x + it.width <= width })
            for ((from, to) in nodes.zipWithNext()) {
                val edge = ArchiveLayout.eraEdge(from, to)
                val horizontal = edge.y == edge.endY
                assertTrue(horizontal || edge.x == edge.endX)
                if (!horizontal) {
                    assertEquals(from.centerX, to.centerX)
                    assertTrue(edge.y > from.y + from.height && edge.endY < to.y)
                    assertTrue(edge.endY > edge.y)
                } else if (from.x < to.x) {
                    assertTrue(edge.x > from.x + from.width && edge.endX < to.x && edge.x < edge.endX)
                } else assertTrue(edge.x < from.x && edge.endX > to.x + to.width && edge.x > edge.endX)
                val xs = minOf(edge.x, edge.endX)..maxOf(edge.x, edge.endX)
                val ys = minOf(edge.y, edge.endY)..maxOf(edge.y, edge.endY)
                assertTrue(nodes.none { xs.first < it.x + it.width && xs.last >= it.x &&
                    ys.first < it.y + it.height && ys.last >= it.y })
            }
        }
    }
    @Test fun `toolbar flips away from selected text and stays in the viewport`() {
        val nearTop = Bounds(48, 6, 62, 18)
        val below = requireNotNull(ArchiveSelectionToolbar.place(nearTop, 160, 136, 5))
        assertTrue(below.y() >= nearTop.y() + nearTop.height())
        val nearBottom = Bounds(140, 112, 18, 18)
        val above = requireNotNull(ArchiveSelectionToolbar.place(nearBottom, 160, 136, 5))
        assertTrue(above.y() + above.height() <= nearBottom.y())
        assertTrue(above.x() + above.width() <= 160)
        assertNull(ArchiveSelectionToolbar.place(Bounds(0, 0, 160, 136), 160, 136, 5))
    }
    @Test
    fun `one projection contains the four real rings and all four tooling tiers`() {
        val source = ArchiveEngineeringSvg.source()
        assertTrue(source.svg.toByteArray().size < 1_048_576)
        assertEquals(StarLifterGeometry.RINGS.indices.toSet(), source.parts.values.map { it.ring() }.toSet())
        for (index in StarLifterGeometry.RINGS.indices) {
            for (tier in 1..4) assertTrue(source.svg.contains("""uge:bind-opacity="ring.$index.$tier""""))
        }
        for (node in 0 until StarLifterGeometry.COLLECTOR_COUNT) {
            assertTrue(source.svg.contains("""uge:bind-opacity="fault.$node""""))
        }
    }
    @Test
    fun `the 720p reader gets a standard cover and a usable central column`() {
        val panes = ArchiveLayout.panes(612, 129, 112, 1f, ArchiveLayout.MIN_READER)
        assertEquals(ArchiveLayout.Panes(129, 0), panes)
        val shell = ArchiveLayout.shell(640, 360, 1f, false, 600)
        val viewport = 360 - shell.bodyTop - shell.footer
        val cover = ArchiveLayout.cover(viewport, 451, illustrated = true, expanded = false)
        assertEquals(Cover.STANDARD, cover)
        assertTrue(ArchiveLayout.coverBudget(viewport, cover) <= viewport * .30)
        assertEquals(Cover.COMPACT, ArchiveLayout.cover(174, 360, illustrated = true, expanded = false))
        assertEquals(Cover.EXPANDED, ArchiveLayout.cover(390, 560, illustrated = true, expanded = true))
    }

    @Test
    fun `cover collapse uses absolute scroll and can be replayed in either direction`() {
        val samples = (0..80).map { ArchiveLayout.collapse(it.toDouble(), 80) }
        assertEquals(0f, samples.first())
        assertEquals(.5f, samples[40])
        assertEquals(1f, samples.last())
        assertTrue(samples.zipWithNext().all { (left, right) -> left <= right })
        assertEquals(samples.reversed(), (80 downTo 0).map { ArchiveLayout.collapse(it.toDouble(), 80) })
    }
    @Test
    fun `panes yield width before shrinking the reader`() {
        assertEquals(ArchiveLayout.Panes(0, 0), ArchiveLayout.panes(365, 156, 130, 1f))
        assertEquals(ArchiveLayout.Panes(156, 0), ArchiveLayout.panes(530, 156, 130, 1f))
        assertEquals(ArchiveLayout.Panes(156, 130), ArchiveLayout.panes(850, 156, 130, 1f))
        assertEquals(ArchiveLayout.Panes(0, 0), ArchiveLayout.panes(530, 160, 160, 1.5f))
    }

    @Test
    fun `auto content uses a policy per block while manual width overrides it`() {
        fun width(policy: KnowledgeWidth, block: KnowledgeWidth, scale: Float = 1f) =
            ArchiveLayout.contentWidth(1100, policy, block, 640, scale)
        assertEquals(640, width(KnowledgeWidth.AUTO, KnowledgeWidth.READING))
        assertEquals(1056, width(KnowledgeWidth.AUTO, KnowledgeWidth.WIDE))
        assertEquals(1100, width(KnowledgeWidth.AUTO, KnowledgeWidth.FULL_WIDTH))
        assertEquals(960, width(KnowledgeWidth.READING, KnowledgeWidth.FULL_WIDTH, 1.5f))
        assertEquals(1100, width(KnowledgeWidth.FULL_WIDTH, KnowledgeWidth.READING))
    }
}
