package com.dishanhai.gt_shanhai.common.machine.starlifter

import com.dishanhai.gt_shanhai.client.renderer.preview.StellarResearchSkyPass
import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterProfile
import com.dishanhai.gt_shanhai.client.gui.starlifter.StellarEngineeringArt
import com.dishanhai.gt_shanhai.client.gui.starlifter.UuhiIdentity
import com.dishanhai.gt_shanhai.client.loading.BrandLoading
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterTerminalSync.Command
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.ResearchEffect
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.ResearchQuality
import com.dishanhai.sh_better_ui.client.api.ShBetterUiApi.motion
import com.dishanhai.sh_better_ui.client.api.ShBetterUiApi.materials
import com.dishanhai.sh_better_ui.client.gui.scaled.InterruptibleAnimation.BlendCurve.SMOOTHSTEP
import com.dishanhai.sh_better_ui.client.gui.scaled.Spring
import com.dishanhai.sh_better_ui.kernel.api.layout.SmoothVerticalScroll
import com.dishanhai.sh_better_ui.kernel.api.layout.VerticalScroll
import net.minecraft.Util
import net.minecraft.client.Minecraft
import net.minecraft.client.resources.sounds.SimpleSoundInstance
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.locale.Language
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.Tag
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import net.minecraft.util.FormattedCharSequence
import net.minecraft.world.item.ItemStack
import org.lwjgl.glfw.GLFW
import java.math.BigInteger
import java.util.Locale
import kotlin.math.roundToInt

internal class StellarResearchWorkspace(
    private val sync: StarLifterTerminalSync, private val canvas: StellarResearchCanvas, private val openCertification: Runnable
) {
    private enum class Panel { BRANCHES, QUEUE, FAVORITES, ARCHIVE, SETTINGS }
    private enum class View(val projection: StellarResearchGraph.View?) {
        STELLAR(StellarResearchGraph.View.STELLAR), ENGINEERING(StellarResearchGraph.View.ENGINEERING),
        ROUTE(StellarResearchGraph.View.ROUTE), SYSTEM(null)
    }
    private enum class Details { OVERVIEW, TECHNICAL, MODIFIERS, SCHEMATIC, CONDITIONS, RELATED, HISTORY }
    private enum class Forecast { RESEARCH, STRUCTURE, PROMOTION, PORTFOLIO }
    private data class Button(val id: String, val area: ResearchArea, val text: Component,
                              val active: Boolean, val onClick: () -> Unit)
    private data class MapDot(val x: Int, val y: Int, val node: StellarResearchGraph.Node)
    private enum class Pane { NAVIGATION, INSPECTOR }
    private data class Layout(val area: ResearchArea, val left: ResearchArea?, val right: ResearchArea?, val footer: Int,
                              val floating: Boolean)
    private data class PanelDrag(val left: Boolean, val original: Double?)
    private data class ContextMenu(val id: String, val x: Int, val y: Int)
    private data class TextKey(val text: Component, val width: Int)

    private val opening = motion().animation(Spring.PANEL, 0f)
    private val paneMotion = motion().animation(Spring.PANEL, 1f)
    private val sheetMotion = motion().animation(Spring.PANEL, 0f)
    private var paneTarget: Layout? = null
    private var paneOrigin: Layout? = null
    private var firstOpening = false
    private val presentation = StellarResearchPresentation()
    private val sky = StellarResearchSkyPass()
    private var skyClock = -1L
    private var skyPhase = 0.0
    private var skyBand = 0f
    private var skyReserve = 1f
    private var skyActivity = 0f
    private val budget = StellarResearchRenderBudget()
    private var origin = StellarResearchCanvas.previewArea(114)
    private var first = true
    private var closing = false
    private var openArchive = false
    private var playArchiveOnLoad = false
    private var panel = Panel.BRANCHES
    private var mode = View.STELLAR
    private var detailTab = Details.OVERVIEW
    private var unchangedExpanded = false
    private var admissionExpanded = false
    private var globalTraceExpanded = false
    private var selectedPipeline = -1
    private val expandedSteps = mutableSetOf<String>()
    private var cachedComparison: CompoundTag? = null
    private var comparedMetrics = emptyList<StellarResearchComparison.Metric>()
    private var cachedPrediction: CompoundTag? = null
    private var predicted: StellarResearchComparison.Report? = null
    private var forecast = Forecast.RESEARCH
    private var portfolio = emptyList<String>()
    private var document = false
    private var returnToCertification = false
    private var diagramIndex = 0
    private var module = StellarResearchSystems.Module.LEDGER
    private val systemCamera = StellarResearchCamera().apply { restore(StellarResearchCamera.Pose(0.0, 0.0, 1.0)) }
    private var systemViewport: ResearchArea? = null
    private var systemLayout = emptyMap<StellarResearchSystems.Module, ResearchArea>()
    private var previousSystemLayout = emptyMap<StellarResearchSystems.Module, ResearchArea>()
    private var systemChanged = 0L
    private var observedBatch: Long? = null
    private var settlementAt = -1L
    private var systemLayers = StellarResearchSystems.Flow.entries.toSet()
    private var sheetStarted = 0L
    private var sheetPaused: Long? = null
    private var sheetExploded = false
    private var traceStarted: Long? = null
    private var playingTrace = ""
    private var leftEnabled = true
    private var rightEnabled = true
    private var leftFraction: Double? = null
    private var rightFraction: Double? = null
    private var floatingPane: Pane? = null
    private var panelDrag: PanelDrag? = null
    private var contextMenu: ContextMenu? = null
    private var immersive = false
    private val buttons = ArrayList<Button>()
    private var pressed: String? = null
    private var focused: String? = null
    private var tooltip: Component? = null
    private val detailPosition = VerticalScroll()
    private val detailMotion = SmoothVerticalScroll(detailPosition)
    private val detailsScroll get() = detailPosition.offset().roundToInt()
    private var detailBody: ResearchArea? = null
    private var leftScroll = 0
    private var leftOverflow = 0
    private var previousSelection = ""
    private var balanceTag: CompoundTag? = null
    private var balanceBefore = BigInteger.ZERO
    private var balanceTarget = BigInteger.ZERO
    private var balanceStarted = 0L
    private var viewLayout: Layout? = null
    private var lastGraphViewport: ResearchArea? = null
    private var mapBounds: ResearchArea? = null
    private var mapScale = 1.0
    private var dotScale = 0.0
    private var largeMap = false
    private var mapHovered = false
    private var mapOpacity = .72f
    private var mapGraph: StellarResearchGraph? = null
    private var mapDots = emptyList<MapDot>()
    private var mapDrag: StellarResearchCamera.Pose? = null
    private var mapOffsetX = 0.0
    private var mapOffsetY = 0.0
    private var lastHover = ""
    private var nextHover = 0L
    private var nextZoomCue = 0L
    private var computeRequest = 0
    private var computeSound: SimpleSoundInstance? = null
    private var entranceSound: SimpleSoundInstance? = null
    private var presented = 0f
    private var directedEvent: StellarResearchPresentation.Event? = null
    private var cameraCue = 0
    private var signalGraph: StellarResearchGraph? = null
    private var signals = emptySet<String>()
    private var textLanguage: Language? = null
    private var textClip: ResearchArea? = null
    private val wrappedText = object : LinkedHashMap<TextKey, List<FormattedCharSequence>>(128, .75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<TextKey, List<FormattedCharSequence>>?) = size > 384
    }

    fun begin(source: ResearchArea, replay: Boolean) {
        origin = source
        openArchive = replay
        playArchiveOnLoad = replay
        closing = false
        buttons.clear()
        focused = null
        pressed = null
        budget.reset()
        paneTarget = null
        lastGraphViewport = null
        firstOpening = first
        canvas.close()
        mode.projection?.let { canvas.project(it, animate = false) }
        canvas.favorites.clear()
        canvas.favorites.addAll(ShanhaiUiClientConfig.researchFavorites())
        opening.snapTo(0f)
        opening.blendTo(1f, motion().nowMs(), 0, if (firstOpening) 1850 else 340, SMOOTHSTEP)
        first = false
        lastHover = ""
        entranceSound = if (firstOpening && !reduced()) StarLifterTerminalSounds.TREE_ENTER.startResearch(1.35f) else {
            StarLifterTerminalSounds.TREE_SELECT.research(1f)
            null
        }
    }

    fun frame(source: ResearchArea): Float {
        origin = source
        presented = opening.sample(motion().nowMs(), reduced()).coerceIn(0f, 1f)
        if (!closing) updateComputeSound()
        return presented
    }

    fun finished() = closing && presented <= 0f

    fun hasObservedLegacy() = presentation.hasObservedLegacy

    fun returned() {
        stopEntranceSound()
        stopComputeSound()
        stopPointer()
        canvas.close()
        canvas.project(StellarResearchGraph.View.STELLAR, animate = false)
        canvas.releaseGraphPass()
        sky.close()
        skipPresentation()
        buttons.clear()
        sync.researchComparison("", 0)
        if (returnToCertification) {
            returnToCertification = false
            openCertification.run()
        }
    }

    fun dispose() {
        returned()
        canvas.dispose()
        opening.close()
        paneMotion.close()
        sheetMotion.close()
    }

    private fun collapse() {
        if (closing) return
        closing = true
        stopPointer()
        canvas.close()
        stopEntranceSound()
        val computing = computeSound != null && sync.response(Command.EVOLUTION_RESEARCH)?.pending() == true
        stopComputeSound()
        (if (computing) StarLifterTerminalSounds.TREE_CANCEL else StarLifterTerminalSounds.TREE_EXIT)
            .research(if (computing) 1f else 1.8f)
        opening.blendTo(0f, motion().nowMs(), 0, 300, SMOOTHSTEP)
    }

    fun draw(g: GuiGraphics, w: Int, h: Int, mx: Int, my: Int) {
        if (presented <= 0f || w < 1 || h < 1) return
        val start = System.nanoTime()
        try {
            StarLifterProfile.begin("stellar.research.frame.total", true).use { drawWorkspace(g, w, h, mx, my, start) }
        } finally {
            budget.submitted(start, System.nanoTime())
        }
    }

    private fun drawWorkspace(g: GuiGraphics, w: Int, h: Int, mx: Int, my: Int, start: Long) {
        val now = motion().nowMs()
        val reduced = reduced()
        val targetLayout = layout(w, h)
        val layout = StarLifterProfile.begin("stellar.research.motion.layout", false).use {
            animateLayout(targetLayout, w, now, reduced)
        }
        viewLayout = layout
        val sceneProgress = if (firstOpening && !closing) (presented * 1.65f).coerceAtMost(1f) else presented
        val viewport = origin.blend(layout.area, sceneProgress.toDouble())
        if (mode != View.SYSTEM && presented >= .99f && !closing) {
            lastGraphViewport?.let { canvas.preserveAnchor(it, viewport) }
            lastGraphViewport = viewport
        }
        val client = Minecraft.getInstance()
        val screen = client.mainRenderTarget
        val background = ResearchEffect.BACKGROUND.enabled()
        val preset = ResearchQuality.current()
        val frameLimit = client.options.framerateLimit().get()
        val frameTarget = if (client.options.enableVsync().get() || frameLimit >= 260) {
            minOf(frameLimit, client.window.refreshRate.takeIf { it > 0 } ?: 60)
        } else frameLimit
        budget.update(preset, start, presented >= .99f && !closing, sky.gpuSample(),
            frameTarget,
            (targetLayout.area.width * screen.width / w).roundToInt().coerceAtLeast(1),
            (targetLayout.area.height * screen.height / h).roundToInt().coerceAtLeast(1), background)
        val quality = budget.quality
        val state = sync.group("evolution")
        if (state.contains("batch")) {
            val batch = state.getLong("batch")
            if (observedBatch?.let { batch > it } == true) settlementAt = now
            observedBatch = batch
        }
        val elapsed = if (skyClock < 0) 0 else (now - skyClock).coerceAtLeast(0)
        skyClock = now
        if (!reduced) skyPhase = (skyPhase + elapsed * ShanhaiUiClientConfig.researchMotion() * (Math.PI * 2 / 180_000.0)) % (Math.PI * 2)
        val blend = if (reduced || elapsed == 0L) 1f else (1 - kotlin.math.exp(-elapsed / 240.0)).toFloat()
        skyBand += (state.getInt("stage") / 4f - skyBand) * blend
        skyReserve += (state.getInt("starReservePermille") / 1000f - skyReserve) * blend
        val mining = state.getBoolean("online") && state.getBoolean("working") && state.getInt("progress") > 0
        skyActivity += ((if (mining) 1f else 0f) - skyActivity) * blend
        val graphTag = sync.group("evolutionGraph")
        val research = sync.group("evolutionResearch")
        val engineering = sync.group("evolutionEngineering")
        val archive = sync.group("evolutionLegacy")
        val ceremonies = sync.group("evolutionCeremonies")
        StarLifterProfile.begin("stellar.research.layout", false).use { canvas.initialize(graphTag, state.getString("nextTechnology")) }
        canvas.refresh(state, research)
        if (previousSelection != canvas.selected) {
            previousSelection = canvas.selected
            resetDetails()
        }
        val transition = presentation.observe(state, research, ceremonies, archive, now,
            state.contains("stage") && research.contains("levels") &&
                ceremonies.getCompound("certifications").contains("1") && sync.consumeWorkspaceActivation())
        if (openArchive) {
            panel = Panel.ARCHIVE
            leftEnabled = true
            floatingPane = Pane.NAVIGATION
            openArchive = false
        }
        if (playArchiveOnLoad && archive.getBoolean("Claimed")) {
            if (transition == null) replay(archive, now)
            playArchiveOnLoad = false
        }
        StarLifterProfile.begin("stellar.research.motion.timeline", false).use { presentation.sample(now, reduced) }
        val event = presentation.current
        val show = presentation.frame
        if (directedEvent !== event) {
            directedEvent?.let { StarLifterProfile.mark(it.profileName + ".end") }
            event?.let { StarLifterProfile.mark(it.profileName + if (it.replayed) ".replay" else ".live") }
            cameraCue = 0
        }
        if (directedEvent !== event || signalGraph !== canvas.graph) {
            directedEvent = event
            signalGraph = canvas.graph
            signals = event?.let(::pathsFor).orEmpty()
        }
        if (event != null && show.camera > cameraCue) {
            cameraCue = show.camera
            directCamera(event, cameraCue)
        }
        val fog = (255 * sceneProgress).roundToInt()
        g.fill(0, 0, w, h, (fog shl 24) or 0x050914)
        if (budget.skyWidth > 0) {
            val parallax = !reduced && ResearchEffect.PARALLAX.enabled()
            val pose = canvas.camera.pose
            val launch = if (!firstOpening || closing || reduced) 1f else presented
            val mask = (if (ResearchEffect.STARS.enabled()) 1 else 0) or
                    (if (ResearchEffect.NEBULA.enabled()) 2 else 0) or (if (ResearchEffect.REFRACTION.enabled()) 4 else 0) or
                    (if (ResearchEffect.PHOTOSPHERE.enabled()) 8 else 0) or (if (ResearchEffect.RINGS.enabled()) 16 else 0)
            StarLifterProfile.begin("stellar.research.shader.background", true).use { sky.draw(g, viewport.left.roundToInt(), viewport.top.roundToInt(),
                viewport.width.roundToInt(), viewport.height.roundToInt(), budget.skyWidth, budget.skyHeight,
                preset == ResearchQuality.AUTO,
                skyPhase.toFloat(),
                if (parallax) (pose.x / (14000.0 + kotlin.math.abs(pose.x))).toFloat() else 0f,
                if (parallax) (pose.y / (14000.0 + kotlin.math.abs(pose.y))).toFloat() else 0f,
                skyBand, quality / 4f, mask,
                maxOf((1f - launch) * .72f, if (event == null) 0f else show.dim.toFloat()), state.getInt("starType").toFloat(),
                skyReserve, skyActivity) }
        } else {
            sky.close()
            fill(g, viewport, 0xff091427.toInt())
        }
        val pending = sync.pendingResearch()
        val interactive = !closing && presented > .16f
        val pointerX = if (interactive && layout.left?.contains(mx.toDouble(), my.toDouble()) != true &&
            layout.right?.contains(mx.toDouble(), my.toDouble()) != true && mapBounds?.contains(mx.toDouble(), my.toDouble()) != true)
            mx.toDouble() else -1.0
        if (mode != View.SYSTEM && (!document || paneOrigin != null || closing)) canvas.render(g, viewport, 0, 0, pointerX, my.toDouble(), now, reduced, pending,
            StellarResearchGraphRenderer.Show(event, if (event == null) null else show, signals,
                if (firstOpening && !closing && !reduced) presented.toDouble() else 1.0), budget)
        if (presented < .30f || closing) return
        val hover = if (mode == View.SYSTEM) "" else canvas.hit(pointerX, my.toDouble())?.id.orEmpty()
        if (hover != lastHover && hover.isNotEmpty() && now >= nextHover) {
            nextHover = now + 175
            StarLifterTerminalSounds.TREE_FOCUS.research(1f)
        }
        lastHover = hover
        buttons.clear()
        tooltip = null
        detailBody = null
        detailMotion.advance(now, reduced)
        val priorMap = mapBounds
        mapBounds = null
        if (mode != View.SYSTEM && (!graphTag.contains("nodes") || canvas.loading || canvas.failed)) {
            drawGraphStatus(g, viewport, reduced, now)
        }
        if (!document && !immersive) {
            drawHeader(g, w, state, now, reduced)
            drawViewTabs(g, w, state)
            drawFooter(g, w, layout.footer)
        } else if (immersive) {
            button(g, "immersive", w - 61, 5, 55, label("immersive"), marked = true) { immersive = false }
        }
        if (mode == View.SYSTEM && !document) drawSystem(g, layout.area, state, now, reduced)
        layout.left?.let { leftPanel(g, it, research, archive, ceremonies, mx, my) }
        val analysisMode = when (detailTab) {
            Details.OVERVIEW -> 1
            Details.MODIFIERS -> if (globalTraceExpanded) 7 else 3
            Details.TECHNICAL -> 0
            else -> -1
        }
        if (mode != View.SYSTEM && layout.right != null && analysisMode >= 0 && !closing) {
            val scenario = if (analysisMode == 1) forecast else Forecast.RESEARCH
            sync.researchComparison(canvas.selected, analysisMode, scenario.ordinal,
                if (scenario == Forecast.PORTFOLIO) portfolio else emptyList())
        } else sync.researchComparison("", 0)
        layout.right?.let { inspector ->
            StarLifterProfile.begin("stellar.research.details.layout", false).use {
                if (layout.floating || document) fill(g, inspector, 0xeb0a1523.toInt())
                if (mode == View.SYSTEM) moduleDetails(g, inspector, state, engineering)
                else details(g, inspector, state, engineering, pending)
            }
        }
        if (mode != View.SYSTEM && !immersive && !document && !(layout.floating && layout.right != null) &&
            layout.area.width >= 145 && layout.area.height >= 98 && h >= 160) {
            StarLifterProfile.begin("stellar.research.minimap", false).use { drawMinimap(g, layout, priorMap) }
        }
        if (event != null) StarLifterProfile.begin(event.profileName, true).use {
            drawPresentation(g, layout.area, event, show)
        }
        contextMenu?.let { drawContextMenu(g, it, w, h) }
        if (tooltip == null && hover.isNotEmpty() && !canvas.camera.dragging && presented >= .99f) {
            val node = canvas.graph.byId.getValue(hover)
            tooltip = Component.empty().append(StellarResearchCanvas.name(hover)).append("\n")
                .append(label(canvas.status(hover).key)).append("\n")
                .append(label("hover_detail", stage(node.tech.stage()), node.tech.tier(), format(canvas.cost(hover))))
        }
        if (!closing && !canvas.camera.dragging && mapDrag == null) tooltip?.let {
            val font = Minecraft.getInstance().font
            g.renderTooltip(font, font.split(it, minOf(280, (w - 28).coerceAtLeast(78))), mx, my)
        }
    }

    private fun layout(w: Int, h: Int): Layout {
        val top = if (immersive) 0 else 64
        val bottom = (h - if (immersive) 0 else 25).coerceAtLeast(top + 1)
        val floating = w < 640 || h < 204
        val showLeft = !document && !immersive && h >= 144 &&
                if (floating) floatingPane == Pane.NAVIGATION else leftEnabled
        val showRight = !immersive && h >= 160 &&
                (document || if (floating) floatingPane == Pane.INSPECTOR else rightEnabled)
        val navigation = if (floating) minOf(176, w * 46 / 100) else ((leftFraction ?: .145) * w).roundToInt()
        val inspector = when {
            document -> w - 12
            floating -> minOf(280, w * 62 / 100)
            else -> ((rightFraction ?: .225) * w).roundToInt()
        }
        val left = if (showLeft) area(6, top + 4, navigation, bottom - top - 8) else null
        val right = if (showRight) area(w - inspector - 6, top + 4, inspector, bottom - top - 8) else null
        val leftGutter = if (floating || document) 0.0 else left?.right?.plus(5) ?: 0.0
        val rightGutter = if (floating || document) w.toDouble() else right?.left?.minus(5) ?: w.toDouble()
        val fullDocument = if (document && showRight) area(6, 6, w - 12, h - 12) else right
        return Layout(ResearchArea(leftGutter, top.toDouble(), rightGutter, bottom.toDouble()), left, fullDocument, bottom, floating)
    }

    private fun animateLayout(target: Layout, width: Int, now: Long, reduced: Boolean): Layout {
        if (paneTarget != target) {
            paneOrigin = if (reduced || panelDrag != null) null else viewLayout.takeIf { paneTarget != null }
            paneTarget = target
            paneMotion.snapTo(if (paneOrigin == null) 1f else 0f)
            if (paneOrigin != null) paneMotion.blendTo(1f, now, 0, 270, SMOOTHSTEP)
        }
        val from = paneOrigin ?: return target
        val progress = paneMotion.sample(now, reduced).toDouble().coerceIn(0.0, 1.0)
        if (progress >= 1.0) {
            paneOrigin = null
            return target
        }
        fun slide(source: ResearchArea?, end: ResearchArea?, left: Boolean): ResearchArea? {
            val box = source ?: end ?: return null
            val hidden = if (left) ResearchArea(-box.width, box.top, 0.0, box.bottom)
                else ResearchArea(width.toDouble(), box.top, width + box.width, box.bottom)
            return (source ?: hidden).blend(end ?: hidden, progress)
                .takeIf { it.right > 0 && it.left < width }
        }
        return Layout(from.area.blend(target.area, progress), slide(from.left, target.left, true),
            slide(from.right, target.right, false), target.footer, target.floating)
    }

    private fun drawGraphStatus(g: GuiGraphics, bounds: ResearchArea, reduced: Boolean, now: Long) {
        if (bounds.width < 66 || bounds.height < 32) return
        val w = bounds.width.toInt().coerceAtMost(146)
        val x = bounds.cx.toInt() - w / 2
        val y = bounds.cy.toInt() - 17
        if (canvas.failed) {
            line(g, loading("graph_failed"), x, y, w, ALERT)
            button(g, "retry_graph", x, y + 13, w, loading("retry_graph")) { canvas.retry() }
        } else {
            BrandLoading.draw(g, BrandLoading.Style.DATA_SCAN, BrandLoading.Theme.ENGINEERING,
                x, y - 2, w, 25, BrandLoading.UNKNOWN, .85f, reduced, now)
            line(g, label("loading"), x, y + 24, w, MUTED)
        }
    }

    private fun drawHeader(g: GuiGraphics, w: Int, state: CompoundTag, now: Long, reduced: Boolean) {
        fill(g, area(0, 0, w, 42), 0xf00b1526.toInt())
        g.fill(0, 41, w, 42, 0xff314b66.toInt())
        val controlWidth = if (w < 380) 40 else 52
        val searchWidth = (w / 4).coerceIn(58, 205)
        val searchX = (w - searchWidth - 2 * (controlWidth + 4) - 6).coerceAtLeast(10)
        val titleX = if (searchX > 120) 32 else 9
        if (titleX > 9) StellarEngineeringArt.brand(g, UuhiIdentity.Scale.COMPACT, 18f, 14f, GOLD)
        line(g, label("workspace"), titleX, 5, searchX - titleX - 7, GOLD)
        val brand = label("brand")
        line(g, if (Minecraft.getInstance().font.width(brand) > searchX - titleX - 7)
            UuhiIdentity.wordmark(UuhiIdentity.Scale.COMPACT) else brand, titleX, 18, searchX - titleX - 7, MUTED)
        if (mouseX < searchX && mouseY < 26) tooltip = lines(label("workspace"), brand)
        val searchBounds = area(searchX, 5, searchWidth, 14)
        fill(g, searchBounds, 0xb4112032.toInt())
        g.fill(searchX, 5, searchX + 1, 19, 0xc45e9abe.toInt())
        canvas.setSearch(searchX + 5, 8, searchWidth - 9, framed = false)
        canvas.drawSearch(g, mouseX, mouseY)
        button(g, "immersive", searchX + searchWidth + 4, 5, controlWidth, label("immersive"), enabled = !closing,
            marked = immersive) { immersive = !immersive }
        button(g, "back", w - controlWidth - 6, 5, controlWidth, label("back")) { collapse() }
        if (!state.contains("research") || canvas.graph.nodes.isEmpty()) {
            line(g, label("loading"), 9, 31, w - 18, MUTED)
            return
        }
        val amount = state.getString("research").toBigInteger()
        if (state !== balanceTag) {
            if (amount != balanceTarget) {
                balanceBefore = if (balanceTag == null || reduced) amount else shownBalance(now)
                balanceTarget = amount
                balanceStarted = now
            }
            balanceTag = state
        }
        val rate = state.getString("rate").ifEmpty { "0" }.toBigInteger()
        val operating = state.getInt("operating")
        val stats = label("hud.stages", stage(state.getInt("stage")), if (operating < 0) "—" else stage(operating),
            roman(state.getInt("tier")))
        val theory = BigInteger.valueOf(state.getLong("theoretical"))
        val actual = BigInteger.valueOf(state.getLong("parallel"))
        val limit = bottleneck(state.getString("limit"))
        val shown = if (reduced) amount else shownBalance(now)
        val points = label("balance", compact(shown))
        val parallel = label("hud.parallel", compact(theory), compact(actual))
        if (w >= 590) line(g, label("rate", compact(rate)), searchX, 19, w - searchX - 8, MUTED)
        val cells = if (w >= 565) listOf(stats, points, parallel, label("hud.completion", canvas.completed, canvas.graph.nodes.size))
            else listOf(stats, points, parallel)
        val cellWidth = (w - 16) / cells.size
        for ((index, value) in cells.withIndex()) {
            line(g, value, 8 + index * cellWidth, 30, cellWidth - 5, if (index == 1) GOLD else BRIGHT)
        }
        button(g, "copy_balance", 8 + cellWidth, 27, cellWidth - 3, label("hud.copy"), quiet = true) {
            Minecraft.getInstance().keyboardHandler.clipboard = amount.toString()
        }
        if (mouseY in 25..42 || mouseX >= searchX && mouseY in 17..26) tooltip = lines(stats,
            label("balance", format(amount)), label("rate", format(rate)), label("hud.parallel", format(theory), format(actual)),
            label("capacity", format(state.getLong("parallelCap"))), label("system.bottleneck", limit),
            label("hud.completion", canvas.completed, canvas.graph.nodes.size), label("hud.copy"))
    }

    private fun drawViewTabs(g: GuiGraphics, w: Int, state: CompoundTag) {
        g.fill(0, 42, w, 63, 0xff101b29.toInt())
        val width = minOf(112, (w - 12) / 5).coerceAtLeast(1)
        for (kind in View.entries) {
            val key = kind.name.lowercase(Locale.ROOT)
            button(g, "view_$key", 6 + kind.ordinal * width, 45, width - 2, label("view.$key"), marked = mode == kind) {
                setView(kind)
            }
        }
        button(g, "current_stage", 6 + View.entries.size * width, 45, width - 2, label("view.current"),
            enabled = state.contains("stage")) {
            if (mode == View.SYSTEM) setView(View.ROUTE)
            canvas.focusStage(state.getInt("stage"))
        }
        val controlsX = 10 + 5 * width
        val extra = w - controlsX - 6
        if (extra >= 72 && mode == View.ENGINEERING) {
            val key = canvas.scope.name.lowercase(Locale.ROOT)
            button(g, "graph_scope", controlsX, 45, extra,
                label("scope.$key"), marked = canvas.scope != StellarResearchCanvas.Scope.ALL) {
                cycleScope()
            }
        } else if (extra >= 48 && mode != View.SYSTEM) {
            val filter = canvas.statusFilter
            button(g, "graph_filter", controlsX, 45, extra, label("view.filter", label(filter?.key ?: "view.filter_all")),
                marked = filter != null) { cycleFilter() }
        }
    }

    private fun setView(view: View) {
        if (view == mode) return
        val fromSystem = mode == View.SYSTEM
        if (view == View.SYSTEM) {
            val graph = canvas.graph
            val viewport = canvas.view
            previousSystemLayout = graph.nodes.asSequence().mapNotNull { node ->
                val x = canvas.screenX(node)
                val y = canvas.screenY(node)
                if (!viewport.contains(x, y)) null else
                    StellarResearchSystems.forEffect(node.tech.effect(), node.promotes) to ResearchArea(x - 15, y - 7, x + 15, y + 7)
            }.groupBy({ it.first }, { it.second }).mapValues { (_, candidates) ->
                candidates.minBy { kotlin.math.hypot(it.cx - viewport.cx, it.cy - viewport.cy) }
            }
            systemChanged = motion().nowMs()
        }
        mode = view
        document = false
        contextMenu = null
        resetDetails()
        view.projection?.let { canvas.project(it, animate = !fromSystem) }
        if (fromSystem) canvas.expandModules(systemLayout, motion().nowMs())
        presentation.cameraTaken = true
    }

    private fun cycleScope() {
        val scopes = StellarResearchCanvas.Scope.entries
        canvas.scope = scopes[(canvas.scope.ordinal + 1) % scopes.size]
    }

    private fun cycleFilter() {
        val filters = listOf(null, StellarResearchCanvas.Status.AVAILABLE, StellarResearchCanvas.Status.COMPLETE,
            StellarResearchCanvas.Status.REPEATABLE, StellarResearchCanvas.Status.STRUCTURE)
        canvas.statusFilter = filters[(filters.indexOf(canvas.statusFilter) + 1) % filters.size]
    }

    private fun bottleneck(key: String): Component = label("system.limit." + when (key) {
        "request", "input", "output", "energy", "reserve", "sequence" -> key
        else -> "waiting"
    })

    private fun drawContextMenu(g: GuiGraphics, menu: ContextMenu, w: Int, h: Int) {
        val width = minOf(192, w - 12)
        val x = menu.x.coerceIn(5, (w - width - 5).coerceAtLeast(5))
        val y = menu.y.coerceIn(45, (h - 106).coerceAtLeast(45))
        val name = StellarResearchCanvas.name(menu.id)
        surface(g, area(x - 2, y - 2, width + 4, 100))
        line(g, name, x + 4, y + 2, width - 8, GOLD)
        val actions = listOf<Pair<String, () -> Unit>>("focus" to { canvas.focus(menu.id) },
            "conditions" to { detailTab = Details.CONDITIONS }, "schematic" to { detailTab = Details.SCHEMATIC },
            "path" to { setView(View.ENGINEERING); canvas.scope = StellarResearchCanvas.Scope.PREREQUISITES },
            "copy" to { Minecraft.getInstance().keyboardHandler.clipboard = menu.id })
        for ((index, action) in actions.withIndex()) {
            val key = action.first
            button(g, "context_$key", x, y + 16 + index * 16, width, label("detail.context.$key")) {
                contextMenu = null
                rightEnabled = true
                floatingPane = Pane.INSPECTOR
                resetDetails()
                action.second()
            }
        }
    }

    private fun drawSystem(g: GuiGraphics, bounds: ResearchArea, state: CompoundTag, now: Long, reduced: Boolean) {
        if (bounds.width < 85 || bounds.height < 58) return
        val diagrams = StellarResearchSystems.diagrams
        val diagram = diagrams[diagramIndex]
        val x = bounds.left.toInt() + 6
        val y = bounds.top.toInt() + 4
        val width = bounds.width.toInt() - 12
        val labelWidth = minOf(220, width - 36).coerceAtLeast(14)
        button(g, "diagram_previous", x, y, 16, Component.literal("‹")) { chooseDiagram(-1) }
        button(g, "diagram_next", x + 18, y, labelWidth, diagram.title) { chooseDiagram(1) }
        button(g, "diagram_forward", x + labelWidth + 20, y, 16, Component.literal("›")) { chooseDiagram(1) }
        val chart = ResearchArea(bounds.left + 6, bounds.top + 25, bounds.right - 6, bounds.bottom - 22)
        systemViewport = chart
        systemCamera.advance(now, reduced)
        val t = if (reduced) 1.0 else ((now - systemChanged) / 550.0).coerceIn(0.0, 1.0)
        val boxes = StarLifterProfile.begin("stellar.research.motion.transition", false).use {
            StellarResearchSystems.boxes(diagram, chart).mapValues { (part, box) ->
                val screen = ResearchArea(
                    systemCamera.screenX(chart, box.left - chart.cx), systemCamera.screenY(chart, box.top - chart.cy),
                    systemCamera.screenX(chart, box.right - chart.cx), systemCamera.screenY(chart, box.bottom - chart.cy))
                if (t >= 1.0) screen else {
                    val start = previousSystemLayout[part] ?: area(chart.cx.toInt() - 12, chart.cy.toInt() - 6, 24, 12)
                    start.blend(screen, t * t * (3 - 2 * t))
                }
            }
        }
        systemLayout = boxes
        val available = state.getBoolean("online") && state.getBoolean("working")
        val inProgress = available && state.getInt("progress") > 0
        val completed = settlementAt >= 0 && now - settlementAt < 980
        val limit = state.getString("limit")
        scissor(g, chart) { g.drawManaged {
            val ink = ResearchInk(g)
            for ((from, to) in diagram.links) {
                val flow = StellarResearchSystems.flow(from, to)
                if (flow !in systemLayers) continue
                val a = boxes.getValue(from)
                val b = boxes.getValue(to)
                val dx = b.cx - a.cx
                val dy = b.top - a.bottom
                val blocked = moduleLimit(from, limit) || moduleLimit(to, limit)
                val actualFlow = when {
                    to == StellarResearchSystems.Module.OUTPUT || to == StellarResearchSystems.Module.RESEARCH ||
                        from == StellarResearchSystems.Module.RESEARCH -> completed
                    flow == StellarResearchSystems.Flow.MATTER && from == StellarResearchSystems.Module.INPUT ->
                        inProgress && state.getInt("inputKeys") > 0
                    flow == StellarResearchSystems.Flow.ENERGY ->
                        inProgress && state.getString("energyBuffered") != "0"
                    else -> inProgress
                }
                val color = if (blocked) ALERT else if (actualFlow) flow.color else StellarResearchGraphRenderer.alpha(flow.color, 100)
                ink.line(a.cx, a.bottom, b.cx, b.top, color, 1.2)
                ink.arrow(b.cx, b.top, dx, dy, color)
                ink.mark(a.cx, a.bottom, 2.3, color)
                if (actualFlow && !blocked && !reduced) {
                    val t = if (completed && (to == StellarResearchSystems.Module.OUTPUT ||
                            to == StellarResearchSystems.Module.RESEARCH || from == StellarResearchSystems.Module.RESEARCH))
                        (now - settlementAt) / 980.0 else (now % 1440) / 1440.0
                    ink.mark(a.cx + dx * t, a.bottom + dy * t, 2.0, CYAN)
                }
            }
        }
        for ((part, box) in boxes) {
            if (!box.overlaps(chart)) continue
            val marked = part == module || moduleLimit(part, state.getString("limit"))
            button(g, "module_${part.key}", box.left.toInt(), box.top.toInt(), box.width.toInt(), part.title,
                marked = marked, height = box.height.roundToInt().coerceAtLeast(5), clip = chart) {
                module = part
                rightEnabled = true
                floatingPane = Pane.INSPECTOR
                resetDetails()
            }
        }
        }
        val control = minOf(64, width / 6)
        line(g, label("system.bottleneck", bottleneck(state.getString("limit"))), x, bounds.bottom.toInt() - 15, width - 4 * control - 8, MUTED)
        for (flow in StellarResearchSystems.Flow.entries) {
            val key = flow.name.lowercase(Locale.ROOT)
            button(g, "flow_$key", x + width - (4 - flow.ordinal) * control, bounds.bottom.toInt() - 18,
                control - 2, label("flow.$key"), marked = flow in systemLayers) {
                systemLayers = if (flow in systemLayers) systemLayers - flow else systemLayers + flow
            }
        }
    }

    private fun chooseDiagram(direction: Int) {
        previousSystemLayout = systemLayout
        systemChanged = motion().nowMs()
        diagramIndex = Math.floorMod(diagramIndex + direction, StellarResearchSystems.diagrams.size)
        val diagram = StellarResearchSystems.diagrams[diagramIndex]
        if (diagram.rows.none { module in it }) module = diagram.rows.first().first()
        resetDetails()
    }

    private fun moduleLimit(part: StellarResearchSystems.Module, limit: String) = when (part) {
        StellarResearchSystems.Module.INPUT -> limit == "input"
        StellarResearchSystems.Module.ENERGY -> limit == "energy"
        StellarResearchSystems.Module.RESERVE -> limit == "reserve"
        StellarResearchSystems.Module.OUTPUT -> limit == "output"
        StellarResearchSystems.Module.LEDGER -> limit == "sequence"
        else -> false
    }

    private fun moduleDetails(g: GuiGraphics, bounds: ResearchArea, state: CompoundTag, engineering: CompoundTag) {
        surface(g, bounds)
        val x = bounds.left.toInt() + 6
        val w = bounds.width.toInt() - 12
        val body = area(x, bounds.top.toInt() + 24, w, bounds.height.toInt() - 30)
        line(g, module.title, x, bounds.top.toInt() + 8, w - 58, GOLD)
        button(g, "module_document", x + w - 54, bounds.top.toInt() + 5, 54,
            label(if (document) "detail.dock" else "detail.expand"), marked = document) {
            document = !document
            resetDetails()
        }
        var y = body.top.toInt() - detailsScroll
        scissor(g, body) {
            fun text(value: Component, color: Int = MUTED) { y += wrap(g, value, x, y, w, color) + 3 }
            val condition = when {
                !state.getBoolean("online") -> "offline"
                moduleLimit(module, state.getString("limit")) -> "limited"
                module == StellarResearchSystems.Module.OMEGA && state.getInt("operating") < 14 -> "locked"
                !state.getBoolean("working") || state.getInt("progress") == 0 -> "standby"
                else -> "running"
            }
            text(label("system.state.$condition"), if (condition == "limited") ALERT else CYAN)
            val image = minOf(w.toDouble(), 244.0)
            if (StellarResearchVectors.drawing(g, module.schematic, x.toDouble(), y.toDouble(), image)) y += (image * .5).toInt() + 5
            text(label("system.mechanism.${module.key}"))
            for (value in StellarResearchSystems.values(module, state)) text(value, BRIGHT)
            module.role?.let { name ->
                val roles = engineering.getList("roles", Tag.TAG_COMPOUND.toInt())
                val role = roles.filterIsInstance<CompoundTag>().firstOrNull { it.getString("role") == name }
                if (role != null) text(label("role", evolution("engineering.role.$name"), role.getInt("coverage"), role.getInt("missing")))
            }
            val related = canvas.graph.nodes.filter { StellarResearchSystems.forEffect(it.tech.effect(), it.promotes) == module }
            if (related.isNotEmpty()) text(label("detail.module_related"), GOLD)
            for (node in related) {
                if (y + 14 >= body.top && y < body.bottom) button(g, "module_tech_${node.id}", x, y, w,
                    StellarResearchCanvas.name(node.id), clip = body) {
                    setView(View.STELLAR)
                    canvas.focus(node.id)
                    detailTab = Details.TECHNICAL
                }
                y += 16
            }
        }
        finishDetails(g, body, y)
    }

    private fun shownBalance(now: Long): BigInteger {
        val elapsed = (now - balanceStarted).coerceIn(0, 350)
        return if (elapsed >= 350) balanceTarget else balanceBefore +
                (balanceTarget - balanceBefore) * BigInteger.valueOf(elapsed) / BigInteger.valueOf(350)
    }

    private fun drawFooter(g: GuiGraphics, w: Int, top: Int) {
        fill(g, area(0, top, w, 25), 0xf0091426.toInt())
        g.fill(0, top, w, top + 1, 0xff314b66.toInt())
        val small = w < 444
        val names = listOf("branches", "details", "fit", "home", "next", "path", "settings")
        val slot = if (small) minOf(36, (w - 12) / names.size - 2) else 48
        val selected = listOf(viewLayout?.left != null && panel == Panel.BRANCHES, viewLayout?.right != null,
            false, false, false, canvas.pathEnabled, panel == Panel.SETTINGS && viewLayout?.left != null)
        for ((index, key) in names.withIndex()) {
            val x = 5 + index * (slot + 2)
            if (x + slot + 2 >= w) break
            button(g, key, x, top + 5, slot, label("control.$key"), marked = selected[index]) {
                when (key) {
                    "branches" -> {
                        togglePane(Pane.NAVIGATION, panel != Panel.BRANCHES)
                        showPanel(Panel.BRANCHES)
                    }
                    "details" -> togglePane(Pane.INSPECTOR)
                    "fit" -> if (mode == View.SYSTEM) systemCamera.focus(0.0, 0.0, 1.0) else canvas.overview()
                    "home" -> { if (mode == View.SYSTEM) setView(View.STELLAR); canvas.focusResearch() }
                    "next" -> { if (mode == View.SYSTEM) setView(View.STELLAR); canvas.nextAvailable() }
                    "path" -> {
                        canvas.pathEnabled = !canvas.pathEnabled
                        (if (canvas.pathEnabled) StarLifterTerminalSounds.TREE_ROUTE
                         else StarLifterTerminalSounds.TREE_BACK).research(1f)
                    }
                    "settings" -> { togglePane(Pane.NAVIGATION, panel != Panel.SETTINGS); showPanel(Panel.SETTINGS) }
                }
            }
        }
        val x = 5 + names.size * (slot + 2)
        if (x + 40 < w) {
            button(g, "zoom_out", x, top + 5, 15, Component.literal("−")) { zoom(-1.0) }
            button(g, "zoom_in", x + 17, top + 5, 15, Component.literal("+")) { zoom(1.0) }
            val pose = canvas.camera.pose
            line(g, label("coordinates", (pose.scale * 100).roundToInt(), pose.x.roundToInt(), pose.y.roundToInt()),
                x + 36, top + 8, w - x - 38, MUTED)
        }
    }

    private fun togglePane(pane: Pane, open: Boolean = false) {
        immersive = false
        if (pane == Pane.INSPECTOR && document) {
            document = false
            resetDetails()
            return
        }
        if (viewLayout?.floating == true) {
            floatingPane = if (floatingPane == pane && !open) null else pane
        } else if (pane == Pane.NAVIGATION) leftEnabled = open || viewLayout?.left == null
        else rightEnabled = open || viewLayout?.right == null
    }

    private fun leftPanel(g: GuiGraphics, bounds: ResearchArea, research: CompoundTag, archive: CompoundTag,
                          ceremonies: CompoundTag, mx: Int, my: Int) {
        surface(g, bounds)
        val x = bounds.left.toInt() + 5
        val y = bounds.top.toInt() + 5
        val width = bounds.width.toInt() - 10
        val split = (width - 2) / 2
        for ((index, tab) in Panel.entries.take(4).withIndex()) {
            button(g, "panel_" + tab.name, x + index % 2 * (split + 2), y + index / 2 * 16, split,
                label("panel." + tab.name.lowercase(Locale.ROOT)), marked = panel == tab) { showPanel(tab) }
        }
        val content = area(x, y + 35, width, (bounds.bottom.toInt() - y - 40).coerceAtLeast(1))
        val body = ArrayList<Pair<Component, (() -> Unit)?>>()
        when (panel) {
            Panel.BRANCHES -> {
                body.add(label("all_branches") to { canvas.focusBranch(null) })
                for (branch in StellarResearchGraph.Branch.entries) {
                    val title = label("branch." + branch.name.lowercase(Locale.ROOT)).copy()
                        .withStyle { style -> style.withColor(branch.color and 0xffffff) }
                    body.add(title to { canvas.focusBranch(branch) })
                }
                body.add(evolution("engineering.title") to { returnToCertification = true; collapse() })
            }
            Panel.QUEUE -> {
                val paused = research.getBoolean("paused")
                val response = sync.response(Command.EVOLUTION_QUEUE_PAUSE)
                val toggle = if (response?.pending() == true || !sync.group("evolution").getBoolean("canManage")) null
                    else { { submit(Command.EVOLUTION_QUEUE_PAUSE, "", 0, !paused) } }
                body.add(label(if (paused) "resume_queue" else "pause_queue") to toggle)
                if (response != null) body.add(Component.translatable(StarLifterTerminal.TEXT + response.message()) to null)
                val orders = research.getList("queue", Tag.TAG_COMPOUND.toInt())
                for (item in orders) {
                    val order = item as CompoundTag
                    val id = order.getString("id")
                    body.add(label("queue_entry", StellarResearchCanvas.name(id), order.getInt("levels")) to { canvas.focus(id) })
                }
                if (orders.isEmpty()) body.add(label("queue_empty") to null)
            }
            Panel.FAVORITES -> {
                for (id in canvas.favorites) if (id in canvas.graph.byId) {
                    body.add(StellarResearchCanvas.name(id) to { canvas.focus(id) })
                }
                if (body.isEmpty()) body.add(label("favorites_empty") to null)
            }
            Panel.ARCHIVE -> {
                val certifications = ceremonies.getCompound("certifications")
                val promotions = ceremonies.getCompound("promotions")
                for (tier in 1..4) {
                    val receipt = certifications.getCompound(tier.toString())
                    if (!receipt.isEmpty) body.add(label("show.certification", roman(tier)) to {
                        presentation.replay(StellarResearchPresentation.datedEvent(receipt, true, motion().nowMs()))
                    })
                }
                for (stage in 14 downTo 1) {
                    val receipt = promotions.getCompound(stage.toString())
                    if (!receipt.isEmpty) body.add(label("show.stage_replay", stage(stage)) to {
                        presentation.replay(StellarResearchPresentation.datedEvent(receipt, false, motion().nowMs()))
                    })
                }
                if (archive.getBoolean("Claimed")) {
                    body.add(0, StellarResearchPresentation.legacy("tier." + archive.getString("Tier").lowercase(Locale.ROOT))
                        to { replay(archive, motion().nowMs()) })
                    body.add(1, StellarResearchPresentation.source(archive) to null)
                    body.add(StellarResearchPresentation.dialogue(archive) to null)
                    val grants = archive.getList("Technology", Tag.TAG_STRING.toInt())
                    for (grant in grants) {
                        val id = grant.asString
                        body.add(StellarResearchCanvas.name(id) to { canvas.focus(id) })
                    }
                } else if (body.isEmpty()) body.add(label("archive_empty") to null)
            }
            Panel.SETTINGS -> {
                val quality = ResearchQuality.current()
                body.add(label("quality", label("quality." + quality.name.lowercase(Locale.ROOT))) to { quality.cycle() })
                body.add(label("map_opacity", (mapOpacity * 100).roundToInt()) to {
                    mapOpacity = if (mapOpacity > .94f) .36f else (mapOpacity + .18f).coerceAtMost(1f)
                })
                body.add(label("volume", (ShanhaiUiClientConfig.researchVolume() * 100).roundToInt()) to
                        ShanhaiUiClientConfig::cycleResearchVolume)
                body.add(label("intensity", (ShanhaiUiClientConfig.researchMotion() * 100).roundToInt()) to
                        ShanhaiUiClientConfig::cycleResearchMotion)
                for (effect in ResearchEffect.entries) {
                    body.add(label("effect_setting", label("fx." + effect.name.lowercase(Locale.ROOT)),
                        label(if (effect.enabled()) "on" else "off")) to { effect.toggle() })
                }
            }
        }
        val font = Minecraft.getInstance().font
        val heights = body.mapIndexed { index, (title, action) ->
            when {
                panel == Panel.BRANCHES && index > 0 -> 25
                action == null -> font.split(title, width - 4).size * 10 + 4
                else -> 16
            }
        }
        leftOverflow = (heights.sum() - content.height.toInt()).coerceAtLeast(0)
        leftScroll = leftScroll.coerceIn(0, leftOverflow)
        var row = content.top.toInt() - leftScroll
        scissor(g, content) {
            for ((index, entry) in body.withIndex()) {
                val (title, action) = entry
                if (row + heights[index] > content.top && row < content.bottom) {
                    if (action == null) wrap(g, title, x + 2, row + 2, width - 4, MUTED)
                    else {
                        val branch = if (panel == Panel.BRANCHES) StellarResearchGraph.Branch.entries.getOrNull(index - 1) else null
                        if (branch == null) button(g, "left_${panel.name}_$index", x, row, width, title,
                            clip = content, action = action)
                        else {
                            val (total, done, available) = canvas.statistics(branch)
                            button(g, "left_${panel.name}_$index", x, row, width, title, marked = branch == canvas.branch,
                                clip = content, height = 23, action = action)
                            line(g, label("branch_counts", done, total, available), x + 4, row + 13, width - 6, MUTED)
                        }
                    }
                }
                row += heights[index]
            }
        }
        if (mx.toDouble() in bounds.left..bounds.right && my >= content.top && my < content.bottom && leftOverflow > 0)
            g.fill(bounds.right.toInt() - 3, content.top.toInt(), bounds.right.toInt() - 2, content.bottom.toInt(), 0x706184a8)
    }

    private fun details(g: GuiGraphics, bounds: ResearchArea, state: CompoundTag, engineering: CompoundTag, pending: String) {
        surface(g, bounds)
        val node = canvas.selection() ?: return
        val x = bounds.left.toInt() + 5
        val y = bounds.top.toInt() + 5
        val end = bounds.bottom.toInt() - 5
        val width = bounds.width.toInt() - 10
        val tech = node.technology
        val manage = state.getBoolean("canManage")
        val favorite = node.id in canvas.favorites
        val response = sync.response(Command.EVOLUTION_RESEARCH)
        val queueResponse = sync.response(Command.EVOLUTION_QUEUE)
        line(g, StellarResearchCanvas.name(node.id), x, y + 2, width - 25, canvas.graph.byId.getValue(node.id).branch.color)
        button(g, "favorite_${node.id}", x + width - 21, y, 21, Component.literal(if (favorite) "★" else "☆"), marked = favorite) {
            if (!canvas.favorites.remove(node.id)) canvas.favorites.add(node.id)
            ShanhaiUiClientConfig.researchFavorites(canvas.favorites.toList())
        }
        line(g, label(if (pending == node.id) "pending" else node.status), x, y + 16, width, if (node.maximum > 0) CYAN else MUTED)
        val host = canvas.graph.byId.getValue(node.id)
        val researchLocked = response?.pending() == true
        val queueLocked = queueResponse?.pending() == true
        val acting = manage && node.maximum > 0 && !researchLocked
        val batch = minOf(10, node.maximum)
        val block = (width - 4) / 3
        val complete = node.status == "complete"
        val nextStage = host.promotes > state.getInt("stage") && engineering.getString("prerequisite") == node.id
        val short = bounds.height < 143
        val hasQueueAction = node.queue > 0 || !complete
        val hasReceipt = response != null || queueResponse != null || sync.response(Command.EVOLUTION_PROMOTE) != null
        val footerRows = if (short) {
            (if (hasQueueAction || nextStage) 1 else 0)
        } else {
            (if (!complete) 1 else 0) + (if (hasQueueAction) 1 else 0) + (if (nextStage || hasReceipt) 1 else 0)
        }
        val actionTop = end - footerRows * 16
        val half = (width - 2) / 2
        if (!complete && short) {
            button(g, "research_1_${node.id}", x, actionTop, half, label("one"), acting) {
                submit(Command.EVOLUTION_RESEARCH, node.id, 1)
            }
        } else if (!complete) {
            button(g, "research_1_${node.id}", x, actionTop, if (tech.growth() == 0) width else block, label("one"), acting) {
                submit(Command.EVOLUTION_RESEARCH, node.id, 1)
            }
            if (tech.growth() > 0) {
                button(g, "research_batch_${node.id}", x + block + 2, actionTop, block, label("batch", batch), acting && batch > 1) {
                    submit(Command.EVOLUTION_RESEARCH, node.id, batch)
                }
                button(g, "research_max_${node.id}", x + 2 * (block + 2), actionTop, width - 2 * (block + 2),
                    label("max", compact(BigInteger.valueOf(node.maximum.toLong()))), acting) { submit(Command.EVOLUTION_RESEARCH, node.id, Int.MAX_VALUE) }
            }
        }
        val queueY = if (short || complete) actionTop else actionTop + 16
        if (node.queue > 0) {
            if (!short) button(g, "priority_${node.id}", x, queueY, half, label("priority", node.priority),
                manage && node.priority > 1 && !queueLocked) { submit(Command.EVOLUTION_QUEUE, node.id, node.queue, true) }
            button(g, "remove_${node.id}", x + half + 2, queueY, width - half - 2, label("remove", node.queue),
                manage && !queueLocked) { submit(Command.EVOLUTION_QUEUE, node.id, 0) }
        } else if (!complete) {
            button(g, "queue_one_${node.id}", if (short) x + half + 2 else x, queueY, half, label("queue"),
                manage && !queueLocked) { submit(Command.EVOLUTION_QUEUE, node.id, 1) }
            if (tech.growth() > 0 && !short) button(g, "queue_batch_${node.id}", x + half + 2, queueY, width - half - 2,
                label("queue_batch"), manage && !queueLocked) { submit(Command.EVOLUTION_QUEUE, node.id, 10) }
        }
        val lastAction = end - 14
        if (nextStage && (!short || !hasQueueAction)) {
            button(g, "promote_${node.id}", x, lastAction, width, evolution("promote"),
                manage && engineering.getBoolean("promote") && sync.response(Command.EVOLUTION_PROMOTE)?.pending() != true) {
                submit(Command.EVOLUTION_PROMOTE, node.id, 0)
            }
        } else if (!short) {
            val ack = listOfNotNull(response, queueResponse, sync.response(Command.EVOLUTION_PROMOTE)).maxByOrNull { it.since() }
            if (ack != null) line(g, Component.translatable(StarLifterTerminal.TEXT + ack.message()), x, lastAction + 2, width,
                if (ack.pending() || ack.successful()) CYAN else ALERT)
        }
        val tabWidth = width / 4
        if (short) {
            button(g, "detail_cycle", x, y + 26, width - 47,
                label("detail." + detailTab.name.lowercase(Locale.ROOT)).copy().append(" ›"), marked = true) {
                detailTab = Details.entries[(detailTab.ordinal + 1) % Details.entries.size]
                resetDetails()
            }
        } else for (tab in Details.entries) {
            val key = tab.name.lowercase(Locale.ROOT)
            button(g, "detail_$key", x + tab.ordinal % 4 * tabWidth, y + 28 + tab.ordinal / 4 * 15,
                tabWidth - 2, label("detail.$key"), marked = detailTab == tab) {
                detailTab = tab
                resetDetails()
            }
        }
        button(g, "document", if (short) x + width - 45 else x + tabWidth * 3, y + if (short) 26 else 43,
            if (short) 45 else tabWidth - 2, label(if (document) "detail.dock" else "detail.expand"),
            marked = document) { document = !document; resetDetails() }
        val bodyTop = y + if (short) 43 else 60
        val body = area(x, bodyTop, width, (actionTop - bodyTop - 3).coerceAtLeast(1))
        val font = Minecraft.getInstance().font
        var row = body.top.toInt() - detailsScroll
        scissor(g, body) {
            fun paragraph(text: Component, color: Int = BRIGHT) {
                row += wrap(g, text, x + 2, row, width - 4, color) + 3
            }
            fun material(from: Int, to: Int = from) {
                val before = StellarMaterialTier.of(from)
                val after = StellarMaterialTier.of(to)
                if (row + 18 >= body.top && row < body.bottom) {
                    val sample = com.dishanhai.gt_shanhai.common.block.DShanhaiBlocks.STAR_LIFTER_TERMINAL.get()
                    g.renderItem(before.model(sample), x + 2, row)
                    if (from != to) g.renderItem(after.model(sample), x + 22, row)
                }
                val inset = if (from != to) 44 else 24
                val title = if (from != to) Component.translatable(StarLifterTerminal.TEXT + "material.compare", before.title(), after.title())
                    else Component.translatable(StarLifterTerminal.TEXT + "material.preview", after.title())
                row += maxOf(18, wrap(g, title, x + inset, row + 3, width - inset - 3, BRIGHT) + 5)
            }
            fun link(key: String, text: Component, action: () -> Unit) {
                    if (row + 14 >= body.top && row < body.bottom) button(g, key, x, row, width, text, clip = body, action = action)
                row += 16
            }
            fun jump(id: String, key: String = id, text: Component = StellarResearchCanvas.name(id)) =
                link("technology_${node.id}_$key", text) { canvas.focus(id) }
            val description = Component.translatableWithFallback(StarLifterTerminal.TEXT + "evolution.tech_description." + node.id,
                label("description", evolution("tree.effect." + tech.effect())).string)
            val system = StellarResearchSystems.forEffect(tech.effect(), host.promotes)
            val comparison = sync.group("evolutionComparison")
            val hasComparison = comparison.getString("id") == node.id && comparison.getInt("level") == node.level
            val prediction = sync.group("evolutionPrediction")
            if (hasComparison && cachedComparison !== comparison) {
                cachedComparison = comparison
                comparedMetrics = StellarResearchComparison.metrics(comparison)
            }
            fun metric(card: StellarResearchComparison.Metric) {
                val top = row
                val color = if (card.changed) CYAN else MUTED
                val value = if (card.changed) label("compare.values", card.before, card.after) else card.before
                row += wrap(g, card.title, x + 24, row + 4, width - 29, color) + 5
                row += wrap(g, value, x + 24, row, width - 29, BRIGHT)
                card.change?.let { row += wrap(g, it, x + 24, row, width - 29, color) }
                if (top + 18 >= body.top && top < body.bottom) {
                    StellarResearchVectors.icon(g, StellarResearchComparison.icon(card.key), x + 2.0, top + 3.0, 17.0)
                }
                row += 5
            }
            fun metrics(values: List<StellarResearchComparison.Metric>) {
                values.filter { it.changed }.forEach(::metric)
                val unchanged = values.filterNot { it.changed }
                if (unchanged.isNotEmpty()) {
                    link("unchanged", label("compare.unchanged_group", unchanged.size)) { unchangedExpanded = !unchangedExpanded }
                    if (unchangedExpanded) unchanged.forEach(::metric)
                }
            }
            fun hasPrediction(scenario: Forecast): Boolean {
                val matchingPortfolio = scenario != Forecast.PORTFOLIO || prediction.getList("portfolio", Tag.TAG_STRING.toInt())
                    .map(Tag::getAsString) == portfolio
                return prediction.getString("id") == node.id && prediction.getInt("level") == node.level &&
                    prediction.getLong("revision") == state.getLong("revision") && prediction.getInt("stage") == state.getInt("operating") &&
                    prediction.getInt("scenario") == scenario.ordinal && matchingPortfolio
            }
            fun forecastReport(): StellarResearchComparison.Report {
                if (cachedPrediction !== prediction) {
                    predicted = StarLifterProfile.begin("stellar.research.prediction.layout", false).use {
                        StellarResearchComparison.prediction(prediction)
                    }
                    cachedPrediction = prediction
                }
                return requireNotNull(predicted)
            }
            fun art(drawing: String) {
                val schematic = StellarResearchVectors.schematic(node.id, drawing)
                val artWidth = if (document) minOf(width.toDouble(), body.height * 1.45) else width.toDouble()
                val artX = x + (width - artWidth) * .5
                val now = motion().nowMs()
                val elapsed = (sheetPaused ?: now - sheetStarted).coerceAtLeast(0)
                val sweep = if (reduced()) 1.0 else (elapsed / 740.0).coerceIn(0.0, 1.0)
                val exploded = sheetMotion.sample(now, reduced()).toDouble().coerceIn(0.0, 1.0)
                val drawn = StarLifterProfile.begin("stellar.research.motion.schematic", false).use {
                    StellarResearchVectors.drawing(g, schematic, artX, row.toDouble(), artWidth, body, sweep, exploded)
                }
                if (drawn) {
                    row += (artWidth * .5).roundToInt() + 6
                    val slot = (width - 4) / 3
                    button(g, "sheet_replay", x, row, slot, label("motion.replay"), !reduced(), clip = body) {
                        sheetStarted = motion().nowMs()
                        sheetPaused = null
                    }
                    button(g, "sheet_pause", x + slot + 2, row, slot, label(if (sheetPaused == null) "motion.pause" else "motion.resume"),
                        !reduced(), clip = body) {
                        val pause = sheetPaused
                        if (pause == null) sheetPaused = motion().nowMs() - sheetStarted
                        else { sheetStarted = motion().nowMs() - pause; sheetPaused = null }
                    }
                    button(g, "sheet_step", x + (slot + 2) * 2, row, width - (slot + 2) * 2,
                        label("motion.step"), !reduced(), clip = body) { sheetPaused = (elapsed / 185 * 185 + 185).coerceAtMost(740) }
                    row += 20
                    if (StellarResearchVectors.canExplode(schematic)) {
                        button(g, "sheet_explode", x, row, width,
                            label(if (sheetExploded) "motion.assembled" else "motion.exploded"), clip = body) {
                            sheetExploded = !sheetExploded
                            sheetMotion.blendTo(if (sheetExploded) 1f else 0f, motion().nowMs(), 0, 620, SMOOTHSTEP)
                        }
                        row += 20
                    }
                }
            }
            fun playTrace(section: String) {
                playingTrace = section
                traceStarted = motion().nowMs()
            }
            fun trace(data: CompoundTag, field: String, section: String = field) {
                for ((index, step) in StellarResearchComparison.trace(data, field).withIndex()) {
                    val key = "${node.id}_${section}_$index"
                    val activeStep = playingTrace == section &&
                        traceStarted?.let { !reduced() && (motion().nowMs() - it) / 260 == index.toLong() } == true
                    val title = if (activeStep) label("motion.active_step", step.title) else step.title
                    link(key, title) {
                        if (!expandedSteps.remove(key)) expandedSteps.add(key)
                    }
                    if (activeStep || key in expandedSteps) {
                        paragraph(step.text, if (step.clipped) GOLD else MUTED)
                        if (step.source in canvas.graph.byId) jump(step.source, key + "_source")
                    }
                }
            }
            when (detailTab) {
                Details.OVERVIEW -> {
                    paragraph(description, MUTED)
                    paragraph(label("detail.level", node.level, if (tech.growth() == 0) 1 else Int.MAX_VALUE), CYAN)
                    paragraph(label("hover_detail", stage(tech.stage()), tech.tier(), format(node.cost)))
                    paragraph(label("deficit", format(node.missing)), if (node.missing.signum() == 0) MUTED else ALERT)
                    link("forecast_scenario", label("detail.scenario", label("detail.forecast." + forecast.name.lowercase(Locale.ROOT)))) {
                        forecast = Forecast.entries[(forecast.ordinal + 1) % Forecast.entries.size]
                    }
                    if (forecast == Forecast.PORTFOLIO) {
                        val pinned = node.id in portfolio
                        if (pinned || portfolio.size < 8) link("forecast_pin", label(if (pinned) "detail.unpin" else "detail.pin")) {
                            portfolio = if (pinned) portfolio - node.id else portfolio + node.id
                        }
                        for (id in portfolio) jump(id, "pin_$id")
                        if (portfolio.isEmpty()) paragraph(label("detail.no_pins"), MUTED)
                    }
                    if (forecast == Forecast.RESEARCH && hasComparison) StellarResearchComparison.clippedParallel(comparison)?.let {
                        comparedMetrics.firstOrNull { card -> card.key == "parallel_before_stage_limit" }?.let(::metric)
                        paragraph(it, GOLD)
                    }
                    if (hasPrediction(forecast)) {
                        val before = prediction.getInt("beforeMaterialTier")
                        val after = prediction.getInt("afterMaterialTier")
                        if (before > 0 && after > 0 && before != after) material(before, after)
                        val report = forecastReport()
                        report.notes.forEach { paragraph(it, MUTED) }
                        metrics(report.metrics)
                        link("admission", label("compare.prediction.limits")) { admissionExpanded = !admissionExpanded }
                        if (admissionExpanded) report.limits.forEach(::metric)
                    } else if (hasComparison && (state.getInt("operating") < 0 || comparison.getBoolean("noRecipe"))) {
                        metrics(comparedMetrics)
                        StellarResearchComparison.lines(comparison).forEach { (text, emphasis) -> paragraph(text, if (emphasis) CYAN else MUTED) }
                    } else {
                        BrandLoading.skeleton(g, BrandLoading.Theme.ENGINEERING, x + 2, row, width - 4, 2,
                            .75f, reduced(), motion().nowMs())
                        row += 5
                        paragraph(label("compare.wait"), MUTED)
                    }
                }
                Details.TECHNICAL -> {
                    paragraph(label("detail.profile", canvas.branchTitle(host.branch), system.title), CYAN)
                    paragraph(label("detail.id", "STC-TECH-" + node.id.uppercase(Locale.ROOT).replace('_', '-')), MUTED)
                    material(tech.tier())
                    art(system.schematic)
                    paragraph(description)
                    paragraph(label("detail.level", node.level, if (tech.growth() == 0) 1 else Int.MAX_VALUE), CYAN)
                    paragraph(label("system.mechanism.${system.key}"))
                    paragraph(label("detail.effect.${tech.effect()}"), MUTED)
                    paragraph(label("hover_detail", stage(tech.stage()), tech.tier(), format(node.cost)))
                    for (value in StellarResearchSystems.values(system, state)) paragraph(value, MUTED)
                    if (hasComparison) {
                        StellarResearchComparison.lines(comparison).forEach { (text, emphasis) ->
                            paragraph(text, if (emphasis) CYAN else MUTED)
                        }
                        metrics(comparedMetrics)
                    } else paragraph(label("compare.wait"), MUTED)
                }
                Details.MODIFIERS -> {
                    if (hasComparison && comparison.contains("parallelTrace")) {
                        if (comparedMetrics.isNotEmpty()) metrics(comparedMetrics)
                        StellarResearchComparison.clippedParallel(comparison)?.let { paragraph(it, GOLD) }
                        paragraph(label("detail.parallel_trace"), GOLD)
                        link("trace_play", label("motion.trace")) { playTrace("parallelTrace") }
                        trace(comparison, "parallelTrace")
                        if (hasPrediction(Forecast.RESEARCH)) {
                            val report = forecastReport()
                            report.metrics.firstOrNull { it.key == "actual" }?.let(::metric)
                            report.metrics.firstOrNull { it.key == "limit" }?.let(::metric)
                            link("admission", label("compare.prediction.limits")) { admissionExpanded = !admissionExpanded }
                            if (admissionExpanded) report.limits.forEach(::metric)
                        }
                        if (!comparison.getList("effectTrace", Tag.TAG_COMPOUND.toInt()).isEmpty())
                            paragraph(label("detail.effect_trace", evolution("tree.effect.${tech.effect()}")), GOLD)
                        if (comparison.contains("traceResource")) {
                            appeng.api.stacks.AEKey.fromTagGeneric(comparison.getCompound("traceResource"))?.let {
                                paragraph(it.displayName, MUTED)
                            }
                        }
                        if (!comparison.getList("effectTrace", Tag.TAG_COMPOUND.toInt()).isEmpty())
                            link("effect_trace_play", label("motion.trace")) { playTrace("effectTrace") }
                        trace(comparison, "effectTrace")
                        link("global_trace", label("detail.global_trace")) {
                            globalTraceExpanded = !globalTraceExpanded
                            selectedPipeline = -1
                        }
                        if (globalTraceExpanded) {
                            val ledger = sync.group("evolutionModifiers")
                            val pipelines = ledger.getList("pipelines", Tag.TAG_COMPOUND.toInt())
                            if (!ledger.contains("stage") || ledger.getInt("stage") != state.getInt("operating")) {
                                paragraph(label("compare.wait"), MUTED)
                            } else for (i in pipelines.indices) {
                                val pipeline = pipelines.getCompound(i)
                                val effect = evolution("tree.effect." + pipeline.getString("effect"))
                                val resource = if (pipeline.contains("resource"))
                                    appeng.api.stacks.AEKey.fromTagGeneric(pipeline.getCompound("resource")) else null
                                val title = resource?.let { label("detail.pipeline_resource", effect, it.displayName) } ?: effect
                                link("pipeline_$i", title) { selectedPipeline = if (selectedPipeline == i) -1 else i }
                                if (selectedPipeline == i) {
                                    link("pipeline_play", label("motion.trace")) { playTrace("pipeline_$i") }
                                    trace(pipeline, "steps", "pipeline_$i")
                                }
                            }
                            val admission = sync.group("evolutionAdmission")
                            if (admission.contains("steps")) {
                                paragraph(label("detail.live_admission", format(admission.getLong("admitted")),
                                    format(admission.getLong("settled")), format(admission.getLong("unreleased"))), GOLD)
                                paragraph(label("system.bottleneck", bottleneck(admission.getString("limit"))), MUTED)
                                link("admission_play", label("motion.trace")) { playTrace("live_admission") }
                                trace(admission, "steps", "live_admission")
                            }
                        }
                        paragraph(label("detail.ledger"), GOLD)
                        val modifiers = comparison.getList("modifiers", Tag.TAG_COMPOUND.toInt()).filterIsInstance<CompoundTag>()
                        for (modifier in modifiers.sortedBy { it.getString("effect") }) {
                            val id = modifier.getString("source")
                            jump(id, "ledger_$id", label("detail.modifier", StellarResearchCanvas.name(id),
                                evolution("tree.effect." + modifier.getString("effect")), modifier.getInt("level"),
                                label(if (modifier.getBoolean("active")) "detail.stage_met" else "stage_locked")))
                        }
                    } else paragraph(label("compare.wait"), MUTED)
                }
                Details.SCHEMATIC -> {
                    paragraph(system.title, GOLD)
                    val drawing = when (tech.effect()) {
                        "speed", "transfer" -> "curvature"
                        else -> system.schematic
                    }
                    art(drawing)
                    paragraph(label("system.mechanism.${system.key}"), MUTED)
                    link("open_system", label("view.system")) {
                        module = system
                        diagramIndex = StellarResearchSystems.diagrams.indexOfFirst { it.id == system.schematic }.coerceAtLeast(0)
                        setView(View.SYSTEM)
                    }
                }
                Details.CONDITIONS -> {
                    val plan = canvas.researchPlan()
                    paragraph(label("detail.plan", plan.technologies.size, plan.stages.size, format(plan.cost)), GOLD)
                    paragraph(label("hover_detail", stage(tech.stage()), tech.tier(), format(node.cost)))
                    paragraph(label("deficit", format(node.missing)), if (node.missing.signum() == 0) MUTED else ALERT)
                    if (nextStage) {
                        paragraph(evolution("engineering.target", stage(engineering.getInt("stage")),
                            engineering.getInt("tier"), engineering.getInt("coverage")), GOLD)
                        paragraph(label("certification", label(if (engineering.getBoolean("certified")) "on" else "structure_locked"),
                            format(engineering.getString("cost").toBigInteger()), format(engineering.getLong("capacity"))), MUTED)
                        val roles = engineering.getList("roles", Tag.TAG_COMPOUND.toInt())
                        for (i in roles.indices) {
                            val role = roles.getCompound(i)
                            val amount = role.getInt("missing")
                            paragraph(label("role", evolution("engineering.role." + role.getString("role")), role.getInt("coverage"), amount),
                                if (amount > 0) ALERT else MUTED)
                        }
                    }
                    link("structure_certification", evolution("engineering.title")) { returnToCertification = true; collapse() }
                    link("trace_prerequisites", label("scope.prerequisites")) {
                        setView(View.ENGINEERING)
                        canvas.scope = StellarResearchCanvas.Scope.PREREQUISITES
                    }
                    for (gate in plan.stages) {
                        paragraph(label("route.plan_gate", stage(gate.value), roman(gate.tier), gate.coverage, format(gate.cost.toBigInteger())))
                        if (gate.prerequisite in canvas.graph.byId) jump(gate.prerequisite, "gate_${gate.value}")
                    }
                    for (id in plan.technologies) jump(id, "plan_$id")
                }
                Details.RELATED -> {
                    if (tech.prerequisites().isNotEmpty()) paragraph(label("prerequisites"), GOLD)
                    for (id in tech.prerequisites()) jump(id, "before_$id", label(
                        if (canvas.level(id) > 0) "met" else "unmet", StellarResearchCanvas.name(id)))
                    if (canvas.forward.isNotEmpty()) paragraph(label("dependents"), GOLD)
                    for (id in canvas.forward) jump(id, "after_$id")
                }
                Details.HISTORY -> {
                    paragraph(label("detail.level", node.level, if (tech.growth() == 0) 1 else Int.MAX_VALUE), GOLD)
                    val archive = sync.group("evolutionLegacy")
                    if (archive.getBoolean("Claimed")) link("history_legacy", label("detail.legacy")) { showPanel(Panel.ARCHIVE) }
                    if (node.queue > 0) paragraph(label("detail.queue", node.queue, node.priority))
                    paragraph(label("detail.history_scope"), MUTED)
                }
            }
        }
        finishDetails(g, body, row)
        if (mouseX in x until x + width && mouseY in y until y + 14 && font.width(StellarResearchCanvas.name(node.id)) > width - 25)
            tooltip = StellarResearchCanvas.name(node.id)
    }

    private fun resetDetails() {
        val now = motion().nowMs()
        detailMotion.scrollTo(0.0, now, true)
        sheetStarted = now
        sheetPaused = null
        sheetExploded = false
        sheetMotion.snapTo(0f)
        traceStarted = null
        playingTrace = ""
    }

    private fun finishDetails(g: GuiGraphics, body: ResearchArea, lastRow: Int) {
        detailBody = body
        detailPosition.resize(body.height, (lastRow + detailsScroll - body.top).coerceAtLeast(0.0))
        if (detailPosition.maxOffset() <= 0) return
        val height = body.height.toInt()
        val top = body.top.toInt() + detailPosition.thumbTop(height)
        val x = body.right.toInt() + 1
        g.fill(x, body.top.toInt(), x + 2, body.bottom.toInt(), 0x263f7b9d)
        g.fill(x, top, x + 2, top + detailPosition.thumbHeight(height), CYAN)
    }

    private fun drawMinimap(g: GuiGraphics, layout: Layout, prior: ResearchArea?) {
        val compactWidth = (layout.area.width * .16).roundToInt().coerceIn(52, 104)
        val corner = area(layout.area.right.toInt() - compactWidth - 6,
            layout.area.bottom.toInt() - minOf(compactWidth * 2 / 3, (layout.area.height * .28).toInt()) - 6,
            compactWidth, minOf(compactWidth * 2 / 3, (layout.area.height * .28).toInt()))
        val expand = largeMap || mapHovered && (mapDrag != null || prior?.contains(mouseX.toDouble(), mouseY.toDouble()) == true) ||
                corner.contains(mouseX.toDouble(), mouseY.toDouble())
        val width = when {
            largeMap -> minOf(290, (layout.area.width * .55).toInt())
            expand -> minOf(compactWidth * 2, (layout.area.width * .40).toInt())
            else -> compactWidth
        }
        val height = minOf(width * 2 / 3, (layout.area.height * if (largeMap) .52 else .28).toInt())
        val bounds = area(layout.area.right.toInt() - width - 6, layout.area.bottom.toInt() - height - 6, width, height)
        mapBounds = bounds
        val hovered = bounds.contains(mouseX.toDouble(), mouseY.toDouble())
        mapHovered = expand
        if (!largeMap && !hovered && mapDrag == null && canvas.camera.dragging) {
            mapBounds = null
            return
        }
        fill(g, bounds, StellarResearchGraphRenderer.alpha(0x0a1728, ((if (hovered || largeMap) 245 else 164) * mapOpacity).roundToInt()))
        val graph = canvas.graph
        mapScale = minOf((bounds.width - 10) / graph.bounds.width, (bounds.height - 10) / graph.bounds.height)
        if (mapGraph !== graph || dotScale != mapScale) {
            mapGraph = graph
            dotScale = mapScale
            val dots = linkedMapOf<Pair<Int, Int>, MapDot>()
            for (node in graph.nodes) {
                val x = ((node.x - graph.bounds.cx) * mapScale).roundToInt()
                val y = ((node.y - graph.bounds.cy) * mapScale).roundToInt()
                val key = x / 2 to y / 2
                if (key !in dots || node.promotes > 0) dots[key] = MapDot(x, y, node)
            }
            mapDots = dots.values.toList()
        }
        val cx = bounds.cx.roundToInt()
        val cy = bounds.cy.roundToInt()
        scissor(g, bounds) {
            g.drawManaged {
                for ((x, y, node) in mapDots) {
                    val color = when {
                        node.promotes == 14 -> GOLD
                        canvas.level(node.id) > 0 -> node.branch.color
                        canvas.status(node.id).available -> 0xfff9f5d0.toInt()
                        else -> StellarResearchGraphRenderer.alpha(node.branch.color, 103)
                    }
                    g.fill(cx + x - 1, cy + y - 1, cx + x + 1, cy + y + 1, color)
                }
                val actual = mapWorld(bounds, canvas.camera.visible(canvas.view))
                g.fill(actual.left.toInt(), actual.top.toInt(), actual.right.toInt(), actual.bottom.toInt(), 0x247ccbed)
                g.renderOutline(actual.left.toInt(), actual.top.toInt(), actual.width.roundToInt().coerceAtLeast(1),
                    actual.height.roundToInt().coerceAtLeast(1), CYAN)
                canvas.graph.byId[canvas.selected]?.let { node ->
                    val px = cx + ((node.x - graph.bounds.cx) * mapScale).roundToInt()
                    val py = cy + ((node.y - graph.bounds.cy) * mapScale).roundToInt()
                    g.renderOutline(px - 3, py - 3, 7, 7, GOLD)
                }
                graph.landmark(canvas.activeStage)?.let { node ->
                    val px = cx + ((node.x - graph.bounds.cx) * mapScale).roundToInt()
                    val py = cy + ((node.y - graph.bounds.cy) * mapScale).roundToInt()
                    g.renderOutline(px - 4, py - 4, 9, 9, CYAN)
                }
            }
        }
        if (bounds.contains(mouseX.toDouble(), mouseY.toDouble())) {
            val dot = mapDots.minByOrNull { (cx + it.x - mouseX) * (cx + it.x - mouseX) + (cy + it.y - mouseY) * (cy + it.y - mouseY) }
            tooltip = if (dot != null && kotlin.math.abs(cx + dot.x - mouseX) <= 6 && kotlin.math.abs(cy + dot.y - mouseY) <= 6)
                lines(StellarResearchCanvas.name(dot.node.id), canvas.branchTitle(dot.node.branch), label("minimap")) else label("minimap")
        }
    }

    private fun mapWorld(bounds: ResearchArea, world: ResearchArea): ResearchArea {
        val graph = canvas.graph.bounds
        return ResearchArea(bounds.cx + (world.left - graph.cx) * mapScale, bounds.cy + (world.top - graph.cy) * mapScale,
            bounds.cx + (world.right - graph.cx) * mapScale, bounds.cy + (world.bottom - graph.cy) * mapScale)
    }

    private fun drawPresentation(g: GuiGraphics, bounds: ResearchArea, event: StellarResearchPresentation.Event,
                                 frame: StellarResearchPresentation.Frame) {
        val type = event.kind
        val beat = frame.beat
        val legacy = event.legacy
        val source = legacy?.getString("Source")?.substringAfter(':')
        val color = when (source) {
            "dishanhai_fumo" -> 0xffc9a8ff.toInt()
            "beibeipuo_fumo" -> 0xff84d9fa.toInt()
            "dgyjh02804_fumo" -> 0xffffa7bf.toInt()
            "villager" -> 0xffadd58c.toInt()
            else -> when (event.tier) {
                1 -> 0xff91afc9.toInt()
                2 -> CYAN
                3 -> 0xffbbadff.toInt()
                else -> GOLD
            }
        }
        fun at(whenBeat: StellarResearchPresentation.Beat) = beat == whenBeat
        val scan = at(StellarResearchPresentation.Beat.VERIFY)
        val revealing = at(StellarResearchPresentation.Beat.REVEAL)
        val result = beat >= StellarResearchPresentation.Beat.RESULT
        val dialogue = at(StellarResearchPresentation.Beat.DIALOGUE)
        val singularity = type == StellarResearchPresentation.Kind.OMEGA || type == StellarResearchPresentation.Kind.ASCENSION
        val title = when (type) {
            StellarResearchPresentation.Kind.UNLOCK -> label("show.unlocked", format(event.count))
            StellarResearchPresentation.Kind.PROMOTION -> label("promotion", stage(event.stage),
                roman(event.tier))
            StellarResearchPresentation.Kind.OMEGA -> label("omega")
            StellarResearchPresentation.Kind.CERTIFICATION -> label("show.certification", roman(event.tier))
            else -> StellarResearchPresentation.legacy("tier." + legacy!!.getString("Tier").lowercase(Locale.ROOT))
        }
        val capacity = BigInteger.valueOf(event.previousCap).let {
            it + (BigInteger.valueOf(event.capacity) - it) * BigInteger.valueOf(frame.capacity) / BigInteger.valueOf(1000)
        }
        val body = buildList<Pair<Component, Int>> {
            if (legacy != null) {
                add(StellarResearchPresentation.source(legacy) to color)
                if (dialogue) {
                    add(StellarResearchPresentation.dialogue(legacy) to BRIGHT)
                    if (type == StellarResearchPresentation.Kind.ASCENSION) add(label("capacity", format(event.capacity)) to CYAN)
                } else if (result) {
                    if (type == StellarResearchPresentation.Kind.ASCENSION)
                        add(StellarResearchPresentation.legacy("advancement.ascension") to GOLD)
                    add(label("show.grant", format(event.count), format(event.points)) to BRIGHT)
                    add(label("capacity", format(capacity)) to CYAN)
                } else if (type == StellarResearchPresentation.Kind.ASCENSION && frame.stageReveal >= 0 && !revealing) {
                    add(label("show.stage_rebuilt", stage(frame.stageReveal)) to BRIGHT)
                } else {
                    val message = when {
                        scan -> "show.decode"
                        revealing && singularity -> "show.singularity"
                        revealing -> "show.grant"
                        at(StellarResearchPresentation.Beat.CONVERGE) -> "show.inject"
                        else -> "show.signal"
                    }
                    add(label(message, format(event.count), format(event.points)) to BRIGHT)
                    if (revealing && singularity) add(label("capacity", format(capacity)) to CYAN)
                    if (event.ids.isNotEmpty() && !singularity && !scan)
                        add(label("show.targets", names(event.ids)) to MUTED)
                }
            } else if (type == StellarResearchPresentation.Kind.UNLOCK) {
                add(label(if (result || revealing) "show.targets" else "show.charging", names(event.ids)) to BRIGHT)
                if (result || revealing) add(label("show.paid", format(event.points)) to CYAN)
            } else {
                val receipt = event.receipt ?: return@buildList
                val certification = type == StellarResearchPresentation.Kind.CERTIFICATION
                val operating = if (certification) receipt.getInt("operating") else event.stage
                val role = event.roles?.takeIf { scan && frame.role in it.indices }?.getCompound(frame.role)
                when {
                    role != null -> {
                        val counts = role.getIntArray("counts")
                        add(label("show.certifying", evolution("engineering.role." + role.getString("role")),
                            roman(event.tier), role.getInt("qualified"), role.getInt("needed")) to BRIGHT)
                        add(label("show.distribution", counts[0], counts[1], counts[2], counts[3]) to CYAN)
                    }
                    certification -> {
                        val counts = event.roles.orEmpty().sumOf { (it as CompoundTag).getIntArray("counts").sum() }
                        add(label("show.certificate", roman(event.tier), counts, receipt.getInt("coverage")) to color)
                        val prerequisite = receipt.getString("prerequisite")
                        if (prerequisite.isNotEmpty()) add(label("show.gate", stage(receipt.getInt("gate")),
                            StellarResearchCanvas.name(prerequisite), format(event.points)) to BRIGHT)
                    }
                    !result && !revealing && !scan && at(StellarResearchPresentation.Beat.CONVERGE) ->
                        add(label(if (type == StellarResearchPresentation.Kind.OMEGA) "show.singularity" else "show.routing",
                            format(event.points)) to GOLD)
                    result || revealing -> {
                        add(label("capacity", format(capacity)) to CYAN)
                        val types = receipt.getList("stars", Tag.TAG_STRING.toInt())
                        add(label("show.operations", label("show.depth", roman(event.tier)), receipt.getInt("connections")) to BRIGHT)
                        if (types.isNotEmpty()) {
                            val stars = joined(types.map { evolution("network.type." + it.asString) })
                            add(label("show.types", stars) to BRIGHT)
                        }
                        if (type == StellarResearchPresentation.Kind.OMEGA) add(label("show.repeat") to GOLD)
                    }
                    else -> add(label("promotion_scan") to BRIGHT)
                }
                if (!certification && at(StellarResearchPresentation.Beat.CONVERGE)) add(label("show.paid", format(event.points)) to CYAN)
                if (result || certification && !scan) add(label("show.context", stage(event.stage), stage(operating)) to MUTED)
            }
        }
        if (frame.progress < .99 && ResearchEffect.RIPPLE.enabled()) drawCeremonyGeometry(g, bounds, event, frame, color)
        if (singularity && frame.wave >= 0 && ResearchEffect.RIPPLE.enabled()) {
            val core = canvas.graph.omega
            val x = core?.let { canvas.camera.screenX(canvas.view, it.x) } ?: bounds.cx
            val y = core?.let { canvas.camera.screenY(canvas.view, it.y) } ?: bounds.cy
            scissor(g, bounds) {
                g.drawManaged {
                    val ink = ResearchInk(g)
                    val radius = 14 + bounds.width * .69 * frame.wave
                    val opacity = 1 - frame.wave
                    ink.outline(StellarResearchGraphRenderer.CIRCLE, x, y, radius,
                        StellarResearchGraphRenderer.alpha(color, (140 * opacity).toInt()), 1.7)
                    ink.outline(StellarResearchGraphRenderer.CIRCLE, x, y, radius * .73,
                        StellarResearchGraphRenderer.alpha(GOLD, (108 * opacity).toInt()), 1.0, radius * .08, 24)
                }
            }
        }
        val font = Minecraft.getInstance().font
        val compact = bounds.height < 125
        val w = minOf(bounds.width.toInt() - 8, if (dialogue) 350 else 315).coerceAtLeast(82)
        val x = bounds.cx.toInt() - w / 2
        val y = bounds.top.toInt() + 5
        val hasPortrait = legacy != null && w > 115
        val inset = if (hasPortrait) 28 else 0
        val width = w - 13 - inset
        val bodyHeight = body.sumOf { (message, _) -> font.split(message, width).size * 10 + 2 }
        val showStages = type == StellarResearchPresentation.Kind.ASCENSION && frame.stageReveal != -1 && !compact
        val meter = if (showStages) 13 else 5
        val h = minOf(bodyHeight + 19 + meter, (bounds.height - 9).toInt()).coerceAtLeast(22)
        val card = area(x, y, w, h)
        surface(g, card)
        g.fill(x + 1, y + 2, x + 3, y + h - 1, color)
        line(g, if (event.replayed) label("show.replaying", title) else title, x + 7, y + 6, w - 62, color)
        scissor(g, ResearchArea(card.left, card.top + 19, card.right, card.bottom - meter)) {
            if (hasPortrait) portrait(g, legacy!!, source.orEmpty(), x + 6, y + 21, color)
            var row = y + 20
            for ((message, tint) in body) row += wrap(g, message, x + 7 + inset, row, width, tint) + 2
        }
        if (showStages) {
            val stride = (w - 14) / 15.0
            for (index in 0..14) {
                val a = (x + 7 + stride * index).roundToInt()
                val b = (x + 7 + stride * (index + 1)).roundToInt() - 1
                g.fill(a, y + h - 10, b, y + h - 5, if (index <= frame.stageReveal) color else 0xff304461.toInt())
            }
        } else if (scan && event.roles != null) {
            val stride = (w - 14) / event.roles.size.coerceAtLeast(1).toDouble()
            for (index in event.roles.indices) {
                val a = (x + 7 + stride * index).roundToInt()
                val b = (x + 7 + stride * (index + 1)).roundToInt() - 1
                g.fill(a, y + h - 4, b, y + h - 2, if (index <= frame.role) color else 0xff304461.toInt())
            }
        }
        button(g, "skip", x + w - 51, y + 3, 47, label("skip")) { skipPresentation() }
    }

    private fun drawCeremonyGeometry(g: GuiGraphics, bounds: ResearchArea, event: StellarResearchPresentation.Event,
                                     frame: StellarResearchPresentation.Frame, color: Int) {
        val singular = event.kind == StellarResearchPresentation.Kind.OMEGA || event.kind == StellarResearchPresentation.Kind.ASCENSION
        val certification = event.kind == StellarResearchPresentation.Kind.CERTIFICATION
        if (!singular && !certification && event.kind != StellarResearchPresentation.Kind.PROMOTION) return
        val radius = minOf(bounds.width, bounds.height) * if (singular) .32 else .29
        val x = bounds.cx
        val y = bounds.cy + radius * .12
        val rings = if (singular) 4 else event.tier
        val progress = frame.progress
        scissor(g, bounds) {
            g.drawManaged {
                val ink = ResearchInk(g)
                for (ring in 0 until rings) {
                    val reveal = (progress * (rings + 2) - ring).coerceIn(0.0, 1.0)
                    val r = radius * (1 - ring * .16)
                    val angle = (ring * .46 + progress * (1 + ring * .45)) * if (ring % 2 == 0) 1 else -1
                    val tint = StellarResearchGraphRenderer.alpha(color, (55 + 110 * frame.charge + ring * 13).toInt())
                    val points = if (singular || ring == 1) StellarResearchGraphRenderer.CIRCLE else
                        if (ring == 2) StellarResearchGraphRenderer.HEX else StellarResearchGraphRenderer.OCTAGON
                    val steps = points.size / 2
                    ink.outline(points, x, y, r, tint, if (ring == 0) 1.25 else .75, angle, (steps * reveal).toInt())
                    if (ring > 0 && reveal >= 1.0) {
                        val dx = kotlin.math.cos(angle) * r
                        val dy = kotlin.math.sin(angle) * r
                        ink.line(x - dx, y - dy, x + dx, y + dy, StellarResearchGraphRenderer.alpha(color, 66), .65)
                    }
                }
                if (certification && frame.beat == StellarResearchPresentation.Beat.VERIFY) {
                    val scan = y + radius * (frame.fraction * 2 - 1)
                    val half = radius * kotlin.math.sqrt((1 - ((scan - y) / radius) * ((scan - y) / radius)).coerceAtLeast(0.0))
                    ink.line(x - half, scan, x + half, scan, color, 1.15)
                }
                if (singular && frame.beat >= StellarResearchPresentation.Beat.REVEAL) {
                    val draw = if (frame.beat == StellarResearchPresentation.Beat.REVEAL) frame.fraction else 1.0
                    val glyph = OMEGA_PATH
                    val size = radius * .43
                    for (i in 0 until ((glyph.size / 2 - 1) * draw).toInt()) {
                        val a = i * 2
                        ink.line(x + glyph[a] * size, y + glyph[a + 1] * size,
                            x + glyph[a + 2] * size, y + glyph[a + 3] * size, GOLD, 1.8)
                    }
                }
            }
        }
    }

    private fun names(ids: Set<String>): Component {
        val names = joined(ids.take(2).map(StellarResearchCanvas::name))
        return if (ids.size > 2) label("show.more", names, ids.size - 2) else names
    }

    private fun joined(values: List<Component>): Component {
        val first = values.firstOrNull() ?: return Component.empty()
        return values.drop(1).fold(first) { text, value -> label("show.join", text, value) }
    }

    private fun portrait(g: GuiGraphics, legacy: CompoundTag, source: String, x: Int, y: Int, color: Int) {
        g.fill(x, y, x + 23, y + 23, StellarResearchGraphRenderer.alpha(color, 40))
        g.renderOutline(x, y, 23, 23, StellarResearchGraphRenderer.alpha(color, 190))
        if (source == "villager") {
            g.fill(x + 6, y + 3, x + 17, y + 19, 0xff977554.toInt())
            g.fill(x + 7, y + 8, x + 16, y + 10, 0xff4b3528.toInt())
            g.fill(x + 7, y + 10, x + 10, y + 12, color)
            g.fill(x + 13, y + 10, x + 16, y + 12, color)
            g.fill(x + 10, y + 10, x + 13, y + 16, 0xffba8d67.toInt())
        } else {
            val icon = BuiltInRegistries.ITEM.get(ResourceLocation(legacy.getString("Source")))
            g.renderItem(ItemStack(icon), x + 3, y + 3)
        }
    }


    fun press(x: Double, y: Double, button: Int) {
        if (closing) return
        if (presented < .30f) {
            opening.snapTo(1f)
            stopEntranceSound()
        }
        if (button == 1 && mapBounds?.contains(x, y) == true) {
            largeMap = !largeMap
            return
        }
        if (button == 0) {
            val hit = buttons.lastOrNull {
                it.area.contains(x, y) && (!covered(x, y) || !it.id.startsWith("module_") || it.id == "module_document" ||
                    it.id.startsWith("module_tech_"))
            }
            if (contextMenu != null && hit?.id?.startsWith("context_") != true) {
                contextMenu = null
                return
            }
            if (hit != null) {
                if (hit.active) {
                    pressed = hit.id
                    focused = hit.id
                    canvas.close()
                } else if (hit.id.startsWith("research_") || hit.id.startsWith("promote")) {
                    StarLifterTerminalSounds.TREE_GATE.research(1f)
                }
                return
            }
            val panes = viewLayout
            if (!document && panes != null && !panes.floating && y in panes.area.top..<panes.area.bottom) {
                val left = panes.left
                val right = panes.right
                if (left != null && kotlin.math.abs(left.right - x) <= 4) {
                    panelDrag = PanelDrag(true, leftFraction)
                    return
                }
                if (right != null && kotlin.math.abs(right.left - x) <= 4) {
                    panelDrag = PanelDrag(false, rightFraction)
                    return
                }
            }
            val map = mapBounds
            if (map != null && map.contains(x, y)) {
                presentation.cameraTaken = true
                mapDrag = canvas.camera.pose
                val frame = mapWorld(map, canvas.camera.visible(canvas.view))
                mapOffsetX = if (frame.contains(x, y)) x - frame.cx else 0.0
                mapOffsetY = if (frame.contains(x, y)) y - frame.cy else 0.0
                moveMap(map, x, y)
                return
            }
        }
        if (covered(x, y)) return
        if (mode == View.SYSTEM && y >= (viewLayout?.area?.top ?: 64.0)) {
            if ((button == 0 || button == 2) && systemViewport?.contains(x, y) == true) {
                systemCamera.begin(motion().nowMs())
                systemChanged = 0
            }
            return
        }
        presentation.cameraTaken = true
        val selected = canvas.selected
        if (button == 1 && mode != View.SYSTEM) {
            val node = canvas.hit(x, y)
            contextMenu = node?.let { ContextMenu(it.id, x.roundToInt(), y.roundToInt()) }
        }
        canvas.click(x, y, button)
        if (canvas.selected != selected) selectedCue()
    }

    fun drag(x: Double, y: Double, button: Int, dx: Double, dy: Double) {
        if (closing || pressed != null) return
        val resized = panelDrag
        if (button == 0 && resized != null) {
            val width = Minecraft.getInstance().window.guiScaledWidth.toDouble()
            if (resized.left) leftFraction = ((x - 6) / width).coerceIn(.12, .17)
            else rightFraction = ((width - 6 - x) / width).coerceIn(.20, .26)
            return
        }
        if (systemCamera.dragging) systemCamera.drag(dx, dy, motion().nowMs())
        else if (button == 0 && mapDrag != null) mapBounds?.let { moveMap(it, x, y) }
        else canvas.drag(button, dx, dy)
    }

    fun release(x: Double, y: Double, button: Int) {
        if (closing) return
        if (systemCamera.dragging) {
            systemCamera.release(motion().nowMs(), reduced())
            return
        }
        if (button == 0 && panelDrag != null) {
            panelDrag = null
            return
        }
        if (button == 0 && mapDrag != null) {
            mapDrag = null
            return
        }
        val id = pressed
        if (button == 0 && id != null) {
            pressed = null
            buttons.lastOrNull { it.id == id && it.active && it.area.contains(x, y) }?.let {
                activate(it)
            }
            return
        }
        val selection = canvas.selected
        canvas.release(if (covered(x, y)) -1.0 else x, y, button)
        if (canvas.selected != selection) selectedCue()
    }

    fun scroll(x: Double, y: Double, delta: Double) {
        if (closing) return
        val info = viewLayout
        if (info?.right?.contains(x, y) == true) {
            if (detailBody?.contains(x, y) == true) detailMotion.scrollBy(-delta * 30, motion().nowMs(), reduced())
        } else if (info?.left?.contains(x, y) == true) {
            leftScroll = (leftScroll - (delta * 27).roundToInt()).coerceIn(0, leftOverflow)
        } else {
            presentation.cameraTaken = true
            if (mapBounds?.contains(x, y) == true) zoom(delta)
            else if (mode != View.SYSTEM) {
                if (canvas.wheel(x, y, delta)) zoomCue(delta)
            } else systemViewport?.takeIf { it.contains(x, y) }?.let {
                systemChanged = 0
                systemCamera.zoom(it, x, y, delta, reduced())
            }
        }
    }

    fun key(key: Int, scan: Int, modifiers: Int) {
        if (closing) return
        if (key in GLFW.GLFW_KEY_RIGHT..GLFW.GLFW_KEY_UP || key == GLFW.GLFW_KEY_HOME ||
            key == GLFW.GLFW_KEY_N || key == GLFW.GLFW_KEY_EQUAL || key == GLFW.GLFW_KEY_MINUS ||
            key == GLFW.GLFW_KEY_KP_ADD || key == GLFW.GLFW_KEY_KP_SUBTRACT) presentation.cameraTaken = true
        if (canvas.key(key, scan, modifiers)) return
        when (key) {
            GLFW.GLFW_KEY_ESCAPE -> {
                val map = mapDrag
                val resizing = panelDrag
                if (contextMenu != null) {
                    contextMenu = null
                    StarLifterTerminalSounds.TREE_BACK.research(1f)
                } else if (systemCamera.cancel()) return
                else if (resizing != null) {
                    if (resizing.left) leftFraction = resizing.original else rightFraction = resizing.original
                    panelDrag = null
                } else if (map != null) {
                    canvas.camera.restore(map)
                    mapDrag = null
                } else if (skipPresentation()) return
                else if (document) {
                    document = false
                    resetDetails()
                    StarLifterTerminalSounds.TREE_BACK.research(1f)
                } else if (viewLayout?.floating == true && floatingPane != null) {
                    floatingPane = null
                } else if (immersive) immersive = false
                else collapse()
            }
            GLFW.GLFW_KEY_TAB -> {
                val controls = buttons.filter(Button::active)
                if (controls.isEmpty()) return
                val index = controls.indexOfFirst { it.id == focused }
                val direction = if (modifiers and GLFW.GLFW_MOD_SHIFT != 0) -1 else 1
                val next = if (index < 0 && direction < 0) controls.last() else controls[Math.floorMod(index + direction, controls.size)]
                focused = next.id
                StarLifterTerminalSounds.TREE_FOCUS.research(1f)
                Minecraft.getInstance().narrator.sayNow(next.text)
            }
            GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_SPACE -> {
                if (presented < .99f) {
                    opening.snapTo(1f)
                    stopEntranceSound()
                } else buttons.firstOrNull { it.id == focused && it.active }?.let(::activate)
            }
            GLFW.GLFW_KEY_LEFT -> canvas.navigate(-1, 0)
            GLFW.GLFW_KEY_RIGHT -> canvas.navigate(1, 0)
            GLFW.GLFW_KEY_UP -> canvas.navigate(0, -1)
            GLFW.GLFW_KEY_DOWN -> canvas.navigate(0, 1)
            GLFW.GLFW_KEY_EQUAL, GLFW.GLFW_KEY_KP_ADD -> zoom(1.0)
            GLFW.GLFW_KEY_MINUS, GLFW.GLFW_KEY_KP_SUBTRACT -> zoom(-1.0)
            GLFW.GLFW_KEY_HOME -> {
                if (mode == View.SYSTEM) systemCamera.focus(0.0, 0.0, 1.0)
                else if (modifiers and GLFW.GLFW_MOD_SHIFT != 0) canvas.focusResearch() else canvas.overview()
                StarLifterTerminalSounds.TREE_CENTER.research(1f)
            }
            GLFW.GLFW_KEY_PAGE_UP, GLFW.GLFW_KEY_PAGE_DOWN -> detailBody?.let {
                detailMotion.scrollBy(if (key == GLFW.GLFW_KEY_PAGE_UP) -it.height else it.height, motion().nowMs(), reduced())
            }
            GLFW.GLFW_KEY_N -> canvas.nextAvailable()
            GLFW.GLFW_KEY_F -> canvas.focusSearch()
            GLFW.GLFW_KEY_G -> setView(View.entries[(mode.ordinal + 1) % View.entries.size])
            GLFW.GLFW_KEY_D -> if (mode == View.ENGINEERING) cycleScope()
            GLFW.GLFW_KEY_S -> cycleFilter()
            GLFW.GLFW_KEY_I -> immersive = !immersive
        }
    }

    fun typed(code: Char, modifiers: Int) { if (!closing) canvas.typed(code, modifiers) }

    fun pointer(x: Int, y: Int) {
        mouseX = x
        mouseY = y
    }

    private fun covered(x: Double, y: Double) = viewLayout?.left?.contains(x, y) == true ||
            viewLayout?.right?.contains(x, y) == true

    private fun stopPointer() {
        panelDrag = null
        contextMenu = null
        mapDrag?.let(canvas.camera::restore)
        mapDrag = null
        canvas.camera.cancel()
        systemCamera.cancel()
        pressed = null
    }

    private fun moveMap(bounds: ResearchArea, x: Double, y: Double) {
        val graph = canvas.graph.bounds
        val sx = (x - mapOffsetX - bounds.cx) / mapScale + graph.cx
        val sy = (y - mapOffsetY - bounds.cy) / mapScale + graph.cy
        canvas.camera.focus(sx.coerceIn(graph.left, graph.right), sy.coerceIn(graph.top, graph.bottom),
            canvas.camera.pose.scale, true)
    }

    private fun replay(archive: CompoundTag, now: Long) { presentation.replay(archive, now) }

    private fun skipPresentation(): Boolean {
        val event = presentation.current ?: return false
        if (!presentation.cameraTaken && cameraCue > 0) canvas.camera.restore(canvas.camera.pose)
        StarLifterProfile.mark(event.profileName + ".skip")
        return presentation.skip()
    }

    private fun pathsFor(event: StellarResearchPresentation.Event): Set<String> = buildSet {
        addAll(event.ids)
        if (event.kind == StellarResearchPresentation.Kind.UNLOCK) {
            event.ids.forEach { addAll(canvas.graph.children[it].orEmpty()) }
        } else if (event.kind == StellarResearchPresentation.Kind.PROMOTION) {
            event.ids.forEach { id ->
                addAll(canvas.graph.ancestry(id))
                addAll(canvas.graph.children[id].orEmpty())
            }
        } else if (event.kind == StellarResearchPresentation.Kind.OMEGA) {
            canvas.graph.omega?.let { addAll(canvas.graph.ancestry(it.id)) }
            for (branch in StellarResearchGraph.Branch.entries.drop(1)) {
                canvas.graph.nodes.lastOrNull { it.branch == branch && it.tech.growth() == 0 }?.let {
                    addAll(canvas.graph.ancestry(it.id))
                }
            }
        }
    }

    private fun directCamera(event: StellarResearchPresentation.Event, cue: Int) {
        if (reduced() || presentation.cameraTaken || canvas.camera.dragging || mapDrag != null || document || mode == View.SYSTEM) return
        if (cue == 2) { canvas.camera.fit(canvas.view, canvas.graph.bounds); return }
        when (event.kind) {
            StellarResearchPresentation.Kind.ASCENSION -> canvas.camera.fit(canvas.view, canvas.graph.bounds)
            StellarResearchPresentation.Kind.PROMOTION -> event.ids.firstOrNull()?.takeIf(String::isNotEmpty)?.let(canvas::focus)
            StellarResearchPresentation.Kind.OMEGA -> if (cue == 1) canvas.camera.fit(canvas.view, canvas.graph.bounds)
                else canvas.graph.omega?.let { canvas.focus(it.id) } ?: Unit
            StellarResearchPresentation.Kind.ADVANCED -> {
                val region = event.ids.mapNotNull { canvas.graph.byId[it]?.bounds }.reduceOrNull(ResearchArea::union)
                if (region != null) canvas.camera.fit(canvas.view, region.expand(55.0))
            }
            else -> Unit
        }
    }

    private fun showPanel(value: Panel) {
        if (value != panel) {
            panel = value
            leftScroll = 0
        }
    }

    private fun submit(command: Command, id: String, number: Int, priority: Boolean = false) {
        if (sync.submit(command, priority, id, number, 0)) {
            StarLifterTerminalSounds.TREE_SUBMIT.research(1f)
        }
    }

    private fun selectedCue() {
        if (viewLayout?.floating == true && !immersive) floatingPane = Pane.INSPECTOR
        presentation.cameraTaken = true
        val selected = canvas.selected
        if (selected.isEmpty()) return
        val status = canvas.status(selected)
        val cue = if (status.available || status == StellarResearchCanvas.Status.COMPLETE)
            StarLifterTerminalSounds.TREE_SELECT else StarLifterTerminalSounds.TREE_LOCKED
        cue.research(1f)
        Minecraft.getInstance().narrator.sayNow(lines(StellarResearchCanvas.name(selected), label(status.key)))
    }

    private fun zoom(amount: Double) {
        val system = mode == View.SYSTEM
        val view = if (system) systemViewport ?: return else canvas.view
        val camera = if (system) systemCamera else canvas.camera
        camera.zoom(view, view.cx, view.cy, amount, reduced())
        zoomCue(amount)
    }

    private fun zoomCue(amount: Double) {
        val now = motion().nowMs()
        if (amount != 0.0 && now >= nextZoomCue) {
            nextZoomCue = now + 180
            StarLifterTerminalSounds.TREE_ZOOM.research(if (amount > 0) 1.06f else .85f)
        }
    }

    private fun activate(button: Button) {
        when {
            button.id == "fit" || button.id == "home" -> StarLifterTerminalSounds.TREE_CENTER.research(1f)
            button.id == "path" || button.id == "zoom_in" || button.id == "zoom_out" -> Unit
            button.id.startsWith("research_") || button.id.startsWith("promote_") ||
                button.id.startsWith("queue_") || button.id.startsWith("remove_") ||
                button.id.startsWith("priority_") -> Unit
            else -> StarLifterTerminalSounds.TREE_SELECT.research(1f)
        }
        button.onClick()
    }

    fun researchFeedback(response: StarLifterTerminalSync.Response) {
        if (response.command() == Command.EVOLUTION_RESEARCH) stopComputeSound()
        if (closing) return
        when {
            !response.successful() -> StarLifterTerminalSounds.TREE_GATE.research(1f)
            response.command() == Command.EVOLUTION_RESEARCH || response.command() == Command.EVOLUTION_PROMOTE -> Unit
            response.command() == Command.EVOLUTION_UPGRADE -> StarLifterTerminalSounds.TREE_UPGRADE.research(1f)
            else -> StarLifterTerminalSounds.TREE_SELECT.research(1f)
        }
    }

    private fun updateComputeSound() {
        val pending = sync.response(Command.EVOLUTION_RESEARCH)
        if (pending == null || !pending.pending() || ShanhaiUiClientConfig.researchVolume() <= 0f) {
            stopComputeSound()
        } else if (computeRequest != pending.request() && Util.getMillis() - pending.since() >= 280L) {
            stopComputeSound()
            computeRequest = pending.request()
            computeSound = StarLifterTerminalSounds.TREE_COMPUTE.startResearch(1f)
        }
    }

    private fun stopComputeSound() {
        computeSound?.let { Minecraft.getInstance().soundManager.stop(it) }
        computeSound = null
        computeRequest = 0
    }

    private fun stopEntranceSound() {
        entranceSound?.let { Minecraft.getInstance().soundManager.stop(it) }
        entranceSound = null
    }

    private var mouseX = -1
    private var mouseY = -1

    private fun button(g: GuiGraphics, id: String, x: Int, y: Int, w: Int, title: Component, enabled: Boolean = true,
                       marked: Boolean = false, clip: ResearchArea? = null, height: Int = 14, quiet: Boolean = false,
                       action: () -> Unit) {
        if (w < 4) return
        val area = area(x, y, w, height)
        val hit = if (clip == null) area else ResearchArea(maxOf(area.left, clip.left), maxOf(area.top, clip.top),
            minOf(area.right, clip.right), minOf(area.bottom, clip.bottom))
        if (hit.height <= 0 || hit.width <= 0) return
        val hover = hit.contains(mouseX.toDouble(), mouseY.toDouble())
        val hot = enabled && (hover || focused == id)
        val theme = materials().theme()
        if (quiet) {
            if (hot) g.fill(x, y + height - 1, x + w, y + height, theme.accent(CYAN))
            buttons.add(Button(id, hit, title, enabled, action))
            return
        }
        val material = theme.controlFill(when {
            pressed == id -> 0xf033526b.toInt()
            hot -> 0xea263d53.toInt()
            marked -> 0xeb1d3548.toInt()
            else -> 0xc0152536.toInt()
        }, if (hot || marked) .16f else 0f)
        val footer = StellarResearchGraphRenderer.alpha(material, if (hot || marked) 175 else 105)
        g.fillGradient(x, y, x + w - 2, y + height, material, footer)
        if (hot || marked) g.fill(x, y + 1, x + 1, y + height - 1, theme.accent(CYAN))
        if (focused == id) g.renderOutline(x, y, w, height, theme.accent(GOLD))
        line(g, title, x + 4, y + ((height - 8) / 2).coerceIn(0, 3), w - 8, if (enabled) BRIGHT else MUTED)
        if (hover && Minecraft.getInstance().font.width(title) > w - 6) tooltip = title
        buttons.add(Button(id, hit, title, enabled, action))
    }

    private fun line(g: GuiGraphics, text: Component, x: Int, y: Int, width: Int, color: Int) {
        if (width <= 0) return
        val font = Minecraft.getInstance().font
        g.drawString(font, Language.getInstance().getVisualOrder(font.substrByWidth(text, width)), x, y, themedText(color), false)
    }

    private fun wrap(g: GuiGraphics, text: Component, x: Int, y: Int, width: Int, color: Int): Int {
        val font = Minecraft.getInstance().font
        val language = Language.getInstance()
        if (textLanguage !== language) {
            textLanguage = language
            wrappedText.clear()
        }
        val key = TextKey(text, width.coerceAtLeast(1))
        val lines = wrappedText.getOrPut(key) {
            StarLifterProfile.begin("stellar.research.text.layout", false).use { font.split(text, key.width) }
        }
        val ink = themedText(color)
        val clip = textClip
        for ((index, line) in lines.withIndex()) {
            val row = y + index * 10
            if (clip == null || row + 10 > clip.top && row < clip.bottom) g.drawString(font, line, x, row, ink, false)
        }
        return lines.size * 10
    }

    private fun surface(g: GuiGraphics, bounds: ResearchArea) {
        val x = bounds.left.toInt()
        val y = bounds.top.toInt()
        val w = bounds.width.toInt()
        val h = bounds.height.toInt()
        val theme = materials().theme()
        val color = theme.surface(if (ShanhaiUiClientConfig.stellarGlass()) 0xf418202c.toInt() else 0xee0e2035.toInt())
        if (StellarResearchMaterials.ready) {
            StellarResearchMaterials.panel(g, bounds, color, theme.border(0xff6a819b.toInt()))
            return
        }
        g.fill(x, y, x + w, y + h, color)
        g.fill(x + 1, y + 1, x + w - 1, y + 2, 0x5a779bbd)
        g.renderOutline(x, y, w, h, theme.border(0xff364d67.toInt()))
    }

    private fun scissor(g: GuiGraphics, bounds: ResearchArea, draw: () -> Unit) {
        g.enableScissor(bounds.left.toInt(), bounds.top.toInt(), bounds.right.toInt(), bounds.bottom.toInt())
        val previous = textClip
        textClip = bounds
        try { draw() } finally {
            textClip = previous
            g.disableScissor()
        }
    }

    private fun themedText(color: Int): Int = when (color) {
        BRIGHT -> materials().theme().text(color)
        MUTED -> materials().theme().secondaryText(color, .24f)
        else -> color
    }

    companion object {
        private val OMEGA_PATH = doubleArrayOf(-1.0,.83, -.32,.83, -.64,.36, -.83,-.1, -.77,-.47, -.58,-.77,
            -.3,-.95, 0.0,-1.0, .3,-.95, .58,-.77, .77,-.47, .83,-.1, .64,.36, .32,.83, 1.0,.83)
        const val BRIGHT = 0xffe9f0fc.toInt()
        const val MUTED = 0xffa9bbd1.toInt()
        const val CYAN = 0xff86e0ef.toInt()
        const val GOLD = 0xfff4d79e.toInt()
        const val ALERT = 0xffffac89.toInt()

        fun reduced() = StarLifterTerminalView.reducedMotion() || ShanhaiUiClientConfig.researchMotion() <= 0f
        fun area(x: Int, y: Int, w: Int, h: Int) = ResearchArea(x.toDouble(), y.toDouble(), (x + w).toDouble(), (y + h).toDouble())
        fun fill(g: GuiGraphics, area: ResearchArea, color: Int) =
            g.fill(area.left.roundToInt(), area.top.roundToInt(), area.right.roundToInt(), area.bottom.roundToInt(), color)
        fun label(key: String, vararg values: Any) = StellarResearchCanvas.label(key, *values)
        private fun loading(key: String) = Component.translatable("gui.gt_shanhai.loading.brand.$key")
        fun evolution(key: String, vararg values: Any) = Component.translatable(StarLifterTerminal.TEXT + "evolution." + key, *values)
        fun stage(value: Int) = StellarEvolutionCommands.stageName(value)
        fun roman(value: Int) = listOf("—", "Ⅰ", "Ⅱ", "Ⅲ", "Ⅳ").getOrElse(value) { "—" }
        fun format(amount: Any) = String.format(Locale.ROOT, "%,d", amount)
        fun compact(amount: BigInteger): String {
            val digits = amount.abs().toString()
            if (digits.length <= 7) return format(amount)
            val fractional = digits.substring(1, 4).trimEnd('0')
            val first = if (amount.signum() < 0) "-${digits.first()}" else digits.first().toString()
            return (if (fractional.isEmpty()) first else "$first.$fractional") + "e" + (digits.length - 1)
        }
        fun lines(vararg values: Component): Component {
            val text = Component.empty()
            for ((index, value) in values.withIndex()) {
                if (index > 0) text.append("\n")
                text.append(value)
            }
            return text
        }
    }
}
