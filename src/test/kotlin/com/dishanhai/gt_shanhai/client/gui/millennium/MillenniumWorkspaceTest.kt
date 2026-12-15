package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.client.gui.millennium.MillenniumOpsPage.*
import com.dishanhai.gt_shanhai.client.gui.millennium.MillenniumWorkspace.Cursor
import com.dishanhai.gt_shanhai.client.gui.millennium.MillenniumWorkspace.Row
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumGeometry
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTelemetry.*
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.math.abs

/** Frozen telemetry fixtures only. No client singleton, world mutations or native menu clicks. */
class MillenniumWorkspaceTest {
    private val helium = ResourceLocation("gtceu", "helium_plasma")
    private val hydrogen = ResourceLocation("gtceu", "hydrogen")
    private val deuterium = ResourceLocation("gt_shanhai", "millennium_synthesis/deuterium")
    private val a = BlockPos(2688, 165, 2561)
    private val b = BlockPos(2688, 164, 2560)
    private val heliumSlot = Slot("fluid", false, 0, helium, 4096, 8192)
    private fun tank(pos: BlockPos, vararg slots: Slot, allowed: Boolean = true,
                     roles: List<String> = listOf("fluid_in")) =
        Port(pos, ResourceLocation("gt_shanhai", "millennium_fuel_hatch"), Direction.EAST, 0, roles,
            allowed, slots.toList(), -1, -1, -1, -1)

    private fun sample(ports: List<Port> = emptyList(), allowed: Boolean = true, detailed: Boolean = true,
                       mode: Int = 0, job: Job? = null, recipes: List<Job> = emptyList(),
                       reason: Component? = null, phase: String = "idle") =
        Snapshot(17L, true, true, phase, mode, allowed, job, recipes, 0L, 0L,
            16777216L, reason, null, false, ports, detailed, true)

    @Test
    fun aOneMillibucketStockGapDoesNotExplainTheMachinePhase() {
        for ((stock, expected) in listOf(15999L to 1L, 16000L to 0L, 16001L to 0L, -1L to null)) {
            val flow = Flow("fluid", hydrogen, 16000, stock)
            val active = Job(ResourceLocation("gt_shanhai", "different"), 0, 3, 100, 16, emptyList(), emptyList())
            val recipe = Job(deuterium, 1, -1, 100, 0, listOf(flow), emptyList())
            val observed = if (stock < 0) 15999L else stock
            val state = sample(listOf(tank(b, Slot("fluid", false, 0, hydrogen, observed, 20000))),
                job = active, recipes = listOf(recipe), phase = "working")
            val index = MillenniumDiagnostics(state)
            assertEquals(stock, index.stock(flow))
            assertEquals(expected, millenniumNextDeficit(flow.amount(), index.stock(flow)))
            assertNull(state.millenniumAttention())
            assertNull(state.millenniumReportedFailure())
            assertSame(active, state.millenniumTarget(0, deuterium))
            assertSame(recipe, state.millenniumTarget(1, deuterium))
        }
    }

    @Test
    fun aMatchingRoleIsNotEvidenceForAnotherFluidOrAnOutput() {
        val hydrogenSlot = Slot("fluid", false, 0, hydrogen, 15999, 20000)
        val h = tank(b, hydrogenSlot)
        val he = tank(a, heliumSlot)
        val index = MillenniumDiagnostics(sample(listOf(h, he)))
        assertEquals(listOf(he to 4096L, h to null), index.matches("fluid", false, helium))
        assertEquals(listOf(h to 15999L, he to null), index.matches("fluid", false, hydrogen))
        assertTrue(index.matches("item", false, hydrogen).isEmpty())
        assertTrue(index.matches("fluid", true, hydrogen).isEmpty())
        assertEquals(-1L, index.stock(Flow("fluid", hydrogen, 16000, 4096)))
    }

    @Test
    fun samePositionSlotAndInputAreNotCountedTwice() {
        val second = Slot("fluid", false, 1, helium, 4, 512)
        val out = Slot("fluid", true, 0, helium, 7, 512)
        val item = Slot("item", false, 0, helium, 5, 64)
        val both = tank(a, heliumSlot, heliumSlot, second, out, item,
            roles = listOf("fluid_in", "fluid_out", "item_in"))
        val index = MillenniumDiagnostics(sample(listOf(both, both)))
        assertEquals(1, index.inputs)
        assertEquals(1, index.outputs)
        assertEquals(4, index.slots(both).size)
        assertEquals(4100L, index.matches("fluid", false, helium).single().second)
        assertEquals(7L, index.matches("fluid", true, helium).single().second)
        assertEquals(5L, index.matches("item", false, helium).single().second)
        assertEquals(4100L, index.stock(Flow("fluid", helium, 8192, 4100)))
        assertEquals(-1L, index.stock(Flow("fluid", helium, 8192, 8200)))
    }

    @Test
    fun stockIsNeverUpgradedFromHiddenOrIncompleteSources() {
        val flow = Flow("fluid", helium, 4096, 4096)
        val port = tank(a, heliumSlot)
        val cases = listOf(sample(listOf(port), allowed = false),
            sample(listOf(tank(a, heliumSlot, allowed = false))))
        for (state in cases) {
            val index = MillenniumDiagnostics(state)
            assertTrue(index.slots(port).isEmpty())
            assertNull(index.matches("fluid", false, helium).single().second)
            assertEquals(-1L, index.stock(flow))
        }
        val aggregateOnly = MillenniumDiagnostics(sample(listOf(port), detailed = false))
        assertTrue(aggregateOnly.slots(port).isEmpty())
        assertEquals(4096L, aggregateOnly.stock(flow))
        assertEquals(-1L, aggregateOnly.stock(Flow("fluid", helium, 4096, -1)))
    }

    @Test
    fun repeatedTermsUseOneStockAndOverflowIsUnknown() {
        val terms = listOf(Flow("fluid", helium, 3000, 4096), Flow("item", helium, 2, 3),
            Flow("fluid", helium, 2000, 4096), Flow("fluid", hydrogen, 4, 3))
        val merged = terms.millenniumGrouped()
        assertEquals(listOf(Flow("fluid", helium, 5000, 4096), terms[1], terms[3]), merged)
        assertEquals(904L, millenniumNextDeficit(merged[0].amount(), merged[0].available()))
        assertEquals(-1L, listOf(terms[0], Flow("fluid", helium, 2000, -1))
            .millenniumGrouped().single().available())
        assertEquals(-1L, listOf(terms[0], Flow("fluid", helium, Long.MAX_VALUE, 4096))
            .millenniumGrouped().single().amount())
        val huge = Slot("fluid", false, 1, helium, Long.MAX_VALUE, Long.MAX_VALUE)
        val index = MillenniumDiagnostics(sample(listOf(tank(a, heliumSlot, huge))))
        assertNull(index.matches("fluid", false, helium).single().second)
        assertEquals(-1L, index.stock(terms[0]))
    }

    @Test
    fun changingTheSettingDoesNotRewritePreviewPaidBatchOrExpectedDelivery() {
        val paid = Job(ResourceLocation("gt_shanhai", "generation"), 0, 30, 100, 8192, emptyList(), emptyList())
        val product = Flow("fluid", ResourceLocation("gtceu", "deuterium"), 4000, -1)
        val preview = Job(deuterium, 1, -1, 100, 0, emptyList(), listOf(product))
        for (mode in listOf(0, 1)) {
            val state = sample(mode = mode, job = paid, recipes = listOf(preview))
            assertSame(paid, state.millenniumTarget(0, deuterium))
            assertSame(paid, state.millenniumTarget(1, null))
            assertSame(preview, state.millenniumTarget(1, deuterium))
            assertSame(preview, state.millenniumTarget(2, deuterium))
            assertEquals(-1L, state.millenniumTarget(2, deuterium)?.outputs()?.single()?.available())
            assertNull(state.millenniumTarget(1, ResourceLocation("gt_shanhai", "missing")))
            assertEquals(mode, state.mode())
        }
    }

    @Test
    fun returnKeepsFocusScrollAndMaterialWhenRowsMove() {
        fun row(i: Int, id: ResourceLocation) = Row("flow:$deuterium:1:$i", Component.literal(id.path),
            Component.empty(), cargo = "fluid" to id)
        val before = row(1, hydrogen)
        val c = Cursor(1).apply {
            recipe = deuterium
            first = 1
            remember(before.key, 1, before.cargo)
            expanded = true
            line = 3
        }
        c.restore(listOf(row(0, helium), before), true)
        assertEquals(before.key, c.selected)
        assertEquals(1, c.first)
        assertEquals(3, c.line)
        assertTrue(c.expanded)
        val moved = row(0, hydrogen)
        c.restore(listOf(moved, row(1, helium)), true)
        assertEquals(moved.key, c.selected)
        assertEquals(deuterium, c.recipe)
        assertFalse(c.lost)
        assertTrue(c.reveal)
        val replacement = row(0, helium)
        c.restore(listOf(replacement), true, complete = false)
        assertFalse(c.lost)
        assertEquals("fluid" to hydrogen, c.cargo)
        assertEquals(3, c.line)
        c.restore(listOf(replacement), true)
        assertTrue(c.lost)
        assertTrue(c.reveal)
        assertFalse(c.expanded)
        assertEquals(0, c.line)
        assertEquals(replacement.cargo, c.cargo)
        c.remember(replacement.key, 0, replacement.cargo)
        assertFalse(c.lost)
    }

    @Test
    fun zeroBudgetIsNotAProgressBarAndTransmittersAreSeparate() {
        assertNull(millenniumRatio(0L, 0L))
        assertNull(millenniumRatio(-1L, 256L))
        assertNull(millenniumRatio(0L, -1L))
        assertEquals(0.5f, millenniumRatio(128L, 256L))
        val index = MillenniumDiagnostics(sample(listOf(
            tank(a, roles = listOf("transmitter")), tank(b, roles = listOf("energy_out")))))
        assertEquals(2, index.ports.size)
        assertEquals(0, index.inputs)
        assertEquals(1, index.outputs)
    }

    @Test
    fun allNineFrontSocketsRotateTogetherAndShareTheSameCentre() {
        val centre = BlockPos(2688, 165, 2560)
        for ((face, left) in listOf(Direction.EAST to Direction.SOUTH, Direction.SOUTH to Direction.WEST,
            Direction.WEST to Direction.NORTH, Direction.NORTH to Direction.EAST)) {
            val cells = (0..8).map { millenniumSocket(centre, face, it) }
            assertEquals(9, cells.distinct().size)
            assertEquals(centre, cells[4])
            assertEquals(centre.relative(left), cells[3])
            assertEquals(centre.above().relative(left.opposite), cells[2])
            assertEquals(centre.below(), cells[7])
            if (face == Direction.EAST) {
                assertEquals(a, cells[3])
                assertEquals(b, cells[7])
            }
        }
    }

    @Test
    fun objectParametersAreLayerSpecificAndPeriodsAreUnsignedDurations() {
        val layers = MillenniumGeometry.LAYERS
        assertEquals(listOf(120f, 84f, 60f, 42f), layers.map { it.radius() })
        assertEquals(listOf(1200, 900, 720, 480), layers.map { abs(it.period()) })
        assertEquals(126, layers.first().panels().size)
        assertEquals(24f, MillenniumGeometry.CAGE_RADIUS)
        assertEquals(120, MillenniumGeometry.CAGE.size)
        assertEquals(12f, MillenniumGeometry.CORE_RADIUS)
    }

    @Test
    fun lookupIsAnExactSourceNotAFaultOrAnInferredLock() {
        val lookup = Component.translatable("gtceu.recipe.fail.find")
        val state = sample(reason = Component.empty().append(lookup))
        assertEquals(lookup, state.millenniumLookup())
        assertNull(state.millenniumReportedFailure())
        assertNull(state.millenniumAttention())
        assertNull(sample(reason = Component.literal("gtceu.recipe.fail.find")).millenniumLookup())
        assertNull(sample(reason = lookup, phase = "working").millenniumLookup())
    }

    @Test
    fun settingFeedbackDoesNotLeakIntoAnotherActionOrTab() {
        val power = requireNotNull(millenniumFeedbackRow(false, null))
        val mode = requireNotNull(millenniumFeedbackRow(null, 1))
        assertTrue(millenniumFeedbackVisible(CONTROL, 0, "enable", power))
        assertTrue(millenniumFeedbackVisible(OVERVIEW, 0, null, power))
        assertFalse(millenniumFeedbackVisible(CONTROL, 0, "mode", power))
        assertFalse(millenniumFeedbackVisible(CONTROL, 1, "enable", power))
        assertFalse(millenniumFeedbackVisible(JOB, 0, "mode", power))
        assertTrue(millenniumFeedbackVisible(JOB, 0, "mode", mode))
        assertFalse(millenniumFeedbackVisible(JOB, 3, "mode", mode))
        assertFalse(millenniumFeedbackVisible(IO, 0, "enable", power))
        assertNull(millenniumFeedbackRow(true, 0))
        assertNull(millenniumFeedbackRow(null, null))
    }

    @Test
    fun lossOfAuthorityOrAmbiguousRequestNeverProducesASuccess() {
        val fresh = sample()
        assertNull(millenniumReadback("pending", 1, fresh, 0, 0, true, null))
        assertNull(millenniumReadback("pending", 1, fresh, 7, 6, true, 0))
        assertNull(millenniumReadback("pending", 1, fresh, 7, 6, null, null))
        assertEquals("unavailable", millenniumReadback("matched", 2,
            sample(allowed = false), 7, 6, true, null))
        assertEquals("pending", millenniumReadback("pending", 2, fresh, 5, 6, null, 0))
        assertEquals("matched", millenniumReadback("pending", 3, fresh, 6, 6, null, 0))
        assertEquals("changed", millenniumReadback("matched", 4, sample(mode = 1), 7, 6, null, 0))
    }

    @Test
    fun missingReadingsKeepOnlyTheRequestedInertSlotUntilFeedbackExpires() {
        val cursor = Cursor()
        for (age in listOf(3001L, 5000L, 5001L, 9000L, 9001L)) {
            val status = millenniumReadback("pending", age, null, 4, 5, false, null)
            assertEquals(when {
                age > 9000L -> null
                age > 5000L -> "timeout"
                else -> "pending"
            }, status)
            for (page in listOf(CONTROL, OVERVIEW)) {
                val slot = cursor.waitingSlot(page, status, false, null)
                if (status == null) assertNull(slot) else {
                    assertEquals(page.key + ":0:0:null:enable:false", requireNotNull(slot).id)
                    assertNull(slot.run)
                    assertTrue(slot.reason != null)
                }
            }
        }
        assertEquals("timeout", millenniumReadback("timeout", 5100, sample(), 5, 5, true, null))
        for (state in listOf("matched", "unavailable", "mismatch", "changed", null))
            assertNull(cursor.waitingSlot(CONTROL, state, true, null))
    }

    @Test
    fun modeSlotIsScopedToTheRequestedSettingAndTab() {
        val cursor = Cursor()
        assertNull(cursor.waitingSlot(JOB, "pending", null, 1))
        cursor.remember("mode", 1, null)
        for (target in 0..1) for (page in listOf(CONTROL, JOB)) {
            val slot = requireNotNull(cursor.waitingSlot(page, "timeout", null, target))
            assertEquals(page.key + ":0:0:null:mode:" + target, slot.id)
            assertNull(slot.run)
            assertTrue(slot.reason != null)
        }
        assertNull(cursor.waitingSlot(CONTROL, "pending", true, 1))
        assertNull(cursor.waitingSlot(CONTROL, "pending", false, null))
        assertNull(cursor.waitingSlot(CONTROL, "pending", null, 2))
        assertNull(cursor.waitingSlot(OVERVIEW, "pending", null, 1))
        assertNull(cursor.waitingSlot(IO, "pending", null, 1))
        cursor.filter = 1
        assertNull(cursor.waitingSlot(JOB, "pending", null, 1))
    }

    @Test
    fun unchangedLastRowStaysReachableAcrossShallowDataAndResize() {
        val c = Cursor(3)
        c.remember("last", 10, null)
        c.first = 6
        c.fitWindow(10, 1, 5, 6)
        c.fitWindow(-1, 1, 1, 0)
        assertEquals(0, c.first)
        c.fitWindow(-1, 1, 2, 0)
        c.fitWindow(10, 1, 5, 6)
        assertEquals(6, c.first)
        c.fitWindow(10, 1, 4, 7)
        assertEquals(7, c.first)
        c.first = 3 // A deliberate wheel scroll is not a request to reveal the selection.
        c.fitWindow(10, 1, 4, 7)
        assertEquals(3, c.first)
        c.fitWindow(-1, 1, 1, 0)
        c.fitWindow(10, 1, 4, 7)
        assertEquals(3, c.first)
    }

    @Test
    fun selectionOrFilterChangeDiscardsTheSuspendedAnchor() {
        val c = Cursor()
        c.remember("old", 20, null)
        c.first = 12
        c.fitWindow(20, 3, 9, 4)
        c.fitWindow(-1, 1, 1, 0)
        c.remember("new", 0, null)
        c.fitWindow(0, 1, 4, 20)
        assertEquals(0, c.first)
        c.first = 8
        c.fitWindow(-1, 1, 1, 0)
        c.reset("new")
        c.fitWindow(14, 3, 6, 10)
        assertEquals(9, c.first)
        assertFalse(c.reveal)
    }
}
