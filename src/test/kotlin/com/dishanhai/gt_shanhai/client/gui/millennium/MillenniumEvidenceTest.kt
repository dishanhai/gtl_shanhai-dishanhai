package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.client.gui.millennium.MillenniumOpsPage.*
import com.dishanhai.gt_shanhai.client.gui.millennium.MillenniumWorkspace.Cursor
import com.dishanhai.gt_shanhai.client.gui.millennium.MillenniumWorkspace.Row
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTelemetry.Flow
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTelemetry.Job
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTelemetry.Port
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTelemetry.Slot
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTelemetry.Snapshot
import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea
import com.mojang.blaze3d.platform.InputConstants
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class MillenniumEvidenceTest {
    private fun batch(mode: Int, progress: Int) =
        Job(ResourceLocation.fromNamespaceAndPath("gt_shanhai", "test_" + mode), mode, progress, 10, 64,
            emptyList(), emptyList())

    private fun state(
        tick: Long = 10, formed: Boolean = true, enabled: Boolean = true, phase: String = "idle",
        mode: Int = 0, allowed: Boolean = true, job: Job? = null, voltage: Long = 64,
        reason: Component? = null, gap: BlockPos? = null, unloaded: Boolean = false, ports: List<Port> = emptyList(),
    ) = Snapshot(tick, formed, enabled, phase, mode, allowed, job, emptyList(), 0, 0, voltage,
        reason, gap, unloaded, ports, true, true)

    @Test
    fun targetTheFirstApplicableFactNotTheFirstNonEmptyLine() {
        val lookup = Component.translatable("gtceu.recipe.fail.find")
        val rejection = Component.empty().append(lookup).append(Component.translatable("gtceu.recipe.fail.Input"))
        val failed = BlockPos(4, 90, 1)
        assertEquals("chunks", state(formed = false, gap = failed, unloaded = true).millenniumEvidenceKey())
        assertEquals("gap", state(formed = false, enabled = false, gap = failed).millenniumEvidenceKey())
        assertEquals("frame", state(formed = false, enabled = false, reason = rejection).millenniumEvidenceKey())
        assertEquals("enable", state(enabled = false, reason = rejection).millenniumEvidenceKey())
        assertEquals("reason", state(reason = rejection).millenniumEvidenceKey())
        assertEquals("lookup", state(reason = lookup).millenniumEvidenceKey())
        assertEquals("lookup", state(reason = Component.empty().append(lookup)).millenniumEvidenceKey())
        for (hint in listOf(null, Component.literal("gtceu.recipe.fail.find"),
            Component.translatable("other.advice", lookup), Component.empty().append(Component.empty().append(lookup)))) {
            assertEquals("operation", state(reason = hint).millenniumEvidenceKey())
        }
        assertEquals("operation", state(phase = "pending", reason = lookup).millenniumEvidenceKey())
    }

    @Test
    fun aPaidBatchNeverBorrowsTheLookupOfTheNextMode() {
        val lookup = Component.translatable("gtceu.recipe.fail.find")
        val reject = Component.translatable("gtceu.recipe.fail.Output")
        for (mode in 0..1) {
            val paid = batch(1 - mode, 3)
            val working = state(mode = mode, phase = "working", job = paid, reason = reject)
            val limited = state(mode = mode, phase = "waiting", job = paid, reason = reject, voltage = 63)
            val finishing = state(mode = mode, phase = "waiting", job = batch(1 - mode, 10), voltage = 0, reason = lookup)
            assertEquals("batch", working.millenniumEvidenceKey())
            assertEquals("voltage", limited.millenniumEvidenceKey())
            assertEquals("operation", finishing.millenniumEvidenceKey())
            assertEquals("awaiting_output", finishing.millenniumOperation())
            assertEquals("operation", state(mode = mode, job = paid, reason = lookup).millenniumEvidenceKey())
        }
    }

    @Test
    fun neverApplyAnIntentToAChangedExpiredOrRevokedSetting() {
        for (mode in 0..1) for (enabled in listOf(false, true)) {
            val painted = state(mode = mode, enabled = enabled)
            val nextTick = state(tick = 11, mode = mode, enabled = enabled, phase = "waiting")
            assertTrue(painted.millenniumControlCurrent(nextTick, 0))
            assertTrue(painted.millenniumControlCurrent(nextTick, 3000))
            assertFalse(painted.millenniumControlCurrent(nextTick, 3001))
            assertFalse(painted.millenniumControlCurrent(nextTick, -1))
            assertFalse(painted.millenniumControlCurrent(null, 0))
            assertFalse(painted.millenniumControlCurrent(state(mode = mode, enabled = !enabled), 100))
            assertFalse(painted.millenniumControlCurrent(state(mode = 1 - mode, enabled = enabled), 100))
            val revoked = state(mode = mode, enabled = enabled, allowed = false)
            assertFalse(painted.millenniumControlCurrent(revoked, 100))
            assertFalse(revoked.millenniumControlCurrent(nextTick, 100))
        }
    }

    @Test
    fun onlyASecondDeliberateStopWithTheSamePermissionAndModeCanConfirm() {
        for (mode in 0..1) {
            val active = state(mode = mode, phase = "working", job = batch(mode, 2))
            assertEquals("review", active.millenniumSwitchStage(null, true))
            assertEquals("confirm", active.millenniumSwitchStage(mode, true))
            assertEquals("review", active.millenniumSwitchStage(1 - mode, true))
            assertEquals("unavailable", active.millenniumSwitchStage(mode, false))
            assertEquals("unavailable", state(mode = mode, allowed = false).millenniumSwitchStage(mode, true))
            assertEquals("enable", state(mode = mode, enabled = false).millenniumSwitchStage(mode, true))
        }
    }

    @Test
    fun lateOrAmbiguousResponsesCannotCompleteASecondRequest() {
        repeat(20) { i ->
            val fence = 2 * i + 2
            val mode = i % 2
            val sample = state(mode = mode)
            fun read(status: String, age: Long, response: Int = fence, target: Int = mode) =
                millenniumReadback(status, age, sample, response, fence, null, target)
            assertEquals("pending", read("pending", 200, fence - 1))
            assertEquals("matched", read("pending", 5000))
            assertEquals("timeout", read("pending", 5001))
            assertEquals("timeout", read("timeout", 5100, fence + 1))
            assertEquals("mismatch", read("pending", 5001, target = 1 - mode))
            assertNull(read("mismatch", 5100))
            assertNull(read("matched", 5100, fence - 1))
            assertNull(read("pending", 0, target = 2))
            assertNull(read("pending", -1))
            assertNull(read("matched", 9001))
        }
    }

    @Test
    fun diagnosticBookmarksKeepTheSelectedEvidenceAcrossWidthsAndRejectDisappearingRows() {
        val rows = listOf("lookup", "lock", "recipe_mode", "batch", "frame", "enable", "operation", "voltage")
            .map { Row(it, Component.empty(), Component.empty()) }
        val route = MillenniumRouteHistory<Cursor>()
        for (visible in listOf(3, 4, 5, 7, 10)) {
            val cursor = Cursor().apply {
                reset(state(phase = "waiting", job = batch(1, 4), voltage = 0).millenniumEvidenceKey())
                restore(rows, false)
                fitWindow(index, 1, visible, maxOf(0, rows.size - visible))
                line = 2
            }
            assertTrue(cursor.index in cursor.first until cursor.first + visible)
            route.visit(DIAGNOSTICS.ordinal, RESOURCES.ordinal, true) { cursor.bookmark() }
            cursor.reset()
            val saved = requireNotNull(route.back()).state
            assertEquals(2, saved.line)
            assertEquals("voltage", saved.selected)
            saved.restore(rows.dropLast(1), false, complete = false)
            assertEquals("voltage", saved.selected)
            saved.restore(rows.dropLast(1), false)
            assertTrue(saved.lost)
            assertFalse(saved.expanded)
        }
    }

    @Test
    fun losingTheControlOrDraggingOutConsumesThePressWithoutIssuingACommand() {
        val dock = MillenniumDock()
        val box = WorkbenchArea(6, 10, 80, 20)
        var delivered = 0
        val pending = requireNotNull(Cursor().waitingSlot(CONTROL, "pending", false, null))
        val power = MillenniumDockAction(pending.id, Component.empty(), { delivered++ })
        val other = MillenniumDockAction("mode:confirm", Component.empty(), { fail<Unit>("wrong intent") })
        fun bind(action: MillenniumDockAction) {
            dock.begin()
            dock.bind(box, action)
            dock.finish()
        }
        repeat(20) {
            for (replacement in listOf(other, pending)) {
                bind(power)
                assertTrue(dock.press(20.0, 20.0))
                bind(replacement)
                dock.release(20.0, 20.0)
            }
            bind(power)
            assertTrue(dock.press(20.0, 20.0))
            dock.drag(100.0, 30.0)
            dock.release(20.0, 20.0)
            assertEquals(it, delivered)
            assertTrue(dock.press(20.0, 20.0))
            dock.release(20.0, 20.0)
            dock.release(20.0, 20.0)
            assertEquals(it + 1, delivered)
        }
    }

    @Test
    fun replayedTicksCannotRefreshTheBindingOrAuthorizeANewRequest() {
        val previous = state(tick = 42)
        val none: Snapshot? = null
        assertTrue(none.millenniumAccepts(previous))
        assertTrue(previous.millenniumAccepts(previous))
        assertTrue(previous.millenniumAccepts(null))
        assertTrue(previous.millenniumAccepts(state(tick = 43)))
        for (tick in listOf(1L, 41L, 42L)) {
            assertFalse(previous.millenniumAccepts(state(tick = tick)))
            assertFalse(previous.millenniumControlCurrent(state(tick = tick), 100))
        }
        for (live in listOf(state(tick = 43, phase = "pending"), state(tick = 43, unloaded = true),
            state(tick = 43, formed = false), state(tick = 43, allowed = false))) {
            assertFalse(previous.millenniumControlCurrent(live, 1))
        }
        assertEquals("unavailable", state(phase = "pending").millenniumSwitchStage(0, true))
        assertEquals("unavailable", state(unloaded = true).millenniumSwitchStage(0, true))
        assertEquals("timeout", millenniumReadback("timeout", 5001, state(), 33, 32, true, null))
        assertEquals("unavailable", millenniumReadback("pending", 20, state(allowed = false), 32, 32, true, null))
    }

    @Test
    fun rejectedBindingDropsDataButDoesNotMakeOlderTicksFresh() {
        val gone: Snapshot? = null
        val before = state(tick = 42)
        for (tick in listOf(1L, 41L, 42L)) {
            assertFalse(gone.millenniumAccepts(state(tick = tick), before.tick()))
        }
        assertTrue(gone.millenniumAccepts(state(tick = 43), before.tick()))
        assertTrue(gone.millenniumAccepts(state(tick = 1))) // a different menu starts fresh
        val denied = millenniumReadback("pending", 55, null, 5, 5, true, null, bindingRejected = true)
        assertEquals("unavailable", denied)
        assertEquals("unavailable", millenniumReadback(requireNotNull(denied), 70, state(tick = 43), 5, 5, true, null))
        assertEquals("pending", millenniumReadback("pending", 55, null, 5, 5, true, null))
        assertEquals("pending", millenniumReadback("pending", 55, null, 4, 5, true, null, bindingRejected = true))
        assertEquals("timeout", millenniumReadback("pending", 5001, null, 5, 5, true, null, bindingRejected = true))
    }

    @Test
    fun aReplacedReorientedOrAmbiguousPortIsNeverAConfirmationOrAZeroStock() {
        val id = ResourceLocation.fromNamespaceAndPath("gt_shanhai", "p2_fluid")
        val pos = BlockPos(2688, 164, 2560)
        val fluid = Flow("fluid", id, 16384, 0)
        fun hatch(roles: List<String> = listOf("fluid_in"), allowed: Boolean = true, facing: Direction = Direction.EAST,
                  held: Long = 0, tier: Int = 8) = Port(pos, id, facing, tier, roles, allowed,
            listOf(Slot("fluid", false, 0, id, held, 65536)), -1, -1, -1, -1)
        val original = hatch()
        val screen = state(ports = listOf(original))
        val refreshed = hatch(held = 1000)
        val ok = state(tick = 12, ports = listOf(refreshed))
        assertSame(refreshed, screen.millenniumPortTarget(ok, pos))
        assertEquals(0L, MillenniumDiagnostics(screen).stock(fluid))
        assertNull(MillenniumDiagnostics(screen).matches("fluid", false, id).single().second)
        assertEquals(1000L, MillenniumDiagnostics(ok).matches("fluid", false, id).single().second)
        for (live in listOf(state(tick = 12, ports = listOf(original, refreshed)),
            state(tick = 12, ports = listOf(original, original)),
            state(tick = 12, ports = listOf(hatch(roles = listOf("fluid_out")))),
            state(tick = 12, ports = listOf(hatch(facing = Direction.WEST))),
            state(tick = 12, ports = listOf(hatch(tier = 9))),
            state(tick = 12, ports = listOf(hatch(allowed = false))), state(tick = 12))) {
            assertNull(screen.millenniumPortTarget(live, pos))
        }
        for (hidden in listOf(state(ports = listOf(original, refreshed)),
            state(ports = listOf(hatch(allowed = false))),
            state(unloaded = true, ports = listOf(refreshed)), state(formed = false, ports = listOf(refreshed)),
            state(allowed = false, ports = listOf(refreshed)))) {
            val index = MillenniumDiagnostics(hidden)
            assertEquals(-1L, index.stock(fluid))
            assertTrue(index.matches("fluid", false, id).none { it.second != null })
            assertTrue(index.slots(original).isEmpty())
        }
    }

    @Test
    fun formerReportKeyDoesNotEnterAnyUnpaintedRoute() {
        for (page in MillenniumOpsPage.entries) {
            val launches = mutableListOf<Int>()
            val input = MillenniumInput(launches::add)
            val frame = MillenniumLayout(640, 360)
            input.sync(page.ordinal)
            assertFalse(input.key(org.lwjgl.glfw.GLFW.GLFW_KEY_G, 0, frame.tabs))
            assertFalse(input.optionsOpen)
            assertFalse(input.captured)
            assertEquals(-1, input.focused)
            assertTrue(launches.isEmpty(), page.key)
        }
    }

}
