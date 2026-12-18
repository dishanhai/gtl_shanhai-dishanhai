package com.dishanhai.gt_shanhai.client.loading

import com.dishanhai.gt_shanhai.client.loading.SponsorCredits.Credit
import com.dishanhai.gt_shanhai.client.loading.SponsorWallModel.Grid
import com.dishanhai.gt_shanhai.client.loading.SponsorWallModel.Page
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class SponsorWallModelTest {
    private fun sample(name: String, vararg dates: String) = Credit(name, "", "", emptyList(), "", dates.toList())

    @Test fun printSheetHasFourDistinctPassesAndClearMargins() {
        val image = SponsorWallArt.printSheet()
        val stride = image.width / 4
        val icon = (image.height - stride) / 4
        for (tile in 0..4) {
            val side = if (tile == 4) stride else icon
            val impressions = (0..3).map { frame ->
                val part = image.getRGB(frame * stride, tile * icon, side, side, null, 0, side)
                assertTrue(part.count { it ushr 24 > 128 } > side * side / 10)
                assertEquals(0, part.first() ushr 24)
                assertEquals(0, part.last() ushr 24)
                part.contentHashCode()
            }
            assertTrue(impressions.distinct().size > 1)
        }
    }

    @Test fun searchPreservesCollidingNamesAsSeparateEntries() {
        val first = sample("黎明 Dawn", "2026-10-16")
        val second = sample("黎明 Dawn", "")
        val input = listOf(first, sample("Other", ""), second)
        val hits = SponsorWallModel.rows(input, "  dAwN ", false)
        assertEquals(listOf(first, second), hits.map { it.credit })
        assertEquals(hits, SponsorWallModel.rows(input, "黎", false))
        assertTrue(SponsorWallModel.rows(input, "other name", true).isEmpty())
    }

    @Test fun sameDayAndUndatedOrdersRemainSeparateWithNoInventedDates() {
        val input = listOf(sample("A", "2026-10-10", "2026-10-10", ""), sample("B", "2026-11-01"))
        val records = SponsorWallModel.rows(input, "", true)
        assertEquals(listOf("2026-11-01", "2026-10-10", "2026-10-10", ""), records.map { it.date })
        assertEquals(listOf("B", "A", "A", "A"), records.map { it.credit.name() })
        assertEquals(listOf("first", "first", "again", "again"), records.map { it.thanksKey })
    }

    @Test fun firstThanksUsesRecordPositionBeforeDisplaySorting() {
        val input = listOf(sample("A", "", "2026-10-10"))
        val records = SponsorWallModel.rows(input, "", true)
        assertEquals(listOf("again", "first"), records.map { it.thanksKey })
        assertEquals("thanks", SponsorWallModel.rows(input, "", false).single().thanksKey)
    }

    @Test fun shrinkingOrEmptyPagesClampAfterRefresh() {
        assertEquals(0, Page(0, 3, 10).index)
        assertEquals(0, Page(0, 3, 10).end)
        assertEquals(1, Page(6, 3, 10).last)
        assertEquals(6, Page(7, 3, 10).start)
        assertEquals(7, Page(7, 3, 10).end)
        assertEquals(0, Page(7, 3, -1).index)
    }

    @Test fun namesPreserveDisjointHitTargetsAcrossScales() {
        for (w in listOf(180, 260, 320, 520, 740)) for (h in listOf(54, 136, 220, 410)) {
            for (stars in listOf(false, true)) {
                val grid = Grid(w, h, stars)
                val cells = List(grid.capacity) { grid.cell(it) }
                cells.forEachIndexed { i, a ->
                    assertTrue(a.x >= 0 && a.y >= 0 && a.x + a.width <= w && a.y + a.height <= h)
                    assertTrue(a.width >= 90 && a.height >= 18)
                    for (b in cells.take(i)) assertTrue(a.x + a.width <= b.x || b.x + b.width <= a.x ||
                        a.y + a.height <= b.y || b.y + b.height <= a.y)
                }
            }
        }
    }
}
