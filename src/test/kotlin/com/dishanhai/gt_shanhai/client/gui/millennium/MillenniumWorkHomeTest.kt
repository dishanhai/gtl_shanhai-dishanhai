package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTelemetry.Flow
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTelemetry.Job
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTelemetry.Snapshot
import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.resources.ResourceLocation
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class MillenniumWorkHomeTest {
    @Test
    fun overviewCardsAlignTheirFootersAndFinishLevelWithTheReadoutsAtScaleFour() {
        val layout = MillenniumLayout(640, 360)
        val home = MillenniumWorkHome(layout.overviewInfo, BooleanArray(3))
        val buttons = home.groups.indices.map { home.button(home.body(it)) }
        assertEquals(layout.overviewKpis.bottom, home.groups.last().bottom)
        assertTrue(buttons.all { it.x == buttons.first().x && it.right == buttons.first().right &&
            it.height == buttons.first().height && it.height >= 18 })
        assertTrue(home.hasDetail(1, 14) && home.hasDetail(2))
        assertTrue(home.groups.zip(buttons).all { (card, button) -> card.bottom - button.bottom == home.padding })
    }

    @Test
    fun compactHeadersHaveRoomForStatusWithoutDuplicatingItOnTheButton() {
        val layout = MillenniumLayout(427, 240)
        val home = MillenniumWorkHome(layout.overviewInfo, BooleanArray(3))
        assertFalse(home.hasDetail(1))
        assertFalse(home.hasDetail(2))
        assertTrue(home.icon >= 10)
        val star = home.body(0)
        assertTrue(home.button(star).y - star.y >= 16)
        for (i in home.groups.indices) assertTrue(home.button(home.body(i)).height >= 14)
    }

    @Test
    fun everyFoldKeepsAllThreeHeadersAndTheKpisInsideTheirOwnBands() {
        for ((w, h) in listOf(320 to 240, 427 to 240, 480 to 270, 640 to 360, 960 to 540, 1440 to 900, 1920 to 1080)) {
            val layout = MillenniumLayout(w, h)
            val area = layout.overviewInfo
            val kpis = MillenniumWorkHome.kpis(layout.overviewKpis)
            assertEquals(3, kpis.size)
            assertEquals(layout.overviewKpis.width, kpis.sumOf { it.width })
            assertTrue(kpis.all { layout.overviewKpis.contains(it) && !area.overlaps(it) })
            assertTrue(kpis.zipWithNext().all { (a, b) -> a.right == b.x })
            for (mask in 0..7) {
                val folds = BooleanArray(3) { mask and (1 shl it) != 0 }
                val home = MillenniumWorkHome(area, folds)
                assertEquals(3, home.groups.size)
                assertTrue(home.groups.all { area.contains(it) && it.height > 0 && !layout.overviewModel.overlaps(it) })
                assertTrue(home.groups.zipWithNext().all { (a, b) -> a.bottom + home.gap == b.y })
                for ((i, group) in home.groups.withIndex()) {
                    assertEquals(folds[i], group.height == home.head)
                    val body = home.body(i)
                    val action = home.button(body)
                    assertTrue(group.contains(body) && body.contains(action))
                    assertEquals(folds[i], action.height == 0)
                    assertFalse(action.overlaps(group.copy(height = home.head)))
                    assertEquals(action.y - body.y >= 10, home.hasDetail(i))
                }
            }
        }
    }

    @Test
    fun upperBoundsDoNotStarveTheLastSectionAndFoldingRedistributesRoom() {
        val area = WorkbenchArea(10, 20, 200, 217)
        val normal = MillenniumWorkHome(area, BooleanArray(3))
        val folded = MillenniumWorkHome(area, booleanArrayOf(true, false, false))
        assertTrue(folded.groups[2].height > normal.groups[2].height)
        val tall = MillenniumWorkHome(area.copy(height = 1100), BooleanArray(3))
        assertTrue(tall.groups.all { it.height >= 100 })
    }

    @Test
    fun onlyCompletePlaneOfUniqueHatchesCanBeDisplayedAsAnInstalledFace() {
        val center = BlockPos(-48, 64, 203)
        for (direction in listOf(Direction.EAST, Direction.WEST, Direction.NORTH, Direction.SOUTH)) {
            val order = listOf(7, 5, 0, 2, 3, 8, 1, 6)
            val ports = order.map { millenniumSocket(center, direction, it) }
            val wanted = (0..8).map(order::indexOf)
            assertEquals(wanted, millenniumLiveFront(center, direction, ports))
            assertNull(millenniumLiveFront(center, direction, ports.drop(1)))
            assertNull(millenniumLiveFront(center, direction, ports + center.above(2)))
            assertNull(millenniumLiveFront(center, direction, ports.dropLast(1) + ports.first()))
            assertNull(millenniumLiveFront(center, direction, ports.dropLast(1) + center))
            assertNull(millenniumLiveFront(center, direction, ports.dropLast(1) + center.relative(direction)))
            assertNull(millenniumLiveFront(center, Direction.UP, ports))
        }
    }

    private fun recipe(path: String, mode: Int) = Job(ResourceLocation("gt_shanhai", path), mode, -1, 80, 0L,
        emptyList(), emptyList())
    private val helium = recipe("millennium_generation/helium", 0)
    private val oxygen = recipe("millennium_generation/oxygen", 0)
    private val deuterium = recipe("millennium_synthesis/deuterium", 1)
    private val tritium = recipe("millennium_synthesis/tritium", 1)
    private val standard = listOf(helium, oxygen, deuterium, tritium)
    private fun sample(jobs: List<Job> = standard, detailed: Boolean = true, unloaded: Boolean = false) =
        Snapshot(15L, true, true, "idle", 0, false, null, jobs, 0, 0, 0, null, null, unloaded,
            emptyList(), detailed, true)

    @Test
    fun nodeHintsHighlightTheRelevantRecipeWithoutSwitchingTheMachine() {
        val current = sample()
        for (id in listOf("g1", "g2", "g4", "c2")) assertEquals(helium.id(), current.millenniumStudyRecipe(id))
        assertEquals(oxygen.id(), current.millenniumStudyRecipe("g3"))
        for (id in listOf("s1", "s2", "s4", "c3")) assertEquals(deuterium.id(), current.millenniumStudyRecipe(id))
        assertEquals(tritium.id(), current.millenniumStudyRecipe("s3"))
        assertTrue(current.millenniumPreviewOnly(current.millenniumStudyRecipe("s3"), tritium))
        assertSame(helium, current.millenniumCatalogDefault())
        assertEquals(0, current.mode())
    }

    @Test
    fun fuelIsFromThePaidStandardBatchAndNeverAQuoteOrAnUnrelatedInput() {
        val debit = Flow("fluid", ResourceLocation("gtceu", "helium_plasma"), 14848, 118784)
        val other = Flow("fluid", ResourceLocation("custom", "helium_plasma"), 2, 10)
        fun job(source: Job, inputs: List<Flow>, progress: Int = 96) = Job(source.id(), source.mode(), progress,
            160, 8388608L, inputs, emptyList())
        assertSame(debit, job(helium, listOf(debit)).millenniumPaidFuel())
        assertNull(job(oxygen, listOf(debit)).millenniumPaidFuel())
        assertNull(job(helium, listOf(other)).millenniumPaidFuel())
        assertNull(job(helium, listOf(debit, debit)).millenniumPaidFuel())
        assertNull(job(helium, listOf(debit), -1).millenniumPaidFuel())
        assertNull(job(recipe("custom/other", 0), listOf(debit)).millenniumPaidFuel())
    }

    @Test
    fun unknownMissingOrAmbiguousHintsDoNotBindAnUnrelatedRecipe() {
        for (node in listOf("c1", "c4", "x", "", "g5", "s9")) assertNull(sample().millenniumStudyRecipe(node))
        assertNull(sample(detailed = false).millenniumStudyRecipe("s1"))
        assertNull(sample(unloaded = true).millenniumStudyRecipe("s1"))
        assertNull(sample(standard + oxygen).millenniumStudyRecipe("g3"))
        assertNull(sample(listOf(recipe("millennium_synthesis/deuterium", 0))).millenniumStudyRecipe("s2"))
        assertNull(sample(listOf(helium)).millenniumStudyRecipe("g3"))
    }
}
