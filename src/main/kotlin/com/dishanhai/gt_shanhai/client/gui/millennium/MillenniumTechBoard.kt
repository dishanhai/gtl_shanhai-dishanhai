package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalActionStyle
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalIcons
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalTypography
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalTypography.Role
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumResearch
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTech
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTelemetry.Research
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumWork
import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea
import net.minecraft.Util
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.network.chat.Component
import org.lwjgl.glfw.GLFW.*

internal fun techText(key: String, vararg args: Any) =
    Component.translatable("gt_shanhai.millennium.ui.research." + key, *args)

internal fun techColor(branch: Char) = when (branch) {
    'g' -> 0xffa6c4f5.toInt()
    'c' -> 0xffe4eaf6.toInt()
    's' -> 0xffc7acff.toInt()
    else -> 0xffd4c5fb.toInt()
}

internal fun techMark(state: String) = when (state) {
    "ready" -> "plus"
    "done" -> "yes"
    "short", "working" -> "clock"
    "locked" -> "locked"
    else -> "data"
}

internal fun techName(id: String) = techText("node.$id")
private fun profileName(id: String) = techText("profile.$id")
private fun labelAmount(metric: MillenniumMetric, value: Int) = quantity(value.toLong(), metric.unit)
private fun pair(a: Component, b: Component) = Component.empty().append(a).append("   ").append(b)
private val maxComputeShares = MillenniumTech.before("x").research("x").tune("c").cwu(false) / MillenniumResearch.CWU_PER_TICK
private val minimumStudies = (1..6).associateWith { level ->
    (0..MillenniumTech.nodes().size).first { MillenniumWork.gradeFor(it) == level }
}

/** Full-viewport child of Control, with its own focus scope. Never replaces the native container. */
internal class MillenniumTechBoard(private val letters: TerminalTypography, private val actions: MillenniumActions) {
    private val plan = MillenniumTechPlan()
    private val motion = MillenniumTechMotion()
    val dock = MillenniumDock()
    var visible = false
        private set
    private lateinit var layout: MillenniumTechLayout
    private var selected = "g1"
    private var sky = 2
    private var filter = '*'
    private var modal = ""
    private var detailOpen = false
    private var firstFrame = true
    private var previous: Research? = null
    private var lastWorkState = ""
    private var proposedProfile: String? = null
    private var receipt: Component? = null
    private var receiptUntil = 0L
    private var offset = 0
    private var structureOffset = 0
    private var limit = 0
    private var controlsLive = false
    private var primaryId: String? = null
    private var pointerTip: Component? = null
    private var tipAfter = 0L
    private val client get() = Minecraft.getInstance()

    fun open() {
        sky = MillenniumResearchSky.next()
        MillenniumTechSounds.play("enter")
        visible = true
        firstFrame = true
        filter = '*'
        detailOpen = false
        proposedProfile = null
        offset = 0
        interrupt()
    }

    fun leave() {
        visible = false
        previous = null
        lastWorkState = ""
        interrupt()
    }

    fun interrupt() {
        dock.cancel()
        plan.cancel()
        modal = ""
        controlsLive = false
        pointerTip = null
    }

    fun back() {
        MillenniumTechSounds.play(if (plan.quote != null) "cancel" else "back")
        if (modal == "stellar") {
            modal = "structure"
            offset = structureOffset
            dock.restore("stellar")
            return
        }
        when {
            modal.isNotEmpty() || plan.quote != null -> interrupt()
            detailOpen && !layout.wide -> { detailOpen = false; dock.cancel() }
            else -> leave()
        }
        offset = 0
    }

    private fun say(text: Component) = client.narrator.sayNow(text)

    private fun select(id: String, inspect: Boolean, cue: String = "select") {
        val issue = previous.techIssue(actions.stale)
        val state = issue ?: previous?.let {
            if (it.work().busy() && it.work().node() == id) "work." + it.work().state()
            else it.current().status(id)
        } ?: "unknown"
        MillenniumTechSounds.play(if (cue == "select" && (issue != null || state == "locked")) "locked" else cue)
        if (id[0] != 'x' && filter != '*' && filter != id[0]) filter = '*'
        selected = id
        motion.select(Util.getMillis())
        detailOpen = inspect
        offset = 0
        dock.cancel()
        say(pair(techName(id), techText(state)))
    }

    fun scroll(delta: Double) {
        if (delta == 0.0 || !controlsLive || limit == 0) return
        val next = (offset + if (delta < 0.0) 30 else -30).coerceIn(0, limit)
        if (next == offset) return
        offset = next
        MillenniumTechSounds.play("move")
        dock.cancel()
    }

    private fun step(reverse: Boolean) {
        // Preserve Back, then Pause/Resume as the first forward steps in the construction view.
        if (!reverse && !dock.focused && modal == "structure" && previous.techIssue(actions.stale) == null)
            dock.step(false)
        (dock.step(reverse) ?: dock.step(reverse))?.let {
            MillenniumTechSounds.play("move")
            say(it)
        }
    }

    fun key(key: Int, mods: Int) {
        if (!controlsLive) return
        if (key == GLFW_KEY_TAB && (mods == 0 || mods == GLFW_MOD_SHIFT)) {
            val reverse = mods != 0
            step(reverse)
            return
        }
        if (mods != 0) return
        val dialog = modal.isNotEmpty() || plan.quote != null
        when (key) {
            GLFW_KEY_PAGE_DOWN -> scroll(-1.0)
            GLFW_KEY_PAGE_UP -> scroll(1.0)
            GLFW_KEY_ENTER, GLFW_KEY_KP_ENTER, GLFW_KEY_SPACE -> when {
                dock.focused -> dock.activate()
                dialog -> step(false)
                !layout.wide && !detailOpen -> select(selected, true)
                else -> {
                    dock.restore(primaryId)
                    MillenniumTechSounds.play(if (primaryId != null) "select" else "locked")
                    say(pair(techName(selected), techText(previous.techIssue(actions.stale) ?: "effect.$selected")))
                }
            }
            GLFW_KEY_LEFT, GLFW_KEY_RIGHT, GLFW_KEY_UP, GLFW_KEY_DOWN -> {
                if (dialog || !layout.wide && detailOpen) {
                    val reverse = key == GLFW_KEY_LEFT || key == GLFW_KEY_UP
                    step(reverse)
                } else {
                    val dx = when (key) { GLFW_KEY_LEFT -> -1; GLFW_KEY_RIGHT -> 1; else -> 0 }
                    val dy = when (key) { GLFW_KEY_UP -> -1; GLFW_KEY_DOWN -> 1; else -> 0 }
                    val next = layout.move(selected, dx, dy)
                    if (next != selected) select(next, false, "move")
                }
            }
        }
    }

    private fun show(layer: String) {
        MillenniumTechSounds.play("select")
        modal = layer
        offset = 0
        dock.cancel()
    }

    /** Keep tracking requests if the user returns to Control before the reply arrives. */
    fun observe(suspended: Boolean) {
        if (!visible && !plan.tracking) return
        val now = Util.getMillis()
        plan.update(actions.snapshot, now)
        if (suspended) return
        val message = plan.takeMessage() ?: return
        receipt = when (message) {
            "success" -> {
                val change = plan.submitted ?: return
                MillenniumTechSounds.receipt(change.action, change.target)
                when (change.action) {
                    "research", "resume" -> techText("success.research", techName(change.target))
                    "tune" -> techText("success.tune", profileName(change.target))
                    else -> techText("success.bind")
                }
            }
            "receipt.accepted", "receipt.paused" -> techText(message)
            else -> {
                MillenniumTechSounds.play("locked")
                techText(message)
            }
        }
        receiptUntil = now + 6_000
        receipt?.let(::say)
    }

    fun draw(g: GuiGraphics, width: Int, height: Int, notice: WorkbenchArea?, mx: Int, my: Int, partial: Float,
             observation: MillenniumObservation, suspended: Boolean) {
        layout = MillenniumTechLayout(width, height, notice, filter)
        val snapshot = actions.snapshot
        val now = Util.getMillis()
        if (snapshot != null || !actions.stale) previous = snapshot?.research()
        val record = previous
        if (firstFrame && record != null && !suspended) {
            firstFrame = false
            val issue = record.techIssue(actions.stale)
            if (issue == null) {
                selected = record.work().takeIf { it.busy() }?.node() ?: record.current().suggestion("g1")?.id() ?: "x"
                motion.select(now)
            }
            say(pair(techText("title"), if (issue != null) techText(issue) else techName(selected)))
        }
        dock.begin()
        controlsLive = !suspended && !layout.deferred
        MillenniumGlass.begin(mx, my)
        g.flush()
        g.pose().pushPose()
        try {
            if (suspended) observation.showPausedBackdrop()
            else observation.researchBackdrop(layout.model ?: WorkbenchArea(0, 0, width, height),
                partial, snapshot, sky, layout.model != null)
            g.pose().translate(0f, 0f, 800f)
            if (observation.failed) g.fill(0, 0, width, height, M_SURFACE)
            if (!controlsLive) {
                dock.cancel()
                if (suspended) letters.cellInk(g, client.font, Component.translatable("gt_shanhai.millennium.ui.shell.paused"),
                    layout.bottom, 10, M_MUTED, Role.BODY, true)
                return
            }
            val view = Frame(g, mx, my, record, now)
            view.draw()
            dock.finish()
            if (view.tip != pointerTip) {
                pointerTip = view.tip
                tipAfter = now + 390
            }
            if (now >= tipAfter && !dock.captured && mx >= 0) pointerTip?.let {
                g.renderTooltip(client.font, letters.selectedFace(it, Role.BODY), mx, my)
            }
            g.flush()
        } finally {
            g.pose().popPose()
        }
    }

    /** All handlers and readouts are reconstructed from this paint's authorized machine snapshot. */
    private inner class Frame(val g: GuiGraphics, val mx: Int, val my: Int, val record: Research?, val now: Long) {
        private val font = client.font
        private val tech = record?.takeIf { it.access() != "damaged" }?.current()
        private val actual = record?.active()?.takeIf { tech != null && actions.snapshot?.job() != null }
        private val issue = record.techIssue(actions.stale)
        private val growth = record?.takeIf { issue == null }?.let(::MillenniumEvolution)
        private val work = growth?.work?.takeIf { it.busy() }
        private val onSite = work?.node() == selected
        private val pulse = motion.frame(growth?.work, selected, now, MillenniumGlass.reduceMotion)
        private val access = issue ?: record?.access() ?: "refresh"
        private val quote = plan.quote
        private var interactive = quote == null && modal.isEmpty()
        private val showingDetail = layout.wide || detailOpen
        private val selectedNode = requireNotNull(MillenniumTech.node(selected))
        private val status = tech?.status(selected) ?: "unknown"
        private val amount = if (tech == null) techText("unknown") else techText("points", tech.points())
        private val progress = tech?.let { techText("progress", Integer.bitCount(it.mask()), MillenniumTech.nodes().size) }
        private val carry = tech?.let { techText("carry", it.carry(), MillenniumTech.TICKS_PER_POINT) }
        private val pad = if (layout.roomy) 11 else 6
        private val em = if (layout.roomy) 11 else 10
        var tip: Component? = null

        private fun hot(box: WorkbenchArea) = interactive && box.contains(mx.toDouble(), my.toDouble())
        private fun text(box: WorkbenchArea, value: Component, color: Int = M_TEXT,
                         size: Int = em, center: Boolean = false, role: Role = Role.BODY, right: Boolean = false) {
            val fitted = letters.fittedEm(font, value, box.width, role, size, 9)
            if (letters.cellInk(g, font, value, box, fitted, color, role, center, right) && hot(box)) tip = value
        }

        private fun focus(box: WorkbenchArea) {
            if (interactive && dock.focused(box)) TerminalActionStyle.focus(g, box.x, box.y, box.width, box.height, 4f)
        }

        private fun button(box: WorkbenchArea, id: String, value: Component, primary: Boolean = false,
                           active: Boolean = false, enabled: Boolean = true, click: () -> Unit) {
            if (interactive) dock.bind(box, MillenniumDockAction(id, value, click.takeIf { enabled }))
            val hover = hot(box) && enabled
            val down = interactive && dock.down(box)
            val prominent = primary && enabled
            if (prominent) box.primary(g, hover, down) else box.control(g, hover, down, active)
            val icon = when {
                id.startsWith("suggest:") -> "millennium/target"
                id == "data" && layout.wide -> "millennium/data"
                id == "back" && layout.wide -> "back"
                else -> null
            }
            if (icon != null) TerminalIcons.drawIfPresent(g, icon, box.x + 5, box.y + box.height / 2 - 6, 12, M_ACCENT)
            text(if (icon != null) box.copy(x = box.x + 18, width = box.width - 22) else box.inset(2), value, when {
                prominent -> M_TITLE
                !enabled -> M_MUTED
                id == "data" -> M_ACCENT
                active || hover -> M_TITLE
                else -> M_TEXT
            }, if (primary) em + 1 else em, true, if (primary) Role.ACTION else Role.BODY)
            focus(box)
        }

        fun draw() {
            primaryId = null
            limit = 0
            val a = layout
            shadeTechBackdrop(g, a, sky == 1)
            if (growth != null && growth.work.state() != lastWorkState) {
                lastWorkState = growth.work.state()
                if (work != null && !work.running() && work.state() != "paused") {
                    if (onSite && interactive) offset = 0
                    say(pair(growth.state(), growth.shortage() ?: techText("why." + work.state())))
                }
            }
            val returnDetail = !a.wide && detailOpen
            val line = a.header
            line.smoke(g)
            val backW = if (a.wide) 83 else 53
            val dataW = minOf(if (a.wide) 170 else 120, line.width / 3)
            val returnBox = line.copy(x = line.right - backW, width = backW)
            val pointsBox = line.copy(x = returnBox.x - dataW - 4, width = dataW)
            val titleBox = line.copy(width = pointsBox.x - line.x - 4)
            val title = if (a.wide) pair(Component.translatable("block.gt_shanhai.millennium_stars"), techText("title"))
                else Component.translatable("gt_shanhai.millennium.ui.work.research")
            val head = if (progress != null && !a.wide) pair(title, progress) else title
            val progressRoom = if (a.wide && progress != null) minOf(titleBox.width / 3, 110) else 0
            if (a.roomy) {
                val name = Component.translatable("block.gt_shanhai.millennium_stars")
                val width = minOf(letters.width(font, name, 16, Role.TITLE), (titleBox.width - progressRoom) / 2)
                TerminalIcons.drawIfPresent(g, "millennium/system", line.x + 2, line.y + 1, 28, M_ACCENT)
                text(titleBox.copy(x = line.x + 37, width = width), name, M_TITLE, 16, role = Role.TITLE)
                val left = line.x + width + 49
                text(titleBox.copy(x = left, width = titleBox.right - left - progressRoom),
                    Component.literal("/    ").append(techText("title")), M_MUTED, 12, role = Role.ACTION)
                g.fill(line.x, line.bottom + 1, line.right, line.bottom + 2, M_LINE)
            } else text(titleBox.copy(width = titleBox.width - progressRoom), head, M_TITLE,
                if (a.wide) 13 else 10, role = Role.TITLE)
            if (a.wide && progress != null) {
                val room = minOf(titleBox.width / 3, 110)
                text(titleBox.copy(x = titleBox.right - room, width = room), progress, M_MUTED, center = true)
            }
            button(pointsBox, "data", amount) { show("rules") }
            if (hot(pointsBox)) tip = carry ?: amount
            button(returnBox, "back", techText(if (returnDetail) "up" else "back")) { back() }
            if (a.wide || !detailOpen) {
                branches()
                graph()
            }
            if (showingDetail) {
                (if (a.wide) a.detail else a.body).glass(g, dense = true)
                detail()
            }
            a.bottom.smoke(g)
            footer()
            if (!interactive) {
                interactive = true
                g.flush()
                g.pose().pushPose()
                try {
                    g.pose().translate(0f, 0f, 32f)
                    g.fill(a.frame.x, a.frame.y, a.frame.right, a.frame.bottom, 0xc3050817.toInt())
                    g.flush()
                    when {
                        growth != null && (modal == "structure" || quote?.action == "research" && growth.building) ->
                            upgrade(growth, quote)
                        modal == "stellar" && growth != null -> stellarReport(growth)
                        quote != null -> confirmation(quote)
                        else -> report()
                    }
                    g.flush()
                } finally {
                    g.pose().popPose()
                }
            }
        }

        private fun branches() {
            val strip = layout.tabs
            val width = if (layout.wide) minOf(strip.width, 302) else strip.width
            "*gcs".forEachIndexed { i, key ->
                val box = strip.copy(x = strip.x + width * i / 4, width = width / 4 - 2)
                val label = techText(if (key == '*') "all" else key.toString())
                if (interactive) dock.bind(box, MillenniumDockAction("filter:$key", label, {
                    filter = key
                    select(if (key == '*' || selected[0] == key) selected else key + "1", false, "branch")
                }))
                val color = if (key == '*') M_ACCENT else techColor(key)
                box.tab(g, hot(box), dock.down(box), key == filter, color)
                text(box, label, color, em, true, Role.ACTION)
                focus(box)
            }
            if (layout.wide && strip.width - width >= 220) {
                val states = listOf("done", "ready", "locked", "short")
                val w = (strip.width - width) / states.size
                states.forEachIndexed { i, state ->
                    val box = strip.copy(x = strip.x + width + w * i, width = w)
                    mark(box.x + 5, box.y + box.height / 2, state, M_TEXT)
                    text(box.copy(x = box.x + 12, width = w - 13), techText(state), M_MUTED, 9)
                }
            }
        }

        private fun mark(x: Int, y: Int, state: String, ink: Int, badge: Boolean = false) {
            val color = when (state) { "done" -> if (badge) M_SURFACE else 0xff83efcb.toInt(); "short" -> M_WARN; else -> ink }
            TerminalIcons.drawIfPresent(g, "millennium/" + techMark(state), x - 5, y - 5, 10, color)
        }

        private fun graph() {
            val model = layout.model
            if (model != null) drawTechLinks(g, layout, tech, selected, dock, if (interactive) mx else -1, my, pulse, work?.node())
            if (layout.wide) {
                val graph = layout.graph
                val labels = listOf(MillenniumMetric.HELIUM, MillenniumMetric.GENERATION, MillenniumMetric.DEUTERIUM)
                val plan = actual ?: tech
                "gcs".forEachIndexed { index, key ->
                    if (filter != '*' && key != filter) return@forEachIndexed
                    val y = when (key) {
                        'g' -> graph.y + graph.height / 6 - 16
                        'c' -> requireNotNull(model).bottom + 4
                        else -> graph.y + graph.height * 5 / 6 - 11
                    }
                    val labelWidth = graph.width * 23 / 100
                    val box = WorkbenchArea(graph.x + maxOf(0, (requireNotNull(model).width - labelWidth) / 2), y, labelWidth, 15)
                    text(box, techText(key.toString()), techColor(key), em + 2, true, Role.ACTION)
                    if (plan != null) {
                        val metric = labels[index]
                        text(box.moved(0, 15), techText("overview.$key", labelAmount(metric, metric.read(plan))),
                            M_TEXT, em, true)
                    }
                }
            } else (layout.lanes + "x").forEachIndexed { i, key ->
                text(layout.group(i), techText(key.toString()), techColor(key), 10, true, Role.ACTION)
            }
            for (node in layout.nodes) {
                val id = node.id
                val cell = node.cell
                val state = if (work?.node() == id) "working" else tech?.status(id) ?: "unknown"
                val name = techName(id)
                val caption = pair(name, if (work?.node() == id && growth != null) growth.state() else techText(issue ?: state))
                if (interactive) dock.bind(cell, MillenniumDockAction("node:$id", caption, { select(id, true) }))
                val color = if (state == "locked") M_MUTED else techColor(id[0])
                val active = id == selected
                if (layout.wide) {
                    val size = node.radius + 1
                    if (!TerminalIcons.drawIfPresent(g, "millennium/$id", node.x - size / 2, node.y - size / 2, size, color))
                        text(cell.copy(height = node.radius * 2), name, color, 9, true)
                    val label = cell.copy(y = cell.bottom - 12, height = 12)
                    text(label, name, if (active) M_TITLE else if (state == "locked") M_MUTED else M_TEXT,
                        em, true, if (active) Role.ACTION else Role.BODY)
                    mark(node.x + node.radius * 3 / 4, node.y + node.radius * 2 / 3, state, color, badge = true)
                } else {
                    cell.control(g, hot(cell), dock.down(cell), active)
                    val light = pulse?.light(id) ?: 0.0
                    if (light > 0.0) {
                        val width = if (pulse?.grade == 1) cell.width * (pulse.phase * 1.5).coerceAtMost(1.0)
                            else cell.width * light
                        g.fill(cell.x, cell.bottom - 2, cell.x + width.toInt(), cell.bottom, techColor(id[0]))
                    }
                    val size = minOf(14, cell.height - 2)
                    TerminalIcons.drawIfPresent(g, "millennium/$id", cell.x + 3, cell.y + (cell.height - size) / 2, size, color)
                    text(cell.copy(x = cell.x + 6 + size, width = cell.width - 22 - size), name,
                        if (active) color else M_TEXT, 10)
                    mark(cell.right - 8, cell.y + cell.height / 2, state, color)
                }
                if (hot(cell)) tip = caption
                focus(cell)
            }
        }

        private fun footer() {
            val box = layout.bottom
            val w = if (layout.wide) 80 else 56
            val compare = box.copy(x = box.right - w, width = w)
            button(compare, "compare", techText("compare"), enabled = tech != null && !actions.stale) { show("compare") }
            button(compare.moved(-w - 3, 0), "rules", techText("rules")) { show("rules") }
            val gradeWidth = if (layout.wide) 117 else 67
            val grade = box.copy(x = compare.x - w - gradeWidth - 6, width = gradeWidth)
            val level = growth?.grade
            val gradeLabel = if (level == null) techText("structure") else techText(
                if (!layout.wide) "grade" else if (level >= 4) "protected" else "unprotected", gradeNumber(level))
            button(grade, "structure", gradeLabel, enabled = growth != null) {
                show("structure")
                if (growth != null) say(pair(growth.star.current(), protection(growth.grade)))
            }
            if (growth != null && hot(grade)) tip = pair(growth.star.current(), protection(growth.grade))
            val note = when {
                access == "stale" -> techText("stale")
                plan.pending -> techText(if (plan.result == "timeout") "receipt.timeout" else "pending")
                now < receiptUntil && receipt != null && (work == null || plan.result !in setOf("accepted", "paused")) -> receipt
                work == null && access != "write" && access != "bind" -> techText(access)
                else -> null
            }
            val area = box.copy(width = grade.x - box.x - 3)
            if (work != null && growth != null && note == null) {
                val reading = if (work.running()) growth.clock() else growth.state()
                val label = pair(techName(work.node()), reading)
                button(area, "task:" + work.id(), if (area.width >= 174) label else reading, active = true) {
                    select(work.node(), true)
                }
                meter(area, growth)
                if (hot(area)) tip = growth.shortage() ?: pair(label, growth.forecast())
                return
            }
            if (note != null || tech == null) {
                text(area, note ?: techText("refresh"), if (plan.result == "success" && access == "write") M_ACCENT else M_WARN)
                return
            }
            val suggestion = tech.suggestion(selected)
            val label = if (suggestion == null) techText("complete")
                else techText("suggest", techName(suggestion.id()), suggestion.cost())
            val hint = techText("keys")
            val suggest = area.copy(width = minOf(area.width, 225))
            button(suggest, "suggest:" + suggestion?.id(), label) { select(suggestion?.id() ?: "x", true) }
            if (area.width - suggest.width > 152) text(area.copy(x = suggest.right + 2,
                width = area.width - suggest.width - 2), hint, M_MUTED, 9, true)
        }

        private fun meter(box: WorkbenchArea, evolution: MillenniumEvolution) {
            val y = box.bottom - 3
            val x = box.x + 3
            val w = box.width - 6
            g.fill(x, y, x + w, y + 2, M_LINE)
            val filled = (w * evolution.work.fraction()).toInt()
            if (filled > 0) g.fill(x, y, x + filled, y + 2, if (evolution.work.running()) M_ACCENT else M_WARN)
        }

        private fun proposal(): MillenniumProposal? {
            if (tech == null || plan.pending || actions.pending || actions.stale) return null
            val request = when {
                work != null -> MillenniumProposal(work.command() ?: return null, work.node(), tech.revision(), work.id())
                access == "bind" -> MillenniumProposal("bind", "", tech.revision())
                status == "ready" -> MillenniumProposal("research", selected, tech.revision())
                selected == "x" && status == "done" -> MillenniumProposal("tune", proposedProfile ?: tech.profile(), tech.revision())
                else -> return null
            }
            return request.takeIf { record != null && it.valid(record) }
        }

        private fun title(request: MillenniumProposal) = when (request.action) {
            "pause", "resume" -> techText(request.action, techName(request.target))
            "bind" -> techText("bind")
            "tune" -> techText("tune", profileName(request.target))
            else -> techText("research", techName(request.target))
        }

        private fun detail() {
            val box = layout.detail
            box.glass(g, true)
            val inner = box.inset(pad)
            val color = techColor(selected[0])
            val wide = layout.wide
            val line = if (wide) 19 else 15
            val large = layout.roomy
            val badge = techText(selected[0].toString())
            val title = inner.copy(height = if (large) 24 else 17)
            val right = title.width / 3
            if (wide) text(title.copy(width = title.width - right), badge, color)
            else text(title.copy(width = title.width - right), techName(selected), M_TITLE, 13, role = Role.TITLE)
            val statusBox = title.copy(x = inner.right - right, width = right)
            val statusInk = if (onSite) {
                if (work?.running() == true) M_ACCENT else M_WARN
            } else when (status) {
                "done" -> 0xff83efcb.toInt()
                "short" -> M_WARN
                "ready" -> color
                else -> M_MUTED
            }
            if (large) statusBox.inset(2).plate(g, M_SURFACE, statusInk)
            text(statusBox.inset(if (large) 4 else 0),
                if (onSite && growth != null) growth.state() else techText(issue ?: status), statusInk, em, true)
            val name = title.copy(y = title.bottom + 2, height = if (large) 29 else 19)
            if (wide) text(name, techName(selected), M_TITLE, if (large) 19 else 15, role = Role.TITLE)
            val candidate = proposal()
            val proposal = candidate?.takeIf { actions.snapshot?.let(it::available) == true }
            val afterCost = if (proposal?.action == "research" && tech != null)
                techText("balance", tech.points() - selectedNode.cost()) else null
            val buttonH = line + if (large) 8 else 2
            val hintH = if (large && afterCost != null) 18 else 0
            val button = inner.copy(y = inner.bottom - buttonH - hintH, height = buttonH)
            val cost = button.copy(y = button.y - line, height = line)
            val tune = selected == "x" && status == "done"
            val body = inner.copy(y = if (wide) name.bottom + 3 else title.bottom + 2)
            val viewport = body.copy(height = cost.y - body.y - 2)
            val detailOffset = if (interactive) offset else 0
            var y = viewport.y - detailOffset
            val rowH = if (large) 23 else line
            fun row(height: Int = rowH): WorkbenchArea = viewport.copy(y = y, height = height).also { y += height + 1 }
            viewport.clipped(g) {
                if (growth != null && !growth.complete && (onSite || work == null && status != "done")) {
                    val hint = growth.forecast()
                    text(row(), hint, if (growth.building) M_ACCENT else M_MUTED, 10)
                    if (work != null && !work.running()) {
                        for (note in listOfNotNull(growth.shortage(), techText("why." + work.state()))) {
                            for (part in letters.wrap(font, note, viewport.width, 10)) {
                                letters.inkRow(g, font, part, viewport.x, y, M_WARN, 10)
                                y += 13
                            }
                        }
                        y += 3
                    }
                }
                for (part in letters.wrap(font, techText("effect.$selected"), viewport.width, em)) {
                    letters.inkRow(g, font, part, viewport.x, y, M_TEXT, em)
                    y += em + 3
                }
                y += if (large) 10 else 3
                g.fill(viewport.x, y, viewport.right, y + 1, M_LINE)
                y += 3
                if (tune && tech != null) {
                    for (profile in listOf("off", "g", "c", "s")) {
                        val effect = tuningEffect(tech, profile)
                        val cell = row()
                        if (viewport.contains(cell)) {
                            button(cell, "profile:$profile", pair(profileName(profile), effect),
                                active = profile == (proposedProfile ?: tech.profile())) {
                                proposedProfile = profile
                                MillenniumTechSounds.play("select")
                            }
                        }
                    }
                    text(row(), techText("set", profileName(tech.profile())), M_ACCENT)
                    if (actual != null) text(row(), techText("current", profileName(actual.profile())), M_MUTED)
                    growth?.star?.profile?.let { confirmed ->
                        for (line in letters.wrap(font, techText("stellar.tone.$confirmed"), viewport.width, 10)) {
                            val cell = row()
                            letters.inkRow(g, font, line, cell.x, cell.y + 1, M_TEXT, 10)
                        }
                    }
                } else {
                    val diff = MillenniumMetric.effect(selected)
                    if (diff != null) {
                        val (metric, before, after) = diff
                        val single = row(if (large) 18 else 14)
                        val delta = Component.literal(if (after > before) "+" else "−")
                            .append(labelAmount(metric, kotlin.math.abs(after - before)))
                        text(single.copy(width = single.width / 2), techText("effect"), M_TEXT, em, role = Role.ACTION)
                        text(single.copy(x = single.x + single.width / 2, width = single.width / 2),
                            delta, color, em, role = Role.FIGURE, right = true)
                        val effect = row(if (large) 25 else 17)
                        val left = effect.width * 38 / 100
                        val size = if (large) 17 else 13
                        text(effect.copy(width = left), Component.literal("%,d  →".format(java.util.Locale.ROOT, before)),
                            M_TEXT, size, role = Role.FIGURE)
                        text(effect.copy(x = effect.x + left, width = effect.width - left),
                            labelAmount(metric, after), color, size, role = Role.FIGURE)
                        if (selected[0] == 'c') {
                            // One segment represents one potential hatch load, not research progress.
                            val share = MillenniumResearch.CWU_PER_TICK
                            val n = before / share
                            val m = after / share
                            for (index in 0 until maxComputeShares) {
                                val x = effect.x + index * effect.width / maxComputeShares
                                val end = effect.x + (index + 1) * effect.width / maxComputeShares - 2
                                val ink = when {
                                    index >= m -> M_LINE
                                    index >= n -> color
                                    else -> if (MillenniumGlass.reduceTransparency) M_TEXT else 0xff5786a5.toInt()
                                }
                                g.fill(x, y + 2, end, y + 6, ink)
                            }
                            y += 10
                            val hint = techText("shares", share, n, m)
                            for (part in letters.wrap(font, hint, viewport.width, 10)) {
                                letters.inkRow(g, font, part, viewport.x, y, M_MUTED, 10)
                                y += 13
                            }
                        }
                        y += if (large) 8 else 2
                        g.fill(viewport.x, y, viewport.right, y + 1, M_LINE)
                        y += if (large) 6 else 2
                    }
                    text(row(), techText("requirements"), M_TITLE, em, role = Role.ACTION)
                    for (id in selectedNode.prerequisites()) {
                        val cell = row()
                        val completed = tech?.has(id) == true
                        if (viewport.contains(cell)) {
                            val key = "prerequisite:$id"
                            val label = techText("research", techName(id))
                            val known = tech?.status(id) ?: "unknown"
                            if (interactive) dock.bind(cell, MillenniumDockAction(key, pair(label, techText(issue ?: known)), { select(id, true) }))
                            cell.tab(g, hot(cell), dock.down(cell), false)
                            mark(cell.x + 6, cell.y + cell.height / 2, known, color)
                            val tagWidth = if (large) 68 else 15
                            text(cell.copy(x = cell.x + 15, width = cell.width - tagWidth - 18),
                                techName(id), if (completed) M_TEXT else M_WARN)
                            val arrow = Component.literal("›")
                            text(cell.copy(x = cell.right - tagWidth, width = tagWidth),
                                if (large) pair(techText(known), arrow) else arrow, M_MUTED, 10, right = true)
                            if (hot(cell)) tip = pair(label, techText(issue ?: known))
                            focus(cell)
                        }
                    }
                    if (selectedNode.gate().isNotEmpty()) {
                        val gate = selectedNode.gate()
                        val count = tech?.count(gate)
                        val n = selectedNode.required()
                        val enough = count != null && count >= n
                        val cell = row()
                        val label = techText("gate.$gate")
                        val progress = if (count == null) techText("unknown") else techText("batches", minOf(count, n), n)
                        val space = minOf(cell.width / 2, 87)
                        mark(cell.x + 6, cell.y + cell.height / 2,
                            if (count == null) "unknown" else if (enough) "done" else "locked", M_MUTED)
                        text(cell.copy(x = cell.x + 15, width = cell.width - space - 18), label, M_TEXT)
                        text(cell.copy(x = cell.right - space, width = space), progress,
                            if (enough) M_TEXT else M_WARN, right = true)
                        if (count != null && hot(cell)) tip = pair(label, techText("total", count))
                    }
                    if (tech != null && status != "done" && tech.missingTicks(selectedNode) > 0)
                        text(row(), techText("need", tech.missingTicks(selectedNode)), M_WARN)
                }
                if (carry != null && status == "short") text(row(), carry, M_MUTED, 10)
            }
            if (interactive) {
                limit = (y + detailOffset - viewport.bottom).coerceAtLeast(0)
                offset = minOf(offset, limit)
            }
            if (limit > 0) {
                val top = viewport.y + offset * (viewport.height - 15) / limit
                g.fill(viewport.right + 1, top, viewport.right + 3, top + 15, M_ACCENT)
            }
            val balance = when {
                access !in setOf("write", "bind") -> techText(access)
                access == "bind" -> techText("unbound")
                tune || status == "done" && actual != null && !actual.has(selected) -> techText("next")
                status == "done" -> amount
                afterCost != null && !large -> pair(techText("cost", selectedNode.cost()), afterCost)
                else -> techText("cost", selectedNode.cost())
            }
            if (work != null && growth != null) {
                val ink = if (work.running()) M_ACCENT else M_WARN
                val label = if (onSite) pair(techText("price", selectedNode.cost()), growth.clock())
                    else pair(techName(work.node()), growth.state())
                text(cost.copy(height = cost.height - 3), label, ink, 10, true)
                meter(cost, growth)
                if (hot(cost)) tip = growth.shortage() ?: pair(growth.state(), growth.clock())
            } else if (large && access == "write" && status != "done") {
                text(cost.copy(width = cost.width * 2 / 3), techText("expense"), M_TEXT, em, role = Role.ACTION)
                text(cost.copy(x = cost.right - cost.width / 3, width = cost.width / 3),
                    techText("price", selectedNode.cost()), M_ACCENT, 14, role = Role.FIGURE, right = true)
            } else text(cost, balance, if (access == "write") M_ACCENT else M_WARN)
            if (hintH > 0 && afterCost != null) {
                text(inner.copy(y = button.bottom, height = hintH), pair(afterCost, techText("next")), M_MUTED, 10, true)
            }
            val id = "review:$proposal"
            val label = when {
                work != null && !onSite -> techText("locate", techName(work.node()))
                proposal != null -> title(proposal)
                candidate != null -> techText("receipt.offline")
                plan.pending -> techText("pending")
                access !in setOf("write", "bind") -> techText(access)
                work != null && growth != null -> growth.state()
                tune && tech != null -> techText("set", profileName(tech.profile()))
                else -> techText(status)
            }
            if (work != null && !onSite) {
                primaryId = "locate:" + work.id()
                button(button, requireNotNull(primaryId), label) { select(work.node(), true) }
                return
            }
            primaryId = id.takeIf { proposal != null }
            button(button, id, label, primary = proposal?.action != "pause", enabled = proposal != null) {
                if (proposal != null && record != null) {
                    plan.review(proposal, record)
                    if (proposal.action == "pause" || proposal.action == "resume") {
                        submit()
                        return@button
                    }
                    MillenniumTechSounds.play("review")
                    offset = 0
                    dock.restore("cancel")
                    receiptUntil = 0
                    val prompt = title(proposal)
                    if (proposal.action == "research" && growth != null) prompt.append(" ").append(growth.forecast())
                        .append(" ").append(techText("cost", selectedNode.cost()))
                        .append(" ").append(techText("balance", record.current().points() - selectedNode.cost()))
                    say(pair(prompt, techText("review." + proposal.action)))
                }
            }
        }

        private fun tuningEffect(tech: MillenniumTech, profile: String): Component {
            if (profile == "off") return techText("tuning.off")
            val metric = when (profile) {
                "g" -> MillenniumMetric.HELIUM
                "c" -> MillenniumMetric.GENERATION
                else -> MillenniumMetric.DEUTERIUM
            }
            val base = metric.read(tech.tune("off"))
            val next = metric.read(tech.tune(profile))
            return techText("tuning.$profile", labelAmount(metric, kotlin.math.abs(base - next)))
        }

        private fun dialog(height: Int): WorkbenchArea {
            val a = layout.frame
            val w = minOf(364, a.width - 4)
            val h = minOf(height, a.height - 2)
            val box = WorkbenchArea(a.x + (a.width - w) / 2, a.y + (a.height - h) / 2, w, h)
            box.glass(g, dense = true)
            return box.inset(10)
        }

        private fun submit() {
            val tick = actions.snapshot?.tick()
            if (tick != null) plan.confirm(tick, Util.getMillis(), actions::submitResearch) else plan.cancel()
            dock.cancel()
            offset = 0
            proposedProfile = null
            receiptUntil = 0
            if (plan.pending) {
                MillenniumTechSounds.play("submit")
                say(techText("pending"))
            }
        }

        private fun bill(evolution: MillenniumEvolution, note: (Component, Int) -> Unit) {
            if (evolution.complete) return
            note(evolution.forecast(), M_ACCENT)
            if (!evolution.building) return
            val items = evolution.materials
            if (items.isEmpty()) {
                note(techText("deployed"), M_MUTED)
                return
            }
            note(techText("supply"), M_MUTED)
            for ((key, count) in items)
                note(techText("item", Component.translatable(key), "%,d".format(java.util.Locale.ROOT, count)), M_TEXT)
        }

        private fun scrollTrack(view: WorkbenchArea, end: Int) {
            limit = (end + offset - view.bottom).coerceAtLeast(0)
            offset = minOf(offset, limit)
            if (limit > 0) {
                val top = view.y + offset * (view.height - 14) / limit
                g.fill(view.right + 1, top, view.right + 3, top + 14, M_ACCENT)
            }
        }

        private fun confirmation(request: MillenniumProposal) {
            val box = dialog(if (request.action == "research" && growth?.building == true) 300 else 178)
            val subject = title(request)
            text(box.copy(height = 21), subject, M_TITLE, 15, role = Role.TITLE)
            val view = box.copy(y = box.y + 24, height = box.height - 53)
            var y = view.y - offset
            fun note(value: Component, ink: Int) {
                for (line in letters.wrap(font, value, view.width, 10)) {
                    letters.inkRow(g, font, line, view.x, y, ink, 10)
                    y += 13
                }
                y += 3
            }
            view.clipped(g) {
                if (request.action == "research" && tech != null) {
                    val cost = requireNotNull(MillenniumTech.node(request.target)).cost()
                    note(pair(techText("cost", cost), techText("balance", tech.points() - cost)), M_TITLE)
                } else if (request.action == "tune" && tech != null) note(tuningEffect(tech, request.target), M_ACCENT)
                note(techText("review." + request.action), M_TEXT)
                if (request.action == "research" && growth != null) {
                    bill(growth, ::note)
                    if (growth.grade < 4) note(protection(growth.grade), M_WARN)
                }
            }
            scrollTrack(view, y)
            val cancel = box.copy(y = box.bottom - 24, width = box.width / 2 - 3, height = 24)
            button(cancel, "cancel", techText("cancel")) { back() }
            button(cancel.moved(cancel.width + 6, 0), "confirm:$request", techText("confirm"), primary = true) {
                submit()
            }
        }

        private fun upgrade(e: MillenniumEvolution, request: MillenniumProposal? = null) {
            val items = e.materials.entries.sortedByDescending { it.key == work?.missing() }
            val a = MillenniumUpgradeLayout(layout.frame, items.size)
            val large = a.spacious
            val skyBlue = 0xffb7ccfb.toInt()
            val danger = e.grade < 4
            val hold = work != null && !work.running()
            val ink = if (hold) M_WARN else skyBlue
            val icon = if (large) 22 else 16
            val price = request?.let { requireNotNull(MillenniumTech.node(it.target)).cost() }
            fun number(value: Int) = "%,d".format(java.util.Locale.ROOT, value)
            a.dialog.glass(g, dense = true)
            val head = a.head
            val heading = if (request == null) a.heading else head.copy(width = head.width * 55 / 100)
            val lead = if (heading.width < 135) 0 else icon + 6
            if (lead > 0) TerminalIcons.drawIfPresent(g, "millennium/system", head.x, head.y + 1, icon, skyBlue)
            text(heading.copy(x = head.x + lead, width = heading.width - lead),
                if (request == null) techText("upgrade") else title(request), M_TITLE, if (large) 16 else 12, role = Role.TITLE)
            if (request == null) {
                val link = techText("stellar.open", stellarName(e.grade))
                button(a.stellar, "stellar", link, active = true) {
                    structureOffset = offset
                    show("stellar")
                    say(pair(e.star.current(), e.star.change() ?: protection(e.grade)))
                }
                if (hot(a.stellar)) tip = pair(techText("stellar"), e.star.current())
            }
            val badge = if (request == null) a.shield else head.copy(x = head.right - head.width * 44 / 100,
                width = head.width * 44 / 100)
            text(badge, techText(if (danger) "unprotected" else "protected", gradeNumber(e.grade)),
                if (danger) M_WARN else skyBlue, if (large) 12 else 10, right = true)
            if (hot(badge)) tip = protection(e.grade)

            val banner = a.task
            banner.plate(g, if (hold) 0xff302735.toInt() else 0xff1b2943.toInt())
            g.fill(banner.x, banner.y + 2, banner.x + 2, banner.bottom - 2, ink)
            val area = banner.inset(if (large) 8 else 5)
            val top = area.copy(height = if (large) 19 else 15)
            val rhs = (top.width * 36 / 100).coerceAtMost(194)
            val headline = when {
                work != null -> pair(techName(work.node()), e.state())
                e.complete -> techText("installed")
                e.building -> gradeName(e.target)
                else -> techText("studyOnly")
            }
            text(top.copy(width = top.width - rhs - 3), headline, ink, if (large) 13 else 10, role = Role.TITLE)
            val estimate = if (work != null) e.clock() else if (e.complete) progress
                else techText("estimate", if (e.duration == 30) "1.5" else (e.duration / 20).toString())
            estimate?.let { text(top.copy(x = top.right - rhs, width = rhs), it, M_TITLE,
                if (large) 12 else 10, role = Role.FIGURE, right = true) }
            val explanation = when {
                hold -> techText("why." + requireNotNull(work).state())
                e.grade > MillenniumWork.gradeFor(e.count) -> techText("retained")
                e.star.profile != null -> techText("stellar.tone." + e.star.profile)
                items.isNotEmpty() -> techText("supply")
                e.building -> techText("deployed")
                else -> techText("nextStage", gradeName((e.grade + 1).coerceAtMost(6)),
                    minimumStudies.getValue((e.grade + 1).coerceAtMost(6)))
            }
            text(area.copy(y = top.bottom, height = area.bottom - top.bottom), explanation, M_TEXT, if (large) 11 else 9)
            if (work != null) meter(banner, e)

            val view = a.view
            limit = (a.contentHeight - view.height).coerceAtLeast(0)
            offset = offset.coerceAtMost(limit)
            val rail = a.rail(offset)
            val list = a.list(offset)
            view.clipped(g) {
                if (!a.stacked) g.fill(rail.right + a.gap / 2, view.y + 4, rail.right + a.gap / 2 + 1, view.bottom - 3, M_LINE)
                val trackHead = rail.copy(height = 20)
                val stat = if (rail.width >= 164) 64 else 45
                text(trackHead.copy(width = rail.width - stat), techText("stages"), M_TITLE,
                    if (large) 11 else 10, role = Role.ACTION)
                text(trackHead.copy(x = rail.right - stat, width = stat - 4), Component.literal("${e.count} / 13"),
                    M_MUTED, 10, right = true)
                for ((grade, count) in minimumStudies) {
                    val row = rail.copy(y = trackHead.bottom + (grade - 1) * a.pitch, height = a.pitch)
                    val current = grade == e.grade
                    val target = grade > e.grade && grade == e.target
                    val color = if (current) skyBlue else if (target) M_ACCENT else if (grade < e.grade) M_TEXT else M_MUTED
                    val cy = row.y + row.height / 2
                    if (current || target) row.inset(1).plate(g,
                        if (current) 0xff18354b.toInt() else 0xff272743.toInt())
                    val x = row.x + 9
                    if (grade > 1) g.fill(x, row.y, x + 1, cy - 4, if (grade <= e.grade) skyBlue else M_LINE)
                    if (grade < 6) g.fill(x, cy + 4, x + 1, row.bottom, if (grade < e.grade) skyBlue else M_LINE)
                    g.fill(x - 3, cy - 3, x + 4, cy + 4, color)
                    if (grade > e.grade) g.fill(x - 2, cy - 2, x + 3, cy + 3, M_SURFACE)
                    val tail = if (large) 54 else 31
                    text(row.copy(x = row.x + 17, width = row.width - tail - 18), techText("step.$grade", gradeNumber(grade)),
                        color, if (large) 11 else 9, role = if (current) Role.ACTION else Role.BODY)
                    val value = when {
                        current -> techText("here")
                        target -> techText("goal")
                        grade < e.grade -> techText("installed")
                        else -> techText("studies", count)
                    }
                    text(row.copy(x = row.right - tail, width = tail - 4), value, color, if (large) 10 else 9, right = true)
                    if (hot(row) && hot(view)) tip = pair(techText("milestone", count, gradeName(grade)), stellarName(grade))
                }

                val heading = list.copy(height = 20)
                val amountRoom = if (large) 80 else 57
                text(heading.copy(width = list.width - amountRoom), if (items.isEmpty()) techText("overview")
                    else techText("materials", gradeNumber(e.target)), M_TITLE, if (large) 11 else 10, role = Role.ACTION)
                if (items.isNotEmpty()) text(heading.copy(x = list.right - amountRoom, width = amountRoom - 6),
                    techText("maximum"), M_MUTED, 10, right = true)
                items.forEachIndexed { i, (key, count) ->
                    val row = list.copy(y = heading.bottom + i * a.step, height = a.step)
                    if (!view.overlaps(row)) return@forEachIndexed
                    val shortage = key == work?.missing()
                    val hovered = hot(row) && hot(view)
                    if (shortage || hovered || i % 2 == 0) {
                        row.copy(height = row.height - 1).plate(g, when {
                            shortage -> 0xff392e33.toInt()
                            hovered -> 0xff233453.toInt()
                            else -> 0xff19243a.toInt()
                        })
                    }
                    val size = if (large) 16 else 14
                    val stack = upgradeIcon(key)
                    if (stack != null) {
                        g.pose().pushPose()
                        try {
                            g.pose().translate((row.x + 4).toFloat(), (row.y + (row.height - size) / 2).toFloat(), 0f)
                            g.pose().scale(size / 16f, size / 16f, 1f)
                            g.renderItem(stack, 0, 0)
                        } finally { g.pose().popPose() }
                    }
                    val name = Component.translatable(key)
                    val missingRoom = if (shortage && row.width > 250) 88 else 0
                    val inset = size + 10
                    text(row.copy(x = row.x + inset, width = row.width - amountRoom - inset - missingRoom), name,
                        if (shortage) M_WARN else M_TEXT, if (large) 11 else 9)
                    if (missingRoom > 0) text(row.copy(x = row.right - amountRoom - missingRoom, width = missingRoom),
                        techText("deficit", number(requireNotNull(work).remaining())), M_WARN, 10, right = true)
                    text(row.copy(x = row.right - amountRoom, width = amountRoom - 6), Component.literal(number(count)),
                        if (shortage) M_WARN else M_TITLE, if (large) 12 else 10, role = Role.FIGURE, right = true)
                    if (hovered) tip = if (shortage) e.shortage() else techText("item", name, number(count))
                }
                val info = when {
                    items.isEmpty() -> gradeName(e.grade)
                    work?.state() == "material" -> techText("deficitLine", Component.translatable(work.missing()), number(work.remaining()))
                    else -> techText("total", number(items.sumOf { it.value }))
                }
                val end = if (items.isEmpty()) heading.bottom + 3 else list.bottom + 2
                text(heading.copy(y = end, height = if (large) 23 else 16), info,
                    if (work?.state() == "material") M_WARN else skyBlue, if (large) 11 else 9, right = items.isNotEmpty())
                if (items.isEmpty()) {
                    val bounds = list.copy(y = end + if (large) 26 else 19,
                        height = list.bottom - end - if (large) 50 else 37)
                    orbitPreview(g, bounds.x + bounds.width * .5, bounds.y + bounds.height * .5,
                        minOf(bounds.height * .79, bounds.width * .58), e)
                    val caption = if (e.building) pair(techText("goal"), gradeName(e.target))
                        else if (e.complete) pair(techName("x"), profileName(e.work.profile())) else protection(e.grade)
                    text(heading.copy(y = bounds.bottom, height = list.bottom - bounds.bottom),
                        caption, if (e.building) M_ACCENT else M_TEXT, if (large) 11 else 9, center = true)
                }
            }
            scrollTrack(view, view.y + a.contentHeight - offset)
            val foot = a.footer
            val command = if (work != null) proposal() else null
            val right = if (request != null || command != null) if (large) 130 else 89 else 0
            val close = foot.copy(x = foot.right - right - (if (large) 86 else 63), width = if (large) 81 else 59)
            val note = when {
                price == null -> protection(e.grade)
                items.isEmpty() -> pair(techText("cost", price), techText("balance", requireNotNull(tech).points() - price))
                else -> techText("commit", price, requireNotNull(tech).points() - price)
            }
            text(foot.copy(width = close.x - foot.x - 5), note,
                if (price == null && danger) M_WARN else M_TEXT, if (large) 10 else 9)
            if (request == null) {
                button(close, "close", techText("up")) { back() }
                if (command != null && record != null) {
                    button(foot.copy(x = foot.right - right, width = right), "order:" + work?.id(),
                        techText("operation." + command.action), primary = command.action == "resume") {
                        plan.review(command, record)
                        modal = ""
                        submit()
                    }
                }
            } else {
                button(close, "cancel", techText("cancel")) { back() }
                button(foot.copy(x = foot.right - right, width = right), "confirm:$request", techText("confirm"),
                    primary = true) { submit() }
            }
        }

        private fun stellarReport(e: MillenniumEvolution) {
            val a = MillenniumUpgradeLayout(layout.frame, 0)
            val star = e.star
            val hue = stellarTint(star.grade)
            val safety = if (star.shielded) 0xffb7ccfb.toInt() else M_WARN
            a.dialog.glass(g, dense = true)
            text(a.head.copy(width = a.head.width / 2), techText("stellar"), M_TITLE,
                if (a.spacious) 16 else 12, role = Role.TITLE)
            text(a.head.copy(x = a.head.x + a.head.width / 2, width = a.head.width / 2),
                techText(if (star.shielded) "protected" else "unprotected", gradeNumber(star.grade)),
                safety, if (a.spacious) 12 else 10, right = true)
            a.task.plate(g, 0xff1b2943.toInt())
            g.fill(a.task.x, a.task.y, a.task.x + 2, a.task.bottom, hue)
            val readout = a.task.inset(if (a.spacious) 7 else 4)
            val line = readout.copy(x = readout.x + 4, width = readout.width - 8, height = readout.height / 2)
            text(line, star.current(), hue, if (a.spacious) 13 else 11, role = Role.TITLE)
            val detail = star.change() ?: star.profile?.let { techText("set", profileName(it)) }
                ?: techText("stellar.stable")
            text(line.moved(0, line.height), detail, if (star.held) M_WARN else M_TEXT, if (a.spacious) 11 else 10)
            if (star.destination != null) meter(a.task, e)
            val view = a.view
            var y = view.y + 3 - offset
            fun note(value: Component, color: Int = M_TEXT) {
                for (row in letters.wrap(font, value, view.width - 10, 10)) {
                    letters.inkRow(g, font, row, view.x + 5, y, color, 10)
                    y += 13
                }
                y += 3
            }
            view.clipped(g) {
                note(protection(e.grade), safety)
                star.destination?.let {
                    note(pair(e.state(), techText("stellar.flow.$it")), if (star.held) M_WARN else M_ACCENT)
                    e.shortage()?.let { missing -> note(missing, M_WARN) }
                }
                if (star.profile != null) {
                    note(techText("stellar.tone." + star.profile), hue)
                    if (actual != null) note(techText("current", profileName(actual.profile())), M_MUTED)
                    note(techText("stellar.poles"), M_ACCENT)
                    for (i in 1..4) note(techText("stellar.device.$i"))
                }
                for (grade in 1..6) {
                    val active = grade == e.grade
                    val dest = grade == star.destination
                    val bar = view.copy(y = y, height = 24)
                    val color = stellarTint(grade)
                    if (active || dest) bar.plate(g, if (active) 0xff18354b.toInt() else 0xff272743.toInt())
                    if (bar.overlaps(view)) {
                        stellarSymbol(g, bar.x + 14.0, y + 12.0, grade)
                        val name = pair(Component.literal(gradeNumber(grade)), stellarName(grade))
                        text(bar.copy(x = bar.x + 30, width = bar.width - 94), name, color, 11, role = Role.ACTION)
                        if (active || dest) text(bar.copy(x = bar.right - 61, width = 55),
                            techText(if (active) "here" else "goal"), color, 10, right = true)
                    }
                    y += bar.height + 2
                    note(techText("stellar.form.$grade"), if (active || dest) M_TEXT else M_MUTED)
                }
            }
            scrollTrack(view, y)
            val backWidth = if (a.spacious) 98 else 72
            text(a.footer.copy(width = a.footer.width - backWidth - 5), techText("stellar.gate"), M_MUTED, 9)
            button(a.footer.copy(x = a.footer.right - backWidth, width = backWidth), "stellar.back", techText("up")) { back() }
        }

        private fun report() {
            val comparison = modal == "compare"
            val box = dialog(if (comparison) 316 else 272)
            text(box.copy(height = 20), techText(modal), M_TITLE, 14, role = Role.TITLE)
            var y = box.y + 22 - offset
            val view = box.copy(y = box.y + 22, height = box.height - 48)
            val pitch = if (view.height < 181) 14 else 19
            fun paragraph(value: Component, ink: Int = M_TEXT) {
                for (line in letters.wrap(font, value, view.width, 10)) {
                    letters.inkRow(g, font, line, view.x, y, ink)
                    y += 13
                }
                y += 3
            }
            view.clipped(g) {
                if (modal == "structure" || modal == "stellar" || comparison && (tech == null || actions.stale)) {
                    paragraph(techText(access), M_WARN)
                } else if (comparison && tech != null) {
                    paragraph(techText(if (actual == null) "no_batch" else "table"), M_ACCENT)
                    fun row(key: String, old: Component?, next: Component) {
                        val cell = view.copy(y = y, height = pitch)
                        val label = cell.copy(width = cell.width * 2 / 5)
                        text(label, techText(key), M_MUTED, 10)
                        val value = if (old == null) next else pair(old, Component.literal("→  ").append(next))
                        text(cell.copy(x = label.right, width = cell.width - label.width), value,
                            if (old == null || old == next) M_TEXT else M_ACCENT, 10, true)
                        y += pitch
                    }
                    for (metric in MillenniumMetric.entries)
                        row(metric.key, actual?.let { labelAmount(metric, metric.read(it)) }, labelAmount(metric, metric.read(tech)))
                    row("profile", actual?.let { profileName(it.profile()) }, profileName(tech.profile()))
                    y += 3
                    paragraph(techText("scope"), M_MUTED)
                } else {
                    paragraph(if (access == "stale") techText("stale") else amount, M_ACCENT)
                    carry?.let { paragraph(it) }
                    paragraph(techText("rule.work", MillenniumTech.TICKS_PER_POINT))
                    paragraph(techText("rule.jobs"))
                    paragraph(techText("rule.tree"))
                    paragraph(techText("supplyDetail"))
                }
            }
            scrollTrack(view, y)
            button(box.copy(y = box.bottom - 22, height = 22), "close", techText("up")) { back() }
        }
    }
}
