package com.dishanhai.gt_shanhai.client.gui.chaos

import com.dishanhai.gt_shanhai.GTDishanhaiMod
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalActionStyle
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalTypography
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalTypography.Role
import com.dishanhai.gt_shanhai.client.renderer.chaos.OrbitalCoreHologramMap
import com.dishanhai.gt_shanhai.client.renderer.chaos.OrbitalTerminalStructure
import com.dishanhai.gt_shanhai.client.renderer.chaos.OrbitalTerminalStructure.View
import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterProfile
import com.dishanhai.gt_shanhai.client.renderer.preview.StellarSceneGlass.Material
import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalComputation
import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalTerminalTopology
import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalOrientation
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
        OVERVIEW("overview","chaos_overview"), UNIVERSE("universe","chaos_universe"), CLUSTER("cluster","chaos_cluster"),
        ORBIT("orbit","chaos_orbit"), RESOURCES("resources","chaos_resources"), SCHEDULE("schedule","chaos_schedule"),
        DIAGNOSTICS("diagnostics","chaos_diagnostics"), ARCHIVE("archive","chaos_archive");
        val title get() = chaosText("page.$id")
    }

    private val client get() = Minecraft.getInstance()
    private val live = TerminalTelemetry()
    private val skyViewer = Minecraft.getInstance().player
    private val commands = TerminalControl()
    private val rift = OrbitalTerminalTopology.isRift(session.changes())
    private val sealed = OrbitalTerminalTopology.isSealed(session.changes())
    private val scene = ChaosWorkbenchScene(rift, sealed)
    private val letters = TerminalTypography()
    private val keys = linkedMapOf<String, Key>()
    private val marker = Vector4f()
    private val openedAt = Util.getMillis()
    private val orientation get() = OrbitalOrientation.read(live.data)
    private val entrance get() = chaosText("structure.eastPlan",
        chaosText("direction." + orientation.rotation().rotate(net.minecraft.core.Direction.EAST).getName()))
    private val origin get() = OrbitalTerminalTopology.origin(session.host(), live.data)
    private val scrolls = IntArray(Page.entries.size)
    private val details = BooleanArray(Page.entries.size)
    private val cameras = arrayOfNulls<View>(Page.entries.size)
    private val previewMotion = ChaosPreviewMotion()
    private data class PreviewRoute(val from: View,val target: View)
    private var previewRoute: PreviewRoute? = null
    private var previewIntroduced = false
    private var previewPrime: View? = null
    private var selectedAt = -1L
    private val archiveMotion=ChaosArchiveChoreography()
    private var archiveRaster=WorkbenchArea(0,0,0,0)
    private var archiveStage: ChaosArchiveChoreography.Frame?=null
    private val anchorMotion=ChaosArchiveChoreography.Anchor()
    private var drawerPage: Page?=null
    private var heldInspector: WorkbenchArea?=null
    private var drawerProgress=0f
    private var pinTravelVisible=false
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
    private val selections = arrayOfNulls<Part>(Page.entries.size)
    private var selected: Part?
        get() = selections[page.ordinal]
        set(part) { selections[page.ordinal] = part }
    private var returnToOverview = false
    private var copiedFault: net.minecraft.core.BlockPos? = null
    private var corePlan = false
    private var coreSpot: String? = null
    private var coreSpots = emptyMap<String, WorkbenchArea>()
    private val filters = IntArray(Page.entries.size)
    private var group: Int
        get() = filters[page.ordinal]
        set(value) { filters[page.ordinal] = value }
    private var layer = 0
    private var isolate = false
    private var map = false
    private var chapter = 0
    private val chapters = 4 + ChaosFieldManual.COUNT
    private val chapterScroll = IntArray(chapters)
    private var diagnosticReturn: String? = null
    private val trial = ChaosTrial()
    private var trialNote: Component? = null
    private var trialNoteTick = -1L
    private val opening = ChaosShiftOpening(Minecraft.getInstance().connection, session.dimension() to session.host())
    private var openingKey: Int? = null
    private var openingCueArmed=true
    private val capture = ChaosInputCapture()
    private var inputScope: List<Any>? = null
    private val heldActionKeys = mutableSetOf<Int>()
    private val alertEdge = ChaosFaultEdge()
    private fun invalidateInput() { capture.invalidate(); dragButton=-1 }
    private fun syncInputScope() {
        val scope=listOf<Any>(page,full,commands.armed(),showTools,details[page.ordinal],corePlan,map,
            chapter,width,height)
        if(scope!=inputScope) { inputScope=scope; invalidateInput() }
    }

    private fun openChapter(index: Int) {
        chapterScroll[chapter]=scrolls[Page.ARCHIVE.ordinal]
        chapter = Math.floorMod(index, chapters)
        trialNote = null
        scrolls[Page.ARCHIVE.ordinal] = chapterScroll[chapter]
        detailOffset = 0
        showTools = false
        if (page != Page.ARCHIVE) navigate(Page.ARCHIVE) else rebuild("chapter")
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
    private var overflowActions = emptyList<Item>()
    private enum class Menu { TOOLS, CHAPTERS, FILTERS }
    private var menu = Menu.TOOLS
    private var toolOffset = 0
    private var toolPageRows = 0
    private var toolCount = 0
    private var toolHeaders = emptyList<Pair<String,WorkbenchArea>>()
    private var toolScroll: WorkbenchArea? = null

    private val scenePanels = ArrayList<WorkbenchArea>(3)
    private var navOffset = 0
    private var navigation = emptyList<NavSection>()
    private val hoverMotion = mutableMapOf<String, ChaosInteractionMotion.Hover>()
    private var pressedKey: String? = null
    private var pressAt = -1L
    private val transition = ChaosTransitionCoordinator()
    private var routeInk = 1f
    private var fullscreenTransition = false
    private var frameTime = 0L
    private var detailsBox: WorkbenchArea? = null
    private var exitingInspectorClip: WorkbenchArea? = null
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
    private val modelPage get() = page == Page.OVERVIEW || page == Page.ORBIT && !map && !corePlan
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

    private fun shape(inspecting: Boolean=details[page.ordinal]): StellarWorkbenchLayout {
        val navWidth = if (width >= 560)
            Page.entries.maxOf { letters.width(font,it.title,10,Role.BODY) } + 32 else 104
        val geometry = ChaosShellLayout.solve(width,height,inspecting,full,navWidth)
        val pane=geometry.inspector ?: return geometry
        val whole=geometry.navigation.let { n -> WorkbenchArea(geometry.workspace.x,n.y,
            geometry.dock.right-geometry.workspace.x,n.height) }
        val protected=if(page==Page.UNIVERSE || modelPage) protectedProjection() else null
        val chosen=if(protected!=null && pane.overlaps(protected)) {
            val left=pane.copy(x=whole.x)
            if(!left.overlaps(protected) && !geometry.inspectorDrawer) left else whole
        } else pane
        val safe=ChaosShellLayout.avoid(chosen,native)
        return geometry.copy(inspector=safe,inspectorDrawer=geometry.inspectorDrawer || chosen!=pane)
    }

    private fun ledgerHeight(normal: Boolean) = if (normal) 55 else 36

    private data class NavSection(val label: String, val first: Int, val count: Int, val box: WorkbenchArea)
    private val navigationRanges = listOf(0..1, 2..5, 6..7)
    private val navigationLabels = listOf("operation", "engineering", "service")
    private val navStep get() = if (layout.labels) 24 else 21
    private val navHeading get() = if (layout.labels) 14 else 10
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

    private data class Route(val page: Page, val fullscreen: Boolean)
    private fun navigate(target: Page, fullscreen: Boolean = false, focus: String? = null, before: () -> Unit = {}) {
        val now=Util.getMillis()
        val targetRoute=Route(target,fullscreen)
        if(targetRoute!=(transition.destination ?: Route(page,full))) invalidateInput()
        fullscreenTransition=fullscreen!=full || fullscreenTransition && !transition.settled(now)
        val incoming=if(!fullscreenTransition) 200L else if(fullscreen) 300L else 240L
        transition.request(Route(target,fullscreen),Route(page,full),now,
            opening.showing || !scene.glass.sceneAvailable(),reduced,incoming) {
            before()
            if (page != target) select(target,focus)
            if (full != fullscreen) changeFull(fullscreen)
        }
    }
    private fun select(newPage: Page, focus: String? = null) {
        if (page == newPage && !full) return
        val from=(previewPrime ?: scene.structure?.view())?.takeIf { modelPage && preview }
        if(from!=null) cameras[page.ordinal]=from
        previewPrime=null
        previewRoute=null
        previewMotion.stop()
        selectedAt=-1L
        anchorMotion.hide()
        if (page != newPage) scene.hideObservation()
        page = newPage
        full = false
        showNavigation(page.ordinal)
        showTools = false
        detailOffset = 0
        dragButton = -1
        commands.disarm()
        if (modelPage && preview) {
            val structure = scene.structureView()
            structure.view(cameras[page.ordinal])
            selected?.let { structure.select(parts.indexOf(it), false) } ?: structure.clearSelection()
            if(from!=null && !reduced) previewRoute=PreviewRoute(from,structure.view())
        }
        StarLifterTerminalSounds.NAVIGATE.play()
        rebuild(focus ?: "page.${page.id}")
    }

    private fun enterStructure() = navigate(Page.ORBIT,focus="overviewBack") {
        cameras[Page.ORBIT.ordinal] = previewPrime ?: scene.structure?.view()
        selections[Page.ORBIT.ordinal] = selected
        returnToOverview = true
        map = false
        corePlan = false
        layer = 0
        isolate = false
        filters[Page.ORBIT.ordinal] = 0
    }

    private fun leaveStructure() = navigate(Page.OVERVIEW,focus="structure") {
        returnToOverview = false
    }

    private fun resetStructure() {
        selected=null
        selectedAt=-1L
        scene.structure?.let { structure ->
            animateCamera(structure,ChaosPreviewMotion.Kind.RESET) { structure.reset() }
        }
        detailOffset=0
        scene.invalidate()
        rebuild("tools")
    }

    private inline fun animateCamera(structure: OrbitalTerminalStructure,
                                     kind: ChaosPreviewMotion.Kind, target: () -> Unit) {
        previewRoute=null
        previewPrime=null
        previewIntroduced=true
        val from=structure.view()
        target()
        structure.view(previewMotion.begin(from,structure.view(),kind,Util.getMillis(),reduced))
        scene.invalidate()
    }

    private fun previewFrame(now: Long, canDraw: Boolean, ceremonialWait: Boolean) {
        if(!modelPage || !preview || !canDraw) return
        val structure=scene.structure ?: return
        if(!structure.ready()) {
            // Seed the starting pose before the renderer uploads its first drawable mesh.
            if (!previewIntroduced && previewRoute==null && previewPrime==null && !reduced) {
                val target=structure.view()
                previewPrime=target
                structure.view(ChaosPreviewMotion.intro(target))
                scene.invalidate()
            }
            return
        }
        if(ceremonialWait && !previewIntroduced && previewRoute==null) return
        val route=previewRoute
        if(!previewIntroduced || route!=null) {
            previewIntroduced=true
            previewRoute=null
            val target=route?.target ?: previewPrime ?: structure.view()
            previewPrime=null
            val from=route?.from ?: ChaosPreviewMotion.intro(target)
            val kind=if(route!=null) ChaosPreviewMotion.Kind.ROUTE else ChaosPreviewMotion.Kind.INTRO
            structure.view(previewMotion.begin(from,target,kind,now,reduced))
            scene.invalidate()
        }
        previewMotion.sample(now,reduced)?.let {
            structure.view(it)
            scene.invalidate()
        }
    }

    /** User input takes ownership at the last shown pose, not an unfinished goal. */
    private fun takePreviewCamera() {
        previewRoute=null
        previewPrime=null
        previewMotion.stop()
        previewIntroduced=true
    }

    private var requestedFull: Boolean? = null
    private fun toggleFull() {
        val target=!(requestedFull ?: full)
        requestedFull=target
        navigate(page,target) { requestedFull=null }
        if(target==full) requestedFull=null
    }

    private fun changeFull(value: Boolean) {
        full = value; showTools = false; dragButton = -1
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
        // Alert only on confirmed entry to a real fault. A stale or disconnected sample cannot re-arm it.
        if(alertEdge.observe(live.operatorEvidence(now),live.valid(now))) StarLifterTerminalSounds.REJECT.play()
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
        return "$canPin/${r.canInspect}/${r.fault}/$copiedFault/${allowed(now)}/${live.data.getBoolean("enabled")}/${commands.armed()}/${commands.receiptKey()}/$preview/${observationView(now) != null}"
    }

    private fun accepted(p: OrbitalTerminalPacket) {
        val now = Util.getMillis()
        // receive() already validated dimension, host and session. A delta gap must not erase
        // an independently correlated receipt or allow its stale telemetry to overwrite the machine.
        val currentTelemetry=live.accept(p, now, client.level?.gameTime ?: -1L)
        val receipt=commands.receipt(p.replyTo(),p.result(),now)
        if (receipt!=null && receipt.id()==commands.sequence()) {
            (if(receipt.state()=="applied") StarLifterTerminalSounds.ADJUST else StarLifterTerminalSounds.REJECT).play()
        }
        if (receipt!=null && TRACE) GTDishanhaiMod.LOGGER.info(
            "[CHAOS-WORKBENCH-CONTROL] client session={} request={} result={}", p.session(), p.replyTo(), p.result())
        if(!currentTelemetry && receipt==null && !live.gap) return
        updateCommand(now)
        if (buttonsState(now) != commandState) rebuild()
    }

    private var restoreId: String? = null
    private inner class Key(val id: String, val box: WorkbenchArea, label: Component, val glyph: String, val primary: Boolean,
                            val selected: Boolean, val captions: Boolean, val shortLabel: Component?,
                            private val invoke: () -> Unit) :
        AbstractButton(box.x, box.y, box.width, box.height, label) {
        // Native menu clicks on pointer-down are not safe for a confirmation that may replace the widget.
        // Mouse activation is bound to down + up below. Key activation uses the same single feedback event.
        override fun playDownSound(manager: net.minecraft.client.sounds.SoundManager) {}
        override fun onPress() {
            if (!id.startsWith("page.") && glyph!="fullscreen" && !transition.settled(Util.getMillis()) && confirmBox == null) return
            if (!reduced) {
                pressedKey = id
                pressAt = Util.getMillis()
            }
            if (id!="submit" && !id.startsWith("page.")) {
                val cue=when(id) {
                    "machine" -> StarLifterTerminalSounds.OPEN
                    "cancel" -> StarLifterTerminalSounds.CLOSE
                    "details","tools","full" -> if(reduced) null else StarLifterTerminalSounds.ADJUST
                    else -> StarLifterTerminalSounds.FOCUS
                }
                cue?.play()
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
                val alpha = (if (selected) 41 else if (focused) 24 else 0) + (hover*30f).toInt()
                com.dishanhai.sh_better_ui.client.gui.scaled.RoundedCorners.draw(g,
                    box.x.toFloat(), box.y.toFloat(), box.width.toFloat(), box.height.toFloat(), 4f, 0f, 0,
                    (alpha shl 24) or 0xcdd6e5)
                if (selected) {
                    val track = box.height-6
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
            if(showText) {
                val label=shortLabel ?: message
                val left=box.x+icon+9
                val wrap=if(primary && box.height>=24 && letters.width(font,label,10,Role.ACTION)>labelWidth)
                    letters.wrap(font,label,labelWidth) else emptyList()
                if(wrap.size==2) wrap.forEachIndexed { i,row ->
                    letters.row(g,font,row,left,box.y+(box.height-22)/2+i*11,ink)
                } else text(g,label,left,box.y+(box.height-10)/2,labelWidth,ink,
                    if(primary) Role.ACTION else Role.BODY,10)
            }
            if (focused) TerminalActionStyle.focus(g, box.x, box.y, box.width, box.height, 4f)
        }
    }

    private fun key(id: String, box: WorkbenchArea, label: Component, icon: String, primary: Boolean = false,
                    selected: Boolean = false, captions: Boolean = true, active: Boolean = true,
                    shortLabel: Component? = null, run: () -> Unit) {
        if (box.width < 16 || box.height < 13) return
        val widget = Key(id, box, label, icon, primary, selected, captions, shortLabel, run)
        widget.active = active
        val hint=when {
            id.startsWith("page.") -> Component.empty().append(label).append("  [${Page.entries.indexOfFirst { "page.${it.id}"==id }+1}]")
            !active && id=="machine" -> chaosText(if(commands.pending()) "control.waiting" else "spatial.conditionsAction")
            else -> label
        }
        widget.setTooltip(Tooltip.create(hint))
        keys[id] = addRenderableWidget(widget)
    }

    private fun rebuild(wanted: String? = null, measured: StellarWorkbenchLayout? = null) {
        syncInputScope()
        restoreId = wanted ?: keys.entries.firstOrNull { it.value === focused }?.key
        clearWidgets()
        keys.clear()
        val previous = layout
        if (measured == null) native = StellarWorkbenchFoundation.notice(width, client)
        layout = measured ?: shape()
        archiveRaster=if(layout.inspector==null) layout.workspace else shape(false).workspace
        // A Toast or an inspector may change independent UI bounds while the same optical scene survives.
        if (layout.workspace != previous.workspace && !modelPage && page!=Page.UNIVERSE) scene.hideObservation()
        if (layout.navigation != previous.navigation) showNavigation(page.ordinal)
        navigation = emptyList()
        commandState = buttonsState(Util.getMillis())
        confirmBox = null
        toolsBox = null
        commandDock = null
        toolDock = null
        toolHeaders=emptyList(); toolScroll=null; overflowActions=emptyList()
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
            toolbar() // Primary precedes page controls in the accessible registration order.
            val count = navigationRows()
            navOffset = navOffset.coerceIn(0, Page.entries.size-count)
            navigation = sections(count)
            for (section in navigation) {
                val area = section.box
                repeat(section.count) { i ->
                    val target = Page.entries[section.first+i]
                    val tab = WorkbenchArea(area.x+2, area.y+navHeading+i*navStep, area.width-4, navStep-1)
                    key("page.${target.id}", tab, target.title, target.glyph,
                        selected = page == target, captions = layout.labels) { navigate(target) }
                }
            }
            if(page==Page.ARCHIVE && !showTools && !layout.inspectorDrawer) archiveKeys()
            if (showTools) toolRows()
        }
        restoreFocus()
    }

    private fun restoreFocus() {
        val target = keys[restoreId]?.takeIf { it.active }
            ?: keys[if (commands.armed()) "cancel" else "page.${page.id}"]?.takeIf { it.active }
            ?: keys.values.firstOrNull { it.active }
        target?.let(::setFocused)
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
        val diagnostics = item("conditions", "spatial.conditionsAction", "diagnostic") { navigate(Page.DIAGNOSTICS) }
        val observe = item("observe", "workbench.observe", "star") { navigate(Page.UNIVERSE) }
        val locate = if(page==Page.DIAGNOSTICS) faultPart(reading)?.let { p ->
            item("locate","r7.locate","locate") { focusFault(p) }
        } else null
        val main = when (page) {
            Page.OVERVIEW -> if (reading.canInspect) diagnostics else machine
            Page.UNIVERSE -> item("full", if (full) "restore" else "fullscreen",
                if (full) "close" else "fullscreen", full || observing, ::toggleFull)
            Page.ORBIT -> when {
                diagnosticReturn!=null -> item("diagnosticBack","shell.backDiagnostic","diagnostic") {
                    val focus=diagnosticReturn;diagnosticReturn=null;navigate(Page.DIAGNOSTICS,focus=focus)
                }
                returnToOverview -> item("overviewBack", "structure.back", "overview", run=::leaveStructure)
                corePlan -> item("closeCorePlan", "structure.closePlan", "close", run=::closeCorePlan)
                else -> filterItem()
            }
            Page.CLUSTER -> filterItem()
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
            Page.OVERVIEW -> listOf(item("structure", "structure.open", "ring", run=::enterStructure)) +
                if (reading.canInspect) listOf(machine, observe) else listOf(observe, diagnostics)
            Page.UNIVERSE -> listOf(item("lock","lockCore","locked",observing) {
                observationView()?.let { it.lock(-1); scene.invalidate() }
            })
            Page.CLUSTER -> listOf(item("next","nextPart","ring") { nextPart() })
            Page.ORBIT -> when {
                corePlan && returnToOverview -> listOf(item("closeCorePlan","structure.closePlan","close",run=::closeCorePlan))
                corePlan -> emptyList()
                returnToOverview -> listOf(filterItem(), item("next","nextPart","ring") { nextPart() })
                else -> listOf(item("next","nextPart","ring") { nextPart() })
            }
            Page.ARCHIVE -> if (archiveIndexArea()==null) listOf(item("chapterIndex","shell.chapterIndex","archive") {
                menu=Menu.CHAPTERS;showTools=true;toolOffset=0;rebuild("tools")
            }) else if (chapter == chapters-1) listOf(item("chapter","workbench.next","archive") { openChapter(0) })
                else listOf(item("manual","ops.handbook","archive") { openChapter(4) })
            Page.SCHEDULE -> listOf(item("trialPage","ops.compare","archive") { openChapter(chapters-1) },
                item("certification","manual.research.title","diagnostic") { openChapter(4+ChaosFieldManual.RESEARCH) })
            Page.DIAGNOSTICS -> buildList {
                reading.fault?.let { pos ->
                    add(item("copyFault", if (copiedFault==pos) "structure.copied" else "structure.copyFault", "archive") {
                        client.keyboardHandler.setClipboard(pos.toShortString())
                        copiedFault=pos
                        rebuild("copyFault")
                    })
                }
                if(locate!=null && live.connected && !live.gap)
                    add(item("refresh","refresh","reset") { request(Action.REFRESH) })
            }
            else -> emptyList()
        }
        val detail=item("details", if (details[page.ordinal]) "workbench.hideDetails" else "workbench.details", "workbench_panels") {
            details[page.ordinal] = !details[page.ordinal]; detailOffset = 0; showTools=false; rebuild("details")
        }.takeUnless { full }
        val secondary=(extras + listOfNotNull(detail)).distinctBy { it.id }
        val currentTools=tools()
        val count=ChaosShellLayout.visibleSecondary(layout.dock,layout.labels)
        val needMore=secondary.size>count || currentTools.isNotEmpty()
        val slots=(count-if(needMore)1 else 0).coerceAtLeast(0)
        val visible=if(secondary.size<=slots) secondary else buildList {
            // Keep a direct way back from an open inspector. Overflow tools retain their original action IDs.
            if (detail!=null && slots>0) addAll(extras.take(slots-1)) else addAll(extras.take(slots))
            if (detail!=null && slots>0) add(detail)
        }
        overflowActions=secondary.filterNot { it in visible }
        val more=item("tools",if(showTools) "r6.closeTools" else "r6.tools","render") {
            showTools=!showTools || menu!=Menu.TOOLS; menu=Menu.TOOLS; toolOffset=0; rebuild("tools")
        }
        panelDock(listOf(main) + visible + listOfNotNull(more.takeIf { needMore && count>0 }),layout.dock)
    }

    private fun filterItem() = item("filter", "filter", "distinct_io") {
        showTools=!showTools || menu!=Menu.FILTERS; menu=Menu.FILTERS; toolOffset=0; rebuild("filter")
    }
        .copy(label=chaosText("filter",chaosText("group.${groups[group]}")))

    private fun panelDock(items: List<Item>, d: WorkbenchArea) {
        if(d.width<24 || d.height<16) return
        val primary=items.first()
        val lead=d.copy(width=ChaosShellLayout.leadWidth(d,layout.labels).coerceAtLeast(24).coerceAtMost(d.width))
        commandDock=lead
        key(primary.id,lead,primary.label,primary.glyph,primary=true,active=primary.active,run=primary.run)
        val secondary=items.drop(1)
        if(secondary.isEmpty()) return
        val remaining=(d.right-lead.right-8).coerceAtLeast(0)
        val needed=secondary.map { (letters.width(font,it.label,10,Role.BODY)+26).coerceAtLeast(36) }
        val widths=if(needed.sum()+4<=remaining) needed else List(secondary.size){24}
        val bar=WorkbenchArea(d.right-widths.sum(),d.y,widths.sum(),d.height)
        toolDock=bar
        var x=bar.x
        secondary.forEachIndexed { i,a ->
            key(a.id,WorkbenchArea(x,bar.y,widths[i],bar.height),a.label,a.glyph,
                captions=widths[i]>24,selected=(a.id=="tools" && showTools || a.id=="details" && details[page.ordinal]),
                active=a.active,run=a.run)
            x+=widths[i]
        }
    }

    private fun tools(): List<Item> = when (page) {
        Page.OVERVIEW -> listOf(
            item("overviewFull","fullscreen","fullscreen",preview && live.valid(Util.getMillis()) && live.number("seed") != null) { navigate(Page.UNIVERSE,true) },
            item("fit","spatial.fit","fit",preview,::resetStructure),
            item("part","nextPart","distinct_io") { nextPart() })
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
        Page.ORBIT -> if (corePlan) emptyList() else buildList {
            if (sealed) add(item("corePlan","structure.corePlan","orthographic",run=::openCorePlan))
            add(item("focusPart","structure.focus","locate",preview&&!map&&selected!=null) {
                selected?.let { selectPart(it, true) }
            })
            add(item("projection",if(map) "spatial.volume" else "spatial.map","orthographic") {
                takePreviewCamera()
                map=!map
                if (!map && preview) selected?.let { scene.structureView().select(parts.indexOf(it), false) }
                rebuild("tools")
            })
            add(item("section","slice.$layer","ring") {
                layer=if(map) (if(layer==2) 0 else 2) else (layer+1)%3
                if(!map) scene.structure?.let { structure ->
                    animateCamera(structure,ChaosPreviewMotion.Kind.FOCUS) { structure.sectionView(layer) }
                }
                scene.invalidate(); rebuild("tools")
            })
            add(item("isolate",if(isolate) "spatial.allParts" else "spatial.isolate","distinct_io",preview&&!map&&selected!=null) {
                isolate=!isolate; scene.invalidate(); rebuild("tools")
            })
            add(item("fit","spatial.fit","fit",preview&&!map,::resetStructure))
        }
        Page.ARCHIVE -> listOf(
            item("chapterIndex","shell.chapterIndex","archive") {
                menu=Menu.CHAPTERS;showTools=true;toolOffset=0;rebuild("tools")
            },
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

    /** Presentation-only menu. Reuse the actual action closure, not a second controller. */
    private fun toolGroup(id: String) = when(id) {
        "fit","nextTarget","quality","overviewFull","observe","full","lock" -> "observation"
        "part","structure","next","focusPart","corePlan","projection","section","isolate" -> "engineering"
        "refresh","cadence","conditions" -> "telemetry"
        "prev","chapter","manual","trial","trialPage","certification" -> "archive"
        else -> "terminal"
    }

    private fun protectedProjection(): WorkbenchArea? {
        val u=if(page==Page.UNIVERSE) observationView() else null
        val radius=if(u!=null && u.focusPoint(marker))u.markerRadius(viewport.height) else -1
        if(radius>=0) {
            val x=viewport.x+(marker.x*viewport.width).toInt()
            val y=viewport.y+(marker.y*viewport.height).toInt()
            val r=radius.coerceIn(8,maxOf(width,height,8))+4
            return WorkbenchArea(x-r,y-r,2*r,2*r)
        }
        val frame=archiveStage ?: return null
        val st=scene.structure ?: return null
        val projected=selected?.let { st.project(it.offset(),marker) } ?: st.projectCore(marker)
        if(!projected) return null
        return WorkbenchArea(frame.screenX(marker.x).toInt()-16,frame.screenY(marker.y).toInt()-16,32,32)
    }

    private fun toolRows() {
        val actions=when(menu) {
            Menu.FILTERS -> groups.mapIndexed { i,g -> item("filter.$g","group.$g","distinct_io") { applyFilterIndex(i) } }
            Menu.CHAPTERS -> (0 until chapters).map { i -> Item("index.$i",chapterTitle(i),"archive",true) { openChapter(i) } }
            Menu.TOOLS -> (overflowActions+tools()).distinctBy { it.id }
        }
        val work=if(full) layout.workspace.copy(height=(layout.dock.y-4).coerceAtLeast(0)) else layout.workspace
        if(actions.isEmpty() || work.width<40 || work.height<32) return
        val byGroup=actions.groupBy { if(menu==Menu.FILTERS) "filters" else if(menu==Menu.CHAPTERS) "archive" else toolGroup(it.id) }
        val rows=byGroup.flatMap { (k,vs) -> listOf(k to null) + vs.map { k to it } }
        val w=minOf(work.width,174)
        val wantedH=minOf(work.height,rows.size*22+8)
        val target=protectedProjection()
        val candidates=listOf(work.right-w,work.x).map { x ->
            ChaosShellLayout.avoid(WorkbenchArea(x,work.bottom-wantedH,w,wantedH),native)
        }
        // If neither side is safe, explicitly replace the reading surface; never move/zoom the scene.
        val box=candidates.firstOrNull { it.height>=60 && (target==null || !it.overlaps(target)) }
            ?: ChaosShellLayout.avoid(work,native)
        if(box.height<32)return
        toolsBox=box
        val overflow=rows.size*22+8>box.height
        toolPageRows=((box.height-8-(if(overflow)24 else 0))/22).coerceAtLeast(1)
        toolCount=rows.size
        toolOffset=toolOffset.coerceIn(0,(rows.size-toolPageRows).coerceAtLeast(0))
        val headers=mutableListOf<Pair<String,WorkbenchArea>>()
        rows.drop(toolOffset).take(toolPageRows).forEachIndexed { i,(group,a) ->
            val b=WorkbenchArea(box.x+4,box.y+4+i*22,box.width-8,20)
            if(a==null) headers+=group to b else key("tool.${a.id}",b,a.label,a.glyph,active=a.active,
                selected=(a.id=="index.$chapter" || a.id=="filter.${groups[this.group]}")) {
                showTools=false; a.run()
                if(!showTools && keys.containsKey("tool.${a.id}")) rebuild("tools")
            }
        }
        toolHeaders=headers
        if(overflow) {
            val y=box.bottom-24
            val cell=(box.width-12)/2
            key("tool.prev",WorkbenchArea(box.x+4,y,cell,20),chaosText("workbench.previous"),"archive",active=toolOffset>0) { scrollTools(-toolPageRows) }
            key("tool.next",WorkbenchArea(box.right-cell-4,y,cell,20),chaosText("workbench.next"),"archive",
                active=toolOffset+toolPageRows<rows.size) { scrollTools(toolPageRows) }
            toolScroll=box
        }
    }

    private fun chapterTitle(i: Int): Component = when {
        i<4 -> chaosText("spatial.book.$i")
        i==4+ChaosFieldManual.RESEARCH -> chaosText("manual.research.title")
        else -> chaosText("manual.chapter.${if(i==chapters-1) 4 else i-4}")
    }

    private fun applyFilterIndex(i: Int) {
        if(group!=i) {
            group=i; selected=null; scene.structure?.clearSelection(); isolate=false
            scrolls[page.ordinal]=0; detailOffset=0; scene.invalidate()
        }
        rebuild("filter")
    }

    private fun scrollTools(delta:Int) {
        val next=(toolOffset+delta).coerceIn(0,(toolCount-toolPageRows).coerceAtLeast(0))
        if(next!=toolOffset){ toolOffset=next; rebuild("tools") }
    }

    private val parts by lazy { OrbitalTerminalTopology.parts(rift) }
    private val partGroups by lazy { parts.groupBy { it.group() } }
    private fun visibleParts(): List<Part> = partGroups[groups[group]] ?: parts.takeIf { group==0 } ?: emptyList()
    private fun nextGroup() {
        group=(group+1)%groups.size; selected=null; isolate=false; detailOffset=0; scrolls[page.ordinal]=0
        if(modelPage) {
            takePreviewCamera()
            scene.structure?.clearSelection()
        }
        rebuild("filter")
    }
    private fun selectPart(part: Part, focus: Boolean = false) {
        if(part!=selected || focus) selectedAt=Util.getMillis()
        selected=part
        detailOffset=0
        if(modelPage && preview) {
            val structure=scene.structureView()
            val index=parts.indexOf(part)
            if(focus) animateCamera(structure,ChaosPreviewMotion.Kind.FOCUS) {
                structure.select(index,true)
                val v=structure.view()
                structure.view(View(v.yaw(),v.pitch(),maxOf(v.zoom(),1.19f),v.selected(),
                    v.cx(),v.cy(),v.cz(),v.gx(),v.gy(),v.gz()))
            } else {
                takePreviewCamera()
                structure.select(index,false)
            }
        }
        scene.invalidate()
    }
    private fun nextPart() {
        val available=visibleParts()
        if(available.isNotEmpty()) selectPart(available[((selected?.let(available::indexOf) ?: -1)+1)%available.size])
    }
    private fun faultPart(r: ChaosWorkbenchReadings): Part? =
        ChaosStructureEvidence.anchorAt(parts,origin,r.fault,orientation)
    private fun focusFault(part: Part) {
        filters[Page.ORBIT.ordinal]=0; layer=0; map=false; corePlan=false; isolate=false; returnToOverview=false
        val index=parts.indexOf(part)
        scrolls[Page.ORBIT.ordinal]=index.coerceAtLeast(0)
        diagnosticReturn="locate"
        selections[Page.ORBIT.ordinal]=part
        navigate(Page.ORBIT,focus="diagnosticBack")
    }

    override fun render(g: GuiGraphics, mouseX: Int, mouseY: Int, dt: Float) {
        // Size, route, focus and drawer changes rebuild through their input handlers.
        // Only vanilla toasts can change the layout independently between frames.
        val notice = StellarWorkbenchFoundation.notice(width, client)
        if (notice != native) {
            native = notice
            val measured = shape()
            if (measured != layout || showTools) rebuild(measured = measured)
        }
        pointerX=mouseX; pointerY=mouseY; tooltip=null; scrollMax=0
        partList=WorkbenchArea(0,0,0,0)
        coreSpots=emptyMap()
        detailsBox=null
        exitingInspectorClip=null
        drawnReceipt=null
        pinTravelVisible=false
        val now=Util.getMillis()
        frameTime = now
        routeInk=transition.frame(now)
        if(transition.settled(now)) fullscreenTransition=false
        if (reduced) pressedKey = null
        val r=ChaosWorkbenchReadings(live,now)
        scenePanels.clear()
        // A panel is not a camera operation. Keep the physical projection and the raster unchanged.
        viewport = if (!full && layout.inspector!=null && (modelPage || page==Page.UNIVERSE))
            archiveRaster else layout.workspace
        ledgerStrip = null
        val observation = page == Page.UNIVERSE
        if (observation) viewport=transition.observation.frame(viewport,now,
            if(reduced) 0L else if(full) 300L else 240L)
        else transition.observation.reset()
        if (page == Page.OVERVIEW && viewport.height >= 91) {
            val h = ledgerHeight(layout.labels)
            ledgerStrip = WorkbenchArea(viewport.x, viewport.bottom-h, viewport.width, h)
            viewport = viewport.copy(height = viewport.height-h-5)
        }
        if (modelPage && preview) scene.structureView().isolate(if (page==Page.ORBIT && isolate) selected?.module() else null,
            if(page==Page.ORBIT) layer else 0)
        else scene.structure?.isolate(null,0)
        val previousArchive=archiveStage
        archiveStage=if(modelPage && preview) archiveMotion.present(archiveRaster,viewport,now,reduced,if(routeInk<1f) 208L else 365L) else {
            archiveMotion.hide()
            anchorMotion.hide()
            null
        }
        if(previousArchive!=archiveStage) scene.recompose()
        val openingTime = opening.elapsed(now,reduced)
        val openingTail=if(openingTime==null) opening.tail(now) else null
        if(openingTime!=null && openingCueArmed){
            if(opening.ceremonial && !reduced)StarLifterTerminalSounds.BOOT.play()
            openingCueArmed=false
        } else if(openingTime==null)openingCueArmed=true
        previewFrame(now,true,opening.ceremonial && openingTime!=null && openingTime<4800L)
        StarLifterProfile.begin("Chaos.Workbench",true).use {
            TerminalHudState().use {
                val clientTick = client.level?.gameTime ?: -1L
                scene.draw(g,width,height,viewport,modelPage,observation,live,now,now-openedAt,
                    ((client.level?.gameTime ?: 0L)%240_000L+dt)/20f,clientTick,skyBound(),low,reduced,highContrast,mouseX,mouseY,
                    archiveStage=archiveStage)
                if (openingTime == null && openingTail==null) drawWorkbenchChrome(g, mouseX, mouseY, dt, now, r, true)
                else {
                    val sample=openingTime ?: openingTail!!.sample
                    val ceremonial=openingTail?.full ?: opening.ceremonial
                    val handoff=openingTail?.progress ?: 0f
                    val layers=opening.layers(sample,ceremonial,handoff)
                    if (layers.identity>0f && (scene.glass.sceneAvailable() || !ceremonial)) {
                        drawWorkbenchChrome(g,-1000,-1000,dt,now,r,!ceremonial)
                        val work=layout.workspace
                        val bottom=ledgerStrip?.y ?: layout.dock.y
                        val top=layout.header.bottom+2
                        val railRight=navigationArea().right
                        cover(g,WorkbenchArea(0,0,minOf(width,layout.header.right+1),top),layers.identity)
                        cover(g,WorkbenchArea(layout.header.right+1,0,(width-layout.header.right-1).coerceAtLeast(0),top),layers.navigation)
                        cover(g,WorkbenchArea(0,top,railRight,(height-top).coerceAtLeast(0)),layers.navigation)
                        cover(g,WorkbenchArea(railRight,top,width-railRight,(bottom-top).coerceAtLeast(0)),layers.content)
                        cover(g,WorkbenchArea(railRight,bottom,width-railRight,(height-bottom).coerceAtLeast(0)),layers.commands)
                    }
                    if (ceremonial && opening.docked(sample)) headerIdentity(g,subtitle=false)
                    else if(ceremonial)opening.draw(g,font,letters,width,height,layout.header,sample,r,linkLabel(now),handoff)
                }
                g.flush()
            }
        }
    }

    private fun drawWorkbenchChrome(g: GuiGraphics, mouseX: Int, mouseY: Int, dt: Float, now: Long,
                                    r: ChaosWorkbenchReadings, drawIdentity: Boolean) {
        if(!full) {
            header(g, now, drawIdentity)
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
        details(g,r)
        commandDock?.let { panel(g, it, .04f) }
        toolDock?.let { panel(g, it, .12f) }
        toolsBox?.let { panel(g,it,.23f) }
        toolHeaders.forEach { (group,b) -> text(g,chaosText("shell.group.$group"),b.x+5,b.y+4,b.width-10,LIGHT,Role.LABEL,9) }
        confirmBox?.let { confirmation(g,it) }
        super.render(g,mouseX,mouseY,dt)
        if (routeInk < 1f && confirmBox == null) {
            val workspace=layout.workspace
            val left=minOf(workspace.x,layout.inspector?.x ?: workspace.x)
            val right=maxOf(workspace.right,layout.inspector?.right ?: workspace.right,layout.dock.right)
            cover(g,WorkbenchArea(left,workspace.y,right-left,(layout.dock.bottom-workspace.y).coerceAtLeast(0)),routeInk)
            if(fullscreenTransition && !full) cover(g,layout.navigation,routeInk)
        }
        if(!opening.showing && !commands.armed() && native?.contains(mouseX.toDouble(),mouseY.toDouble())!=true)
            tooltip?.let { g.renderTooltip(font,it,mouseX,mouseY) }
    }

    private fun panel(g: GuiGraphics, area: WorkbenchArea, strength: Float = .08f) {
        if(area.width<=0 || area.height<=0) return
        val overlay=strength>=.19f
        if(flat || low || !scene.glass.sceneAvailable()) {
            val alpha=when { highContrast -> 246; overlay -> 224; else -> 198 }
            com.dishanhai.sh_better_ui.client.gui.scaled.RoundedCorners.draw(g,
                area.x.toFloat(),area.y.toFloat(),area.width.toFloat(),area.height.toFloat(),4f,1f,
                0xff647383.toInt(),(alpha shl 24) or 0x151921)
        } else scene.glass.panel(g,area.x,area.y,area.width,area.height,
            if(highContrast || overlay) Material.CHAOS_OVERLAY else Material.WORKBENCH_OPTICAL,strength)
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
    private fun cover(g: GuiGraphics, area: WorkbenchArea, ink: Float) {
        if (ink < 1f && scene.glass.sceneAvailable()) clip(g,area) {
            scene.glass.coverChrome(g,width,height,1f-ink)
        }
    }

    private fun glyph(g: GuiGraphics, icon: String, x: Int, y: Int, size: Int, ink: Int = LIGHT) {
        if(size<=0)return
        val group=if(icon.startsWith("chaos_")) "chaos_terminal" else "star_lifter"
        StarLifterTerminalGlyphs.drawResource(g,"/assets/gt_shanhai/textures/gui/$group/$icon.svg",x,y,size,size,ink,0f)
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

    private fun linkLabel(now: Long): Component =
        chaosText("r6.link.${live.link(now).name.lowercase(java.util.Locale.ROOT)}")

    private fun header(g: GuiGraphics, now: Long, drawIdentity: Boolean) {
        val h = layout.header
        if (h.width <= 35 || h.height <= 21) return
        panel(g, h, .10f)
        g.fill(h.x+32, h.y+7, h.x+33, h.bottom-7, RULE)
        if (drawIdentity) headerIdentity(g) else headerSubtitle(g)
        // Link remains attached to the identity, never pushed across the screen by a native notification.
        val label=linkLabel(now)
        val max=(h.width-38)/2
        val w=(letters.width(font,label,8,Role.LABEL)+3).coerceAtMost(max)
        val ink=if(live.link(now)==TerminalTelemetry.Link.LIVE) LIGHT else WARNING
        text(g,label,h.right-w-4,h.y+16,w,ink,Role.LABEL,8)
        val fullTitle=page.title
        val pw=letters.width(font,fullTitle,13,Role.TITLE)+16
        val pageBadge=WorkbenchArea(h.right+8,h.y,pw,h.height)
        if(pageBadge.right<=width-6 && native?.overlaps(pageBadge)!=true){
            panel(g,pageBadge,.075f)
            text(g,fullTitle,pageBadge.x+8,pageBadge.y+7,pw-16,INK,Role.TITLE,13)
        }
    }

    private fun headerIdentity(g: GuiGraphics, subtitle: Boolean = true) {
        val h=layout.header
        if (h.width<=35 || h.height<=21) return
        val a=ChaosShiftOpening.anchor(h)
        com.dishanhai.gt_shanhai.client.branding.BrandClient.drawCeremonial(g,a.x.toFloat(),a.y.toFloat(),
            a.side.toFloat(),com.dishanhai.gt_shanhai.client.branding.BrandClient.Tone.MONO_LIGHT,1f)
        text(g,chaosText("workbench.shortBrand"),a.textX,a.textY,a.room,0xff000000.toInt() or ChaosShiftOpening.TITLE_RGB,
            Role.TITLE,a.textSlot)
        if (subtitle) headerSubtitle(g)
    }

    private fun headerSubtitle(g: GuiGraphics) {
        val h=layout.header
        val left=h.x+37
        val badge=(letters.width(font,linkLabel(frameTime),8,Role.LABEL)+3).coerceAtMost((h.width-38)/2)
        text(g,chaosText("r6.group"),left,h.y+16,h.right-left-badge-8,MUTED,Role.LABEL,8)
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
        if (!preview || s?.failed()==true) {
            partRows(g,r,true)
        } else {
            structureBadge(g,r)
            if (s?.ready()!=true || s.switchingGeometry()) {
                text(g,chaosText("spatial.meshPending"),
                    viewport.x+8,viewport.y+44,viewport.width-16,LIGHT)
            } else if(selected!=null && s.projectSelection(marker)) {
                structureMarker(g)
            } else anchorMotion.hide()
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

    /** Contract onto the visible picked surface; the compact badge alone carries the name. */
    private fun structureMarker(g: GuiGraphics) {
        val frame=archiveStage ?: return
        val id=selected?.id() ?: return
        val x=frame.screenX(marker.x).toInt()
        val y=frame.screenY(marker.y).toInt()
        val bounds=frame.clip
        if (!bounds.contains(x.toDouble(),y.toDouble())) { anchorMotion.hide();return }
        val trail=anchorMotion.point(id,x,y,frameTime,reduced)
        trail?.takeIf { it.alpha>0f && bounds.contains(it.x.toDouble(),it.y.toDouble()) }?.let {
            pinTravelVisible=true
            val ink=((it.alpha*178).toInt() shl 24) or 0xc9d9f7
            g.fill(it.x-1,it.y-1,it.x+2,it.y+2,ink)
        }
        val pulse=ChaosPreviewMotion.pulse(frameTime,selectedAt,reduced)
        val radius=6+(13f*pulse*pulse).toInt()
        val ink=ChaosInteractionMotion.tint(LIGHT,0xffffffff.toInt(),pulse)
        if (x-radius<bounds.x || x+radius>=bounds.right ||
            y-radius<bounds.y || y+radius>=bounds.bottom) return
        g.fill(x,y-2,x+1,y+3,ink)
        g.fill(x-2,y,x+3,y+1,ink)
        for (sx in -1..1 step 2) for (sy in -1..1 step 2) {
            val xx=x+sx*radius
            val yy=y+sy*radius
            g.fill(minOf(xx,xx-sx*3),yy,maxOf(xx,xx-sx*3)+1,yy+1,ink)
            g.fill(xx,minOf(yy,yy-sy*3),xx+1,maxOf(yy,yy-sy*3)+1,ink)
        }
    }

    private fun partTitle(part: Part) = if (part.id() == "controller") chaosText("group.controller") else
        chaosText("structure.part",chaosText("group.${part.group()}"),part.id().substringAfter('_',part.id()))

    private fun layoutName() = chaosText("structure.layout."+when {
        sealed -> "sealed"
        rift -> "rift"
        else -> "legacy"
    })

    private fun structureBadge(g: GuiGraphics, r: ChaosWorkbenchReadings) {
        if (viewport.width < 72 || viewport.height < 55) return
        val heading = selected?.let(::partTitle) ?: chaosText("structure.title")
        val description = selected?.let { r.compactStatus(it,origin) }
            ?: chaosText("structure.assembly",layoutName(),r.formationText())
        val w = maxOf(letters.width(font,heading,12,Role.TITLE),letters.width(font,description,9,Role.LABEL)) + 19
        val box = WorkbenchArea(viewport.x+5,viewport.y+5,minOf(viewport.width-10,w),33)
        scenePanel(g,box)
        text(g,heading,box.x+8,box.y+5,box.width-16,INK,Role.TITLE,12)
        text(g,description,box.x+8,box.y+20,box.width-16,LIGHT,Role.LABEL,9)
        if(selected==null && viewport.width>=230 && viewport.height>=100 &&
            (page!=Page.OVERVIEW || commandReceipt==null)) {
            val hint=chaosText("structure.cameraHint")
            val span=letters.width(font,hint,9,Role.LABEL)+14
            if(span<=viewport.width-10 && span>14) {
                val ribbon=WorkbenchArea(viewport.right-span-5,viewport.bottom-16,span,13)
                scenePanel(g,ribbon)
                text(g,hint,ribbon.x+7,ribbon.y+2,span-14,LIGHT,Role.LABEL,9)
            }
        }
    }

    private var plot = WorkbenchArea(0,0,0,0)
    private fun plotPoint(part: Part): Pair<Int,Int> {
        val p=part.offset()
        return plot.x+plot.width/2+p.x*plot.width/222 to
            plot.y+plot.height/2+(if(layer==2) -p.y else p.z)*plot.height/222
    }
    private fun engineering(g: GuiGraphics,r: ChaosWorkbenchReadings) {
        val a=viewport
        if(page==Page.ORBIT && corePlan) {
            drawCorePlan(g)
            return
        }
        if(modelPage && preview && scene.structure?.failed()!=true) {
            val p=selected;val s=scene.structure
            structureBadge(g,r)
            if(p!=null && s?.projectSelection(marker)==true) structureMarker(g)
            else anchorMotion.hide()
            if(s?.ready()!=true || s.switchingGeometry())
                text(g,chaosText(if(s?.failed()==true) "spatial.meshFailed" else "spatial.meshPending"),a.x+8,a.y+44,a.width-16,LIGHT)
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
        partRows(g,r,false)
    }

    private fun partRows(g: GuiGraphics, r: ChaosWorkbenchReadings, overview: Boolean) {
        val a=viewport
        if (a.width < 45 || a.height < 54) return
        val title = if (overview) chaosText("structure.title") else page.title
        text(g,title,a.x+6,a.y+5,a.width-12,INK,Role.TITLE,13)
        val listReason = if (!preview) "structure.listMode" else if (modelPage && scene.structure?.failed()==true) "spatial.meshFailed" else null
        listReason?.let { text(g,chaosText(it),a.x+6,a.y+20,a.width-12,MUTED,Role.LABEL,9) }
        val available=if (overview) parts else visibleParts()
        val row=23
        val top=if (listReason!=null) 34 else 25
        partList=WorkbenchArea(a.x+5,a.y+top,a.width-10,(a.height-top).coerceAtLeast(0))
        val cap=partList.height/row
        scrollMax=(available.size-cap).coerceAtLeast(0)
        val partStart=scrolls[page.ordinal].coerceIn(0,scrollMax)
        partShown=available.subList(partStart,minOf(available.size,partStart+cap))
        partShown.forEachIndexed { i,p ->
            val tile=WorkbenchArea(partList.x,partList.y+i*row,partList.width,row-2)
            panel(g,tile,if(p==selected).23f else .06f)
            val detailWidth=(tile.width*2/5).coerceAtLeast(30)
            text(g,partTitle(p),tile.x+7,tile.y+6,tile.width-detailWidth-8)
            text(g,r.compactStatus(p,origin),tile.right-detailWidth,tile.y+6,detailWidth-6,if(p==selected)FOCUS else MUTED,Role.LABEL,9)
            if (tile.contains(pointerX.toDouble(),pointerY.toDouble())) tooltip=partTitle(p).append("  /  ").append(r.status(p,origin))
        }
    }

    private fun openCorePlan() {
        takePreviewCamera()
        coreSpot=null
        corePlan=true
        showTools=false
        rebuild("closeCorePlan")
    }

    private fun closeCorePlan() {
        corePlan=false
        coreSpot=null
        rebuild(if(returnToOverview) "overviewBack" else "tools")
    }

    private fun drawCorePlan(g: GuiGraphics) {
        val a=viewport
        val w=minOf(398,a.width-10)
        val h=minOf(242,a.height-6)
        if (w<96 || h<100) return
        val box=WorkbenchArea(a.x+(a.width-w)/2,a.y+(a.height-h)/2,w,h)
        panel(g,box,.18f)
        text(g,chaosText("structure.corePlan"),box.x+9,box.y+7,w-18,INK,Role.TITLE,13)
        text(g,chaosText("structure.archivePlan"),box.x+9,box.y+23,w-18,LIGHT,Role.LABEL,9)
        val availableWidth=box.width-26
        val availableHeight=box.height-68
        val unit=minOf(availableWidth/49f,availableHeight/35f)
        val cx=box.x+w/2
        val cy=box.y+35+((availableHeight-35*unit)/2).toInt()
        fun x(px: Int) = cx + (px*unit).toInt()
        fun y(z: Int) = cy + ((z+17)*unit).toInt()
        fun line(ax: Int, ay: Int, bx: Int, by: Int, c: Int) =
            g.fill(minOf(ax,bx),minOf(ay,by),maxOf(ax,bx)+1,maxOf(ay,by)+1,c)
        line(x(-21),y(-17),x(21),y(-17),LIGHT)
        line(x(-21),y(-17),x(-21),y(18),LIGHT)
        line(x(-21),y(18),x(21),y(18),LIGHT)
        line(x(21),y(-17),x(21),y(-2),LIGHT)
        line(x(21),y(2),x(21),y(18),LIGHT)
        val targets = linkedMapOf<String, WorkbenchArea>()
        fun target(id: String, t: WorkbenchArea) {
            targets[id]=t
            if (coreSpot==id) g.renderOutline(t.x,t.y,t.width,t.height,FOCUS)
        }
        for (room in OrbitalCoreHologramMap.ROOMS) {
            val p = WorkbenchArea(x(room.x()),y(room.z()),(8*unit).toInt(),(7*unit).toInt())
            if (room.installed()) {
                g.fill(p.x,p.y,p.right,p.bottom,0x3e8498c9)
                g.renderOutline(p.x,p.y,p.width,p.height,MUTED)
            } else {
                for (dx in 0 until p.width step 4) {
                    line(p.x+dx,p.y,p.x+(dx+1).coerceAtMost(p.width-1),p.y,RULE)
                    line(p.x+dx,p.bottom-1,p.x+(dx+1).coerceAtMost(p.width-1),p.bottom-1,RULE)
                }
                for (dy in 0 until p.height step 4) {
                    line(p.x,p.y+dy,p.x,p.y+(dy+1).coerceAtMost(p.height-1),RULE)
                    line(p.right-1,p.y+dy,p.right-1,p.y+(dy+1).coerceAtMost(p.height-1),RULE)
                }
            }
            text(g,Component.literal(room.label()),p.x+1,p.y+(p.height-8).coerceAtLeast(0)/2,p.width-2,LIGHT,Role.LABEL,8)
            target(room.label(),p)
        }
        val controller=parts.firstOrNull { it.id()=="controller" }?.offset()
        if (controller!=null) {
            val px=x(controller.x); val py=y(controller.z)
            val t=WorkbenchArea(px-5,py-5,11,11)
            g.fill(px-3,py-3,px+4,py+4,0xffc7b6ee.toInt())
            text(g,chaosText("group.controller"),px+6,py-4,(x(15)-px-7).coerceAtLeast(0),INK,Role.LABEL,8)
            target("host",t)
        }
        val gate=WorkbenchArea(x(21)-4,y(0)-5,14,11)
        line(gate.x+2,y(0),gate.right-3,y(0),0xffc7b6ee.toInt())
        line(gate.x+2,y(0),gate.x+5,y(0)-3,0xffc7b6ee.toInt())
        line(gate.x+2,y(0),gate.x+5,y(0)+3,0xffc7b6ee.toInt())
        target("east",gate)
        coreSpots=targets
        fun description(id: String) = when (id) {
            "host" -> chaosText("structure.hostPlan")
            "east" -> entrance
            else -> chaosText(if(id.startsWith("C")) "structure.plannedBay" else "structure.reserveBay",id)
        }
        val pointed=targets.entries.firstOrNull { it.value.contains(pointerX.toDouble(),pointerY.toDouble()) }?.key
        pointed?.let { tooltip=description(it) }
        text(g,coreSpot?.let(::description) ?: chaosText("structure.planLegend"),
            box.x+9,box.bottom-20,box.width-18,LIGHT,Role.BODY,9)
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
        val a=viewport.copy(width=minOf(viewport.width,420))
        if(a.width<48 || a.height<52)return
        val ink=phaseInk(r)
        val fault=r.fault
        val next=when {
            !live.connected || live.gap -> chaosText("reopen")
            fault!=null && faultPart(r)!=null -> chaosText("workbench.locateHint")
            fault!=null -> chaosText("structure.faultNoAnchor")
            r.condition=="structure" -> chaosText("formHelp")
            else -> chaosText("workbench.refreshHint")
        }
        val heading=letters.wrap(font,r.phase,a.width-20)
        val hh=(26+13*heading.size).coerceAtMost(a.height/2)
        panel(g,a.copy(height=hh),.13f)
        g.fill(a.x+2,a.y+4,a.x+4,a.y+hh-4,ink)
        text(g,chaosText("r7.finding"),a.x+9,a.y+4,a.width-18,MUTED,Role.LABEL,9)
        clip(g,WorkbenchArea(a.x+9,a.y+17,a.width-18,(hh-17).coerceAtLeast(0))) {
            heading.forEachIndexed { i,line -> letters.row(g,font,line,a.x+9,a.y+17+i*13,ink) }
        }
        val rest=a.copy(y=a.y+hh+4,height=(a.height-hh-4).coerceAtLeast(0))
        val rows=buildList {
            add(section("shell.evidence"))
            add(r.faultDescription() ?: r.explanation)
            if(fault!=null) add(chaosText("field",chaosText("faultPosition"),fault.toShortString()))
            add(chaosText("r7.readiness",r.flags("formed"),r.flags("enabled")))
            add(section("shell.next")); add(next)
            add(section("shell.snapshot")); add(linkLabel(frameTime))
            if(live.sampled>=0) add(chaosText("eventTick",live.sampled.toString()))
        }
        if(rest.height>15) { panel(g,rest);telemetry(g,rest.inset(6),rows) }
    }

    private fun section(key: String): Component = chaosText(key).withStyle(net.minecraft.ChatFormatting.BOLD)

    /** Same chapter registry for keyboard, menu, reading surface and physical page counter. */
    private fun archiveIndexArea(): WorkbenchArea? {
        val a=layout.workspace
        if(!layout.labels || a.width<408 || a.height<118 || full) return null
        return WorkbenchArea(a.x,a.y,minOf(138,(a.width-268).coerceAtLeast(0)),a.height)
    }
    private fun archiveKeys() {
        val a=archiveIndexArea() ?: return
        val rows=((a.height-26)/22).coerceIn(1,chapters)
        val first=(chapter-rows/2).coerceIn(0,chapters-rows)
        repeat(rows) { row ->
            val i=first+row
            key("archive.$i",WorkbenchArea(a.x+3,a.y+24+22*row,a.width-6,20),
                chapterTitle(i),"archive",selected=i==chapter) { openChapter(i) }
        }
    }

    private fun archive(g: GuiGraphics) {
        val index=archiveIndexArea()
        index?.let { panel(g,it);text(g,chaosText("shell.chapterIndex"),it.x+8,it.y+7,it.width-16,LIGHT,Role.LABEL,10) }
        val work=layout.workspace
        val x=index?.right?.plus(8) ?: work.x
        val a=WorkbenchArea(x,work.y,minOf(390,(work.right-x).coerceAtLeast(0)),work.height)
        if(a.width<42 || a.height<50)return
        val now=frameTime
        val field=if(chapter>=4) ChaosFieldManual.page(chapter-4,live,now,trial) else null
        val title=field?.title ?: chapterTitle(chapter)
        val counter=chaosText("ops.chapterCount",chapter+1,chapters)
        val cw=letters.width(font,counter,9,Role.LABEL)+4
        val headerH=if(letters.width(font,title,13,Role.TITLE)+cw+24>a.width) 38 else 26
        panel(g,a,.12f)
        text(g,title,a.x+8,a.y+6,a.width-16-(if(headerH==26)cw+4 else 0),INK,Role.TITLE,13)
        text(g,counter,a.right-8-cw,a.y+(if(headerH==26)8 else 23),cw,MUTED,Role.LABEL,9)
        val body=WorkbenchArea(a.x+8,a.y+headerH,a.width-16,(a.height-headerH-7).coerceAtLeast(0))
        val rows=field?.lines ?: when(chapter) {
            0 -> listOf(chaosText("spatial.guide.structure"),
                chaosText("field",chaosText("dimension"),session.dimension().toString()),
                chaosText("field",chaosText("host"),session.host().toShortString()),
                chaosText("field",chaosText("origin"),origin.toShortString()),
                chaosText("field",chaosText("anchors"),parts.size),
                if(rift) chaosText("riftHall") else chaosText("spatial.guide.routes",OrbitalTerminalTopology.routes().size))
            1 -> if(rift) listOf(chaosText("riftEnergy"),chaosText("flowMatter"),chaosText("scheduleLimits"))
                 else listOf(chaosText("energyStartup"),chaosText("flowEnergy"),chaosText("dysonCircuit"),chaosText("flowMatter"),chaosText("scheduleLimits"))
            2 -> listOf(chaosText("renderNote"),chaosText("spatial.guide.camera"),chaosText(if(rift) "riftNodes" else "nodeLimits"))
            else -> buildList<Component> {
                add(section("shell.session"));add(chaosText("sourceNote"))
                if(live.events.isEmpty())add(chaosText("shell.noEvents"))
                else addAll(live.events.descendingIterator().asSequence().map(::event).toList())
                add(section("shell.receipts"));add(chaosText(commands.receiptKey()))
            }
        }
        var header=0
        if(chapter==chapters-1 && body.height>=108){
            val stacked=body.width<280
            val h=if(stacked) 60 else 32
            val w=if(stacked) body.width else (body.width-6)/2
            listOf("shell.reference" to trial.baseline(),"shell.current" to trial.current(live,now)).forEachIndexed { i,(key,value) ->
                val b=WorkbenchArea(body.x+(if(stacked)0 else i*(w+6)),body.y+(if(stacked)30*i else 0),w,28)
                g.fill(b.x,b.y+2,b.x+1,b.bottom-2,RULE)
                text(g,chaosText(key),b.x+4,b.y+2,b.width-8,MUTED,Role.LABEL,9)
                val reading=value?.let { chaosText("shell.trialReading",it.tick.toString(),it.completed.toString(),it.cursor) }
                    ?: chaosText("workbench.unreported")
                text(g,reading,b.x+4,b.y+14,b.width-8,INK,Role.BODY,10)
            }
            header=h+4
        }
        val note=trialNote?.takeIf { chapter==chapters-1 && trialNoteTick==live.sampled }
        val shown=if(note==null) rows else listOf(note)+rows
        telemetry(g,body.copy(y=body.y+header,height=(body.height-header).coerceAtLeast(0)),shown)
    }

    private fun event(e: TerminalTelemetry.Event): Component = phaseText(e.state()).copy()
        .append("  ·  ").append(chaosText("eventTick",e.tick().toString()).withStyle(net.minecraft.ChatFormatting.GRAY))
        .apply { e.fault()?.let { append("  ·  ").append(net.minecraft.core.BlockPos.of(it).toShortString()) } }

    private fun facts(vararg rows: Pair<String,Component>) =
        rows.map { (key,v) -> chaosText("field",chaosText(key),v) }

    private fun details(g: GuiGraphics,r: ChaosWorkbenchReadings) {
        if(drawerPage!=page) {
            drawerPage=page
            heldInspector=null
            transition.drawer.snap(0f)
            drawerProgress=0f
        }
        val target=layout.inspector
        if(target!=null) heldInspector=target
        val d=target ?: heldInspector ?: return
        val to=if(target!=null) 1f else 0f
        if (!scene.glass.sceneAvailable()) transition.drawer.snap(to)
        else transition.drawer.to(to,frameTime,if(reduced) 110L else if(target!=null) 260L else 220L)
        val exposure=transition.drawer.sample(frameTime).value
        drawerProgress=exposure
        if(d.width<70 || d.height<44 || (target==null && exposure<=0f)) return
        val top = d.y
        val rows=when(page) {
            Page.OVERVIEW -> selected?.let { partFacts(it,r) }
                ?: facts("spatial.formation" to r.flags("formed"),"workbench.permission" to r.flags("enabled"),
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
            Page.CLUSTER,Page.ORBIT -> if (page==Page.ORBIT && corePlan) listOf(chaosText("structure.archivePlan"),
                chaosText("structure.planLegend"),entrance)
                else selected?.let { partFacts(it,r) } ?: listOf(
                    chaosText("structure.assembly",layoutName(),r.formationText()),
                    chaosText("noParts"),
                    chaosText("ops.layoutSource"))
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
        val chart=page==Page.OVERVIEW && selected==null && live.samples.size>=2 && d.bottom-top>=108
        val needed=26+rows.sumOf { letters.wrap(font,it,d.width-19).size*13 }+if(chart)48 else 0
        val panel=WorkbenchArea(d.x,top,d.width,minOf(d.bottom-top,needed.coerceAtLeast(45)))
        if (exposure<=0f) return
        val shift=if(reduced) 0 else ((1f-exposure)*minOf(6,(width-panel.right).coerceAtLeast(0))).toInt()
        val shown=panel.copy(x=panel.x+shift)
        if(target!=null) detailsBox=shown else exitingInspectorClip=shown
        g.flush()
        g.pose().pushPose()
        try {
            g.pose().translate(shift.toFloat(),0f,0f)
            panel(g,panel,.19f)
            val title=when {
                page==Page.OVERVIEW && selected!=null -> "r6.inspector.orbit"
                page==Page.OVERVIEW -> "workbench.source"
                else -> "r6.inspector.${page.id}"
            }
            text(g,chaosText(title),panel.x+8,top+7,panel.width-16,INK,Role.TITLE,12)
            telemetry(g,WorkbenchArea(panel.x+8,top+22,panel.width-16,panel.height-26-(if(chart)48 else 0)),rows,true)
            if(chart) sampleChart(g,WorkbenchArea(panel.x+10,panel.bottom-43,panel.width-20,35),r.current,
                target!=null && exposure>=.99f)
            g.flush()
        } finally { g.pose().popPose() }
        cover(g,shown,exposure)
    }

    private fun partFacts(p: Part,r: ChaosWorkbenchReadings) = listOf(
        partTitle(p),r.status(p,origin),chaosText(if (rift && p.group()=="node") "riftNodes" else "role.${p.group()}")) +
        facts("position" to Component.literal(orientation.world(origin,p.offset()).toShortString()),
            "module" to Component.literal(p.module()),"structure.anchorId" to Component.literal(p.id())) +
        (if (p.matrices()>0) facts("structure.designMatrices" to Component.literal(p.matrices().toString())) else emptyList()) +
        chaosText("ops.layoutSource")

    private fun sampleChart(g: GuiGraphics,a: WorkbenchArea,fresh: Boolean,interactive: Boolean) {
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
        val within = interactive && a.contains(pointerX.toDouble(),pointerY.toDouble())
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
        text(g,chaosText(if(stopping)"control.confirmStop" else "control.confirmStart"),a.x+10,a.y+10,a.width-20,INK,Role.TITLE,15)
        letters.wrap(font,chaosText(if(stopping)"control.stopHint" else "control.startHint"),a.width-20)
            .take(3).forEachIndexed { i,v -> letters.row(g,font,v,a.x+10,a.y+33+i*11,LIGHT) }
    }

    private fun chromeAt(x: Double,y: Double) = native?.contains(x,y)==true || ledgerStrip?.contains(x,y)==true ||
        detailsBox?.contains(x,y)==true || exitingInspectorClip?.contains(x,y)==true || toolsBox?.contains(x,y)==true || commandDock?.contains(x,y)==true ||
        toolDock?.contains(x,y)==true || scenePanels.any { it.contains(x,y) }

    private fun inScene(x: Double,y: Double) = transition.settled(Util.getMillis()) &&
        viewport.contains(x,y) && !chromeAt(x,y) && confirmBox==null

    // These are the actual pointer surfaces in paint order. Notification and modal layers never fall through.
    private fun pointerSurface(x: Double,y: Double,button:Int): String? {
        if(native?.contains(x,y)==true) return null
        if(button==GLFW_MOUSE_BUTTON_LEFT) keys.values.lastOrNull {
            it.visible && it.box.contains(x,y) && (toolsBox?.contains(x,y)!=true || toolsBox?.let { box -> it.box.x>=box.x && it.box.y>=box.y && it.box.right<=box.right && it.box.bottom<=box.bottom }==true)
        }?.let { return if(it.active) "key:"+it.id else null }
        if(confirmBox!=null || chromeAt(x,y) || navigationArea().contains(x,y) || !inScene(x,y)) return null
        if(button==GLFW_MOUSE_BUTTON_LEFT) {
            if(partList.contains(x,y)) return partShown.getOrNull((y-partList.y).toInt()/23)?.let { "part:"+it.id() }
            if(page==Page.ORBIT && corePlan) return coreSpots.entries.firstOrNull { it.value.contains(x,y) }?.key?.let { "core:"+it }
            if(page==Page.ORBIT && map && plot.contains(x,y)) return visibleParts().minByOrNull { p ->
                val (a,b)=plotPoint(p); (a-x)*(a-x)+(b-y)*(b-y)
            }?.takeIf { p -> val(a,b)=plotPoint(p); (a-x)*(a-x)+(b-y)*(b-y)<=72 }?.let { "part:"+it.id() }
        }
        return if(button in GLFW_MOUSE_BUTTON_LEFT..GLFW_MOUSE_BUTTON_RIGHT && preview &&
            (modelPage && scene.structure?.ready()==true || observationView()!=null)) "scene" else null
    }

    override fun mouseClicked(x: Double,y: Double,button: Int): Boolean {
        if(opening.skip(Util.getMillis(),reduced)) { invalidateInput(); return true }
        val surface=pointerSurface(x,y,button)
        capture.press(button,surface)
        if(surface?.startsWith("key:")==true) keys[surface.substring(4)]?.let(::setFocused)
        if(surface=="scene") { dragButton=button; dragMotion=0.0 }
        return true
    }

    override fun mouseDragged(x: Double,y: Double,button: Int,dx: Double,dy: Double): Boolean {
        if(dragButton!=button || !capture.owns(button,"scene"))return true
        dragMotion+=kotlin.math.abs(dx)+kotlin.math.abs(dy)
        if(dragMotion<3.0 || !inScene(x,y)) return true
        if(modelPage) {
            takePreviewCamera()
            scene.structure?.orbit(dx,dy)
        }
        else observationView()?.let { if (button==GLFW_MOUSE_BUTTON_LEFT) it.orbit(dx,dy) else it.pan(dx,dy) }
        scene.invalidate()
        return true
    }

    override fun mouseReleased(x: Double,y: Double,button: Int): Boolean {
        val surface=pointerSurface(x,y,button)
        val wasDragging=dragButton==button
        if(wasDragging)dragButton=-1
        if(!capture.release(button,surface)||surface==null)return true
        when {
            surface.startsWith("key:") -> { keys[surface.substring(4)]?.onPress(); return true }
            surface.startsWith("part:") -> { parts.firstOrNull { it.id()==surface.substring(5) }?.let(::selectPart); return true }
            surface.startsWith("core:") -> { coreSpot=surface.substring(5); return true }
            surface!="scene" || !wasDragging -> return true
        }
        if(button==GLFW_MOUSE_BUTTON_LEFT && dragMotion<3.0 && inScene(x,y)) {
            val u=(x-viewport.x)/viewport.width
            val v=(y-viewport.y)/viewport.height
            if(modelPage) {
                val presentation=archiveStage
                if (presentation!=null && presentation.contains(x,y)) scene.structure?.let { structure ->
                    if(structure.pick(presentation.u(x).toFloat(),presentation.v(y).toFloat(),
                            if(page==Page.OVERVIEW) parts else visibleParts()))
                        parts.getOrNull(structure.selection())?.let { selectPart(it) }
                }
            } else observationView()?.pick(u,v)
            scene.invalidate()
        }
        return true
    }

    override fun mouseScrolled(x: Double,y: Double,delta: Double): Boolean {
        if (opening.showing) return true
        val direction=if(delta>0)-1 else if(delta<0)1 else 0
        if(native?.contains(x,y)==true || confirmBox!=null) return true
        if(toolsBox?.contains(x,y)==true) {
            if(toolScroll!=null) scrollTools(direction)
            return true
        }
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
        if(partList.contains(x,y)) scrolls[page.ordinal]=(scrolls[page.ordinal]+direction).coerceIn(0,scrollMax)
        else if(modelPage&&preview) {
            if(delta!=0.0) {
                takePreviewCamera()
                scene.structure?.zoom(delta)
                scene.invalidate()
            }
        }
        else if(page==Page.UNIVERSE) observationView()?.let { it.zoom(delta); scene.invalidate() }
        else scrolls[page.ordinal]=(scrolls[page.ordinal]+direction).coerceIn(0,scrollMax)
        return true
    }

    override fun keyReleased(key: Int, scan: Int, mods: Int): Boolean {
        heldActionKeys.remove(key)
        if (openingKey == key) { openingKey = null; return true }
        return super.keyReleased(key, scan, mods)
    }

    override fun keyPressed(key: Int, scan: Int, mods: Int): Boolean {
        if (openingKey == key) return true
        if (opening.skip(Util.getMillis(),reduced)) { openingKey = key; invalidateInput(); return true }
        if(key==GLFW_KEY_ENTER || key==GLFW_KEY_KP_ENTER || key==GLFW_KEY_SPACE) {
            if(!heldActionKeys.add(key))return true
        }
        if(key==GLFW_KEY_ESCAPE) when {
            commands.armed() -> { cancel(); return true }
            showTools -> { showTools=false; rebuild("tools"); return true }
            !full && details[page.ordinal] -> { details[page.ordinal]=false; detailOffset=0; rebuild("details"); return true }
            !transition.settled(Util.getMillis()) -> {
                if(fullscreenTransition) toggleFull() else navigate(page,full)
                return true
            }
            full -> { toggleFull(); return true }
            page==Page.ORBIT && corePlan -> { closeCorePlan(); return true }
            page==Page.ORBIT && diagnosticReturn!=null -> {
                val focus=diagnosticReturn;diagnosticReturn=null;navigate(Page.DIAGNOSTICS,focus=focus);return true
            }
            page==Page.ORBIT && returnToOverview -> { leaveStructure(); return true }
        }
        if(key==GLFW_KEY_TAB) {
            val ordered=keys.values.filter { it.active && it.visible }.sortedBy { when {
                commands.armed() -> if(it.id=="cancel") 0 else 1
                it.primary -> 0
                it.id.startsWith("page.") -> 2
                else -> 1
            }}
            if(ordered.isNotEmpty()){
                val current=ordered.indexOfFirst { it===focused }
                val reverse=(mods and GLFW_MOD_SHIFT)!=0
                val next=if(current<0) { if(reverse) ordered.lastIndex else 0 }
                    else Math.floorMod(current+(if(reverse) -1 else 1),ordered.size)
                setFocused(ordered[next])
            }
            return true
        }
        if(!commands.armed() && !full && key in GLFW_KEY_1..GLFW_KEY_8) {
            navigate(Page.entries[key-GLFW_KEY_1]); return true
        }
        if (page==Page.ORBIT && corePlan && !commands.armed() &&
            (key==GLFW_KEY_LEFT || key==GLFW_KEY_RIGHT) && coreSpots.isNotEmpty()) {
            val ids=coreSpots.keys.toList()
            val next=coreSpot?.let(ids::indexOf) ?: if(key==GLFW_KEY_LEFT) 0 else -1
            coreSpot=ids[Math.floorMod(next+(if(key==GLFW_KEY_LEFT) -1 else 1),ids.size)]
            return true
        }
        val nav=Page.entries.indexOfFirst { focused!=null && keys["page.${it.id}"]===focused }
        if(nav>=0 && !full && !commands.armed()) {
            val next=when(key) {
                GLFW_KEY_UP -> nav-1
                GLFW_KEY_DOWN -> nav+1
                GLFW_KEY_HOME -> 0
                GLFW_KEY_END -> Page.entries.lastIndex
                else -> -1
            }
            if(next in Page.entries.indices) {
                showNavigation(next)
                rebuild("page.${Page.entries[next].id}")
                return true
            }
        }
        return super.keyPressed(key,scan,mods)
    }

    override fun isPauseScreen() = false
    override fun removed() {
        invalidateInput()
        commands.close()
        heldActionKeys.clear()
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
        val pose=scene.structure?.view()?.takeIf { modelPage }
        val w=r.window
        val proof=live.data.getCompound("researchProof")
        val sharedProof=if(proof.getInt("v")==1 && proof.getString("status")=="recording")
            listOf("first","tailWindow","wideWindow","fullWindow","mastered").joinToString(",") { k ->
                if (proof.contains(k)) proof.getBoolean(k).toString() else "unknown"
            } else "unavailable"
        return "page=${page.id} full=$full opening=${opening.showing} chapter=$chapter trialReady=${trial.canCapture(live,Util.getMillis())} " +
            "window=${w.state} windowTick=${live.data.getCompound("workWindow").getLong("tick")} sampleTick=${live.sampled} processed=${w.quantity("processedBranches")} completedNow=${w.quantity("completedSamples")} phase=${live.state()} live=${r.current} condition=${r.condition} seed=${live.number("seed")} " +
            "formed=${live.data.getBoolean("formed")} enabled=${live.data.getBoolean("enabled")} computing=${live.data.getBoolean("computing")} load=${live.number("load")} " +
            "archiveRaster=${archiveStage?.let { "${it.raster.width}x${it.raster.height}" }} " +
            "archivePresent=${archiveStage?.let { "${it.x},${it.y},${it.scale}" }} " +
            "archiveMotion=${archiveMotion.moving} drawerProgress=$drawerProgress pinTravel=$pinTravelVisible " +
            "meshStep=${scene.structure?.detailStep()} meshFaces=${scene.structure?.visibleQuads()} " +
            "previewMotion=${previewMotion.running ?: "idle"} pivot=${pose?.let { "${it.cx()},${it.cy()},${it.cz()}" }} " +
            "gui=${width}x${height} scene=${viewport.x},${viewport.y},${viewport.width},${viewport.height} camera=$camera " +
            "skyStage=${sky.stage(opticalTick)} skyRoster=${sky.roster(opticalTick)} skyReady=${sky.ready()} skyLegacy=${sky.legacy()} " +
            "skyMask=${sky.fullMask(opticalTick,reduced)} skyPose=${sky.opticalSignature()} skyTick=$opticalTick " +
            "routes=${keys.keys.count{it.startsWith("page.")}} details=${detailsBox?.height ?: 0} " +
            "armed=${commands.armed()} ack=${commands.receiptKey()} focus=${keys.entries.firstOrNull { it.value===focused }?.key} " +
            "receiptView=${drawnReceipt ?: "none"} observing=${observationView()!=null} reduced=$reduced " +
            "map=$map layer=$layer group=$group isolate=$isolate selected=${selected?.id()} " +
            "layout=${if(sealed) "sealed" else if(rift) "rift" else "legacy"} " +
            "corePlan=$corePlan coreSpot=$coreSpot preview=$preview modelReady=${scene.structure?.ready()==true} " +
            "drawer=${layout.inspectorDrawer} listRows=${if(partList.height>0) partShown.size else 0} " +
            "modelHit=${scene.structure?.hitOwner()} coreTargets=${coreSpots.keys.joinToString(",")} " +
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
