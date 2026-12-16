package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.client.gui.millennium.MillenniumOpsPage.*
import com.dishanhai.gt_shanhai.client.gui.millennium.MillenniumWorkspace.Cursor
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTelemetry.Job
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTelemetry.Snapshot
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.lwjgl.glfw.GLFW.*

class MillenniumMentalModelTest {
    private fun recipe(mode: Int, progress: Int = -1) =
        Job(ResourceLocation.fromNamespaceAndPath("gt_shanhai", "test_" + mode), mode, progress, 20, 0,
            emptyList(), emptyList())

    private val recipes = listOf(recipe(0), recipe(1))

    private fun state(mode: Int = 0, phase: String = "idle", job: Job? = null, enabled: Boolean = true,
                      detailed: Boolean = true, choices: List<Job> = recipes, formed: Boolean = true) =
        Snapshot(12, formed, enabled, phase, mode, true, job, choices,
            0, 0, 0, null, null, false, emptyList(), detailed, true)

    @Test
    fun catalogueChoosesOnlyTheSelectedModeEvenWhenThatModeHasNoRecipe() {
        for (mode in 0..1) for (order in listOf(recipes, recipes.reversed())) {
            val live = state(mode = mode, choices = order)
            assertEquals(recipes[mode].id(), live.millenniumCatalogDefault()?.id())
            assertNull(state(mode = mode, choices = listOf(recipes[1 - mode])).millenniumCatalogDefault())
            assertNull(state(mode = mode, detailed = false).millenniumCatalogDefault())
            assertFalse(live.millenniumPreviewOnly(recipes[mode].id(), recipes[mode]))
            assertTrue(live.millenniumPreviewOnly(recipes[1 - mode].id(), recipes[1 - mode]))
        }
        assertNull(state(mode = -1).millenniumCatalogDefault())
    }

    @Test
    fun paidBatchFromAnOldModeIsNotAnOtherModePreview() {
        val paid = recipe(0, 3)
        val sample = state(mode = 1, job = paid, phase = "working")
        assertSame(paid, sample.millenniumTarget(1, null))
        assertFalse(sample.millenniumPreviewOnly(null, paid))
        assertTrue(sample.millenniumPreviewOnly(recipes[0].id(), recipes[0]))
        assertEquals("working", sample.millenniumOperation())
    }

    @Test
    fun confirmationMustStillReferToTheCurrentSettingAndControlAuthority() {
        for (current in 0..1) {
            assertEquals("review", millenniumModeStage(null, current, true))
            assertEquals("confirm", millenniumModeStage(1 - current, current, true))
            assertEquals("review", millenniumModeStage(1 - current, 1 - current, true))
            assertEquals("unavailable", millenniumModeStage(1 - current, current, false))
        }
        assertEquals("unavailable", millenniumModeStage(1, -1, true))
    }

    @Test
    fun submittedMatchedRunningAndWaitingForOutputAreIndependent() {
        for (mode in 0..1) {
            val idle = state(mode = mode)
            val advancing = state(mode = mode, phase = "working", job = recipe(1 - mode, 3))
            val stalled = state(mode = mode, phase = "waiting", job = recipe(mode, 19))
            val awaitingOutput = state(mode = mode, phase = "waiting", job = recipe(mode, 20))
            assertEquals("pending", millenniumReadback("pending", 100, idle, 1, 2, null, mode))
            assertEquals("matched", millenniumReadback("pending", 100, idle, 2, 2, null, mode))
            assertEquals("idle", idle.millenniumOperation())
            assertEquals("working", advancing.millenniumOperation())
            assertEquals("waiting", stalled.millenniumOperation())
            assertEquals("awaiting_output", awaitingOutput.millenniumOperation())
            assertEquals("pending", state(mode = mode, phase = "pending", job = recipe(mode, 20)).millenniumOperation())
            assertEquals("suspended", state(enabled = false, phase = "suspended", job = recipe(mode, 20)).millenniumOperation())
            assertEquals("unavailable", state(formed = false, phase = "waiting", job = recipe(mode, 20)).millenniumOperation())
            assertEquals("timeout", millenniumReadback("pending", 5001, null, 1, 2, null, mode))
            assertEquals("mismatch", millenniumReadback("pending", 5001, idle, 2, 2, null, 1 - mode))
        }
    }

    @Test
    fun samePageWithAnotherTaskKeepsBothReturnPoints() {
        val route = MillenniumRouteHistory<Pair<String, Cursor>>()
        val paid = Cursor(0).apply { remember("active", 1, null); expanded = true }
        val flow = Cursor(1).apply {
            recipe = recipes[1].id()
            remember("flow_0", 4, "fluid" to recipes[1].id())
            first = 2
        }
        assertNull(route.visit(JOB.ordinal, DIAGNOSTICS.ordinal, false) { "paid" to paid.bookmark() })
        assertNull(route.visit(DIAGNOSTICS.ordinal, JOB.ordinal, true) { "diagnostics" to Cursor() })
        assertNull(route.visit(JOB.ordinal, IO.ordinal, true) { "inputs" to flow.bookmark() })
        flow.reset("a relocated port", expand = true)
        flow.recipe = recipes[0].id()
        paid.reset()
        val backToRecipe = requireNotNull(route.back())
        assertEquals(JOB.ordinal, backToRecipe.page)
        assertEquals("inputs", backToRecipe.state.first)
        assertEquals("flow_0", backToRecipe.state.second.selected)
        assertEquals(recipes[1].id(), backToRecipe.state.second.recipe)
        assertEquals(2, backToRecipe.state.second.first)
        assertEquals(DIAGNOSTICS.ordinal, route.back()?.page)
        val backToPaid = requireNotNull(route.back())
        assertEquals("paid", backToPaid.state.first)
        assertEquals("active", backToPaid.state.second.selected)
        assertTrue(backToPaid.state.second.expanded)
        assertNull(route.previous)
    }

    @Test
    fun railClickShortcutAndDockLinkKeepTheSameReturnAtBothScales() {
        for ((w, h) in listOf(320 to 240, 480 to 270, 640 to 480, 720 to 450)) {
            val layout = MillenniumLayout(w, h)
            assertTrue(layout.bar.contains(layout.context))
            assertFalse(layout.context.overlaps(layout.state))
            assertFalse(layout.context.overlaps(layout.pageTitle))
            assertFalse(layout.context.overlaps(layout.workspace))
            assertFalse(layout.context.overlaps(layout.navigation))
            assertTrue(layout.action.width >= 62)
            val diagnostic = DIAGNOSTICS.ordinal
            val selected = "overview:idle:diagnose"
            for (channel in 0..2) {
                val history = MillenniumRouteHistory<String>()
                var page = OVERVIEW.ordinal
                val open = { next: Int ->
                    history.visit(page, next, false) { selected }
                    page = next
                }
                val input = MillenniumInput(open)
                val dock = MillenniumDock()
                when (channel) {
                    0 -> {
                        val cell = layout.tabs[diagnostic]
                        val hit = layout.hit(cell.x + .5, cell.y + .5)
                        assertTrue(input.press(hit))
                        assertTrue(input.release(hit))
                    }
                    1 -> assertTrue(input.key(GLFW_KEY_3, 0))
                    2 -> {
                        dock.bind(layout.action, MillenniumDockAction(selected, Component.literal("Diagnose"),
                            { open(diagnostic) }))
                        val x = layout.action.x + .5
                        val y = layout.action.y + .5
                        assertTrue(dock.press(x, y))
                        dock.release(x, y)
                    }
                }
                assertEquals(diagnostic, page)
                val origin = requireNotNull(history.back())
                assertEquals(OVERVIEW.ordinal, origin.page)
                assertEquals(selected, origin.state)
                assertNull(history.previous)
            }
        }
    }

    @Test
    fun observationBookmarkRestoresPartAndPoseButTogglingDetailsDoesNotMoveTheView() {
        for ((w, h) in listOf(320 to 240, 640 to 480)) {
            val view = ObservationControls({}) { _, _ -> fail<Int>() }
            view.arrange(MillenniumLayout(w, h))
            view.present(true)
            view.cameraFrame(1_000_000_000L, true, OBSERVATION)
            view.selectPart(3)
            assertTrue(view.key(GLFW_KEY_PAGE_UP))
            view.cameraFrame(1_020_000_000L, true, OBSERVATION)
            val expected = MillenniumCameraPose(view.shownYaw, view.shownPitch, view.shownZoom)
            val saved = view.bookmark()
            assertTrue(view.key(GLFW_KEY_I))
            view.cameraFrame(1_040_000_000L, true, OBSERVATION)
            assertEquals(expected, MillenniumCameraPose(view.shownYaw, view.shownPitch, view.shownZoom))
            view.cameraFrame(1_060_000_000L, true, STRUCTURE)
            view.selectPart(0)
            view.cameraFrame(1_080_000_000L, true, OBSERVATION)
            assertTrue(view.key(GLFW_KEY_PAGE_DOWN))
            view.cameraFrame(1_100_000_000L, true, OBSERVATION)
            view.restore(saved)
            view.cameraFrame(1_120_000_000L, true, OBSERVATION)
            assertEquals(3, view.selected)
            assertTrue(view.drawer)
            assertEquals(-1, view.pickedLayer)
            assertEquals(expected, MillenniumCameraPose(view.shownYaw, view.shownPitch, view.shownZoom))
        }
    }

    @Test
    fun railReturnRestoresEarlierContextWithoutAddingACycle() {
        val route = MillenniumRouteHistory<String>()
        route.visit(OVERVIEW.ordinal, DIAGNOSTICS.ordinal, false) { "overview" }
        route.visit(DIAGNOSTICS.ordinal, JOB.ordinal, true) { "lookup" }
        route.visit(JOB.ordinal, IO.ordinal, true) { "selected recipe" }
        val original = route.visit(IO.ordinal, DIAGNOSTICS.ordinal, false) { fail<String>() }
        assertEquals("lookup", original)
        assertEquals("overview", route.previous?.state)
    }
}
