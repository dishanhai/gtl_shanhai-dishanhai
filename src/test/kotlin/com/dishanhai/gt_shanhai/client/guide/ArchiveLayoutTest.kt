package com.dishanhai.gt_shanhai.client.guide

import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveLayout
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveSelectionToolbar
import com.dishanhai.sh_better_ui.client.gui.display.GraphicDisplayLayout.Bounds
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveLayout.Cover
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveEngineeringSvg
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterGeometry
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.KnowledgeWidth
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class ArchiveLayoutTest {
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
        val viewport = 360 - 60 - 17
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
