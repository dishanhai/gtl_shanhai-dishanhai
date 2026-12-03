package com.dishanhai.gt_shanhai.client.gui.guixu

import com.dishanhai.gt_shanhai.client.gui.guixu.GuixuMaterials.Type
import com.dishanhai.gt_shanhai.client.gui.guixu.GuixuMaterials.TypeStyle
import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuArStatus
import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuArchiveReadouts
import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuArchiveReadouts.text
import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuStatusDisplay
import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuVisionCoreMachine
import com.dishanhai.sh_better_ui.client.api.ShBetterUiApi
import com.dishanhai.sh_better_ui.kernel.api.layout.VerticalScroll
import com.lowdragmc.lowdraglib.gui.widget.Widget
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.network.chat.Component
import net.minecraft.util.FormattedCharSequence

internal class GuixuTelemetryWidget(private val host: GuixuVisionCoreMachine, private val data: GuixuTerminalData,
                                    private val state: ViewState = ViewState()) :
    Widget(0, 0, 100, 94) {
    internal class ViewState {
        var expanded = false
        val scroll = VerticalScroll()
        val summaryScroll = VerticalScroll()
    }

    var expanded: Boolean
        get() = state.expanded
        set(value) { state.expanded = value }
    private val scroll get() = state.scroll
    private val summaryScroll get() = state.summaryScroll
    private var cachedWidth = 0
    private var cachedParameters: GuixuTerminalData.Parameters? = null
    private var lines = emptyList<FormattedCharSequence>()
    private var sampledStatus = longArrayOf()
    private var sampledFormed = false
    private var values = intArrayOf(-1, -1, -1, -1)
    private val changedAt = LongArray(4) { Long.MIN_VALUE }
    private val metricKeys = listOf("local", "remote", "echo", "working").map { text("workbench.metric.$it") }
    private var certification = text("synchronizing")
    private var operation: Component = Component.literal("—")
    private var warning = false

    init { setClientSideWidget() }

    private fun refreshStatus(now: Long) {
        val wire = host.hostArStatus()
        val formed = host.isHostFormedSync
        if (sampledStatus.contentEquals(wire) && sampledFormed == formed) return
        val status = GuixuArStatus.fromWire(wire)
        certification = text(when {
            !status.known() -> "synchronizing"
            host.isHostFormedSync -> "formed"
            else -> "unformed"
        })
        val alert = GuixuStatusDisplay.alert(formed, status)
        warning = alert != null || status.known() && !formed
        operation = if (alert != null) GuixuStatusDisplay.diagnostic(alert, status)
            else GuixuStatusDisplay.operation(formed, status)
        val next = if (status.known() && host.isHostFormedSync)
            intArrayOf(status.localModules(), status.remoteModules(), status.echoModules(), status.activeModules())
            else intArrayOf(-1, -1, -1, -1)
        for (i in next.indices) if (values[i] >= 0 && next[i] != values[i]) changedAt[i] = now
        values = next
        sampledStatus = wire.copyOf()
        sampledFormed = formed
    }

    override fun drawInBackground(g: GuiGraphics, mx: Int, my: Int, ticks: Float) {
        drawAt(g, positionX, positionY, sizeWidth, sizeHeight)
    }

    fun drawAt(g: GuiGraphics, x: Int, y: Int, w: Int, h: Int) {
        GuixuMaterials.draw(g, Type.TELEMETRY, x, y, w, h)
        GuixuMaterials.label(g, text("workbench.telemetry"), x + 6, y + 7, w - 30, TypeStyle.SECTION)
        val clipTop = y + 21
        val bottom = y + h - 3
        if (bottom <= clipTop) return
        g.enableScissor(x + 3, clipTop, x + w - 3, bottom)
        try {
            if (expanded) drawParameters(g, x, clipTop, w, bottom) else drawSummary(g, x, clipTop, w, bottom)
        } finally { g.disableScissor() }
    }

    private fun drawSummary(g: GuiGraphics, x: Int, clipTop: Int, w: Int, bottom: Int) {
        val now = ShBetterUiApi.motion().nowMs()
        refreshStatus(now)
        val available = bottom - clipTop
        val rowH = ((available - 28) / 2).coerceIn(10, 22)
        val gap = 3
        summaryScroll.resize(available.toDouble(), (25 + gap + 2 * rowH).toDouble())
        val top = clipTop - summaryScroll.offset().toInt()
        GuixuMaterials.draw(g, if (warning) Type.WARNING else Type.SMOKED_CRYSTAL, x + 4, top, w - 8, 22)
        GuixuMaterials.label(g, certification, x + 8, top + 2, w - 16)
        GuixuMaterials.label(g, operation, x + 8, top + 12, w - 16, TypeStyle.SUPPORT)
        val cellW = (w - 12) / 2
        for (i in values.indices) {
            val bx = x + 4 + (i % 2) * (cellW + 4)
            val by = top + 24 + i / 2 * (rowH + gap)
            val pulse = if (GuixuMaterials.reduced() || !GuixuMaterials.profile().animatesControls() || changedAt[i] == Long.MIN_VALUE) 0f
                else (1 - (now - changedAt[i]) / 220f).coerceIn(0f, 1f)
            GuixuMaterials.draw(g, Type.SMOKED_CRYSTAL, bx, by, cellW, rowH, pulse, radius = GuixuMaterials.Geometry.MICRO)
            val number = values[i].takeIf { it >= 0 }?.toString() ?: "—"
            val font = Minecraft.getInstance().font
            val numberWidth = font.width("0") * maxOf(2, number.length)
            if (rowH >= 20) {
                GuixuMaterials.label(g, metricKeys[i], bx + 4, by + 2, cellW - 7, TypeStyle.SUPPORT)
                GuixuMaterials.number(g, number, bx + cellW - 4, by + 11)
            } else {
                GuixuMaterials.label(g, metricKeys[i], bx + 3, by + (rowH - 8) / 2, cellW - numberWidth - 8, TypeStyle.SUPPORT)
                GuixuMaterials.number(g, number, bx + cellW - 3, by + (rowH - 8) / 2)
            }
        }
        if (summaryScroll.maxOffset() > 0) GuixuMaterials.draw(g, Type.ACTIVE_CONTROL, x + w - 5,
            clipTop + summaryScroll.thumbTop(available), 2, summaryScroll.thumbHeight(available))
        val parameters = data.parameters ?: return
        val extra = top + 28 + 2 * rowH + 5
        if (bottom - extra < 12) return
        GuixuMaterials.label(g, text("workbench.capacity", parameters.capacity), x + 6, extra, w - 12, TypeStyle.SUPPORT)
        if (bottom - extra < 32 || parameters.mounts < 0) return
        val total = GuixuArchiveReadouts.mountSlots
        GuixuMaterials.label(g, text("workbench.mounts", parameters.mounts, total), x + 6, extra + 14, w - 12, TypeStyle.SUPPORT)
        val track = w - 14
        GuixuMaterials.draw(g, Type.RECESSED_SLOT, x + 6, extra + 25, track, 5)
        GuixuMaterials.draw(g, Type.ACTIVE_CONTROL, x + 6, extra + 25, track * parameters.mounts / total, 5)
    }

    private fun drawParameters(g: GuiGraphics, x: Int, top: Int, w: Int, bottom: Int) {
        val font = Minecraft.getInstance().font
        val parameters = data.parameters
        if (cachedWidth != w || cachedParameters !== parameters) {
            cachedWidth = w
            cachedParameters = parameters
            lines = (parameters?.lines ?: listOf(text("synchronizing"))).flatMap { font.split(it, w - 16) }
        }
        val leading = font.lineHeight + 3
        val track = bottom - top
        scroll.resize(track.toDouble(), (lines.size * leading + 2).toDouble())
        val offset = scroll.offset().toInt()
        for (i in offset / leading until lines.size) {
            val y = top + 2 + i * leading - offset
            if (y >= bottom) break
            g.drawString(font, lines[i], x + 6, y, GuixuMaterials.TEXT, false)
        }
        if (scroll.maxOffset() > 0) {
            val at = top + scroll.thumbTop(track)
            GuixuMaterials.draw(g, Type.ACTIVE_CONTROL, x + w - 6, at, 2, scroll.thumbHeight(track))
        }
    }

    override fun mouseWheelMove(x: Double, y: Double, delta: Double): Boolean {
        if (!isMouseOverElement(x, y)) return false
        return (if (expanded) scroll else summaryScroll).scrollBy(-delta * 22)
    }
}
