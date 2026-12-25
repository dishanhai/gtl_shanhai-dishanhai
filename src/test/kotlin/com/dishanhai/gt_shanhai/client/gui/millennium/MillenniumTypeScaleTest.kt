package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalTypography
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalTypography.Role
import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea
import com.mojang.blaze3d.font.GlyphInfo
import com.mojang.blaze3d.font.SheetGlyphInfo
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner
import org.lwjgl.glfw.GLFW.*
import net.minecraft.client.gui.font.FontSet
import net.minecraft.client.gui.font.glyphs.BakedGlyph
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.Style
import net.minecraft.util.FormattedCharSequence
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.util.function.Function
import kotlin.math.abs
import kotlin.math.round

class MillenniumTypeScaleTest {
    private val frames = listOf(320 to 240, 480 to 270, 640 to 480, 720 to 450, 1280 to 720)
    private val type = TerminalTypography()
    private val metrics = object : FontSet(null, Style.DEFAULT_FONT) {
        override fun getGlyphInfo(cp: Int, filterFishy: Boolean): GlyphInfo = object : GlyphInfo {
            override fun getAdvance() = if (cp >= 0x3000) 10f else 5.5f
            override fun bake(baker: Function<SheetGlyphInfo, BakedGlyph>): BakedGlyph = error("layout only")
        }
    }
    private val font = Font({ metrics }, false)

    /** Stop at submission. Check the actual post-transform coordinates and emitted glyphs. */
    private class Capture : GuiGraphics(null, null) {
        var x = 0f
        var y = 0f
        var end = 0f
        var value = ""
        override fun drawString(font: Font, text: FormattedCharSequence, left: Int, top: Int,
                                color: Int, shadow: Boolean): Int {
            val m = pose().last().pose()
            x = m.m30() + m.m00() * left
            y = m.m31() + m.m11() * top
            end = x + m.m00() * font.width(text)
            value = buildString { text.accept { _, _, cp -> appendCodePoint(cp); true } }
            return font.width(text)
        }
    }

    @Test
    fun narrowRailAndTaskCaptionsFitTheirPhysicalClickTargetsWithoutEllipses() {
        val a = MillenniumLayout(320, 240)
        fun fit(box: WorkbenchArea, role: Role, floor: Int, vararg captions: String) {
            for (caption in captions) {
                val text = Component.literal(caption)
                val em = type.fittedEm(font, text, box.width, role, role.em(320, 240, box.height), floor)
                val actual = type.width(font, text, em, role)
                assertTrue(em >= floor && em <= box.height && actual <= box.width, "$caption: $actual / $box")
            }
        }
        for (cell in a.tabs + Array(3) { a.quick(a.navigation, it) }) {
            val slot = cell.railCaption()
            assertTrue(cell.contains(slot) && slot.y > cell.y)
            fit(slot, Role.LABEL, 8, "总览", "算力", "介面", "科研", "升级", "Main", "CWU", "Diag")
        }
        val mining = a.quick(a.navigation, 3)
        fit(mining.railSideCaption(), Role.BODY, 8, "挖矿", "挖礦", "Mining")
        fit(a.action.inset(3), Role.BODY, 9, "查看本模式配方", "查看對應介面", "Mode recipes", "View ports")
        for (slot in listOf(a.secondary, a.dockObservation, a.observationInspect, a.dockSettings, a.sky)) {
            assertEquals(slot.height, slot.width)
            assertTrue(slot.inset(3).width >= 12)
        }
        assertTrue(a.bar.contains(a.close))
        assertFalse(a.dock.overlaps(a.close))
    }

    @Test
    fun centeredReadoutDoesNotConsumeTheRightHalfOfItsPaddingTwice() {
        val g = Capture()
        for (s in listOf(1f, 2f, 4f, 6f)) for (width in listOf(35, 90, 133)) {
            val cell = WorkbenchArea(12, 17, width, 16)
            val label = Component.literal("100")
            val measured = type.width(font, label, 10, Role.FIGURE)
            assertFalse(type.cellInk(g, font, label, cell, 10, M_SURFACE, Role.FIGURE, center = true, scale = s))
            assertEquals(cell.x + centeredInkOffset(width - measured, s), g.x, .001f)
            assertFalse(type.cellInk(g, font, label, cell, 10, M_SURFACE, Role.FIGURE, right = true, scale = s))
            assertEquals((cell.right - measured).toFloat(), g.x, .001f)
        }
    }

    @Test
    fun dockCaptionStaysInsideItsPointerAndFocusTargetAtEveryGuiScale() {
        val g = Capture()
        for ((w, h) in frames) for (s in 1..4) for (caption in listOf("检查待机原因", "檢查待機原因", "Why idle?")) {
            val a = MillenniumLayout(w, h)
            val action = a.action
            val slot = action.inset(2)
            val label = Component.literal(caption)
            val em = type.fittedEm(font, label, slot.width, Role.ACTION, Role.ACTION.em(w, h, slot.height))
            val size = type.width(font, label, em, Role.ACTION)
            assertTrue(size <= slot.width && em >= 10)
            assertFalse(type.cellInk(g, font, label, slot, em, M_SURFACE, Role.ACTION, center = true, scale = s.toFloat()))
            assertEquals(caption, g.value)
            assertTrue(g.x >= slot.x && g.end <= slot.right + .001f)
            assertTrue(abs((g.y - slot.y - (slot.height - em) * .5f) * s) <= .501f)
            assertTrue(abs((g.x - slot.x - (slot.width - size) * .5f) * s) <= .501f)
            assertEquals(round(g.x * s), g.x * s, .001f)
            assertEquals(round(g.y * s), g.y * s, .001f)
            assertEquals(0f, g.pose().last().pose().m30())
            assertEquals(0f, g.pose().last().pose().m31())

            val dock = MillenniumDock()
            var actions = 0
            dock.bind(action, MillenniumDockAction("why", label, { actions++ }))
            assertEquals(label, dock.step(false))
            assertTrue(dock.focused(action))
            assertTrue(dock.press(g.x.toDouble(), g.y.toDouble()))
            dock.release(g.end.toDouble() - .5, g.y.toDouble() + .5)
            assertEquals(1, actions)
        }
    }

    private class HintCapture : GuiGraphics(null, null) {
        var bounds: WorkbenchArea? = null
        var text = ""
        override fun renderTooltip(font: Font, rows: List<FormattedCharSequence>, positioner: ClientTooltipPositioner,
                                   x: Int, y: Int) {
            val width = rows.maxOf { font.width(it) }
            val height = if (rows.size == 1) 8 else rows.size * 10
            val p = positioner.positionTooltip(320, 240, x, y, width, height)
            bounds = WorkbenchArea(p.x() - 6, p.y() - 6, width + 12, height + 12)
            text = buildString { for (row in rows) row.accept { _, _, cp -> appendCodePoint(cp); true } }
        }
    }

    @Test
    fun observationGestureLeavesEveryInspectorRowAndZoomTargetClear() {
        val g = HintCapture()
        val opened = mutableListOf<Int>()
        val input = MillenniumInput(opened::add)
        val page = MillenniumOpsPage.OBSERVATION.ordinal
        assertTrue(input.key(GLFW_KEY_2, 0))
        assertEquals(listOf(page), opened)
        assertEquals(-1, input.focused)
        for ((w, h) in frames) for (notice in listOf(null, WorkbenchArea(w - 160, 0, 160, 32))) {
            val a = MillenniumLayout(w, h, notice)
            val cell = a.dockObservation
            assertTrue(a.dock.contains(cell))
            assertEquals(-1, a.hit(cell.x + .5, cell.y + .5))
            for ((pick, turn) in listOf("点选表面 · ← → 切换" to "拖动旋转 · 滚轮缩放",
                "Pick a surface · ← → cycle" to "Drag to orbit · Scroll to zoom")) {
                val message = Component.literal("$pick     $turn")
                val full = (pick + turn).replace(" ", "")
                var shown = ""
                for (step in 0..1) {
                    assertTrue(a.railHint(g, font, message, true, 0, Component.literal("$pick\n$turn"),
                        step * 1_500_000_000L))
                    val box = requireNotNull(g.bounds)
                    assertFalse(box.overlaps(a.details) || box.overlaps(a.observationDock) ||
                        box.overlaps(a.tools) || notice?.overlaps(box) == true)
                    assertTrue(box.x >= 0 && box.right <= w && box.y >= 0 && box.bottom <= h)
                    assertTrue(g.text.isNotBlank())
                    shown += g.text.replace(" ", "")
                    if (shown == full) break
                }
                assertEquals(full, shown)
            }
        }
        assertEquals(listOf(page), opened)
    }

    @Test
    fun stackedToastLeavesBothGestureRowsAccessibleWithoutCoveringTheSelection() {
        val g = HintCapture()
        val toast = WorkbenchArea(307, 0, 160, 160)
        val a = MillenniumLayout(467, 240, toast)
        val first = "Pick a surface · ← → cycle"
        val last = "Drag to orbit · Scroll to zoom"
        val message = Component.literal("$first     $last")
        val stack = Component.literal("$first\n$last")
        val shown = StringBuilder()
        for (i in 0..1) {
            assertTrue(a.railHint(g, font, message, true, 0, stack, i * 1_500_000_000L))
            val b = requireNotNull(g.bounds)
            shown.append(g.text.replace(" ", ""))
            assertFalse(b.overlaps(toast) || b.overlaps(a.tools) || b.overlaps(a.details) ||
                b.overlaps(a.observationDock))
            assertTrue(b.y > a.observationModel.y + a.observationModel.height * .60)
            if (shown.toString() == (first + last).replace(" ", "")) break
        }
        assertEquals((first + last).replace(" ", ""), shown.toString())
    }

    @Test
    fun narrowJobUsesOnlyTheAvailableGapAboveItsDock() {
        val g = HintCapture()
        val a = MillenniumLayout(480, 270)
        val text = Component.literal("作业 · 1 总览 · 2 观测 · 3 诊断 · Tab 聚焦 · Enter 打开")
        assertTrue(a.railHint(g, font, text, false, 187))
        val box = requireNotNull(g.bounds)
        assertTrue(box.y > 187 && box.bottom < a.dock.y)
        assertFalse(a.railHint(g, font, text, false, a.dock.y - 4))
    }

    @Test
    fun exactUnitSurvivesTheLastFittingStepAndRowsWrapAtTheDrawingSize() {
        val g = Capture()
        val raw = "9223372036854775807 EU/t"
        val source = Component.literal(raw)
        val room = type.width(font, source, 10, Role.BODY)
        assertEquals(10, type.fittedEm(font, source, room, Role.BODY, 12))
        val slot = WorkbenchArea(13, 22, room, 16)
        assertFalse(type.cellInk(g, font, source, slot, 10, M_SURFACE, Role.BODY, right = true, scale = 3f))
        assertEquals(raw, g.value)
        assertTrue(g.end <= slot.right + .001f)
        val note = Component.literal("最大功率 16777216 EU/t · 传输速率 256 CWU/t")
        assertSame(type.wrap(font, note, 92), type.wrap(font, note, 92, 10))
        for (em in 10..12) for (line in type.wrap(font, note, 92, em)) {
            type.inkRow(g, font, line, 0, 0, M_SURFACE, em)
            assertTrue(g.end <= 92.001f, "width ${g.end}, $em GU")
        }
    }
}
