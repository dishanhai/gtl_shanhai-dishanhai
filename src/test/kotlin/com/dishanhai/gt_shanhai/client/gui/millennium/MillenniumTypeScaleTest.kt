package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalTypography
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalTypography.Role
import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea
import com.mojang.blaze3d.font.GlyphInfo
import com.mojang.blaze3d.font.SheetGlyphInfo
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphics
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
