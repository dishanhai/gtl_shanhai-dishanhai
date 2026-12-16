package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.client.gui.millennium.MillenniumOpsPage.*
import com.dishanhai.gt_shanhai.client.gui.millennium.MillenniumWorkspace.Cursor
import com.dishanhai.gt_shanhai.client.gui.millennium.MillenniumWorkspace.Row
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTelemetry.Flow
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTelemetry.Job
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTelemetry.Port
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTelemetry.Slot
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTelemetry.Snapshot
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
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

    // Menu snapshots, not client clicks or a claim that a server opened an inventory.
    private val plasma = ResourceLocation("gtceu", "helium_plasma")
    private val fuel = Flow("fluid", plasma, 16_384, 0)
    private val generation = Job(ResourceLocation("gt_shanhai", "generation/helium"), 0, -1, 160,
        8_388_608L, listOf(fuel), emptyList())
    private val synthesis = Job(ResourceLocation("gt_shanhai", "synthesis/" + "long_id_".repeat(24)),
        1, -1, 240, 0, emptyList(), listOf(fuel))
    private fun hatch(pos: BlockPos, roles: List<String> = listOf("fluid_in"),
                      slots: List<Slot> = emptyList(), allowed: Boolean = true) =
        Port(pos, ResourceLocation("gt_shanhai", "millennium_fuel_hatch"), Direction.EAST, 0,
            roles, allowed, slots, -1, -1, -1, -1)
    private val left = hatch(BlockPos(2688, 165, 2561))
    private val right = hatch(BlockPos(2688, 164, 2560))
    private fun menu(recipes: List<Job> = listOf(synthesis, generation), ports: List<Port> = listOf(left, right),
                     mode: Int = 0, complete: Boolean = true, detailed: Boolean = true, paid: Job? = null,
                     formed: Boolean = true, unloaded: Boolean = false, allowed: Boolean = true,
                     failed: BlockPos? = null) =
        Snapshot(13, formed, true, if (paid == null) "idle" else "working", mode, allowed, paid, recipes,
            0, 0, 16_777_216, Component.translatable("gtceu.recipe.fail.find"), failed, unloaded, ports, detailed, complete)

    private fun catalog(job: Job) = Row("catalog:" + job.id(), Component.empty(), Component.empty(), recipe = job.id())
    private fun candidate(port: Port) = Row(port.millenniumPortKey(), Component.empty(), Component.empty(),
        cargo = fuel.kind() to fuel.id())

    @Test
    fun aVisibleUniqueRecipeInTheActualModeIsRequiredForTheShortcut() {
        val s = menu()
        assertTrue(s.millenniumCatalogReachable())
        assertTrue(menu(complete = false).millenniumCatalogReachable())
        assertEquals("mode_recipes", s.millenniumNextStep())
        assertTrue(s.millenniumPreviewOnly(synthesis.id(), synthesis))
        assertFalse(s.millenniumPreviewOnly(generation.id(), generation))
        val unknown = Job(generation.id(), 2, -1, 160, generation.eut(), generation.inputs(), emptyList())
        val incompatible = menu(mode = 2, recipes = listOf(unknown))
        assertFalse(incompatible.millenniumMatchesMode(unknown))
        assertTrue(incompatible.millenniumPreviewOnly(unknown.id(), unknown))
        for (absent in listOf(menu(detailed = false), menu(formed = false), menu(unloaded = true),
            menu(mode = -1), incompatible, menu(recipes = emptyList()), menu(recipes = listOf(synthesis)),
            menu(recipes = listOf(generation, generation)))) {
            assertFalse(absent.millenniumCatalogReachable())
            assertNotEquals("mode_recipes", absent.millenniumNextStep())
            val c = Cursor(3)
            c.reconcile(JOB, absent.recipes().map(::catalog), absent)
            assertNull(c.selected)
        }
    }

    @Test
    fun bothTaskOriginsAndObservationKeepTheOriginalEvidenceAndSelectedHatch() {
        val s = menu()
        val material = fuel.kind() to fuel.id()
        for (origin in listOf(OVERVIEW, DIAGNOSTICS, OBSERVATION)) repeat(10) {
            val stack = MillenniumRouteHistory<Cursor>()
            val source = Cursor().apply { remember(s.millenniumEvidenceKey(), 3, null); first = 2; line = 4 }
            if (origin == DIAGNOSTICS) stack.visit(OVERVIEW.ordinal, origin.ordinal, false) { Cursor() }
            stack.visit(origin.ordinal, JOB.ordinal, true, source::bookmark)
            val directory = Cursor(3)
            directory.reconcile(JOB, listOf(catalog(synthesis), catalog(generation)), s)
            assertEquals(generation.id(), directory.recipe)
            directory.reconcile(JOB, listOf(catalog(generation), catalog(synthesis)), s)
            assertEquals(0, directory.index)
            val input = Cursor(1).apply {
                originFocus = "job:3:compare"
                this.origin = 3
                bindRecipe(s, directory.recipe)
                reconcile(JOB, listOf(Row("plasma", Component.empty(), Component.empty(), cargo = material)), s)
                line = 2
            }
            stack.visit(JOB.ordinal, IO.ordinal, true, input::bookmark)
            val port = Cursor().apply {
                follow(input)
                direction = 1
                locate = material
                reconcile(IO, listOf(candidate(left), candidate(right)), s)
                remember(right.millenniumPortKey(), 1, material)
            }
            val saved = port.bookmark()
            assertTrue(port.leaveMaterialScope())
            assertNull(port.locate)
            assertNull(port.recipe)
            assertEquals(0, port.direction)
            assertEquals(generation.id(), saved.recipe)
            assertNull(saved.reviewProblem(s))
            saved.reconcile(IO, listOf(candidate(right), candidate(left)), s)
            assertEquals(right.millenniumPortKey(), saved.selected)
            assertEquals(material, saved.locate)
            assertEquals(0, saved.index)
            val back = requireNotNull(stack.back())
            assertEquals(JOB.ordinal, back.page)
            assertEquals(3, back.state.origin)
            assertEquals("job:3:compare", back.state.originFocus)
            assertEquals(material, back.state.cargo)
            assertEquals(2, back.state.line)
            val home = requireNotNull(stack.back())
            assertEquals(origin.ordinal, home.page)
            assertEquals("lookup", home.state.selected)
            assertEquals(2, home.state.first)
            assertEquals(4, home.state.line)
            if (origin == DIAGNOSTICS) assertEquals(OVERVIEW.ordinal, stack.back()?.page)
            assertNull(stack.back())
        }
    }

    @Test
    fun aMissingModeRecipeOrIngredientNeverRebindsToThePaidBatchOrANeighbour() {
        val c = Cursor(1).apply { bindRecipe(menu(), generation.id()); remember("flow", 0, "fluid" to plasma) }
        assertEquals("mode_recipes_sync", c.reviewProblem(menu(detailed = false)))
        assertEquals("partial", c.reviewProblem(menu(recipes = emptyList(), complete = false)))
        assertFalse(c.expired)
        assertNull(c.reviewProblem(menu()))
        for (changed in listOf(menu(mode = 1), menu(recipes = listOf(synthesis), paid = synthesis),
            menu(recipes = listOf(generation, generation)))) {
            val copy = c.bookmark()
            assertEquals("review_changed", copy.reviewProblem(changed))
            assertNull(copy.selected)
            assertTrue(copy.expired)
            assertEquals("review_changed", copy.reviewProblem(menu()))
            copy.bindRecipe(menu(mode = 1), synthesis.id())
            assertNull(copy.reviewProblem(menu(mode = 1)))
        }
        val paid = Cursor(2).apply { bindRecipe(menu(paid = generation), null) }
        assertEquals("review_changed", paid.reviewProblem(menu(paid = synthesis)))
        val io = Cursor().apply { follow(c); locate = "fluid" to plasma; direction = 1 }
        assertEquals("unloaded", io.reviewProblem(menu(unloaded = true)))
        assertNull(io.reviewProblem(menu()))
        val otherKind = Job(generation.id(), 0, -1, 160, 1, listOf(Flow("item", plasma, 1, 0)), emptyList())
        assertEquals("review_changed", io.reviewProblem(menu(recipes = listOf(otherKind))))
        assertEquals("fluid" to plasma, io.locate)
    }

    @Test
    fun aRetiredHatchHasNoVisibleOrExecutableReplacementEvenWhenOnlyOneRemains() {
        val old = Cursor().apply {
            bindRecipe(menu(), generation.id())
            direction = 1
            locate = "fluid" to plasma
            remember(right.millenniumPortKey(), 1, locate)
        }
        val changed = hatch(right.pos(), listOf("fluid_in", "item_in"))
        assertNotEquals(right.millenniumPortKey(), changed.millenniumPortKey())
        assertEquals(changed.millenniumPortKey(), hatch(right.pos(), changed.roles().reversed()).millenniumPortKey())
        for (remaining in listOf(emptyList(), listOf(left), listOf(left, changed))) {
            val rows = remaining.map(::candidate)
            val c = old.bookmark()
            c.reconcile(IO, rows, menu(ports = remaining, complete = false))
            assertEquals(right.millenniumPortKey(), c.selected)
            assertEquals(-1, c.visibleIndex(IO, rows))
            c.reconcile(IO, rows, menu(ports = remaining))
            assertTrue(c.lost)
            assertNull(c.selected)
            assertEquals(-1, c.visibleIndex(IO, rows))
            assertEquals(old.locate, c.locate)
            assertEquals(old.recipe, c.recipe)
        }
    }

    @Test
    fun aFreshClickMustStillConfirmTheSameRecipeAndDirectedMaterialWithoutMovingTheCursor() {
        val displayed = menu()
        val io = Cursor().apply {
            bindRecipe(displayed, generation.id())
            locate = fuel.kind() to fuel.id()
            direction = 1
            remember(right.millenniumPortKey(), 1, locate)
            line = 3
        }
        assertTrue(io.validPortContext(displayed))
        assertTrue(io.validPortContext(menu(recipes = listOf(generation, synthesis), complete = false)))
        val moved = Job(generation.id(), 0, -1, 160, generation.eut(), emptyList(), listOf(fuel))
        for (newer in listOf(menu(recipes = emptyList()), menu(recipes = listOf(moved)),
            menu(mode = 1), menu(detailed = false), menu(unloaded = true), menu(allowed = false),
            menu(recipes = listOf(generation, generation)), menu(formed = false))) {
            assertFalse(io.validPortContext(newer))
            assertEquals(right.millenniumPortKey(), io.selected)
            assertEquals(generation.id(), io.recipe)
            assertEquals(3, io.line)
            assertFalse(io.lost)
        }
        val direct = io.bookmark()
        assertTrue(direct.leaveMaterialScope())
        assertTrue(direct.validPortContext(menu(recipes = emptyList())))
    }

    @Test
    fun typedRoleEvidenceIsNeitherPerHatchStockNorAnIdleDiagnosis() {
        val s = menu()
        val index = MillenniumDiagnostics(s)
        assertEquals(8_388_608L, generation.eut())
        assertEquals(16_777_216L, s.maxVoltage())
        assertEquals(0L, index.stock(fuel))
        assertEquals(16_384L, millenniumNextDeficit(fuel.amount(), index.stock(fuel)))
        assertEquals(listOf(left to null, right to null), index.matches("fluid", false, plasma))
        assertTrue(index.matches("item", false, plasma).isEmpty())
        assertTrue(index.matches("fluid", true, plasma).isEmpty())
        assertEquals("mode_recipes", s.millenniumNextStep())
        val filled = hatch(right.pos(), slots = listOf(Slot("fluid", false, 0, plasma, 24, 8000)))
        val different = Flow("fluid", ResourceLocation("another", plasma.path), 24, 24)
        val observed = MillenniumDiagnostics(menu(ports = listOf(left, filled)))
        assertEquals(listOf(filled to 24L, left to null), observed.matches("fluid", false, plasma))
        assertEquals(-1L, observed.stock(different))
        assertTrue(observed.matches("fluid", false, different.id()).all { it.second == null })
        for (unknown in listOf(menu(allowed = false), menu(unloaded = true),
            menu(ports = listOf(hatch(left.pos(), allowed = false))))) {
            val stock = MillenniumDiagnostics(unknown).stock(fuel)
            assertEquals(-1L, stock)
            assertNull(millenniumNextDeficit(fuel.amount(), stock))
        }
    }

    @Test
    fun aNarrowerViewportKeepsTheSelectedRowAndSavedWorkContext() {
        val c = Cursor().apply { remember("source", 8, null); first = 2; line = 6 }
        c.fitWindow(8, 1, 8, 10)
        val wide = c.bookmark()
        c.fitWindow(8, 1, 2, 16)
        assertEquals(7, c.first)
        c.fitWindow(8, 1, 1, 17)
        assertEquals(8, c.first)
        assertEquals(2, wide.first)
        assertEquals(6, wide.line)
        assertEquals("source", wide.selected)
        assertEquals(6, c.line)
        assertEquals("source", c.selected)
    }

    @Test
    fun rebindingTheSameCaptionToAnotherRecipeOrFailureCancelsThePress() {
        val first = menu()
        val replacement = Job(ResourceLocation("gt_shanhai", "generation/other"), 0, -1, 160,
            generation.eut(), generation.inputs(), emptyList())
        assertEquals(first.millenniumTaskIdentity(), menu(ports = listOf(right, left)).millenniumTaskIdentity())
        val box = MillenniumLayout(320, 240).action
        for (changed in listOf(menu(recipes = listOf(replacement, generation)), menu(failed = BlockPos.ZERO),
            menu(mode = 1), menu(paid = replacement))) {
            val dock = MillenniumDock()
            var visits = 0
            fun bind(current: Snapshot) {
                dock.begin()
                dock.bind(box, MillenniumDockAction(current.millenniumTaskIdentity(), Component.empty(), { visits++ }))
                dock.finish()
            }
            bind(first)
            assertTrue(dock.press(box.x + .5, box.y + .5))
            bind(changed)
            bind(first)
            dock.release(box.x + .5, box.y + .5)
            assertEquals(0, visits)
        }
    }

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
            val lastRail = layout.tabs.lastIndex
            assertEquals(CONTROL.ordinal, lastRail)
            motion.frame(layout, 0, -1, false, ms(0))
            motion.frame(layout, lastRail, lastRail, false, ms(1))
            motion.frame(layout, lastRail, lastRail, false, ms(57))
            val last = motion.weight(layout.tabs[lastRail])
            motion.frame(layout, 2, -1, false, ms(58))
            assertEquals(0f, motion.weight(layout.tabs[0]))
            assertTrue(motion.weight(layout.tabs[lastRail]) <= last)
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
            val tools = observation.buttons.last()
            assertSame(layout.observationInspect, tools)
            assertFalse(layout.action.overlaps(tools))
            assertFalse(layout.sky.overlaps(tools))
            assertFalse(layout.tools.overlaps(tools))
            assertFalse(layout.close.overlaps(tools))
            assertTrue(observation.key(GLFW_KEY_I))
            assertTrue(observation.drawer)
            assertTrue(observation.key(GLFW_KEY_ESCAPE))
            val dock = MillenniumDock()
            var visits = 0
            val checks = MillenniumDockAction("task:" + menu(formed = false).millenniumTaskIdentity(),
                Component.literal("check_frame"), { visits++ })
            val details = MillenniumDockAction("details:inspect", Component.literal("I"), { observation.key(GLFW_KEY_I) })
            val recipes = MillenniumDockAction("task:" + menu().millenniumTaskIdentity(),
                Component.literal("mode_recipes"), { visits++ })
            fun bind(missing: Boolean) {
                dock.begin()
                dock.bind(tools, details)
                dock.bind(layout.action, if (missing) checks else recipes)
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
