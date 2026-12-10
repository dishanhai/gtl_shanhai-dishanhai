package com.dishanhai.gt_shanhai.client.gui.primordial

import com.dishanhai.gt_shanhai.common.machine.primordial.OmegaPrecision
import com.dishanhai.gt_shanhai.common.machine.primordial.PrimordialIdentity.text
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.Button
import net.minecraft.client.gui.components.EditBox
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.CommonComponents
import net.minecraft.network.chat.Component
import java.math.BigInteger

/** Live detail view reads the same subscription as the primary page. */
internal class OmegaDiagnostics(private val parent: Screen?, private val monitor: OmegaMonitor) : Screen(text("page.diagnostics")) {
    private var scroll = 0
    private var maxScroll = 0
    private var format = OmegaPrecision.Mode.SCIENTIFIC
    private var copied = false
    private lateinit var copy: Button
    private lateinit var exact: EditBox
    private var lastReading: OmegaMonitor.Reading? = null
    private var lastFormat: OmegaPrecision.Mode? = null
    private var rows = emptyList<Component>()
    private var chart = IntArray(0)
    private var showTopology = false
    private var selectedPort = Port.WIRELESS
    private var portButtons = emptyList<Button>()
    private lateinit var topologyButton: Button

    private enum class Port(val tag: String) {
        ITEM_IN("itemsIn"), ITEM_OUT("itemsOut"), FLUID_IN("fluidsIn"), FLUID_OUT("fluidsOut"),
        WIRELESS("balance"), MODULES("modules");

        fun label() = text("port.$name")

        fun detail(reading: OmegaMonitor.Reading): Component = when {
            this == WIRELESS -> text(if (!reading.hasBalance) "unknown" else "diagnostics.account_found")
            !reading.data.getBoolean("formed") -> text("unknown")
            else -> text(if (this == MODULES) "port.mounted" else "port.handlers", reading.data.getInt(tag))
        }

        fun connected(reading: OmegaMonitor.Reading) = if (this == WIRELESS) reading.hasBalance
            else reading.data.getBoolean("formed") && reading.data.getInt(tag) > 0
    }

    override fun init() {
        button(width - 66, 6, 60, CommonComponents.GUI_DONE, ::onClose)
        copy = button(8, 26, 106, text("diagnostics.copy")) {
            val value = monitor.current.balance.exact() ?: return@button
            minecraft?.keyboardHandler?.clipboard = value
            copied = true
        }
        formatButton = button(118, 26, 106, text("diagnostics.format.scientific")) {
            format = if (format == OmegaPrecision.Mode.SCIENTIFIC) OmegaPrecision.Mode.ENGINEERING else OmegaPrecision.Mode.SCIENTIFIC
        }
        exact = addRenderableWidget(EditBox(font, 8, 47, width - 16, 15, text("diagnostics.exact")))
        exact.setEditable(false)
        updateExact()
        topologyButton = button(width - 94, 26, 86, text("diagnostics.topology")) { showTopology = !showTopology }
        val nodeWidth = ((width - 54) / 2).coerceAtMost(120)
        portButtons = Port.entries.mapIndexed { index, port ->
            val left = index % 2 == 0
            button(if (left) 8 else width - nodeWidth - 8, 61 + (index / 2) * 24, nodeWidth, port.label()) {
                selectedPort = port
            }
        }
    }

    private var formatButton: Button? = null

    private fun updateExact() {
        val value = monitor.current.balance.exact().orEmpty()
        exact.setMaxLength(value.length.coerceAtLeast(1))
        exact.value = value
        exact.moveCursorToStart()
        exact.setSuggestion(if (value.isEmpty()) monitor.current.balanceLabel().string else null)
    }

    private fun button(x: Int, y: Int, w: Int, label: Component, action: () -> Unit): Button =
        addRenderableWidget(object : Button(x, y, w, 16, label, { action() }, { message -> message.get() }) {
            override fun renderWidget(g: GuiGraphics, mx: Int, my: Int, partialTick: Float) {
                OmegaConsole.surface(g, this.x, this.y, width, height, active && isHoveredOrFocused)
                OmegaConsole.fit(g, message, this.x + 4, this.y + 4, width - 8,
                    if (active) OmegaConsole.GOLD else OmegaSkin.SECONDARY)
            }
        })

    private fun update() {
        val reading = monitor.current
        if (reading === lastReading && format == lastFormat) return
        if (reading.balance != lastReading?.balance || reading.balanceBits != lastReading?.balanceBits) {
            copied = false
            updateExact()
        }
        lastReading = reading
        lastFormat = format
        val tag = reading.data
        rows = buildList {
            add(reading.status.copy().withStyle { it.withColor(OmegaConsole.statusColor(reading.state)) })
            reading.reason?.let(::add)
            if (reading.state == "syncing") return@buildList
            add(text("theoretical"))
            add(text("parallel_live", reading.parallelDisplay))
            add(reading.threads)
            add(text("thread_effective", reading.capacity))
            add(text("grid_draw", reading.power.compact()))
            add(text("grid_supply", reading.supply.compact()))
            add(text("grid_balance", reading.balanceLabel(format, 8)))
            add(text("diagnostics.grid_link", text(if (!reading.hasBalance) "unknown" else "diagnostics.account_found")))
            if (tag.getBoolean("formed")) {
                add(text("items_io", tag.getInt("itemsIn"), tag.getInt("itemsOut")))
                add(text("fluids_io", tag.getInt("fluidsIn"), tag.getInt("fluidsOut")))
                add(text("connected_modules", tag.getInt("modules")))
            }
            add(reading.protocolSummary)
            add(text("diagnostics.batches", tag.getInt("executionBatches"), tag.getInt("waiting"), tag.getLong("done")))
            val tasks = tag.getList("tasks", 10)
            for (i in tasks.indices) {
                val task = tasks.getCompound(i)
                val recipe = task.getString("recipe").ifEmpty { "—" }
                add(text("diagnostics.task", task.getLong("index"), recipe,
                    task.getInt("progress"), task.getInt("duration"), text("diagnostics.task.${task.getString("status")}")))
            }
            if (tag.getInt("executionBatches") > tasks.size) {
                add(text("diagnostics.more_tasks", tag.getInt("executionBatches") - tasks.size))
            }
            add(text("diagnostics.log").withStyle { it.withColor(OmegaConsole.GOLD) })
            addAll(monitor.log().asReversed())
        }
        val power = monitor.history()
        val maximum = power.maxOrNull()?.max(BigInteger.ONE) ?: BigInteger.ONE
        chart = power.map { it.multiply(BigInteger.valueOf(24)).divide(maximum).toInt() }.toIntArray()
    }

    override fun render(g: GuiGraphics, mx: Int, my: Int, partialTick: Float) {
        update()
        copy.active = monitor.current.balance.value() != null
        copy.visible = !showTopology
        exact.visible = !showTopology
        formatButton?.visible = !showTopology
        topologyButton.message = text(if (showTopology) "diagnostics.readings" else "diagnostics.topology")
        portButtons.forEach { it.visible = showTopology }
        copy.message = text(if (copied) "diagnostics.copied" else "diagnostics.copy")
        formatButton?.message = text(if (format == OmegaPrecision.Mode.SCIENTIFIC) "diagnostics.format.scientific" else "diagnostics.format.engineering")
        g.fill(0, 0, width, height, OmegaSkin.FOUNDATION)
        OmegaConsole.fit(g, title, 8, 10, width - 80, OmegaConsole.GOLD)
        if (showTopology) {
            drawTopology(g)
            super.render(g, mx, my, partialTick)
            return
        }
        val content = 67
        val bottom = (height - 7).coerceAtLeast(content + 1)
        val left = 8
        val right = width - 8
        maxScroll = (content + 45 + rows.size * 13 - bottom).coerceAtLeast(0)
        scroll = scroll.coerceIn(0, maxScroll)
        g.enableScissor(left, content, right, bottom)
        try {
            val y = content - scroll
            OmegaConsole.fit(g, text("diagnostics.chart"), left, y + 2, right - left, OmegaSkin.SECONDARY)
            g.fill(left, y + 13, right, y + 40, OmegaSkin.PANEL)
            val available = right - left - 4
            for (i in chart.indices) {
                val x = left + 2 + i * available / chart.size
                val w = (available / chart.size - 1).coerceAtLeast(1)
                g.fill(x, y + 40 - chart[i].coerceAtLeast(1), x + w, y + 40, OmegaSkin.ENERGY)
            }
            rows.forEachIndexed { i, row ->
                val ty = y + 45 + i * 13
                if (ty + 10 >= content && ty < bottom) OmegaConsole.fit(g, row, left, ty, right - left, OmegaConsole.WHITE)
            }
        } finally {
            g.disableScissor()
        }
        super.render(g, mx, my, partialTick)
    }

    private fun drawTopology(g: GuiGraphics) {
        val reading = monitor.current
        val center = width / 2
        g.fill(center, 69, center + 1, 118, OmegaSkin.EDGE)
        for ((index, button) in portButtons.withIndex()) {
            val port = Port.entries[index]
            val side = if (index % 2 == 0) button.x + button.width else button.x
            val y = button.y + 8
            val ink = when {
                !port.connected(reading) -> OmegaSkin.EDGE
                port == selectedPort -> OmegaSkin.ENERGY
                else -> OmegaConsole.GOLD
            }
            g.fill(minOf(side, center), y, maxOf(side, center) + 1, y + 1, ink)
            if (port == selectedPort) g.renderOutline(button.x - 1, button.y - 1, button.width + 2, button.height + 2, ink)
        }
        OmegaConsole.fit(g, reading.status, 8, 46, width - 16, OmegaConsole.statusColor(reading.state))
        OmegaConsole.fit(g, selectedPort.label().append(" · ").append(selectedPort.detail(reading)),
            8, 143, width - 16, OmegaConsole.WHITE)
        reading.reason?.let { OmegaConsole.fit(g, it, 8, 156, width - 16, OmegaSkin.WARNING) }
    }

    override fun mouseScrolled(x: Double, y: Double, delta: Double): Boolean {
        if (showTopology) return super.mouseScrolled(x, y, delta)
        scroll = (scroll - (delta * 26).toInt()).coerceIn(0, maxScroll)
        return true
    }

    override fun onClose() { minecraft?.setScreen(parent) }
    override fun isPauseScreen() = false
}
