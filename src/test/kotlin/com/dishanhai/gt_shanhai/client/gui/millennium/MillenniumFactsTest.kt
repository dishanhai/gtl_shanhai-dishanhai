package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTelemetry.*
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.contents.TranslatableContents
import net.minecraft.resources.ResourceLocation
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

/** Exercise the actual components fed to the heading, dock and reading rows, without an in-world machine. */
class MillenniumFactsTest {
    private val id = ResourceLocation.fromNamespaceAndPath("gt_shanhai", "test_batch")
    private val paid = Job(id, 0, 5, 20, 32, emptyList(), emptyList())
    private val miss = Component.translatable("gtceu.recipe.fail.find")
    private fun sample(phase: String = "idle", enabled: Boolean = true, job: Job? = null, mode: Int = 0,
                       free: Long = 0, capacity: Long = 0, limit: Long = 32, gt: Component? = null,
                       formed: Boolean = true, unloaded: Boolean = false, ports: List<Port> = emptyList(),
                       complete: Boolean = true, choices: List<Job> = emptyList(), detailed: Boolean = false,
                       control: Boolean = false) =
        Snapshot(18, formed, enabled, if (formed) phase else "unformed", mode, control, job, choices,
            free, capacity, limit, gt, if (formed || unloaded) null else BlockPos.ZERO, unloaded, ports, detailed, complete)

    private val Component.key get() = (contents as TranslatableContents).key.substringAfterLast('.')
    private val Component.args get() = (contents as TranslatableContents).args
    private fun Component.part(index: Int) = args[index] as Component

    @Test
    fun lookupIsEvidenceNotAPowerOrMaterialFault() {
        val gt = Component.empty().append(Component.literal("GT")).append(miss)
        val idle = sample(gt = gt)
        assertEquals("idle", idle.millenniumHeadline().part(0).key)
        assertSame(miss, idle.millenniumHeadline().part(1))
        assertEquals("check_idle", idle.millenniumNextStep())
        assertEquals("check_idle", idle.millenniumIdleRow {}.action!!.first.key)
        assertNull(idle.millenniumIdleRow {}.fill)
        assertEquals("idle", sample(gt = Component.literal("gtceu.recipe.fail.find")).millenniumHeadline().key)
        assertEquals("idle", sample().millenniumHeadline().key)

        val rejection = Component.translatable("gtceu.recipe.fail.Output")
        val refused = sample(gt = gt.copy().append(rejection))
        assertSame(rejection, refused.millenniumHeadline().part(1))
        assertEquals("check_reason", refused.millenniumNextStep())
        assertEquals("check_reason", refused.millenniumIdleRow {}.action!!.first.key)
    }

    @Test
    fun primaryActionFollowsTheEvidenceRatherThanPermissionOrCachedLookups() {
        for (unloaded in listOf(false, true)) {
            val s = sample(formed = false, unloaded = unloaded, job = paid, enabled = false)
            assertEquals("unformed", s.millenniumHeadline().part(0).key)
            assertEquals(if (unloaded) "unloaded" else "failed_at", s.millenniumHeadline().part(1).key)
            assertEquals("check_frame", s.millenniumNextStep())
        }
        val off = sample("suspended", enabled = false, gt = miss)
        assertEquals("suspended", off.millenniumHeadline().key)
        assertEquals("review_control", off.millenniumNextStep())
        val pending = sample("pending", enabled = false, job = paid, gt = miss)
        assertEquals("pending", pending.millenniumHeadline().key)
        assertEquals("view_diagnostics", pending.millenniumNextStep())
        assertEquals("unavailable", sample("unexpected").millenniumHeadline().key)
        assertEquals("view_diagnostics", sample("working").millenniumNextStep())
    }

    @Test
    fun actualOperationAndPowerConstraintCoexistButAFullBatchIsNotAnotherPowerCheck() {
        val active = sample("working", job = paid, gt = miss)
        assertEquals("working", active.millenniumHeadline().key)
        assertEquals("view_batch", active.millenniumNextStep())
        for (phase in listOf("working", "waiting")) {
            val limited = sample(phase, job = paid, limit = paid.eut() - 1, gt = miss)
            assertEquals(phase, limited.millenniumHeadline().part(0).key)
            assertEquals("power_low", limited.millenniumHeadline().part(1).key)
            assertEquals("check_reason", limited.millenniumNextStep())
        }
        val done = Job(id, 0, 20, 20, 32, emptyList(), emptyList())
        val waiting = sample("waiting", job = done, limit = 0)
        assertEquals("awaiting_output", waiting.millenniumHeadline().key)
        assertEquals("check_reason", waiting.millenniumNextStep())
    }

    @Test
    fun outputWaitDoesNotInheritAnotherLookupOrHideAnActualRefusal() {
        val rejection = Component.translatable("gtceu.recipe.fail.Output")
        for (configured in 0..1) {
            val paidJob = Job(id, 1 - configured, 20, 20, 32, emptyList(), emptyList())
            for (lookup in listOf(miss, Component.empty().append(miss))) {
                val receipt = sample("waiting", job = paidJob, mode = configured, gt = lookup)
                assertEquals("awaiting_output", receipt.millenniumHeadline().key)
                assertNull(receipt.millenniumCurrentEvidence(includeNote = true))
                assertEquals(miss, receipt.millenniumLookup()) // original evidence remains available
                val real = sample("waiting", job = paidJob, mode = configured, gt = rejection.copy().append(lookup))
                assertEquals("Output", real.millenniumHeadline().part(1).key)
                for (detail in listOf(false, true)) {
                    val reason = real.millenniumCurrentEvidence(detail)!!
                    assertEquals("Output", reason.key)
                    assertTrue(reason.siblings.isEmpty())
                }
                assertTrue(real.reason()!!.siblings.isNotEmpty()) // GT report retains the original.
            }
        }
    }

    @Test
    fun aMissingJobUsesTheSameCaveatAsTheOverview() {
        assertEquals("unknown", sample("working").millenniumBatchMode().key)
        assertEquals("pending", sample("pending").millenniumBatchMode().key)
        assertEquals("no_batch", sample().millenniumBatchMode().key)
        assertEquals("millennium_generation", sample("working", job = paid, mode = 1).millenniumBatchMode().key)
    }

    @Test
    fun ratedPowerCannotTurnAnUnconfirmedBatchIntoNotApplicable() {
        assertEquals("unknown", sample("working").millenniumRatedOutput().key)
        assertEquals("pending", sample("pending").millenniumRatedOutput().key)
        assertEquals("na", sample().millenniumRatedOutput().key)
        assertEquals(quantity(paid.eut(), "eut"), sample("working", job = paid).millenniumRatedOutput())
    }

    @Test
    fun outputCountReflectsTheDetailsEvenForPureGeneration() {
        val flow = Flow("fluid", id, 10, 0)
        val duplicate = listOf(flow, flow)
        assertEquals(1, paid.millenniumTerms(true))
        val synthesis = Job(id, 1, 5, 20, 0, duplicate, duplicate)
        assertEquals(1, synthesis.millenniumTerms(false))
        assertEquals(1, synthesis.millenniumTerms(true))
        assertEquals(2, Job(id, 0, 5, 20, 32, duplicate, duplicate).millenniumTerms(true))
    }

    @Test
    fun compactAndFullContextsDoNotRewriteThePaidBatchWhenTheSettingChanges() {
        val live = sample("working", job = paid, mode = 1)
        for (compact in listOf(false, true)) {
            val subtitle = live.millenniumSubtitle(compact)
            val permissions = subtitle.part(0)
            assertEquals(if (compact) "state_formed" else "formed", permissions.part(0).key)
            assertEquals(if (compact) "state_enabled" else "enabled", permissions.part(1).key)
            val selection = subtitle.part(1).part(0)
            val batch = subtitle.part(1).part(1)
            assertEquals(if (compact) "mode_short" else "mode_context", selection.key)
            assertEquals(if (compact) "batch_short" else "batch_context", batch.key)
            assertEquals(if (compact) "context_synthesis" else "millennium_synthesis", selection.part(0).key)
            assertEquals(if (compact) "context_generation" else "millennium_generation", batch.part(0).key)
            assertEquals(selection.key, sample().millenniumSubtitle(compact).part(1).key)
            assertEquals("unknown", sample(mode = -1).millenniumSubtitle(compact).part(1).part(0).key)
        }
    }

    @Test
    fun zeroPoolUnknownSideAndNotApplicableAreDistinct() {
        val zero = sample()
        assertEquals("empty_pool", zero.millenniumBudgetHeading().key)
        assertEquals(listOf("0", "0"), zero.millenniumSupply().args.map { (it as Component).string })
        assertNull(zero.millenniumAllocated())
        assertNull(millenniumRatio(zero.available(), zero.capacity()))
        for (unknown in 0..1) {
            val s = if (unknown == 0) sample(free = -1) else sample(capacity = -1)
            assertEquals("unknown", s.millenniumSupply().part(unknown).key)
            assertEquals("0", s.millenniumSupply().part(1 - unknown).string)
            assertNotEquals("empty_pool", s.millenniumBudgetHeading().key)
            assertNull(s.millenniumAllocated())
        }
        assertEquals("na", sample(formed = false).millenniumSupply().key)
        assertNull(sample(free = 1, capacity = 2, formed = false).millenniumAllocated())
        assertNull(sample(free = 7, capacity = 6).millenniumAllocated())
        assertEquals(0L, sample(free = 12, capacity = 12).millenniumAllocated())
        assertEquals(37L, sample(free = 17, capacity = 54).millenniumAllocated())
        assertEquals(Long.MAX_VALUE, sample(capacity = Long.MAX_VALUE).millenniumAllocated())
    }

    @Test
    fun aMillibucketAboveDoublePrecisionKeepsAllItsDigitsAndItsUnit() {
        val n = 9_007_199_254_740_993L
        for (unit in listOf("cwu", "eut", "eu", "amps_unit", "volts", "fluid", "item", "ticks")) {
            assertEquals("unknown", quantity(-1, unit).key)
            assertEquals(unit, quantity(0, unit).key)
            assertEquals("0", quantity(0, unit).args.single())
            assertEquals("16,777,216", quantity(16_777_216, unit).args.single())
            assertEquals("9,007,199,254,740,993", quantity(n, unit).args.single())
            assertEquals("9,223,372,036,854,775,807", quantity(Long.MAX_VALUE, unit).args.single())
        }
        val supply = sample(free = n, capacity = Long.MAX_VALUE).millenniumSupply()
        assertEquals("9,007,199,254,740,993", supply.part(0).string)
        assertEquals("9,223,372,036,854,775,807", supply.part(1).string)
    }

    @Test
    fun twiceTheCurrentDoesNotDoubleTheReportedDynamoVoltage() {
        fun dyn(v: Long) = Port(BlockPos.ZERO, id, Direction.SOUTH, 10, listOf("energy_out"),
            true, emptyList(), 0, 0, v, 2)
        val dynamos = listOf(dyn(8_388_608L))
        val state = sample(limit = 16_777_216L, ports = dynamos)
        val volts = state.millenniumPeakVoltage(dynamos)
        assertEquals("volts", volts.key)
        assertEquals("8,388,608", volts.args.single())
        assertEquals(16_777_216L, state.maxVoltage())
        assertEquals("unknown", sample(complete = false).millenniumPeakVoltage(dynamos).key)
        assertEquals("unknown", state.millenniumPeakVoltage(dynamos + dyn(-1)).key)
        assertEquals("na", state.millenniumPeakVoltage(emptyList()).key)
        assertEquals("na", sample(formed = false).millenniumPeakVoltage(dynamos).key)
    }

    @Test
    fun aPartialPortSampleDoesNotProveThatNoPortsAreInstalled() {
        val empty = Component.literal("0")
        assertSame(empty, sample().millenniumInstalled(empty))
        val partial = sample(complete = false).millenniumInstalled(empty)
        assertEquals("seen", partial.key)
        assertSame(empty, partial.part(0))
        assertEquals("na", sample(formed = false).millenniumInstalled(empty).key)
    }

    @Test
    fun installedPortsRemainCountableWithoutAnyPermissionToObserveStock() {
        fun port(x: Int, vararg roles: String) = Port(BlockPos(x, 0, 0), id, Direction.SOUTH, 0, roles.toList(),
            false, emptyList(), -1, -1, -1, -1)
        val input = port(1, "fluid_in", "item_in")
        val data = MillenniumDiagnostics(sample(ports = listOf(input, input, port(2, "energy_out"), port(3, "transmitter"))))
        assertEquals(3, data.ports.size)
        assertEquals(1, data.inputs)
        assertEquals(1, data.outputs)
        assertEquals(-1L, data.stock(Flow("item", id, 4, 0)))
        assertNull(data.matches("item", false, id).single().second)
    }

    @Test
    fun theDirectRouteRequiresAnExactGtMissAndAnUnambiguousCurrentCatalogEvenForReaders() {
        for (mode in 0..1) for (control in listOf(false, true)) {
            fun entry(index: Int) = Job(ResourceLocation.fromNamespaceAndPath("gt_shanhai", "catalog_" + index),
                index, -1, 160, 8_388_608, listOf(Flow("fluid", id, 16_384L, 0L)), emptyList())
            val chosen = entry(mode)
            val other = entry(1 - mode)
            val entries = listOf(other, chosen)
            fun view(gt: Component? = miss, choices: List<Job> = entries, detail: Boolean = true,
                     complete: Boolean = true, job: Job? = null, phase: String = "idle", selected: Int = mode,
                     enabled: Boolean = true, formed: Boolean = true, unloaded: Boolean = false) =
                sample(phase = phase, job = job, gt = gt, mode = selected, choices = choices, control = control,
                    complete = complete, detailed = detail, enabled = enabled, formed = formed, unloaded = unloaded)

            val idle = view()
            assertEquals("mode_recipes", idle.millenniumNextStep())
            assertEquals("lookup", idle.millenniumEvidenceKey())
            assertEquals("check_recipes", idle.millenniumLookupGuide().key)
            assertEquals("check_idle", idle.millenniumIdleRow {}.action!!.first.key)
            assertSame(chosen, idle.millenniumCatalogDefault())
            assertEquals("mode_recipes_sync", view(detail = false).millenniumLookupGuide().key)
            assertEquals("no_mode_recipes", view(choices = listOf(other)).millenniumLookupGuide().key)
            assertEquals("catalog_unknown", view(choices = emptyList(), complete = false).millenniumLookupGuide().key)
            assertEquals("mode_unknown", view(selected = -1).millenniumLookupGuide().key)
            val ambiguous = view(choices = listOf(chosen, chosen))
            assertEquals("catalog_unknown", ambiguous.millenniumLookupGuide().key)
            assertNull(ambiguous.millenniumTarget(1, chosen.id()))
            for (s in listOf(view(null), view(Component.literal("gtceu.recipe.fail.find")), view(job = paid),
                view(phase = "waiting"), view(phase = "working"), view(phase = "pending"), view(enabled = false),
                view(formed = false), view(unloaded = true), view(choices = listOf(other)), view(choices = emptyList()),
                view(choices = entries + chosen), view(detail = false), view(selected = 2))) {
                assertNotEquals("mode_recipes", s.millenniumNextStep())
            }
            val refused = Component.translatable("gtceu.recipe.fail.Output")
            val both = view(miss.copy().append(refused))
            assertEquals("check_reason", both.millenniumNextStep())
            assertEquals("reason", both.millenniumEvidenceKey())
            assertEquals("Output", both.millenniumCurrentEvidence()!!.key)
            val unknown = view(Component.empty().append(miss).append(Component.translatable("gtceu.recipe.fail.new")))
            assertEquals("check_idle", unknown.millenniumNextStep())
            assertEquals("operation", unknown.millenniumEvidenceKey())
            assertNull(unknown.millenniumCurrentEvidence())
            assertNotNull(unknown.reason())
        }
    }

    @Test
    fun aMissingOrContradictoryMeasurementCannotLookLikeConsumptionOrProgress() {
        assertEquals("pool_unknown", sample(free = -1, capacity = 0).millenniumBudgetHeading().key)
        assertEquals("pool_conflict", sample(free = 1, capacity = 0).millenniumBudgetHeading().key)
        assertNull(millenniumRatio(4, 3))
        assertEquals("pending", sample("working").millenniumHeadline().key)
        assertEquals("operation", sample("pending", enabled = false).millenniumEvidenceKey())
        assertEquals("unavailable", sample("unknown").millenniumOperation())
        assertEquals("unavailable", sample("working", unloaded = true, job = paid).millenniumOperation())
        assertFalse(sample("working", unloaded = true, job = paid, limit = 1).millenniumPowerShortfall())
        val missing = Job(id, 0, -1, 160, 8_388_608L, emptyList(), emptyList())
        val invalid = sample("working", job = missing, limit = Long.MAX_VALUE)
        assertNotEquals("view_batch", invalid.millenniumNextStep())
        assertEquals("pending", invalid.millenniumOperation())
        assertEquals("operation", invalid.millenniumEvidenceKey())
        assertEquals("stale", invalid.millenniumPreviewState(stale = true, failed = false))
    }
}
