package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalTypography
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalTypography.Role
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumControllerMachine
import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea
import com.gregtechceu.gtceu.api.gui.fancy.FancyMachineUIWidget
import com.gregtechceu.gtceu.api.machine.trait.RecipeLogic.Status
import com.lowdragmc.lowdraglib.gui.modular.ModularUIGuiContainer
import com.lowdragmc.lowdraglib.gui.widget.ComponentPanelWidget
import com.lowdragmc.lowdraglib.gui.widget.DraggableScrollableWidgetGroup
import com.lowdragmc.lowdraglib.gui.widget.WidgetGroup
import com.mojang.blaze3d.platform.InputConstants
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.HoverEvent
import net.minecraft.network.chat.Style
import net.minecraft.util.FormattedCharSequence

private const val KEY = "gt_shanhai.millennium.ui.readings."

// 成型、开关和配方状态独立同步。拆修时保留已付费批次，切换中也不据旋转或 isActive 推断出力。
internal fun millenniumPhase(formed: Boolean, enabled: Boolean, status: Status?): String = when {
    !formed -> "unformed"
    status == null || enabled == (status == Status.SUSPEND) -> "pending"
    status == Status.WORKING -> "working"
    status == Status.WAITING -> "waiting"
    status == Status.SUSPEND -> "suspended"
    else -> "idle"
}

// 原面板已折行和排字。仅统一墨色；不解析翻译、数字或单位，不重排字形与内联图标。
internal fun millenniumInk(line: FormattedCharSequence) = FormattedCharSequence { sink ->
    var last: Style? = null
    var ink = Style.EMPTY
    line.accept { index, style, point ->
        if (style !== last) {
            last = style
            ink = if (style.color == null) style else style.withColor(M_TEXT and 0xffffff)
        }
        sink.accept(index, ink, point)
    }
}

// The core subtends <18% of the short side in radius even at 4× zoom. Keep the GT sheet below it.
internal fun millenniumReportArea(model: WorkbenchArea): WorkbenchArea {
    val width = minOf(model.width, 440)
    val height = minOf(162, model.height / 2 - (minOf(model.width, model.height) + 4) / 5)
    return WorkbenchArea(model.x + (model.width - width) / 2, model.bottom - height, width, height)
}

// Short rows remain still while a long row is panned. Use the same origin for drawing and hover.
internal fun millenniumReportOffset(row: Int, width: Int, pan: Int) = pan.coerceIn(0, (row - width).coerceAtLeast(0))

// The GT panel and the telemetry widget update separately. The former can still have text without a fresh sample.
internal fun millenniumReportHeading(phase: String) = when (phase) {
    "waiting" -> "waiting_report"
    "pending", "unavailable" -> "unsynced_report"
    else -> "report"
}

internal class MillenniumReadings(
    private val machine: MillenniumControllerMachine,
    private val original: ModularUIGuiContainer,
) {
    private var listArea: WorkbenchArea? = null
    private var first = 0
    private var visible = 0
    private var limit = 0

    private var pan = 0
    private var overflow = 0

    private fun text(name: String) = Component.translatable(KEY + name)

    // 外壳已校验原屏幕、菜单和方块实体。切换 GT 子页会重建面板，不能沿用上次的行。
    fun mainPanel(): FancyMachineUIWidget? {
        val ui = original.modularUI
        val root = ui.mainGroup.widgets.singleOrNull { it is FancyMachineUIWidget } as? FancyMachineUIWidget
            ?: return null
        if (root.mainPage !== machine || root.currentPage !== machine || root.currentHomePage !== machine) return null
        return root
    }

    fun report(): List<FormattedCharSequence>? {
        // 只认 GT 原生多方块主页的显示区，避免在附件或其他页中递归误取读数。
        val page = mainPanel()?.pageContainer?.widgets?.singleOrNull() as? WidgetGroup ?: return null
        val display = page.widgets.singleOrNull() as? DraggableScrollableWidgetGroup ?: return null
        val panel = display.widgets.singleOrNull { it is ComponentPanelWidget } as? ComponentPanelWidget
        return panel?.takeUnless { it.isClientSideWidget }?.cacheLines()
    }

    fun reset() {
        first = 0
        pan = 0
        listArea = null
    }

    fun draw(g: GuiGraphics, model: WorkbenchArea, letters: TerminalTypography, phase: String,
             mx: Int, my: Int, reveal: MillenniumMotion.Panel): Component? {
        val font = Minecraft.getInstance().font
        val sheet = reveal.up(millenniumReportArea(model))
        val small = sheet.height < 82
        val body = sheet.inset(if (small) 4 else 8)
        val top = body.y + if (small) 13 else 18
        val gap = font.lineHeight + if (small) 2 else 5
        val lines = report()
        val count = lines?.size ?: 0
        visible = ((body.bottom - top) / gap).coerceAtLeast(1)
        limit = (count - visible).coerceAtLeast(0)
        first = first.coerceIn(0, limit)
        val end = minOf(first + visible, count)
        val height = minOf(sheet.height, top - sheet.y + maxOf(1, end - first) * gap + (if (small) 4 else 8))
        val visibleSheet = sheet.copy(height = height)
        listArea = visibleSheet.copy(height = minOf(visibleSheet.height, (model.bottom - sheet.y).coerceAtLeast(0)))
        overflow = 0
        if (lines != null) for (i in first until end) overflow = maxOf(overflow, font.width(lines[i]) - body.width)
        pan = pan.coerceIn(0, overflow)

        MillenniumGlass.draw(g, visibleSheet, 3, 0f)
        val heading = text(millenniumReportHeading(phase))
        val range = Component.translatable(KEY + "rows", first + 1, end, count)
        val hint = if (overflow > 0) Component.translatable(KEY + "pan", range) else range
        val showRange = count > 0 && (limit > 0 || overflow > 0)
        val rw = if (showRange) minOf(body.width * 2 / 3, letters.width(font, hint, 9, Role.LABEL)) else 0
        val titleWidth = if (showRange) body.width - rw - 4 else body.width
        val shortTitle = letters.ink(g, font, heading, body.x, body.y, titleWidth, 9, M_ACCENT, Role.LABEL)
        val shortHint = showRange && letters.ink(g, font, hint, body.right - rw, body.y, rw, 9, M_MUTED, Role.LABEL)
        var tip: Component? = if (my !in body.y until top) null else when {
            shortTitle && mx in body.x until body.x + titleWidth -> heading
            shortHint && mx in body.right - rw until body.right -> hint
            else -> null
        }
        if (lines.isNullOrEmpty()) {
            val message = text(if (lines == null) "full" else "empty_report")
            val short = letters.ink(g, font, message, body.x, top, body.width, 10, M_MUTED, Role.BODY)
            return if (short && mx in body.x until body.right && my in top until body.bottom) message else tip
        }

        // Keep native glyph order, advances, inline icons and SHOW_TEXT metadata even on oversized rows.
        g.enableScissor(body.x, top, body.right, body.bottom)
        try {
            for (i in first until end) {
                val y = top + (i - first) * gap
                val raw = lines[i]
                val width = font.width(raw)
                val x = body.x - millenniumReportOffset(width, body.width, pan)
                g.drawString(font, millenniumInk(raw), x, y, M_TEXT, !MillenniumGlass.reduceTransparency)
                if (x < body.x) g.fill(body.x, y, body.x + 1, y + font.lineHeight, M_ACCENT)
                if (x + width > body.right) g.fill(body.right - 1, y, body.right, y + font.lineHeight, M_ACCENT)
                if (mx in body.x until body.right && my in y until y + font.lineHeight) {
                    tip = font.splitter.componentStyleAtWidth(raw, mx - x)?.hoverEvent?.getValue(HoverEvent.Action.SHOW_TEXT)
                }
            }
        } finally {
            g.disableScissor()
        }
        return tip
    }

    fun contains(mx: Double, my: Double) = listArea?.contains(mx, my) == true

    fun scroll(mx: Double, my: Double, delta: Double) {
        if (!contains(mx, my) || delta == 0.0) return
        val step = if (delta > 0) -1 else 1
        if (Screen.hasShiftDown()) shift(step) else move(step)
    }

    fun key(key: Int) {
        when (key) {
            InputConstants.KEY_PAGEUP -> move(-visible)
            InputConstants.KEY_PAGEDOWN -> move(visible)
            InputConstants.KEY_LEFT -> shift(-1)
            InputConstants.KEY_RIGHT -> shift(1)
        }
    }

    private fun move(by: Int) {
        first = (first + by).coerceIn(0, limit)
        pan = 0
    }

    private fun shift(direction: Int) {
        val width = listArea?.width ?: return
        pan = (pan + direction * (width / 2)).coerceIn(0, overflow)
    }
}
