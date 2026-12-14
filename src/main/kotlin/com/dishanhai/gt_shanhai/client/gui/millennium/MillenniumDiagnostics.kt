package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalTypography
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalTypography.Role
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumControllerMachine
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumGeometry.SWEEP_RADIUS
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTelemetry.Snapshot
import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea
import com.mojang.blaze3d.platform.InputConstants
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.contents.TranslatableContents

private const val KEY = "gt_shanhai.millennium.ui.diagnostics."

// Looking at the front, as in MillenniumControlPanel: KLM / N~O / PQP.
internal val millenniumPorts = listOf(
    "input_bus", "dynamo", "output_bus",
    "fuel_hatch", "stars", "product_hatch",
    "transmitter", "reagent_hatch", "transmitter"
)

// The controller checks this limit while advancing a paid recipe, not when exporting its final products.
internal fun Snapshot.millenniumPowerShortfall(): Boolean {
    val batch = job() ?: return false
    return formed() && enabled() && phase() != "pending" && maxVoltage() >= 0 &&
        batch.progress() >= 0 && batch.progress() < batch.duration() && batch.eut() > maxVoltage()
}

// RecipeResult keys from GTL, not translated strings. A failed lookup is not a diagnosis of missing inputs.
private fun Component.isRecipeFailure() = when ((contents as? TranslatableContents)?.key) {
    "gtceu.recipe.fail.Input", "gtceu.recipe.fail.Output", "gtceu.recipe.fail.voltage.tier",
    "gtceu.recipe.fail.no.enough.eu.out" -> true
    else -> false
}

internal fun Snapshot.millenniumReportedFailure(): Component? {
    if (!formed() || !enabled() || (phase() != "idle" && phase() != "waiting")) return null
    // Telemetry appends each source as a plain copy. Do not scan hover text, arguments or nested advice.
    val message = reason() ?: return null
    return if (message.isRecipeFailure()) message else message.siblings.firstOrNull { it.isRecipeFailure() }
}

// GT's reason also includes advisory tooltip text. A hint alone must never be promoted to a machine fault.
internal fun Snapshot.millenniumAttention(): String? = when {
    unloaded() -> "unloaded"
    !formed() -> if (failedPos() == null) "unformed" else "failed_at"
    millenniumPowerShortfall() -> "power_low"
    phase() == "waiting" -> "waiting"
    else -> null
}

internal fun millenniumDiagnosis(y: Int, low: Int, high: Int, formed: Boolean, enabled: Boolean) = when {
    low > high -> "shallow"
    y !in low..high -> "height"
    !formed -> "unformed"
    !enabled -> "stopped"
    else -> "formed"
}

/** A placement guide, not a second pattern check. Only the server knows which chunks and ports matched. */
internal class MillenniumDiagnostics(private val machine: MillenniumControllerMachine) {
    private val labels = millenniumPorts.map { Component.translatable(KEY + it) }
    private val blocks = millenniumPorts.map { Component.translatable("block.gt_shanhai.millennium_" + it) }
    private val panel = Component.translatable(KEY + "panel")
    private val shared = Component.translatable(KEY + "shared", MillenniumControllerMachine.CWU_PER_TICK)

    private val scrollHint = Component.translatable(KEY + "scroll")
    private var viewport: WorkbenchArea? = null
    private var offset = 0
    private var limit = 0

    fun reset() {
        viewport = null
        offset = 0
        limit = 0
    }

    fun scroll(mx: Double, my: Double, delta: Double) {
        if (viewport?.contains(mx, my) != true || delta == 0.0) return
        offset = (offset + if (delta > 0) -14 else 14).coerceIn(0, limit)
    }

    fun key(key: Int) {
        val step = (viewport?.height ?: return) - 14
        when (key) {
            InputConstants.KEY_PAGEUP -> offset = (offset - step).coerceAtLeast(0)
            InputConstants.KEY_PAGEDOWN -> offset = (offset + step).coerceAtMost(limit)
        }
    }

    fun draw(g: GuiGraphics, area: WorkbenchArea, letters: TerminalTypography, mx: Int, my: Int): Component? {
        val client = Minecraft.getInstance()
        val font = client.font
        val level = machine.level
        val compact = area.width < 500 || area.height < 210
        val pad = if (compact) 6 else 12
        val width = minOf(area.width, 560)
        val w = width - 2 * pad
        val x = area.x + (area.width - width) / 2 + pad
        if (level == null || level !== client.level || machine.isInValid) {
            reset()
            val message = Component.translatable(KEY + "offline")
            val card = WorkbenchArea(x - pad, area.y, width, 2 * pad + 12)
            card.glass(g, dense = true)
            val short = letters.draw(g, font, message, x, area.y + pad, w, 12, M_ERROR, Role.ALERT)
            return if (short && card.contains(mx.toDouble(), my.toDouble())) message else null
        }

        val y = machine.pos.y
        val low = level.minBuildHeight + SWEEP_RADIUS
        val high = level.maxBuildHeight - 1 - SWEEP_RADIUS
        val state = millenniumDiagnosis(y, low, high, machine.isFormed, machine.isShowEnabled)
        val title = when (state) {
            "formed", "unformed" -> Component.translatable("gt_shanhai.engineering.probe.structure." + state)
            else -> Component.translatable(KEY + state)
        }
        val color = when (state) {
            "height", "shallow" -> M_ERROR
            "formed", "stopped" -> M_TITLE
            else -> M_WARN
        }
        val range = if (low <= high) Component.translatable(KEY + "range", y, low, high) else null
        val em = if (compact) 10 else 11
        val titleEm = if (compact) 13 else 16
        val rangeWidth = if (range == null) 0 else minOf(w, letters.width(font, range, em, Role.BODY))
        val stackRange = range != null && letters.width(font, title, titleEm, Role.TITLE) + 8 + rangeWidth > w
        val heading = titleEm + pad + if (stackRange) em + 4 else 0
        val hint = letters.wrap(font, Component.translatable(KEY + state + "_hint"), w)
        val sharedWidth = letters.width(font, shared, em, Role.BODY)
        val stack = letters.width(font, panel, em, Role.ACTION) + 8 + sharedWidth > w
        val sharedRows = if (stack) letters.wrap(font, shared, w) else emptyList()
        val line = if (compact) 22 else 40
        val divider = hint.size * 14 + pad
        val caption = divider + pad + 1
        val grid = caption + em + pad + sharedRows.size * 14
        val content = grid + 3 * line
        val height = minOf(area.height, heading + content + 2 * pad)
        val card = WorkbenchArea(x - pad, area.y + (area.height - height) / 3, width, height)
        val top = card.y + pad
        val body = WorkbenchArea(card.x, top + heading, width, height - 2 * pad - heading)
        viewport = body
        limit = (content - body.height).coerceAtLeast(0)
        offset = offset.coerceIn(0, limit)
        val hover = body.contains(mx.toDouble(), my.toDouble())
        var tip: Component? = null

        fun label(value: Component, left: Int, row: Int, room: Int, size: Int, role: Role, ink: Int,
                  visible: Boolean = true) {
            if (letters.draw(g, font, value, left, row, room, size, ink, role)
                && visible && mx in left until left + room && my in row until row + size) tip = value
        }

        card.glass(g, dense = true)
        label(title, x, top, if (stackRange || range == null) w else w - rangeWidth - 8, titleEm, Role.TITLE, color)
        if (range != null) {
            val base = top + if (stackRange) titleEm + 4 else (titleEm - em) / 2
            label(range, x + w - rangeWidth, base, rangeWidth, em, Role.BODY, M_MUTED)
        }

        // The diagnosis stays visible. The guide and port hover targets use exactly the same scroll origin.
        val origin = body.y - offset
        g.enableScissor(x, body.y, x + w, body.bottom)
        try {
            for (i in hint.indices) letters.row(g, font, hint[i], x, origin + 14 * i, M_TEXT)
            g.fill(x, origin + divider, x + w, origin + divider + 1, M_LINE)
            val row = origin + caption
            label(panel, x, row, if (stack) w else w - sharedWidth - 8, em, Role.ACTION, M_ACCENT, hover)
            if (stack) {
                for (i in sharedRows.indices) letters.row(g, font, sharedRows[i], x, row + em + 4 + i * 14, M_MUTED)
            } else label(shared, x + w - sharedWidth, row, sharedWidth, em, Role.BODY, M_MUTED, hover)

            for (i in labels.indices) {
                val col = i % 3
                val x0 = x + col * w / 3
                val x1 = x + (col + 1) * w / 3
                val y0 = origin + grid + (i / 3) * line
                val y1 = y0 + line
                val hot = hover && mx in x0 until x1 && my in y0 until y1
                if (i == 4 || hot) g.fill(x0, y0, x1, y1, if (hot) 0x2ac6c1ff else 0x16c6c1ff)
                if (col > 0) g.fill(x0, y0, x0 + 1, y1, M_LINE)
                if (i >= 3) g.fill(x0, y0, x1, y0 + 1, M_LINE)
                val room = x1 - x0 - 6
                val inset = (room - letters.width(font, labels[i], em, Role.BODY)).coerceAtLeast(0) / 2
                letters.draw(g, font, labels[i], x0 + 3 + inset, y0 + (line - em) / 2, room - inset,
                    em, if (i == 4 || hot) M_TITLE else M_TEXT, Role.BODY)
                if (hot) tip = blocks[i]
            }
        } finally {
            g.disableScissor()
        }
        if (limit > 0) {
            val thumb = maxOf(8, body.height * body.height / content)
            val left = x + w + 2
            val start = body.y + (body.height - thumb) * offset / limit
            g.fill(left, body.y, left + 2, body.bottom, M_LINE)
            g.fill(left, start, left + 2, start + thumb, M_ACCENT)
            if (hover && mx >= x + w) tip = scrollHint
        }
        return tip
    }
}
