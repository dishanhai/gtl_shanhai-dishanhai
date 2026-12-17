package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalActionStyle
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalIcons
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalTypography
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalTypography.Role
import com.dishanhai.gt_shanhai.client.renderer.preview.MillenniumSky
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
    'g' -> 0xffffc478.toInt()
    'c' -> 0xffb4c9ee.toInt()
    's' -> 0xffc0a2ff.toInt()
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
    private val chartCue = MillenniumMotion.Cue<Boolean>(520L)
    private val layerCue = MillenniumMotion.Cue<String>(180L)
    private val touch = MillenniumMotion.Touch()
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

    var onStructure: () -> Unit = {}
    var onRecipe: (String) -> Unit = {}
    val selectedNode: String get() = selected
    private val camera = MillenniumTechCamera()
    private var engineering = false
    private var immersive = false
    private var branchesOpen = true
    private var inspect = true
    private var links = true
    private var effects = true
    private var query = ""
    private var matches = emptyList<String>()
    private var cursor = 0
    private var replaceQuery = false
    var searching = false
        private set
    private var requested: MillenniumProposal? = null
    private data class Pan(val x: Double, val y: Double, val dx: Double, val dy: Double, val button: Int)
    private var pan: Pan? = null
    private var dragging = false
    private var previousPick = ""
    private var pickedAt = 0L
    private val graphVisible get() = !layout.singlePane || !detailOpen || immersive
    private val free get() = modal.isEmpty() && plan.quote == null && !searching

    fun open() {
        MillenniumResearchSky.change(Util.getMillis(), true)
        MillenniumTechSounds.play("enter")
        visible = true
        firstFrame = true
        filter = '*'
        detailOpen = false
        proposedProfile = null
        engineering = false
        immersive = false
        inspect = true
        branchesOpen = true
        links = true
        previousPick = ""
        offset = 0
        interrupt()
        camera.reset()
    }

    // Only UI values travel through a recipe link, never a quote, command or sampled machine state.
    data class Bookmark(
        val node: String, val filter: Char, val detail: Boolean, val engineering: Boolean,
        val immersive: Boolean, val branches: Boolean, val inspector: Boolean, val links: Boolean,
        val offset: Int, val view: MillenniumTechCamera.Bookmark, val focus: String?
    )

    fun bookmark() = Bookmark(selected, filter, detailOpen, engineering, immersive, branchesOpen, inspect,
        links, offset, camera.bookmark(), dock.bookmark(-1).second)

    fun restore(saved: Bookmark) {
        interrupt()
        val now = Util.getMillis()
        visible = true
        firstFrame = false
        selected = saved.node
        filter = saved.filter
        detailOpen = saved.detail
        engineering = saved.engineering
        immersive = saved.immersive
        branchesOpen = saved.branches
        inspect = saved.inspector
        links = saved.links
        offset = saved.offset
        camera.restore(saved.view)
        motion.select(now)
        dock.restore(saved.focus)
    }

    fun focusNode(id: String) {
        if (MillenniumTech.node(id) == null) return
        firstFrame = false
        immersive = false
        select(id, true)
    }

    /** Rebuild the quote from the next authoritative frame, as for a click on Research. */
    fun requestNode() {
        val current = actions.snapshot?.research() ?: return
        if (actions.stale || !free) return
        firstFrame = false
        requested = MillenniumProposal("research", selected, current.current().revision())
    }

    fun leave() {
        chartCue.reset()
        layerCue.reset()
        touch.clear()
        visible = false
        previous = null
        lastWorkState = ""
        interrupt()
    }

    fun interrupt() {
        cancelGesture()
        requested = null
        searching = false
        plan.cancel()
        modal = ""
        controlsLive = false
        pointerTip = null
    }

    fun back() {
        if (pan != null) {
            cancelGesture()
            return
        }
        if (searching) {
            closeSearch()
            MillenniumTechSounds.play("cancel")
            return
        }
        MillenniumTechSounds.play(if (plan.quote != null) "cancel" else "back")
        if (modal == "stellar") {
            modal = "structure"
            offset = structureOffset
            dock.restore("stellar")
            return
        }
        when {
            modal.isNotEmpty() || plan.quote != null -> interrupt()
            immersive -> { immersive = false; dock.cancel() }
            detailOpen && layout.singlePane -> { detailOpen = false; dock.cancel() }
            else -> leave()
        }
        offset = 0
    }

    private fun say(text: Component) = client.narrator.sayNow(text)

    private fun select(id: String, inspect: Boolean, cue: String = "select") {
        val sample = actions.snapshot?.research() ?: previous
        val issue = sample.techIssue(actions.stale)
        val state = issue ?: sample?.let {
            if (it.work().busy() && it.work().node() == id) "work." + it.work().state()
            else it.current().status(id)
        } ?: "unknown"
        MillenniumTechSounds.play(if (cue == "select" && (issue != null || state == "locked")) "locked" else cue)
        if (id[0] != 'x' && filter != '*' && filter != id[0]) filter = '*'
        selected = id
        motion.select(Util.getMillis())
        detailOpen = inspect
        if (inspect) this.inspect = true
        if (::layout.isInitialized && layout.graphical) {
            val node = layout.allNodes.firstOrNull { it.id == id }
            if (node != null && !layout.graph.contains(node.cell)) center(node)
        }
        offset = 0
        dock.cancel()
        say(pair(techName(id), techText(state)))
    }

    private fun center(node: MillenniumTechLayout.NodeBox, magnify: Boolean = false) {
        val area = layout.graph
        if (magnify) camera.scale(area, layout.centerX, layout.centerY, 1.42 / camera.zoom)
        val ratio = camera.zoom / layout.scale
        camera.move(area, (layout.centerX - node.x) * ratio, (layout.centerY - node.y) * ratio)
    }

    private var compactTap: MillenniumChartTap? = null
    private var repeatPress: MillenniumChartTap? = null

    private fun pick(node: MillenniumTechLayout.NodeBox) {
        val now = Util.getMillis()
        val again = layout.graphical && (!layout.singlePane || immersive) &&
            previousPick == node.id && now - pickedAt < 320
        select(node.id, !immersive)
        if (again) {
            center(node, true)
            previousPick = ""
        } else {
            previousPick = node.id
            pickedAt = now
        }
    }

    fun cancelGesture() {
        pan?.let { camera.move(layout.graph, it.dx, it.dy) }
        pan = null
        dragging = false
        compactTap = null
        repeatPress = null
        previousPick = ""
        dock.cancel()
    }

    fun press(x: Double, y: Double, button: Int) {
        if (!controlsLive || pan != null) return
        val tap = compactTap
        compactTap = null
        if (button == 0 && free && !graphVisible && tap?.repeats(layout, selected, x, y, Util.getMillis()) == true) {
            // Capture before the dock can arm the newly exposed Pause or Resume action.
            repeatPress = tap
            dock.cancel()
            return
        }
        if (!graphVisible || !layout.graph.contains(x, y)) previousPick = ""
        if (button == 0 && !dock.press(x, y) && searching) {
            closeSearch()
            return
        }
        if ((button == 0 || button == 2) && free && graphVisible && layout.graphical && layout.graph.contains(x, y))
            pan = Pan(x, y, camera.x, camera.y, button)
    }

    fun drag(x: Double, y: Double, button: Int) {
        if (button == 0 && repeatPress?.sameSpot(x, y) == false) repeatPress = null
        val p = pan
        if (p != null && button == p.button) {
            val dx = x - p.x
            val dy = y - p.y
            if (dragging || dx * dx + dy * dy >= 9.0) {
                if (!dragging) dock.cancel()
                dragging = true
                camera.move(layout.graph, p.dx + dx, p.dy + dy)
                return
            }
        }
        if (button == 0) dock.drag(x, y)
    }

    fun release(x: Double, y: Double, button: Int) {
        val repeat = repeatPress
        if (button == 0 && repeat != null) {
            repeatPress = null
            if (controlsLive && free && !graphVisible && layout.graphical &&
                repeat.sameSpot(x, y) && repeat.sameChart(layout, selected)) {
                center(layout.allNodes.first { it.id == selected }, true)
                detailOpen = false
                MillenniumTechSounds.play("move")
            }
            dock.cancel()
            return
        }
        if (pan?.button == button) {
            if (!layout.graph.contains(x, y)) {
                cancelGesture()
                return
            }
            pan = null
            dragging = false
        }
        if (button == 0 && controlsLive) {
            val wasMap = free && layout.singlePane && graphVisible && layout.graph.contains(x, y)
            dock.release(x, y)
            if (wasMap && !graphVisible && previousPick == selected) {
                compactTap = MillenniumChartTap(layout, selected, x, y, pickedAt)
            }
        }
    }

    private fun zoom(direction: Int, x: Double = layout.graph.x + layout.graph.width * .5,
                     y: Double = layout.graph.y + layout.graph.height * .5) {
        if (!layout.graphical || !graphVisible) return
        val before = camera.zoom
        camera.scale(layout.graph, x, y, if (direction > 0) 1.16 else 1 / 1.16)
        if (before != camera.zoom) MillenniumTechSounds.play("move")
        dock.cancel()
    }

    fun scroll(x: Double, y: Double, delta: Double) {
        if (delta == 0.0 || !controlsLive || pan != null) return
        if (searching) searchStep(if (delta > 0) -1 else 1)
        else if (free && graphVisible && layout.graphical && layout.graph.contains(x, y))
            zoom(if (delta > 0) 1 else -1, x, y)
        else if (!free || !graphVisible || layout.showDetail && layout.detail.contains(x, y)) scroll(delta)
    }

    private fun beginSearch() {
        cancelGesture()
        searching = true
        setQuery("")
        MillenniumTechSounds.play("select")
        say(techText("wb.search"))
    }

    private fun closeSearch() {
        searching = false
        query = ""
        matches = emptyList()
        dock.cancel()
    }

    private fun setQuery(input: String) {
        replaceQuery = false
        query = input.filter { !it.isISOControl() && it != '§' && !it.isSurrogate() }.take(24)
        val term = query.trim()
        cursor = 0
        matches = MillenniumTech.nodes().filter { n ->
            val id = n.id()
            term.isBlank() || id.contains(term, true) || techName(id).string.contains(term, true) ||
                techText(id[0].toString()).string.contains(term, true) ||
                techText("effect.$id").string.contains(term, true) ||
                n.gate().isNotBlank() && techText("gate." + n.gate()).string.contains(term, true)
        }.sortedBy { n -> if (techName(n.id()).string.startsWith(term, true)) 0 else 1 }.map { it.id() }
        dock.cancel()
    }

    fun charTyped(c: Char): Boolean {
        if (!searching || !controlsLive) return false
        if (c != '/' || query.isNotEmpty()) setQuery(if (replaceQuery) c.toString() else query + c)
        return true
    }

    private fun searchStep(delta: Int) {
        if (matches.isEmpty()) return
        cursor = Math.floorMod(cursor + delta, matches.size)
        val id = matches[cursor]
        val status = previous.techIssue(actions.stale) ?: previous?.let {
            if (it.work().busy() && it.work().node() == id) "work." + it.work().state()
            else it.current().status(id)
        } ?: "unknown"
        say(pair(techName(id), techText(status)))
        MillenniumTechSounds.play("move")
    }

    private fun locate(id: String) {
        closeSearch()
        filter = '*'
        immersive = false
        select(id, true)
        if (camera.zoom != 1.0 || camera.x != 0.0 || camera.y != 0.0)
            layout.allNodes.find { it.id == id }?.let(::center)
    }

    private fun searchKey(key: Int, mods: Int) {
        val ctrl = mods and GLFW_MOD_CONTROL != 0
        when (key) {
            GLFW_KEY_ESCAPE -> back()
            GLFW_KEY_A -> if (ctrl) replaceQuery = true
            GLFW_KEY_V -> if (ctrl) setQuery((if (replaceQuery) "" else query) + client.keyboardHandler.clipboard)
            GLFW_KEY_BACKSPACE -> setQuery(if (replaceQuery || ctrl) "" else query.dropLast(1))
            GLFW_KEY_DELETE -> setQuery("")
            GLFW_KEY_UP -> searchStep(-1)
            GLFW_KEY_DOWN -> searchStep(1)
            GLFW_KEY_TAB -> searchStep(if (mods and GLFW_MOD_SHIFT == 0) 1 else -1)
            GLFW_KEY_ENTER, GLFW_KEY_KP_ENTER -> matches.getOrNull(cursor)?.let(::locate)
                ?: MillenniumTechSounds.play("locked")
        }
    }

    private fun scroll(delta: Double) {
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
        if (searching) {
            searchKey(key, mods)
            return
        }
        if (pan != null) return
        if (free && key == GLFW_KEY_F && mods == GLFW_MOD_CONTROL) {
            beginSearch()
            return
        }
        if (key == GLFW_KEY_TAB && (mods == 0 || mods == GLFW_MOD_SHIFT)) {
            val reverse = mods != 0
            step(reverse)
            return
        }
        if (mods != 0) return
        val dialog = modal.isNotEmpty() || plan.quote != null
        when (key) {
            GLFW_KEY_G -> if (!dialog) show("readings") else if (modal == "readings") back()
            GLFW_KEY_SLASH -> if (!dialog) beginSearch()
            GLFW_KEY_0, GLFW_KEY_KP_0 -> if (!dialog) { camera.reset(); dock.cancel() }
            GLFW_KEY_EQUAL, GLFW_KEY_KP_ADD -> if (!dialog) zoom(1)
            GLFW_KEY_MINUS, GLFW_KEY_KP_SUBTRACT -> if (!dialog) zoom(-1)
            GLFW_KEY_PAGE_DOWN -> scroll(-1.0)
            GLFW_KEY_PAGE_UP -> scroll(1.0)
            GLFW_KEY_ENTER, GLFW_KEY_KP_ENTER, GLFW_KEY_SPACE -> when {
                dock.focused -> dock.activate()
                dialog -> step(false)
                immersive || (if (layout.singlePane) !detailOpen else !inspect) -> {
                    immersive = false
                    select(selected, true)
                }
                else -> {
                    dock.restore(primaryId)
                    MillenniumTechSounds.play(if (primaryId != null) "select" else "locked")
                    say(pair(techName(selected), techText(previous.techIssue(actions.stale) ?: "effect.$selected")))
                }
            }
            GLFW_KEY_LEFT, GLFW_KEY_RIGHT, GLFW_KEY_UP, GLFW_KEY_DOWN -> {
                if (dialog || layout.singlePane && detailOpen) {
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

    private fun show(layer: String, report: Boolean = false) {
        if (layer == "structure" && !report) {
            dock.cancel()
            onStructure()
            return
        }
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
        layout = MillenniumTechLayout(width, height, notice, filter, engineering, branchesOpen, inspect, immersive, camera)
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
        touch.begin(now * 1_000_000L, MillenniumGlass.reduceMotion || !effects)
        if (!suspended) {
            MillenniumSky.begin(MillenniumGlass.reduceMotion, !free || pan != null || dock.captured ||
                plan.pending || requested != null)
            sky = MillenniumSky.effectiveTheme()
        }
        g.flush()
        g.pose().pushPose()
        try {
            if (suspended) observation.showPausedBackdrop()
            else observation.researchBackdrop(WorkbenchArea(0, 0, width, height), partial, snapshot, false)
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
            dock.finish(keepFocus = plan.quote != null && dock.focusId == "cancel")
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
        private val pulse = motion.frame(growth?.work, selected, now, MillenniumGlass.reduceMotion || !effects)
        private val access = issue ?: record?.access() ?: "refresh"
        private val quote = plan.quote
        private val reduced = MillenniumGlass.reduceMotion || !effects
        private val unfold = chartCue.frame(engineering, now, reduced)
        private val reveal = layerCue.frame(when {
            searching -> "search"
            quote != null -> "review"
            else -> modal
        }, now, reduced)
        private var interactive = free
        private val showingDetail = layout.showDetail || layout.singlePane && detailOpen && !immersive
        private val selectedNode = requireNotNull(MillenniumTech.node(selected))
        private val status = tech?.status(selected) ?: "unknown"
        private val amount = if (tech == null) techText("unknown") else techText("points", tech.points())
        private val progress = tech?.let { techText("progress", Integer.bitCount(it.mask()), MillenniumTech.nodes().size) }
        private val carry = tech?.let { techText("carry", it.carry(), MillenniumTech.TICKS_PER_POINT) }
        private val pad = if (layout.roomy) 8 else 6
        private val em = if (layout.roomy) 11 else 10
        var tip: Component? = null

        private fun hot(box: WorkbenchArea) = interactive && box.contains(mx.toDouble(), my.toDouble())
        private fun text(box: WorkbenchArea, value: Component, color: Int = M_TEXT,
                         size: Int = em, center: Boolean = false, role: Role = Role.BODY, right: Boolean = false) {
            if (box.width < 1 || box.height < 1) return
            val fitted = letters.fittedEm(font, value, box.width, role, size, if (layout.roomy) 9 else 8)
            if (letters.cellInk(g, font, value, box, fitted, color, role, center, right) && hot(box)) tip = value
        }

        private fun focus(box: WorkbenchArea) {
            if (interactive && dock.focused(box)) TerminalActionStyle.focus(g, box.x, box.y, box.width, box.height, 4f)
        }

        /** Centre the glyph and the measured label together. Drop the glyph before shrinking the text. */
        private fun caption(box: WorkbenchArea, value: Component, icon: String?, ink: Int, size: Int, role: Role) {
            val side = minOf(13, box.height - 5)
            val width = letters.width(font, value, size, role)
            val advance = side + 3
            if (icon != null && width + advance + 6 <= box.width) {
                val start = box.x + (box.width - width - advance) / 2
                benchGlyph(g, icon, box.copy(x = start, width = side), side, ink)
                text(box.copy(x = start + advance, width = width), value, ink, size, role = role)
            } else text(box.inset(2), value, ink, size, true, role)
        }

        private fun button(box: WorkbenchArea, id: String, value: Component, primary: Boolean = false,
                           active: Boolean = false, enabled: Boolean = true, icon: String? = null, click: () -> Unit) {
            if (interactive) dock.bind(box, MillenniumDockAction(id, value, click.takeIf { enabled }))
            val hover = hot(box) && enabled
            val down = interactive && dock.down(box)
            val prominent = primary && enabled
            val light = touch.value(id, hover, down)
            if (prominent) box.primary(g, hover, down, light)
            else box.control(g, hover, down, active, light)
            val symbol = icon ?: when {
                id.startsWith("confirm:") -> "millennium/confirm"
                id == "cancel" -> "millennium/cancel"
                id == "close" || id == "stellar.back" -> "millennium/back"
                else -> null
            }
            val ink = when {
                prominent -> M_TITLE
                !enabled -> M_MUTED
                active || hover -> M_TITLE
                else -> M_TEXT
            }
            caption(box, value, symbol, ink, if (prominent) em + 1 else em, if (prominent) Role.ACTION else Role.BODY)
            if (hot(box) && tip == null && !enabled) tip = value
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
            val search = heading()
            tabs()
            if (graphVisible) {
                if (a.showBranches) branches()
                graph()
            }
            if (showingDetail) detail()
            footer()
            if (searching) {
                interactive = true
                g.flush()
                g.pose().pushPose()
                try {
                    g.pose().translate(0f, 0f, 32f)
                    results(search)
                    g.flush()
                } finally { g.pose().popPose() }
                return
            }
            requested?.let { intent ->
                requested = null
                val candidate = proposal()
                if (interactive && intent == candidate && actions.snapshot?.let(intent::available) == true) {
                    review(intent)
                } else {
                    receipt = techText(issue ?: if (intent == candidate) "receipt.offline" else "receipt.stale")
                    receiptUntil = now + 5_000
                    receipt?.let(::say)
                    MillenniumTechSounds.play("locked")
                }
            }
            if (!interactive) {
                interactive = true
                g.flush()
                g.pose().pushPose()
                try {
                    g.pose().translate(0f, 0f, 32f)
                    if (modal != "readings") {
                        val alpha = if (MillenniumGlass.reduceTransparency) 255 else 118 + (77 * reveal).toInt()
                        g.fill(a.frame.x, a.frame.y, a.frame.right, a.frame.bottom, (alpha shl 24) or 0x050817)
                    }
                    g.flush()
                    when {
                        modal == "readings" -> {
                            val shell = MillenniumLayout(g.guiWidth(), g.guiHeight(), a.notice)
                            MillenniumBenchFrame(shell, g, letters, mx, my, dock, touch)
                                .readings(actions.snapshot, actions.stale, reveal, ::back)
                        }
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

        private fun tool(box: WorkbenchArea, id: String, label: Component, icon: String? = null,
                         active: Boolean = false, enabled: Boolean = true, iconOnly: Boolean = false, run: () -> Unit) {
            if (interactive) dock.bind(box, MillenniumDockAction(id, label, run.takeIf { enabled }))
            val hover = hot(box) && enabled
            val down = interactive && enabled && dock.down(box)
            val light = touch.value(id, hover, down)
            val projection = id.startsWith("map:")
            val locate = id == "nextReady"
            val ink = when {
                !enabled -> M_MUTED
                locate || hover || down -> M_TITLE
                active -> M_ACCENT
                else -> M_TEXT
            }
            if (locate || projection && active) {
                box.control(g, hover, down, enabled, light)
            } else {
                box.tab(g, hover, down, active, M_ACCENT)
                box.reflection(g, light)
            }
            if (iconOnly && icon != null) benchGlyph(g, icon, box, minOf(12, box.height - 5), ink)
            else caption(box, label, icon, ink, if (projection || locate) em else em - 1,
                if (projection || locate) Role.ACTION else Role.BODY)
            if (hot(box)) tip = label
            focus(box)
        }

        private fun heading(): WorkbenchArea {
            val a = layout
            a.header.glass(g)
            val head = a.heading
            val backWidth = if (a.wide) 54 else 36
            val back = head.copy(x = head.right - backWidth, width = backWidth)
            val w = if (a.wide) 66 else head.height + 2
            val mode = head.copy(x = back.x - w - 3, width = w)
            val sw = (head.width / 5).coerceIn(65, 190)
            val search = head.copy(x = mode.x - sw - 4, width = sw)
            val dw = (head.width / 5).coerceAtMost(200)
            val data = head.copy(x = search.x - dw - 4, width = dw)
            val left = head.copy(width = data.x - head.x - 4)
            val logo = if (a.wide) head.height + 4 else 0
            if (logo > 0) benchGlyph(g, "millennium/system", left.copy(width = head.height), head.height - 3, techGold)
            val title = left.copy(x = left.x + logo, width = left.width - logo, height = a.titleHeight)
            text(title, if (a.wide) techText("wb.title") else techText("wb.compact"), M_TITLE,
                if (a.roomy) 14 else 11, role = Role.TITLE)
            val sub = title.copy(y = title.bottom, height = left.bottom - title.bottom)
            val note = when {
                issue != null -> techText(issue)
                plan.pending -> techText(if (plan.result == "timeout") "receipt.timeout" else "pending")
                now < receiptUntil && receipt != null && (work == null || plan.result !in setOf("accepted", "paused")) -> receipt
                access != "write" -> techText(if (access == "bind") "unbound" else access)
                else -> null
            }
            if (note == null && work != null && growth != null) {
                val label = pair(techName(work.node()), if (work.running()) growth.clock() else growth.state())
                if (interactive) dock.bind(sub, MillenniumDockAction("task:" + work.id(), label, { locate(work.node()) }))
                text(sub.copy(height = sub.height - 1), label, if (work.running()) M_ACCENT else M_WARN, 9)
                meter(sub.moved(0, 2), growth)
                if (hot(sub)) tip = growth.shortage() ?: label
                focus(sub)
            } else {
                val summary = if (a.wide && growth != null && progress != null)
                    pair(pair(techText("grade", gradeNumber(growth.grade)), stellarName(growth.grade)), progress) else progress
                text(sub, note ?: summary ?: techText("refresh"), if (note == null) M_MUTED
                    else if (plan.result == "success" && access == "write") M_ACCENT else M_WARN, 9)
            }
            if (interactive) dock.bind(data, MillenniumDockAction("data", amount, { show("rules") }))
            if (a.wide && carry != null) {
                text(data.copy(height = data.height / 2), amount, M_ACCENT, em, true, Role.FIGURE)
                text(data.copy(y = data.y + data.height / 2, height = data.height / 2), carry, M_MUTED, 9, true)
            } else text(data, tech?.let { techText("wb.points", it.points()) } ?: amount, M_ACCENT, 10, true)
            if (hot(data)) tip = carry?.let { pair(amount, it) } ?: amount
            focus(data)
            if (interactive) dock.bind(search, MillenniumDockAction("search", techText("wb.search"), ::beginSearch))
            search.control(g, hot(search), dock.down(search), searching)
            val field = search.inset(2)
            if (searching) {
                var shown = query
                while (shown.isNotEmpty() && letters.width(font, Component.literal(shown + "│"), 10, Role.BODY) > field.width)
                    shown = shown.drop(1)
                text(field, Component.literal(shown + "│"), M_TITLE, 10)
            } else {
                val glyph = if (field.width >= 90) 18 else 0
                if (glyph != 0) benchGlyph(g, "locate", field.copy(width = glyph), 12, M_MUTED)
                text(field.copy(x = field.x + glyph, width = field.width - glyph), techText("wb.search"), M_MUTED,
                    10, center = glyph == 0)
            }
            if (hot(search)) tip = techText("wb.keys")
            focus(search)
            tool(mode, "immerse", techText(if (immersive) "wb.leave" else "wb.immerse"), "immersion",
                immersive, iconOnly = !a.wide) {
                immersive = !immersive
                detailOpen = false
                MillenniumTechSounds.play("select")
                dock.cancel()
            }
            tool(back, "back", techText("up"), "millennium/back") { back() }
            return search
        }

        private fun results(search: WorkbenchArea) {
            val rowHeight = if (layout.roomy) 27 else 22
            val count = minOf(matches.size.coerceAtLeast(1), 6)
            val width = minOf(layout.frame.width, 347)
            val box = WorkbenchArea(maxOf(layout.frame.x, search.right - width), search.bottom + 1,
                width, rowHeight * count + 4)
            MillenniumGlass.draw(g, box, 3, 0f)
            box.seam(g, true, reveal)
            dock.bind(search, MillenniumDockAction("search", techText("wb.search"), { replaceQuery = true }))
            if (replaceQuery) TerminalActionStyle.focus(g, search.x, search.y, search.width, search.height, 4f)
            if (matches.isEmpty()) text(box.inset(3), techText("wb.empty"), M_MUTED, center = true)
            val first = (cursor - count + 1).coerceAtLeast(0)
            for ((i, id) in matches.drop(first).take(count).withIndex()) {
                val cell = box.inset(2).copy(y = box.y + 2 + i * rowHeight, height = rowHeight - 1)
                val node = requireNotNull(MillenniumTech.node(id))
                val status = tech?.status(id) ?: "unknown"
                val missing = node.prerequisites().firstOrNull { tech?.has(it) != true }
                val condition = when {
                    issue != null -> techText(issue)
                    work?.node() == id && growth != null -> growth.clock()
                    missing != null -> techName(missing)
                    status == "locked" && node.gate().isNotEmpty() -> techText("gate." + node.gate())
                    status == "done" -> techText(id.first().toString())
                    else -> techText("price", node.cost())
                }
                val label = if (work?.node() == id && growth != null) growth.state() else techText(issue ?: status)
                val caption = pair(techName(id), pair(label, condition))
                dock.bind(cell, MillenniumDockAction("lookup:$id", caption, { locate(id) }))
                cell.control(g, hot(cell), dock.down(cell), cursor == first + i,
                    touch.value("lookup:$id", hot(cell), dock.down(cell)))
                val w = cell.width / 3
                text(cell.copy(x = cell.x + 4, width = w - 5), techName(id), techColor(id[0]), 10)
                text(cell.copy(x = cell.x + w, width = w), label, M_TEXT, 9, true)
                text(cell.copy(x = cell.right - w, width = w - 5), condition, M_MUTED, 9, right = true)
                if (hot(cell)) tip = caption
            }
        }

        private fun next() {
            if (work != null) { locate(work.node()); return }
            val ready = MillenniumTech.nodes().map { it.id() }.filter { tech?.status(it) == "ready" }
            if (ready.isNotEmpty()) {
                locate(ready[(ready.indexOf(selected) + 1) % ready.size])
                return
            }
            receipt = techText(if (growth?.complete == true) "complete" else "wb.none")
            receiptUntil = now + 4_000
            receipt?.let(::say)
            MillenniumTechSounds.play("locked")
        }

        private fun tabs() {
            val a = layout
            a.projections.glass(g)
            a.services.glass(g)
            a.locate.glass(g)
            fun map(line: Boolean) {
                engineering = line
                camera.reset()
                detailOpen = false
                dock.cancel()
                MillenniumTechSounds.play("branch")
            }
            if (a.graphical) {
                tool(a.projection(0), "map:star", techText("wb.star"), "chart", !engineering) { map(false) }
                tool(a.projection(1), "map:line", techText("wb.line"), "network", engineering) { map(true) }
            } else {
                text(a.projections, techText("wb.branches"), M_ACCENT, 10, true)
            }
            val structure = a.service(0)
            val icons = structure.width < 54
            tool(structure, "structure", techText("upgrade"), "layers", enabled = growth != null,
                iconOnly = icons) { show("structure") }
            if (!icons && hot(structure) && growth != null) tip = pair(growth.star.current(), protection(growth.grade))
            tool(a.service(1), "compare", techText("compare"), "archive", enabled = growth != null,
                iconOnly = icons) { show("compare") }
            tool(a.service(2), "rules", techText("rules"), "guide", iconOnly = icons) { show("rules") }
            tool(a.locate, "nextReady", techText(if (a.wide) "wb.locate" else "wb.next"),
                "locate", enabled = growth != null) { next() }
        }

        private fun branches() {
            val rail = layout.rail
            val side = layout.wide
            val stage = if (side) (rail.height * 31 / 100).coerceAtMost(168) else 0
            val group = if (side) rail.copy(height = rail.height - stage - 5) else rail
            group.glass(g, true)
            val h = if (layout.roomy) 25 else 15
            if (side) {
                benchGlyph(g, "navigation", group.copy(x = group.x + 5, width = 14, height = h), 11, M_ACCENT)
                text(group.copy(x = group.x + 22, width = group.width - 27, height = h),
                    techText("wb.branches"), M_TITLE, em, role = Role.ACTION)
            }
            val per = (group.height - h - 4) / 4
            val metrics = listOf(MillenniumMetric.HELIUM, MillenniumMetric.GENERATION, MillenniumMetric.DEUTERIUM)
            "*gcs".forEachIndexed { i, key ->
                val box = if (side) WorkbenchArea(group.x + 4, group.y + h + i * per, group.width - 8, per - 2)
                    else group.copy(x = group.x + i * group.width / 4, width = group.width / 4 - 1)
                val label = techText(if (key == '*') "all" else key.toString())
                val color = if (key == '*') M_ACCENT else techColor(key)
                if (interactive) dock.bind(box, MillenniumDockAction("filter:$key", label, {
                    filter = key
                    select(if (key == '*' || selected[0] == key) selected else key + "1", false, "branch")
                }))
                if (side) {
                    if (key == filter || hot(box)) box.control(g, hot(box), dock.down(box), key == filter)
                    val ids = layout.allNodes.filter { key == '*' || key == it.id[0] }
                    val done = ids.count { tech?.has(it.id) == true }
                    val title = box.inset(3).copy(height = if (box.height > 39) box.height / 2 - 3 else 14)
                    val icon = if (box.width > 109) 17 else 0
                    if (icon > 0) benchGlyph(g, if (key == '*') "chart" else "millennium/" + key + "1",
                        title.copy(width = icon), 13, color)
                    val tail = minOf(title.width / 3, 34)
                    text(title.copy(x = title.x + icon, width = title.width - icon - tail), label, color, em)
                    text(title.copy(x = title.right - tail, width = tail), if (tech == null) techText("unknown")
                        else Component.literal("$done/" + ids.size), M_MUTED, 9, right = true)
                    val y = title.bottom + 1
                    g.fill(title.x, y, title.right, y + 2, M_LINE)
                    if (done > 0) g.fill(title.x, y, title.x + done * title.width / ids.size, y + 2, color)
                    val stats = actual ?: tech
                    val info = if (i == 0) techText("wb.merge") else if (stats == null) techText("unknown")
                        else metrics[i - 1].let { techText("overview.$key", labelAmount(it, it.read(stats))) }
                    if (box.bottom - y >= 14) text(title.copy(y = y + 3, height = box.bottom - y - 4), info, M_MUTED, 9)
                    if (hot(box)) tip = pair(label, info)
                } else {
                    box.tab(g, hot(box), dock.down(box), key == filter, color)
                    text(box, label, color, 10, true)
                }
                focus(box)
            }
            val model = growth ?: return
            if (!side) return
            val pane = rail.copy(y = rail.bottom - stage, height = stage)
            pane.glass(g, true)
            val level = (model.grade + 1).coerceAtMost(6)
            val left = minimumStudies.getValue(level) - model.count
            val top = pane.inset(4).copy(height = h)
            val note = if (work != null) model.state() else if (left > 0) techText("wb.needed", left) else techText("done")
            text(top.copy(width = top.width / 2), techText(if (model.grade == 6) "here" else "wb.stage"), M_TITLE, 10)
            text(top.copy(x = top.x + top.width / 2, width = top.width / 2), note, M_MUTED, 9, right = true)
            val foot = top.copy(y = pane.bottom - h - 4)
            button(foot, "stage", techText("upgrade"), icon = "layers") { show("structure") }
            val mid = top.copy(y = top.bottom, height = foot.y - top.bottom)
            val w = minOf(mid.width / 3, mid.height)
            drawMillenniumStar(g, mid.copy(width = w), level)
            val layer = mid.copy(x = mid.x + w, width = mid.width - w, height = mid.height / 2)
            text(layer, techText("step.$level", gradeNumber(level)), techGold, em)
            text(layer.moved(0, layer.height), stellarName(level), M_MUTED, 9)
            if (interactive) dock.bind(mid, MillenniumDockAction("stage:preview", gradeName(level), { show("structure") }))
            focus(mid)
        }

        private fun mark(x: Int, y: Int, state: String, ink: Int, badge: Boolean = false, size: Int = 10) {
            val color = when (state) { "done" -> if (badge) M_SURFACE else M_ACCENT; "short" -> M_WARN; else -> ink }
            TerminalIcons.drawIfPresent(g, "millennium/" + techMark(state), x - size / 2, y - size / 2, size, color)
        }

        private fun graph() {
            val a = layout
            val area = a.graph
            a.canvas.plate(g, if (MillenniumGlass.reduceTransparency) M_SURFACE else 0x58061523, M_LINE)
            area.clipped(g) {
                if (a.graphical) drawTechLinks(g, a, tech, selected, dock, if (interactive) mx else -1, my,
                    pulse, work?.node(), links, unfold)
                for (node in a.allNodes) {
                    val id = node.id
                    val cell = node.cell
                    if (!cell.overlaps(area)) continue
                    val state = if (work?.node() == id) "working" else tech?.status(id) ?: "unknown"
                    val name = techName(id)
                    val caption = pair(name, if (work?.node() == id && growth != null) growth.state() else techText(issue ?: state))
                    val target = if (area.contains(cell)) cell else {
                        val x = maxOf(cell.x, area.x)
                        val y = maxOf(cell.y, area.y)
                        WorkbenchArea(x, y, minOf(cell.right, area.right) - x, minOf(cell.bottom, area.bottom) - y)
                    }
                    if (interactive) dock.bind(target, MillenniumDockAction("node:$id", caption, { pick(node) }))
                    val active = id == selected
                    val color = when {
                        node !in a.nodes -> 0xff637a94.toInt()
                        active -> techGold
                        state == "done" -> M_ACCENT
                        state == "locked" || state == "unknown" -> M_MUTED
                        else -> techColor(id[0])
                    }
                    if (a.graphical) {
                        val size = (node.radius * if (id == "x") 1.51 else 1.13).toInt().coerceAtLeast(7)
                        val icon = WorkbenchArea(node.x - size / 2, node.y - size / 2, size, size)
                        if (id == "x") drawMillenniumStar(g, icon, 6)
                        else benchGlyph(g, "millennium/$id", icon, size, color)
                        val label = cell.copy(y = cell.bottom - 11, height = 11)
                        val w = minOf(label.width, letters.width(font, name, em, Role.ACTION) + 6)
                        g.fill(node.x - w / 2, label.y, node.x + w / 2, label.bottom, 0xe1071325.toInt())
                        text(label, name, if (active || node !in a.nodes) color else if (state == "locked") M_MUTED else M_TEXT,
                            em, true, if (active) Role.ACTION else Role.BODY)
                        mark(node.x + node.radius * 3 / 4, node.y + node.radius * 2 / 3, state, color, badge = true,
                            size = node.radius.coerceIn(6, 10))
                    } else {
                        cell.control(g, hot(cell), dock.down(cell), active,
                            touch.value("node:$id", hot(cell), dock.down(cell)))
                        val light = pulse?.light(id) ?: 0.0
                        if (light > 0.0)
                            g.fill(cell.x, cell.bottom - 2, cell.x + (cell.width * light).toInt(), cell.bottom, color)
                        val size = minOf(14, cell.height - 2)
                        TerminalIcons.drawIfPresent(g, "millennium/$id", cell.x + 3, cell.y + (cell.height - size) / 2, size, color)
                        text(cell.copy(x = cell.x + 6 + size, width = cell.width - 22 - size), name,
                            if (active || node !in a.nodes) color else M_TEXT, 10)
                        mark(cell.right - 8, cell.y + cell.height / 2, state, color)
                    }
                    if (hot(target)) tip = caption
                    focus(target)
                }
            }
            val strip = a.legend ?: return
            val w = minOf(83, strip.width / 4)
            listOf("done", "ready", "locked", "short").forEachIndexed { i, state ->
                val box = strip.copy(x = strip.x + strip.width / 2 + (i - 2) * w, width = w)
                val label = techText(state)
                val labelWidth = minOf(w - 16, letters.width(font, label, 9, Role.BODY))
                val x = box.x + (w - labelWidth - 13) / 2
                mark(x + 5, box.y + box.height / 2, state, if (state == "ready") M_ACCENT else M_MUTED)
                text(box.copy(x = x + 13, width = labelWidth), label, M_MUTED, 9)
            }
        }

        private fun footer() {
            val a = layout
            a.tray.glass(g)
            fun divider(left: Int, right: Int) {
                val x = (left + right) / 2
                g.fill(x, a.tray.y + 4, x + 1, a.tray.bottom - 4, M_LINE)
            }
            divider(a.readout(1).right, a.view(0).x)
            if (a.graphical) divider(a.view(2).right, a.fit.x)
            divider(if (a.graphical) a.zoomIn.right else a.view(1).right, a.setting(0).x)
            fun changed() { MillenniumTechSounds.play("select"); dock.cancel() }
            tool(a.readout(0), "gt", wb("readings"), "millennium/data", iconOnly = true) { show("readings") }
            tool(a.readout(1), "report", wb("report"), "millennium/structure",
                enabled = growth != null, iconOnly = true) {
                show("structure", report = true)
            }
            tool(a.setting(0), "motion", techText("wb.motion"), "render", effects && !MillenniumGlass.reduceMotion,
                !MillenniumGlass.reduceMotion, iconOnly = true) { effects = !effects; changed() }
            tool(a.setting(1), "sound", MillenniumTechSounds.toggleLabel,
                "millennium/" + MillenniumTechSounds.icon, iconOnly = true, run = MillenniumTechSounds::toggle)
            val auto = MillenniumSky.theme() == 7
            val skyHint = if (auto) pair(wb("sky"), skyTitle(sky)) else
                Component.translatable("gt_shanhai.millennium.ui.shell.sky_tip", skyTitle(MillenniumSky.theme()),
                    skyTitle(MillenniumSky.nextTheme()), Component.empty())
            tool(a.setting(2), "sky", skyHint, "millennium/orbit", iconOnly = true) {
                if (auto) MillenniumResearchSky.change(Util.getMillis(), true) else MillenniumSky.cycle()
                changed()
            }
            val icons = a.view(0).width < 42
            tool(a.view(0), "bough", techText("wb.rail"), "navigation", a.showBranches && graphVisible, iconOnly = icons) {
                branchesOpen = immersive || !graphVisible || !branchesOpen
                detailOpen = false
                immersive = false
                changed()
            }
            tool(a.view(1), "pane", techText("wb.pane"), "workbench_panels", showingDetail, iconOnly = icons) {
                if (a.singlePane) detailOpen = !showingDetail else inspect = !showingDetail
                immersive = false
                changed()
            }
            if (!a.graphical) return
            tool(a.view(2), "links", techText("wb.path"), "link", links, iconOnly = icons) { links = !links; changed() }
            tool(a.fit, "fit", techText("wb.fit"), "fit", iconOnly = true) { camera.reset(); detailOpen = false; changed() }
            button(a.zoomOut, "chartZoom:-1", Component.literal("−"),
                enabled = graphVisible && camera.zoom > camera.minimum(a.graph)) { zoom(-1) }
            button(a.zoomIn, "chartZoom:1", Component.literal("+"), enabled = graphVisible && camera.zoom < 2.6) { zoom(1) }
            text(a.zoomLabel, Component.literal((camera.zoom * 100 + .5).toInt().toString() + "%"), M_TEXT, 10, true, Role.FIGURE)
            if (hot(a.zoomLabel)) tip = techText("wb.keys")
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
            val color = if (selected == "x") techGold else techColor(selected[0])
            val wide = !layout.singlePane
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
                "done" -> M_ACCENT
                "short" -> M_WARN
                "ready" -> color
                else -> M_MUTED
            }
            val statusLabel = if (onSite && growth != null) growth.state() else techText(issue ?: status)
            val statusWidth = letters.width(font, statusLabel, em, Role.BODY)
            if (statusWidth + 14 <= statusBox.width && issue == null && !onSite)
                mark(statusBox.right - statusWidth - 8, statusBox.y + statusBox.height / 2, status, statusInk)
            text(statusBox, statusLabel, statusInk, em, right = true)
            val name = title.copy(y = title.bottom + 2, height = if (large) 29 else 19)
            if (wide) {
                val size = name.height - 2
                benchGlyph(g, "millennium/$selected", name.copy(width = size), size, color)
                text(name.copy(x = name.x + size + 5, width = name.width - size - 5), techName(selected), M_TITLE,
                    if (large) 19 else 15, role = Role.TITLE)
            }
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
                if (growth != null && onSite) {
                    text(row(), growth.forecast(), M_ACCENT, 10)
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
                        val cell = row(if (large) 37 else rowH)
                        if (viewport.contains(cell)) {
                            val current = profile == tech.profile()
                            val active = profile == (proposedProfile ?: tech.profile())
                            val enabled = access == "write" && !plan.pending && !actions.pending && work == null
                            val label = pair(profileName(profile), effect)
                            val action = MillenniumDockAction("profile:$profile", label, if (!enabled) null else ({
                                proposedProfile = profile
                                MillenniumTechSounds.play("select")
                                say(label)
                            }))
                            if (interactive) dock.bind(cell, action)
                            val ink = if (current) M_ACCENT else if (active) techGold else M_TEXT
                            cell.control(g, hot(cell) && enabled, dock.down(cell), active)
                            if (active || current) g.fill(cell.x, cell.y + 2, cell.x + 2, cell.bottom - 2, ink)
                            val content = cell.copy(x = cell.x + 6, width = cell.width - 23)
                            if (large) {
                                text(content.copy(height = 18), profileName(profile), ink, em, role = Role.ACTION)
                                text(content.copy(y = content.y + 17, height = 16), effect, M_MUTED, 10)
                            } else text(content, label, ink, 10)
                            if (current) mark(cell.right - 9, cell.y + cell.height / 2, "done", ink)
                            else text(cell.copy(x = cell.right - 15, width = 12), Component.literal("›"), ink, 12, true)
                            if (hot(cell)) tip = label
                            focus(cell)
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
                if (growth != null && work == null && status in setOf("ready", "short")) {
                    val hint = growth.forecast()
                    if (growth.building) {
                        y += if (large) 7 else 2
                        val box = row(if (large) 40 else 18)
                        val caption = pair(techText("wb.building"), hint)
                        if (viewport.contains(box)) {
                            if (interactive) dock.bind(box, MillenniumDockAction("stage:detail", caption, { show("structure") }))
                            box.control(g, hot(box), dock.down(box), false)
                            g.fill(box.x, box.y + 1, box.x + 1, box.bottom - 1, techGold)
                            benchGlyph(g, "layers", box.copy(width = 22), 13, techGold)
                            val body = box.copy(x = box.x + 23, width = box.width - 36)
                            if (large) {
                                text(body.copy(height = 19), techText("wb.building"), techGold, 11, role = Role.ACTION)
                                text(body.copy(y = body.y + 18, height = 18), hint, M_MUTED, 10)
                            } else text(body, hint, techGold, 10)
                            text(box.copy(x = box.right - 13, width = 11), Component.literal("›"), techGold, 13, true)
                            if (hot(box)) tip = caption
                            focus(box)
                        }
                    } else text(row(), hint, M_MUTED, 10)
                }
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
                    techText("price", selectedNode.cost()), techGold, 14, role = Role.FIGURE, right = true)
            } else text(cost, balance, if (access == "write") M_ACCENT else M_WARN)
            if (hintH > 0 && afterCost != null) {
                text(inner.copy(y = button.bottom, height = hintH), pair(afterCost, techText("next")), M_MUTED, 10, true)
            }
            val id = "review:$proposal"
            val label = when {
                work != null && !onSite -> techText("locate", techName(work.node()))
                proposal?.action == "research" && growth?.building == true -> techText("wb.build", techName(selected))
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
                button(button, requireNotNull(primaryId), label, primary = true, icon = "locate") { select(work.node(), true) }
                return
            }
            val guide = proposal == null && issue == null && work == null && !plan.pending && access == "write"
            if (guide && status == "done") {
                primaryId = "compare:node"
                button(button, requireNotNull(primaryId), techText("wb.compare"), primary = true, icon = "archive") {
                    show("compare")
                }
                return
            }
            if (guide && status == "short" && tech != null) {
                primaryId = "rules:short"
                button(button, requireNotNull(primaryId), techText("wb.missing", selectedNode.cost() - tech.points()),
                    primary = true, icon = "guide") {
                    show("rules")
                }
                return
            }
            if (guide && status == "locked") {
                val missing = selectedNode.prerequisites().firstOrNull { tech?.has(it) != true }
                if (missing != null) {
                    primaryId = "requires:$missing"
                    button(button, requireNotNull(primaryId), techText("wb.locked", techName(missing)),
                        primary = true, icon = "link") { select(missing, true) }
                } else {
                    primaryId = "recipe:$selected"
                    button(button, requireNotNull(primaryId), techText("wb.recipe"), primary = true, icon = "millennium/recipe") {
                        MillenniumTechSounds.play("select")
                        onRecipe(selected)
                    }
                }
                return
            }
            primaryId = id.takeIf { proposal != null }
            val symbol = when (proposal?.action) {
                "bind" -> "archive"
                "research" -> "chart"
                "tune" -> "millennium/settings"
                "pause" -> "millennium/pause"
                "resume" -> "millennium/resume"
                else -> null
            }
            button(button, id, label, primary = proposal?.action != "pause", enabled = proposal != null, icon = symbol) {
                if (proposal != null) review(proposal)
            }
        }

        private fun review(proposal: MillenniumProposal) {
            if (record == null || plan.pending || actions.pending || actions.stale) return
            plan.review(proposal, record)
            if (plan.quote != proposal) return
            if (proposal.action == "pause" || proposal.action == "resume") {
                submit()
                return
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
            MillenniumGlass.draw(g, box, 3, 0f)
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
            MillenniumGlass.draw(g, a.dialog, 3, 0f)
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
            MillenniumGlass.draw(g, a.dialog, 3, 0f)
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
