package com.dishanhai.gt_shanhai.client.gui.primordial

import com.dishanhai.gt_shanhai.common.machine.primordial.OmegaPrecision
import com.dishanhai.gt_shanhai.common.machine.primordial.PrimordialIdentity.text
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.Button
import net.minecraft.client.gui.components.EditBox
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.CommonComponents
import net.minecraft.network.chat.Component
import net.minecraft.util.FormattedCharSequence
import org.lwjgl.glfw.GLFW
import java.math.BigInteger

/** Read-only views of the open container. No additional subscription or machine action. */
internal class OmegaDiagnostics(parent: Screen?, private val monitor: OmegaMonitor) : OmegaDetail(parent, monitor, text("page.diagnostics")) {
    private enum class Page(val label: String) { LIVE("diagnostics.readings"), HISTORY("deck.history"), PORTS("diagnostics.topology") }
    private data class Row(val content: FormattedCharSequence, val ink: Int)

    private var page = Page.LIVE
    private val offsets = IntArray(Page.entries.size)
    private var scroll: Int
        get() = offsets[page.ordinal]
        set(value) { offsets[page.ordinal] = value.coerceIn(0, maxScroll) }
    private var maxScroll = 0
    private var format = OmegaPrecision.Mode.SCIENTIFIC
    private var copied = false
    private lateinit var copy: Button
    private lateinit var formatButton: Button
    private lateinit var exact: EditBox
    private var lastReading: OmegaMonitor.Reading? = null
    private var lastSampleTick = Long.MIN_VALUE
    private var rows = emptyList<Row>()
    private var samples = emptyList<OmegaMonitor.Sample>()
    private var chart = IntArray(0)
    private var chartLabel: Component = Component.empty()
    private var spanLabel: Component = Component.empty()
    private var hoverIndex = -1
    private var hoverLabel: Component = Component.empty()
    private val portGuide = text("deck.ports")
    private val unformed = text("deck.module_unformed")
    private var selectedPort = Port.WIRELESS
    private var portButtons = emptyList<Button>()
    private var left = 0
    private var right = 0
    private val top = 48
    private val bottom get() = if (page == Page.LIVE) height - 45 else height - 7
    private val stale = text("deck.stale")
    private val balance = text("metric.balance")
    private val sizeLabel = text("deck.balance_size")

    private enum class Port(val tag: String) {
        ITEM_IN("itemsIn"), ITEM_OUT("itemsOut"), FLUID_IN("fluidsIn"), FLUID_OUT("fluidsOut"),
        WIRELESS("balance"), MODULES("modules");

        fun label() = text("port.$name")

        fun detail(reading: OmegaMonitor.Reading): Component = when {
            this == WIRELESS -> text(if (!reading.hasBalance) "unknown" else "diagnostics.account_found")
            !reading.data.getBoolean("formed") || !reading.data.contains(tag) -> text("unknown")
            else -> text(if (this == MODULES) "port.mounted" else "port.handlers", reading.data.getInt(tag))
        }

        fun connected(reading: OmegaMonitor.Reading) = if (this == WIRELESS) reading.hasBalance
            else reading.data.getBoolean("formed") && reading.data.getInt(tag) > 0
    }

    override fun init() {
        left = maxOf(8, (width - 520) / 2)
        right = width - left
        val span = right - left
        button(right - 52, 6, 52, CommonComponents.GUI_DONE, ::onClose)
        Page.entries.forEachIndexed { index, tab ->
            val x = left + span * index / 3
            button(x, 26, left + span * (index + 1) / 3 - x - 1, text(tab.label), {
                if (page != tab) {
                    page = tab
                    refreshVisibility()
                    rebuildRows()
                    OmegaSound.NAVIGATE.play()
                }
            }) { page == tab }
        }
        copy = button(left, height - 39, 116, text("diagnostics.copy"), {
            val value = monitor.current.balance.exact() ?: return@button
            minecraft?.keyboardHandler?.clipboard = value
            copied = true
            copy.message = text("diagnostics.copied")
        })
        formatButton = button(left + 120, height - 39, 110, text("diagnostics.format.scientific"), {
            format = if (format == OmegaPrecision.Mode.SCIENTIFIC) OmegaPrecision.Mode.ENGINEERING else OmegaPrecision.Mode.SCIENTIFIC
            refreshFormat()
            rebuildRows()
        })
        exact = addRenderableWidget(EditBox(font, left + 69, height - 20, span - 70, 14, text("diagnostics.exact")))
        exact.setEditable(false)
        val nodeWidth = minOf(120, (span - 42) / 2)
        portButtons = Port.entries.mapIndexed { index, port ->
            button(if (index % 2 == 0) left else right - nodeWidth, 65 + (index / 2) * 26, nodeWidth, port.label(),
                { selectedPort = port }) { port == selectedPort }
        }
        refreshVisibility()
        refreshFormat()
        updateExact()
        updateChart()
        rebuildRows()
        lastReading = monitor.current
    }

    private fun refreshVisibility() {
        copy.visible = page == Page.LIVE
        exact.visible = page == Page.LIVE
        formatButton.visible = page == Page.LIVE
        portButtons.forEach { it.visible = page == Page.PORTS }
    }

    private fun refreshFormat() {
        formatButton.message = text(if (format == OmegaPrecision.Mode.SCIENTIFIC) "diagnostics.format.scientific" else "diagnostics.format.engineering")
    }

    private fun updateExact() {
        val value = monitor.current.balance.exact().orEmpty()
        copy.active = value.isNotEmpty()
        copy.message = text(if (copied) "diagnostics.copied" else "diagnostics.copy")
        exact.setMaxLength(value.length.coerceAtLeast(1))
        exact.value = value
        exact.moveCursorToStart()
        exact.setSuggestion(if (value.isEmpty()) monitor.current.balanceLabel().string else null)
    }

    private fun button(x: Int, y: Int, w: Int, label: Component, action: () -> Unit, selected: () -> Boolean = { false }): Button =
        addRenderableWidget(object : Button(x, y, w, 16, label, { action() }, { message -> message.get() }) {
            override fun renderWidget(g: GuiGraphics, mx: Int, my: Int, partialTick: Float) {
                val marked = selected()
                OmegaConsole.surface(g, this.x, this.y, width, height, active && (isHoveredOrFocused || marked))
                if (marked) g.fill(this.x, this.y + height - 2, this.x + width, this.y + height, OmegaConsole.GOLD)
                OmegaConsole.fit(g, message, this.x + 4, this.y + 4, width - 8,
                    if (!active) OmegaSkin.SECONDARY else if (marked) OmegaConsole.WHITE else OmegaConsole.GOLD)
            }
        })

    private fun update() {
        val reading = monitor.current
        val changed = reading !== lastReading
        if (changed && (reading.balance != lastReading?.balance || reading.balanceBits != lastReading?.balanceBits)) {
            copied = false
            updateExact()
        }
        copy.active = !monitor.stale && reading.balance.value() != null
        if (page == Page.HISTORY && lastSampleTick != monitor.lastSampleTick) updateChart()
        if (changed) rebuildRows()
        lastReading = reading
    }

    private fun rebuildRows() {
        val reading = monitor.current
        val tag = reading.data
        rows = buildList {
            fun line(content: Component, ink: Int = OmegaConsole.WHITE) {
                font.split(content, right - left - 8).forEach { add(Row(it, ink)) }
            }
            if (page == Page.HISTORY) {
                line(text("diagnostics.log"), OmegaConsole.GOLD)
                val events = monitor.log()
                if (events.isEmpty()) line(text("deck.no_events"), OmegaSkin.SECONDARY)
                for (event in events.asReversed()) line(event)
                return@buildList
            }
            if (page == Page.PORTS || reading.state == "syncing") return@buildList
            if (reading.state == "unformed") line(text("deck.form"), OmegaSkin.WARNING)
            reading.reason?.let { line(it, OmegaSkin.WARNING) }
            if (reading.blocked.isNotEmpty()) line(reading.blockers, OmegaSkin.CRITICAL)
            if (reading.active.isNotEmpty()) line(reading.advancing, OmegaSkin.ENERGY)
            line(reading.protocolSummary)
            line(text("deck.dispatch"), OmegaConsole.GOLD)
            line(text("parallel_live", reading.parallelDisplay))
            line(reading.threads)
            line(text("thread_effective", reading.capacity))
            line(text("deck.batches", tag.getInt("executionBatches"), tag.getInt("waiting"), tag.getLong("done")))
            val tasks = tag.getList("tasks", 10)
            if (!tasks.isEmpty()) line(text("deck.task_status"), OmegaSkin.SECONDARY)
            for (i in tasks.indices) {
                val task = tasks.getCompound(i)
                val recipe = task.getString("recipe").ifEmpty { "—" }
                line(text("diagnostics.task", task.getLong("index"), recipe,
                    task.getInt("progress"), task.getInt("duration"), text("diagnostics.task.${task.getString("status")}")))
                line(text("deck.task_detail", task.getLong("reserved"), task.getInt("mergedBatches"),
                    task.getInt("remainingTicks")), OmegaSkin.SECONDARY)
                task.getString("reason").takeIf(String::isNotEmpty)?.let(Component.Serializer::fromJson)
                    ?.let { line(it, OmegaSkin.WARNING) }
                val sources = task.getList("recipes", 10)
                for (source in 1 until sources.size) {
                    line(text("deck.source", sources.getCompound(source).getString("recipeId")), OmegaSkin.SECONDARY)
                }
                if (task.getInt("moreRecipes") > 0) line(text("deck.more", task.getInt("moreRecipes")), OmegaSkin.SECONDARY)
            }
            if (tag.getInt("executionBatches") > tasks.size) {
                line(text("diagnostics.more_tasks", tag.getInt("executionBatches") - tasks.size))
            }
            line(text("deck.energy"), OmegaConsole.GOLD)
            line(text("grid_draw", reading.power.compact()))
            line(text("grid_supply", reading.supply.compact()))
            if (tag.contains("energyFactor") && tag.contains("timeFactor")) {
                line(text("deck.factors", tag.getDouble("energyFactor"), tag.getDouble("timeFactor")))
            }
            if (reading.balanceBits > 0) line(reading.balanceLabel())
            else line(text("grid_balance", reading.balanceLabel(format, 8)))
            line(text("diagnostics.grid_link", text(if (!reading.hasBalance) "unknown" else "diagnostics.account_found")))
            if (tag.getBoolean("formed")) {
                line(text("items_io", tag.getInt("itemsIn"), tag.getInt("itemsOut")))
                line(text("fluids_io", tag.getInt("fluidsIn"), tag.getInt("fluidsOut")))
                line(text("connected_modules", tag.getInt("modules")))
            }
            line(text("theoretical"), OmegaSkin.SECONDARY)
        }
        maxScroll = maxOf(0, top + (if (page == Page.HISTORY) 62 else 0) + rows.size * 13 - bottom)
        scroll = scroll
    }

    private fun updateChart() {
        samples = monitor.history()
        lastSampleTick = monitor.lastSampleTick
        hoverIndex = -1
        spanLabel = if (samples.isEmpty()) Component.empty()
            else text("deck.span", samples.first().tick, samples.last().tick)
        val peak = samples.maxOfOrNull { it.draw } ?: BigInteger.ZERO
        chart = IntArray(samples.size) { OmegaDeck.bar(samples[it].draw, peak, 29) }
        chartLabel = if (samples.isEmpty()) text("deck.no_samples") else
            text("deck.samples", samples.size, OmegaPrecision(OmegaPrecision.Kind.FINITE, peak).compact())
    }

    override fun render(g: GuiGraphics, mx: Int, my: Int, partialTick: Float) {
        update()
        val reading = monitor.current
        g.fill(0, 0, width, height, OmegaSkin.FOUNDATION)
        OmegaConsole.fit(g, title, left, 10, 98, OmegaConsole.GOLD)
        OmegaConsole.fit(g, if (monitor.stale) stale else reading.status, left + 102, 10, right - left - 159,
            if (monitor.stale) OmegaSkin.WARNING else OmegaConsole.statusColor(reading.state))
        when (page) {
            Page.PORTS -> drawTopology(g)
            Page.LIVE, Page.HISTORY -> {
                g.enableScissor(left, top, right, bottom)
                try {
                    var y = top - scroll
                    if (page == Page.HISTORY) {
                        drawChart(g, y, mx, my)
                        y += 62
                    }
                    // Do not reveal half a line underneath the tab strip or balance controls.
                    val first = maxOf(0, (top - y + 12) / 13)
                    val end = minOf(rows.size, (bottom - y - font.lineHeight) / 13 + 1)
                    for (index in first until end) {
                        val row = rows[index]
                        g.drawString(font, row.content, left, y + index * 13, row.ink, false)
                    }
                } finally {
                    g.disableScissor()
                }
                if (maxScroll > 0) {
                    val track = bottom - top
                    val thumb = maxOf(8, track * track / (track + maxScroll))
                    val y = top + scroll * (track - thumb) / maxScroll
                    g.fill(right - 2, top, right, bottom, OmegaSkin.PANEL)
                    g.fill(right - 2, y, right, y + thumb, OmegaConsole.GOLD)
                }
                if (page == Page.LIVE) {
                    g.fill(left, bottom + 1, right, bottom + 2, OmegaSkin.EDGE)
                    OmegaConsole.fit(g, if (reading.balanceBits > 0) sizeLabel else balance, left, height - 17, 65, OmegaConsole.GOLD)
                }
            }
        }
        super.render(g, mx, my, partialTick)
    }

    private fun drawChart(g: GuiGraphics, y: Int, mx: Int, my: Int) {
        if (y + 61 <= top) return
        val available = right - left - 8
        g.fill(left, y + 14, left + available, y + 47, OmegaSkin.PANEL)
        g.fill(left, y + 46, left + available, y + 47, OmegaSkin.EDGE)
        var hint = chartLabel
        OmegaConsole.fit(g, spanLabel, left, y + 51, available, OmegaSkin.SECONDARY)
        // Fixed slots progress from right to left as real samples arrive; zero has no bar.
        for (i in chart.indices) {
            val slot = 60 - chart.size + i
            val x = left + slot * available / 60
            val next = left + (slot + 1) * available / 60
            val highlighted = mx in x until next && my in maxOf(top, y + 14) until y + 47
            if (highlighted) {
                g.fill(x, y + 14, next - 1, y + 46, OmegaSkin.EDGE)
                if (i != hoverIndex) {
                    hoverIndex = i
                    val sample = samples[i]
                    hoverLabel = text("deck.sample", sample.tick, OmegaPrecision(OmegaPrecision.Kind.FINITE, sample.draw).compact(10))
                }
                hint = hoverLabel
            }
            g.fill(x, y + 46, next - 1, y + 47, if (highlighted) OmegaConsole.GOLD else OmegaSkin.SECONDARY)
            if (chart[i] > 0) g.fill(x, y + 46 - chart[i], next - 1, y + 46,
                if (highlighted) OmegaConsole.GOLD else OmegaSkin.ENERGY)
        }
        OmegaConsole.fit(g, hint, left, y + 1, available, OmegaConsole.WHITE)
    }

    private fun drawTopology(g: GuiGraphics) {
        val reading = monitor.current
        val center = width / 2
        g.fill(center, 73, center + 1, 126, OmegaSkin.EDGE)
        for ((index, button) in portButtons.withIndex()) {
            val port = Port.entries[index]
            val side = if (index % 2 == 0) button.x + button.width else button.x
            val y = button.y + 8
            val ink = when {
                !port.connected(reading) -> OmegaSkin.EDGE
                port == selectedPort -> OmegaSkin.ENERGY
                else -> OmegaConsole.GOLD
            }
            g.fill(minOf(side, center), y, maxOf(side, center), y + 1, ink)
        }
        OmegaConsole.fit(g, portGuide, left, 48, right - left, OmegaSkin.SECONDARY)
        OmegaConsole.fit(g, selectedPort.label().append(" · ").append(selectedPort.detail(reading)),
            left, 144, right - left, OmegaConsole.WHITE)
        val message = if (reading.state == "unformed") unformed else reading.reason
        message?.let { g.drawWordWrap(font, it, left, 160, right - left, OmegaSkin.WARNING) }
    }

    override fun mouseScrolled(x: Double, y: Double, delta: Double): Boolean {
        if (page == Page.PORTS) return super.mouseScrolled(x, y, delta)
        scroll -= (delta * 26).toInt()
        return true
    }

    override fun keyPressed(keyCode: Int, scanCode: Int, modifiers: Int): Boolean {
        if (page != Page.PORTS && !exact.isFocused) {
            when (keyCode) {
                GLFW.GLFW_KEY_PAGE_UP -> scroll -= bottom - top - 13
                GLFW.GLFW_KEY_PAGE_DOWN -> scroll += bottom - top - 13
                GLFW.GLFW_KEY_HOME -> scroll = 0
                GLFW.GLFW_KEY_END -> scroll = maxScroll
                else -> return super.keyPressed(keyCode, scanCode, modifiers)
            }
            return true
        }
        return super.keyPressed(keyCode, scanCode, modifiers)
    }
}
