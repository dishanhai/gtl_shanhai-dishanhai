package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.common.machine.millennium.PulseLedger
import com.dishanhai.gt_shanhai.common.machine.millennium.PulseMining
import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea
import net.minecraft.nbt.CompoundTag
import net.minecraft.network.chat.Component
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class MillenniumMiningLayoutTest {
    private val sizes = listOf(320 to 240, 360 to 640, 399 to 340, 400 to 240, 427 to 240,
        480 to 270, 560 to 340, 640 to 360, 854 to 480, 960 to 540, 1280 to 720, 1366 to 768,
        1920 to 1080, 2560 to 1080)

    private fun disjoint(area: WorkbenchArea, boxes: List<WorkbenchArea>, size: String) {
        for ((i, box) in boxes.withIndex()) {
            assertTrue(box.width > 0 && box.height > 0 && area.contains(box)) { "$size $box outside $area" }
            for (j in 0 until i) {
                if (box.overlaps(boxes[j])) fail<Unit>("$size $box overlaps ${boxes[j]}")
            }
        }
    }

    private fun checkLayout(a: MillenniumMiningLayout) {
        val size = "${a.width} × ${a.height}"
        val screen = WorkbenchArea(0, 0, a.width, a.height)
        disjoint(screen, listOf(a.header, a.body, a.footer), size)
        disjoint(a.header, listOf(a.name, a.back) + MiningTab.entries.map { a.tab(it.ordinal) }, size)
        disjoint(a.footer, listOf(a.help, a.hint, a.wallet), size)
        disjoint(a.body, listOf(a.map, a.panel), size)
        assertTrue(a.map.contains(a.inner) && a.panel.contains(a.buttons), size)
        assertTrue(screen.contains(a.confirmation) && screen.contains(a.guide), size)

        val groups = List(5, a::group)
        disjoint(a.buttons, groups + a.primary, size)
        for (i in 1..2) {
            val title = groups[i].copy(height = minOf(a.line, groups[i].height / 2))
            disjoint(groups[i], List(3) { a.choice(i, it) } + title, size)
        }
        // A tab replaces the contents of both panes, so compare only simultaneously visible areas.
        disjoint(a.inner, listOf(a.mapTitle, a.dial) + List(3, a::pulse), size)
        assertTrue(a.dial.width >= 90 && a.dial.height >= 70, "$size dial below the drawing threshold")
        disjoint(a.buttons, listOf(a.detail, a.primary), size)
        disjoint(a.inner, List(PulseLedger.CHARTS, a::chart) + a.mapTitle, size)
        disjoint(a.inner, List(4, a::product) + a.mapTitle, size)
    }

    @Test fun workbenchFitsAtEveryGridTransitionAndAtTheCompactHeightBoundary() {
        assertEquals(3, MiningTab.entries.size)
        assertEquals(12, PulseMining.CELLS)
        assertEquals(27, PulseLedger.CHARTS)
        for ((w, h) in sizes) checkLayout(MillenniumMiningLayout(w, h))
        val grids = mutableSetOf<Int>()
        for (width in 320..561) {
            val a = MillenniumMiningLayout(width, 240)
            grids.add(a.columns)
            checkLayout(a)
        }
        assertEquals(setOf(5, 6, 9), grids)
        for (w in listOf(320, 399, 400, 559, 560, 561, 960, 1089, 1090, 1091, 1280, 1920))
            for (h in listOf(240, 270, 338, 339, 340, 341, 349, 350, 351, 540, 699, 700, 701))
                checkLayout(MillenniumMiningLayout(w, h))
    }

    @Test fun eachMiningChoiceHasItsOwnPointerAndKeyboardTarget() {
        for ((width, height) in sizes) {
            val a = MillenniumMiningLayout(width, height)
            val common = MiningTab.entries.map { a.tab(it.ordinal) } + listOf(a.back, a.help, a.primary)
            val choices = (1..2).flatMap { group -> List(3) { a.choice(group, it) } }
            for (page in listOf(choices, List(PulseLedger.CHARTS, a::chart), List(4, a::product))) {
                val targets = common + page
                disjoint(WorkbenchArea(0, 0, width, height), targets, "$width × $height")
                val dock = MillenniumDock()
                var activated = -1
                fun paint() {
                    dock.begin()
                    targets.forEachIndexed { i, box ->
                        dock.bind(box, MillenniumDockAction("target:$i", Component.literal("$i"), { activated = i }))
                    }
                    dock.finish()
                }
                val reached = mutableSetOf<Int>()
                repeat(targets.size) {
                    paint()
                    assertNotNull(dock.step(false))
                    dock.activate()
                    assertTrue(reached.add(activated))
                }
                assertEquals(targets.indices.toSet(), reached)
                paint()
                assertNull(dock.step(false))
                targets.forEachIndexed { i, box ->
                    paint()
                    activated = -1
                    assertTrue(dock.press(box.x + .5, box.y + .5))
                    dock.release(box.right - .5, box.bottom - .5)
                    assertEquals(i, activated)
                }
            }
        }
    }

    @Test fun revisionChangeDuringConfirmationCannotRetargetTheHeldPress() {
        val dock = MillenniumDock()
        val plan = MillenniumMiningPlan()
        val area = MillenniumMiningLayout(480, 270).confirmation
        val x = area.x + area.width / 2.0
        val y = area.y + area.height / 2.0
        val first = MiningOrder("pulse.chart:0", "buyChart", 0, 1L)
        val later = first.copy(revision = 2L)
        val sent = mutableListOf<MiningOrder>()
        fun send(order: MiningOrder): Int { sent.add(order); return sent.size }
        fun bind(order: MiningOrder) {
            dock.begin()
            dock.bind(area, MillenniumDockAction("confirm:${order.action}:${order.value}:${order.revision}", Component.literal("OK"),
                { plan.act(order, true, 100, 55, ::send) }))
        }
        plan.act(first, false, 90, 20, ::send)
        bind(first)
        assertTrue(dock.press(x, y))
        val state = CompoundTag().apply { putString("Status", "running"); putLong("Revision", 2) }
        plan.update(state, true, 95, 40)
        assertEquals("stale", plan.feedback)
        plan.act(later, false, 96, 45, ::send)
        bind(later)
        assertTrue(dock.finish())
        dock.release(x, y)
        assertTrue(sent.isEmpty())
        assertTrue(dock.press(x, y))
        bind(later)
        assertFalse(dock.finish())
        dock.release(x, y)
        assertEquals(listOf(later), sent)
        assertTrue(plan.pending)
    }
}
