package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTelemetry.Job
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTelemetry.Snapshot
import net.minecraft.core.BlockPos
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.contents.TranslatableContents
import net.minecraft.resources.ResourceLocation
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.lwjgl.glfw.GLFW.*

class MillenniumStateNavigationTest {
    private val layouts = listOf(320 to 240, 480 to 270, 640 to 480, 720 to 450)
        .map { (w, h) -> MillenniumLayout(w, h) }
    private fun ms(time: Int) = (time + 1_000L) * 1_000_000L
    private fun key(label: Component) = (label.contents as TranslatableContents).key.substringAfterLast('.')
    private fun sample(formed: Boolean = true, enabled: Boolean = true, phase: String = "idle",
                       note: Component? = null, job: Job? = null, detailed: Boolean = false) =
        Snapshot(12, formed, enabled, if (formed) phase else "unformed", 0, true, job, emptyList(),
            -1, -1, -1, note, if (!formed) BlockPos.ZERO else null, false, emptyList(), detailed, true)

    @Test
    fun noWorldGuessDuringTheOpeningFenceOrAfterExpiry() {
        val unknown: Snapshot? = null
        for (failed in listOf(false, true)) {
            assertEquals("pending", unknown.millenniumPreviewState(false, failed))
            assertEquals("stale", unknown.millenniumPreviewState(true, failed))
            for (power in listOf(false, true)) {
                val missing = sample(formed = false, enabled = power)
                assertEquals("unformed", missing.millenniumPreviewState(false, failed))
                assertEquals("failed_at", missing.millenniumAttention())
            }
            assertEquals("off", sample(enabled = false).millenniumPreviewState(false, failed))
        }
        assertEquals("sync", sample(phase = "pending").millenniumPreviewState(false, false))
        assertEquals("failed", sample().millenniumPreviewState(false, true))
        val late = sample(formed = false, enabled = false)
        assertEquals("timeout", millenniumReadback("pending", 5001, late, 3, 3, false, null))
        assertEquals("unformed", late.millenniumPreviewState(false, false))
        assertEquals(BlockPos.ZERO, late.failedPos())
    }

    @Test
    fun anIdlePageKeepsTheExactLookupButDoesNotCallItAFault() {
        val lookup = Component.translatable("gtceu.recipe.fail.find")
        val source = Component.empty().append(Component.literal("GT")).append(lookup)
        for (detail in listOf(false, true)) {
            val state = sample(note = source, detailed = detail)
            assertTrue(state.millenniumEmptyIdle())
            var visits = 0
            val row = state.millenniumIdleRow { visits++ }
            assertSame(lookup, row.value)
            assertEquals("gt_note", key(row.name))
            assertFalse(row.warn)
            assertEquals(listOf("check_hint", "hint_note"), row.extra.map(::key))
            assertEquals("check_idle", key(requireNotNull(row.action).first))
            assertEquals(0, visits)
            row.action.second()
            assertEquals(1, visits)
            assertSame(source, state.reason())
        }
        val text = Component.literal("gtceu.recipe.fail.Input")
        val literal = sample(note = text).millenniumIdleRow {}
        assertFalse(literal.warn)
        assertSame(text, literal.value)
        assertEquals("no_detail", key(sample().millenniumIdleRow {}.value))
        val rejection = Component.translatable("gtceu.recipe.fail.Output")
        val mixed = sample(note = source.copy().append(rejection)).millenniumIdleRow {}
        assertSame(rejection, mixed.value)
        assertTrue(mixed.warn)
        assertFalse(mixed.extra.any { key(it) == "check_hint" })
    }

    @Test
    fun aPaidBatchStoppedMachineOrMixedPhaseNeverUsesTheIdlePlaceholder() {
        val paid = Job(ResourceLocation.fromNamespaceAndPath("gt_shanhai", "paid"), 0, 3, 4, 0,
            emptyList(), emptyList())
        for (state in listOf(sample(formed = false), sample(enabled = false), sample(job = paid),
            sample(phase = "waiting"), sample(phase = "pending"), sample(phase = "working"),
            sample(phase = "suspended"))) assertFalse(state.millenniumEmptyIdle())
    }

    @Test
    fun allRailRoutesPaintEndpointsOnlyAndRemainClickableThroughout() {
        for (layout in layouts) for (from in layout.tabs.indices) for (to in layout.tabs.indices) {
            if (from == to) continue
            val motion = MillenniumMotion()
            motion.frame(layout, from, -1, false, ms(0))
            var last = 0f
            for (tick in 0..180 step 3) {
                motion.frame(layout, to, -1, false, ms(1 + tick))
                val next = motion.weight(layout.tabs[to])
                assertTrue(next > 0f && next >= last)
                last = next
                assertEquals(1f, motion.weight(layout.tabs[from]) + next, .0001f)
                layout.tabs.forEachIndexed { i, cell ->
                    if (i != from && i != to) assertEquals(0f, motion.weight(cell))
                    assertEquals(i, layout.hit(cell.x + .5, cell.y + .5))
                }
            }
            assertEquals(1f, last)
            assertFalse(motion.moving)
        }
    }

    @Test
    fun aRetargetNeverRevivesAnEarlierPageAndReducedMotionSnaps() {
        for (layout in layouts) {
            val motion = MillenniumMotion()
            motion.frame(layout, 0, -1, false, ms(0))
            motion.frame(layout, 7, 7, false, ms(1))
            motion.frame(layout, 7, 7, false, ms(57))
            val last = motion.weight(layout.tabs[7])
            motion.frame(layout, 2, -1, false, ms(58))
            assertEquals(0f, motion.weight(layout.tabs[0]))
            assertTrue(motion.weight(layout.tabs[7]) <= last)
            assertTrue(motion.weight(layout.tabs[2]) > 0f)
            motion.frame(layout, 1, 3, true, ms(59))
            assertFalse(motion.moving)
            layout.tabs.forEachIndexed { i, cell ->
                assertEquals(if (i == 1) 1f else 0f, motion.weight(cell))
            }
        }
    }

    @Test
    fun unformedDetailsStayAccessibleAndChangingActionDuringAPressCancelsIt() {
        for (layout in layouts) {
            val observation = ObservationControls({ fail<Unit>() }) { _, _ -> fail<Int>() }
            observation.arrange(layout)
            observation.present(false)
            val tools = observation.detailsButton(true)
            assertTrue(layout.tools.contains(tools))
            assertFalse(layout.action.overlaps(tools))
            assertEquals(layout.action, observation.detailsButton(false))
            assertTrue(observation.key(GLFW_KEY_I))
            assertTrue(observation.drawer)
            assertTrue(observation.key(GLFW_KEY_ESCAPE))
            val dock = MillenniumDock()
            var visits = 0
            val checks = MillenniumDockAction("diagnose-structure", Component.literal("3"), { visits++ })
            val details = MillenniumDockAction("details:inspect", Component.literal("I"), { observation.key(GLFW_KEY_I) })
            fun bind(missing: Boolean) {
                dock.begin()
                dock.bind(observation.detailsButton(missing), details)
                if (missing) dock.bind(layout.action, checks)
                dock.finish()
            }
            val x = layout.action.x + .5
            val y = layout.action.y + .5
            for (missing in listOf(false, true)) {
                bind(missing)
                assertTrue(dock.press(x, y))
                bind(!missing)
                dock.release(x, y)
                assertFalse(observation.drawer)
                assertEquals(0, visits)
            }
            bind(true)
            assertTrue(dock.press(x, y))
            dock.release(x, y)
            assertEquals(1, visits)
            bind(true)
            assertTrue(dock.press(tools.x + .5, tools.y + .5))
            dock.release(tools.x + .5, tools.y + .5)
            assertTrue(observation.drawer)
            assertEquals(1, visits)
        }
    }
}
