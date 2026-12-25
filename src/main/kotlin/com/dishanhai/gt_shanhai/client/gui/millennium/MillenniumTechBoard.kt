package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.client.gui.terminal.AnnouncementTypeface
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalActionStyle
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalIcons
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalScroll
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalTypography
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalTypography.Role
import com.dishanhai.gt_shanhai.client.renderer.preview.MillenniumSky
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumResearch
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumFuel
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTech
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTelemetry.Research
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumWork
import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea
import com.mojang.blaze3d.systems.RenderSystem
import net.minecraft.Util
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import org.lwjgl.glfw.GLFW.*

internal fun techText(key: String, vararg args: Any) =
    Component.translatable("gt_shanhai.millennium.ui.research." + key, *args)

internal fun techColor(branch: Char) = when (branch) {
    'g' -> techGold
    'c' -> 0xff91caff.toInt()
    's' -> 0xffc3afff.toInt()
    else -> M_GOOD
}

internal fun techMark(state: String) = when (state) {
    "ready" -> "plus"
    "done" -> "yes"
    "short" -> "clock"
    "working" -> "work"
    "held" -> "pause"
    "locked" -> "locked"
    else -> "data"
}

internal fun techName(id: String) = techText("node.$id")

internal fun researchQuery(input: String) = input.asSequence()
    .filter { !it.isISOControl() && it != '§' && !it.isSurrogate() }
    .take(64)
    .joinToString("")

/** 完整图签优先于同名词根。相同优先级沿用图谱顺序，空查询也保持该顺序。 */
internal fun researchMatches(query: String, label: (String) -> String): List<String> {
    val term = query.trim()
    val nodes = MillenniumTech.nodes()
    if (term.isEmpty()) return nodes.map { it.id() }
    return nodes.mapNotNull { node ->
        val id = node.id()
        val full = label("node.$id")
        val short = label("short.$id")
        val rank = when {
            id.equals(term, true) || full.equals(term, true) || short.equals(term, true) -> 0
            full.startsWith(term, true) || short.startsWith(term, true) -> 1
            id.contains(term, true) || full.contains(term, true) || short.contains(term, true) -> 2
            label(id[0].toString()).contains(term, true) || label("effect.$id").contains(term, true) ||
                node.gate().isNotBlank() && label("gate." + node.gate()).contains(term, true) -> 3
            else -> return@mapNotNull null
        }
        id to rank
    }.sortedBy { it.second }.map { it.first }
}

private fun profileName(id: String) = techText("profile.$id")
private fun labelAmount(metric: MillenniumMetric, value: Long) = quantity(value, metric.unit)
private fun pair(a: Component, b: Component) = Component.empty().append(a).append("   ").append(b)
private val atlasSky = ResourceLocation("gt_shanhai", "textures/gui/millennium/research_sky.png")
private val minimumStudies = (1..6).associateWith { level ->
    (0..MillenniumTech.nodes().size).first { MillenniumWork.gradeFor(it) == level }
}

/** 倒计时和余额可以快于提示延迟更新，计时只跟随控件。 */
internal class MillenniumHintDelay {
    private var owner: Any? = null
    private var due = 0L

    fun ready(target: Any?, now: Long): Boolean {
        if (owner != target) {
            owner = target
            due = now + 390L
        }
        return target != null && now >= due
    }

    fun reset() { owner = null }
}

/** Full-viewport child of Control, with its own focus scope. Never replaces the native container. */
internal class MillenniumTechBoard(private val letters: TerminalTypography, private val actions: MillenniumActions) {
    val plan = MillenniumTechPlan()
    private val motion = MillenniumTechMotion()
    private val chartCue = MillenniumMotion.Cue<Boolean>(520L)
    private val focusCue = MillenniumMotion.Cue<String>(240L)
    private val layerCue = MillenniumMotion.Cue<String>(180L)
    private val touch = MillenniumMotion.Touch()
    val dock = MillenniumDock()
    var visible = false
        private set
    private lateinit var layout: MillenniumTechLayout
    private data class Geometry(val width: Int, val height: Int, val notice: WorkbenchArea?, val filter: Char,
                                val engineering: Boolean, val branches: Boolean, val inspect: Boolean,
                                val immersive: Boolean, val camera: MillenniumTechCamera.Bookmark)
    private var geometry: Geometry? = null
    private var returnOffset = 0
    private var returnFocus: String? = null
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
    private val track = TerminalScroll()
    private var controlsLive = false
    private var primaryId: String? = null
    private val hintDelay = MillenniumHintDelay()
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
        focusCue.reset()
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
        hintDelay.reset()
    }

    fun back() {
        // 从结构预览进入时，Esc 可能先于科技树的第一帧到达。
        if (!::layout.isInitialized || requested != null) {
            leave()
            return
        }
        if (pan != null || track.dragging) {
            cancelGesture()
            return
        }
        track.hide()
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
            modal.isNotEmpty() || plan.quote != null -> {
                interrupt()
                offset = returnOffset
                dock.restore(returnFocus)
                return
            }
            immersive -> { immersive = false; dock.cancel() }
            detailOpen && layout.singlePane -> { detailOpen = false; dock.cancel() }
            camera.zoom != 1.0 || camera.x != 0.0 || camera.y != 0.0 -> { camera.reset(); dock.cancel() }
            filter != '*' -> { filter = '*'; dock.cancel() }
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
        if (filter != '*' && filter != id[0]) filter = '*'
        selected = id
        track.hide()
        hintDelay.reset()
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
        if (track.dragging) offset = track.cancel()
        track.hide()
        hintDelay.reset()
        pan?.let { camera.move(layout.graph, it.dx, it.dy) }
        pan = null
        dragging = false
        compactTap = null
        repeatPress = null
        previousPick = ""
        dock.cancel()
    }

    // 标注共用同一节点的焦点和按压身份。平移和双击始终用原始指针坐标。
    private inline fun <T> dockPoint(x: Double, y: Double, handle: (Double, Double) -> T): T {
        val node = if (free && graphVisible) layout.calloutAt(x, y) else null
        return if (node == null) handle(x, y) else handle(node.x.toDouble(), node.y.toDouble())
    }

    fun press(x: Double, y: Double, button: Int) {
        if (!controlsLive || pan != null || track.dragging) return
        hintDelay.reset()
        val tap = compactTap
        compactTap = null
        if (button == 0 && free && !graphVisible && tap?.repeats(layout, selected, x, y, Util.getMillis()) == true) {
            // Capture before the dock can arm the newly exposed Pause or Resume action.
            repeatPress = tap
            dock.cancel()
            return
        }
        if (!graphVisible || !layout.graph.contains(x, y)) previousPick = ""
        if (button == 0 && !searching && track.press(x, y)) {
            dock.cancel()
            offset = track.position
            return
        }
        if (button == 0) {
            val hit = dockPoint(x, y) { px, py -> dock.press(px, py) }
            if (!hit && searching) {
                closeSearch()
                return
            }
        }
        if ((button == 0 || button == 2) && free && graphVisible && layout.graphical && layout.graph.contains(x, y))
            pan = Pan(x, y, camera.x, camera.y, button)
    }

    fun drag(x: Double, y: Double, button: Int) {
        if (button == 0 && track.dragging) {
            offset = track.drag(y)
            return
        }
        if (button == 0 && repeatPress?.sameSpot(x, y) == false) repeatPress = null
        val p = pan
        if (p != null && button == p.button) {
            val dx = x - p.x
            val dy = y - p.y
            if (dragging || dx * dx + dy * dy >= 9.0) {
                if (!dragging) {
                    previousPick = ""
                    dock.cancel()
                }
                dragging = true
                camera.move(layout.graph, p.dx + dx, p.dy + dy)
                return
            }
        }
        if (button == 0) dockPoint(x, y, dock::drag)
    }

    fun release(x: Double, y: Double, button: Int) {
        if (button == 0 && track.dragging) {
            offset = track.drag(y, release = true)
            return
        }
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
            drag(x, y, button)
            pan = null
            dragging = false
        }
        if (button == 0 && controlsLive) {
            val wasMap = free && layout.singlePane && graphVisible && layout.graph.contains(x, y)
            dockPoint(x, y, dock::release)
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
        dock.restore(dock.focusId)
        hintDelay.reset()
    }

    fun scroll(x: Double, y: Double, delta: Double) {
        if (delta == 0.0 || !controlsLive || pan != null || track.dragging) return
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
        query = researchQuery(input)
        cursor = 0
        matches = researchMatches(query) { techText(it).string }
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
        if (pan != null || track.dragging) return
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
            GLFW_KEY_0, GLFW_KEY_KP_0 -> if (!dialog) { camera.reset(); dock.restore(dock.focusId) }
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
        if (modal.isEmpty()) rememberOrigin()
        track.hide()
        modal = layer
        offset = 0
        dock.cancel()
    }

    private fun rememberOrigin() {
        returnOffset = offset
        returnFocus = dock.bookmark(-1).second
    }

    /** Keep tracking requests if the user returns to Control before the reply arrives. */
    fun observe(suspended: Boolean) {
        if (!visible && !plan.tracking) return
        val now = Util.getMillis()
        val reviewing = plan.quote != null
        plan.update(actions.snapshot, now)
        if (reviewing && plan.quote == null) {
            // 快照使确认失效时，撤销这一层的按压和拖动，再恢复详情的位置。
            cancelGesture()
            offset = returnOffset
            dock.restore(returnFocus)
        }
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
        val current = Geometry(width, height, notice, filter, engineering, branchesOpen, inspect, immersive, camera.bookmark())
        if (current != geometry) {
            layout = MillenniumTechLayout(width, height, notice, filter, engineering, branchesOpen, inspect, immersive, camera)
            geometry = current.copy(camera = camera.bookmark())
        }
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
        touch.beginConfigured(now * 1_000_000L, MillenniumGlass.reduceMotion || !effects)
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
                track.hide()
                hintDelay.reset()
                if (suspended) letters.cellInk(g, client.font, Component.translatable("gt_shanhai.millennium.ui.shell.paused"),
                    layout.bottom, 10, M_MUTED, Role.BODY, true)
                return
            }
            val view = Frame(g, mx, my, record, now)
            view.draw()
            if (!view.scrollPainted) track.hide()
            dock.finish(keepFocus = plan.quote != null && dock.focusId == "cancel")
            val canHint = pan == null && !track.dragging && !dock.captured && mx >= 0
            if (hintDelay.ready(view.tipTarget.takeIf { canHint }, now)) view.drawHint()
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
        private val pulse = motion.frame(growth?.work, selected, now,
            MillenniumGlass.reduceMotion || MillenniumGlass.reduceTransparency || !effects)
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
        private val carry = tech?.let { techText("carry", it.carry(), MillenniumTech.UNITS_PER_POINT) }
        private val pad = if (layout.roomy) 16 else if (layout.wide) 9 else 6
        private val em = if (layout.roomy && layout.frame.width >= 880) 12 else if (layout.roomy) 11 else 10
        var tip: Component? = null
            private set
        var tipTarget: Any? = null
            private set
        var scrollPainted = false
            private set

        private fun showTip(target: Any, value: Component?) {
            tipTarget = if (value == null) null else target
            tip = value
        }

        fun drawHint() {
            val caption = tip ?: return
            val slot = if ((tipTarget as? String)?.startsWith("node:") == true) layout.nodeHint else null
            if (slot != null && letters.width(font, caption, 8, Role.BODY) <= slot.width - 6) {
                slot.plate(g, M_SURFACE, M_RULE)
                text(slot.inset(2), caption, M_TITLE, 10, center = true)
            } else g.renderTooltip(font, letters.selectedFace(caption, Role.BODY), mx, my)
        }

        private fun hot(box: WorkbenchArea) = interactive && box.contains(mx.toDouble(), my.toDouble())
        private fun text(box: WorkbenchArea, value: Component, color: Int = M_TEXT,
                         size: Int = em, center: Boolean = false, role: Role = Role.BODY, right: Boolean = false) {
            if (box.width < 1 || box.height < 1) return
            // Measure the resolved face. The terminal falls back as a whole for unsupported titles.
            val run = if (role == Role.TITLE) AnnouncementTypeface.heading(value) else value
            val fitted = letters.fittedEm(font, run, box.width, role, size, if (layout.roomy) 9 else 8)
            val shade = if (color == M_TITLE) 0xfffaf9f5.toInt() else color
            if (letters.cellInk(g, font, run, box, fitted, shade, role, center, right, outline = false) && hot(box)) showTip(box, value)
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
                prominent -> M_SURFACE
                !enabled -> M_MUTED
                active || hover -> M_TITLE
                else -> M_TEXT
            }
            caption(box, value, symbol, ink, if (prominent) em + 1 else em, if (prominent) Role.ACTION else Role.BODY)
            if (hot(box) && tip == null && !enabled) showTip(id, value)
            focus(box)
        }

        fun draw() {
            primaryId = null
            limit = 0
            val a = layout
            shadeTechBackdrop(g, a, sky == 1)
            dust()
            if (growth != null && growth.work.state() != lastWorkState) {
                lastWorkState = growth.work.state()
                if (work != null && !work.running() && work.state() != "paused") {
                    if (onSite && interactive) offset = 0
                    say(pair(growth.state(), growth.shortage() ?: techText("why." + work.state())))
                }
            }
            val atlas = a.atlas
            val search = if (atlas != null) atlasHeader(atlas) else heading().also { tabs() }
            if (graphVisible) {
                if (a.showBranches) branches()
                graph()
            }
            if (showingDetail) detail()
            if (atlas != null) atlasFooter(atlas) else footer()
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
                        modal == "options" -> options()
                        modal == "income" -> income()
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
                         active: Boolean = false, enabled: Boolean = true, iconOnly: Boolean = false,
                         display: Component = label, run: () -> Unit) {
            if (interactive) dock.bind(box, MillenniumDockAction(id, label, run.takeIf { enabled }))
            val hover = hot(box) && enabled
            val down = interactive && enabled && dock.down(box)
            val light = touch.value(id, hover, down)
            val projection = id.startsWith("map:")
            val locate = id.startsWith("nextReady:") && enabled
            val ink = when {
                !enabled -> M_MUTED
                locate -> M_SURFACE
                active -> M_GOLD
                hover || down -> M_TITLE
                else -> M_TEXT
            }
            if (projection && layout.wide) {
                if (active || hover || down)
                    g.fill(box.x, box.y, box.right, box.bottom, if (down) 0x41efb46a else 0x14efb46a)
                if (active) {
                    val length = ((box.width - 6) * (.62f + .38f * unfold)).toInt()
                    val start = box.x + (box.width - length) / 2
                    g.fill(start, box.bottom - 1, start + length, box.bottom, techGold)
                }
            } else if (locate && enabled) {
                box.primary(g, hover, down, light)
            } else {
                box.tab(g, hover, down, active, M_GOLD)
                box.reflection(g, light)
            }
            if (iconOnly && icon != null) benchGlyph(g, icon, box, minOf(12, box.height - 5), ink)
            else caption(box, display, icon, ink, if (projection || locate) em else em - 1,
                if (locate) Role.ACTION else Role.BODY)
            if (hot(box)) showTip(id, label)
            focus(box)
        }

        /** The approved chart uses one band of stardust. Retain the user's sky beneath it,
         * and fade it out with the sky when entering the unlit or high contrast mode. */
        private fun dust() {
            if (MillenniumGlass.reduceTransparency || MillenniumGlass.effectiveQuality == 0) return
            fun weight(theme: Int) = when (theme) { 2 -> 0f; 0 -> .84f; else -> .36f }
            val from = weight(MillenniumSky.previousTheme())
            val opacity = from + (weight(sky) - from) * MillenniumSky.transition()
            if (opacity <= 0f) return
            g.flush()
            RenderSystem.enableBlend()
            RenderSystem.defaultBlendFunc()
            RenderSystem.setShaderColor(1f, 1f, 1f, opacity)
            try {
                g.blit(atlasSky, 0, 0, g.guiWidth(), g.guiHeight(), 0f, 0f, 1440, 900, 1440, 900)
            } finally {
                RenderSystem.setShaderColor(1f, 1f, 1f, 1f)
                RenderSystem.disableBlend()
            }
        }

        private fun atlasHeader(bar: MillenniumAtlas): WorkbenchArea {
            val a = layout
            val band = a.header
            val end = g.guiWidth()
            g.fill(0, band.y - a.margin, end, band.bottom, 0xf0191917.toInt())
            g.fill(0, band.bottom - 1, end, band.bottom, M_RULE)
            val logo = minOf(band.height - 6, bar.brand.width / 3)
            benchGlyph(g, "millennium/system", bar.brand.copy(width = logo), logo, techGold)
            val head = bar.brand.copy(x = bar.brand.x + logo + 5, width = bar.brand.width - logo - 5)
            val name = head.copy(height = head.height * 55 / 100)
            text(name, Component.translatable("gt_shanhai.millennium.ui.shell.identity_short"), M_TITLE,
                if (a.roomy) 19 else 13, role = Role.TITLE)
            text(head.copy(y = name.bottom, height = head.bottom - name.bottom), techText("wb.compact"),
                M_MUTED, em - 1, role = Role.LABEL)
            projectionTabs(bar.star, bar.line)

            val data = bar.data
            val full = carry?.let { pair(amount, it) } ?: amount
            if (searching) {
                searchField(bar.input)
            } else {
                if (interactive) dock.bind(data, MillenniumDockAction("data", full, { show("income") }))
                if (hot(data)) {
                    data.tab(g, true, dock.down(data), false)
                    showTip(data, full)
                }
                val earned = tech?.let { techText("wb.next_point", it.carry(), MillenniumTech.UNITS_PER_POINT) }
                val dataWidth = letters.width(font, amount, em, Role.BODY) + 18
                val tickWidth = earned?.let { letters.width(font, it, em - 1, Role.LABEL) + 6 } ?: 0
                if (dataWidth + tickWidth <= data.width - 10) {
                    val first = data.copy(x = data.right - tickWidth - dataWidth - 6, width = dataWidth)
                    benchGlyph(g, "millennium/data", first.copy(width = 14), 13, techGold)
                    text(first.copy(x = first.x + 18, width = first.width - 18), amount, techGold)
                    if (earned != null) text(data.copy(x = first.right, width = tickWidth), earned, M_MUTED,
                        em - 1, role = Role.LABEL, right = true)
                } else if (earned != null) {
                    text(data.copy(height = data.height / 2), amount, techGold, em, true)
                    text(data.copy(y = data.y + data.height / 2, height = data.height / 2), earned, M_MUTED, em - 1, true)
                } else text(data, amount, techGold, em, true)
                focus(data)
                tool(bar.search, "search", techText("wb.search"), "locate", iconOnly = true, run = ::beginSearch)
            }
            tool(bar.rules, "rules", techText("rules"), "guide", iconOnly = true) { show("rules") }
            tool(bar.immerse, "immerse", techText(if (immersive) "wb.leave" else "wb.immerse"),
                if (immersive) "millennium/exit_fullscreen" else "millennium/fullscreen", immersive, iconOnly = true,
                run = ::toggleImmersion)
            g.fill(bar.back.x - 2, band.y + 5, bar.back.x - 1, band.bottom - 5, M_RULE)
            tool(bar.back, "back", techText("up"), "millennium/back") { back() }
            return bar.input
        }

        private fun toggleImmersion() {
            immersive = !immersive
            detailOpen = false
            MillenniumTechSounds.play("select")
            dock.cancel()
        }

        private fun projectionTabs(star: WorkbenchArea, line: WorkbenchArea) {
            fun map(next: Boolean) {
                if (engineering == next) return
                val origin = dock.focusId
                engineering = next
                camera.reset()
                detailOpen = false
                dock.restore(origin)
                MillenniumTechSounds.play("branch")
            }
            tool(star, "map:star", techText("wb.star"), "chart", !engineering) { map(false) }
            tool(line, "map:line", techText("wb.line"), "network", engineering) { map(true) }
        }

        private fun searchField(search: WorkbenchArea) {
            search.control(g, hot(search), dock.down(search), true)
            val field = search.inset(3)
            var shown = query
            while (shown.isNotEmpty() && letters.width(font, Component.literal(shown + "│"), 10, Role.BODY) > field.width)
                shown = shown.drop(1)
            text(field, Component.literal(shown + "│"), M_TITLE, 10)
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
                text(sub.copy(height = sub.height - 1), label, if (work.running()) M_GOOD else M_WARN, 9)
                meter(sub.moved(0, 2), growth)
                if (hot(sub)) showTip("task:" + work.id(), growth.shortage() ?: label)
                focus(sub)
            } else {
                val summary = if (a.wide && growth != null && progress != null)
                    pair(pair(techText("grade", gradeNumber(growth.grade)), stellarName(growth.grade)), progress) else progress
                text(sub, note ?: summary ?: techText("refresh"), if (note == null) M_MUTED
                    else if (plan.result == "success" && access == "write") M_GOOD else M_WARN, 9)
            }
            if (interactive) dock.bind(data, MillenniumDockAction("data", amount, { show("income") }))
            if (a.wide && carry != null) {
                text(data.copy(height = data.height / 2), amount, M_GOLD, minOf(em + 1, data.height / 2), true, Role.FIGURE)
                text(data.copy(y = data.y + data.height / 2, height = data.height / 2), carry, M_MUTED, 9, true)
            } else text(data, tech?.let { techText("wb.points", it.points()) } ?: amount, M_GOLD, 10, true)
            if (hot(data)) showTip(data, carry?.let { pair(amount, it) } ?: amount)
            focus(data)
            if (interactive) dock.bind(search, MillenniumDockAction("search", techText("wb.search"), ::beginSearch))
            if (searching) {
                searchField(search)
            } else {
                search.control(g, hot(search), dock.down(search))
                val field = search.inset(2)
                val glyph = if (field.width >= 90) 18 else 0
                if (glyph != 0) benchGlyph(g, "locate", field.copy(width = glyph), 12, M_MUTED)
                text(field.copy(x = field.x + glyph, width = field.width - glyph), techText("wb.search"), M_MUTED,
                    10, center = glyph == 0)
            }
            if (hot(search)) showTip(search, techText("wb.keys"))
            focus(search)
            tool(mode, "immerse", techText(if (immersive) "wb.leave" else "wb.immerse"), "immersion",
                immersive, iconOnly = !a.wide, run = ::toggleImmersion)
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
                if (hot(cell)) showTip("lookup:$id", caption)
            }
        }

        private fun tabs() {
            val a = layout
            a.projections.glass(g)
            a.services.glass(g)
            if (a.graphical) {
                projectionTabs(a.projection(0), a.projection(1))
            } else {
                text(a.projections, techText("wb.branches"), M_GOLD, 10, true)
            }
            val structure = a.service(0)
            val icons = structure.width < 54
            tool(structure, "structure", techText("upgrade"), "layers", enabled = growth != null,
                iconOnly = icons) { show("structure") }
            if (!icons && hot(structure) && growth != null) showTip(structure, pair(growth.star.current(), protection(growth.grade)))
            tool(a.service(1), "compare", techText("compare"), "archive", enabled = growth != null,
                iconOnly = icons) { show("compare") }
            tool(a.service(2), "rules", techText("rules"), "guide", iconOnly = icons) { show("rules") }
            val target = work?.node() ?: tech?.takeIf { growth != null }?.suggestion(selected, cycle = true)?.id() ?: "x"
            val ready = tech?.status(target) == "ready"
            val explain = work == null && status == "short" && selected == target && showingDetail
            val label = when {
                issue != null -> techText(issue)
                work != null -> techText("locate", techName(target))
                growth?.complete == true -> techText("profile")
                ready -> techText("wb.locate")
                explain -> techText("wb.income")
                else -> techText("wb.inspect", techName(target))
            }
            val action = if (ready || work != null || growth?.complete == true) "nextReady" else "check"
            val role = if (action == "nextReady") Role.ACTION else Role.BODY
            val display = when {
                letters.width(font, label, 8, role) <= a.locate.width - 4 || issue != null -> label
                work != null || action == "check" && !explain -> techText("short.$target")
                ready -> techText("wb.next")
                else -> label
            }
            if (action == "check" || growth == null) a.locate.glass(g)
            tool(a.locate, "$action:$target:$explain", label, if (explain) "guide" else "locate",
                enabled = growth != null, display = display) { if (explain) show("income") else locate(target) }
            if (hot(a.locate) && ready && work == null && issue == null) showTip(a.locate, pair(label, techName(target)))
        }

        private fun branches() {
            val rail = layout.rail
            val side = layout.wide
            val stage = if (side) (rail.height * 25 / 100).coerceAtMost(156) else 0
            val group = if (side) rail.copy(height = rail.height - stage - 5) else rail
            if (!side) group.glass(g, true)
            val h = if (layout.roomy) 33 else 22
            if (side) {
                g.fill(0, rail.y, rail.right + 1, rail.bottom, 0x720a1426)
                g.fill(rail.right, rail.y + 7, rail.right + 1, rail.bottom - 7, M_RULE)
                text(group.copy(x = group.x + 8, width = group.width - 12, height = h),
                    techText("wb.branches"), M_TITLE, em + 1, role = Role.TITLE)
            }
            val per = (group.height - h - 1) / 4
            "*gcs".forEachIndexed { i, key ->
                val box = if (side) WorkbenchArea(group.x + 2, group.y + h + i * per, group.width - 5,
                    if (i == 0) (per * .77).toInt() else per - 3)
                    else group.copy(x = group.x + i * group.width / 4, width = group.width / 4 - 1)
                val label = techText(if (key == '*') "all" else key.toString())
                val color = if (key == '*') M_GOLD else techColor(key)
                if (interactive) dock.bind(box, MillenniumDockAction("filter:$key", label, {
                    val target = when {
                        key == '*' || filter == key -> selected
                        issue != null || tech == null -> key + "1"
                        else -> tech.branchFocus(key, work?.node())
                    }
                    val origin = dock.focusId
                    filter = if (filter == key) '*' else key
                    select(target, false, "branch")
                    dock.restore(origin)
                }))
                if (side) {
                    if (key == filter) {
                        box.plate(g, if (dock.down(box)) 0x4ff9c171 else 0x1bf9c171, 0x43f9c171)
                        g.fill(box.x, box.y + 6, box.x + 1, box.bottom - 6, color)
                    } else if (hot(box)) box.control(g, true, dock.down(box))
                    val ids = layout.allNodes.filter { key == '*' || key == it.id[0] }
                    val done = ids.count { tech?.has(it.id) == true }
                    val title = box.inset(3).copy(x = box.x + 4, width = box.width - 8,
                        height = if (i == 0) box.height * 3 / 5 else if (box.height > 39) box.height / 2 - 3 else 14)
                    val icon = if (box.width >= 80 && letters.width(font, label, 9, Role.BODY) <= title.width - 40) 15 else 0
                    if (icon > 0) benchGlyph(g, if (key == '*') "chart" else "millennium/" + key + "1",
                        title.copy(width = icon), 13, color)
                    val tail = minOf(title.width / 3, if (layout.roomy) 34 else 23)
                    text(title.copy(x = title.x + icon, width = title.width - icon - tail), label, color, em)
                    val completed = tech != null && ids.isNotEmpty() && done == ids.size
                    text(title.copy(x = title.right - tail, width = tail), if (tech == null) techText("unknown")
                        else Component.literal("$done/" + ids.size), if (completed) M_GOOD else M_MUTED, em - 1, right = true)
                    val y = title.bottom + 1
                    // Each segment denotes one node, including the convergence node on the all-branches rail.
                    for (slot in ids.indices) {
                        val start = title.x + title.width * slot / ids.size
                        val end = title.x + title.width * (slot + 1) / ids.size - 1
                        val id = ids[slot].id
                        val ink = if (tech?.has(id) == true) techColor(id[0]) else M_RULE
                        if (end > start) {
                            g.fill(start, y, end, y + 2, ink)
                            if (id == selected && key != '*') g.fill(start, y + 3, end, y + 4, techGold)
                        }
                    }
                    val stats = actual ?: tech
                    val metric = stats?.let { MillenniumMetric.overview(key, selected, it) }
                    val overview = when (metric) {
                        MillenniumMetric.CHAOS -> "overview.g5"
                        MillenniumMetric.PLASMA -> "overview.s5"
                        MillenniumMetric.OXYGEN, MillenniumMetric.SYNTHESIS, MillenniumMetric.TRITIUM -> "overview.${key}3"
                        else -> "overview.$key"
                    }
                    val value = if (stats != null) metric?.readActive(stats, actions.snapshot?.job()) else null
                    val info = if (i == 0) techText("wb.merge") else if (metric == null || value == null) techText("unknown")
                        else techText(overview, labelAmount(metric, value))
                    if (key != '*' && box.bottom - y >= 14) {
                        val summary = if (key == 'c' && value != null && letters.width(font, info, 9, Role.BODY) > title.width)
                            techText(overview, compactCwu(value)) else info
                        text(title.copy(y = y + 3, height = box.bottom - y - 4), summary, M_MUTED, em - 1)
                    }
                    if (hot(box)) showTip(box, pair(label, info))
                } else {
                    box.tab(g, hot(box), dock.down(box), key == filter, color)
                    text(box, label, color, 10, true)
                }
                focus(box)
            }
            val model = growth ?: return
            if (!side) return
            val pane = rail.copy(y = rail.bottom - stage, height = stage).inset(3)
            val level = (model.grade + 1).coerceAtMost(6)
            val required = minimumStudies.getValue(level)
            val left = required - model.count
            val note = if (work != null) model.state() else if (left > 0) techText("wb.needed", left) else techText("done")
            val caption = pair(gradeName(level), note)
            if (interactive) dock.bind(pane, MillenniumDockAction("stage", caption, { show("structure") }))
            if (hot(pane)) {
                pane.tab(g, true, dock.down(pane), false)
                showTip(pane, pair(techText("upgrade"), caption))
            }
            g.fill(pane.x, pane.y, pane.right, pane.y + 1, M_RULE)
            val top = pane.copy(height = minOf(h, pane.height / 4))
            text(top.copy(width = top.width - 12), techText(if (model.grade == 6) "here" else "wb.stage"), M_MUTED, em)
            text(top.copy(x = top.right - 10, width = 10), Component.literal("›"), M_MUTED, em + 1, true)
            val foot = top.copy(y = pane.bottom - top.height)
            val mid = pane.copy(y = top.bottom, height = foot.y - top.bottom - 3)
            val w = minOf(mid.width / 3, mid.height)
            drawMillenniumStar(g, mid.copy(width = w), level)
            val layer = mid.copy(x = mid.x + w, width = mid.width - w, height = mid.height / 2)
            val tint = stellarTint(level)
            text(layer, techText("step.$level", gradeNumber(level)), M_TITLE, em)
            text(layer.moved(0, layer.height), stellarName(level), tint, em - 1)
            // The structure stops at the core. Post-core studies only advance the branch totals.
            val structural = model.count.coerceAtMost(required)
            val filled = pane.width * structural / required
            g.fill(pane.x, foot.y - 2, pane.right, foot.y - 1, M_RULE)
            if (filled > 0) g.fill(pane.x, foot.y - 2, pane.x + filled, foot.y - 1, tint)
            val count = Component.literal("$structural / $required")
            val tail = letters.width(font, count, em - 1, Role.BODY)
            text(foot.copy(width = foot.width - tail - 2), note, M_MUTED, em - 1)
            text(foot.copy(x = foot.right - tail, width = tail), count, M_MUTED, em - 1, right = true)
            focus(pane)
        }

        private fun mark(x: Int, y: Int, state: String, ink: Int, badge: Boolean = false, size: Int = 10) {
            val color = when (state) {
                "done" -> if (badge) M_SURFACE else M_GOOD
                "ready" -> if (badge) M_SURFACE else M_GOLD
                "short", "held" -> M_WARN
                "working" -> M_GOOD
                else -> ink
            }
            TerminalIcons.drawIfPresent(g, "millennium/" + techMark(state), x - size / 2, y - size / 2, size, color)
        }

        // 图签按实际字形量宽，窄处使用保留级别的短名。旁白、查找、详情和提示始终使用全名。
        private fun chartName(id: String, full: Component, width: Int, role: Role): Component {
            val floor = if (layout.roomy) 9 else 8
            return if (letters.width(font, full, floor, role) <= width) full else techText("short.$id")
        }

        private fun chartLabel(node: MillenniumTechLayout.NodeBox, name: Component, state: String, status: Component,
                               ink: Int, visible: Boolean, hover: Boolean, down: Boolean) {
            val active = selected == node.id
            val role = if (active) Role.ACTION else Role.BODY
            val labelColor = when {
                active -> M_GOLD
                hover -> M_TITLE
                !visible -> ink
                node.id == "x" -> 0xffeadfff.toInt()
                state == "locked" -> ink
                else -> M_TEXT
            }
            val aside = node.callout
            if (aside != null) {
                val left = aside.right < node.x
                if (active || hover || down) {
                    val face = if (down) 0x52e8b879 else if (active) 0x20e8b879 else 0x205f8fbf
                    g.fill(aside.x, aside.y, aside.right, aside.bottom, face)
                }
                val title = aside.copy(x = aside.x + 5, width = aside.width - 10, height = 12)
                val shown = chartName(node.id, name, title.width, role)
                text(title, shown, labelColor, 10, role = role, right = left)
                val tone = when {
                    !visible -> ink
                    issue != null || state == "held" || state == "short" -> M_WARN
                    state == "done" || state == "working" -> M_GOOD
                    state == "ready" -> M_GOLD
                    else -> M_MUTED
                }
                val lower = title.copy(y = title.bottom, height = aside.bottom - title.bottom)
                val info = if (issue != null || state == "done" || work?.node() == node.id) status else {
                    val fee = techText("price", requireNotNull(MillenniumTech.node(node.id)).cost())
                    val both = pair(status, fee)
                    if (letters.width(font, both, 8, Role.LABEL) <= lower.width) both else status
                }
                text(lower, info, tone, 8, role = Role.LABEL, right = left)
                return
            }
            val label = node.cell.copy(y = node.cell.bottom - 11, height = 11)
            val shown = chartName(node.id, name, label.width, role)
            val size = minOf(em, label.height)
            val width = minOf(label.width, letters.width(font, shown, size, role) + 4)
            val underlay = when {
                MillenniumGlass.reduceTransparency -> TECH_PAPER
                active -> 0xe428211c.toInt()
                else -> 0x9409101e.toInt()
            }
            val x = node.x - width / 2
            g.fill(x, label.y, x + width, label.bottom, underlay)
            text(label, shown, labelColor, size, true, role)
        }

        private fun graph() {
            val a = layout
            val area = a.graph
            if (MillenniumGlass.reduceTransparency) a.canvas.plate(g, TECH_PAPER, M_RULE)
            else if (!a.wide) a.canvas.plate(g, 0x780d1422, 0x396a839f)
            area.clipped(g) {
                if (a.graphical) {
                    val contrast = MillenniumGlass.reduceTransparency
                    drawTechLinks(g, a, tech.takeIf { issue == null }, selected, pulse, work, links, unfold,
                        focusCue.frame(selected, now, reduced || contrast),
                        MillenniumChartLight.frame(now, reduced || work?.running() == false, contrast),
                        idle = growth != null && work == null)
                }
                for (node in a.allNodes) {
                    val id = node.id
                    val cell = node.cell
                    if (!cell.overlaps(area)) continue
                    val state = chartState(tech.takeIf { issue == null }, work, id)
                    val name = techName(id)
                    val status = if (work?.node() == id && growth != null) growth.state() else techText(issue ?: state)
                    val caption = pair(name, status)
                    val target = if (area.contains(cell)) cell else {
                        val x = maxOf(cell.x, area.x)
                        val y = maxOf(cell.y, area.y)
                        WorkbenchArea(x, y, minOf(cell.right, area.right) - x, minOf(cell.bottom, area.bottom) - y)
                    }
                    val visible = node in a.nodes
                    if (interactive && visible) dock.bind(target, MillenniumDockAction("node:$id", caption, { pick(node) }))
                    val active = id == selected
                    val color = when {
                        !visible -> if (MillenniumGlass.reduceTransparency) M_MUTED else 0xff637a94.toInt()
                        active -> M_TITLE
                        state == "locked" || state == "unknown" -> if (MillenniumGlass.reduceTransparency) M_TEXT
                            else 0xffafc1d7.toInt()
                        else -> techColor(id[0])
                    }
                    val hovered = visible && (hot(target) || node.callout?.let(::hot) == true)
                    if (a.graphical) {
                        val down = dock.down(target)
                        drawNodeTouch(g, node, hovered, down, touch.value("node:$id", hovered, down))
                        val size = (node.radius * if (id == "x") 2.4 else 1.03).toInt().coerceAtLeast(7)
                        val icon = WorkbenchArea(node.x - size / 2, node.y - size / 2, size, size)
                        if (id == "x") drawMillenniumStar(g, icon, 6)
                        else benchGlyph(g, techIcon(id), icon, size, color)
                        chartLabel(node, name, state, status, color, visible, hovered, down)
                        mark(node.badgeX, node.badgeY, state, color, badge = true,
                            size = node.radius.coerceIn(6, 10))
                    } else {
                        cell.control(g, visible && hot(cell), dock.down(cell), active,
                            touch.value("node:$id", visible && hot(cell), dock.down(cell)))
                        val light = pulse?.light(id) ?: 0.0
                        if (light > 0.0 && (active || work != null))
                            g.fill(cell.x, cell.bottom - 2, cell.x + (cell.width * light).toInt(), cell.bottom, color)
                        val size = minOf(14, cell.height - 2)
                        TerminalIcons.drawIfPresent(g, techIcon(id), cell.x + 3, cell.y + (cell.height - size) / 2, size, color)
                        val title = cell.copy(x = cell.x + 6 + size, width = cell.width - 22 - size)
                        text(title, chartName(id, name, title.width, Role.BODY),
                            if (active || node !in a.nodes) color else M_TEXT, 10)
                        mark(cell.right - 8, cell.y + cell.height / 2, state, color)
                    }
                    if (hovered) showTip("node:$id", caption)
                    focus(target)
                }
            }
            val atlas = a.atlas
            if (atlas != null) {
                atlas.camera.plate(g, 0xcf0d182c.toInt(), M_RULE)
                zoomTools(atlas.fit, atlas.minus, atlas.percent, atlas.plus)
            }
            val strip = atlas?.states ?: a.legend ?: return
            val states = if (work == null) listOf("done", "ready", "locked", "short")
                else listOf("done", "ready", "locked", "short", if (work.running()) "working" else "held")
            val w = minOf(if (layout.roomy) 89 else 65, strip.width / states.size)
            val start = strip.x + minOf(9, (strip.width - states.size * w) / 2)
            if (atlas == null) g.fill(strip.x + 8, strip.y, strip.right - 8, strip.y + 1, M_RULE)
            states.forEachIndexed { i, state ->
                val box = strip.copy(x = start + i * w, width = w)
                val label = if (work != null && growth != null && i == 4) growth.state() else techText(state)
                val labelWidth = minOf(w - 14, letters.width(font, label, em - 1, Role.BODY))
                val x = box.x + (w - labelWidth - 13) / 2
                mark(x + 5, box.y + box.height / 2, state, if (state == "ready") M_GOLD else M_MUTED, size = em)
                text(box.copy(x = x + 13, width = labelWidth), label, M_MUTED, em - 1)
            }
        }

        private fun atlasFooter(bar: MillenniumAtlas) {
            val a = layout
            g.fill(0, a.bottom.y, g.guiWidth(), g.guiHeight(), 0xf0191917.toInt())
            g.fill(0, a.bottom.y, g.guiWidth(), a.bottom.y + 1, M_RULE)
            val grade = growth?.grade
            val current = if (grade != null) pair(techText("grade", gradeNumber(grade)), stellarName(grade))
                else techText(issue ?: "refresh")
            tool(bar.current, "report:grade", current, "millennium/structure", enabled = growth != null) {
                show("structure", report = true)
            }
            val note = when {
                issue != null -> techText(issue)
                plan.pending -> techText(if (plan.result == "timeout") "receipt.timeout" else "pending")
                now < receiptUntil && receipt != null && (work == null || plan.result !in setOf("accepted", "paused")) -> receipt
                access != "write" -> techText(if (access == "bind") "unbound" else access)
                else -> null
            }
            if (note != null) {
                text(bar.hints, note, if (plan.result == "success" && access == "write") M_GOOD else M_WARN,
                    em - 1, true)
            } else if (work != null && growth != null) {
                val label = pair(techName(work.node()), if (work.running()) growth.clock() else growth.state())
                tool(bar.hints, "task:" + work.id(), label, "millennium/work") { locate(work.node()) }
                meter(bar.hints, growth)
                if (hot(bar.hints)) showTip("task:" + work.id(), growth.shortage() ?: label)
            } else {
                val suggestion = tech?.suggestion(selected, filter, cycle = true)?.id()
                if (suggestion != null && tech.status(suggestion) == "ready") {
                    tool(bar.next.inset(2), "nextReady:$suggestion", techText("locate", techName(suggestion)),
                        "locate") { locate(suggestion) }
                } else {
                    text(bar.hints, techText("wb.keys_short"), M_MUTED, em - 1, true, Role.LABEL)
                    if (hot(bar.hints)) showTip(bar.hints, techText("wb.keys"))
                }
            }
            tool(bar.links, "links", techText("wb.path"), "link", links) { links = !links; changed() }
            tool(bar.compare, "compare", techText("compare"), "archive", enabled = growth != null) { show("compare") }
            tool(bar.structure, "structure", techText("upgrade"), "layers", enabled = growth != null) { show("structure") }
            tool(bar.options, "options", techText("wb.tools"), "millennium/settings", iconOnly = true) { show("options") }
        }

        private fun changed() {
            MillenniumTechSounds.play("select")
            dock.restore(dock.focusId)
        }

        private fun options() {
            val box = dialog(264)
            text(box.copy(height = 22), techText("wb.tools"), M_TITLE, 15, role = Role.TITLE)
            val pitch = (box.height - 52) / 7
            preferences(true) { box.copy(y = box.y + 24 + it * pitch, height = pitch - 1) }
            button(box.copy(y = box.bottom - 22, height = 22), "close", techText("up")) { back() }
        }

        private fun preferences(expanded: Boolean, slot: (Int) -> WorkbenchArea) {
            val a = layout
            tool(slot(0), "gt", wb("readings"), "millennium/data", iconOnly = !expanded) { show("readings") }
            tool(slot(1), "report", wb("report"), "millennium/structure",
                enabled = growth != null, iconOnly = !expanded) {
                show("structure", report = true)
            }
            tool(slot(4), "motion", techText("wb.motion"), "render", effects && !MillenniumGlass.reduceMotion,
                !MillenniumGlass.reduceMotion, iconOnly = !expanded) { effects = !effects; changed() }
            tool(slot(5), "sound", MillenniumTechSounds.toggleLabel,
                "millennium/" + MillenniumTechSounds.icon, iconOnly = !expanded, run = MillenniumTechSounds::toggle)
            val auto = MillenniumSky.theme() == 7
            val skyHint = if (auto) pair(wb("sky"), skyTitle(sky)) else
                Component.translatable("gt_shanhai.millennium.ui.shell.sky_tip", skyTitle(MillenniumSky.theme()),
                    skyTitle(MillenniumSky.nextTheme()), Component.empty())
            tool(slot(6), "sky", skyHint, "millennium/orbit", iconOnly = !expanded) {
                if (auto) MillenniumResearchSky.change(Util.getMillis(), true) else MillenniumSky.cycle()
                changed()
            }
            val icons = !expanded && slot(2).width < 42
            tool(slot(2), "bough", techText("wb.rail"), "navigation", a.showBranches && graphVisible, iconOnly = icons) {
                branchesOpen = immersive || !graphVisible || !branchesOpen
                if (expanded) back()
                detailOpen = false
                immersive = false
                changed()
            }
            tool(slot(3), "pane", techText("wb.pane"), "workbench_panels", showingDetail, iconOnly = icons) {
                if (expanded) back()
                if (a.singlePane) detailOpen = !showingDetail else inspect = !showingDetail
                immersive = false
                changed()
            }
        }

        private fun footer() {
            val a = layout
            a.tray.glass(g)
            fun divider(left: Int, right: Int) {
                val x = (left + right) / 2
                g.fill(x, a.tray.y + 4, x + 1, a.tray.bottom - 4, M_RULE)
            }
            divider(a.readout(1).right, a.view(0).x)
            if (a.graphical) divider(a.view(2).right, a.fit.x)
            divider(if (a.graphical) a.zoomIn.right else a.view(1).right, a.setting(0).x)
            preferences(false) { when (it) {
                0, 1 -> a.readout(it)
                2, 3 -> a.view(it - 2)
                else -> a.setting(it - 4)
            } }
            if (!a.graphical) return
            tool(a.view(2), "links", techText("wb.path"), "link", links, iconOnly = a.view(2).width < 42) {
                links = !links; changed()
            }
            zoomTools(a.fit, a.zoomOut, a.zoomLabel, a.zoomIn)
        }

        private fun zoomTools(fit: WorkbenchArea, minus: WorkbenchArea, percent: WorkbenchArea, plus: WorkbenchArea) {
            fun reset() { camera.reset(); detailOpen = false; changed() }
            tool(fit, "fit", techText("wb.fit"), "fit", iconOnly = true, run = ::reset)
            tool(minus, "chartZoom:-1", Component.literal("−"),
                enabled = graphVisible && camera.zoom > camera.minimum(layout.graph)) { zoom(-1) }
            tool(plus, "chartZoom:1", Component.literal("+"), enabled = graphVisible && camera.zoom < 2.6) { zoom(1) }
            val scale = Component.literal((camera.zoom * 100 + .5).toInt().toString() + "%")
            if (interactive) dock.bind(percent, MillenniumDockAction("resetScale", pair(scale, techText("wb.fit")), ::reset))
            percent.tab(g, hot(percent), dock.down(percent), false)
            text(percent, scale, M_TEXT, em - 1, true, Role.FIGURE)
            if (hot(percent)) showTip(percent, techText("wb.keys"))
            focus(percent)
        }

        private fun meter(box: WorkbenchArea, evolution: MillenniumEvolution) {
            val y = box.bottom - 3
            val x = box.x + 3
            val w = box.width - 6
            g.fill(x, y, x + w, y + 2, M_RULE)
            val filled = (w * evolution.work.fraction()).toInt()
            if (filled > 0) g.fill(x, y, x + filled, y + 2, if (evolution.work.running()) M_GOOD else M_WARN)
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

        /** One strip per integer multiplier. The pale first strip represents the original output. */
        private fun detailBand(area: WorkbenchArea, color: Int, count: Int = 1) {
            val matrix = g.pose().last().pose()
            val vertices = g.bufferSource().getBuffer(net.minecraft.client.renderer.RenderType.gui())
            val step = area.width.toFloat() / count
            val slant = if (count == 1) 0f else area.height * .27f
            val gap = if (count == 1) 0f else maxOf(1f, area.height * .48f)
            for (i in 0 until count) {
                val x = area.x + step * i
                val end = x + step - gap
                val left = if (count > 1 && i == 0) M_TEXT else color
                val right = if (count == 1) color and 0xffffff else left
                vertices.vertex(matrix, x + slant, area.y.toFloat(), 0f).color(left).endVertex()
                vertices.vertex(matrix, x, area.bottom.toFloat(), 0f).color(left).endVertex()
                vertices.vertex(matrix, end, area.bottom.toFloat(), 0f).color(right).endVertex()
                vertices.vertex(matrix, end + slant, area.y.toFloat(), 0f).color(right).endVertex()
            }
            g.flush()
        }

        private fun detail() {
            val box = layout.detail
            val inner = box.inset(pad)
            val color = if (selected == "x") techGold else techColor(selected[0])
            val wide = !layout.singlePane
            val desktop = layout.wide
            val large = layout.roomy
            val scale = if (desktop) minOf(inner.width / 140f, inner.height / 264f).coerceIn(1f, 2f) else 1f
            val rhythm = if (desktop) (inner.height / 264f).coerceIn(1f, scale * 1.2f) else 1f
            fun space(n: Int) = (n * rhythm + .5f).toInt()
            fun type(n: Int) = (n * scale + .5f).toInt()
            val bodyEm = if (desktop) type(8).coerceIn(9, 14) else em
            val noteEm = if (desktop) type(7).coerceIn(8, 12) else em - 1
            val line = if (wide) space(16) else 15
            if (desktop) {
                box.plate(g, if (MillenniumGlass.reduceTransparency) TECH_PANEL else 0xf01f1f1d.toInt(), 0x42e5e0d9)
                if (!MillenniumGlass.reduceTransparency) {
                    g.fillGradient(box.x + 2, box.y + 2, box.right - 2, box.y + box.height / 4,
                        0x1ad97757, 0x001f1f1d)
                }
                detailBand(inner.copy(y = box.y, width = box.width / 2, height = space(1)), color)
            } else box.glass(g, true)
            val badge = techText(selected[0].toString())
            val title = inner.copy(height = if (desktop) space(13) else 17)
            val statusInk = if (onSite) {
                if (work?.running() == true) M_GOOD else M_WARN
            } else if (issue != null) {
                M_WARN
            } else when (status) {
                "done" -> M_GOOD
                "short" -> M_WARN
                "ready" -> color
                else -> M_MUTED
            }
            val statusLabel = if (onSite && growth != null) growth.state() else techText(issue ?: status)
            val statusWidth = letters.width(font, statusLabel, bodyEm, Role.BODY)
            val symbolWidth = if (issue == null && !onSite) bodyEm + 4 else 0
            val right = minOf(statusWidth + symbolWidth, title.width / 2)
            val statusBox = title.copy(x = inner.right - right, width = right)
            val branch = title.copy(width = title.width - right - 3)
            if (wide) text(branch, badge, color, bodyEm)
            else text(branch, techName(selected), M_TITLE, 13, role = Role.TITLE)
            if (symbolWidth > 0 && statusWidth + symbolWidth <= right)
                mark(statusBox.right - statusWidth - bodyEm / 2 - 3, statusBox.y + statusBox.height / 2, status,
                    statusInk, size = bodyEm + 1)
            text(statusBox, statusLabel, statusInk, bodyEm, right = true)
            val name = title.copy(y = title.bottom + space(3), height = space(20))
            if (wide) {
                val size = type(18)
                benchGlyph(g, techIcon(selected), name.copy(width = size), size, color)
                val indent = size + space(5)
                text(name.copy(x = name.x + indent, width = name.width - indent), techName(selected), M_TITLE,
                    type(15), role = Role.TITLE)
            }
            val candidate = proposal()
            val proposal = candidate?.takeIf { actions.snapshot?.let(it::available) == true }
            val price = selectedNode.cost()
            val afterCost = if (proposal?.action == "research" && tech != null)
                techText("balance", tech.points() - price) else null
            val buttonH = if (desktop) space(22) else line + 2
            val hintH = if (large && afterCost != null) 18 else 0
            val button = inner.copy(y = inner.bottom - buttonH - hintH, height = buttonH)
            val showFunding = work == null && access == "write" && status != "done" && tech != null && tech.points() < price
            val needed = tech?.missingUnits(selectedNode) ?: 0L
            val shortfall = if (showFunding) {
                fun highlight(value: Long) = Component.literal(grouped(value)).withStyle { it.withColor(techGold and 0xffffff) }
                techText("wb.shortfall", highlight(price - tech.points()), highlight(needed))
            } else null
            val shortEm = if (shortfall == null) noteEm else letters.fittedEm(font, shortfall, inner.width, Role.BODY, noteEm, 8)
            val deficitRows = shortfall?.let { letters.wrap(font, it, inner.width, shortEm) }.orEmpty()
            val costH = if (showFunding) space(if (desktop) 37 else 32) + (deficitRows.size - 1) * (shortEm + 3) else line
            val cost = button.copy(y = button.y - costH, height = costH)
            val tune = selected == "x" && status == "done"
            val body = inner.copy(y = if (wide) name.bottom + space(5) else title.bottom + 2)
            val viewport = body.copy(height = cost.y - body.y - 2)
            val detailOffset = if (interactive) offset else 0
            var y = viewport.y - detailOffset
            val rowH = line
            fun row(height: Int = rowH): WorkbenchArea = viewport.copy(y = y, height = height).also { y += height + 1 }
            viewport.clipped(g) {
                if (growth != null && onSite) {
                    text(row(), growth.forecast(), M_GOLD, 10)
                    if (work != null && !work.running()) {
                        for (note in listOfNotNull(growth.shortage(), techText("why." + work.state()))) {
                            for (part in letters.wrap(font, note, viewport.width, 10)) {
                                letters.row(g, font, part, viewport.x, y, M_WARN, 10)
                                y += 13
                            }
                        }
                        y += 3
                    }
                }
                // 最前面只提示还缺的条件。下方列表保留可点击的前置节点和完整进度。
                if (status == "locked" && issue == null && tech != null) {
                    val prerequisites = selectedNode.prerequisites()
                    val missing = prerequisites.filterNot(tech::has)
                    val route = Component.empty()
                    if (missing.isNotEmpty()) {
                        route.append(techText("wb.before", missing.joinToString(" + ") { techName(it).string }))
                    } else if (prerequisites.isEmpty()) route.append(techText("wb.start"))
                    val gate = selectedNode.gate()
                    if (gate.isNotEmpty() && tech.count(gate) < selectedNode.required()) {
                        if (route.siblings.isNotEmpty()) route.append(" · ")
                        route.append(techText("wb.gate_hint", techText("gate.$gate"), selectedNode.required()))
                    }
                    for (part in letters.wrap(font, route, viewport.width, noteEm)) {
                        letters.row(g, font, part, viewport.x, y, color, noteEm)
                        y += noteEm + 3
                    }
                    y += space(2)
                }
                val description = letters.wrap(font, techText("effect.$selected"), viewport.width, bodyEm)
                val leading = when {
                    !desktop -> bodyEm + 3
                    description.size > 3 || inner.height < 258 -> maxOf(bodyEm + 2, space(11))
                    else -> space(13)
                }
                for (part in description) {
                    letters.row(g, font, part, viewport.x, y, M_MUTED, bodyEm)
                    y += leading
                }
                y += space(4)
                g.fill(viewport.x, y, viewport.right, y + 1, M_RULE)
                y += space(5)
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
                            val ink = if (current) M_GOOD else if (active) techGold else M_TEXT
                            if (active) cell.selectedRail(g, dock.down(cell))
                            else cell.control(g, hot(cell) && enabled, dock.down(cell))
                            val content = cell.copy(x = cell.x + 6, width = cell.width - 23)
                            val summary = if (profile == "c" && (!large ||
                                letters.width(font, effect, 10, Role.BODY) > content.width))
                                compactCwu(tech.tune(profile).cwu(false)) else effect
                            if (large) {
                                text(content.copy(height = 18), profileName(profile), ink, em, role = Role.ACTION)
                                text(content.copy(y = content.y + 17, height = 16), summary, M_MUTED, 10)
                            } else text(content, pair(profileName(profile), summary), ink, 10)
                            if (current) mark(cell.right - 9, cell.y + cell.height / 2, "done", ink)
                            else text(cell.copy(x = cell.right - 15, width = 12), Component.literal("›"), ink, 12, true)
                            if (hot(cell)) showTip(cell, label)
                            focus(cell)
                        }
                    }
                    text(row(), techText("set", profileName(tech.profile())), M_GOOD)
                    if (actual != null) text(row(), techText("current", profileName(actual.profile())), M_MUTED)
                    growth?.star?.profile?.let { confirmed ->
                        for (line in letters.wrap(font, techText("stellar.tone.$confirmed"), viewport.width, 10)) {
                            val cell = row()
                            letters.row(g, font, line, cell.x, cell.y + 1, M_TEXT, 10)
                        }
                    }
                } else {
                    val diff = MillenniumMetric.effect(selected)
                    if (diff != null) {
                        val (metric, before, after) = diff
                        val single = row(space(12))
                        val compute = metric.unit == "cwu"
                        val factor = if (compute && before > 0 && after % before == 0L) after / before else 0L
                        val delta = if (factor > 0L) Component.literal("× " + grouped(factor))
                            else Component.literal(if (after > before) "+" else "−")
                                .append(labelAmount(metric, kotlin.math.abs(after - before)))
                        val metricTitle = when (selected) {
                            "g1", "g4" -> "wb.fuel"
                            "c1", "c4", "c5", "c6" -> "wb.power"
                            "s1" -> "wb.duration"
                            else -> metric.key
                        }
                        val change = minOf(single.width / 2, letters.width(font, delta, type(10), Role.FIGURE))
                        text(single.copy(width = single.width - change - 3), techText(metricTitle), M_TEXT, bodyEm)
                        text(single.copy(x = single.right - change, width = change), delta, color, type(10),
                            role = Role.FIGURE, right = true)

                        // Keep the number prominent and the localized unit on the same baseline.
                        val old = Component.literal(grouped(before))
                        val next = Component.literal(grouped(after))
                        val unit = millenniumWorkLabel(metric.unit, "")
                        val unitWidth = letters.width(font, unit, bodyEm, Role.LABEL)
                        val oldEm = type(11)
                        val left = letters.width(font, old, oldEm, Role.BODY)
                        val arrow = Component.literal("→")
                        val gap = letters.width(font, arrow, oldEm, Role.BODY) + space(4)
                        val stacked = left + gap + letters.width(font, next, oldEm, Role.FIGURE) + unitWidth > viewport.width
                        if (stacked) text(row(oldEm + 3), labelAmount(metric, before), M_MUTED, oldEm)
                        val effect = row(space(20))
                        val split = if (stacked) 0 else left
                        val room = effect.width - split - unitWidth - gap
                        val size = letters.fittedEm(font, next, room, Role.FIGURE, type(17), noteEm)
                        val width = minOf(room, letters.width(font, next, size, Role.FIGURE))
                        val target = effect.copy(x = effect.right - unitWidth - width, width = width)
                        val baseline = effect.y + (effect.height + size) / 2
                        if (!stacked) text(effect.copy(y = baseline - oldEm, height = oldEm, width = left), old, M_MUTED, oldEm)
                        text(effect.copy(x = effect.x + split, width = target.x - effect.x - split),
                            arrow, M_MUTED, oldEm, center = true)
                        text(target, next, color, size, role = Role.FIGURE, right = true)
                        text(effect.copy(x = target.right, y = baseline - bodyEm, width = unitWidth, height = bodyEm),
                            unit, color, bodyEm, role = Role.LABEL, right = true)
                        if (hot(effect)) showTip(effect, pair(labelAmount(metric, before), labelAmount(metric, after)))
                        if (factor in 2L..(viewport.width / 4).toLong()) {
                            y += space(2)
                            detailBand(row(space(2)), color, factor.toInt())
                            y += space(2)
                        }
                        val share = MillenniumResearch.CWU_PER_TICK
                        val hint = if (compute) techText("wb.shares", share, grouped(before / share), grouped(after / share))
                            else techText("wb.per_batch")
                        val hintEm = letters.fittedEm(font, hint, viewport.width, Role.BODY, noteEm, 8)
                        for (part in letters.wrap(font, hint, viewport.width, hintEm)) {
                            val note = row(space(11))
                            letters.row(g, font, part, note.x, note.y + (note.height - hintEm) / 2, M_MUTED, hintEm)
                            if (compute && hot(note)) showTip(note, techText("shares", share, grouped(before / share), grouped(after / share)))
                        }
                        y += space(4)
                        g.fill(viewport.x, y, viewport.right, y + 1, M_RULE)
                        y += space(5)
                    } else if (selected == "x") {
                        for ((i, key) in "gcs".withIndex()) {
                            val cell = viewport.copy(x = viewport.x + viewport.width * i / 3, y = y,
                                width = viewport.width / 3, height = line)
                            text(cell, profileName(key.toString()), techColor(key), bodyEm, center = true)
                        }
                        y += line + space(4)
                        g.fill(viewport.x, y, viewport.right, y + 1, M_RULE)
                        y += space(5)
                    }
                    val heading = row(space(13))
                    // Keep the structure preview reachable without adding a third card to the requirements.
                    if (desktop && status == "short" && work == null && growth?.building == true) {
                        val link = heading.copy(x = heading.x + heading.width / 2, width = heading.width / 2)
                        text(heading.copy(width = heading.width / 2 - 2), techText("requirements"), M_TITLE,
                            bodyEm + 1, role = Role.LABEL)
                        if (viewport.contains(link)) {
                            val action = techText("wb.building")
                            val caption = pair(action, growth.forecast())
                            if (interactive) dock.bind(link, MillenniumDockAction("stage:detail", caption, { show("structure") }))
                            link.tab(g, hot(link), dock.down(link), false)
                            text(link, action.copy().append("  ›"), M_MUTED, noteEm, right = true)
                            if (hot(link)) showTip(link, caption)
                            focus(link)
                        }
                    } else text(heading, techText("requirements"), M_TITLE, bodyEm + 1, role = Role.LABEL)
                    val indent = bodyEm + space(5)
                    val rule = if (MillenniumGlass.reduceTransparency) M_RULE else 0x229bc3f6
                    for (id in selectedNode.prerequisites()) {
                        val cell = row()
                        val completed = tech?.has(id) == true
                        if (viewport.contains(cell)) {
                            val key = "prerequisite:$id"
                            val label = techText("research", techName(id))
                            val known = tech?.status(id) ?: "unknown"
                            if (interactive) dock.bind(cell, MillenniumDockAction(key, pair(label, techText(issue ?: known)), { select(id, true) }))
                            cell.tab(g, hot(cell), dock.down(cell), false)
                            mark(cell.x + bodyEm / 2, cell.y + cell.height / 2, known, color, size = bodyEm + 1)
                            val arrow = Component.literal("›")
                            val stateLabel = pair(techText(issue ?: known), arrow)
                            val stateWidth = letters.width(font, stateLabel, noteEm, Role.BODY) + 3
                            val showState = stateWidth + letters.width(font, techName(id), bodyEm, Role.BODY) + indent + 3 <= cell.width
                            val tagWidth = if (showState) stateWidth else 15
                            text(cell.copy(x = cell.x + indent, width = cell.width - tagWidth - indent - 3),
                                techName(id), if (completed) M_TEXT else M_WARN, bodyEm)
                            text(cell.copy(x = cell.right - tagWidth, width = tagWidth),
                                if (showState) stateLabel else arrow, if (completed) M_MUTED else M_WARN, noteEm, right = true)
                            g.fill(cell.x, cell.bottom, cell.right, cell.bottom + 1, rule)
                            if (hot(cell)) showTip(key, pair(label, techText(issue ?: known)))
                            focus(cell)
                        }
                    }
                    if (selectedNode.gate().isNotEmpty()) {
                        val gate = selectedNode.gate()
                        val count = tech?.count(gate)
                        val n = selectedNode.required()
                        val enough = count != null && count >= n
                        val label = techText("gate.$gate")
                        val progress = if (count == null) techText("unknown") else techText("batches", minOf(count, n), n)
                        val width = letters.width(font, progress, noteEm, Role.BODY)
                        val wrap = letters.width(font, label, bodyEm, Role.BODY) + width + indent + 3 > viewport.width
                        val cell = row()
                        mark(cell.x + bodyEm / 2, cell.y + cell.height / 2,
                            if (count == null) "unknown" else if (enough) "done" else "locked", M_MUTED, size = bodyEm + 1)
                        text(cell.copy(x = cell.x + indent, width = cell.width - indent - (if (wrap) 0 else width + 3)),
                            label, if (enough) M_TEXT else M_WARN, bodyEm)
                        val counter = if (wrap) row(noteEm + 3) else cell.copy(x = cell.right - width, width = width)
                        text(counter, progress, if (enough) M_MUTED else M_WARN, noteEm, right = true)
                        g.fill(cell.x, counter.bottom, cell.right, counter.bottom + 1, rule)
                        if (count != null && (hot(cell) || hot(counter))) showTip(cell, pair(label, techText("batches", count, n)))
                    }
                    if (!showFunding && status != "done" && issue == null && needed > 0)
                        text(row(), techText("need", grouped(needed)), M_WARN)
                }
                if (!layout.wide && carry != null && status == "short") text(row(), carry, M_MUTED, 10)
                if (growth != null && work == null && (status == "ready" || !desktop && status == "short")) {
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
                            if (hot(box)) showTip(box, caption)
                            focus(box)
                        }
                    } else text(row(), hint, M_MUTED, 10)
                }
            }
            if (interactive) {
                scrollTrack(viewport, y)
            }
            val balance = when {
                access !in setOf("write", "bind") -> techText(access)
                access == "bind" -> techText("unbound")
                tune || status == "done" && actual != null && !actual.has(selected) -> techText("next")
                status == "done" -> amount
                afterCost != null && !large -> pair(techText("cost", price), afterCost)
                else -> techText("cost", price)
            }
            if (work != null && growth != null) {
                val ink = if (work.running()) M_GOOD else M_WARN
                val label = if (onSite) pair(techText("price", price), growth.clock())
                    else pair(techName(work.node()), growth.state())
                text(cost.copy(height = cost.height - 3), label, ink, 10, true)
                meter(cost, growth)
                if (hot(cost)) showTip("clock:" + work.id(), growth.shortage() ?: pair(growth.state(), growth.clock()))
            } else if (showFunding) {
                // Only complete points can pay for a study. Fractional work belongs to the next-point readout.
                val held = Component.literal(grouped(tech.points()))
                val due = Component.literal(" / ").append(techText("price", price))
                val dueWidth = letters.width(font, due, bodyEm, Role.BODY)
                val heldWidth = letters.width(font, held, type(11), Role.FIGURE)
                val strip = cost.copy(height = space(14))
                text(strip.copy(width = strip.width - dueWidth - heldWidth - 4), techText("wb.data"), M_TEXT, bodyEm)
                text(strip.copy(x = strip.right - dueWidth - heldWidth, width = heldWidth), held, techGold,
                    type(11), role = Role.FIGURE, right = true)
                text(strip.copy(x = strip.right - dueWidth, width = dueWidth), due, M_TEXT, bodyEm, right = true)
                val bar = strip.bottom + space(if (desktop) 2 else 1)
                val filled = (tech.points() * strip.width / price).toInt()
                g.fill(strip.x, bar, strip.right, bar + space(2), if (MillenniumGlass.reduceTransparency) M_RULE else 0xff33425a.toInt())
                if (filled > 0) g.fill(strip.x, bar, strip.x + filled, bar + space(2), techGold)
                var baseline = bar + space(if (desktop) 7 else 5)
                for (part in deficitRows) {
                    letters.row(g, font, part, strip.x, baseline, M_MUTED, shortEm)
                    baseline += shortEm + 3
                }
                if (hot(cost)) showTip(cost, pair(amount, balance))
            } else if (desktop && status == "done" && !tune && access == "write" && actual?.has(selected) != false) {
                text(cost.copy(width = cost.width * 2 / 3), techText("wb.fee"), M_TEXT, bodyEm)
                text(cost.copy(x = cost.right - cost.width / 3, width = cost.width / 3),
                    techText("price", price), M_TEXT, bodyEm, right = true)
            } else if (large && access == "write" && status != "done") {
                text(cost.copy(width = cost.width * 2 / 3), techText("expense"), M_TEXT, em, role = Role.ACTION)
                text(cost.copy(x = cost.right - cost.width / 3, width = cost.width / 3),
                    techText("price", price), techGold, 14, role = Role.FIGURE, right = true)
            } else text(cost, balance, if (access == "write") M_GOLD else M_WARN)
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
                val obtain = techText("wb.obtain")
                button(button, requireNotNull(primaryId), obtain, primary = true) {
                    show("income")
                }
                if (desktop && letters.width(font, obtain, em + 1, Role.ACTION) + 3 * bodyEm <= button.width)
                    text(button.copy(x = button.right - bodyEm * 3 / 2, width = bodyEm),
                        Component.literal("›"), M_SURFACE, bodyEm + 3, center = true)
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
            rememberOrigin()
            track.hide()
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
            if (profile == "c") return techText("tuning.c", quantity(tech.tune(profile).cwu(false), "cwu"))
            val metric = when (profile) {
                "g" -> MillenniumMetric.HELIUM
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
            track.hide()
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
            note(evolution.forecast(), M_GOLD)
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
            val bar = view.copy(x = view.right, width = 6)
            offset = track.bind(bar, offset, view.height, limit)
            scrollPainted = true
            track.draw(g, hot(bar), M_RULE, M_GOLD, M_TITLE)
            if (limit > 0 && hot(bar)) showTip(bar, Component.translatable("gt_shanhai.millennium.ui.diagnostics.scroll"))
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
                } else if (request.action == "tune" && tech != null) note(tuningEffect(tech, request.target), M_GOLD)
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
                if (hot(a.stellar)) showTip(a.stellar, pair(techText("stellar"), e.star.current()))
            }
            val badge = if (request == null) a.shield else head.copy(x = head.right - head.width * 44 / 100,
                width = head.width * 44 / 100)
            text(badge, techText(if (danger) "unprotected" else "protected", gradeNumber(e.grade)),
                if (danger) M_WARN else skyBlue, if (large) 12 else 10, right = true)
            if (hot(badge)) showTip(badge, protection(e.grade))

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
                if (!a.stacked) g.fill(rail.right + a.gap / 2, view.y + 4, rail.right + a.gap / 2 + 1, view.bottom - 3, M_RULE)
                val trackHead = rail.copy(height = 20)
                val stat = if (rail.width >= 164) 64 else 45
                text(trackHead.copy(width = rail.width - stat), techText("stages"), M_TITLE,
                    if (large) 11 else 10, role = Role.ACTION)
                text(trackHead.copy(x = rail.right - stat, width = stat - 4), Component.literal("${e.count} / ${MillenniumTech.nodes().size}"),
                    M_MUTED, 10, right = true)
                for ((grade, count) in minimumStudies) {
                    val row = rail.copy(y = trackHead.bottom + (grade - 1) * a.pitch, height = a.pitch)
                    val current = grade == e.grade
                    val target = grade > e.grade && grade == e.target
                    val color = if (current) skyBlue else if (target) M_GOOD else if (grade < e.grade) M_TEXT else M_MUTED
                    val cy = row.y + row.height / 2
                    if (current || target) row.inset(1).plate(g,
                        if (current) 0xff18354b.toInt() else 0xff272743.toInt())
                    val x = row.x + 9
                    if (grade > 1) g.fill(x, row.y, x + 1, cy - 4, if (grade <= e.grade) skyBlue else M_RULE)
                    if (grade < 6) g.fill(x, cy + 4, x + 1, row.bottom, if (grade < e.grade) skyBlue else M_RULE)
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
                    if (hot(row) && hot(view)) showTip(row, pair(techText("milestone", count, gradeName(grade)), stellarName(grade)))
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
                    if (hovered) showTip(row, if (shortage) e.shortage() else techText("item", name, number(count)))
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
                        caption, if (e.building) M_GOOD else M_TEXT, if (large) 11 else 9, center = true)
                }
            }
            scrollTrack(view, view.y + a.contentHeight - offset)
            val foot = a.footer
            val command = if (work != null) proposal() else null
            val available = command != null && actions.snapshot?.let(command::available) == true
            val right = if (request != null || command != null) if (large) 130 else 89 else 0
            val close = foot.copy(x = foot.right - right - (if (large) 86 else 63), width = if (large) 81 else 59)
            val note = when {
                command != null && !available -> techText("receipt.offline")
                price == null -> protection(e.grade)
                items.isEmpty() -> pair(techText("cost", price), techText("balance", requireNotNull(tech).points() - price))
                else -> techText("commit", price, requireNotNull(tech).points() - price)
            }
            text(foot.copy(width = close.x - foot.x - 5), note,
                if (price == null && (danger || command != null && !available)) M_WARN else M_TEXT, if (large) 10 else 9)
            if (request == null) {
                button(close, "close", techText("up")) { back() }
                if (command != null && record != null) {
                    button(foot.copy(x = foot.right - right, width = right), "order:$command",
                        techText("operation." + command.action), primary = command.action == "resume", enabled = available) {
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
                    note(pair(e.state(), techText("stellar.flow.$it")), if (star.held) M_WARN else M_GOOD)
                    e.shortage()?.let { missing -> note(missing, M_WARN) }
                }
                if (star.profile != null) {
                    note(techText("stellar.tone." + star.profile), hue)
                    if (actual != null) note(techText("current", profileName(actual.profile())), M_MUTED)
                    note(techText("stellar.poles"), M_GOLD)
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

        private fun income() {
            val box = dialog(if (layout.roomy) 286 else 234)
            val title = box.copy(height = 22)
            text(title, techText("wb.income"), M_TITLE, em + 4, role = Role.TITLE)
            val back = box.copy(y = box.bottom - 24, height = 24)
            val view = box.copy(y = title.bottom + 8, height = back.y - title.bottom - 14)
            var y = view.y - offset
            view.clipped(g) {
                fun reading(value: Component, ink: Int) {
                    val row = view.copy(y = y, height = em + 8)
                    text(row, value, ink)
                    y = row.bottom
                }
                if (tech != null && issue == null) {
                    reading(amount, M_TITLE)
                    actions.snapshot?.job()?.let { batch ->
                        MillenniumFuel.find(batch.id())?.let { reading(techText("income", it.researchWeight()), M_GOOD) }
                    }
                    reading(techText("wb.until_point", MillenniumTech.UNITS_PER_POINT - tech.carry()), M_MUTED)
                    if (!tech.has(selected) && tech.points() < selectedNode.cost())
                        reading(techText("wb.short_node", techName(selected), selectedNode.cost() - tech.points()), M_GOLD)
                } else reading(techText(issue ?: "refresh"), M_WARN)
                g.fill(view.x, y, view.right, y + 1, M_RULE)
                for (value in listOf(techText("rule.work", MillenniumTech.UNITS_PER_POINT), techText("rule.jobs"))) {
                    y += 6
                    for (line in letters.wrap(font, value, view.width, em)) {
                        letters.row(g, font, line, view.x, y, M_TEXT, em)
                        y += em + 4
                    }
                }
            }
            scrollTrack(view, y)
            button(back, "close", techText("wb.return_node", techName(selected)), primary = true) { back() }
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
                    paragraph(techText(if (actual == null) "no_batch" else "table"), M_GOLD)
                    fun row(title: Component, old: Component?, next: Component) {
                        val cell = view.copy(y = y, height = pitch)
                        val label = cell.copy(width = cell.width * 2 / 5)
                        val value = if (old == null) next else pair(old, Component.literal("→  ").append(next))
                        val ink = if (old == null || old == next) M_TEXT else M_GOLD
                        if (letters.width(font, value, 9, Role.BODY) > cell.width - label.width) {
                            paragraph(pair(title, value), ink)
                            return
                        }
                        text(label, title, M_MUTED, 10)
                        text(cell.copy(x = label.right, width = cell.width - label.width), value,
                            ink, 10, true)
                        y += pitch
                    }
                    val batch = actions.snapshot?.job()
                    for (metric in MillenniumMetric.entries) {
                        if (metric == MillenniumMetric.CHAOS) continue // Included in the tier IV row.
                        val paid = actual?.let { labelAmount(metric, metric.readActive(it, batch)) }
                        row(techText(metric.key), paid, labelAmount(metric, metric.read(tech)))
                        if (metric == MillenniumMetric.OXYGEN) for (tier in generalFuels.keys) {
                            val name = if (tier == 1) techText("otherFuel") else techText("tierFuel", gradeNumber(tier))
                            val activeAmount = actual?.let { quantity(it.tierAmount(tier, batch), "fluid") }
                            row(name, activeAmount, quantity(tech.tierAmount(tier), "fluid"))
                        }
                    }
                    row(techText("profile"), actual?.let { profileName(it.profile()) }, profileName(tech.profile()))
                    y += 3
                    paragraph(techText("scope"), M_MUTED)
                } else {
                    paragraph(if (access == "stale") techText("stale") else amount, M_GOLD)
                    carry?.let { paragraph(it) }
                    paragraph(techText("rule.work", MillenniumTech.UNITS_PER_POINT))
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
