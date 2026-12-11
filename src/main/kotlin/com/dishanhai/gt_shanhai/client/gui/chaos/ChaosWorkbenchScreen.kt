package com.dishanhai.gt_shanhai.client.gui.chaos

import com.dishanhai.gt_shanhai.GTDishanhaiMod
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalActionStyle
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalTypography
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalTypography.Role
import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterProfile
import com.dishanhai.gt_shanhai.client.renderer.preview.StellarSceneGlass.Material
import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalComputation
import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalTerminalTopology
import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalTerminalTopology.Part
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterTerminalGlyphs
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterTerminalSounds
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarWorkbenchFoundation
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarWorkbenchLayout
import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea
import com.dishanhai.gt_shanhai.config.OrbitalClientConfig
import com.dishanhai.gt_shanhai.network.OrbitalTerminalPacket
import com.dishanhai.gt_shanhai.network.OrbitalTerminalPacket.Action
import com.dishanhai.gt_shanhai.network.ShanhaiNetwork
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences
import net.minecraft.Util
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.AbstractButton
import net.minecraft.client.gui.components.Tooltip
import net.minecraft.client.gui.narration.NarrationElementOutput
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import org.lwjgl.glfw.GLFW.*
import org.joml.Vector4f

/** Chaos machine data and scene within the same workbench layout, materials and glyph pipeline as Stellar. */
internal class ChaosWorkbenchScreen private constructor(private val session: OrbitalTerminalPacket) :
    Screen(chaosText("title")) {
    private enum class Page(val id: String, val glyph: String) {
        OVERVIEW("overview","overview"), UNIVERSE("universe","star"), CLUSTER("cluster","distinct_io"),
        ORBIT("orbit","ring"), RESOURCES("resources","power"), SCHEDULE("schedule","clock"),
        DIAGNOSTICS("diagnostics","diagnostic"), ARCHIVE("archive","archive");
        val title get() = chaosText("page.$id")
    }

    private val client get() = Minecraft.getInstance()
    private val live = TerminalTelemetry()
    private val skyViewer = Minecraft.getInstance().player
    private val commands = TerminalControl()
    private val rift = OrbitalTerminalTopology.isRift(session.changes())
    private val scene = ChaosWorkbenchScene(rift, OrbitalTerminalTopology.isSealed(session.changes()))
    private val letters = TerminalTypography()
    private val keys = linkedMapOf<String, Key>()
    private val marker = Vector4f()
    private val openedAt = Util.getMillis()
    private val origin = OrbitalTerminalTopology.origin(session.host(), session.changes())
    private val scrolls = IntArray(Page.entries.size)
    private val details = BooleanArray(Page.entries.size)
    private val cameras = arrayOfNulls<com.dishanhai.gt_shanhai.client.renderer.chaos.OrbitalTerminalStructure.View>(Page.entries.size)
    private var layout = StellarWorkbenchFoundation.layout(0, 0, false, false, null)
    private var native: WorkbenchArea? = null
    private var page = Page.OVERVIEW
    private var full = false
    private var low = false
    private var configuredReduced = false
    private var reducedOverride: Boolean? = null
    private val reduced get() = reducedOverride ?: configuredReduced
    private var flat = false
    private var highContrast = false
    private var showTools = false
    private var selected: Part? = null
    private var group = 0
    private var layer = 0
    private var isolate = false
    private var map = false
    private var chapter = 0
    private val chapters = 4 + ChaosFieldManual.COUNT
    private val trial = ChaosTrial()
    private var trialNote: Component? = null
    private var trialNoteTick = -1L
    private val opening = ChaosShiftOpening(Minecraft.getInstance().connection)

    private fun openChapter(index: Int) {
        chapter = Math.floorMod(index, chapters)
        trialNote = null
        scrolls[Page.ARCHIVE.ordinal] = 0
        detailOffset = 0
        showTools = false
        if (page != Page.ARCHIVE) select(Page.ARCHIVE) else rebuild("chapter")
    }

    private fun pinWindow() {
        trialNote = chaosText(if (trial.capture(live, Util.getMillis())) "manual.pinned" else "manual.pinUnavailable")
        trialNoteTick = live.sampled
        rebuild("trial")
    }
    private var confirmBox: WorkbenchArea? = null
    private var toolsBox: WorkbenchArea? = null
    private var viewport = WorkbenchArea(0,0,0,0)
    private var ledgerStrip: WorkbenchArea? = null
    private var drawnReceipt: String? = null
    private var commandDock: WorkbenchArea? = null
    private var toolDock: WorkbenchArea? = null
    private val scenePanels = ArrayList<WorkbenchArea>(3)
    private var navOffset = 0
    private var navigation = emptyList<NavSection>()
    private val hoverMotion = mutableMapOf<String, ChaosInteractionMotion.Hover>()
    private var pressedKey: String? = null
    private var pressAt = -1L
    private var routeFlash = -1L
    private val inspectorReveal = ChaosInteractionMotion.Reveal()
    private val toolsReveal = ChaosInteractionMotion.Reveal()
    private val confirmReveal = ChaosInteractionMotion.Reveal()
    private var frameTime = 0L
    private var detailsBox: WorkbenchArea? = null
    private var partList = WorkbenchArea(0,0,0,0)
    private var partShown = emptyList<Part>()
    private var scrollMax = 0
    private var detailOffset = 0
    private var detailMax = 0
    private var dragButton = -1
    private var dragMotion = 0.0
    private var lastRefresh = Long.MIN_VALUE/2
    private var cadence = 20
    private var commandState = ""
    private var tooltip: Component? = null
    private var pointerX = 0
    private var pointerY = 0
    private val groups = listOf("all","controller","ring","shell","node","cluster","extractor","capture","decomposer","facility","microcosm").filterNot { rift && it=="shell" }
    private val modelPage get() = page == Page.OVERVIEW || page == Page.ORBIT && !map
    private val preview get() = OrbitalClientConfig.quality() != OrbitalClientConfig.Quality.OFF
    private fun reading() = ChaosWorkbenchReadings(live, Util.getMillis())
    private val commandReceipt get() = commands.receiptKey().takeUnless { it == "ack." }
    private fun observationView(now: Long = Util.getMillis()) =
        if (page == Page.UNIVERSE && preview) scene.currentObservation(live, now) else null

    override fun init() {
        val settings = UiPreferences.configured()
        configuredReduced = settings.reducedMotion()
        highContrast = settings.highContrast()
        rebuild()
    }

    private fun shape(): StellarWorkbenchLayout {
        val normal = width >= 525
        val paneWidth = if (normal) (width / 4).coerceIn(140, 184) else (width * 2 / 5).coerceIn(72, 140)
        val base = StellarWorkbenchLayout.measure(width, height, false, details[page.ordinal], 0, full,
            navigationWidth = 104, navigationHeight = 230, inspectorWidth = paneWidth,
            minimumWorkspace = 253, dockWidth = minOf(width, 470))
        val brand = base.header.copy(width = minOf(base.header.width, if (normal) 144 else 126),
            height = if (normal) 38 else 32)
        val top = (if (full) base.header.y else brand.bottom + 6).coerceAtMost(base.workspace.bottom)
        fun fromTop(a: WorkbenchArea) = a.copy(y = top, height = (a.bottom - top).coerceAtLeast(0))
        val nav = fromTop(base.navigation).let { it.copy(height = minOf(it.height, 230)) }
        val workspace = fromTop(base.workspace)
        val inspector = base.inspector?.let(::fromTop)?.let {
            if (page == Page.OVERVIEW && base.inspectorDrawer && workspace.height >= 91)
                it.copy(height = (it.height - ledgerHeight(normal) - 9).coerceAtLeast(0)) else it
        }
        // Align the dock to the working area, not the screen; the left rail and sidecar do not frame it.
        val dock = if (full) base.dock else base.dock.copy(x = base.workspace.x, width = base.workspace.width)
        val adapted = base.copy(header = brand, navigation = nav, workspace = workspace,
            inspector = inspector, dock = dock)
        return native?.let(adapted::excluding) ?: adapted
    }

    private fun ledgerHeight(normal: Boolean) = if (normal) 55 else 36

    private data class NavSection(val label: String, val first: Int, val count: Int, val box: WorkbenchArea)
    private val navigationRanges = listOf(0..1, 2..5, 6..7)
    private val navigationLabels = listOf("operation", "engineering", "service")
    private val navStep get() = if (layout.labels) 21 else 15
    private val navHeading get() = if (layout.labels) 13 else 9
    private val navGap get() = if (layout.labels) 6 else 4

    private fun navigationRows(): Int {
        val nav = layout.navigation
        if (full || nav.width < 20 || nav.height < navStep + navHeading + 6) return 0
        return ((nav.height - 6 - 3 * navHeading - 2 * navGap) / navStep).coerceIn(1, Page.entries.size)
    }

    private fun sections(count: Int): List<NavSection> = buildList {
        val nav = layout.navigation
        var top = nav.y + 3
        for ((i, range) in navigationRanges.withIndex()) {
            val first = maxOf(navOffset, range.first)
            val last = minOf(navOffset + count - 1, range.last)
            if (last < first) continue
            val n = last - first + 1
            val extent = navHeading + n * navStep
            add(NavSection(navigationLabels[i], first, n, WorkbenchArea(nav.x, top, nav.width, extent)))
            top += extent + navGap
        }
    }

    private fun navigationArea(): WorkbenchArea {
        val nav = layout.navigation
        return nav.copy(height = navigation.lastOrNull()?.let { it.box.bottom - nav.y + 3 } ?: 0)
    }

    private fun showNavigation(index: Int) {
        val rows = navigationRows()
        if (rows == 0) return
        navOffset = navOffset.coerceIn((index-rows+1).coerceAtLeast(0), index)
            .coerceIn(0, Page.entries.size-rows)
    }

    private fun select(newPage: Page) {
        if (page == newPage && !full) return
        if (modelPage) cameras[page.ordinal] = scene.structure?.view()
        if (page != newPage) {
            routeFlash = if (reduced) -1L else Util.getMillis()
            scene.hideObservation()
        }
        page = newPage
        full = false
        showNavigation(page.ordinal)
        showTools = false
        detailOffset = 0
        dragButton = -1
        commands.disarm()
        if (modelPage) scene.structure?.view(cameras[page.ordinal])
        StarLifterTerminalSounds.NAVIGATE.play()
        rebuild("page.${page.id}")
    }

    private fun toggleFull() {
        full = !full; showTools = false; dragButton = -1
        rebuild("full")
    }

    private fun request(action: Action) {
        ShanhaiNetwork.CHANNEL.sendToServer(OrbitalTerminalPacket.Request(session.session(), action))
    }

    private fun allowed(now: Long) = live.valid(now) && live.number("controlRevision") != null && live.data.contains("enabled")
    private fun updateCommand(now: Long) {
        commands.observe(allowed(now), live.data.getBoolean("enabled"), live.data.getLong("controlRevision"))
        commands.tick(now)
    }
    private fun commandButton() {
        val now = Util.getMillis()
        if (!allowed(now) || commands.pending()) return
        commands.arm(live.data.getBoolean("enabled"), live.data.getLong("controlRevision"))
        rebuild("cancel")
    }
    private fun cancel() { commands.disarm(); rebuild("machine") }
    private fun submit() {
        val now = Util.getMillis()
        updateCommand(now)
        commands.submit(session.session(), now)?.let {
            ShanhaiNetwork.CHANNEL.sendToServer(it)
            StarLifterTerminalSounds.SUBMIT.play()
        }
        rebuild("machine")
    }

    override fun tick() {
        val now = Util.getMillis()
        updateCommand(now)
        if (live.connected && now - lastRefresh >= cadence * 50L) {
            lastRefresh = now
            request(Action.REFRESH)
        }
        val next = buttonsState(now)
        if (next != commandState) rebuild()
    }

    private fun buttonsState(now: Long): String {
        val r = ChaosWorkbenchReadings(live, now)
        val canPin = page == Page.ARCHIVE && chapter == chapters-1 && trial.canCapture(live,now)
        return "$canPin/${r.canInspect}/${r.fault}/${allowed(now)}/${live.data.getBoolean("enabled")}/${commands.armed()}/${commands.receiptKey()}/$preview/${observationView(now) != null}"
    }

    private fun accepted(p: OrbitalTerminalPacket) {
        val now = Util.getMillis()
        if (!live.accept(p, now, client.level?.gameTime ?: -1L)) return
        if (commands.matches(p.replyTo()) && TRACE) GTDishanhaiMod.LOGGER.info(
            "[CHAOS-WORKBENCH-CONTROL] client session={} request={} result={}", p.session(), p.replyTo(), p.result())
        commands.receipt(p.replyTo(), p.result())
        updateCommand(now)
        if (buttonsState(now) != commandState) rebuild()
    }

    private var restoreId: String? = null
    private inner class Key(val id: String, val box: WorkbenchArea, label: Component, val glyph: String, val primary: Boolean,
                            val selected: Boolean, val captions: Boolean, val shortLabel: Component?,
                            private val invoke: () -> Unit) :
        AbstractButton(box.x, box.y, box.width, box.height, label) {
        override fun onPress() {
            if (!reduced) {
                pressedKey = id
                pressAt = Util.getMillis()
            }
            invoke()
        }
        override fun updateWidgetNarration(n: NarrationElementOutput) = defaultButtonNarrationText(n)
        override fun renderWidget(g: GuiGraphics, mx: Int, my: Int, dt: Float) {
            val mouse = isHovered && active
            val focused = isFocused && client.lastInputType.isKeyboard
            val hover = hoverMotion.getOrPut(id) { ChaosInteractionMotion.Hover() }
                .level(if (mouse) 1f else 0f, frameTime, reduced || !active)
            val press = if (active && pressedKey == id && !reduced)
                ChaosInteractionMotion.press(frameTime, pressAt) else 0f
            val paint = if (!primary) null else if (commands.pending() && id == "machine")
                TerminalActionStyle.PENDING else TerminalActionStyle.action(active, id == "submit", false, false)
            val ink = paint?.ink ?: if (!active) MUTED else if (mouse || selected || focused) INK else LIGHT
            if (paint != null) {
                // Keep the semantic armed/pending/disabled colors and the keyboard ring distinct.
                val face = if (paint == TerminalActionStyle.READY) ChaosInteractionMotion.tint(
                    ChaosInteractionMotion.tint(paint.face, TerminalActionStyle.HOVER.face, hover),
                    TerminalActionStyle.PRESSED.face, press) else paint.face
                val edge = if (paint == TerminalActionStyle.READY) ChaosInteractionMotion.tint(
                    ChaosInteractionMotion.tint(paint.edge, TerminalActionStyle.HOVER.edge, hover),
                    TerminalActionStyle.PRESSED.edge, press) else paint.edge
                com.dishanhai.sh_better_ui.client.gui.scaled.RoundedCorners.draw(g,
                    box.x.toFloat(), box.y.toFloat(), box.width.toFloat(), box.height.toFloat(), 4f, 1f, edge, face)
            } else if (hover > 0f || selected || focused || press > 0f) {
                // Tint the existing glass insert; keep the widget's rectangle and glyph fixed.
                val entry = if (selected && !reduced) 1f - ChaosInteractionMotion.reveal(frameTime, routeFlash) else 0f
                val alpha = (if (selected) 41 else if (focused) 24 else 0) + ((hover + entry) * 30f).toInt()
                com.dishanhai.sh_better_ui.client.gui.scaled.RoundedCorners.draw(g,
                    box.x.toFloat(), box.y.toFloat(), box.width.toFloat(), box.height.toFloat(), 4f, 0f, 0,
                    (alpha shl 24) or 0xcdd6e5)
                if (selected) {
                    val track = ((box.height-6) * (1f - .65f * entry)).toInt()
                    val top = box.y + (box.height-track)/2
                    g.fill(box.x+2, top, box.x+3, top+track, FOCUS)
                }
            }
            if (press > 0f) {
                val alpha = (press * 155f).toInt()
                val rgb = if (paint == TerminalActionStyle.READY || paint == TerminalActionStyle.ARMED) 0x48566b else 0xe2e5ec
                g.fill(box.x+4, box.bottom-3, box.right-4, box.bottom-1, (alpha shl 24) or rgb)
            }
            val icon = minOf(12, box.height - 4, box.width - 4)
            val labelWidth = box.width - icon - 12
            val showText = captions && labelWidth > 10
            glyph(g, this.glyph, if (showText) box.x + 5 else box.x + (box.width - icon)/2,
                box.y + (box.height-icon)/2, icon, ink)
            if (showText) text(g, shortLabel ?: message, box.x + icon + 9, box.y + (box.height-9)/2, labelWidth, ink,
                if (primary) Role.ACTION else Role.BODY)
            if (focused) TerminalActionStyle.focus(g, box.x, box.y, box.width, box.height, 4f)
        }
    }

    private fun key(id: String, box: WorkbenchArea, label: Component, icon: String, primary: Boolean = false,
                    selected: Boolean = false, captions: Boolean = true, active: Boolean = true,
                    shortLabel: Component? = null, run: () -> Unit) {
        if (box.width < 16 || box.height < 13) return
        val widget = Key(id, box, label, icon, primary, selected, captions, shortLabel, run)
        widget.active = active
        widget.setTooltip(Tooltip.create(label))
        keys[id] = addRenderableWidget(widget)
    }

    private fun rebuild(wanted: String? = null, measured: StellarWorkbenchLayout? = null) {
        restoreId = wanted ?: keys.entries.firstOrNull { it.value === focused }?.key
        clearWidgets()
        keys.clear()
        val previous = layout
        if (measured == null) native = StellarWorkbenchFoundation.notice(width, client)
        layout = measured ?: shape()
        if (layout != previous) scene.hideObservation()
        if (layout.navigation != previous.navigation) showNavigation(page.ordinal)
        navigation = emptyList()
        scene.invalidate()
        commandState = buttonsState(Util.getMillis())
        confirmBox = null
        toolsBox = null
        commandDock = null
        toolDock = null
        if (commands.armed()) {
            val w = minOf(292, width - 18)
            val y = (height - 103) / 2
            val box = WorkbenchArea((width-w)/2, y, w, 103)
            confirmBox = box
            val bw = (w-27)/2
            key("cancel", WorkbenchArea(box.x+9,box.bottom-30,bw,22), chaosText("control.cancel"), "close", run=::cancel)
            key("submit", WorkbenchArea(box.right-bw-9,box.bottom-30,bw,22),
                chaosText(if (commands.confirmingStop()) "control.confirmStop" else "control.confirmStart"),
                if (commands.confirmingStop()) "pause" else "play", primary=true, run=::submit)
        } else {
            val count = navigationRows()
            navOffset = navOffset.coerceIn(0, Page.entries.size-count)
            navigation = sections(count)
            for (section in navigation) {
                val area = section.box
                repeat(section.count) { i ->
                    val target = Page.entries[section.first+i]
                    val tab = WorkbenchArea(area.x+2, area.y+navHeading+i*navStep, area.width-4, navStep-1)
                    key("page.${target.id}", tab, target.title, target.glyph,
                        selected = page == target, captions = layout.labels) { select(target) }
                }
            }
            toolbar()
            if (showTools) toolRows()
        }
        val target = keys[restoreId]?.takeIf { it.active } ?: keys[if (commands.armed()) "cancel" else "page.${page.id}"]
            ?: keys.values.firstOrNull { it.active }
        if (target != null && target.active) setFocused(target)
    }

    private data class Item(val id: String,val label: Component,val glyph: String,val active: Boolean = true,
                            val run: () -> Unit)
    private fun item(id: String, label: String, glyph: String, active: Boolean = true, run: () -> Unit) =
        Item(id, chaosText(label), glyph, active, run)

    private fun toolbar() {
        val now = Util.getMillis()
        val reading = ChaosWorkbenchReadings(live, now)
        val observing = observationView(now) != null
        val machine = item("machine", if (commands.pending()) "control.waiting" else
            if (live.data.getBoolean("enabled")) "stop" else "start",
            if (live.data.getBoolean("enabled")) "pause" else "play", allowed(now) && !commands.pending(), ::commandButton)
        val diagnostics = item("conditions", "spatial.conditionsAction", "diagnostic") { select(Page.DIAGNOSTICS) }
        val observe = item("observe", "workbench.observe", "star") { select(Page.UNIVERSE) }
        val locate = if(page==Page.DIAGNOSTICS) faultPart(reading)?.takeIf { preview }?.let { p ->
            item("locate","r7.locate","locate") { focusFault(p) }
        } else null
        val main = when (page) {
            Page.OVERVIEW -> if (reading.canInspect) diagnostics else machine
            Page.UNIVERSE -> item("full", if (full) "restore" else "fullscreen",
                if (full) "close" else "fullscreen", full || observing, ::toggleFull)
            Page.CLUSTER, Page.ORBIT -> item("filter", "filter", "distinct_io") { nextGroup() }
                .copy(label=chaosText("filter", chaosText("group.${groups[group]}")))
            Page.RESOURCES -> diagnostics
            Page.SCHEDULE -> machine
            Page.DIAGNOSTICS -> locate ?: if (live.connected && !live.gap)
                item("refresh", "refresh", "reset") { request(Action.REFRESH) }
                else item("closeOffline","workbench.close","close",run=::onClose)
            Page.ARCHIVE -> if (chapter == chapters-1)
                item("trial","manual.pin","archive",trial.canCapture(live,now),::pinWindow)
                else item("chapter","workbench.next","archive") { openChapter(chapter+1) }
        }
        val extras = when (page) {
            Page.OVERVIEW -> if (reading.canInspect) listOf(machine, observe) else listOf(observe, diagnostics)
            Page.UNIVERSE -> listOf(item("lock","lockCore","locked",observing) {
                observationView()?.let { it.lock(-1); scene.invalidate() }
            })
            Page.CLUSTER, Page.ORBIT -> listOf(item("next","nextPart","ring") { nextPart() })
            Page.ARCHIVE -> if (chapter == chapters-1) listOf(item("chapter","workbench.next","archive") { openChapter(0) })
                else listOf(item("manual","ops.handbook","archive") { openChapter(4) })
            Page.SCHEDULE -> listOf(item("trialPage","ops.compare","archive") { openChapter(chapters-1) },
                item("certification","manual.research.title","diagnostic") { openChapter(4+ChaosFieldManual.RESEARCH) })
            Page.DIAGNOSTICS -> if (locate!=null && live.connected && !live.gap)
                listOf(item("refresh","refresh","reset") { request(Action.REFRESH) }) else emptyList()
            else -> emptyList()
        }
        val items = listOf(main) + extras + listOfNotNull(
            item("details", if (details[page.ordinal]) "workbench.hideDetails" else "workbench.details", "workbench_panels") {
                details[page.ordinal] = !details[page.ordinal]; detailOffset = 0; showTools=false; rebuild("details")
            }.takeUnless { full },
            item("tools","r6.tools","render") { showTools=!showTools; rebuild("tools") }.takeIf { tools().isNotEmpty() })
        val d = layout.dock
        panelDock(items, d)
    }

    private fun panelDock(items: List<Item>, d: WorkbenchArea) {
        if (d.height <= 0 || d.width < 95) return
        val secondary = items.drop(1)
        val gap = 6
        val cell = 24
        val primary = items.first()
        val room = (d.width - (if (secondary.isEmpty()) 0 else cell * secondary.size + 8 + gap)).coerceAtLeast(30)
        val leadWidth = (letters.width(font, primary.label, 11, Role.ACTION) + 35).coerceIn(109, 216).coerceAtMost(room)
        val lead = WorkbenchArea(d.x, d.y, leadWidth, d.height)
        commandDock = lead
        key(primary.id, lead.inset(2), primary.label, primary.glyph, primary = true, active = primary.active, run = primary.run)
        if (secondary.isEmpty()) return

        val natural = secondary.map { (letters.width(font, it.label, 10, Role.BODY) + 28).coerceIn(52, 129) }
        val toolRoom = (d.right - lead.right - gap).coerceAtLeast(0)
        val labelsFit = natural.sum() + 8 <= toolRoom
        val captions = arrayOfNulls<Component>(secondary.size)
        var remaining = toolRoom - 8 - cell * secondary.size
        val widths = secondary.mapIndexed { i, a ->
            if (labelsFit) {
                captions[i] = a.label
                natural[i]
            } else {
                val name = when (a.id) {
                    "observe" -> chaosText("workbench.be.shortObserve")
                    "details" -> a.label
                    else -> null
                }
                val span = name?.let { (letters.width(font,it,10,Role.BODY) + 27).coerceAtLeast(cell) } ?: cell
                if (span - cell <= remaining) {
                    remaining -= span-cell
                    captions[i] = name
                    span
                } else cell
            }
        }
        val toolsWidth = minOf(widths.sum() + 8, toolRoom)
        val bar = WorkbenchArea(d.right - toolsWidth, d.y, toolsWidth, d.height)
        toolDock = bar
        var x = bar.x + 4
        for ((i, a) in secondary.withIndex()) {
            val span = minOf(widths[i], bar.right - x)
            key(a.id, WorkbenchArea(x, d.y + 2, span, d.height - 4), a.label, a.glyph,
                captions = captions[i] != null, active = a.active, shortLabel = captions[i], run = a.run)
            x += span
        }
    }

    private fun tools(): List<Item> = when (page) {
        Page.OVERVIEW -> listOf(
            item("overviewFull","fullscreen","fullscreen",preview && live.valid(Util.getMillis()) && live.number("seed") != null) { select(Page.UNIVERSE); toggleFull() },
            item("fit","spatial.fit","fit",preview) { scene.structure?.reset(); scene.invalidate() },
            item("part","nextPart","distinct_io",preview) { nextPart() })
        Page.UNIVERSE -> listOf(
            item("nextTarget","nextObject","star",(observationView()?.count() ?: 0) > 0) {
                observationView()?.let {
                    if (it.count() > 0) { it.lock(Math.floorMod(it.selection()+1,it.count())); scene.invalidate() }
                }
            },
            item("fit","spatial.fit","fit",observationView() != null) {
                observationView()?.let { it.reset(); scene.invalidate() }
            },
            item("quality",if(low) "qualityLow" else "qualityStd","render") { low=!low; scene.invalidate(); rebuild("tools") })
        Page.ORBIT -> listOf(
            item("projection",if(map) "spatial.volume" else "spatial.map","orthographic") { map=!map; rebuild("tools") },
            item("section","slice.$layer","ring") { layer=(layer+1)%3; scene.structure?.sectionView(layer); scene.invalidate(); rebuild("tools") },
            item("isolate",if(isolate) "spatial.allParts" else "spatial.isolate","distinct_io",!map) { isolate=!isolate; scene.invalidate(); rebuild("tools") },
            item("fit","spatial.fit","fit",preview&&!map) { scene.structure?.reset(); scene.invalidate() })
        Page.ARCHIVE -> listOf(
            item("prev","workbench.previous","archive") { openChapter(chapter-1) },
            item("trialPage","ops.compare","clock") { openChapter(chapters-1) },
            item("certification","manual.research.title","diagnostic") { openChapter(4+ChaosFieldManual.RESEARCH) },
            item("replay","ops.replay","play",!reduced) { select(Page.OVERVIEW); opening.replay(Util.getMillis()) },
            item("material",if(flat) "materialFlat" else "materialGlass","render") { flat=!flat; rebuild("tools") },
            item("cadence","cadence","clock") { cadence=TerminalTelemetry.nextInterval(cadence); rebuild("tools") }
                .copy(label=chaosText("cadence",cadence)),
            item("motion",if(reduced) "motionOff" else "motionOn","status_orbit") { reducedOverride=!reduced; scene.invalidate(); rebuild("tools") })
        else -> emptyList()
    }

    private fun toolRows() {
        val actions = tools()
        val d = layout.dock
        if (actions.isEmpty() || d.width < 115 || d.y < 64) return
        val w = minOf(d.width,258)
        val h = 10 + 21*((actions.size+1)/2)
        val box = WorkbenchArea(d.right-w,d.y-h-4,w,h)
        toolsBox = box
        val span=(w-12)/2
        actions.forEachIndexed { i,a ->
            key(a.id,WorkbenchArea(box.x+5+(i%2)*(span+2),box.y+5+i/2*21,span,20),a.label,a.glyph,active=a.active) {
                showTools=false
                a.run()
                if (keys.containsKey(a.id)) rebuild("tools")
            }
        }
    }

    private val parts by lazy { OrbitalTerminalTopology.parts(rift) }
    private val partGroups by lazy { parts.groupBy { it.group() } }
    private fun visibleParts(): List<Part> = partGroups[groups[group]] ?: parts.takeIf { group==0 } ?: emptyList()
    private fun nextGroup() {
        group=(group+1)%groups.size; selected=null; scrolls[page.ordinal]=0
        rebuild("filter")
    }
    private fun selectPart(part: Part) {
        selected=part
        if (modelPage) scene.structureView().select(parts.indexOf(part),true)
        scene.invalidate()
    }
    private fun nextPart() {
        val available=visibleParts()
        if(available.isNotEmpty()) selectPart(available[((selected?.let(available::indexOf) ?: -1)+1)%available.size])
    }
    private fun faultPart(r: ChaosWorkbenchReadings): Part? {
        val offset=r.fault?.subtract(origin) ?: return null
        return parts.find { it.offset()==offset }
    }
    private fun focusFault(part: Part) {
        group=0; layer=0; map=false; isolate=false
        scrolls[Page.ORBIT.ordinal]=0
        select(Page.ORBIT)
        selectPart(part)
    }

    override fun render(g: GuiGraphics, mouseX: Int, mouseY: Int, dt: Float) {
        // Size, route, focus and drawer changes rebuild through their input handlers.
        // Only vanilla toasts can change the layout independently between frames.
        val notice = StellarWorkbenchFoundation.notice(width, client)
        if (notice != native) {
            native = notice
            val measured = shape()
            if (measured != layout) rebuild(measured = measured)
        }
        pointerX=mouseX; pointerY=mouseY; tooltip=null; scrollMax=0
        partList=WorkbenchArea(0,0,0,0)
        detailsBox=null
        drawnReceipt=null
        val now=Util.getMillis()
        frameTime = now
        if (reduced) {
            routeFlash = -1L
            pressedKey = null
        }
        val r=ChaosWorkbenchReadings(live,now)
        scenePanels.clear()
        viewport = layout.workspace
        ledgerStrip = null
        val observation = page == Page.UNIVERSE
        if (page == Page.OVERVIEW && viewport.height >= 91) {
            val h = ledgerHeight(layout.labels)
            ledgerStrip = WorkbenchArea(viewport.x, viewport.bottom-h, viewport.width, h)
            viewport = viewport.copy(height = viewport.height-h-5)
        }
        val drawer = layout.inspector?.takeIf { layout.inspectorDrawer }
        if (drawer != null && drawer.x - viewport.x >= 78)
            viewport = viewport.copy(width = drawer.x - viewport.x - 6)
        if (modelPage && preview) scene.structureView().isolate(if (page==Page.ORBIT && isolate) selected?.module() else null,
            if(page==Page.ORBIT) layer else 0)
        else scene.structure?.isolate(null,0)
        StarLifterProfile.begin("Chaos.Workbench",true).use {
            TerminalHudState().use {
                val clientTick = client.level?.gameTime ?: -1L
                scene.draw(g,width,height,viewport,modelPage,observation,live,now,now-openedAt,
                    ((client.level?.gameTime ?: 0L)%240_000L+dt)/20f,clientTick,skyBound(),low,reduced,highContrast,mouseX,mouseY)
                val openingTime = opening.elapsed(now,reduced || !live.connected || live.gap || r.condition=="fault")
                if (openingTime != null) {
                    opening.draw(g,font,letters,width,height,layout.header,openingTime,r)
                    g.flush()
                    return
                }
                if(!full) {
                    header(g, now)
                    rail(g)
                }
                when(page) {
                    Page.OVERVIEW -> {
                        overview(g,r)
                        if (!commands.armed()) showOverviewReceipt(g)
                    }
                    Page.UNIVERSE -> observe(g,r)
                    Page.CLUSTER,Page.ORBIT -> engineering(g,r)
                    Page.RESOURCES -> resourceFlow(g,r)
                    Page.SCHEDULE -> schedule(g,r)
                    Page.DIAGNOSTICS -> diagnostics(g,r)
                    Page.ARCHIVE -> archive(g)
                }
                if (!full && confirmBox == null && !reduced)
                    sweep(g, layout.workspace, ChaosInteractionMotion.reveal(now, routeFlash))
                details(g,r)
                inspectorReveal.hideIf(detailsBox == null)
                toolsReveal.hideIf(toolsBox == null)
                confirmReveal.hideIf(confirmBox == null)
                commandDock?.let { panel(g, it, .04f) }
                toolDock?.let { panel(g, it, .12f) }
                toolsBox?.let {
                    panel(g,it,.23f)
                    sweep(g,it,toolsReveal.frame(page, now, reduced))
                }
                confirmBox?.let { confirmation(g,it) }
                super.render(g,mouseX,mouseY,dt)
                if(native?.contains(mouseX.toDouble(),mouseY.toDouble())!=true)
                    tooltip?.let { g.renderTooltip(font,it,mouseX,mouseY) }
                g.flush()
            }
        }
    }

    private fun panel(g: GuiGraphics, area: WorkbenchArea, strength: Float = .08f) {
        if(area.width<=0 || area.height<=0) return
        if(flat || highContrast || !scene.glass.sceneAvailable()) com.dishanhai.sh_better_ui.client.gui.scaled.RoundedCorners.draw(g,
            area.x.toFloat(),area.y.toFloat(),area.width.toFloat(),area.height.toFloat(),5f,1f,RULE,0xf31b222e.toInt())
        else scene.glass.panel(g,area.x,area.y,area.width,area.height,Material.WORKBENCH_OPTICAL,strength)
    }
    // Reveal is visual only: it never moves or delays the focus, hit region, text, or live scene.
    private fun sweep(g: GuiGraphics, a: WorkbenchArea, reveal: Float) {
        if (reveal <= 0f || reveal >= 1f || a.width < 28 || a.height < 10) return
        val left = a.x + 8
        val end = left + ((a.width - 16) * reveal).toInt()
        if (end <= left) return
        val opacity = ((1f - reveal * reveal) * 158f).toInt()
        g.fill(left, a.y+2, end, a.y+3, (opacity shl 24) or 0xb9c9ed)
        g.fill(maxOf(left,end-14), a.y+2, end, a.y+4, (opacity shl 24) or 0xe9efff)
    }

    private fun scenePanel(g: GuiGraphics, area: WorkbenchArea) {
        scenePanels.add(area)
        panel(g,area)
    }

    private fun text(g: GuiGraphics, label: Component, x: Int, y: Int, room: Int, color: Int = INK,
                     role: Role = Role.BODY, slot: Int = 10) {
        if(room<1) return
        if(letters.draw(g,font,label,x,y,room,role.em(width,height,slot),color,role) &&
            WorkbenchArea(x,y,room,slot+3).contains(pointerX.toDouble(),pointerY.toDouble())) tooltip=label
    }
    private fun glyph(g: GuiGraphics, icon: String, x: Int, y: Int, size: Int, ink: Int = LIGHT) {
        if(size>0) StarLifterTerminalGlyphs.drawResource(g,"/assets/gt_shanhai/textures/gui/star_lifter/$icon.svg",x,y,size,size,ink,0f)
    }
    private fun clip(g: GuiGraphics, a: WorkbenchArea, block: () -> Unit) {
        if(a.width<=0||a.height<=0) return
        g.flush(); g.enableScissor(a.x,a.y,a.right,a.bottom)
        try { block(); g.flush() } finally { g.disableScissor() }
    }

    private fun rail(g: GuiGraphics) {
        val area = navigationArea()
        if (area.width <= 0 || area.height <= 0) return
        panel(g, area, .11f)
        for ((i, section) in navigation.withIndex()) {
            val b = section.box
            val type = if (layout.labels) "group" else "compactGroup"
            val label = chaosText("workbench.be.$type.${section.label}")
            val w = minOf(b.width-7,letters.width(font,label,8,Role.LABEL))
            val x = if (layout.labels) b.x+7 else b.x+(b.width-w)/2
            text(g,label,x,b.y+1,w,MUTED,Role.LABEL,8)
            if (i>0) g.fill(b.x+5,b.y-2,b.right-5,b.y-1,RULE)
        }
        val rows = navigationRows()
        if (rows < Page.entries.size) {
            val h = (area.height * rows / Page.entries.size).coerceAtLeast(6)
            val y = area.y + (area.height - h) * navOffset / (Page.entries.size - rows)
            g.fill(area.right-2,y,area.right-1,y+h,FOCUS)
        }
    }

    private fun header(g: GuiGraphics, now: Long) {
        val h = layout.header
        if (h.width <= 35 || h.height <= 21) return
        panel(g, h, .10f)
        com.dishanhai.gt_shanhai.client.branding.BrandClient.drawCeremonial(g, (h.x+8).toFloat(),
            (h.y+(h.height-19)/2).toFloat(),19f,com.dishanhai.gt_shanhai.client.branding.BrandClient.Tone.MONO_LIGHT,1f)
        g.fill(h.x+32, h.y+7, h.x+33, h.bottom-7, RULE)
        val left = h.x+39
        text(g, chaosText("workbench.shortBrand"), left, h.y+5, h.right-left-4, INK, Role.TITLE, 15)
        text(g, if (layout.labels) chaosText("r6.group") else page.title, left, h.y+22, h.right-left-4, MUTED, Role.LABEL, 9)

        val link = live.link(now)
        val key = link.name.lowercase(java.util.Locale.ROOT)
        val label = chaosText("r6.link.$key")
        val w = letters.width(font, label, 9, Role.LABEL) + 22
        val badge = WorkbenchArea(width - h.x - w, h.y+2, w, 19)
        if (badge.x > h.right + 6 && native?.overlaps(badge) != true) {
            panel(g, badge, .13f)
            val ink = if(link == TerminalTelemetry.Link.LIVE) LIGHT else WARNING
            g.fill(badge.x+8, badge.y+8, badge.x+11, badge.y+11, ink)
            text(g, label, badge.x+16, badge.y+5, w-21, ink, Role.LABEL, 9)
        }
    }

    private fun phaseInk(r: ChaosWorkbenchReadings) = when {
        r.condition=="fault" -> FAULT
        r.canInspect -> WARNING
        r.current -> FOCUS
        else -> INK
    }

    private fun condition(g: GuiGraphics,box: WorkbenchArea,r: ChaosWorkbenchReadings,
                          label: Component=chaosText("workbench.phase")): Int {
        val room=box.width-18
        if(room<36 || box.height<42) return box.y
        val ink=phaseInk(r)
        val lines=letters.wrap(font,r.explanation,room).take(3)
        val h=minOf(box.height,40+11*lines.size)
        panel(g,box.copy(height=h))
        g.fill(box.x+2,box.y+7,box.x+3,box.y+h-7,ink)
        text(g,label,box.x+10,box.y+7,room,MUTED,Role.LABEL)
        text(g,r.phase,box.x+10,box.y+19,room,ink,Role.TITLE,14)
        clip(g,WorkbenchArea(box.x+10,box.y+36,room,h-39)) {
            lines.forEachIndexed { i,row -> letters.row(g,font,row,box.x+10,box.y+36+i*11,LIGHT) }
        }
        return box.y+h
    }

    private fun overview(g: GuiGraphics,r: ChaosWorkbenchReadings) {
        ledgerStrip?.let { operatorReading(g, it, r) }
        val s=scene.structure
        if(!preview || s?.ready()!=true) {
            text(g,chaosText(if(!preview) "previewOff" else if(s?.failed()==true) "spatial.meshFailed" else "spatial.meshPending"),
                viewport.x+8,viewport.y+7,viewport.width-16,LIGHT)
        } else if(selected!=null && s.project(selected!!.offset(),marker)) {
            labelTarget(g,chaosText("group.${selected!!.group()}"),7)
        }
    }

    /** The normal action dock always shows its own result without opening a detail pane. */
    private fun showOverviewReceipt(g: GuiGraphics) {
        val receipt = commandReceipt ?: return
        if (viewport.width < 54 || viewport.height < 20) return
        val label = chaosText(receipt)
        val w = (letters.width(font,label,10,Role.BODY) + 24).coerceAtMost(viewport.width)
        val badge = WorkbenchArea(viewport.x,viewport.bottom-19,w,17)
        val ink = when (commands.outcome) {
            "applied" -> FOCUS
            "pending" -> LIGHT
            else -> WARNING
        }
        scenePanel(g,badge)
        g.fill(badge.x+5,badge.y+7,badge.x+8,badge.y+10,ink)
        text(g,label,badge.x+13,badge.y+4,w-17,ink)
        drawnReceipt=receipt
    }

    private fun operatorReading(g: GuiGraphics, a: WorkbenchArea, r: ChaosWorkbenchReadings) {
        if (a.width < 108) return
        panel(g, a, .17f)
        val compact = a.height < 45 || a.width < 365
        val phaseWidth = if (compact) a.width * 36 / 100 else a.width * 39 / 100
        val ink = phaseInk(r)
        val heading = if (compact) 5 else 16
        g.fill(a.x+6, a.y+7, a.x+8, a.bottom-7, ink)
        if (!compact) text(g, chaosText("workbench.phase"), a.x+15,a.y+5,phaseWidth-24,MUTED,Role.LABEL,9)
        text(g,r.phase,a.x+15,a.y+heading,phaseWidth-24,ink,Role.TITLE,if (compact) 14 else 18)
        val explanation = if (compact) r.compactExplanation else r.explanation
        text(g,explanation,a.x+15,a.y+(if(compact) 22 else 39),phaseWidth-21,LIGHT,Role.BODY,9)

        val window = r.window
        // Three separate questions: what ran here, what finished here, what is still waiting?
        val hasReceipt = window.state==ChaosWindowReadings.State.SETTLED
        val fields = if(hasReceipt) listOf("ops.advanced" to window.reading("processedBranches"),
            "ops.settled" to window.reading("completedSamples"), "workbench.be.pending" to r.latest("pending"))
        else listOf("ops.sampling" to chaosText("ops.short."+window.state.key),
            "workbench.be.pending" to r.latest("pending"))
        val step = (a.width-phaseWidth-4)/fields.size
        for ((i, field) in fields.withIndex()) {
            val x = a.x + phaseWidth + i*step
            g.fill(x,a.y+7,x+1,a.bottom-7,RULE)
            text(g,chaosText(field.first),x+6,a.y+(if(compact) 5 else 7),step-9,MUTED,Role.LABEL,9)
            val phrase = !hasReceipt && i==0
            text(g,field.second,x+6,a.y+(if(compact) 17 else 22),step-9,INK,
                if(phrase) Role.BODY else Role.FIGURE,if(phrase) 11 else if(compact) 14 else 19)
        }
    }

    private fun observe(g: GuiGraphics,r: ChaosWorkbenchReadings) {
        val u=observationView()
        if(u==null) {
            val key=if(!preview) "previewOff" else if(!r.current || live.number("seed")==null) "r63.viewUnavailable" else "spatial.meshPending"
            text(g,chaosText(key),viewport.x+8,viewport.y+8,viewport.width-16,LIGHT)
            return
        }
        if(u.focusPoint(marker)) u.targetInfo()?.let {
            labelTarget(g,chaosText("morph.${it.kind()}"),u.markerRadius(viewport.height).coerceAtLeast(7))
        }
        if(!full) {
            val label=chaosText(if(viewport.width>=250) "workbench.cameraHint" else "workbench.cameraShort")
            val w=letters.width(font,label,9,Role.LABEL)+12
            if(w<=viewport.width-12 && viewport.height>=46) {
                val place=WorkbenchArea(viewport.x+6,viewport.bottom-18,w,15)
                scenePanel(g,place)
                text(g,label,place.x+5,place.y+3,w-10,MUTED,Role.LABEL,9)
            }
        }
    }

    private fun labelTarget(g: GuiGraphics,label: Component,radius: Int) {
        val x=viewport.x+(marker.x*viewport.width).toInt()
        val y=viewport.y+(marker.y*viewport.height).toInt()
        if(!viewport.contains(x.toDouble(),y.toDouble()))return
        val w=(letters.width(font,label,10,Role.BODY)+14).coerceAtMost(viewport.width-8)
        if(w<20)return
        val h=17
        val right=x+radius+6
        val farLeft=x-radius-w-6
        val pin=when {
            radius>minOf(viewport.width,viewport.height)/2 -> null
            right+w<=viewport.right-3 -> right
            farLeft>=viewport.x+3 -> farLeft
            else -> null
        }
        val left=pin ?: viewport.x+4
        val yy=if(pin==null) viewport.y+5 else (y-h/2).coerceIn(viewport.y+3,(viewport.bottom-h).coerceAtLeast(viewport.y+3))
        val tag=WorkbenchArea(left,yy,w,h)
        if(pin!=null) {
            g.fill(x-1,y-3,x+1,y+4,LIGHT);g.fill(x-3,y-1,x+4,y+1,LIGHT)
        }
        scenePanel(g,tag)
        text(g,label,left+6,yy+4,w-10,FOCUS)
    }

    private var plot = WorkbenchArea(0,0,0,0)
    private fun plotPoint(part: Part): Pair<Int,Int> {
        val p=part.offset()
        return plot.x+plot.width/2+p.x*plot.width/222 to
            plot.y+plot.height/2+(if(layer==2) -p.y else p.z)*plot.height/222
    }
    private fun engineering(g: GuiGraphics,r: ChaosWorkbenchReadings) {
        val a=viewport
        if(modelPage && preview) {
            val p=selected;val s=scene.structure
            if(p!=null && s?.project(p.offset(),marker)==true) labelTarget(g,chaosText("group.${p.group()}"),7)
            if(s?.ready()!=true || s.switchingGeometry())
                text(g,chaosText(if(s?.failed()==true) "spatial.meshFailed" else "spatial.meshPending"),a.x+8,a.y+6,a.width-16,LIGHT)
            return
        }
        if(page==Page.ORBIT && map) {
            val side=minOf(a.width-12,a.height-28).coerceAtLeast(1)
            plot=WorkbenchArea(a.x+(a.width-side)/2,a.y+23,side,side)
            panel(g,plot)
            text(g,Component.literal(if(layer==2)"X / Y" else "X / Z"),plot.x+6,plot.y+6,55,MUTED)
            g.fill(plot.x+plot.width/2,plot.y+17,plot.x+plot.width/2+1,plot.bottom-4,RULE)
            g.fill(plot.x+4,plot.y+plot.height/2,plot.right-4,plot.y+plot.height/2+1,RULE)
            clip(g,plot) {
                for(part in visibleParts()){
                    val (x,y)=plotPoint(part)
                    val color=if(part==selected) FOCUS else LIGHT
                    g.fill(x-2,y-2,x+3,y+3,color)
                }
            }
            return
        }
        text(g,page.title,a.x+6,a.y+5,a.width-12,INK,Role.TITLE,14)
        val available=visibleParts()
        val row=23
        partList=WorkbenchArea(a.x+5,a.y+25,a.width-10,(a.height-26).coerceAtLeast(0))
        val cap=partList.height/row
        scrollMax=(available.size-cap).coerceAtLeast(0)
        val partStart=scrolls[page.ordinal].coerceIn(0,scrollMax)
        partShown=available.subList(partStart,minOf(available.size,partStart+cap))
        partShown.forEachIndexed { i,p ->
            val tile=WorkbenchArea(partList.x,partList.y+i*row,partList.width,row-2)
            panel(g,tile,if(p==selected).23f else .06f)
            val detailWidth=(tile.width*2/5).coerceAtLeast(30)
            text(g,chaosText("field",chaosText("group.${p.group()}"),p.id()),tile.x+7,tile.y+6,tile.width-detailWidth-8)
            text(g,r.status(p),tile.right-detailWidth,tile.y+6,detailWidth-6,if(p==selected)FOCUS else MUTED)
        }
    }

    private fun readout(g: GuiGraphics,a: WorkbenchArea,title: Component,fields: List<Pair<String,Component>>): Int {
        if(a.width<36 || a.height<16) return a.y
        val h=minOf(a.height,24+fields.size*16)
        panel(g,a.copy(height=h))
        text(g,title,a.x+8,a.y+7,a.width-16,INK,Role.TITLE,12)
        val keyWidth=(a.width*48/100).coerceAtLeast(20)
        clip(g,a.copy(height=h)) {
            fields.forEachIndexed { i,(key,value) ->
                val yy=a.y+22+i*16
                if(yy+9<h+a.y) {
                    if(i>0)g.fill(a.x+8,yy-4,a.right-8,yy-3,RULE)
                    text(g,chaosText(key),a.x+8,yy,keyWidth-11,MUTED,Role.LABEL)
                    text(g,value,a.x+keyWidth,yy,a.width-keyWidth-7,INK,Role.FIGURE,12)
                }
            }
        }
        return a.y+h
    }

    private fun telemetry(g: GuiGraphics,a: WorkbenchArea, paragraphs: List<Component>, detail: Boolean = false,
                          slide: Int = 0) {
        if(a.height<11 || a.width<10) return
        val lines=paragraphs.flatMap { letters.wrap(font,it,a.width-6) }
        val shown=a.height/13
        val max=(lines.size-shown).coerceAtLeast(0)
        val from=if(detail) {
            detailMax=max;detailOffset=detailOffset.coerceIn(0,max);detailOffset
        } else {
            scrollMax=max;scrolls[page.ordinal]=scrolls[page.ordinal].coerceIn(0,max);scrolls[page.ordinal]
        }
        clip(g,a) {
            for(i in from until minOf(from+shown,lines.size)) letters.row(g,font,lines[i],a.x+slide,a.y+(i-from)*13,LIGHT)
            if(max>0) {
                val bar=(a.height*shown/lines.size).coerceAtLeast(8)
                val top=a.y+(a.height-bar)*from/max
                g.fill(a.right-3,a.y,a.right-2,a.bottom,RULE)
                g.fill(a.right-3,top,a.right-1,top+bar,LIGHT)
            }
        }
    }

    private fun resourceFlow(g: GuiGraphics,r: ChaosWorkbenchReadings) {
        val a=viewport
        val w=r.window
        val last = if (rift) "ops.fieldRift" else "ops.fieldRoute"
        val y=windowBand(g,a,"ops.energyReceipt", w,
            listOf("ops.draw" to w.reading("drawInternal"),"ops.confinement" to w.reading("confinementSpent"),
                last to w.reading("fieldSpent"),"ops.branchWork" to w.reading("workSpent")))
        val room=WorkbenchArea(a.x,y+6,a.width,(a.bottom-y-6).coerceAtLeast(0))
        val rows=(if(w.state==ChaosWindowReadings.State.SETTLED)
            facts("ops.bufferTransition" to w.transition("bufferBefore","bufferAfter"),
                "ops.sourceCeiling" to w.reading("sourceCeilingInternal"))
            else if(live.number("bufferEnergy")!=null) facts("energy" to r.value("bufferEnergy","power")) else emptyList()) +
            listOf(chaosText("ops.units"),chaosText(if (rift) "riftEnergy" else "dysonCircuit"))
        if(room.height>20) {
            panel(g,room.copy(height=minOf(room.height,20+rows.sumOf{letters.wrap(font,it,room.width-22).size*13})),.12f)
            telemetry(g,room.inset(8),rows)
        }
    }

    /** One stamped row, not an animated simulation: each figure is taken from the *same* accepted window. */
    private fun windowBand(g:GuiGraphics,a:WorkbenchArea,title:String,window:ChaosWindowReadings,
                           cols:List<Pair<String,Component>>): Int {
        if(a.width<54 || a.height<36) return a.y
        val slim=a.width<292
        val settled=window.state==ChaosWindowReadings.State.SETTLED
        val h=minOf(a.height,if(!settled) 42 else if(slim) 68 else 82)
        panel(g,a.copy(height=h),.18f)
        val pad=if(slim) 6 else 10
        text(g,chaosText(title),a.x+pad,a.y+6,a.width-pad*2,INK,Role.TITLE,if(slim) 12 else 16)
        text(g,window.note(),a.x+pad,a.y+(if(slim) 22 else 25),a.width-pad*2,MUTED,Role.LABEL,9)
        if(!settled) return a.y+h
        val w=(a.width-2*pad)/cols.size
        cols.forEachIndexed { i,(key,value) ->
            val x=a.x+pad+i*w
            if(i>0) g.fill(x-3,a.y+39,x-2,a.y+h-7,RULE)
            text(g,chaosText(key),x+1,a.y+(if(slim) 36 else 42),w-5,LIGHT,Role.LABEL,9)
            text(g,value,x+1,a.y+(if(slim) 49 else 56),w-5,INK,Role.FIGURE,if(slim) 13 else 17)
        }
        return a.y+h
    }

    private fun schedule(g: GuiGraphics,r: ChaosWorkbenchReadings) {
        val a=viewport
        val w=r.window
        val y=windowBand(g,a,"ops.branchReceipt",w,listOf(
            "ops.capacity" to w.reading("capacityBranches"),"ops.supply" to w.reading("supplyBranches"),
            "ops.request" to w.reading("requestedBranches"),"ops.advanced" to w.reading("processedBranches")))
        val room=WorkbenchArea(a.x,y+6,a.width,(a.bottom-y-6).coerceAtLeast(0))
        if(room.height<14)return
        val total=OrbitalComputation.BRANCHES.toLong()
        val head=live.number("branchCursor")?.takeIf{r.current && (live.number("pending") ?: 0)>0 && it in 0L until total}
        val lines=buildList {
            if(w.state==ChaosWindowReadings.State.SETTLED) {
                add(chaosText("field",chaosText("ops.queueChange"),w.transition("backlogBefore","backlogAfter")))
                add(chaosText("field",chaosText("ops.settled"),w.reading("completedSamples")))
            } else if(live.number("pending")!=null) add(chaosText("field",chaosText("pending"),r.value("pending","sample")))
            commandReceipt?.let { add(chaosText("field",chaosText("controlReceipt"),chaosText(it))) }
            add(chaosText("ops.receiptLimit"))
        }
        val bar = head!=null && room.height>=48
        val barHeight=if(bar) 29 else 0
        val body = 14 + lines.sumOf{letters.wrap(font,it,room.width-22).size*13}
        panel(g,room.copy(height=minOf(room.height,body+barHeight)),.12f)
        if(head!=null && bar) {
            val x=room.x+9;val y0=room.y+6;val span=room.width-18
            text(g,chaosText("workbench.progress",head,total),x,y0,span,LIGHT,Role.LABEL)
            g.fill(x,y0+16,x+span,y0+18,RULE)
            val n=(span*head/total).toInt()
            if(n>0)g.fill(x,y0+16,x+n,y0+18,FOCUS)
        }
        telemetry(g,WorkbenchArea(room.x+8,room.y+7+barHeight,room.width-16,room.height-9-barHeight),lines)
    }

    private fun diagnostics(g: GuiGraphics,r: ChaosWorkbenchReadings) {
        val a=viewport.copy(width = minOf(viewport.width, 372))
        val y=condition(g,a,r,chaosText("r7.finding"))
        val action=when {
            !live.connected || live.gap -> chaosText("reopen")
            r.condition=="structure" -> chaosText("formHelp")
            r.fault!=null && faultPart(r)!=null && preview -> chaosText("workbench.locateHint")
            r.condition=="stale" || r.condition=="unknown" || r.condition=="link" -> chaosText("workbench.refreshHint")
            else -> null
        }
        val evidence=buildList {
            r.fault?.let { add(chaosText("field",chaosText("faultPosition"),it.toShortString())) }
            if(action!=null)add(action)
            if(live.data.contains("formed") || live.data.contains("enabled"))
                add(chaosText("r7.readiness",r.flags("formed"),r.flags("enabled")))
        }
        if (a.bottom-y >= 26 && evidence.isNotEmpty()) {
            val content = WorkbenchArea(a.x, y+6, a.width, a.bottom-y-6)
            val maxNeeded = 15 + evidence.sumOf { letters.wrap(font,it,content.width-26).size * 13 }
            val summary = content.copy(height = minOf(content.height, maxNeeded))
            panel(g, summary, .12f)
            telemetry(g, summary.inset(7), evidence)
        }
    }

    private fun archive(g: GuiGraphics) {
        val a=viewport
        val field = if (chapter >= 4) ChaosFieldManual.page(chapter-4,live,Util.getMillis(),trial) else null
        val title = field?.title ?: chaosText("spatial.book.$chapter")
        val label = chaosText("ops.chapterCount",chapter+1,chapters)
        val measure = minOf(a.width/3,letters.width(font,label,9,Role.LABEL)+4)
        text(g,title,a.x+8,a.y+7,a.width-measure-17,INK,Role.TITLE,15)
        text(g,label,a.right-measure-6,a.y+9,measure,MUTED,Role.LABEL,9)
        val lines=field?.lines ?: when(chapter) {
            0 -> listOf(chaosText("spatial.guide.structure"),chaosText("field",chaosText("origin"),origin.toShortString()),
                chaosText("field",chaosText("anchors"),parts.size),
                if(rift) chaosText("riftHall") else chaosText("spatial.guide.routes",OrbitalTerminalTopology.routes().size))
            1 -> if(rift) listOf(chaosText("riftEnergy"),chaosText("flowMatter"),chaosText("scheduleLimits"))
                 else listOf(chaosText("energyStartup"),chaosText("flowEnergy"),chaosText("dysonCircuit"),chaosText("flowMatter"),chaosText("scheduleLimits"))
            2 -> listOf(chaosText("renderNote"),chaosText("spatial.guide.camera"),chaosText(if(rift) "riftNodes" else "nodeLimits"))
            else -> listOf(chaosText("field",chaosText("host"),session.host().toShortString()),
                chaosText("field",chaosText("dimension"),session.dimension().toString()),
                chaosText("sourceNote"))
        }
        val body = a.inset(5).let { it.copy(y=it.y+25,height=(it.height-25).coerceAtLeast(0)) }
        val note = trialNote?.takeIf { chapter==chapters-1 && trialNoteTick==live.sampled }
        val rows = if (note==null) lines else listOf(note)+lines
        val height = minOf(body.height,16+rows.sumOf{letters.wrap(font,it,(body.width-22).coerceAtLeast(1)).size*13})
        if (height>12 && body.width>25) {
            val card=body.copy(height=height)
            panel(g,card,.13f)
            telemetry(g,card.inset(7),rows)
        }
    }

    private fun event(e: TerminalTelemetry.Event): Component = phaseText(e.state()).copy()
        .append("  ·  ").append(chaosText("eventTick",e.tick().toString()).withStyle(net.minecraft.ChatFormatting.GRAY))
        .apply { e.fault()?.let { append("  ·  ").append(net.minecraft.core.BlockPos.of(it).toShortString()) } }

    private fun facts(vararg rows: Pair<String,Component>) =
        rows.map { (key,v) -> chaosText("field",chaosText(key),v) }

    private fun details(g: GuiGraphics,r: ChaosWorkbenchReadings) {
        val d=layout.inspector ?: return
        if(d.width<70 || d.height<44) return
        val top = d.y
        val rows=when(page) {
            Page.OVERVIEW -> facts("spatial.formation" to r.flags("formed"),"workbench.permission" to r.flags("enabled"),
                "branches" to r.value("branchesProcessed"),"throughput" to r.value("throughput","sample"),
                "completed" to r.value("completed","sample"),"energy" to r.value("bufferEnergy","power")) + chaosText("sourceNote")
            Page.UNIVERSE -> {
                val u=observationView()
                val target=u?.targetInfo()
                if(target==null) listOf(chaosText(when {
                    !preview -> "previewOff"
                    !r.current || live.number("seed")==null -> "r63.viewUnavailable"
                    u==null -> "spatial.meshPending"
                    else -> "freeCamera"
                }))
                else listOf(chaosText("morph.${target.kind()}").withStyle(net.minecraft.ChatFormatting.BOLD),chaosText("r63.locked"),
                    chaosText("r6.position"),Component.literal("X ${target.x()}   Y ${target.y()}   Z ${target.z()}"),
                    chaosText("modelRadius",target.radius().toString()),chaosText("ops.visualScope"))
            }
            Page.CLUSTER,Page.ORBIT -> selected?.let { p -> listOf(chaosText("ops.layoutSource"),chaosText("group.${p.group()}"),chaosText(if (rift && p.group()=="node") "riftNodes" else "role.${p.group()}"),r.status(p))+
                facts("position" to Component.literal(origin.offset(p.offset()).toShortString()),
                    "module" to Component.literal(p.module()),"matrices" to Component.literal(p.matrices().toString())) }
                ?: listOf(chaosText("noParts"),chaosText(if(rift) "riftNodes" else "nodeLimits"))
            Page.RESOURCES -> facts((if(rift) "fieldCost" to r.value("fieldSpent","power") else "routes" to r.count("dysonAvailable")),
                "captureQueue" to r.count("captureQueuedMask"),
                "captureWork" to r.count("captureWorkingMask"),"capEnergy" to r.value("perExtractor","power"))
            Page.SCHEDULE -> facts("ops.lastPaths" to (if(r.current && (live.number("completed") ?: 0)>0)
                    r.value("lastPaths") else chaosText("workbench.unreported")),
                "ops.kernel" to (if(r.current && (live.number("completed") ?: 0)>0 && live.number("lastKernelVersion") in 1L..2L)
                    r.value("lastKernelVersion") else chaosText("workbench.unreported")),
                "ops.cursorChange" to r.window.transition("cursorBefore","cursorAfter"),
                "branchLimit" to r.value("perWorker"),"completed" to r.value("completed","sample"),
                "captureQueue" to r.count("captureQueuedMask"),"captureWork" to r.count("captureWorkingMask"))
            Page.DIAGNOSTICS -> buildList {
                add(chaosText("sourceNote"))
                addAll(facts("sequence" to Component.literal(live.sequence.toString()),
                    "sample" to (live.sampled.takeIf{it>=0}?.let{Component.literal(it.toString())} ?: chaosText("workbench.unreported")),
                    "serverTick" to (live.serverTick.takeIf{it>=0}?.let{Component.literal(it.toString())} ?: chaosText("workbench.unreported"))))
                commandReceipt?.let { add(chaosText("field",chaosText("controlReceipt"),chaosText(it))) }
                if(live.events.isNotEmpty()) {
                    add(chaosText("workbench.history").withStyle(net.minecraft.ChatFormatting.BOLD))
                    addAll(live.events.descendingIterator().asSequence().map(::event).toList())
                }
            }
            Page.ARCHIVE -> facts("host" to Component.literal(session.host().toShortString()),
                "dimension" to Component.literal(session.dimension().toString())) + chaosText("sourceNote")
        }
        if(d.bottom-top<32) return
        val chart=page==Page.OVERVIEW && live.samples.size>=2 && d.bottom-top>=108
        val needed=26+rows.sumOf { letters.wrap(font,it,d.width-19).size*13 }+if(chart)48 else 0
        val panel=WorkbenchArea(d.x,top,d.width,minOf(d.bottom-top,needed.coerceAtLeast(45)))
        panel(g,panel,.19f)
        detailsBox=panel
        val reveal = inspectorReveal.frame(page, frameTime, reduced)
        sweep(g,panel,reveal)
        val title=if(page==Page.OVERVIEW) "workbench.source" else "r6.inspector.${page.id}"
        text(g,chaosText(title),panel.x+8,top+7,panel.width-16,INK,Role.TITLE,12)
        // Only inert text glides in; scrollbar, chart hover and drawer interception keep their original coordinates.
        telemetry(g,WorkbenchArea(panel.x+8,top+22,panel.width-16,panel.height-26-(if(chart)48 else 0)),
            rows,true,((1f-reveal)*12).toInt())
        if(chart) sampleChart(g,WorkbenchArea(panel.x+10,panel.bottom-43,panel.width-20,35),r.current)
    }

    private fun sampleChart(g: GuiGraphics,a: WorkbenchArea,fresh: Boolean) {
        val first=live.samples.first.tick()
        val latest=live.samples.last.tick()
        if(latest<=first)return
        g.fill(a.x,a.y,a.x+1,a.bottom,RULE)
        g.fill(a.x,a.bottom,a.right,a.bottom+1,RULE)
        var px = a.x
        var py = 0
        var previousTick: Long? = null
        var hover: TerminalTelemetry.Sample? = null
        var nearest = Int.MAX_VALUE
        val within = a.contains(pointerX.toDouble(),pointerY.toDouble())
        for(p in live.samples) {
            val xx=a.x+((p.tick()-first).toDouble()/(latest-first)*(a.width-1)).toInt()
            val yy=a.bottom-(p.load().coerceIn(0,100)*a.height/100)
            // A missing server window is not a flat line. Slower refresh can deliberately leave gaps.
            if (previousTick != null && p.tick()-previousTick==20L) {
                g.fill(px,py,xx+1,py+1,LIGHT)
                g.fill(xx,minOf(py,yy),xx+1,maxOf(py,yy)+1,LIGHT)
            }
            g.fill(xx,yy,xx+1,yy+1,LIGHT)
            val distance=kotlin.math.abs(pointerX-xx)
            if(within && distance<nearest) { hover=p; nearest=distance }
            previousTick=p.tick()
            px = xx
            py = yy
        }
        text(g,chaosText(if(fresh)"workbench.historyReading" else "workbench.cachedReading",live.samples.size,
            live.samples.last.load()),a.x+4,a.y+4,a.width-8,if(fresh)INK else MUTED,Role.LABEL,9)
        if (within && nearest<=5) hover?.let {
            tooltip=chaosText("ops.chartPoint",it.tick().toString(),it.load(),first.toString(),latest.toString())
        }
    }

    private fun confirmation(g: GuiGraphics,a: WorkbenchArea) {
        g.fill(0,0,width,height,0x9b080a10.toInt())
        panel(g,a,.44f)
        val stopping=commands.confirmingStop()
        sweep(g,a,confirmReveal.frame(stopping, frameTime, reduced))
        text(g,chaosText(if(stopping)"control.confirmStop" else "control.confirmStart"),a.x+10,a.y+10,a.width-20,INK,Role.TITLE,15)
        letters.wrap(font,chaosText(if(stopping)"control.stopHint" else "control.startHint"),a.width-20)
            .take(3).forEachIndexed { i,v -> letters.row(g,font,v,a.x+10,a.y+33+i*11,LIGHT) }
    }

    private fun chromeAt(x: Double,y: Double) = native?.contains(x,y)==true || ledgerStrip?.contains(x,y)==true ||
        detailsBox?.contains(x,y)==true || toolsBox?.contains(x,y)==true || commandDock?.contains(x,y)==true ||
        toolDock?.contains(x,y)==true || scenePanels.any { it.contains(x,y) }

    private fun inScene(x: Double,y: Double) = viewport.contains(x,y) && !chromeAt(x,y) && confirmBox==null

    override fun mouseClicked(x: Double,y: Double,button: Int): Boolean {
        if (opening.dismiss()) return true
        if(native?.contains(x,y)==true)return true
        if(super.mouseClicked(x,y,button)) {
            if(focused != null && focused !in children()) keys[restoreId]?.takeIf { it.active }?.let(::setFocused)
            return true
        }
        if(confirmBox!=null || chromeAt(x,y) || navigationArea().contains(x,y)) return true
        if(button==GLFW_MOUSE_BUTTON_LEFT && partList.contains(x,y)) {
            partShown.getOrNull((y-partList.y).toInt()/23)?.let(::selectPart)
            return true
        }
        if(button==GLFW_MOUSE_BUTTON_LEFT && page==Page.ORBIT && map && plot.contains(x,y)) {
            visibleParts().minByOrNull { p -> val (a,b)=plotPoint(p); (a-x)*(a-x)+(b-y)*(b-y) }?.let { p ->
                val (a,b)=plotPoint(p)
                if((a-x)*(a-x)+(b-y)*(b-y)<=72)selectPart(p)
            }
            return true
        }
        if(button in GLFW_MOUSE_BUTTON_LEFT..GLFW_MOUSE_BUTTON_RIGHT && preview && inScene(x,y) &&
            (modelPage&&scene.structure?.ready()==true || observationView()!=null)) {
            dragButton=button;dragMotion=0.0;return true
        }
        return false
    }

    override fun mouseDragged(x: Double,y: Double,button: Int,dx: Double,dy: Double): Boolean {
        if(dragButton!=button)return super.mouseDragged(x,y,button,dx,dy)
        dragMotion+=kotlin.math.abs(dx)+kotlin.math.abs(dy)
        if(!inScene(x,y)) return true
        if(modelPage) scene.structure?.orbit(dx,dy)
        else observationView()?.let { if (button==GLFW_MOUSE_BUTTON_LEFT) it.orbit(dx,dy) else it.pan(dx,dy) }
        scene.invalidate()
        return true
    }

    override fun mouseReleased(x: Double,y: Double,button: Int): Boolean {
        if (dragButton!=button)return super.mouseReleased(x,y,button)
        dragButton=-1
        if(button==GLFW_MOUSE_BUTTON_LEFT && dragMotion<3.0 && inScene(x,y)) {
            val u=(x-viewport.x)/viewport.width
            val v=(y-viewport.y)/viewport.height
            if(modelPage) scene.structure?.let { structure ->
                if(structure.pick(u.toFloat(),v.toFloat(),visibleParts())) selected=parts.getOrNull(structure.selection())
            } else observationView()?.pick(u,v)
            scene.invalidate()
        }
        return true
    }

    override fun mouseScrolled(x: Double,y: Double,delta: Double): Boolean {
        if (opening.showing) return true
        val direction=if(delta>0)-1 else if(delta<0)1 else 0
        if(native?.contains(x,y)==true || confirmBox!=null || toolsBox?.contains(x,y)==true) return true
        if(navigationArea().contains(x,y)) {
            val next=(navOffset+direction).coerceIn(0,Page.entries.size-navigationRows())
            if(next!=navOffset) {
                navOffset=next
                rebuild()
            }
            return true
        }
        if(detailsBox?.contains(x,y)==true) {
            detailOffset=(detailOffset+direction).coerceIn(0,detailMax); return true
        }
        if(chromeAt(x,y))return true
        if(!inScene(x,y))return false
        if(modelPage&&preview) { scene.structure?.zoom(delta); scene.invalidate() }
        else if(page==Page.UNIVERSE) observationView()?.let { it.zoom(delta); scene.invalidate() }
        else scrolls[page.ordinal]=(scrolls[page.ordinal]+direction).coerceIn(0,scrollMax)
        return true
    }

    override fun keyPressed(key: Int, scan: Int, mods: Int): Boolean {
        if (opening.dismiss()) return true
        if(key==GLFW_KEY_ESCAPE) when {
            commands.armed() -> { cancel(); return true }
            showTools -> { showTools=false; rebuild("tools"); return true }
            full -> { toggleFull(); return true }
            details[page.ordinal] -> { details[page.ordinal]=false; detailOffset=0; rebuild("details"); return true }
        }
        if(!commands.armed() && !full && key in GLFW_KEY_1..GLFW_KEY_8) {
            select(Page.entries[key-GLFW_KEY_1]); return true
        }
        val nav=Page.entries.indexOfFirst { focused!=null && keys["page.${it.id}"]===focused }
        if(nav>=0 && !full && !commands.armed()) {
            val next=when(key) {
                GLFW_KEY_UP -> nav-1
                GLFW_KEY_DOWN -> nav+1
                GLFW_KEY_HOME -> 0
                GLFW_KEY_END -> Page.entries.lastIndex
                GLFW_KEY_TAB -> nav+(if((mods and GLFW_MOD_SHIFT)!=0) -1 else 1)
                else -> -1
            }
            if(next in Page.entries.indices &&
                (key!=GLFW_KEY_TAB || next !in navOffset until navOffset+navigationRows())) {
                showNavigation(next)
                rebuild("page.${Page.entries[next].id}")
                return true
            }
        }
        return super.keyPressed(key,scan,mods)
    }

    override fun isPauseScreen() = false
    override fun removed() {
        scene.close()
        if(client.connection!=null) request(Action.CLOSE)
        super.removed()
    }

    private fun skyBound() = skyViewer != null && client.player === skyViewer &&
        client.level?.dimension()?.location() == session.dimension()

    /** Small release-state receipt for the native smoke capture. Not a source of game telemetry. */
    fun workbenchProbe(): String {
        if(!TRACE) return ""
        val r=reading()
        val sky=live.sky(skyBound())
        val opticalTick=live.skyTick(client.level?.gameTime ?: -1L)
        val camera=if(modelPage)scene.structure?.cameraState() else if(page==Page.UNIVERSE)scene.universe?.cameraState() else null
        val w=r.window
        val proof=live.data.getCompound("researchProof")
        val sharedProof=if(proof.getInt("v")==1 && proof.getString("status")=="recording")
            listOf("first","tailWindow","wideWindow","fullWindow","mastered").joinToString(",") { k ->
                if (proof.contains(k)) proof.getBoolean(k).toString() else "unknown"
            } else "unavailable"
        return "page=${page.id} full=$full opening=${opening.showing} chapter=$chapter trialReady=${trial.canCapture(live,Util.getMillis())} " +
            "window=${w.state} windowTick=${live.data.getCompound("workWindow").getLong("tick")} sampleTick=${live.sampled} processed=${w.quantity("processedBranches")} completedNow=${w.quantity("completedSamples")} phase=${live.state()} live=${r.current} condition=${r.condition} seed=${live.number("seed")} " +
            "formed=${live.data.getBoolean("formed")} enabled=${live.data.getBoolean("enabled")} computing=${live.data.getBoolean("computing")} load=${live.number("load")} " +
            "gui=${width}x${height} scene=${viewport.x},${viewport.y},${viewport.width},${viewport.height} camera=$camera " +
            "skyStage=${sky.stage(opticalTick)} skyRoster=${sky.roster(opticalTick)} skyReady=${sky.ready()} skyLegacy=${sky.legacy()} " +
            "skyMask=${sky.fullMask(opticalTick,reduced)} skyPose=${sky.opticalSignature()} skyTick=$opticalTick " +
            "routes=${keys.keys.count{it.startsWith("page.")}} details=${detailsBox?.height ?: 0} " +
            "armed=${commands.armed()} ack=${commands.receiptKey()} focus=${keys.entries.firstOrNull { it.value===focused }?.key} " +
            "receiptView=${drawnReceipt ?: "none"} observing=${observationView()!=null} reduced=$reduced " +
            "map=$map layer=$layer group=$group isolate=$isolate selected=${selected?.id()} " +
            "optical=${!flat && !highContrast && scene.glass.sceneAvailable()} backlog=${live.number("pending")} " +
            "settlements=${live.number("completed")} cursor=${live.number("branchCursor")} lastKernel=${live.number("lastKernelVersion")} " +
            "research=${proof.getString("status").ifEmpty{"unavailable"}} proofs=$sharedProof"
    }

    companion object {
        private val TRACE=java.lang.Boolean.getBoolean("gt_shanhai.terminal.trace")
        private val INK=0xfff2f2f4.toInt()
        private val LIGHT=0xffcdd0d6.toInt()
        private val MUTED=0xffaab0bc.toInt()
        private val FOCUS=0xffe2e5ec.toInt()
        private val WARNING=0xfffec482.toInt()
        private val FAULT=0xffffa7a6.toInt()
        private val RULE=0x467c8ba1

        @JvmStatic fun receive(packet: OrbitalTerminalPacket) {
            val minecraft=Minecraft.getInstance()
            if(minecraft.player==null || minecraft.level?.dimension()?.location()!=packet.dimension())return
            if(packet.open()) {
                val fresh=ChaosWorkbenchScreen(packet)
                if(!fresh.live.accept(packet,Util.getMillis(),minecraft.level?.gameTime ?: -1L))return
                minecraft.setScreen(fresh)
            } else (minecraft.screen as? ChaosWorkbenchScreen)?.let {
                if(it.session.host()==packet.host() && it.session.dimension()==packet.dimension()
                    && it.session.session()==packet.session()) it.accepted(packet)
            }
        }
    }
}
