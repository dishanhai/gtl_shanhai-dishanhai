package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalActionStyle
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalTypography
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalTypography.Role
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTelemetry.Snapshot
import com.dishanhai.gt_shanhai.common.machine.millennium.PulseLedger
import com.dishanhai.gt_shanhai.common.machine.millennium.PulseMining
import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea
import com.mojang.blaze3d.systems.RenderSystem
import net.minecraft.Util
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.network.chat.Component
import org.lwjgl.glfw.GLFW.*
import org.lwjgl.opengl.GL11.GL_DEPTH_BUFFER_BIT

/** Full-screen view on the controller menu. Only the menu may publish balances or accept commands. */
internal class MillenniumMiningDesk(
    private val letters: TerminalTypography, private val actions: MillenniumActions, private val back: () -> Unit
) {
    private val dock = MillenniumDock()
    private val plan = MillenniumMiningPlan()
    private var tab = MiningTab.RUN
    private var chart = -1
    private var product = 0
    private var guide = -1
    private var lastGuide = 0
    private var pressedKey = -1
    private var focusedMessage: Component? = null
    private var cover: WorkbenchArea? = null
    private var announced = ""
    private var rendered: Snapshot? = null
    private var cached: MillenniumMiningPage? = null
    private var entries = emptyMap<String, MiningEntry>()
    private var feedback = ""
    private var blocked = false
    private lateinit var layout: MillenniumMiningLayout
    private lateinit var frameLayout: MillenniumLayout

    var visible = false
        private set

    fun open() {
        visible = true
        tab = MiningTab.RUN
        chart = -1
        product = 0
        interrupt()
        say(pulseText("mining"))
    }

    fun leave() {
        visible = false
        interrupt()
        rendered = null
        entries = emptyMap()
    }

    fun interrupt() {
        pressedKey = -1
        plan.cancel()
        guide = -1
        resetTargets()
    }

    private fun resetTargets() {
        dock.cancel()
        focusedMessage = null
        cached = null
    }

    private fun change(next: MiningTab) {
        if (guide >= 0 || plan.review != null || tab == next) return
        tab = next
        resetTargets()
        say(pulseText(next.key))
    }

    private fun dismiss() {
        when {
            guide >= 0 -> guide = -1
            plan.review != null -> plan.cancel()
            else -> return back()
        }
        resetTargets()
    }

    private fun say(message: Component) = Minecraft.getInstance().narrator.sayNow(message)

    private fun submit(order: MiningOrder, confirm: Boolean) {
        val live = actions.snapshot ?: return
        if (!visible || guide >= 0 || actions.stale || actions.pending || !order.allowed(live)) return
        plan.act(order, confirm, live.tick(), Util.getMillis(), actions::submitMining)
        resetTargets()
    }

    fun press(x: Double, y: Double, button: Int) {
        if (button != GLFW_MOUSE_BUTTON_LEFT || pressedKey != -1) return
        focusedMessage = null
        dock.press(x, y)
    }

    fun release(x: Double, y: Double, button: Int) {
        if (button == GLFW_MOUSE_BUTTON_LEFT) dock.release(x, y)
    }

    fun drag(x: Double, y: Double) = dock.drag(x, y)

    private fun page(delta: Int) {
        if (guide < 0) return
        guide = (guide + delta).coerceIn(0, lastGuide)
        resetTargets()
    }

    fun scroll(x: Double, y: Double, delta: Double) {
        if (!delta.isFinite() || delta == 0.0 || dock.captured || !::layout.isInitialized) return
        if (guide >= 0 && layout.guide.contains(x, y)) page(if (delta < 0) 1 else -1)
    }

    fun key(key: Int, modifiers: Int) {
        if (pressedKey != -1 || dock.captured) return
        when (key) {
            GLFW_KEY_ESCAPE -> dismiss()
            GLFW_KEY_TAB -> {
                val reverse = modifiers and GLFW_MOD_SHIFT != 0
                focusedMessage = dock.step(reverse) ?: dock.step(reverse)
                focusedMessage?.let(::say)
            }
            GLFW_KEY_ENTER, GLFW_KEY_KP_ENTER, GLFW_KEY_SPACE -> {
                pressedKey = key
                dock.activate()
            }
            GLFW_KEY_LEFT, GLFW_KEY_RIGHT, GLFW_KEY_UP, GLFW_KEY_DOWN -> {
                val reverse = key == GLFW_KEY_LEFT || key == GLFW_KEY_UP
                if (guide >= 0) page(if (reverse) -1 else 1)
                else if (plan.review == null && tab == MiningTab.ATLAS && ::layout.isInitialized && chart >= 0) {
                    val step = if (key == GLFW_KEY_LEFT || key == GLFW_KEY_RIGHT) 1 else layout.columns
                    selectChart((chart + if (reverse) -step else step).coerceIn(0, PulseLedger.CHARTS - 1))
                } else {
                    focusedMessage = dock.step(reverse) ?: dock.step(reverse)
                    focusedMessage?.let(::say)
                }
            }
            GLFW_KEY_PAGE_DOWN -> page(1)
            GLFW_KEY_PAGE_UP -> page(-1)
            in GLFW_KEY_1..GLFW_KEY_3 -> change(MiningTab.entries[key - GLFW_KEY_1])
        }
    }

    fun keyUp(key: Int) {
        if (key == pressedKey) pressedKey = -1
    }

    private fun selectChart(index: Int) {
        chart = index
        resetTargets()
        entries["pulse.chart:$index"]?.let { say(pair(it.name, it.value)) }
    }

    private fun pair(a: Component, b: Component) = pulseText("cost", a, b)

    private fun display(sample: Snapshot, now: Long): MillenniumMiningPage {
        plan.update(sample.mining(), sample.canControl() && sample.research().access() == "write", sample.tick(), now)
        val state = if (plan.showFeedback(now)) plan.feedback else ""
        val busy = actions.stale || actions.pending
        val page = cached
        if (page != null && rendered === sample && feedback == state && blocked == busy) return page
        rendered = sample
        feedback = state
        blocked = busy
        val model = MillenniumMiningPage(sample, plan, busy, now, ::submit)
        entries = model.rows(tab != MiningTab.RUN).associateBy { it.key }
        cached = model
        return model
    }

    fun draw(g: GuiGraphics, width: Int, height: Int, notice: WorkbenchArea?, mx: Int, my: Int, suspended: Boolean) {
        if (!::layout.isInitialized || width != layout.width || height != layout.height) {
            layout = MillenniumMiningLayout(width, height)
            frameLayout = MillenniumLayout(width, height)
            resetTargets()
        }
        if (cover != notice) { cover = notice; resetTargets() }
        val now = Util.getMillis()
        val sample = actions.snapshot
        val model = sample?.let { display(it, now) }
        val readOnly = sample?.research()?.access() != "write"
        val waiting = sample == null || actions.stale || sample.unloaded() ||
            sample.mining().getString("Status").isEmpty() || !sample.mining().contains("Balance")
        if (readOnly || waiting) {
            plan.cancel()
            guide = -1
            chart = -1
            cached = null
        }
        val modal = guide >= 0 || plan.review != null
        val active = if (suspended) null else dock
        val main = MillenniumBenchFrame(frameLayout, g, letters, mx, my, active.takeUnless { modal })
        dock.begin()
        MillenniumGlass.begin(mx, my)
        // Render.Post inherits JEI item depth from the native menu. Own one full-screen pass,
        // with confirmations on a separate plane above the controls and their glyphs.
        g.flush()
        RenderSystem.depthMask(true)
        RenderSystem.clear(GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX)
        g.pose().pushPose()
        try {
            g.pose().translate(0f, 0f, 800f)
            paint(main, sample, model, waiting, readOnly, now, active)
            if (suspended) {
                g.flush()
                g.pose().translate(0f, 0f, 32f)
                g.fill(0, 0, width, height, 0x8906121f.toInt())
            }
            g.flush()
        } finally {
            g.pose().popPose()
        }
        dock.finish()
        val narration = if (plan.review != null) "review" else feedback
        if (!suspended && narration != announced) {
            announced = narration
            if (narration == "review") entries[plan.review?.key]?.let { say(pair(it.name, it.extra.first())) }
            else if (narration.isNotBlank()) say(pulseText("receipt.$narration"))
        }
    }

    private fun paint(main: MillenniumBenchFrame, sample: Snapshot?, model: MillenniumMiningPage?,
                      waiting: Boolean, readOnly: Boolean, now: Long, active: MillenniumDock?) {
        val g = main.g
        val width = layout.width
        val height = layout.height
        MillenniumMiningArt.backdrop(g, width, height)
        main.chrome()
        if (sample == null || model == null || waiting || readOnly) {
            val message = when {
                sample == null -> pulseText("not_ready")
                actions.stale -> techText("stale")
                readOnly -> pulseText("private")
                else -> pulseText("not_ready")
            }
            layout.body.plate(g, BED)
            main.text(layout.body.inset(12), message, M_MUTED, 11, center = true)
        } else {
            layout.map.plate(g, if (MillenniumGlass.reduceTransparency) BED else 0xb50a1526.toInt(), BORDER)
            layout.panel.plate(g, BED, BORDER)
            when (tab) {
                MiningTab.RUN -> main.control(sample, model, now)
                MiningTab.ATLAS -> main.atlas(sample)
                MiningTab.STORE -> main.store()
            }
            main.footer(sample, model)
            if (guide >= 0 || plan.review != null) {
                g.flush()
                g.pose().translate(0f, 0f, 32f)
                g.fill(0, 0, width, height, 0xbe030911.toInt())
                val sheet = MillenniumBenchFrame(frameLayout, g, letters, main.mx, main.my, active)
                if (guide >= 0) sheet.guide(sample)
                else sheet.confirm(sample)
            }
        }
    }

    private fun MillenniumBenchFrame.bind(box: WorkbenchArea, id: String, caption: Component, selected: Boolean = false,
            primary: Boolean = false, help: Component? = null, enabled: Boolean = true, run: () -> Unit): Int {
        val descriptor = help?.let { pair(caption, it) } ?: caption
        if (cover?.overlaps(box) != true)
            dock?.bind(box, MillenniumDockAction("mine:$id", descriptor, if (enabled) run else null))
        val pressed = dock?.down(box) == true
        val hover = hot(box)
        if (primary && enabled) box.primary(g, hover, pressed)
        else box.control(g, hover && enabled, pressed, selected)
        if (dock?.focused(box) == true)
            TerminalActionStyle.focus(g, box.x, box.y, box.width, box.height, 4f)
        if (hover) hint = help ?: caption
        return when {
            primary && enabled -> M_SURFACE
            selected -> M_GOLD
            !enabled -> M_MUTED
            hover -> M_TITLE
            else -> M_TEXT
        }
    }

    private fun MillenniumBenchFrame.button(box: WorkbenchArea, id: String, title: Component,
            selected: Boolean = false, primary: Boolean = false, help: Component? = null, action: (() -> Unit)?) {
        val color = bind(box, id, title, selected, primary, help, action != null) { action?.invoke() }
        text(box.inset(1), title, color, if (layout.small) 9 else 11, Role.ACTION, center = true)
    }

    private fun MillenniumBenchFrame.command(box: WorkbenchArea, e: MiningEntry, caption: Component? = null,
            selected: Boolean = false, primary: Boolean = false) {
        val order = e.miningOrder
        val id = if (plan.review != null && plan.review == order) "confirm" else e.key
        val title = caption ?: e.action?.first ?: e.disabledLabel ?: e.value
        val help = when {
            e.denied != null -> e.denied
            order?.action == "limit" -> pair(e.name, e.value)
            else -> e.extra.firstOrNull()
        }
        button(box, "$id:${order?.action}:${order?.value}:${order?.revision}", title, selected, primary, help, e.action?.second)
    }

    private fun MillenniumBenchFrame.chrome() {
        val a = layout
        val title = a.name
        val side = if (a.narrow) 0 else if (a.small) 19 else 26
        if (side > 0) benchGlyph(g, "millennium/orbit", title.copy(width = side), side - 2, M_GOLD)
        text(title.copy(x = title.x + side + 3, width = title.width - side - 3),
            pulseText("mining"), M_TITLE, if (a.small) 12 else 16, Role.TITLE)
        for (t in MiningTab.entries) button(a.tab(t.ordinal), t.key, pulseText(t.key), tab == t) { change(t) }
        button(a.back, "back", pulseText("back"), help = Component.translatable("gt_shanhai.millennium.ui.shell.back")) { back() }
    }

    private fun MillenniumBenchFrame.footer(sample: Snapshot, model: MillenniumMiningPage) {
        val a = layout
        val tip = hint
        button(a.help, "guide", pulseText("guide"), help = pulseText("guide_title")) {
            guide = 0
            resetTargets()
        }
        text(a.wallet.inset(2), model.purse, M_GOLD, if (a.small) 10 else 13, Role.FIGURE, right = true)
        val result = feedback.isNotBlank()
        val message = when {
            result -> pulseText("receipt.$feedback")
            tip != null -> tip
            focusedMessage != null -> focusedMessage!!
            tab == MiningTab.RUN -> pulseText("rule." + sample.mining().getInt("Strategy"))
            else -> pulseText("keys")
        }
        val color = if (!result) M_MUTED else if (feedback == "ok") M_GOOD else M_WARN
        val lines = if (a.small) 2 else 3
        val count = type.wrap(font, message, a.hint.width, 9).size.coerceIn(1, lines)
        paragraph(a.hint.moved(0, (a.hint.height - count * 12) / 2), message, color, lines)
    }

    private fun MillenniumBenchFrame.control(sample: Snapshot, model: MillenniumMiningPage, now: Long) {
        val a = layout
        val tag = sample.mining()
        val title = a.mapTitle
        val block = entries.getValue("pulse.block")
        text(title.section(0, 2), block.name, M_TITLE, if (a.small) 10 else 13, Role.TITLE)
        text(title.section(1, 2), block.value, M_GOOD, if (a.small) 10 else 13, Role.FIGURE, right = true)
        MillenniumMiningArt.dial(this, a.dial, tag, now)
        if (hot(a.dial)) hint = block.extra.last()
        for (i in 0..2) {
            val box = a.pulse(i)
            val e = entries.getValue("pulse.$i")
            val color = MillenniumMiningArt.sourceColor(tag.getInt("Source$i"))
            val label = if (box.width < 54) Component.literal(listOf("03", "07", "11")[i]) else e.name
            text(box.band(0, 2).copy(height = box.height / 2 - 2), label, M_MUTED, if (a.small) 8 else 10, center = true)
            text(box.band(1, 2).moved(0, -4), e.value, color, if (a.small) 9 else 11, center = true)
            g.fill(box.x, box.bottom - 3, box.right, box.bottom, M_LINE)
            g.fill(box.x, box.bottom - 3, box.x + (box.width * (e.fill ?: 0f)).toInt(), box.bottom, color)
            val marker = box.x + box.width * PulseMining.THRESHOLD / PulseMining.HASHES
            g.fill(marker, box.bottom - 5, marker + 1, box.bottom, M_TITLE)
            if (hot(box)) hint = pair(e.extra[0], e.extra[1])
        }

        val meter = a.group(0)
        val em = if (a.small) 9 else 11
        for ((i, key) in listOf("compute", "power").withIndex()) {
            val entry = entries.getValue("pulse.$key")
            val box = meter.section(i, 2, a.gap)
            text(box.band(0, 2), entry.name, M_MUTED, em)
            text(box.band(1, 2), entry.value, if (i == 0) M_GOOD else M_GOLD, if (a.small) 10 else 14)
            if (hot(box)) hint = pair(entry.value, entry.extra.first())
        }
        for (i in 1..2) {
            val tier = i == 2
            val group = a.group(i)
            val label = group.copy(height = minOf(a.line, group.height / 2))
            text(label, pulseText(if (tier) "tier" else "strategy"), M_MUTED, em)
            val selected = tag.getInt(if (tier) "Tier" else "Strategy")
            if (tier) text(label, pair(pulseText("boards_short"), entries.getValue("pulse.boards").value),
                M_TITLE, em, right = true)
            for (n in 0..2) {
                val e = model.choice(tier, n)
                command(a.choice(i, n), e, e.name, n == selected)
            }
        }
        val cap = a.group(3)
        text(cap.copy(height = minOf(a.line, cap.height / 2)), pulseText("cap"), M_MUTED, em)
        val stepper = cap.copy(y = cap.y + minOf(a.line, cap.height / 2), height = cap.height - minOf(a.line, cap.height / 2))
        val side = stepper.height.coerceIn(15, 32)
        command(stepper.copy(width = side), entries.getValue("pulse.down"), Component.literal("−"))
        command(stepper.copy(x = stepper.right - side, width = side), entries.getValue("pulse.up"), Component.literal("+"))
        val limit = quantity(tag.getLong("Limit"), "eut")
        val center = stepper.copy(x = stepper.x + side + 1, width = stepper.width - 2 * side - 2)
        text(center, limit, M_TITLE, em + 1, center = true)
        if (hot(center)) hint = pulseText("power_note")

        val history = a.group(4)
        val first = history.band(0, 2)
        val total = pulseText("total", grouped(tag.getLong("Blocks")))
        val last = pair(pulseText("last_short"), entries.getValue("pulse.paid").value)
        text(first.section(0, 2), total, M_MUTED, em)
        text(first.section(1, 2), last, M_GOLD, em, right = true)
        val stored = history.band(1, 2)
        val labelWidth = stored.width / 3
        text(stored.copy(width = labelWidth), pulseText("buffer"), M_MUTED, em)
        text(stored.copy(x = stored.x + labelWidth, width = stored.width - labelWidth),
            quantity(tag.getLong("Stored"), "eu"), M_TEXT, em, right = true)
        if (hot(history)) hint = block.extra.last()
        command(a.primary, entries.getValue("pulse.enable"), primary = true)
    }

    private fun MillenniumBenchFrame.atlas(sample: Snapshot) {
        val a = layout
        val tag = sample.mining()
        val owned = tag.getInt("Projections")
        val charts = tag.getInt("Charts")
        val active = tag.getInt("Projection")
        if (chart < 0) chart = when {
            active in 0 until PulseLedger.CHARTS -> active
            charts != 0 -> charts.countTrailingZeroBits().coerceIn(0, PulseLedger.CHARTS - 1)
            else -> 0
        }
        val title = a.mapTitle
        text(title.section(0, 2), pulseText("atlas_count", charts.countOneBits()), M_TITLE, if (a.small) 9 else 12)
        text(title.section(1, 2), pulseText("acquired", owned.countOneBits()), M_GOLD, if (a.small) 9 else 12, right = true)
        for (i in 0 until PulseLedger.CHARTS) {
            val e = entries.getValue("pulse.chart:$i")
            val cell = a.chart(i)
            val found = charts and (1 shl i) != 0
            bind(cell, "chart:$i", e.name, chart == i, help = pair(e.name, e.value)) { selectChart(i) }
            val num = if (a.small) 9 else 13
            val art = cell.inset(1).let { it.copy(height = (it.height - num).coerceAtLeast(1)) }
            MillenniumMiningArt.constellation(g, art, i, !found)
            val ink = when {
                i == active || owned and (1 shl i) != 0 -> M_GOLD
                found -> M_GOOD
                else -> M_MUTED
            }
            if (found) g.fill(cell.x + 3, cell.y + 2, cell.right - 3, cell.y + 3, ink)
            if (chart == i) g.fill(cell.x + 2, cell.bottom - 2, cell.right - 2, cell.bottom - 1, M_GOLD)
            text(cell.copy(y = cell.bottom - num - 2, height = num), NUMBERS[i], ink, if (a.small) 8 else 10,
                center = true)
        }
        val e = entries.getValue("pulse.chart:$chart")
        val box = a.detail
        val top = box.copy(height = a.line)
        text(top.section(0, 2), e.name, M_TITLE, if (a.small) 11 else 15, Role.TITLE)
        val state = if (e.miningOrder?.purchase == true) pulseText("collected_tag") else e.value
        text(top.section(1, 2), state, M_GOLD, if (a.small) 9 else 11, right = true)
        val legend = box.copy(y = top.bottom + 2, height = (box.height * .44f).toInt())
        MillenniumMiningArt.constellation(g, legend, chart, false)
        val colors = miningColors(chart)
        val sources = legend.copy(y = legend.bottom, height = a.line)
        for (i in 0..2) {
            val source = pulseText("source." + colors[i])
            text(sources.section(i, 3), pair(Component.literal(listOf("03", "07", "11")[i]), source),
                MillenniumMiningArt.sourceColor(colors[i]), if (a.small) 9 else 11, center = true)
        }
        val explain = box.copy(y = sources.bottom + a.gap, height = box.bottom - sources.bottom - a.gap)
        val note = if (e.miningOrder == null) pulseText("collect", PulseMining.THRESHOLD * 100 / PulseMining.HASHES)
            else pulseText("about.chart")
        paragraph(explain, e.denied ?: note, if (e.denied == null) M_MUTED else M_WARN, explain.height / 12)
        command(a.primary, e, primary = true)
    }

    private fun MillenniumBenchFrame.store() {
        val a = layout
        val name = PRODUCTS[product]
        text(a.mapTitle, pulseText("store"), M_TITLE, if (a.small) 11 else 14, Role.TITLE)
        for ((i, key) in PRODUCTS.withIndex()) {
            val e = entries.getValue("pulse.$key")
            val area = a.product(i)
            val color = bind(area, "product:$key", e.name, i == product, help = e.denied ?: e.value) {
                product = i
                resetTargets()
                say(pair(e.name, e.value))
            }
            val symbol = area.copy(height = area.height * 2 / 5)
            benchGlyph(g, ICONS[i], symbol, minOf(symbol.height - 5, 30), color)
            val labels = area.copy(y = symbol.bottom, height = area.height - symbol.height - 3)
            text(labels.band(0, 2), e.name, color, if (a.small) 10 else 13, Role.TITLE, center = true)
            text(labels.band(1, 2), e.value, M_MUTED, if (a.small) 9 else 11, center = true)
        }
        val e = entries.getValue("pulse.$name")
        val box = a.detail
        val heading = box.copy(height = a.line + 4)
        text(heading, e.name, M_TITLE, if (a.small) 12 else 16, Role.TITLE)
        val price = heading.moved(0, heading.height)
        text(price, e.value, M_GOLD, if (a.small) 10 else 14)
        var y = price.bottom + a.gap
        val notes = e.extra.drop(if (e.miningOrder?.purchase == true) 1 else 0)
        for (note in listOfNotNull(e.denied) + notes) {
            val room = box.bottom - y
            if (room < 12) break
            y += paragraph(box.copy(y = y, height = room), note, if (note == e.denied) M_WARN else M_TEXT,
                room / 12) + 4
        }
        command(a.primary, e, primary = true)
    }

    private fun MillenniumBenchFrame.confirm(sample: Snapshot) {
        val order = plan.review ?: return
        val e = entries[order.key] ?: return dismiss()
        val box = layout.confirmation
        box.plate(g, BED, M_GOLD)
        val inner = box.inset(12)
        val title = if (order.purchase) pulseText("buy_title", e.name) else pulseText("confirm_title")
        text(inner.copy(height = 20), title, M_TITLE, 14, Role.TITLE)
        val line = if (order.purchase) pair(pulseText("balance"), entries.getValue("pulse.account").value)
            else pair(pulseText("cap"), quantity(sample.mining().getLong("Limit"), "eut"))
        text(inner.copy(y = inner.y + 24, height = 17), line, M_GOLD, 11)
        val buttons = inner.copy(y = inner.bottom - 24, height = 24)
        val message = inner.copy(y = inner.y + 48, height = buttons.y - inner.y - 50)
        paragraph(message, e.extra.first(), M_TEXT, message.height / 12)
        button(buttons.section(0, 2, 8), "cancel", techText("cancel")) { dismiss() }
        command(buttons.section(1, 2, 8), e, techText("confirm"), primary = true)
    }

    private fun MillenniumBenchFrame.guide(sample: Snapshot) {
        val a = layout
        val box = a.guide
        box.plate(g, BED, BORDER)
        val inner = box.inset(10)
        val title = inner.copy(height = 18)
        val buttons = inner.copy(y = inner.bottom - 22, height = 22)
        val textBox = inner.copy(y = title.bottom + 6, height = buttons.y - title.bottom - 10)
        val lines = buildList {
            add(pulseText("setup"))
            add(pulseText("install"))
            add(pulseText("hatches", sample.mining().getInt("Hatches")))
            add(pulseText("priority"))
            add(pulseText("rate_note"))
            add(pulseText("power_note"))
            for (i in 0..2) {
                add(pair(pulseText("tier.$i"), pulseText("costs", PulseMining.rate(i),
                    grouped(PulseMining.cwuPerHash(i).toLong()), grouped(PulseMining.euPerHash(i).toLong()))))
                add(pair(pulseText("strategy.$i"), pulseText("rule.$i")))
                add(pair(pulseText("pulse.$i"), pulseText("rule_pulse.$i")))
            }
            add(pulseText("settle"))
            add(pulseText("bonus", sample.mining().getInt("Bonus"), sample.mining().getInt("Carry")))
            add(pulseText("collect", PulseMining.THRESHOLD * 100 / PulseMining.HASHES))
            add(pulseText("colors"))
            add(pulseText("private"))
            add(pulseText("keys"))
        }.flatMap { type.wrap(font, it, textBox.width, 9) }
        val perPage = (textBox.height / 13).coerceAtLeast(1)
        lastGuide = (lines.size - 1).coerceAtLeast(0) / perPage
        guide = guide.coerceIn(0, lastGuide)
        text(title, pulseText("guide_title"), M_TITLE, 12, Role.TITLE)
        text(title, pulseText("count", guide + 1, lastGuide + 1), M_GOLD, 11, right = true)
        for ((i, line) in lines.drop(guide * perPage).take(perPage).withIndex())
            type.inkRow(g, font, line, textBox.x, textBox.y + i * 13, M_TEXT, 9)
        button(buttons.section(0, 3, 4), "prev", pulseText("prev"), action = if (guide > 0) ({ page(-1) }) else null)
        button(buttons.section(1, 3, 4), "next", pulseText("next"), action = if (guide < lastGuide) ({ page(1) }) else null)
        button(buttons.section(2, 3, 4), "close", pulseText("back"), primary = true) { dismiss() }
    }

    companion object {
        private const val BED = 0xff111f33.toInt()
        private const val BORDER = 0x594e739b
        private val PRODUCTS = listOf("auto", "ring", "core", "rotate")
        private val ICONS = listOf("millennium/data", "millennium/orbit", "millennium/system", "millennium/observe")
        private val NUMBERS = List(PulseLedger.CHARTS) { Component.literal((it + 1).toString().padStart(2, '0')) }
    }
}
