package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumGeometry.SWEEP_RADIUS
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTelemetry.Job
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTelemetry.Snapshot
import net.minecraft.core.BlockPos
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MillenniumDiagnosticsTest {
    private fun batch(progress: Int = 5, eut: Long = 64) =
        Job(ResourceLocation("gt_shanhai", "test"), 0, progress, 10, eut, emptyList(), emptyList())

    private fun sample(
        phase: String = "idle", enabled: Boolean = true, mode: Int = 0, allowed: Boolean = true,
        batch: Job? = null, limit: Long = 64, reason: Component? = null, pos: BlockPos? = null,
        unloaded: Boolean = false, complete: Boolean = true,
    ): Snapshot {
        val formed = phase != "unformed"
        val budget = if (formed) 0L else -1L
        return Snapshot(17L, formed, enabled, phase, mode, allowed, batch, emptyList(), budget, budget,
            if (formed) limit else -1L, reason, pos, unloaded, emptyList(), true, complete)
    }

    @Test
    fun queueIsServerAdviceNotARejectionOrAnInventoryMeasurement() {
        for (stage in listOf("queue_empty", "queue_ready", "complete", "waiting", "stock")) {
            val plan = Component.translatable("gt_shanhai.production.reason.$stage")
            val lookup = Component.translatable("gtceu.recipe.fail.find")
            val combined = Component.empty().append(lookup).append(plan)
            val idle = sample(reason = combined)
            assertEquals(plan, idle.millenniumPlanNotice())
            assertNull(idle.millenniumReportedFailure())
            assertEquals("plan_state", idle.millenniumEvidenceKey())
            assertEquals("plan_state", idle.millenniumNextStep())
            assertEquals(plan, idle.millenniumCurrentEvidence())
            assertEquals(plan, sample(reason = plan.copy().append(lookup)).millenniumCurrentEvidence())
            assertNull(sample(batch = batch(), reason = combined).millenniumPlanNotice())
            assertNull(sample(enabled = false, reason = combined).millenniumPlanNotice())
            assertNull(sample(unloaded = true, reason = combined).millenniumPlanNotice())
            val missing = Component.translatable("gt_shanhai.production.reason.missing")
            val refused = sample(reason = combined.copy().append(missing))
            assertEquals("reason", refused.millenniumEvidenceKey())
            assertEquals("check_reason", refused.millenniumNextStep())
            assertEquals(missing, refused.millenniumCurrentEvidence())
        }
    }

    @Test
    fun stopSyncHintsAndMissingDetailAreNotMachineFailures() {
        val suggestion = Component.translatable("gt_shanhai.multiblock.millennium_stars.ports")
        assertNull(sample(reason = suggestion).millenniumAttention())
        assertNull(sample(allowed = false, complete = false).millenniumAttention())
        assertNull(sample("suspended", enabled = false, batch = batch(), limit = 0).millenniumAttention())
        assertNull(sample("pending", batch = batch(), limit = 0).millenniumAttention())
        assertEquals("waiting", sample("waiting").millenniumAttention())
        assertEquals("waiting", sample("waiting", reason = suggestion).millenniumAttention())
        assertEquals("unformed", sample("unformed", batch = batch()).millenniumAttention())
        assertEquals("unloaded", sample("unformed", unloaded = true).millenniumAttention())
        assertEquals("failed_at", sample("unformed", pos = BlockPos.ZERO).millenniumAttention())
    }

    @Test
    fun onlyExplicitGtlFailuresAreActionableNotLookupAdviceOrOldStatus() {
        val lookup = Component.translatable("gtceu.recipe.fail.find")
        assertNull(sample(reason = lookup).millenniumReportedFailure())
        assertNull(sample(reason = Component.literal("gtceu.recipe.fail.Input")).millenniumReportedFailure())
        for (key in listOf("gtceu.recipe.fail.Input", "gtceu.recipe.fail.Output",
            "gtceu.recipe.fail.voltage.tier", "gtceu.recipe.fail.no.enough.eu.out")) {
            val failure = Component.translatable(key)
            val wire = Component.empty().append(lookup.plainCopy()).append(" · ").append(failure.plainCopy())
            val restored = Component.Serializer.fromJson(Component.Serializer.toJson(wire))
            assertEquals(failure, sample(reason = restored).millenniumReportedFailure())
            assertEquals(failure, sample("waiting", reason = failure).millenniumReportedFailure())
            assertNull(sample("working", reason = restored).millenniumReportedFailure())
            assertNull(sample("suspended", enabled = false, reason = restored).millenniumReportedFailure())
            assertNull(sample("unformed", reason = restored).millenniumReportedFailure())
        }
    }

    @Test
    fun voltageComparesOnlyKnownValuesBeforeSettlement() {
        assertFalse(sample(batch = batch(), limit = -1).millenniumPowerShortfall())
        assertFalse(sample(batch = batch(), limit = 64).millenniumPowerShortfall())
        assertFalse(sample(batch = batch(eut = 0), limit = 0).millenniumPowerShortfall())
        assertTrue(sample(batch = batch(), limit = 0).millenniumPowerShortfall())
        assertTrue(sample("working", batch = batch(eut = Long.MAX_VALUE), limit = 63).millenniumPowerShortfall())
        assertEquals("power_low", sample("waiting", mode = 1, batch = batch(), limit = 63).millenniumAttention())
        assertEquals("waiting", sample("waiting", batch = batch(progress = 10), limit = 0).millenniumAttention())
        assertFalse(sample("unformed", batch = batch()).millenniumPowerShortfall())
    }

    @Test
    fun aReadFenceConfirmsTheSettingNotRecipeExecution() {
        val idle = sample("idle", mode = 1, batch = batch())
        assertEquals("pending", millenniumReadback("pending", 50, idle, 4, 5, true, null))
        assertEquals("matched", millenniumReadback("pending", 60, idle, 5, 5, true, null))
        assertEquals("matched", millenniumReadback("pending", 90, idle, 6, 5, null, 1))
        assertEquals("pending", millenniumReadback("pending", 90, idle, 6, 5, null, 0))
        assertEquals("matched", millenniumReadback("pending", 100, sample("pending", enabled = false),
            5, 5, false, null))
        assertEquals("unavailable", millenniumReadback("pending", 120, sample(allowed = false),
            5, 5, true, null))
    }

    @Test
    fun noReadbackDiffersFromAConflictingSettingAndNeverLeavesFalseSuccess() {
        val old = sample()
        assertEquals("pending", millenniumReadback("pending", 5000, old, 5, 5, false, null))
        assertEquals("timeout", millenniumReadback("pending", 5001, null, 5, 5, false, null))
        assertEquals("timeout", millenniumReadback("pending", 5001, old, 4, 5, false, null))
        assertEquals("timeout", millenniumReadback("pending", 5001, old, 5, 5, true, null))
        assertEquals("mismatch", millenniumReadback("pending", 5001, old, 5, 5, false, null))
        assertNull(millenniumReadback("matched", 700, null, 5, 5, true, null))
        assertEquals("changed", millenniumReadback("matched", 800, old, 5, 5, false, null))
        assertNull(millenniumReadback("mismatch", 5100, old, 5, 5, true, null))
        assertEquals("timeout", millenniumReadback("timeout", 5100, old, 5, 5, true, null))
        assertNull(millenniumReadback("matched", 9001, old, 5, 5, true, null))
    }

    @Test
    fun frontViewHasTwoTransmittersOnOneController() {
        assertEquals(listOf(
            "input_bus", "dynamo", "output_bus",
            "fuel_hatch", "stars", "product_hatch",
            "transmitter", "reagent_hatch", "transmitter"
        ), millenniumPorts)
    }

    @Test
    fun heightBoundsAreInclusiveForTheControllerAndOverrideFormation() {
        val low = -64 + SWEEP_RADIUS
        val high = 320 - 1 - SWEEP_RADIUS
        for (y in intArrayOf(low, high)) assertEquals("formed", millenniumDiagnosis(y, low, high, true, true))
        for (y in intArrayOf(low - 1, high + 1)) assertEquals("height", millenniumDiagnosis(y, low, high, true, true))
        assertEquals("formed", millenniumDiagnosis(0, 0, 0, true, true))
        assertEquals("shallow", millenniumDiagnosis(0, 0, -1, false, false))
    }

    @Test
    fun aStoppedPreferenceDoesNotConcealTheMissingStructure() {
        for (enabled in listOf(false, true)) {
            assertEquals("unformed", millenniumDiagnosis(90, 57, 198, false, enabled))
        }
        assertEquals("stopped", millenniumDiagnosis(90, 57, 198, true, false))
    }
}
