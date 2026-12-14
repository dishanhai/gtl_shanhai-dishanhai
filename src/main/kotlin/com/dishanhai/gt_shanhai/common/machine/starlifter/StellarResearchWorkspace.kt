package com.dishanhai.gt_shanhai.common.machine.starlifter

import com.dishanhai.gt_shanhai.client.personnel.PersonnelTraining

import com.dishanhai.gt_shanhai.client.guide.UniverseAmbience.Scene
import com.dishanhai.gt_shanhai.client.renderer.preview.StellarBackgroundRenderer
import com.dishanhai.gt_shanhai.client.renderer.preview.StellarBackgroundRenderer.Page as BackgroundPage
import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterProfile
import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterTerminalPreview
import com.dishanhai.gt_shanhai.client.renderer.preview.StellarSceneGlass
import com.dishanhai.gt_shanhai.client.renderer.preview.StellarSceneGlass.Material
import com.dishanhai.gt_shanhai.client.gui.starlifter.UuhiIdentity
import com.dishanhai.gt_shanhai.client.guide.KnowledgeAccess
import com.dishanhai.gt_shanhai.client.loading.BrandLoading
import com.dishanhai.gt_shanhai.common.machine.starlifter.EngineeringRecognition.Event
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterTerminalSync.Command
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarResearchControls.State
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.ResearchEffect
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.ResearchQuality
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.StellarSceneOption
import com.dishanhai.sh_better_ui.client.api.ShBetterUiApi.motion
import com.dishanhai.sh_better_ui.client.api.ShBetterUiApi.materials
import com.dishanhai.sh_better_ui.client.gui.scaled.InterruptibleAnimation.BlendCurve.SMOOTHSTEP
import com.dishanhai.sh_better_ui.client.gui.scaled.Spring
import com.dishanhai.sh_better_ui.kernel.api.layout.SmoothVerticalScroll
import com.dishanhai.sh_better_ui.kernel.api.layout.VerticalScroll
import com.dishanhai.uge.GuideDestination
import com.dishanhai.uge.GuideId
import net.minecraft.Util
import net.minecraft.client.Minecraft
import net.minecraft.client.resources.sounds.SimpleSoundInstance
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.core.BlockPos
import net.minecraft.core.GlobalPos
import net.minecraft.locale.Language
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.NbtOps
import net.minecraft.nbt.Tag
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import net.minecraft.util.FormattedCharSequence
import net.minecraft.world.item.ItemStack
import net.minecraftforge.registries.ForgeRegistries
import org.lwjgl.glfw.GLFW
import java.math.BigInteger
import java.util.EnumMap
import java.util.IdentityHashMap
import java.util.Locale
import kotlin.math.roundToInt

internal class StellarResearchWorkspace private constructor(
    private val sync: StellarResearchSource, private val canvas: StellarResearchCanvas,
    private val terminal: StarLifterTerminalView?, private val openKnowledge: java.util.function.Consumer<String>,
    private val trainingGraph: StellarTrainingDesk?
) {
    constructor(sync: StarLifterTerminalSync, canvas: StellarResearchCanvas, terminal: StarLifterTerminalView,
                openKnowledge: java.util.function.Consumer<String>) :
        this(StellarResearchSource(sync), canvas, terminal, openKnowledge, null)

    constructor(session: StellarTrainingSession, desk: StellarTrainingDesk) :
        this(StellarResearchSource(session), StellarResearchCanvas(), null, desk::knowledge, desk)

    private val trainingDesk by lazy {
        terminal?.let { StellarTrainingDesk({ sync.group("stellarTrainingRules") }, ::openTrainingKnowledge, ::openPractice) }
    }
    private var trainingVisible = false
    private var trainingWelcomePending = false
    private var resumeTraining = false

    fun ambienceScene(): Scene? {
        if (trainingVisible) return trainingDesk?.ambienceScene()
        return if (diagnosisOpen || mode == View.ENGINEERING && canvas.graph.byId[canvas.selected]?.engineeringNode == true)
            Scene.CERTIFICATION else Scene.RESEARCH
    }

    fun trainingTick() {
        if (trainingVisible && !closing) trainingDesk?.tick()
    }

    private fun showTraining() {
        val desk = trainingDesk ?: return
        trainingWelcomePending = false
        orientationWelcomePending = false
        orientation?.pause()
        stopPointer()
        stopEntranceSound()
        stopComputeSound()
        canvas.close()
        sky.close()
        glass.close()
        StarLifterTerminalPreview.closeArchive()
        desk.open()
        trainingVisible = true
    }

    private fun openTrainingKnowledge(reference: String) {
        resumeTraining = true
        returnToKnowledge = reference
        collapse()
    }

    private fun openPractice() {
        val state = sync.group("evolution")
        val maxStage = sync.group("evolutionGraph").getList("stages", Tag.TAG_COMPOUND.toInt()).size - 1
        if (!state.contains("stage") || maxStage < state.getInt("stage")) return
        val id = trainingDesk?.trackPractice(state, maxStage) ?: return
        trainingDesk?.suspend(false)
        trainingVisible = false
        openCertification(id)
    }

    fun focusTrainingNode(id: String) {
        if (id !in canvas.graph.byId) {
            if (activeTrainingFocus != id) activeTrainingFocus = id
            return
        }
        activeTrainingFocus = null
        if (canvas.graph.byId[id]?.engineeringNode == true) setView(View.ENGINEERING, announce = false)
        canvas.focusRelated(id, null)
        togglePane(Pane.INSPECTOR, true)
    }

    private var activeTrainingFocus: String? = null
    private var trainingSearch: ResearchArea? = null
    private var searchBar: ResearchArea? = null
    private var searchPopup: ResearchArea? = null
    private val expandedConditions = mutableSetOf<String>()
    private val expandedSupply = mutableSetOf<String>()

    private fun trainingButton(id: String, enabled: Boolean = false): Button? = buttons.lastOrNull {
        (!enabled || it.active) && (it.id == id || id in TRAINING_PREFIXES && it.id.startsWith(id + "_"))
    }

    fun trainingCue(id: String, target: String = ""): ResearchArea? {
        if (id == "search") return trainingSearch
        if (id == "zoom" || id == "pan" || id == "tree") return viewLayout?.area
        if (id == "filter") return trainingButton("training_filter")?.area
        if (id == "dependency") return trainingButton("locate_prerequisite", true)?.area
            ?: canvas.graph.byId[target]?.dependencies?.firstOrNull()?.let { trainingCue(it) ?: viewLayout?.area }
        if (id == "favorite") return trainingButton("favorite", true)?.area
        trainingButton(if (id == "graph_exit") "back" else id, enabled = trainingGraph?.isDemonstrating() == true)
            ?.let { return it.area }
        if (id.startsWith("queue_one_") && !executionMenu) return trainingButton("execution_options", true)?.area
        val node = canvas.graph.byId[if (id == "technology") target else id] ?: return null
        val x = canvas.screenX(node)
        val y = canvas.screenY(node)
        if (!canvas.shows(node) || viewLayout?.area?.contains(x, y) != true || covered(x, y))
            return if (id == "technology") viewLayout?.area else null
        return ResearchArea(x - 10, y - 10, x + 10, y + 10)
    }

    private val trainingGuide = StellarTrainingGraphGuide(this, canvas, ::trainingCue,
        { id, enabled -> trainingButton(id, enabled)?.area }, { id -> trainingButton(id, true)?.onClick })

    fun applyTrainingCue(id: String, target: String) =
        trainingGuide.applyCue(id, target, viewLayout?.area, trainingGraph, executionMenu)

    fun advanceTrainingGesture(cue: String, target: String, previous: Double, fraction: Double) =
        trainingGuide.advanceGesture(cue, target, previous, fraction, viewLayout?.area)

    private fun drawTrainingFocus(g: GuiGraphics, w: Int, h: Int, reduced: Boolean) {
        val desk = trainingGraph ?: return
        val guideTop = if (document || immersive) h - 24 else 63
        val heading = trainingGuide.draw(g, desk, w, h, guideTop, TRAINING_GRAPH_TOP,
            document, immersive, mode == View.SYSTEM, reduced, viewLayout?.area, viewLayout?.right, trainingSearch) ?: return
        g.fill(0, guideTop, w, guideTop + 23, 0xff302c2b.toInt())
        scissor(g, area(7, guideTop + 2, w - 14, 21)) {
            wrap(g, heading, 7, guideTop + 2, w - 14, GOLD)
        }
        if (mouseY in guideTop until guideTop + 23) tooltip = heading
    }

    private fun trainingEvent(type: StellarTrainingEvent.Type, target: String = "") {
        trainingGraph?.observe(type, target)
        if (trainingGraph != null) return
        when (type) {
            StellarTrainingEvent.Type.PAN -> PersonnelTraining.observe("research_pan")
            StellarTrainingEvent.Type.ZOOM -> PersonnelTraining.observe("research_zoom")
            else -> Unit
        }
    }

    private fun trainingClose(): Boolean {
        if (trainingGraph == null) return false
        trainingGraph.returnFromGraph()
        return true
    }

    private fun researchSound(sound: StarLifterTerminalSounds, pitch: Float) {
        if (trainingGraph?.sound != false) sound.research(pitch)
    }
    private enum class Panel { BRANCHES, QUEUE, FAVORITES, ARCHIVE, SETTINGS, ORIENTATION }
    private enum class View(val projection: StellarResearchGraph.View?) {
        STELLAR(StellarResearchGraph.View.STELLAR), ENGINEERING(StellarResearchGraph.View.ENGINEERING),
        ROUTE(StellarResearchGraph.View.ROUTE), SYSTEM(null)
    }
    private enum class Details { OVERVIEW, TECHNICAL, MODIFIERS, SCHEMATIC, SIMULATION, CONDITIONS, RELATED, HISTORY }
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

    private val startup = StellarResearchStartup()
    private val startupArt = StellarResearchStartupArt()
    private val paneMotion = motion().animation(Spring.PANEL, 1f)
    private val sheetMotion = motion().animation(Spring.PANEL, 0f)
    private var paneTarget: Layout? = null
    private var paneOrigin: Layout? = null
    private var startupCue = 0
    private var nextStartupCue = 0L
    private var suppressStartupAudio = false
    private val presentation = StellarResearchPresentation()
    private val sky = StellarBackgroundRenderer()
    private val glass = StellarSceneGlass()
    private var glassReady = false
    private val budget = StellarResearchRenderBudget()
    private var origin = StellarResearchCanvas.previewArea(114)
    val closing get() = startup.state == StellarResearchStartup.State.CLOSING
    private var openArchive = false
    private var playArchiveOnLoad = false
    private var panel = Panel.BRANCHES
    private var mode = View.STELLAR
    private var detailTab = Details.OVERVIEW
    private var secondaryNav = false
    private var executionMenu = false
    private val readout = StellarResearchReadout()
    private val tabMotion = motion().animation(Spring.PANEL, 1f)
    private data class Reading(val offset: Double, val height: Double)
    private val readingPositions = object : LinkedHashMap<String, Reading>(48, .75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Reading>?) = size > 144
    }
    private var readingKey = ""
    private var readingHeight = 0.0
    private var readingViewport = 0.0
    private data class Request(val sequence: Int, val id: String, val control: String)
    private val requests = EnumMap<Command, Request>(Command::class.java)
    private var unchangedExpanded = false
    private var admissionExpanded = false
    private var globalTraceExpanded = false
    private var selectedPipeline = -1
    private val expandedSteps = mutableSetOf<String>()
    private val foldedMechanisms = mutableSetOf<String>()
    private var cachedComparison: CompoundTag? = null
    private var comparedMetrics = emptyList<StellarResearchComparison.Metric>()
    private var comparisonNotes = emptyList<Pair<Component, Boolean>>()
    private val traceRows = IdentityHashMap<CompoundTag, MutableMap<String, List<StellarResearchComparison.TraceLine>>>()
    private var cachedPrediction: CompoundTag? = null
    private var predicted: StellarResearchComparison.Report? = null
    private var forecast = Forecast.RESEARCH
    private var portfolio = emptyList<String>()
    private var document = false
    private var requestedCertification: String? = null
    private val diagnosisCamera = StarLifterCamera()
    private var diagnosisOpen = false
    private var diagnosisRing = -1
    private var diagnosisBounds: ResearchArea? = null
    private var diagnosisPosition: CompoundTag? = null
    private var lastDiagnosisTarget: CompoundTag? = null

    fun openCertification(id: String) {
        orientation?.pause()
        requestedCertification = id
    }
    private val orientation by lazy { terminal?.let { Minecraft.getInstance().player?.uuid?.let(::StellarOrientation) } }
    private val orientationNavigation = StellarOrientationNavigation()
    private var orientationModel: ResearchArea? = null
    private var orientationRing = -1
    private var orientationScroll = 0
    private var orientationOverflow = 0
    private var orientationReading = ""
    private var simulationInput = 1L
    private var orientationWelcomePending = false
    private var observedOrientationResearch: CompoundTag? = null
    private var observedOrientationCertificates: CompoundTag? = null
    private var observedOrientationStage: Int? = null
    private var recognitionGraph: CompoundTag? = null
    private var recognitionResearch: CompoundTag? = null
    private var finiteResearchIds = emptyList<String>()
    private var finiteResearchComplete = false
    private var returnToKnowledge: String? = null
    private var resumeOrientation = false

    fun openOrientation() {
        showTraining()
    }

    fun resumeFromKnowledge() {
        if (resumeTraining) {
            resumeTraining = false
            showTraining()
        } else if (resumeOrientation) {
            resumeOrientation = false
            openGuide()
        }
    }

    private fun openGuide() {
        orientation?.show()
        document = false
        stopPointer()
        canvas.close()
        focused = null
        pressed = null
    }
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
    private var sheetExploded = false
    private val sheetCamera = StellarResearchCamera().apply { restore(StellarResearchCamera.Pose(0.0, 0.0, 1.0)) }
    private var sheetViewport: ResearchArea? = null
    private var schematicView: StellarSchematicView? = null
    private val simulation = StellarSchematicPlayback()
    private var simulationLive = false
    private var timelineTrack: ResearchArea? = null
    private var timelineDrag: Double? = null
    private var simulationDuration = StellarSchematicPlayback.STAGE_SECONDS
    private var selectedPart: StellarResearchSchematicParts.Part? = null
    private var lastPartClick = -1L
    private var diagramLabels = true
    private var diagramFlow = true
    private var diagramGrid = true
    private var diagramSettings = false
    private var diagramLayers = StellarResearchVectors.ALL_LAYERS
    private var diagramMap = false
    private var diagramBox: ResearchArea? = null
    private var diagramBoxOrigin: Pair<Double, Double>? = null
    private var detailNavigation = true
    private var detailInspector: Boolean? = null
    private var engineeringLayout: StellarEngineeringWorkspaceLayout? = null
    private var measuredDesk: StellarEngineeringWorkspaceLayout? = null
    private val inspectionScroll = VerticalScroll()
    private val inspectionMotion = SmoothVerticalScroll(inspectionScroll)
    private var inspectionKey = ""
    private var sheetFullscreen = false
    private var documentBeforeSheet = false
    private var traceStarted: Long? = null
    private var playingTrace = ""
    private var leftEnabled = true
    private var workbenchMode: ShanhaiUiClientConfig.WorkbenchMode? = null
    private var rightEnabled = true
    private var leftFraction: Double? = null
    private var rightFraction: Double? = null
    private var floatingPane: Pane? = null
    private var panelDrag: PanelDrag? = null
    private var contextMenu: ContextMenu? = null
    private var immersive = false
    private val controlMotion = StellarResearchControls()
    private val buttons = ArrayList<Button>()
    private var pressed: String? = null
    private var focused: String? = null
    private var keyboardPressed = ""
    private var keyboardPressUntil = 0L
    private var frameMillis = 0L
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
    private var numberMode = StellarResearchTerminalNumbers.Notation.AUTO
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
    private var nextControlSound = 0L
    private val presented get() = startup.position
    private var startupReduced = false
    private var inputReady = false
    private val detailReturn = motion().animation(Spring.PANEL, 1f)
    private var detailOrigin: ResearchArea? = null
    private var detailIdentity: ResearchArea? = null
    private var lastClosedLevels: CompoundTag? = null
    private var directedEvent: StellarResearchPresentation.Event? = null
    private var cameraCue = 0
    private var signalGraph: StellarResearchGraph? = null
    private var signals = emptySet<String>()
    private var textLanguage: Language? = null
    private var textClip: ResearchArea? = null
    private val wrappedText = object : LinkedHashMap<TextKey, List<FormattedCharSequence>>(128, .75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<TextKey, List<FormattedCharSequence>>?) = size > 384
    }

    fun begin(source: ResearchArea, replay: Boolean, first: Boolean) {
        origin = source
        if (closing) {
            startup.open(motion().nowMs(), first, startupReduced)
            StarLifterProfile.mark("stellar.research.startup.reverse")
            return
        }
        openArchive = replay
        if (terminal != null && !replay) {
            val requestedMode = ShanhaiUiClientConfig.WorkbenchMode.current()
            if (requestedMode != workbenchMode) {
                leftEnabled = requestedMode != ShanhaiUiClientConfig.WorkbenchMode.PROFESSIONAL
                workbenchMode = requestedMode
            }
        }
        orientationWelcomePending = false
        trainingWelcomePending = terminal != null && first && !replay
        playArchiveOnLoad = replay
        startupCue = 0
        suppressStartupAudio = false
        startupReduced = reduced()
        inputReady = false
        buttons.clear()
        controlMotion.clear()
        readout.reset()
        focused = null
        pressed = null
        budget.reset()
        paneTarget = null
        lastGraphViewport = null
        canvas.close()
        mode.projection?.let { canvas.project(it, animate = false) }
        canvas.favorites.clear()
        if (trainingGraph == null) canvas.favorites.addAll(ShanhaiUiClientConfig.researchFavorites())
        val now = motion().nowMs()
        startup.open(now, first && !replay, startupReduced)
        StarLifterProfile.mark("stellar.research.startup." + startup.mode.name.lowercase(Locale.ROOT))
        nextStartupCue = now + 200
        lastHover = ""
        stopEntranceSound()
        entranceSound = if (first && !replay && !startupReduced) {
            StarLifterTerminalSounds.TREE_ENTER.startResearch(1.35f)
        } else {
            StarLifterTerminalSounds.TREE_SELECT.research(1f)
            null
        }
    }

    fun frame(source: ResearchArea): Float {
        origin = source
        val wasActive = startup.active
        val blend = startup.sample(motion().nowMs())
        if (wasActive && !startup.active) StarLifterProfile.mark("stellar.research.startup.interactive")
        if (!closing) updateComputeSound()
        return blend
    }

    fun startupCompleted() = startup.completed

    fun finished() = startup.state == StellarResearchStartup.State.CLOSED

    fun hasObservedLegacy() = presentation.hasObservedLegacy

    fun savedView() = canvas.savedView()?.let { it.copy(levels = presentation.observedLevels ?: it.levels) }

    fun restoreView(value: StellarResearchCanvas.SavedView) {
        mode = View.entries.first { it.projection == value.projection }
        lastClosedLevels = value.levels
        canvas.restoreView(value)
    }

    fun returned() {
        startup.reset()
        inputReady = false
        detailOrigin = null
        stopEntranceSound()
        stopComputeSound()
        stopPointer()
        simulation.suspend()
        canvas.close()
        canvas.project(StellarResearchGraph.View.STELLAR, animate = false)
        canvas.releaseGraphPass()
        StellarResearchVectors.releaseWorkspace()
        sky.close()
        glass.close()
        StarLifterTerminalPreview.closeArchive()
        skipPresentation()
        buttons.clear()
        controlMotion.clear()
        sync.researchComparison("", 0)
        if (trainingVisible) {
            trainingDesk?.suspend(keep = resumeTraining)
            trainingVisible = false
        }
        diagnosisOpen = false
        diagnosisPosition = null
        diagnosisCamera.cancel(motion().nowMs())
        orientation?.hide()
        orientationModel = null
        orientationNavigation.clear()
        observedOrientationResearch = null
        observedOrientationCertificates = null
        observedOrientationStage = null
        returnToKnowledge?.let { reference ->
            returnToKnowledge = null
            openKnowledge.accept(reference)
        }
    }

    fun dispose() {
        controlMotion.clear()
        trainingDesk?.close()
        tabMotion.close()
        readout.close()
        returned()
        canvas.dispose()
        diagnosisCamera.close()
        startup.close()
        detailReturn.close()
        paneMotion.close()
        sheetMotion.close()
    }

    private fun collapse() {
        if (closing || trainingClose()) return
        suppressStartupAudio = true
        inputReady = false
        startup.collapse(motion().nowMs())
        StarLifterProfile.mark("stellar.research.startup.closing")
        detailOrigin = null
        stopPointer()
        canvas.close()
        stopEntranceSound()
        val computing = computeSound != null && sync.response(Command.EVOLUTION_RESEARCH)?.pending() == true
        stopComputeSound()
        (if (computing) StarLifterTerminalSounds.TREE_CANCEL else StarLifterTerminalSounds.TREE_EXIT)
            .research(if (computing) 1f else 1.8f)
    }

    fun draw(g: GuiGraphics, w: Int, h: Int, mx: Int, my: Int) {
        if (presented <= 0f || w < 1 || h < 1) return
        if (trainingWelcomePending && startup.state == StellarResearchStartup.State.INTERACTIVE) {
            trainingWelcomePending = false
            if (trainingDesk?.welcomePending() == true) showTraining()
        }
        if (trainingVisible && !closing) {
            trainingDesk?.draw(g, w, h, mx, my)
            return
        }
        val start = System.nanoTime()
        try {
            StarLifterProfile.begin("stellar.research.frame.total", true).use { drawWorkspace(g, w, h, mx, my, start) }
        } finally {
            budget.submitted(start, System.nanoTime())
        }
    }

    private fun drawWorkspace(g: GuiGraphics, w: Int, h: Int, mx: Int, my: Int, start: Long) {
        val now = motion().nowMs()
        frameMillis = now
        val reduced = reduced()
        val targetLayout = layout(w, h)
        val layout = StarLifterProfile.begin("stellar.research.motion.layout", false).use {
            animateLayout(targetLayout, w, now, reduced)
        }
        viewLayout = layout
        val sceneProgress = startup.expanded
        val viewport = origin.blend(layout.area, sceneProgress)
        if (mode != View.SYSTEM && presented >= 1f && !closing && !document) {
            if (detailOrigin == null) lastGraphViewport?.let { canvas.preserveAnchor(it, viewport) }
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
        budget.update(preset, start, !closing, sky.gpuSample(preset == ResearchQuality.AUTO),
            frameTarget,
            (targetLayout.area.width * screen.width / w).roundToInt().coerceAtLeast(1),
            (targetLayout.area.height * screen.height / h).roundToInt().coerceAtLeast(1), background)
        val quality = budget.quality
        val light = budget.startupLight
        controlMotion.begin(now, quality, reduced, ShanhaiUiClientConfig.researchMotion())
        val state = sync.group("evolution")
        if (state.contains("batch")) {
            val batch = state.getLong("batch")
            if (observedBatch?.let { batch > it } == true) settlementAt = now
            observedBatch = batch
        }
        val graphTag = sync.group("evolutionGraph")
        val research = sync.group("evolutionResearch")
        val engineering = sync.group("evolutionEngineering")
        val certificates = sync.group("evolutionCertification")
        val archive = sync.group("evolutionLegacy")
        val ceremonies = sync.group("evolutionCeremonies")
        if (trainingGraph == null && state.hasUUID("star")) updateResearchRecognition(graphTag, research)
        StarLifterProfile.begin("stellar.research.layout", false).use { canvas.initialize(graphTag, state.getString("nextTechnology")) }
        canvas.refresh(state, research, certificates)
        activeTrainingFocus?.let(::focusTrainingNode)
        val certificationTransition = canvas.observeCertification(now)
        if (!closing && !reduced && certificationTransition != null) {
            val sound = when (certificationTransition) {
                StellarEngineeringCertification.State.CERTIFIED -> StarLifterTerminalSounds.TREE_UPGRADE
                StellarEngineeringCertification.State.FAILED, StellarEngineeringCertification.State.INVALIDATED ->
                    StarLifterTerminalSounds.TREE_GATE
                StellarEngineeringCertification.State.SCANNING, StellarEngineeringCertification.State.REVALIDATING ->
                    StarLifterTerminalSounds.TREE_SUBMIT
                else -> null
            }
            sound?.research(1f)
        }
        requestedCertification?.let { id ->
            val target = id.ifEmpty { StellarEngineeringCertification.certificationId(engineering.getInt("stage")) }
            if (target in canvas.graph.byId && engineering.contains("stage")) {
                requestedCertification = null
                orientationWelcomePending = false
                trainingWelcomePending = false
                document = false
                setView(View.ENGINEERING)
                focusLinked(target)
                if (id.isNotEmpty() && sync.group("structure").contains("pos")) diagnosisOpen = true
            }
        }
        if (previousSelection != canvas.selected) {
            previousSelection = canvas.selected
            executionMenu = false
            resetSheet()
        }
        val transition = if (closing) null else presentation.observe(state, research, ceremonies, archive, now,
            state.contains("stage") && research.contains("levels") &&
                ceremonies.getCompound("certifications").contains("1") && sync.consumeWorkspaceActivation(), lastClosedLevels)
        if (!closing && state.contains("stage") && research.contains("levels") && ceremonies.contains("certifications")) lastClosedLevels = null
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
        StarLifterProfile.begin("stellar.research.motion.timeline", false).use { presentation.sample(now, reduced || closing) }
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
        val ready = graphTag.contains("nodes") && research.contains("levels") && state.contains("research") &&
                !canvas.loading && !canvas.failed
        val fog = (255 * StellarResearchStartup.ease(startup.section(0.0, if (startup.protocol) .89 else 1.0))).roundToInt()
        glassReady = false
        g.fill(0, 0, w, h, (fog shl 24) or 0x050914)
        val skyOpacity = StellarResearchStartup.ease(startup.section(if (light) .82 else .12, if (light) 1.0 else .59))
        if (budget.skyWidth > 0 && skyOpacity > 0 && !document) {
            val mask = (if (ResearchEffect.STARS.enabled()) 1 else 0) or
                    (if (ResearchEffect.NEBULA.enabled()) 2 else 0) or (if (ResearchEffect.REFRACTION.enabled()) 4 else 0) or
                    (if (ResearchEffect.PHOTOSPHERE.enabled()) 8 else 0) or (if (ResearchEffect.RINGS.enabled()) 16 else 0)
            val theme = when {
                orientation?.open == true || trainingGraph != null -> BackgroundPage.TRAINING
                mode == View.ENGINEERING || diagnosisOpen -> BackgroundPage.CERTIFICATION
                else -> BackgroundPage.RESEARCH
            }
            val dim = if (contextMenu != null || orientation?.open == true) .85f else show.dim.toFloat()
            val reveal = if (startup.protocol && !reduced && ResearchEffect.RIPPLE.enabled()) startup.section(.19, .90).toFloat() else 1f
            val status = sync.group("status")
            val tick = sync.observationTick((client.level?.gameTime ?: 0L).toDouble() + client.frameTime)
            val parallax = ResearchEffect.PARALLAX.enabled()
            val panel = layout.right?.takeIf { layout.floating }?.let {
                StellarBackgroundRenderer.Readable(it.left.toFloat(), it.top.toFloat(), it.right.toFloat(), it.bottom.toFloat())
            }
            val visual = StarLifterVisualState.load(status)
            val heading = status.getFloat("heading")
            glassReady = !closing && skyOpacity >= .999 && sceneProgress >= .999 && ShanhaiUiClientConfig.stellarGlass()
            if (glassReady) {
                val live = terminal?.workbenchSync()?.ready() == true && theme == BackgroundPage.RESEARCH && ResearchEffect.RINGS.enabled()
                glass.drawScene(g, w, h, if (quality >= 3) 1_296_000 else 640_000, StellarSceneOption.BLUR.current(),
                    StellarSceneOption.DENSITY.current(), false, visual.spectrum(), visual.engineeringTier(), now, 0, false) {
                    g.fill(0, 0, w, h, 0xff050914.toInt())
                    sky.draw(g, 0, 0, w, h, if (parallax) mx else -1, if (parallax) my else -1, theme, visual, tick,
                        heading, 1f, 1f, reduced, dim, if (live) mask and (StellarBackgroundRenderer.STARS or StellarBackgroundRenderer.NEBULA) else mask,
                        quality, panel)
                    if (live) StarLifterTerminalPreview.drawStudyBackdrop(g, w, h, visual, heading, tick, reduced)
                }
            } else {
                sky.draw(g, viewport.left.roundToInt(), viewport.top.roundToInt(), viewport.width.roundToInt(), viewport.height.roundToInt(),
                    if (parallax) mx else -1, if (parallax) my else -1, theme, visual, tick,
                    heading, reveal, skyOpacity.toFloat(), reduced, dim, mask, quality, panel)
            }
            if (theme == BackgroundPage.CERTIFICATION && quality >= 2 && !diagnosisOpen &&
                ResearchEffect.RINGS.enabled() && contextMenu == null && orientation?.open != true) {
                StellarResearchVectors.calibration(g, viewport, sky.seconds(),
                    if (visual.extracting()) visual.charge(tick) else 0f,
                    if (visual.mode() == StarLifterVisualState.Mode.OVERLOAD) visual.protection(tick) else 0f,
                    reveal * skyOpacity.toFloat() * .28f)
            }
        } else {
            if (budget.skyWidth <= 0) sky.close()
            fill(g, viewport, (fog shl 24) or 0x091427)
        }
        val pending = sync.pendingResearch()
        val interactive = startup.state == StellarResearchStartup.State.INTERACTIVE
        if (interactive && ready && orientationWelcomePending) {
            orientation?.offer(true)
            orientationWelcomePending = false
        }
        if (interactive && ready) observeOrientation(state, research, certificates)
        val pointerX = if (interactive && layout.left?.contains(mx.toDouble(), my.toDouble()) != true &&
            layout.right?.contains(mx.toDouble(), my.toDouble()) != true && mapBounds?.contains(mx.toDouble(), my.toDouble()) != true)
            mx.toDouble() else -1.0
        val returnProgress = detailReturn.sample(now, reduced).toDouble().coerceIn(0.0, 1.0)
        if (returnProgress >= 1.0) detailOrigin = null
        val shared = detailOrigin?.let { canvas.selected }
        val inOrientation = orientation?.open == true && !closing
        if (!inOrientation && !diagnosisOpen && mode != View.SYSTEM && (!document || closing)) {
            val clip = if (layout.floating) ResearchArea(maxOf(viewport.left, layout.left?.right ?: viewport.left),
                viewport.top, minOf(viewport.right, layout.right?.left ?: viewport.right), viewport.bottom) else viewport
            if (clip.width > 0 && clip.height > 0) scissor(g, clip) {
                canvas.render(g, viewport, 0, 0, pointerX, my.toDouble(), now, reduced, pending,
                    StellarResearchGraphRenderer.Show(event, if (event == null) null else show, signals,
                        startup.takeIf { presented < 1f && (startup.protocol || event?.kind != StellarResearchPresentation.Kind.UNLOCK) },
                        shared, returnProgress), budget)
            }
        }
        val wantsSeal = mode != View.SYSTEM && !document
        val sealDock = wantsSeal && !immersive && titlePosition(w) == 32
        if (startup.protocol && presented < .84f && wantsSeal && !reduced) {
            startupArt.protocol(g, startup, viewport, light)
        }
        playStartupCue(now, ready, event == null)
        if (presented < chromeStart()) {
            if (wantsSeal && !ready && !closing && viewport.height >= 82 && startup.section(.22, .31) > 0.0) {
                val status = if (canvas.failed) loading("graph_failed") else label("loading")
                val font = client.font
                g.drawString(font, status, (viewport.cx - font.width(status) / 2.0).roundToInt(),
                    (viewport.bottom - 16).roundToInt(), MUTED)
                val note = com.dishanhai.gt_shanhai.client.loading.ShanhaiLoadingText.culture("research")
                val clipped = font.plainSubstrByWidth(note, (viewport.width.toInt() - 12).coerceAtLeast(0))
                g.drawString(font, clipped, (viewport.cx - font.width(clipped) / 2.0).roundToInt(),
                    (viewport.bottom - 28).roundToInt(), MUTED)
            }
            if (wantsSeal) drawStartupSeal(g, viewport, sealDock, reduced)
            controlMotion.end()
            return
        }
        val hover = if (inOrientation || mode == View.SYSTEM || document) "" else canvas.hit(pointerX, my.toDouble())?.id.orEmpty()
        if (hover != lastHover && hover.isNotEmpty() && now >= nextHover) {
            nextHover = now + 175
            StarLifterTerminalSounds.TREE_FOCUS.research(1f)
        }
        lastHover = hover
        buttons.clear()
        tooltip = null
        trainingSearch = null
        searchBar = null
        searchPopup = null
        detailBody = null
        sheetViewport = null
        schematicView = null
        timelineTrack = null
        engineeringLayout = null
        diagnosisBounds = null
        orientationModel = null
        val priorMap = mapBounds
        mapBounds = null
        if (inOrientation) {
            simulation.suspend()
            drawOrientation(g, w, h, state, engineering, research, certificates, mx, my)
            controlMotion.end()
            inputReady = interactive
            showTooltip(g, w, mx, my)
            return
        }
        if (document && mode != View.SYSTEM && canvas.selection() != null) {
            drawEngineeringWorkspace(g, w, h, state, engineering, pending, now, reduced)
            drawTrainingFocus(g, w, h, reduced)
            controlMotion.end()
            inputReady = interactive
            showTooltip(g, w, mx, my)
            return
        }
        simulation.suspend()
        if (mode != View.SYSTEM && !ready) {
            drawGraphStatus(g, viewport, reduced, now)
        }
        if (!document && !immersive) {
            drawStartupChrome(g, area(0, 0, w, 42), 0.0) { drawHeader(g, w, state, now, reduced) }
            drawStartupChrome(g, area(0, 42, w, 21), .05) { drawViewTabs(g, w, state) }
            trainingGraph?.let { desk ->
                g.fill(0, TRAINING_CONTROLS_Y, w, TRAINING_GRAPH_TOP, 0xff302c2b.toInt())
                val controls = ((w - 14) / 4).coerceAtMost(108)
                val right = w - controls * 4 - 7
                val filter = if (mode == View.ENGINEERING) label("scope." + canvas.scope.name.lowercase(Locale.ROOT))
                    else label("view.filter", label(canvas.statusFilter?.key ?: "view.filter_all"))
                button(g, "training_filter", right, TRAINING_CONTROLS_Y, controls - 2, filter) {
                    if (mode == View.ENGINEERING) cycleScope() else cycleFilter()
                }
                button(g, "training_hint", right + controls, TRAINING_CONTROLS_Y, controls - 2, StellarTrainingDesk.text("hint"),
                    enabled = !desk.isDemonstrating()) { desk.graphHint() }
                button(g, "training_replay", right + controls * 2, TRAINING_CONTROLS_Y, controls - 2, StellarTrainingDesk.text("demo"),
                    enabled = desk.graphCanDemo()) { desk.graphDemo() }
                button(g, "training_pause", right + controls * 3, TRAINING_CONTROLS_Y, controls - 2,
                    StellarTrainingDesk.text(if (desk.graphPaused()) "unpause" else "pause"),
                    enabled = !desk.isDemonstrating()) { desk.graphPause() }
            }
            drawStartupChrome(g, area(0, layout.footer, w, h - layout.footer), .10, fromBottom = true) {
                drawFooter(g, w, layout.footer)
            }
        } else if (immersive) {
            button(g, "immersive", w - 61, 5, 55, label("immersive"), marked = true) { immersive = false }
        }
        if (diagnosisOpen) drawDiagnosis(g, layout.area, mx, my, now, reduced)
        else if (mode == View.SYSTEM && !document) drawSystem(g, layout.area, state, now, reduced)
        layout.left?.let { left ->
            drawStartupChrome(g, left, .08) { leftPanel(g, left, research, archive, ceremonies, mx, my) }
        }
        if (!closing) requestComparison(mode != View.SYSTEM && layout.right != null)
        layout.right?.let { inspector ->
            drawStartupChrome(g, inspector, .12) { StarLifterProfile.begin("stellar.research.details.layout", false).use {
                if (layout.floating || document) fill(g, inspector, 0xff0c1520.toInt())
                val node = canvas.graph.byId[canvas.selected]
                if (node?.engineeringNode == true) certificationDetails(g, inspector, node, state, engineering)
                else if (mode == View.SYSTEM) moduleDetails(g, inspector, state, engineering)
                else details(g, inspector, state, engineering, pending)
            } }
        }
        layout.right?.takeUnless { document || immersive || !interactive }?.let { right ->
            if (right.height >= 24) {
                val x = right.left.toInt() - 2
                val y = right.cy.toInt()
                val color = if (panelDrag?.left == false || kotlin.math.abs(mouseX - right.left) <= 4 &&
                    mouseY.toDouble() in right.top..right.bottom) CYAN else 0xff42617a.toInt()
                g.fill(x, y - 12, x + 1, y + 12, color)
            }
        }
        if (!diagnosisOpen && mode != View.SYSTEM && !immersive && !document && !(layout.floating && layout.right != null) &&
            layout.area.width >= 145 && layout.area.height >= 98 && h >= 160 && (interactive || closing)) {
            drawStartupChrome(g, layout.area, .14, fromBottom = true) {
                StarLifterProfile.begin("stellar.research.minimap", false).use { drawMinimap(g, layout, priorMap) }
            }
        }
        if (event != null) StarLifterProfile.begin(event.profileName, true).use {
            drawPresentation(g, layout.area, event, show)
        }
        orientation?.takeIf { it.coaching }?.step?.let { highlightOrientation(g, layout, it, state, engineering, now, reduced) }
        contextMenu?.let { drawContextMenu(g, it, w, h) }
        drawTrainingFocus(g, w, h, reduced)
        if (interactive && trainingGraph == null && !canvas.loading && mode != View.SYSTEM &&
            orientation?.open != true && contextMenu == null) drawPersonnelFocus(g)
        if (interactive && contextMenu == null) drawSearchChoices(g, w, h, state, engineering, certificates)
        startupArt.drawBalance(g)
        if (wantsSeal) drawStartupSeal(g, viewport, sealDock, reduced)
        detailOrigin?.let { drawReturningIdentity(g, it, returnProgress) }
        controlMotion.end()
        inputReady = interactive
        if (tooltip == null && hover.isNotEmpty() && !canvas.camera.dragging && presented >= .99f) {
            val node = canvas.graph.byId.getValue(hover)
            tooltip = Component.empty().append(StellarResearchCanvas.name(hover)).append("\n")
                .append(label(canvas.status(hover).key)).append("\n")
                .append(label("hover_detail", stage(node.stage), node.tier, format(canvas.cost(hover))))
                .also { text ->
                    val missing = node.dependencies.filter { canvas.level(it) <= 0 }
                    if (missing.isNotEmpty()) text.append("\n").append(label("prerequisites")).append(" · ")
                        .append(joined(missing.map(StellarResearchCanvas::name)))
                }
        }
        showTooltip(g, w, mx, my)
    }

    private fun drawPersonnelFocus(g: GuiGraphics) {
        if (!document) PersonnelTraining.observe("research_open")
        val step = PersonnelTraining.next() ?: return
        val target = when (step) {
            "research_zoom" -> trainingButton("zoom_in", true)?.area ?: viewLayout?.area
            "research_pan", "research_node" -> viewLayout?.area
            "research_dependency" -> trainingButton("locate_prerequisite", true)?.area ?: viewLayout?.right
            "structure_certify", "stellar_training_certification" -> trainingButton("cert_scan", true)?.area
            else -> null
        }
        if (target != null) PersonnelTraining.focus(g, step, target)
    }

    private fun drawOrientation(g: GuiGraphics, w: Int, h: Int, state: CompoundTag, engineering: CompoundTag,
                                research: CompoundTag, certificates: CompoundTag, mx: Int, my: Int) {
        val guide = orientation ?: return
        val course = guide.course
        val step = guide.step
        val margin = minOf(14, w / 12)
        val x = margin + 8
        val width = w - 2 * x
        val top = margin + 8
        val footer = h - margin - 24
        if (width < 60 || footer <= top + 44) return
        fill(g, area(0, 0, w, h), 0xed071121.toInt())
        surface(g, area(margin, margin, w - margin * 2, h - margin * 2))
        line(g, guideText("title"), x, top, width, GOLD)
        line(g, guideText("welcome"), x, top + 13, width, CYAN)
        button(g, "orientation_exit", x + width - 48, top - 2, 48, label("back")) {
            guide.pause()
            collapse()
        }
        if (guide.loadFailed) {
            wrap(g, guideText("archive_load_failed"), x, top + 27, width, GOLD)
            return
        }
        if (course != null) {
            val complete = course.steps.count { it.id in guide.progress.completed }
            line(g, guideText("progress", complete, course.steps.size), x, top + 27, width, MUTED)
            g.fill(x, top + 39, x + width, top + 41, 0xff243648.toInt())
            g.fill(x, top + 39, x + width * complete / course.steps.size, top + 41, CYAN)
        }
        val contentTop = top + 47
        val model = (step == null || step.animation == "model") && (width >= 340 || step?.animation == "model")
        val modelWidth = if (model && width >= 340) width * 2 / 5 else 0
        val content = area(x + modelWidth, contentTop, width - modelWidth, footer - contentTop - 3)
        if (orientationReading != step?.id.orEmpty()) {
            orientationReading = step?.id.orEmpty()
            orientationScroll = 0
        }
        if (modelWidth > 0) {
            drawOrientationModel(g, area(x, contentTop, modelWidth - 8, (content.height.toInt() - 13).coerceAtLeast(1)), mx, my)
        }
        val cx = content.left.toInt() + 3
        val cw = content.width.toInt() - 6
        var row = contentTop - orientationScroll
        fun paragraph(message: Component, color: Int = MUTED) { row += wrap(g, message, cx, row, cw, color) + 4 }
        fun control(id: String, message: Component, enabled: Boolean = true, action: () -> Unit) {
            button(g, id, cx, row, cw, message, enabled = enabled, clip = content, action = action)
            row += 16
        }
        scissor(g, content) {
            if (step == null) {
                if (guide.progress.graduatedAt > 0) paragraph(guideText("certificate"), GOLD)
                if (state.getInt("stage") > 0) paragraph(guideText("historical"), CYAN)
                if (course != null) for ((chapter, steps) in course.chapters) {
                    if (row + 14 > content.top && row < content.bottom) {
                        val ready = guide.progress.chapterStep(steps, course)
                        val finished = steps.all { it.id in guide.progress.completed }
                        val title = guideText("chapter", chapter, Component.translatable(steps.first().title))
                        val marks = if (finished) guideText("completed_step", title) else title
                        control("orientation_chapter_$chapter", marks, ready != null) { guide.select(ready) }
                    } else row += 16
                }
            } else {
                paragraph(guideText("chapter", step.chapter, Component.translatable(step.title)), GOLD)
                paragraph(Component.translatable(step.description), BRIGHT)
                val target = orientationNode(step, state, engineering)
                if (target.isNotEmpty() && target !in canvas.graph.byId) paragraph(guideText("target_missing"), CYAN)
                if (step.animation == "model" && modelWidth == 0) {
                    val picture = area(cx, row, cw, maxOf(52, minOf(94, content.height.toInt() / 2)))
                    if (picture.top >= content.top && picture.bottom <= content.bottom) drawOrientationModel(g, picture, mx, my)
                    row += picture.height.toInt()
                }
                if (step.id in setOf("parallel", "promotion", "construction", "practicum")) {
                    paragraph(guideText("stage_line", stage(state.getInt("stage")), stage(state.getInt("certifiedStage")),
                        stage(state.getInt("authorizationStage")), stage(state.getInt("operating"))))
                }
                if (step.id == "parallel") {
                    val cap = state.getLong("theoretical").coerceAtLeast(0L)
                    paragraph(label("hud.parallel", format(cap), format(state.getLong("parallel"))), CYAN)
                    paragraph(guideText("simulation", format(simulationInput), format(minOf(simulationInput, cap))))
                    control("orientation_less", guideText("less"), simulationInput > 1) { simulationInput /= 2 }
                    control("orientation_more", guideText("more"), simulationInput < cap) {
                        simulationInput = if (simulationInput > cap / 2) cap else simulationInput * 2
                    }
                }
                if (step.id == "construction") {
                    for (entry in engineering.getList("roles", Tag.TAG_COMPOUND.toInt()).filterIsInstance<CompoundTag>()) {
                        val role = entry.getString("role")
                        val target = StellarStructureTiers.Role.entries.firstOrNull { it.name.equals(role, ignoreCase = true) }
                        val id = target?.let { StellarEngineeringCertification.roleId(engineering.getInt("stage"), it) }
                        if (id != null) control("orientation_role_$role", label("show.join", evolution("engineering.role.$role"),
                            Component.literal("${entry.getInt("qualified")}/${entry.getInt("needed")}"))) { focusOrientation(id) }
                    }
                }
            }
            val goal = orientationGoal(state, engineering, research, certificates)
            if (goal != null && (step == null || step.id in setOf("construction", "promotion", "practicum"))) {
                paragraph(guideText("target", stage(goal.stage)), GOLD)
                if (!state.getBoolean("canManage")) paragraph(guideText("readonly"))
                if (goal.blockers.isEmpty()) paragraph(guideText("goal_ready"))
                for (blocker in goal.blockers) {
                    control("orientation_goal_${blocker.label}", orientationBlocker(blocker), blocker.node in canvas.graph.byId) {
                        focusOrientation(blocker.node)
                        if (step?.predicate == StellarOrientation.Predicate.PRACTICUM) guide.track() else guide.hide()
                    }
                }
                if (state.hasUUID("star")) {
                    val device = state.getUUID("star")
                    val pinned = device in guide.progress.targets
                    control("orientation_pin", guideText(if (pinned) "unpin" else "pin")) {
                        guide.pin(device, if (pinned) null else goal.stage)
                    }
                }
            }
        }
        orientationOverflow = (row + orientationScroll - content.bottom.toInt()).coerceAtLeast(0)
        orientationScroll = orientationScroll.coerceIn(0, orientationOverflow)
        val slot = (width - 6) / 4
        fun bottom(index: Int, id: String, title: String, enabled: Boolean = true, action: () -> Unit) =
            button(g, "orientation_$id", x + index * (slot + 2), footer, slot, guideText(title), enabled = enabled, action = action)
        if (step == null) {
            val start = { quick: Boolean -> guide.start(quick) { orientationMastered(it, state) }; Unit }
            bottom(0, "start", "start", course != null) { start(false) }
            bottom(1, "quick", "quick", course != null) { start(true) }
            bottom(2, "hide", "hide") { guide.pause() }
            bottom(3, "disable", "disable") { guide.disableWelcome() }
        } else {
            val manual = step.predicate == StellarOrientation.Predicate.MANUAL ||
                step.predicate == StellarOrientation.Predicate.RESEARCH && canvas.level(step.target) > 0 ||
                step.predicate == StellarOrientation.Predicate.CERTIFICATE &&
                    canvas.level(orientationNode(step, state, engineering)) > 0
            bottom(0, "close", "close") { guide.pause() }
            bottom(1, "learn", "learn", step.knowledge.isNotEmpty()) {
                returnToKnowledge = step.knowledge
                resumeOrientation = true
                collapse()
            }
            bottom(2, "skip", "skip") { guide.complete(skip = true) }
            bottom(3, "continue", if (manual) "continue" else "guide", step.animation != "model") {
                if (manual) guide.complete()
                else {
                    val target = orientationNode(step, state, engineering)
                    if (target.isNotEmpty()) focusOrientation(target)
                    if (step.anchor.startsWith("view_")) immersive = false
                    guide.track()
                }
            }
            if (step.chapter > 1) button(g, "orientation_previous", x + width - slot, top + 12, slot, guideText("previous")) {
                course?.steps?.takeWhile { it.id != step.id }?.lastOrNull { guide.progress.available(it, course) }
                    ?.let(guide::select)
            }
        }
    }

    private fun drawOrientationModel(g: GuiGraphics, bounds: ResearchArea, mx: Int, my: Int) {
        if (bounds.height < 40) return
        orientationModel = bounds
        diagnosisBounds = bounds
        fill(g, bounds, 0xff081320.toInt())
        terminal?.drawCertificationPreview(g, diagnosisCamera, bounds, orientationRing, null, mx, my)
        line(g, guideText("model"), bounds.left.toInt() + 4, bounds.top.toInt() + 3, bounds.width.toInt() - 8, CYAN)
    }

    private fun highlightOrientation(g: GuiGraphics, layout: Layout, step: StellarOrientation.Step,
                                     state: CompoundTag, engineering: CompoundTag, now: Long, reduced: Boolean) {
        val button = buttons.lastOrNull { it.id == step.anchor && it.active }
        val id = orientationNode(step, state, engineering)
        val node = canvas.graph.byId[id]
        val bounds = button?.area ?: node?.takeIf { mode != View.SYSTEM && canvas.shows(it) }?.let {
            val cx = canvas.screenX(it).roundToInt()
            val cy = canvas.screenY(it).roundToInt()
            area(cx - 14, cy - 14, 28, 28).takeIf { a ->
                layout.area.contains(a.left, a.top) && layout.area.contains(a.right, a.bottom) && !covered(a.cx, a.cy)
            }
        }
        if (bounds != null) {
            val opacity = if (reduced) 220 else 176 + (44 * kotlin.math.sin(now / 180.0)).roundToInt()
            g.renderOutline(bounds.left.toInt() - 2, bounds.top.toInt() - 2,
                bounds.width.toInt() + 4, bounds.height.toInt() + 4, StellarResearchGraphRenderer.alpha(GOLD, opacity))
        }
        val hint = if (bounds == null && (step.anchor.isNotEmpty() || id.isNotEmpty())) guideText("target_missing")
            else guideText("tracking", Component.translatable(step.title))
        val x = layout.area.left.toInt() + 6
        val y = layout.area.top.toInt() + 6
        val w = minOf(layout.area.width.toInt() - 12, Minecraft.getInstance().font.width(hint) + 19)
        button(g, "orientation_resume", x, y, w, hint) { openGuide() }
    }

    private fun orientationMastered(step: StellarOrientation.Step, state: CompoundTag) =
        step.predicate == StellarOrientation.Predicate.RESEARCH && canvas.level(step.target) > 0 ||
            step.masteredStage <= state.getInt("stage")

    private fun orientationNode(step: StellarOrientation.Step, state: CompoundTag, engineering: CompoundTag): String =
        when (step.certification) {
            "\$current" -> StellarEngineeringCertification.certificationId(state.getInt("stage"))
            "\$next" -> StellarEngineeringCertification.certificationId(engineering.getInt("stage"))
            "" -> step.technology
            else -> step.certification
        }

    private fun focusOrientation(id: String) {
        val node = canvas.graph.byId[id] ?: return
        document = false
        immersive = false
        if (node.engineeringNode) setView(View.ENGINEERING)
        togglePane(Pane.INSPECTOR, true)
        focusLinked(id)
        orientation?.hide()
    }

    private fun orientationGoal(state: CompoundTag, engineering: CompoundTag, research: CompoundTag,
                                certificates: CompoundTag) = orientationNavigation.resolve(canvas, state, engineering, research,
        certificates, if (state.hasUUID("star")) orientation?.progress?.targets?.get(state.getUUID("star")) else null)

    private fun orientationBlocker(blocker: StellarOrientationNavigation.Blocker): Component =
        when (blocker.label) {
            "need_srp" -> guideText(blocker.label, blocker.argument)
            "need_promotion" -> guideText(blocker.label, stage(blocker.argument.toInt()))
            "revalidate" -> guideText(blocker.label)
            else -> guideText(blocker.label, StellarResearchCanvas.name(blocker.argument))
        }

    private fun observeOrientation(state: CompoundTag, research: CompoundTag, certificates: CompoundTag) {
        val guide = orientation ?: return
        val current = guide.step
        val oldResearch = observedOrientationResearch
        val oldCertificates = observedOrientationCertificates
        val oldStage = observedOrientationStage
        val currentStage = state.getInt("stage")
        if (current != null && (guide.open || guide.coaching)) {
            if (current.predicate == StellarOrientation.Predicate.RESEARCH && canvas.level(current.target) > 0) {
                guide.observe(StellarOrientation.Predicate.RESEARCH, current.target)
            } else if (current.predicate in setOf(StellarOrientation.Predicate.CERTIFICATE, StellarOrientation.Predicate.PRACTICUM)) {
                val before = oldCertificates?.getCompound("states")
                val after = certificates.getCompound("states")
                val verified = StellarEngineeringCertification.State.CERTIFIED.ordinal
                val id = orientationNode(current, state, sync.group("evolutionEngineering"))
                val selected = certificates.getString("selected")
                val changed = oldCertificates != null && before != null && oldCertificates !== certificates &&
                    (after.allKeys.any {
                        (id.isEmpty() || id == it) && before.getByte(it).toInt() != verified && after.getByte(it).toInt() == verified
                    } || selected.isNotEmpty() && (id.isEmpty() || selected == id) &&
                        selected == oldCertificates.getString("selected") &&
                        after.getByte(selected).toInt() == verified &&
                        certificates.getCompound("history").getCompound("passed").getLong("tick") >
                        oldCertificates.getCompound("history").getCompound("passed").getLong("tick"))
                if (current.predicate == StellarOrientation.Predicate.CERTIFICATE && changed) {
                    guide.observe(StellarOrientation.Predicate.CERTIFICATE, current.target)
                } else if (current.predicate == StellarOrientation.Predicate.PRACTICUM && state.getBoolean("canManage")) {
                    val advanced = oldStage != null && currentStage > oldStage
                    val researched = oldResearch != null && oldResearch !== research &&
                        research.getCompound("levels").let { levels ->
                            val prior = oldResearch.getCompound("levels")
                            levels.allKeys.any { levels.getInt(it) > prior.getInt(it) }
                        }
                    if (advanced || researched || changed) guide.observe(StellarOrientation.Predicate.PRACTICUM)
                }
            }
        }
        observedOrientationResearch = research
        observedOrientationCertificates = certificates
        observedOrientationStage = currentStage
    }

    private fun guideText(key: String, vararg args: Any): Component =
        Component.translatable(StarLifterTerminal.TEXT + "evolution.orientation." + key, *args)

    private fun showTooltip(g: GuiGraphics, w: Int, mx: Int, my: Int) {
        if (!closing && !canvas.camera.dragging && !sheetCamera.dragging && mapDrag == null && timelineDrag == null) tooltip?.let {
            val font = Minecraft.getInstance().font
            g.renderTooltip(font, font.split(it, minOf(280, (w - 28).coerceAtLeast(78))), mx, my)
        }
    }

    private fun chromeStart(): Float = when (startup.mode) {
        StellarResearchStartup.Mode.PROTOCOL -> .64f
        StellarResearchStartup.Mode.RESTORE -> .34f
        StellarResearchStartup.Mode.STILL -> .45f
    }

    private fun drawStartupChrome(g: GuiGraphics, bounds: ResearchArea, delay: Double,
                                         fromBottom: Boolean = false, draw: () -> Unit) {
        if (presented >= 1f || startupReduced) {
            draw()
            return
        }
        val reveal = startup.section(chromeStart().toDouble() + delay, .95)
        if (reveal <= 0.0) return
        val height = bounds.height * StellarResearchStartup.ease(reveal)
        val visible = if (fromBottom) bounds.copy(top = bounds.bottom - height) else bounds.copy(bottom = bounds.top + height)
        scissor(g, visible, draw)
    }

    private fun drawStartupSeal(g: GuiGraphics, viewport: ResearchArea, dock: Boolean, reduced: Boolean) {
        if (!startup.protocol || reduced) {
            if (dock && presented >= chromeStart()) StellarResearchVectors.seal(g, 18.0, 14.0, 19.55, 1.0, 255)
            return
        }
        val reveal = startup.section(.12, .43)
        if (reveal <= 0.0) return
        val t = StellarResearchStartup.ease(startup.section(.49, .85))
        if (!dock && t >= 1.0) return
        val size = minOf(viewport.width, viewport.height).times(.40).coerceIn(25.0, 84.0)
        val x = viewport.cx
        val y = viewport.cy - viewport.height * .14
        StellarResearchVectors.seal(g, if (dock) x + (18.0 - x) * t else x,
            if (dock) y + (14.0 - y) * t else y, size + (19.55 - size) * t, reveal,
            ((if (dock) 1.0 else 1.0 - t) * 255).roundToInt())
    }

    private fun playStartupCue(now: Long, ready: Boolean, idle: Boolean) {
        if (suppressStartupAudio || startupReduced || closing || !startup.protocol || !idle || now < nextStartupCue) return
        val cue = when {
            presented >= .96f && ready -> 3
            presented >= .57f && presented < .85f && ready -> 2
            presented >= .30f && presented < .57f -> 1
            else -> return
        }
        if (cue <= startupCue) return
        if (cue == 3 && presented >= 1f && startupCue < 2) {
            startupCue = cue
            return
        }
        startupCue = cue
        nextStartupCue = now + 200
        when (cue) {
            1 -> StarLifterTerminalSounds.BOOT.research(1.10f)
            2 -> StarLifterTerminalSounds.ADJUST.research(.90f)
            3 -> StarLifterTerminalSounds.SUCCESS.research(1.12f)
        }
    }

    private fun drawReturningIdentity(g: GuiGraphics, from: ResearchArea, progress: Double) {
        val node = canvas.graph.byId[canvas.selected] ?: return
        val x = canvas.screenX(node)
        val y = canvas.screenY(node)
        val side = (node.radius * canvas.camera.pose.scale).coerceAtLeast(3.8) * 1.45
        val target = ResearchArea(x - side * .5, y - side * .58, x + side * .5, y + side * .42)
        val box = from.blend(target, StellarResearchStartup.ease(progress))
        val id = if (StellarResearchVectors.hasIcon(node.id)) node.id else node.branch.icon
        val opacity = ((1.0 - StellarResearchStartup.ease(((progress - .82) / .18).coerceIn(0.0, 1.0))) * 255).roundToInt()
        StellarResearchVectors.iconPath(g, id, box.left, box.top, box.width, opacity, 1.0)
    }

    private fun requestComparison(visible: Boolean) {
        if (canvas.graph.byId[canvas.selected]?.engineeringNode == true) {
            sync.researchComparison(canvas.selected, 0)
            return
        }
        val analysisMode = if (!visible || executionMenu) -1 else when (detailTab) {
            Details.OVERVIEW -> 1
            Details.MODIFIERS -> if (globalTraceExpanded) 7 else 3
            Details.TECHNICAL -> 0
            else -> -1
        }
        if (analysisMode < 0) sync.researchComparison("", 0)
        else {
            val scenario = if (analysisMode == 1) forecast else Forecast.RESEARCH
            sync.researchComparison(canvas.selected, analysisMode, scenario.ordinal,
                if (scenario == Forecast.PORTFOLIO) portfolio else emptyList())
        }
    }

    private fun drawEngineeringWorkspace(g: GuiGraphics, w: Int, h: Int, state: CompoundTag, engineering: CompoundTag,
                                         pending: String, now: Long, still: Boolean) {
        val node = canvas.selection() ?: return
        val host = canvas.graph.byId.getValue(node.id)
        val system = StellarResearchSystems.forEffect(node.technology.effect(), host.promotes)
        val inspectorOpen = detailInspector ?: (w >= 510)
        val plan = measuredDesk?.takeIf { it.matches(w, h, detailNavigation, inspectorOpen, rightFraction, sheetFullscreen) }
            ?: StellarEngineeringWorkspaceLayout(w, h, detailNavigation, inspectorOpen, rightFraction, sheetFullscreen).also {
                measuredDesk = it
            }
        engineeringLayout = plan
        val theme = materials().theme()
        if (ResearchEffect.BACKGROUND.enabled()) {
            val status = sync.group("status")
            val read = plan.inspector ?: plan.center
            sky.draw(g, 0, 0, w, h, -1, -1, BackgroundPage.CERTIFICATION,
                StarLifterVisualState.load(status), sync.observationTick((Minecraft.getInstance().level?.gameTime ?: 0L).toDouble()),
                status.getFloat("heading"), 1f, 1f, still, if (contextMenu == null) .28f else .85f,
                StellarBackgroundRenderer.ALL, budget.quality,
                StellarBackgroundRenderer.Readable(read.left.toFloat(), read.top.toFloat(), read.right.toFloat(), read.bottom.toFloat()))
        } else fill(g, area(0, 0, w, h), theme.surface(0xff0d151f.toInt()))
        fill(g, plan.header, theme.surface(0xff17232f.toInt()))
        val headerY = if (sheetFullscreen) 5 else 6
        val identity = if (sheetFullscreen) 15 else if (plan.header.height < 40) 24 else 32
        detailIdentity = readout.identity(g, node, host, pending == node.id, 7, headerY, identity, now, still)
        val favorite = node.id in canvas.favorites
        val operations = listOf(
            Triple("desk_back", label("v4.minimize"), false),
            Triple("sheet_fullscreen", label(if (sheetFullscreen) "detail.dock" else "detail.expand"), sheetFullscreen),
            Triple("favorite_${node.id}", label(if (favorite) "v4.unfavorite" else "v4.favorite"), favorite),
            Triple("desk_inspector", label("control.details"), plan.inspector != null),
            Triple("desk_close", label("v4.close"), false))
        val toolsX = w - 6 - operations.size * 18
        for ((i, operation) in operations.withIndex()) {
            button(g, operation.first, toolsX + i * 18, headerY, 16, operation.second, marked = operation.third, iconOnly = true) {
                when (i) {
                    0 -> closeEngineeringWorkspace()
                    1 -> toggleSheet()
                    2 -> toggleFavorite(node.id)
                    3 -> {
                        if (sheetFullscreen) sheetFullscreen = false
                        detailInspector = plan.inspector == null
                    }
                    4 -> { closeEngineeringWorkspace(); collapse() }
                }
            }
        }
        val nameX = identity + 13
        val serial = "STC-TECH-" + node.id.uppercase(Locale.ROOT).replace('_', '-')
        val title = StellarResearchCanvas.name(node.id)
        val description = label("v4.department", system.title)
        val identityLine = label("v4.identity", canvas.branchTitle(host.branch), roman(node.technology.tier()), node.level)
        val certified = label(if (state.getInt("operating") >= node.technology.stage()) "v4.certified" else "v4.uncertified")
        val status = label(if (pending == node.id) "pending" else node.status)
        val brandX = w / 2
        val brandVisible = !sheetFullscreen && w >= 620
        line(g, title, nameX, headerY + 2, (if (brandVisible) brandX else toolsX) - nameX - 4, BRIGHT)
        if (!sheetFullscreen) {
            val y = headerY + 15
            val leftWidth = w - nameX - 10
            line(g, label("v4.identity_status", status, certified), nameX, y, leftWidth,
                if (node.status == "complete") GOLD else CYAN)
            if (plan.header.height >= 40) {
                line(g, Component.literal(serial), nameX, y + 12, leftWidth / 2 - 5, MUTED)
                line(g, identityLine, nameX + leftWidth / 2, y + 12, leftWidth / 2, MUTED)
                if (brandVisible) line(g, label("brand"), brandX, headerY + 2,
                    toolsX - brandX - 5, GOLD)
            }
        }
        if (mouseX in 0 until toolsX && mouseY < plan.header.bottom)
            tooltip = lines(title, label("detail.id", serial), description, identityLine, status, certified, label("brand"))

        if (detailTab !in navigationFor(node, host)) detailTab = Details.OVERVIEW
        plan.navigation?.let { navigation ->
            fill(g, navigation, theme.surface(0xff17232f.toInt()))
            val width = navigation.width.toInt() - 6
            val pages = navigationFor(node, host)
            val top = navigation.top.toInt()
            val rows = ((navigation.height - 5) / 16).toInt()
            if (rows > pages.size) {
                button(g, "desk_navigation", 3, top + 3, width, label("v4.navigation"),
                    iconOnly = plan.rail) { detailNavigation = !detailNavigation }
            }
            val offset = if (rows > pages.size) 19 else 3
            if (rows >= pages.size) for ((i, tab) in pages.withIndex()) {
                button(g, "detail_" + tab.name.lowercase(Locale.ROOT), 3, top + offset + 16 * i, width,
                    detailTitle(tab), marked = detailTab == tab && !executionMenu, iconOnly = plan.rail) { selectDetails(tab) }
            } else {
                val slot = ((navigation.height - 6) / 3).toInt().coerceIn(12, 16)
                fun turn(direction: Int) {
                    selectDetails(pages[Math.floorMod(pages.indexOf(detailTab) + direction, pages.size)])
                }
                button(g, "desk_prev", 3, top + 3, width, label("v4.previous_page"), iconOnly = plan.rail) { turn(-1) }
                button(g, "detail_${detailTab.name.lowercase(Locale.ROOT)}", 3, top + 3 + slot, width,
                    detailTitle(detailTab), marked = true, iconOnly = plan.rail) { turn(1) }
                button(g, "desk_next", 3, top + 3 + 2 * slot, width, label("v4.next_page"), iconOnly = plan.rail) { turn(1) }
            }
        }
        requestComparison(true)
        val isDiagram = !executionMenu && (detailTab == Details.SCHEMATIC || detailTab == Details.SIMULATION)
        val center = plan.center
        val beforeContent = buttons.size
        if (isDiagram) {
            drawEngineeringPlate(g, center, schematic(node, system), system, state, now, still)
        } else {
            simulation.suspend()
            details(g, center, state, engineering, pending, center.expand(-6.0))
        }
        plan.inspector?.let { inspector ->
            if (plan.floatingInspector) {
                buttons.subList(beforeContent, buttons.size).removeIf { it.area.intersect(inspector) != null }
                if (inspector.contains(mouseX.toDouble(), mouseY.toDouble())) tooltip = null
            }
            drawEngineeringInspector(g, inspector, node, system, state, now, still)
        }
        if (!sheetFullscreen) {
            val engineFooter = plan.footer
            val summary = readout.update(canvas, node, state, engineering,
                host.promotes > state.getInt("stage") && engineering.getString("prerequisite") == node.id, now)
            drawExecution(g, StellarResearchTerminalLayout(0, 0, w, h, false), node, summary,
                state.getBoolean("canManage"), host.promotes > state.getInt("stage") &&
                    engineering.getString("prerequisite") == node.id, state, engineFooter)
        }
    }

    private fun navigationFor(node: StellarResearchCanvas.Selection, host: StellarResearchGraph.Node) =
        Details.entries.filter { tab ->
            when (tab) {
                Details.RELATED -> node.technology.prerequisites().isNotEmpty() || canvas.forward.isNotEmpty()
                Details.SIMULATION -> StellarResearchVectors.hasDrawing(schematic(node,
                    StellarResearchSystems.forEffect(node.technology.effect(), host.promotes)))
                else -> true
            }
        }

    private fun schematic(node: StellarResearchCanvas.Selection, system: StellarResearchSystems.Module) =
        StellarResearchVectors.schematic(node.id, when (node.technology.effect()) {
            "speed", "transfer" -> "curvature"
            else -> system.schematic
        })

    private fun toggleFavorite(id: String) {
        if (!canvas.favorites.remove(id)) canvas.favorites.add(id)
        if (trainingGraph == null) ShanhaiUiClientConfig.researchFavorites(canvas.favorites.toList())
        trainingEvent(StellarTrainingEvent.Type.FAVORITE, id)
    }

    private fun closeEngineeringWorkspace() {
        stopPointer()
        val now = motion().nowMs()
        detailOrigin = detailIdentity.takeUnless { reduced() }
        detailIdentity = null
        if (detailOrigin != null) {
            detailReturn.snapTo(0f)
            detailReturn.blendTo(1f, now, 0, 230, SMOOTHSTEP)
            StarLifterProfile.mark("stellar.research.startup.detail_return")
        }
        document = false
        sheetFullscreen = false
        simulation.suspend()
        if (detailTab == Details.SIMULATION) detailTab = Details.SCHEMATIC
    }

    private fun drawEngineeringInspector(g: GuiGraphics, bounds: ResearchArea, node: StellarResearchCanvas.Selection,
                                         system: StellarResearchSystems.Module, state: CompoundTag, now: Long, still: Boolean) {
        fill(g, bounds, materials().theme().surface(0xff1c2936.toInt()) or 0xff000000.toInt())
        val selected = selectedPart?.module ?: system
        val x = bounds.left.toInt() + 8
        val width = bounds.width.toInt() - 16
        line(g, selected.title, x, bounds.top.toInt() + 8, width, GOLD)
        val clip = ResearchArea(x.toDouble(), bounds.top + 24, bounds.right - 8, bounds.bottom - 4)
        val key = node.id + "/" + selected.key
        if (inspectionKey != key) {
            inspectionKey = key
            inspectionMotion.scrollTo(0.0, now, true)
        }
        inspectionMotion.advance(now, still)
        var row = clip.top.toInt() - inspectionScroll.offset().roundToInt()
        scissor(g, clip) {
            fun paragraph(text: Component, color: Int = MUTED) {
                row += wrap(g, text, x, row, width, color) + 5
            }
            paragraph(label("system.mechanism.${selected.key}"), BRIGHT)
            if (state.contains("online")) {
                val status = machineStatus(state, selected)
                paragraph(label("v4.live_data"), CYAN)
                paragraph(label("system.state.$status"), if (status == "limited") ALERT else CYAN)
                for ((i, value) in StellarResearchSystems.values(selected, state).withIndex()) {
                    val y = row
                    paragraph(value)
                    button(g, "inspect_copy_$i", x, y, width, label("hud.copy"), height = (row - y - 4).coerceAtLeast(10),
                        clip = clip, quiet = true) { Minecraft.getInstance().keyboardHandler.clipboard = value.string }
                }
            }
            for (id in node.technology.prerequisites().filter {
                canvas.graph.byId[it]?.let { tech -> StellarResearchSystems.forEffect(tech.effect, tech.promotes) == selected } == true
            }) {
                button(g, "inspect_tech_$id", x, row, width, StellarResearchCanvas.name(id), clip = clip) { focusLinked(id) }
                row += 16
            }
        }
        inspectionScroll.resize(clip.height, (row - clip.top + inspectionScroll.offset()).coerceAtLeast(0.0))
        val height = clip.height.toInt()
        if (inspectionScroll.maxOffset() > 0) {
            val top = clip.top.toInt() + inspectionScroll.thumbTop(height)
            g.fill(clip.right.toInt() + 3, top, clip.right.toInt() + 5, top + inspectionScroll.thumbHeight(height), CYAN)
        }
    }

    private fun drawEngineeringPlate(g: GuiGraphics, bounds: ResearchArea, id: String, system: StellarResearchSystems.Module,
                                     state: CompoundTag, now: Long, still: Boolean) {
        val modeSimulation = detailTab == Details.SIMULATION
        val parts = StellarResearchVectors.parts(id)
        simulationDuration = maxOf(1, parts.size) * StellarSchematicPlayback.STAGE_SECONDS
        if (modeSimulation && !simulationLive && timelineDrag == null) {
            if (simulation.sample(now, simulationDuration)) playControlSound(StarLifterTerminalSounds.SUCCESS, 1.12f)
        } else simulation.suspend()
        val x = bounds.left.toInt() + 6
        val y = bounds.top.toInt() + 5
        val width = bounds.width.toInt() - 12
        val left = bounds.left + 3
        val right = bounds.right - 3
        val plateBottom = bounds.bottom - if (modeSimulation) 39 else 17
        val plateTop = bounds.top + if (diagramSettings && bounds.height >= 128) 57.0 else 23.0
        val viewport = ResearchArea(left, plateTop, right, maxOf(plateTop + 4, plateBottom))
        val world = StellarSchematicView(viewport)
        schematicView = world
        sheetViewport = viewport
        val limited = still || budget.quality == 0
        sheetCamera.advance(now, limited)
        val plate = world.plate(sheetCamera)
        val elapsed = (now - sheetStarted).coerceAtLeast(0)
        val reveal = if (limited || modeSimulation) 1.0
            else (elapsed * ShanhaiUiClientConfig.researchMotion() / 740.0).coerceIn(0.0, 1.0)
        val exploded = sheetMotion.sample(now, limited).toDouble().coerceIn(0.0, 1.0)
        val stage = (simulation.time / StellarSchematicPlayback.STAGE_SECONDS).toInt().coerceAtMost(parts.lastIndex.coerceAtLeast(0))
        val shownPart = if (modeSimulation && !simulationLive) parts.getOrNull(stage) else selectedPart
        val gridColor = materials().theme().border(0x50304655)
        scissor(g, viewport) {
            if (diagramGrid) {
                val ink = ResearchInk(g)
                val step = 16 * world.unit * sheetCamera.pose.scale
                val tick = if (step < 12) step * kotlin.math.ceil(12 / step) else step
                fun first(start: Double, center: Double) = center + kotlin.math.floor((start - center) / tick) * tick
                var gx = first(viewport.left, world.x(sheetCamera, 0.0))
                while (gx < viewport.right) {
                    ink.line(gx, viewport.top, gx, viewport.bottom, gridColor, .5)
                    gx += tick
                }
                var gy = first(viewport.top, world.y(sheetCamera, 0.0))
                while (gy < viewport.bottom) {
                    ink.line(viewport.left, gy, viewport.right, gy, gridColor, .5)
                    gy += tick
                }
            }
            StarLifterProfile.begin("stellar.research.motion.schematic", true).use {
                StellarResearchVectors.drawing(g, id, plate.left, plate.top, plate.width, viewport, reveal, exploded,
                    vector = true, layers = diagramLayers)
            }
            if (reveal >= .55 && exploded < .15) {
                val ink = ResearchInk(g)
                val zoom = sheetCamera.pose.scale
                val labels = if (!diagramLabels) false else plate.width >= 154 || zoom >= 1.15
                val near = zoom >= 1.3
                val pulsePart = if (modeSimulation && !simulationLive) parts.getOrNull(stage) else null
                if (diagramFlow && pulsePart != null && stage > 0) {
                    val previous = parts[stage - 1]
                    val fromX = world.x(sheetCamera, previous.x - 128.0)
                    val fromY = world.y(sheetCamera, previous.y - 64.0)
                    val toX = world.x(sheetCamera, pulsePart.x - 128.0)
                    val toY = world.y(sheetCamera, pulsePart.y - 64.0)
                    val flow = StellarResearchSystems.flow(previous.module, pulsePart.module)
                    val phase = if (still) 1.0 else
                        (simulation.time / StellarSchematicPlayback.STAGE_SECONDS - stage).coerceIn(0.0, 1.0)
                    ink.arrow(toX, toY, toX - fromX, toY - fromY, flow.color)
                    ink.mark(fromX + (toX - fromX) * phase, fromY + (toY - fromY) * phase, 2.6, flow.color)
                }
                for ((index, part) in parts.withIndex()) {
                    val px = world.x(sheetCamera, part.x - 128.0)
                    val py = world.y(sheetCamera, part.y - 64.0)
                    if (!viewport.contains(px, py)) continue
                    val color = if (part == shownPart) GOLD else CYAN
                    val hitX = px.roundToInt() - 5
                    val hitY = py.roundToInt() - 5
                    ink.mark(px, py, if (part == shownPart) 4.0 else 2.8, color)
                    button(g, "sheet_part_${part.module.key}_$index", hitX, hitY, 11, part.module.title,
                        clip = viewport, height = 11, quiet = true) {
                        val click = motion().nowMs()
                        if (selectedPart == part && lastPartClick >= 0 && click - lastPartClick < 350) {
                            sheetCamera.focus(part.x - 128.0, part.y - 64.0, maxOf(1.65, sheetCamera.pose.scale), limited)
                        }
                        selectedPart = part
                        lastPartClick = click
                        if (engineeringLayout?.floatingInspector == false) detailInspector = true
                        playControlSound(StarLifterTerminalSounds.FOCUS, 1.12f)
                    }
                    if (mouseX in hitX until hitX + 11 && mouseY in hitY until hitY + 11 &&
                        viewport.contains(mouseX.toDouble(), mouseY.toDouble()))
                        tooltip = lines(part.module.title, label("system.mechanism.${part.module.key}"))
                    if (labels) {
                        val slots = (parts.size + 1) / 2
                        val lane = (plate.width / slots).coerceAtMost(viewport.width / slots)
                        val labelLeft = (plate.cx - lane * slots / 2 + (index / 2) * lane).roundToInt()
                        val labelY = if (index % 2 == 0) maxOf(viewport.top + 2, plate.top).roundToInt()
                            else minOf(viewport.bottom - 10, plate.bottom - 10).roundToInt()
                        val labelX = maxOf(labelLeft, viewport.left.toInt() + 2)
                        val labelWidth = (minOf(labelLeft + lane, viewport.right - 2) - labelX).toInt() - 3
                        if (labelWidth >= 20) {
                            val jointY = if (index % 2 == 0) labelY + 10.0 else labelY - 1.0
                            val turnX = px + ((labelX + 4) - px).coerceIn(-15.0, 15.0)
                            val turnY = jointY + if (index % 2 == 0) 11.0 else -11.0
                            val leadColor = StellarResearchGraphRenderer.alpha(color, if (part == shownPart) 220 else 148)
                            ink.line(px, py, px, turnY, leadColor, .95)
                            ink.line(px, turnY, turnX, jointY, leadColor, .95)
                            ink.line(turnX, jointY, (labelX + 4).toDouble(), jointY, leadColor, .95)
                            line(g, if (near) label("v4.callout", index + 1, part.module.title) else part.module.title,
                                labelX, labelY, labelWidth, color)
                        }
                    }
                }
            }
            diagramBox?.let {
                fill(g, it, 0x3354b9c5)
                g.renderOutline(it.left.toInt(), it.top.toInt(), it.width.toInt(), it.height.toInt(), CYAN)
            }
        }
        val capture = minOf(16, (width - 12) / 8 - 2).coerceAtLeast(14)
        var tool = x
        fun command(id: String, text: Component, marked: Boolean = false, action: () -> Unit) {
            button(g, id, tool, y, capture, text, marked = marked, iconOnly = true, action = action)
            tool += capture + 2
        }
        command("sheet_minus", label("v4.zoom_out")) { zoomSheet(-1.0) }
        command("sheet_plus", label("v4.zoom_in")) { zoomSheet(1.0) }
        command("sheet_fit", label("control.fit")) { sheetCamera.focus(0.0, 0.0, 1.0, limited) }
        command("sheet_settings", label("v4.layers"), diagramSettings) { diagramSettings = !diagramSettings }
        command("sheet_map", label("v4.minimap"), diagramMap) { diagramMap = !diagramMap }
        if (StellarResearchVectors.canExplode(id)) {
            command("sheet_explode", label(if (sheetExploded) "motion.assembled" else "motion.exploded"), sheetExploded) {
                sheetExploded = !sheetExploded
                sheetMotion.blendTo(if (sheetExploded) 1f else 0f, motion().nowMs(), 0, 290, SMOOTHSTEP)
            }
        }
        if (!modeSimulation) command("sheet_simulate", label("detail.simulation")) { selectDetails(Details.SIMULATION) }
        else command("sheet_live", label(if (simulationLive) "v4.demonstration" else "v4.live_data"), simulationLive) {
            simulationLive = !simulationLive
            simulation.suspend()
        }
        line(g, Component.literal("${(sheetCamera.pose.scale * 100).roundToInt()}%"), tool + 4, y + 3,
            (bounds.right - tool - 10).toInt(), MUTED)
        if (diagramSettings) {
            fill(g, area(x - 3, y + 16, width + 6, 35), materials().theme().surface(0xff17232f.toInt()) or 0xff000000.toInt())
            var slot = width / 3
            button(g, "sheet_grid", x, y + 17, slot - 2, label("v4.grid"), marked = diagramGrid) { diagramGrid = !diagramGrid }
            button(g, "sheet_labels", x + slot, y + 17, slot - 2, label("v4.annotations"), marked = diagramLabels) { diagramLabels = !diagramLabels }
            button(g, "sheet_flow", x + slot * 2, y + 17, slot - 2, label("v4.streams"), marked = diagramFlow) { diagramFlow = !diagramFlow }
            slot = width / 4
            for ((index, layer) in listOf("housing", "components", "circuits", "dimensions").withIndex()) {
                val bit = 1 shl index
                button(g, "sheet_layer_$layer", x + slot * index, y + 33, slot - 2, label("v4.layer.$layer"),
                    marked = diagramLayers and bit != 0) { diagramLayers = diagramLayers xor bit }
            }
        }
        if (diagramMap && viewport.width >= 120 && viewport.height >= 68) drawEngineeringMinimap(g, world, parts)
        if (modeSimulation) drawSimulationControls(g, bounds, width, x, shownPart, state)
        else {
            val captionY = bounds.bottom.toInt() - 12
            line(g, label("v4.concept", system.title), x, captionY, width, MUTED)
            if (mouseX in x until x + width && mouseY in captionY until captionY + 10)
                tooltip = label("v4.schematic_controls")
        }
    }

    private fun drawEngineeringMinimap(g: GuiGraphics, world: StellarSchematicView,
                                       parts: List<StellarResearchSchematicParts.Part>) {
        val view = world.viewport
        val x = view.right.toInt() - 79
        val y = view.bottom.toInt() - 42
        val map = area(x, y, 76, 38)
        fill(g, map, 0xff17232f.toInt())
        val ink = ResearchInk(g)
        for (part in parts) ink.mark(x + map.width * part.x / 256, y + map.height * part.y / 128, 1.9, CYAN)
        val visible = sheetCamera.visible(world.cameraSpace)
        val window = ResearchArea(x + (visible.left + 128) * map.width / 256, y + (visible.top + 64) * map.height / 128,
            x + (visible.right + 128) * map.width / 256, y + (visible.bottom + 64) * map.height / 128)
        window.intersect(map)?.let {
            g.renderOutline(it.left.toInt(), it.top.toInt(), it.width.toInt(), it.height.toInt(), GOLD)
        }
        button(g, "sheet_map_jump", x, y, map.width.toInt(), label("v4.minimap"), height = map.height.toInt(), quiet = true) {
            val targetX = mouseX.toDouble().takeIf { map.contains(it, mouseY.toDouble()) } ?: map.cx
            val targetY = mouseY.toDouble().takeIf { map.contains(mouseX.toDouble(), it) } ?: map.cy
            sheetCamera.focus((targetX - x) * 256 / map.width - 128, (targetY - y) * 128 / map.height - 64,
                immediate = reduced())
        }
    }

    private fun drawSimulationControls(g: GuiGraphics, bounds: ResearchArea, width: Int, x: Int,
                                       part: StellarResearchSchematicParts.Part?, state: CompoundTag) {
        val y = bounds.bottom.toInt() - 34
        if (simulationLive) {
            line(g, label("v4.live_data"), x, y, width, CYAN)
            val status = machineStatus(state, part?.module ?: StellarResearchSystems.Module.LEDGER)
            line(g, label("system.state.$status"), x, y + 12, width, if (status == "running") CYAN else MUTED)
            val duration = state.getInt("harvestDuration")
            if (duration > 0) {
                val current = state.getInt("progress").coerceIn(0, duration)
                val end = x + (current.toLong() * width / duration).toInt()
                g.fill(x, y + 24, x + width, y + 26, 0xff304655.toInt())
                if (end > x) g.fill(x, y + 24, end, y + 26, CYAN)
                if (mouseX in x until x + width && mouseY in (y + 22)..(y + 28))
                    tooltip = Component.translatable(StarLifterTerminal.TEXT + "recipe.progress", current, duration, duration - current)
            }
            return
        }
        val duration = simulationDuration
        val status = part?.module?.title ?: detailTitle(Details.SIMULATION)
        line(g, label("v4.simulation_status", status), x, y, width, MUTED)
        val buttonsY = y + 13
        button(g, if (simulation.playing) "sheet_pause" else "sheet_play", x, buttonsY, 16,
            label(if (simulation.playing) "motion.pause" else "motion.resume"), iconOnly = true) {
            simulation.toggle(duration)
            playControlSound(if (simulation.playing) StarLifterTerminalSounds.ENABLE else StarLifterTerminalSounds.DISABLE, 1.05f)
        }
        button(g, "sheet_replay", x + 18, buttonsY, 16, label("motion.replay"), iconOnly = true) { simulation.replay(duration) }
        button(g, "sheet_step", x + 36, buttonsY, 16, label("motion.step"), iconOnly = true) { simulation.step(duration) }
        button(g, "sheet_rate", x + 54, buttonsY, 34, Component.literal("${simulation.rate}×")) { simulation.cycleRate() }
        button(g, "sheet_loop", x + 90, buttonsY, 16, label("v4.loop"), marked = simulation.looping, iconOnly = true) {
            simulation.looping = !simulation.looping
        }
        val track = area(x + 112, buttonsY, width - 112, 14)
        timelineTrack = track
        val progress = (track.width * (simulation.time / duration)).roundToInt()
        g.fill(track.left.toInt(), buttonsY + 7, track.right.toInt(), buttonsY + 9, 0xff304655.toInt())
        g.fill(track.left.toInt(), buttonsY + 7, track.left.toInt() + progress, buttonsY + 9, CYAN)
        g.fill(track.left.toInt() + progress - 1, buttonsY + 3, track.left.toInt() + progress + 1, buttonsY + 13, BRIGHT)
        if (track.contains(mouseX.toDouble(), mouseY.toDouble())) tooltip = label("v4.seek")
    }

    private fun machineStatus(state: CompoundTag, part: StellarResearchSystems.Module) = when {
        !state.getBoolean("online") -> "offline"
        moduleLimit(part, state.getString("limit")) -> "limited"
        part == StellarResearchSystems.Module.OMEGA && state.getInt("operating") < 14 -> "locked"
        !state.getBoolean("working") || state.getInt("progress") <= 0 || StellarCaptureSupply.millenniumBlocked(state) -> "standby"
        else -> "running"
    }

    private fun layout(w: Int, h: Int): Layout {
        val top = if (immersive) 0 else if (trainingGraph == null) 64 else TRAINING_GRAPH_TOP
        val bottom = (h - if (immersive) 0 else 25).coerceAtLeast(top + 1)
        val floating = w < 640 || h < 220
        val showLeft = !document && !immersive && h >= 144 &&
                if (floating) floatingPane == Pane.NAVIGATION else leftEnabled
        val showRight = !immersive && h >= 122 &&
                (document || if (floating) floatingPane == Pane.INSPECTOR else rightEnabled)
        val navigation = if (floating) minOf(176, w * 46 / 100) else ((leftFraction ?: .145) * w).roundToInt()
        val inspector = when {
            document -> w - 12
            floating -> rightFraction?.let { (it.coerceIn(.26, .65) * w).roundToInt() }
                ?: minOf(295, w * 67 / 100)
            else -> ((rightFraction?.coerceIn(.20, .39) ?: .25) * w).roundToInt()
        }
        val left = if (showLeft) area(6, top + 4, navigation, bottom - top - 8) else null
        val inspectorTop = if (immersive || trainingGraph != null) top + 4
            else StellarResearchTerminalLayout.inspectorTop(h, top)
        val right = if (showRight) area(w - inspector - 6, inspectorTop, inspector, bottom - inspectorTop - 4) else null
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
        if (glassReady) glass.panel(g, 0, 0, w, 42, Material.FROSTED, 0f)
        else fill(g, area(0, 0, w, 42), 0xf00b1526.toInt())
        g.fill(0, 41, w, 42, 0xff314b66.toInt())
        val controlWidth = if (w < 380) 40 else 52
        val searchWidth = (w / 4).coerceIn(58, 205)
        val searchX = (w - searchWidth - 2 * (controlWidth + 4) - 6).coerceAtLeast(10)
        val titleX = titlePosition(w)
        line(g, label("workspace"), titleX, 5, searchX - titleX - 7, GOLD)
        val brand = label("brand")
        line(g, if (Minecraft.getInstance().font.width(brand) > searchX - titleX - 7)
            UuhiIdentity.wordmark(UuhiIdentity.Scale.COMPACT) else brand, titleX, 18, searchX - titleX - 7, MUTED)
        if (mouseX < searchX && mouseY < 26) tooltip = lines(label("workspace"), brand)
        val searchBounds = area(searchX, 5, searchWidth, 14)
        searchBar = searchBounds
        if (trainingGraph != null) trainingSearch = searchBounds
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
        val cells = if (w >= 565) listOf(stats, points, parallel, label("hud.completion", canvas.completed, canvas.graph.researchCount))
            else listOf(stats, points, parallel)
        val cellWidth = (w - 16) / cells.size
        for ((index, value) in cells.withIndex()) {
            val from = startup.protocol && !startupReduced && index == 1 && presented < 1f
            if (!from) line(g, value, 8 + index * cellWidth, 30, cellWidth - 5, if (index == 1) GOLD else BRIGHT)
            else {
                // Use the same synchronized balance and status cell throughout the handoff.
                val t = StellarResearchStartup.ease(startup.section(.68, .90))
                val target = 8 + index * cellWidth
                val font = Minecraft.getInstance().font
                val startX = (w - font.width(value)) / 2
                val startY = (viewLayout?.area?.cy?.toInt() ?: 58) + 14
                val opacity = (255 * startup.section(.64, .75)).roundToInt()
                if (t >= 1.0) line(g, value, target, 30, cellWidth - 5, GOLD)
                else if (opacity > 8) {
                    startupArt.balance = StellarResearchStartupArt.Balance(value,
                        (startX + (target - startX) * t).roundToInt(), (startY + (30 - startY) * t).roundToInt(), opacity)
                }
            }
        }
        button(g, "copy_balance", 8 + cellWidth, 27, cellWidth - 3, label("hud.copy"), quiet = true) {
            Minecraft.getInstance().keyboardHandler.clipboard = amount.toString()
        }
        if (mouseY in 25..42 || mouseX >= searchX && mouseY in 17..26) {
            val details = lines(stats, label("balance", format(amount)), label("rate", format(rate)),
                label("hud.parallel", format(theory), format(actual)), label("capacity", format(state.getLong("parallelCap"))),
                label("system.bottleneck", limit), label("hud.completion", canvas.completed, canvas.graph.researchCount),
                label("hud.copy"))
            tooltip = StellarCaptureSupply.millenniumHint(state)?.let { lines(details, it) } ?: details
        }
    }

    private fun drawSearchChoices(g: GuiGraphics, w: Int, h: Int, state: CompoundTag,
                                  engineering: CompoundTag, certificates: CompoundTag) {
        val bar = searchBar ?: return
        if (!canvas.searching()) return
        val choices = canvas.searchChoices()
        val rowHeight = 25
        val limit = ((h - bar.bottom.toInt() - 10) / rowHeight).coerceIn(1, 6)
        val first = (canvas.searchChoice - limit + 1).coerceAtLeast(0)
        val width = maxOf(bar.width.toInt(), 164).coerceAtMost(w - 12)
        val x = bar.left.toInt().coerceIn(6, w - width - 6)
        val y = bar.bottom.toInt() + 1
        val rows = choices.drop(first).take(limit)
        val popup = area(x, y, width, if (rows.isEmpty()) 19 else rows.size * rowHeight + 4)
        searchPopup = popup
        fill(g, popup, 0xff122033.toInt())
        g.fill(x, y, x + width, y + 1, CYAN)
        if (rows.isEmpty()) {
            line(g, label("search_empty"), x + 5, y + 6, width - 10, MUTED)
            return
        }
        for ((index, node) in rows.withIndex()) {
            val top = y + 2 + index * rowHeight
            val title = StellarResearchCanvas.name(node.id)
            val detail = searchStatus(node, state, engineering, certificates)
            button(g, "search_result_${node.id}", x + 2, top, width - 4, title, height = rowHeight - 1,
                marked = first + index == canvas.searchChoice) { chooseSearch(node) }
            line(g, detail, x + 17, top + 14, width - 23, CYAN)
            if (popup.contains(mouseX.toDouble(), mouseY.toDouble()) && mouseY in top until top + rowHeight)
                tooltip = lines(title, detail)
        }
    }

    private fun searchStatus(node: StellarResearchGraph.Node, state: CompoundTag, engineering: CompoundTag,
                             certificates: CompoundTag): Component {
        if (node.engineeringNode) {
            val status = canvas.certificate(node.id)
            val title = evolution("cert.state." + status.name.lowercase(Locale.ROOT))
            val role = engineering.getList("roles", Tag.TAG_COMPOUND.toInt()).filterIsInstance<CompoundTag>()
                .firstOrNull { it.getString("role") == node.definition.role }
            val active = status == StellarEngineeringCertification.State.AVAILABLE ||
                status == StellarEngineeringCertification.State.FAILED || status == StellarEngineeringCertification.State.INVALIDATED
            val blocker = when {
                active && state.contains("stage") && node.stage == engineering.getInt("stage") &&
                    role != null && role.getInt("missing") > 0 -> evolution("cert.candidate")
                certificates.getString("selected") == node.id -> {
                    val conditions = certificates.getList("conditions", Tag.TAG_COMPOUND.toInt()).filterIsInstance<CompoundTag>()
                    StellarResearchGuidance.blockingRows(conditions).asSequence().map(conditions::get)
                        .firstOrNull { it.getString("metric").isNotEmpty() }
                        ?.let { evolution("cert.metric." + it.getString("metric"), certificateReference(it)) }
                }
                else -> null
            }
            return if (blocker == null || blocker.string == title.string) title else linesInline(title, blocker)
        }
        val status = canvas.status(node.id)
        val title = label(status.key)
        return when (status) {
            StellarResearchCanvas.Status.DEPENDENCIES -> node.dependencies.firstOrNull { canvas.level(it) == 0 }
                ?.let { linesInline(title, StellarResearchCanvas.name(it)) } ?: title
            StellarResearchCanvas.Status.POINTS -> state.getString("research").toBigIntegerOrNull()?.let {
                linesInline(title, label("next_step.points_gap", format((canvas.cost(node.id) - it).max(BigInteger.ZERO))))
            } ?: title
            StellarResearchCanvas.Status.STAGE, StellarResearchCanvas.Status.STRUCTURE ->
                linesInline(title, Component.literal(stage(node.stage)))
            else -> title
        }
    }

    private fun linesInline(first: Component, second: Component): Component =
        Component.empty().append(first).append(" · ").append(second)

    private fun chooseSearch(node: StellarResearchGraph.Node) {
        canvas.finishSearch()
        searchPopup = null
        if (trainingGraph == null && mode == View.SYSTEM)
            setView(if (node.engineeringNode) View.ENGINEERING else View.STELLAR)
        togglePane(Pane.INSPECTOR, true)
        canvas.focus(node.id, viewLayout?.takeIf { it.floating }?.right?.left?.times(.5))
        selectedCue()
    }

    private fun titlePosition(w: Int): Int {
        val controls = if (w < 380) 40 else 52
        val search = (w / 4).coerceIn(58, 205)
        return if (w - search - 2 * (controls + 4) - 6 > 120) 32 else 9
    }

    private fun drawViewTabs(g: GuiGraphics, w: Int, state: CompoundTag) {
        g.fill(0, 42, w, 63, 0xff101b29.toInt())
        val width = minOf(112, (w - 12) / 6).coerceAtLeast(1)
        for (kind in View.entries) {
            val key = kind.name.lowercase(Locale.ROOT)
            button(g, "view_$key", 6 + kind.ordinal * width, 45, width - 2, label("view.$key"), marked = mode == kind) {
                if (kind == mode) trainingEvent(StellarTrainingEvent.Type.VIEW, key)
                else setView(kind)
            }
        }
        button(g, "current_stage", 6 + View.entries.size * width, 45, width - 2, label("view.current"),
            enabled = state.contains("stage")) {
            if (mode == View.SYSTEM) setView(View.ROUTE)
            canvas.focusStage(state.getInt("stage"))
        }
        button(g, "orientation_entry", 6 + 5 * width, 45, width - 2,
            StellarTrainingDesk.text(if (trainingGraph == null) "title_short" else "return_desk")) {
            if (!trainingClose()) showTraining()
        }
        val controlsX = 10 + 6 * width
        val extra = w - controlsX - 6
        if (extra >= 56 && mode != View.SYSTEM) {
            val linksWidth = minOf(extra, 105)
            button(g, "graph_links", controlsX, 45, linksWidth,
                label(if (canvas.showAllLinks) "links.full" else "links.guided"), marked = canvas.showAllLinks) {
                canvas.showAllLinks = !canvas.showAllLinks
            }
        }
        if (extra >= 180 && mode == View.ENGINEERING) {
            val key = canvas.scope.name.lowercase(Locale.ROOT)
            button(g, "graph_scope", controlsX + 109, 45, minOf(extra - 109, 106),
                label("scope.$key"), marked = canvas.scope != StellarResearchCanvas.Scope.ALL) {
                cycleScope()
            }
        } else if (extra >= 164 && mode != View.SYSTEM && mode != View.ENGINEERING) {
            val filter = canvas.statusFilter
            button(g, "graph_filter", controlsX + 109, 45, minOf(extra - 109, 108), label("view.filter", label(filter?.key ?: "view.filter_all")),
                marked = filter != null) { cycleFilter() }
        }
    }

    private fun setView(view: View, announce: Boolean = true) {
        if (view == mode) return
        diagnosisOpen = view == View.SYSTEM && canvas.graph.byId[canvas.selected]?.engineeringNode == true
        val fromSystem = mode == View.SYSTEM
        if (view == View.SYSTEM) {
            val graph = canvas.graph
            val viewport = canvas.view
            previousSystemLayout = graph.nodes.asSequence().mapNotNull { node ->
                val x = canvas.screenX(node)
                val y = canvas.screenY(node)
                if (!viewport.contains(x, y)) null else
                    StellarResearchSystems.forEffect(node.effect, node.promotes) to ResearchArea(x - 15, y - 7, x + 15, y + 7)
            }.groupBy({ it.first }, { it.second }).mapValues { (_, candidates) ->
                candidates.minBy { kotlin.math.hypot(it.cx - viewport.cx, it.cy - viewport.cy) }
            }
            systemChanged = motion().nowMs()
        }
        mode = view
        if (announce) trainingEvent(StellarTrainingEvent.Type.VIEW, view.name.lowercase(Locale.ROOT))
        document = false
        sheetFullscreen = false
        contextMenu = null
        resetDetails()
        view.projection?.let { canvas.project(it, animate = !fromSystem) }
        if (fromSystem) canvas.expandModules(systemLayout, motion().nowMs())
        presentation.cameraTaken = true
    }

    private fun cycleScope() {
        val scopes = StellarResearchCanvas.Scope.entries
        canvas.scope = scopes[(canvas.scope.ordinal + 1) % scopes.size]
        trainingEvent(StellarTrainingEvent.Type.FILTER, "scope")
    }

    private fun cycleFilter() {
        val filters = listOf(null, StellarResearchCanvas.Status.AVAILABLE, StellarResearchCanvas.Status.COMPLETE,
            StellarResearchCanvas.Status.REPEATABLE, StellarResearchCanvas.Status.STRUCTURE)
        canvas.statusFilter = filters[(filters.indexOf(canvas.statusFilter) + 1) % filters.size]
        trainingEvent(StellarTrainingEvent.Type.FILTER, "status")
    }

    private fun bottleneck(key: String): Component = label("system.limit." + when (key) {
        "request", "input", "output", "energy", "reserve", "sequence", "millennium" -> key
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
        val available = state.getBoolean("online") && state.getBoolean("working") && !StellarCaptureSupply.millenniumBlocked(state)
        val inProgress = available && state.getInt("progress") > 0
        val completed = settlementAt >= 0 && now - settlementAt < 980
        val limit = state.getString("limit")
        scissor(g, chart) {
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
            g.flush()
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
        StellarResearchSystems.Module.RESEARCH -> limit == "millennium"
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
        }
        prepareReading("module/${module.key}", body.height, motion().nowMs(), reduced())
        var y = body.top.toInt() - detailsScroll
        scissor(g, body) {
            fun text(value: Component, color: Int = MUTED) { y += wrap(g, value, x, y, w, color) + 3 }
            val condition = machineStatus(state, module)
            text(label("system.state.$condition"), if (condition == "limited") ALERT else CYAN)
            if (module == StellarResearchSystems.Module.RESEARCH) {
                StellarCaptureSupply.millenniumHint(state)?.let { text(it, if (condition == "limited") ALERT else GOLD) }
            }
            val image = minOf(w.toDouble(), 244.0)
            if (StellarResearchVectors.drawing(g, module.schematic, x.toDouble(), y.toDouble(), image)) y += (image * .5).toInt() + 5
            text(label("system.mechanism.${module.key}"))
            for (value in StellarResearchSystems.values(module, state)) text(value, BRIGHT)
            module.role?.let { name ->
                val roles = engineering.getList("roles", Tag.TAG_COMPOUND.toInt())
                val role = roles.filterIsInstance<CompoundTag>().firstOrNull { it.getString("role") == name }
                if (role != null) text(label("role", evolution("engineering.role.$name"), role.getInt("coverage"), role.getInt("missing")))
            }
            val related = canvas.graph.nodes.filter { StellarResearchSystems.forEffect(it.effect, it.promotes) == module }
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
        return StellarResearchTerminalNumbers.interpolate(balanceBefore, balanceTarget, now - balanceStarted, 350)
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
                    "details" -> {
                        val opening = !document && viewLayout?.right == null
                        togglePane(Pane.INSPECTOR)
                        if (opening && trainingGraph == null && canvas.selection() != null) {
                            PersonnelTraining.observe("research_node")
                        }
                    }
                    "fit" -> if (mode == View.SYSTEM) systemCamera.focus(0.0, 0.0, 1.0) else canvas.overview()
                    "home" -> { if (mode == View.SYSTEM) setView(View.STELLAR); canvas.focusResearch() }
                    "next" -> { if (mode == View.SYSTEM) setView(View.STELLAR); canvas.nextAvailable() }
                    "path" -> {
                        canvas.pathEnabled = !canvas.pathEnabled
                        trainingEvent(StellarTrainingEvent.Type.DEPENDENCY, canvas.selected)
                        researchSound(if (canvas.pathEnabled) StarLifterTerminalSounds.TREE_ROUTE
                            else StarLifterTerminalSounds.TREE_BACK, 1f)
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
        button(g, "orientation_assistant", x, y + 32, width, guideText("goal_title"), marked = panel == Panel.ORIENTATION) {
            showPanel(Panel.ORIENTATION)
        }
        val content = area(x, y + 51, width, (bounds.bottom.toInt() - y - 56).coerceAtLeast(1))
        val body = ArrayList<Pair<Component, (() -> Unit)?>>()
        if (trainingGraph == null && panel == Panel.BRANCHES && sync.group("evolution").hasUUID("star")) {
            val state = sync.group("evolution")
            trainingDesk?.practice(state, sync.group("evolutionCertification"))?.let { practice ->
                body.add(practice.label to { openCertification(practice.certification) })
                if (practice.complete && ShanhaiUiClientConfig.humanisticPrompts()) {
                    EngineeringRecognition.lines(Event.FIELD_PRACTICE, practice.stage).forEach { body.add(it to null) }
                }
            }
        }
        val branchStart = body.size + 1
        when (panel) {
            Panel.BRANCHES -> {
                body.add(label("all_branches") to { canvas.focusBranch(null) })
                for (branch in StellarResearchGraph.Branch.entries) {
                    val title = label("branch." + branch.name.lowercase(Locale.ROOT)).copy()
                        .withStyle { style -> style.withColor(branch.color and 0xffffff) }
                    body.add(title to { canvas.focusBranch(branch) })
                }
                body.add(evolution("engineering.title") to { openCertification("") })
            }
            Panel.QUEUE -> {
                val paused = research.getBoolean("paused")
                val response = sync.response(Command.EVOLUTION_QUEUE_PAUSE)
                val toggle = if (response?.pending() == true || !sync.group("evolution").getBoolean("canManage")) null
                    else { { submit(Command.EVOLUTION_QUEUE_PAUSE, "", 0, !paused) } }
                body.add(label(if (paused) "resume_queue" else "pause_queue") to toggle)
                if (response != null) body.add(operationReply(response.message()) to null)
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
                    archive.get("SourcePosition")?.let { tag ->
                        GlobalPos.CODEC.parse(NbtOps.INSTANCE, tag).result().ifPresent { site ->
                            body.add(StellarEngineeringInspection.readout("site", site.dimension().location().toString(),
                                site.pos().toShortString()) to null)
                        }
                    }
                    body.add(StellarResearchPresentation.dialogue(archive) to null)
                    if (archive.contains("PreviousStage") && archive.contains("Stage")) {
                        body.add(StellarResearchPresentation.legacy("archive.stage",
                            stage(archive.getInt("PreviousStage")), stage(archive.getInt("Stage"))) to null)
                    }
                    if (archive.contains("GameTime") && archive.contains("Points")) {
                        body.add(StellarResearchPresentation.legacy("archive.time",
                            archive.getLong("GameTime"), archive.getString("Points")) to null)
                    }
                    if (archive.contains("PreviousCap") && archive.contains("Cap")) {
                        body.add(StellarResearchPresentation.legacy("archive.capacity",
                            archive.getLong("PreviousCap"), archive.getLong("Cap")) to null)
                    }
                    val grants = archive.getList("Technology", Tag.TAG_STRING.toInt())
                    body.add(StellarResearchPresentation.legacy("archive.technologies", grants.size) to null)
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
            Panel.ORIENTATION -> {
                val state = sync.group("evolution")
                val engineering = sync.group("evolutionEngineering")
                orientation?.takeIf { it.coaching }?.step?.let {
                    body.add(guideText("tracking", Component.translatable(it.title)) to null)
                }
                val goal = orientationGoal(state, engineering, research, sync.group("evolutionCertification"))
                if (goal != null) {
                    body.add(guideText("target", stage(goal.stage)) to null)
                    for (blocker in goal.blockers) body.add(orientationBlocker(blocker) to { focusOrientation(blocker.node) })
                }
                body.add(guideText("entry") to { openGuide() })
            }
        }
        val font = Minecraft.getInstance().font
        val heights = body.mapIndexed { index, (title, action) ->
            when {
                action == null -> font.split(title, width - 4).size * 10 + 4
                panel == Panel.BRANCHES && index >= branchStart -> 25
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
                        val branch = if (panel == Panel.BRANCHES)
                            StellarResearchGraph.Branch.entries.getOrNull(index - branchStart) else null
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

    private fun drawIdentity(g: GuiGraphics, plan: StellarResearchTerminalLayout, node: StellarResearchCanvas.Selection,
                             host: StellarResearchGraph.Node, operating: Int, pending: String, now: Long, still: Boolean) {
        val x = plan.x
        val y = plan.y
        val width = plan.width
        val key = if (pending == node.id) "pending" else node.status
        val certified = operating >= node.technology.stage()
        val status = label(key)
        val title = StellarResearchCanvas.name(node.id)
        val profile = label("v4.identity", canvas.branchTitle(host.branch), roman(node.technology.tier()), node.level)
        val serial = "STC-TECH-" + node.id.uppercase(Locale.ROOT).replace('_', '-')
        val code = label("detail.id", serial)
        val department = label("v4.department", StellarResearchSystems.forEffect(node.technology.effect(), host.promotes).title)
        val accreditation = label(if (certified) "v4.certified" else "v4.uncertified")
        val favorite = node.id in canvas.favorites
        val textX = x + plan.identitySize + 5
        val textWidth = width - plan.identitySize - 8
        readout.identity(g, node, host, pending == node.id, x, y, plan.identitySize, now, still)
        line(g, title, textX, y + 1, textWidth - 17, BRIGHT)
        line(g, label("v4.identity_status", status, accreditation), textX, y + 12, textWidth,
            if (certified) GOLD else CYAN)
        if (!plan.compact) {
            val split = if (width >= 330) textWidth / 2 else textWidth
            line(g, profile, textX, y + 24, split - 3, MUTED)
            line(g, Component.literal(serial), textX, y + 35, split - 3, MUTED)
            if (width >= 330) line(g, department, textX + split, y + 35, textWidth - split, MUTED)
        }
        if (mouseX in x until x + width && mouseY in y until plan.navY)
            tooltip = lines(title, code, profile, department, accreditation, status)
        button(g, "favorite_${node.id}", x + width - 16, y, 16,
            label(if (favorite) "v4.unfavorite" else "v4.favorite"), marked = favorite) {
            toggleFavorite(node.id)
        }
        g.fill(textX, plan.navY - 3, x + width, plan.navY - 2, 0xff3f505a.toInt())
    }

    private fun drawInspectorNavigation(g: GuiGraphics, plan: StellarResearchTerminalLayout) {
        val x = plan.x
        val y = plan.navY
        val width = plan.width
        val compact = plan.compact
        val oneRow = compact || width >= 330
        val primary = if (secondaryNav) INSPECTOR_SECONDARY else INSPECTOR_PRIMARY
        val lastY = if (oneRow) y else y + 15
        val count = if (compact || !oneRow) 4 else primary.size + 3
        val slot = width / count
        val back = if (sheetFullscreen) "sheet_back" else "document"
        val dismiss = {
            when {
                sheetFullscreen -> toggleSheet()
                document -> document = false
                else -> togglePane(Pane.INSPECTOR)
            }
        }
        if (compact) {
            button(g, "detail_cycle", x, y, slot * 2 - 2, detailTitle(detailTab), marked = !executionMenu) {
                selectDetails(Details.entries[(detailTab.ordinal + 1) % Details.entries.size])
            }
        } else {
            for ((index, tab) in primary.withIndex()) {
                val key = tab.name.lowercase(Locale.ROOT)
                val tabSlot = if (oneRow) slot else width / 4
                button(g, "detail_$key", x + index * tabSlot, y, tabSlot - 2, detailTitle(tab),
                    marked = !executionMenu && detailTab == tab) { selectDetails(tab) }
            }
            if (!oneRow) button(g, "detail_schematic", x, lastY, slot - 2, detailTitle(Details.SCHEMATIC),
                marked = !executionMenu && detailTab == Details.SCHEMATIC) { selectDetails(Details.SCHEMATIC) }
            button(g, "detail_more", x + (if (oneRow) count - 3 else 1) * slot, lastY, slot - 2,
                label(if (secondaryNav) "v4.main_tabs" else "v4.more_tabs"), marked = secondaryNav) {
                secondaryNav = !secondaryNav
                selectDetails(if (secondaryNav) Details.RELATED else Details.OVERVIEW)
            }
        }
        button(g, back, x + (count - 2) * slot, lastY, slot - 2,
            label(if (document) "detail.dock" else "detail.expand"), marked = document) {
            if (sheetFullscreen) toggleSheet() else document = !document
        }
        button(g, "inspector_close", x + (count - 1) * slot, lastY, width - (count - 1) * slot,
            label("v4.close"), action = dismiss)
    }

    private fun detailTitle(tab: Details) = label("detail." + tab.name.lowercase(Locale.ROOT))

    private fun selectDetails(tab: Details) {
        if (!document && tab == Details.SIMULATION) document = true
        if (sheetFullscreen && tab != Details.SCHEMATIC && tab != Details.SIMULATION) toggleSheet()
        if (detailTab != tab) simulation.suspend()
        detailTab = tab
        executionMenu = false
    }

    private fun prepareReading(key: String, viewport: Double, now: Long, still: Boolean) {
        if (key != readingKey) {
            val initial = readingKey.isEmpty()
            if (!initial) readingPositions[readingKey] = Reading(detailPosition.offset(), readingHeight)
            readingKey = key
            val remembered = readingPositions[key]
            readingHeight = remembered?.height ?: 0.0
            readingViewport = viewport
            detailPosition.resize(viewport, readingHeight)
            detailMotion.scrollTo(remembered?.offset ?: 0.0, now, true)
            if (!initial && !still) {
                val amount = tabMotion.sample(now, false)
                tabMotion.snapTo(if (amount >= 1f) 0f else amount)
                tabMotion.blendTo(1f, now, 0, 150, SMOOTHSTEP)
            } else tabMotion.snapTo(1f)
        }
        detailMotion.advance(now, still)
    }

    private fun details(g: GuiGraphics, bounds: ResearchArea, state: CompoundTag, engineering: CompoundTag,
                        pending: String, centralBody: ResearchArea? = null) {
        if (centralBody == null) surface(g, bounds)
        val node = canvas.selection() ?: return
        val plan = StellarResearchTerminalLayout(bounds.left.toInt(), bounds.top.toInt(),
            bounds.width.toInt(), bounds.height.toInt(), document)
        val host = canvas.graph.byId.getValue(node.id)
        val tech = node.technology
        val manage = state.getBoolean("canManage")
        val nextStage = host.promotes > state.getInt("stage") && engineering.getString("prerequisite") == node.id
        val now = motion().nowMs()
        val still = reduced()
        val summary = readout.update(canvas, node, state, engineering, nextStage, now)
        if (centralBody == null) {
            drawIdentity(g, plan, node, host, state.getInt("operating"), pending, now, still)
            drawInspectorNavigation(g, plan)
        }
        val key = node.id + "/" + if (executionMenu) "execution" else detailTab.name
        val body = centralBody ?: area(plan.x + (plan.width - plan.bodyWidth) / 2,
            plan.bodyTop, plan.bodyWidth, plan.bodyBottom - plan.bodyTop)
        val x = body.left.toInt()
        val width = body.width.toInt()
        prepareReading(key, body.height, now, still)
        val contentShift = ((1f - tabMotion.sample(now, still)) * 5).roundToInt()
        var row = body.top.toInt() - detailsScroll + contentShift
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
                link("technology_${node.id}_$key", text) { focusLinked(id) }
            val description = Component.translatableWithFallback(StarLifterTerminal.TEXT + "evolution.tech_description." + node.id,
                label("description", evolution("tree.effect." + tech.effect())).string)
            val system = StellarResearchSystems.forEffect(tech.effect(), host.promotes)
            val comparison = sync.group("evolutionComparison")
            val hasComparison = comparison.getString("id") == node.id && comparison.getInt("level") == node.level
            val prediction = sync.group("evolutionPrediction")
            if (hasComparison && cachedComparison !== comparison) {
                cachedComparison = comparison
                comparedMetrics = StellarResearchComparison.metrics(comparison)
                comparisonNotes = StellarResearchComparison.lines(comparison, comparedMetrics)
            }
            fun metric(card: StellarResearchComparison.Metric) {
                val top = row
                val color = if (card.changed) CYAN else MUTED
                if (row + 18 >= body.top && row < body.bottom)
                    g.fill(x + 1, row + 2, x + width - 2, row + 17, 0xd91b2a34.toInt())
                row += wrap(g, card.title, x + 24, row + 4, width - 29, color) + 5
                val column = (width - 27) / 2
                val beforeText = label("v4.current", card.before)
                val shownAfter = if (card.key in CAPACITY_METRICS && row + 25 > body.top && row < body.bottom)
                    readout.projected(card, now, still) else card.after
                val afterText = label("v4.projected", shownAfter)
                if (column >= 94) {
                    val a = wrap(g, beforeText, x + 23, row, column - 4, MUTED)
                    val b = wrap(g, afterText, x + 23 + column, row, column - 4, BRIGHT)
                    row += maxOf(a, b)
                } else {
                    row += wrap(g, beforeText, x + 23, row, width - 28, MUTED)
                    row += wrap(g, afterText, x + 23, row, width - 28, BRIGHT)
                }
                if (card.beforeBar != null && card.afterBar != null) {
                    if (row + 7 > body.top && row < body.bottom) {
                        val left = x + 24
                        val track = (width - 29).coerceAtLeast(1)
                        val transition = tabMotion.value().coerceIn(0f, 1f)
                        val before = (track * card.beforeBar).roundToInt()
                        val after = (track * (card.beforeBar + (card.afterBar - card.beforeBar) * transition)).roundToInt()
                        g.fill(left, row + 1, left + track, row + 7, 0xff223640.toInt())
                        if (before > 0) g.fill(left, row + 1, left + before, row + 3, 0xff698696.toInt())
                        if (after > 0) g.fill(left, row + 4, left + after, row + 7, 0xff86b6bc.toInt())
                        val deltaColor = if (after >= before) CYAN else ALERT
                        if (before != after) g.fill(left + minOf(before, after), row + 4, left + maxOf(before, after), row + 7, deltaColor)
                    }
                    row += 10
                }
                card.change?.let {
                    val change = card.ratio?.let { ratio -> label("v4.change", it, ratio) } ?: it
                    row += wrap(g, change, x + 24, row, width - 29, color)
                }
                if (top + 18 >= body.top && top < body.bottom) {
                    if (card.key in CAPACITY_METRICS && card.afterBar != null) {
                        StellarResearchReadout.gauge(g, x + 11.0, top + 11.0, card.afterBar, color)
                    } else StellarResearchVectors.icon(g, StellarResearchComparison.icon(card.key), x + 2.0, top + 3.0, 17.0)
                }
                row += 5
            }
            fun metrics(values: List<StellarResearchComparison.Metric>) {
                var unchanged = 0
                for (card in values) {
                    if (card.changed || card.key in CAPACITY_METRICS) metric(card) else unchanged++
                }
                if (unchanged > 0) {
                    link("unchanged", label("compare.unchanged_group", unchanged)) { unchangedExpanded = !unchangedExpanded }
                    if (unchangedExpanded) for (card in values) if (!card.changed && card.key !in CAPACITY_METRICS) metric(card)
                }
            }
            fun condition(card: StellarResearchReadout.Condition) {
                val top = row
                val color = if (card.ready) CYAN else ALERT
                if (card.technology != null) {
                    button(g, "condition_${card.key}", x + 21, row, width - 22, card.title, clip = body,
                        marked = card.ready) { focusLinked(card.technology) }
                    row += 16
                } else row += wrap(g, card.title, x + 23, row + 3, width - 26, BRIGHT) + 5
                row += wrap(g, card.values, x + 23, row, width - 26, color)
                if (row + 4 > body.top && top < body.bottom) {
                    val confirm = readout.confirmation(card.key, card.ready, now, still)
                    StellarResearchVectors.control(g, if (card.ready) "complete" else "gate", x + 3.0, top + 1.0,
                        14.0, color, if (card.ready) confirm else .0, confirm)
                    val right = x + width - 3
                    val left = x + 23
                    val end = left + ((right - left) * card.progress.toLong() / 1000 * confirm).roundToInt()
                    g.fill(left, row + 1, right, row + 3, 0xff30404c.toInt())
                    if (end > left) g.fill(left, row + 1, end, row + 3, color)
                }
                row += 8
            }
            fun showConditions(key: String, entries: List<StellarResearchReadout.Condition>) {
                entries.filterNot { it.ready }.forEach(::condition)
                val completed = entries.filter { it.ready }
                if (completed.isEmpty()) return
                val id = "${node.id}/$key"
                val expanded = id in expandedConditions
                link("completed_$key", label(if (expanded) "conditions_hide_done" else "conditions_show_done", completed.size)) {
                    if (!expandedConditions.remove(id)) expandedConditions += id
                }
                if (expanded) completed.forEach(::condition)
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
            fun playTrace(section: String) {
                playingTrace = section
                traceStarted = motion().nowMs()
            }
            fun trace(data: CompoundTag, field: String, section: String = field) {
                if (traceRows.size >= 64 && !traceRows.containsKey(data)) traceRows.clear()
                val steps = traceRows.getOrPut(data) { HashMap() }.getOrPut(field) { StellarResearchComparison.trace(data, field) }
                for ((index, step) in steps.withIndex()) {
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
            if (executionMenu) row = drawExecutionOptions(g, body, x, row, width, node, summary, manage, nextStage,
                engineering, centralBody != null || plan.expandedActions)
            else when (detailTab) {
                Details.OVERVIEW -> {
                    val status = canvas.status(node.id)
                    val prerequisite = host.dependencies.firstOrNull { canvas.level(it) == 0 }
                    val recommended = when (status) {
                        StellarResearchCanvas.Status.STAGE ->
                            canvas.graph.landmark(host.stage)?.id?.takeUnless { it == node.id }
                        StellarResearchCanvas.Status.STRUCTURE -> StellarEngineeringCertification.certificationId(host.stage)
                        StellarResearchCanvas.Status.DEPENDENCIES -> prerequisite
                        StellarResearchCanvas.Status.COMPLETE -> if (nextStage)
                            StellarEngineeringCertification.promotionId(engineering.getInt("stage")) else null
                        else -> null
                    }
                    val instruction = when (status) {
                        StellarResearchCanvas.Status.COMPLETE -> if (nextStage) label("next_step.advancement") else null
                        StellarResearchCanvas.Status.POINTS -> label("next_step.points_gap", format(node.missing))
                        StellarResearchCanvas.Status.STAGE -> label("next_step.research_stage", stage(host.stage))
                        StellarResearchCanvas.Status.STRUCTURE -> label("next_step.structure", stage(host.stage))
                        StellarResearchCanvas.Status.DEPENDENCIES -> if (prerequisite != null)
                            label("next_step.prerequisite", StellarResearchCanvas.name(prerequisite)) else label("next_step.conditions")
                        StellarResearchCanvas.Status.CAPPED -> label("capped")
                        else -> if (manage) label("next_step.research") else operationReply("action.read_only")
                    }
                    instruction?.let {
                        paragraph(label("next_step.heading"), GOLD)
                        paragraph(it, CYAN)
                        if (recommended != null && recommended in canvas.graph.byId)
                            jump(recommended, "next_step_target", label("next_step.locate"))
                        else if (status == StellarResearchCanvas.Status.DEPENDENCIES && prerequisite == null)
                            link("next_step_conditions", label("detail.context.conditions")) { detailTab = Details.CONDITIONS }
                    }
                    val declaration = when (node.id) {
                        "stage_13" -> "labor"
                        "stage_14" -> "technology"
                        else -> null
                    }
                    if (declaration != null && trainingGraph == null) {
                        link("humanistic_declaration", StellarTrainingDesk.text("humanistic_declaration")) {
                            openHumanisticChapter(declaration)
                        }
                    }
                    paragraph(label("v4.benefits"), CYAN)
                    if (state.getBoolean("online")) {
                        paragraph(label("v4.flow"), MUTED)
                        val active = state.getBoolean("working") && state.getInt("progress") > 0
                        val time = if (active && !still && budget.quality > 1)
                            now % 2400 / 1000.0 else 0.0
                        StellarResearchVectors.flow(g, body, area(x + 3, row, minOf(width - 6, 310), 24), time, active)
                        row += 27
                    }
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
                        comparisonNotes.forEach { (text, emphasis) -> paragraph(text, if (emphasis) CYAN else MUTED) }
                    } else {
                        BrandLoading.skeleton(g, BrandLoading.Theme.ENGINEERING, x + 2, row, width - 4, 2,
                            .75f, reduced(), motion().nowMs())
                        row += 5
                        paragraph(label("compare.wait"), MUTED)
                    }
                }
                Details.TECHNICAL -> {
                    paragraph(label("detail.profile", canvas.branchTitle(host.branch), system.title), CYAN)
                    paragraph(label("v4.department", system.title), MUTED)
                    paragraph(label("detail.id", "STC-TECH-" + node.id.uppercase(Locale.ROOT).replace('_', '-')), MUTED)
                    if (trainingGraph == null) {
                        paragraph(label("history." + host.branch.name.lowercase(Locale.ROOT)), MUTED)
                        link("history", label("history.open")) {
                            KnowledgeAccess.open(GuideDestination(GuideId("gt_shanhai", "star_lifter"), "history"))
                        }
                    }
                    val folded = node.id in foldedMechanisms
                    link("mechanism_${node.id}", label(if (folded) "v4.show_mechanism" else "v4.hide_mechanism")) {
                        if (!foldedMechanisms.remove(node.id)) foldedMechanisms.add(node.id)
                    }
                    if (!folded) {
                        paragraph(description)
                        paragraph(label("detail.level", node.level, if (tech.growth() == 0) 1 else Int.MAX_VALUE), CYAN)
                        material(tech.tier())
                        val term = evolution("tree.effect.${tech.effect()}")
                        val termY = row
                        val mechanism = label("system.mechanism.${system.key}")
                        paragraph(term, CYAN)
                        if (mouseX in x..x + width && mouseY in termY until row &&
                            body.contains(mouseX.toDouble(), mouseY.toDouble())) tooltip = lines(term, mechanism)
                        paragraph(mechanism)
                        paragraph(label("detail.effect.${tech.effect()}"), MUTED)
                    }
                    link("technical_terms", label("v4.formula_sources")) { selectDetails(Details.MODIFIERS) }
                    paragraph(label("hover_detail", stage(tech.stage()), tech.tier(), format(node.cost)))
                    for (value in StellarResearchSystems.values(system, state)) paragraph(value, MUTED)
                    if (hasComparison) {
                        comparisonNotes.forEach { (text, emphasis) ->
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
                        StellarCaptureSupply.millenniumHint(state)?.let {
                            paragraph(it, if (StellarCaptureSupply.millenniumBlocked(state)) ALERT else CYAN)
                        }
                        val modifiers = comparison.getList("modifiers", Tag.TAG_COMPOUND.toInt()).filterIsInstance<CompoundTag>()
                        for (modifier in modifiers.sortedBy { it.getString("effect") }) {
                            val id = modifier.getString("source")
                            jump(id, "ledger_$id", label("detail.modifier", StellarResearchCanvas.name(id),
                                evolution("tree.effect." + modifier.getString("effect")), modifier.getInt("level"),
                                label(if (modifier.getBoolean("active")) "detail.stage_met" else "stage_locked")))
                        }
                    } else paragraph(label("compare.wait"), MUTED)
                }
                Details.SCHEMATIC, Details.SIMULATION -> {
                    paragraph(label("v4.concept", system.title), GOLD)
                    val drawing = schematic(node, system)
                    val imageWidth = minOf(width.toDouble(), body.height * 1.5)
                    val imageX = x + (width - imageWidth) / 2
                    if (StellarResearchVectors.drawing(g, drawing, imageX, row.toDouble(), imageWidth, body))
                        row += (imageWidth / 2).roundToInt() + 5
                    paragraph(label("system.mechanism.${system.key}"), MUTED)
                    link("sheet_fullscreen", label("detail.expand")) { toggleSheet() }
                    link("open_system", label("view.system")) {
                        module = system
                        diagramIndex = StellarResearchSystems.diagrams.indexOfFirst { it.id == system.schematic }.coerceAtLeast(0)
                        setView(View.SYSTEM)
                    }
                }
                Details.CONDITIONS -> {
                    val plan = canvas.researchPlan()
                    showConditions("research", summary.conditions)
                    val protocol = StellarExperimentBook.Protocol.entries.firstOrNull { it.technology == node.id }
                    if (protocol != null) {
                        row = appliedResearch(g, body, row, state, protocol, node.level > 0, manage)
                    }
                    val tasks = canvas.tasks(node.id)
                    if (tasks.isNotEmpty()) paragraph(workflow("task.related"), GOLD)
                    for (task in tasks) {
                        val title = when (val key = task.getString("title")) {
                            StellarResearchTasks.TEXT + "research" -> Component.translatable(key, StellarResearchCanvas.name(node.id))
                            StellarResearchTasks.TEXT + "promotion", StellarResearchTasks.TEXT + "certification" ->
                                Component.translatable(key, stage(task.getInt("stage")))
                            else -> Component.translatableWithFallback(key, task.getString("id"))
                        }
                        val status = when {
                            task.getBoolean("blocking") -> "blocking"
                            task.getBoolean("live") -> "met"
                            task.getBoolean("completed") -> "historical"
                            !task.getBoolean("unlocked") -> "locked"
                            else -> "open"
                        }
                        paragraph(workflow("task.row", title, workflow("task.relation." + task.getString("relation")),
                            workflow("task.status.$status")), if (task.getBoolean("blocking")) ALERT else MUTED)
                    }
                    if (nextStage) {
                        paragraph(label("v4.promotion_conditions"), GOLD)
                        showConditions("promotion", summary.promotion)
                    }
                    paragraph(label("detail.plan", plan.technologies.size, plan.stages.size, format(plan.cost)), GOLD)
                    if (nextStage) {
                        paragraph(evolution("engineering.target", stage(engineering.getInt("stage")),
                            engineering.getInt("tier"), engineering.getInt("coverage")), GOLD)
                        paragraph(label("certification", label(if (engineering.getBoolean("certified")) "on" else "structure_locked"),
                            format(engineering.getString("cost").toBigInteger()), format(engineering.getLong("capacity"))), MUTED)
                        for (material in engineering.getList("materials", Tag.TAG_COMPOUND.toInt()).filterIsInstance<CompoundTag>()) {
                            val missing = material.getInt("missing")
                            paragraph(workflow("engineering.material_budget", Component.translatable(material.getString("id")),
                                material.getInt("required"), missing), if (missing > 0) ALERT else MUTED)
                        }
                    }
                    link("structure_certification", label("v4.configure_promotion")) { openCertification("") }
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
                    val parents = tech.prerequisites()
                    link("trace_prerequisites", label("v4.open_topology")) {
                        closeEngineeringWorkspace()
                        setView(View.ENGINEERING)
                        canvas.scope = if (parents.isEmpty()) StellarResearchCanvas.Scope.LOCAL else StellarResearchCanvas.Scope.PREREQUISITES
                        canvas.pathEnabled = true
                        canvas.focus(node.id)
                    }
                    if (tech.prerequisites().isNotEmpty()) paragraph(label("prerequisites"), GOLD)
                    for (id in tech.prerequisites()) jump(id, "before_$id", label(
                        if (canvas.level(id) > 0) "met" else "unmet", StellarResearchCanvas.name(id)))
                    val indirect = canvas.graph.ancestry(node.id) - node.id - parents.toSet()
                    if (indirect.isNotEmpty()) paragraph(label("v4.indirect"), GOLD)
                    for (id in indirect) jump(id, "ancestor_$id", label(
                        if (canvas.level(id) > 0) "met" else "unmet", StellarResearchCanvas.name(id)))
                    if (canvas.forward.isNotEmpty()) paragraph(label("dependents"), GOLD)
                    for (id in canvas.forward) jump(id, "after_$id")
                }
                Details.HISTORY -> {
                    paragraph(label("detail.level", node.level, if (tech.growth() == 0) 1 else Int.MAX_VALUE), GOLD)
                    val request = requests[Command.EVOLUTION_RESEARCH]
                    val response = sync.response(Command.EVOLUTION_RESEARCH)
                    if (trainingGraph == null && ShanhaiUiClientConfig.humanisticPrompts() &&
                        request != null && request.id == node.id &&
                        response != null && response.request() == request.sequence && response.successful()) {
                        paragraph(EngineeringRecognition.inline(Event.RESEARCH), GOLD)
                    }
                    if (trainingGraph == null && state.hasUUID("star") && finiteResearchComplete &&
                        ShanhaiUiClientConfig.humanisticPrompts()) {
                        EngineeringRecognition.lines(Event.ALL_FINITE_RESEARCH).forEach { paragraph(it, GOLD) }
                    }
                    val archive = sync.group("evolutionLegacy")
                    if (archive.getBoolean("Claimed")) link("history_legacy", label("detail.legacy")) { showPanel(Panel.ARCHIVE) }
                    if (node.queue > 0) paragraph(label("detail.queue", node.queue, node.priority))
                    val reserve = sync.group("evolutionResearch").getString("reserve").toBigIntegerOrNull() ?: BigInteger.ZERO
                    if (reserve.signum() > 0) paragraph(workflow("queue_reserve", format(reserve)), CYAN)
                    link("technology_knowledge", label("v4.knowledge")) {
                        returnToKnowledge = "research"
                        collapse()
                    }
                    paragraph(label("detail.history_scope"), MUTED)
                }
            }
        }
        finishDetails(g, body, row - contentShift)
        if (centralBody == null) drawExecution(g, plan, node, summary, manage, nextStage, state)
    }

    private fun appliedResearch(g: GuiGraphics, body: ResearchArea, start: Int, state: CompoundTag,
                                protocol: StellarExperimentBook.Protocol, researched: Boolean, manage: Boolean): Int {
        val x = body.left.toInt()
        val width = body.width.toInt()
        var row = start
        fun line(text: Component, color: Int = MUTED) {
            row += wrap(g, text, x + 2, row, width - 4, color) + 3
        }
        fun action(command: Command, control: String, title: Component, amount: Int, allowed: Boolean, enable: Boolean = false) {
            val usable = manage && allowed && sync.response(command)?.pending() != true
            if (row + 14 >= body.top && row < body.bottom) {
                button(g, control, x, row, width, title, usable, clip = body,
                    state = operationState(command, protocol.id, control, usable)) {
                    submit(command, protocol.id, amount, enable, control)
                }
            }
            row += 16
        }
        if (protocol == StellarExperimentBook.Protocol.ENERGY) {
            val budget = state.getString("energyBudget")
            val configured = budget.isNotEmpty() && budget != "0"
            val available = state.getBoolean("energyBudgetAvailable")
            val cost = state.getString("energyPerJob")
            line(if (configured) workflow("budget.amount", budget) else workflow("budget.off"), GOLD)
            if (!available) line(workflow("experiment.locked"), ALERT)
            if (configured) action(Command.EVOLUTION_ENERGY_BUDGET, "budget_clear", workflow("budget.clear"), 0, true)
            else if (cost.isNotEmpty()) action(Command.EVOLUTION_ENERGY_BUDGET, "budget_set", workflow("budget.one_job", cost),
                0, available, true)
        }
        if (!manage) return row
        val book = sync.group("evolutionExperiments")
        val active = book.getCompound("run")
        val result = book.getCompound("completed").getCompound(protocol.id)
        val matches = active.getString("protocol") == protocol.id
        fun report(entry: CompoundTag, status: String) {
            line(workflow("experiment.status", workflow("experiment.protocol.${protocol.id}"), workflow("experiment.$status"),
                entry.getLong("batches"), entry.getLong("workTicks")), GOLD)
            line(workflow("experiment.measurements", entry.getLong("peakParallel"), entry.getString("jobs"),
                entry.getString("energy"), entry.getString("items"), entry.getString("fluids"), entry.getString("srp"),
                entry.getLong("bestStreak")))
        }
        line(workflow("experiment.goal.${protocol.id}"))
        if (matches) {
            val paused = active.getBoolean("paused")
            report(active, if (paused) "paused" else "running")
            if (active.getString("recipe") != state.getString("harvestId") && state.getBoolean("online")) {
                line(workflow("experiment.recipe", active.getString("recipe")), ALERT)
            }
            val control = if (paused) StellarExperimentBook.Action.RESUME else StellarExperimentBook.Action.PAUSE
            action(Command.EVOLUTION_EXPERIMENT, "experiment_transition",
                workflow(if (paused) "experiment.resume" else "experiment.pause"), control.ordinal, true)
            action(Command.EVOLUTION_EXPERIMENT, "experiment_cancel", workflow("experiment.cancel"),
                StellarExperimentBook.Action.CANCEL.ordinal, true)
        } else if (active.isEmpty) {
            action(Command.EVOLUTION_EXPERIMENT, "experiment_start", workflow("experiment.start"),
                StellarExperimentBook.Action.START.ordinal, researched && state.getString("energyPerJob").isNotEmpty())
        } else line(workflow("experiment.busy", workflow("experiment.protocol." + active.getString("protocol"))))
        if (!result.isEmpty) {
            report(result, "completed")
            if (trainingGraph == null && ShanhaiUiClientConfig.humanisticPrompts()) EngineeringRecognition.lines(Event.EXPERIMENT,
                workflow("experiment.protocol.${protocol.id}")).forEach { line(it, GOLD) }
        }
        return row
    }

    private fun updateResearchRecognition(graph: CompoundTag, research: CompoundTag) {
        if (recognitionGraph !== graph) {
            recognitionGraph = graph
            recognitionResearch = null
            finiteResearchIds = graph.getList("nodes", Tag.TAG_COMPOUND.toInt()).filterIsInstance<CompoundTag>()
                .filter { it.contains("growth") && it.getInt("growth") == 0 }
                .map { it.getString("id") }
        }
        if (recognitionResearch === research) return
        recognitionResearch = research
        val levels = research.getCompound("levels")
        finiteResearchComplete = finiteResearchIds.isNotEmpty() && finiteResearchIds.all { levels.getInt(it) > 0 }
    }

    private fun drawExecution(g: GuiGraphics, plan: StellarResearchTerminalLayout, node: StellarResearchCanvas.Selection,
                              summary: StellarResearchReadout.Summary, manage: Boolean, nextStage: Boolean, state: CompoundTag,
                              footer: ResearchArea? = null) {
        val width = footer?.width?.toInt()?.minus(16) ?: plan.bodyWidth
        val x = if (footer == null) plan.x + (plan.width - width) / 2 else 8
        val y = footer?.top?.toInt() ?: plan.accountingY
        val primaryY = footer?.bottom?.toInt()?.minus(18) ?: plan.primaryY
        val id = node.id
        val research = Command.EVOLUTION_RESEARCH
        val promote = Command.EVOLUTION_PROMOTE
        val queue = Command.EVOLUTION_QUEUE
        val forPromotion = nextStage && node.status == "complete"
        val cost = if (forPromotion) summary.promotionCost else node.cost
        val missing = if (forPromotion) summary.promotionMissing else node.missing
        fun shown(value: BigInteger) = StellarResearchTerminalNumbers.display(value,
            if (footer == null) StellarResearchTerminalNumbers.Notation.AUTO else numberMode)
        val costText = label("v4.cost_missing", shown(cost), shown(missing))
        val balance = label("balance", format(summary.balance))
        val paused = sync.group("evolutionResearch").getBoolean("paused")
        val full = queueFull()
        val queueText = label("v4.queue", node.queue, label(if (full) "v4.queue_full" else if (paused) "v4.paused" else "v4.running"))
        val receipt = requests.entries.asSequence().mapNotNull { (command, request) ->
            sync.response(command)?.takeIf { request.id == id && request.sequence == it.request() }
        }.maxByOrNull { it.since() }
        val reply = receipt?.let { operationReply(it.message()) }
        val prediction = sync.group("evolutionPrediction")
        val estimate = if (forecast == Forecast.RESEARCH && prediction.getString("id") == id &&
            prediction.getInt("level") == node.level && prediction.getLong("revision") == state.getLong("revision") &&
            prediction.getInt("stage") == state.getInt("operating") && prediction.getInt("scenario") == Forecast.RESEARCH.ordinal)
            label("v4.expected", format(prediction.getCompound("before").getLong("actual")),
                format(prediction.getCompound("after").getLong("actual"))) else null
        if (footer != null) {
            fill(g, footer, materials().theme().surface(0xff17232f.toInt()))
            val left = if (width < 310) width else width / 3
            if (width < 310) {
                line(g, label("balance", shown(summary.balance)), x, y + 3, width / 2 - 4, GOLD)
                line(g, costText, x + width / 2, y + 3, width / 2, if (missing.signum() > 0) ALERT else BRIGHT)
                line(g, reply ?: queueText, x, y + 13, left, MUTED)
            } else {
                line(g, label("balance", shown(summary.balance)), x, y + 5, left - 5, GOLD)
                line(g, costText, x + left, y + 5, left - 5, if (missing.signum() > 0) ALERT else BRIGHT)
                line(g, reply ?: queueText, x + 2 * left, y + 5, width - 2 * left, MUTED)
                estimate?.let { line(g, it, x, y + 17, width, CYAN) }
            }
            button(g, "copy_balance", x, y + 1, if (width < 310) width / 2 else left - 3,
                label("hud.copy"), quiet = true, height = 11) {
                Minecraft.getInstance().keyboardHandler.clipboard = summary.balance.toString()
            }
        } else {
            g.fill(x - 3, y, x + width + 3, primaryY + 15, 0xf2111b24.toInt())
            line(g, costText, x, y + 3, width, if (missing.signum() > 0) ALERT else BRIGHT)
        }
        if (footer == null && !plan.compact) {
            line(g, reply ?: balance, x, y + 13, width,
                if (receipt != null && !receipt.pending() && !receipt.successful()) ALERT else MUTED)
            if (plan.expandedActions) line(g, if (node.queue > 0) queueText else estimate ?: queueText, x, y + 23, width, CYAN)
        }
        if (mouseX in x until x + width && mouseY in (y + 1) until minOf(primaryY, y + 31))
            tooltip = joined(listOfNotNull(label("v4.cost_missing", format(cost), format(missing)), balance, queueText, estimate, reply))

        val mainWidth = if (plan.expandedActions) (width * .68).toInt() else (width * .61).toInt()
        val main = if (forPromotion) promote else research
        val mainId = if (forPromotion) "promote_$id" else "research_1_$id"
        val completed = !forPromotion && node.status == "complete"
        val usable = !completed && manage && (if (forPromotion) sync.group("evolutionEngineering").getBoolean("promote")
            else node.maximum > 0) && sync.response(main)?.pending() != true
        val mainState = operationState(main, id, mainId, usable, completed)
        val title = when {
            mainState == State.PROCESSING -> label("pending")
            mainState == State.COMPLETED -> label("complete")
            forPromotion -> evolution("promote")
            else -> label("v4.start")
        }
        val actionWidth = if (footer == null) mainWidth else (width * .41).toInt()
        if (completed) {
            StellarResearchVectors.control(g, "complete", x.toDouble(), primaryY + 1.0, 12.0, GOLD, 1.0)
            line(g, label("complete"), x + 17, primaryY + 3, actionWidth - 17, GOLD)
        } else {
            button(g, mainId, x, primaryY, actionWidth, title, usable, state = mainState,
                progress = if (missing.signum() > 0) summary.conditions.firstOrNull {
                    it.key == if (forPromotion) "promotion_points" else "points"
                }?.progress?.div(1000f) ?: summary.promotion.firstOrNull()?.progress?.div(1000f) else null) {
                submit(main, id, if (forPromotion) 0 else 1, control = mainId)
            }
        }
        if (footer != null || plan.expandedActions) {
            val part = if (footer == null) (width - 2) / 2 else (width - actionWidth - 6) / 2
            val queueX = if (footer == null) x else x + actionWidth + 2
            val secondaryY = if (footer == null) plan.secondaryY else primaryY
            val hasQueue = node.queue > 0
            val queueId = if (hasQueue) "remove_$id" else "queue_one_$id"
            val canQueue = manage && (hasQueue || node.status != "complete" && !full) && sync.response(queue)?.pending() != true
            if (hasQueue || !completed) button(g, queueId, queueX, secondaryY, if (footer == null) part else part - 9,
                if (hasQueue) label("remove", node.queue) else label("queue"), canQueue,
                state = operationState(queue, id, queueId, canQueue)) {
                submit(queue, id, if (hasQueue) 0 else 1, control = queueId)
            }
            val prerequisite = summary.conditions.firstOrNull { !it.ready && it.technology != null }?.technology
                ?: canvas.graph.byId[id]?.dependencies?.firstOrNull()?.takeIf { trainingGraph != null }
            if (footer == null || prerequisite != null) {
                button(g, "locate_prerequisite", queueX + part + if (footer == null) 2 else -7, secondaryY,
                    if (footer == null) width - part - 2 else part - 9, label("v4.locate"), enabled = prerequisite != null) {
                    prerequisite?.let(::focusLinked)
                }
            }
        }
        button(g, "execution_options", if (footer == null) x + mainWidth + 2 else x + width - 18, primaryY,
            if (footer == null) width - mainWidth - 2 else 18, label("v4.actions"), marked = executionMenu,
            iconOnly = footer != null) { executionMenu = !executionMenu }
    }

    private fun drawExecutionOptions(g: GuiGraphics, body: ResearchArea, x: Int, start: Int, width: Int,
                                     node: StellarResearchCanvas.Selection, summary: StellarResearchReadout.Summary,
                                     manage: Boolean, nextStage: Boolean, engineering: CompoundTag, inlineQueue: Boolean): Int {
        var y = start
        val id = node.id
        fun operation(control: String, title: Component, command: Command, count: Int, allowed: Boolean, priority: Boolean = false) {
            val enabled = manage && allowed && sync.response(command)?.pending() != true
            button(g, control, x, y, width, title, enabled, clip = body,
                state = operationState(command, id, control, enabled)) { submit(command, id, count, priority, control) }
            y += 16
        }
        if (node.technology.growth() > 0 && node.status != "complete") {
            operation("research_batch_$id", label("v4.batch_cost", summary.batch.coerceAtLeast(1), format(summary.batchCost)),
                Command.EVOLUTION_RESEARCH, summary.batch, summary.batch > 1)
            operation("research_max_$id", label("v4.max_cost", format(node.maximum), format(summary.maxCost)),
                Command.EVOLUTION_RESEARCH, Int.MAX_VALUE, node.maximum > 0)
        }
        if (document) {
            val mode = numberMode.name.lowercase(Locale.ROOT)
            button(g, "number_format", x, y, width, label("v4.number_format", label("v4.number.$mode")), clip = body) {
                val modes = StellarResearchTerminalNumbers.Notation.entries
                numberMode = modes[(numberMode.ordinal + 1) % modes.size]
            }
            y += 16
        }
        if (node.queue > 0) {
            operation("priority_$id", label("priority", node.priority), Command.EVOLUTION_QUEUE, node.queue, node.priority > 1, true)
            if (!inlineQueue) operation("remove_$id", label("remove", node.queue), Command.EVOLUTION_QUEUE, 0, true)
        } else if (node.status != "complete") {
            val available = !queueFull()
            if (!inlineQueue) operation("queue_one_$id", label("queue"), Command.EVOLUTION_QUEUE, 1, available)
            if (node.technology.growth() > 0)
                operation("queue_batch_$id", label("queue_batch"), Command.EVOLUTION_QUEUE, 10, available)
        }
        if (nextStage && node.status != "complete") operation("promote_$id", evolution("promote"), Command.EVOLUTION_PROMOTE, 0,
            engineering.getBoolean("promote"))
        val prerequisite = summary.conditions.firstOrNull { !it.ready && it.technology != null }?.technology
            ?: canvas.graph.byId[id]?.dependencies?.firstOrNull()?.takeIf { trainingGraph != null }
        if (prerequisite != null && !inlineQueue) {
            button(g, "locate_prerequisite", x, y, width, label("v4.locate"), clip = body) { focusLinked(prerequisite) }
            y += 16
        }
        button(g, "structure_certification", x, y, width, evolution("engineering.title"), clip = body) {
            openCertification("")
        }
        return y + 16
    }

    private fun operationState(command: Command, id: String, control: String, available: Boolean, complete: Boolean = false): State {
        val request = requests[command]
        val response = sync.response(command)
        if (request != null && response != null && request.id == id && request.control == control && request.sequence == response.request()) {
            if (response.pending()) return State.PROCESSING
            if (!response.successful()) return State.FAILED
            if (motion().nowMs() - response.since() < 650) return State.COMPLETED
        }
        return if (complete) State.COMPLETED else if (available) State.AVAILABLE else State.DISABLED
    }

    private fun operationReply(key: String): Component =
        if (trainingGraph == null) Component.translatable(StarLifterTerminal.TEXT + key)
        else StellarTrainingDesk.responseText(key)

    private fun queueFull() = sync.group("evolutionResearch").getList("queue", Tag.TAG_COMPOUND.toInt()).size >=
        StellarEvolutionProgress.MAX_QUEUE

    private fun resetSheet() {
        val now = motion().nowMs()
        sheetStarted = now
        simulation.reset()
        selectedPart = null
        lastPartClick = -1L
        sheetExploded = false
        sheetMotion.snapTo(0f)
        sheetCamera.restore(StellarResearchCamera.Pose(0.0, 0.0, 1.0))
        traceStarted = null
        playingTrace = ""
    }

    private fun resetDetails() {
        if (readingKey.isNotEmpty()) readingPositions[readingKey] = Reading(detailPosition.offset(), readingHeight)
        readingKey = ""
        detailMotion.scrollTo(0.0, motion().nowMs(), true)
        resetSheet()
    }

    private fun certificateReference(condition: CompoundTag): Component = when (condition.getString("metric")) {
        "node", "technology" -> StellarResearchCanvas.name(condition.getString("reference"))
        "components", "coverage" -> evolution("engineering.role." + condition.getString("reference").lowercase(Locale.ROOT))
        else -> Component.empty()
    }

    private fun certificationDetails(g: GuiGraphics, bounds: ResearchArea, node: StellarResearchGraph.Node,
                                     state: CompoundTag, engineering: CompoundTag) {
        surface(g, bounds)
        val x = bounds.left.toInt() + 8
        val width = bounds.width.toInt() - 16
        if (width <= 0 || bounds.height <= 32) return
        val status = canvas.certificate(node.id)
        val data = sync.group("evolutionCertification")
        val structure = sync.group("structure")
        val project = engineering.getCompound("project")
        val manage = state.getBoolean("canManage")
        val body = ResearchArea(x.toDouble(), bounds.top + 5, (x + width).toDouble(), bounds.bottom - 5)
        val now = motion().nowMs()
        prepareReading(node.id + "/certificate", body.height, now, reduced())
        var row = body.top.toInt() - detailsScroll
        scissor(g, body) {
            fun paragraph(text: Component, color: Int = MUTED, inset: Int = 0) {
                row += wrap(g, text, x + inset, row, (width - inset).coerceAtLeast(8), color) + 3
            }
            fun control(id: String, title: Component, enabled: Boolean = true, inset: Int = 0,
                        visual: State = State.IDLE, marked: Boolean = false, action: () -> Unit) {
                if (row + 14 >= body.top && row < body.bottom)
                    button(g, id, x + inset, row, width - inset, title, enabled, marked = marked,
                        clip = body, state = visual, action = action)
                row += 16
            }
            fun heading(title: Component) {
                row += 5
                g.fill(x, row, x + width, row + 1, 0x60536c78)
                row += 5
                paragraph(title, GOLD)
            }
            val metColor = 0xff74e1a3.toInt()
            fun conditionTitle(title: Component, met: Boolean, inset: Int, group: Boolean, blocking: Boolean) {
                val color = if (met) metColor else if (blocking) ALERT else MUTED
                val verdict = evolution(when {
                    met -> "cert.verdict.met"
                    blocking -> "cert.verdict.unmet"
                    else -> "cert.next.alternative"
                })
                val font = Minecraft.getInstance().font
                val labelWidth = width - inset - 5
                val verdictWidth = font.width(verdict)
                g.fill(x + inset, row, x + inset + 2, row + 8, color)
                val titleColor = if (group) CYAN else BRIGHT
                if (font.width(title) + verdictWidth + 8 <= labelWidth) {
                    line(g, title, x + inset + 5, row, labelWidth - verdictWidth - 8, titleColor)
                    line(g, verdict, x + width - verdictWidth, row, verdictWidth, color)
                    row += 11
                } else {
                    paragraph(title, titleColor, inset + 5)
                    paragraph(verdict, color, inset + 5)
                }
            }
            paragraph(StellarResearchCanvas.name(node.id), GOLD)
            paragraph(evolution("cert.state." + status.name.lowercase(Locale.ROOT)), when (status) {
                StellarEngineeringCertification.State.CERTIFIED -> metColor
                StellarEngineeringCertification.State.INVALIDATED, StellarEngineeringCertification.State.FAILED -> ALERT
                else -> CYAN
            })
            val next = state.contains("stage") && engineering.getInt("stage") == node.stage
            val projectState = project.getString("State")
            val projectStage = project.getInt("Stage")
            val projectSteps = project.getLong("Steps")
            val ongoing = projectState == "ACTIVE" || projectState == "PAUSED"
            val showProject = !project.isEmpty && (ongoing || projectStage == node.stage || next && projectState == "EXPIRED")
            val hasReadings = data.getString("selected") == node.id
            val conditions = if (hasReadings) data.getList("conditions", Tag.TAG_COMPOUND.toInt())
                .filterIsInstance<CompoundTag>() else emptyList()
            val blocking = StellarResearchGuidance.blockingRows(conditions)
            val blockers = blocking.map(conditions::get)
            val positions = engineering.getList("roles", Tag.TAG_COMPOUND.toInt()).filterIsInstance<CompoundTag>()
            val materials = if (next) engineering.getList("materials", Tag.TAG_COMPOUND.toInt())
                .filterIsInstance<CompoundTag>() else emptyList()
            val supplyWait = projectStage == node.stage && projectState == "ACTIVE" &&
                engineering.getString("projectWait") == "supply" && materials.isNotEmpty()
            val structureBlocker = blockers.firstOrNull { it.getString("metric") == "formed" }
            val partBlocker = blockers.firstOrNull { it.getString("metric") in setOf("components", "coverage") }
            val dependency = blockers.firstOrNull {
                it.getString("metric") in setOf("node", "technology") && it.getString("reference") in canvas.graph.byId
            }?.getString("reference")
            val role = if (next && partBlocker != null) positions.firstOrNull {
                it.getString("role").equals(partBlocker.getString("reference"), ignoreCase = true) && it.contains("pos")
            } else null
            fun locatePart(location: CompoundTag) {
                diagnosisPosition = location
                diagnosisOpen = true
                diagnosisRing = -1
                if (trainingGraph != null) trainingGraph.openDiagnostics()
                else diagnosisBounds?.let { terminal?.focusCertification(diagnosisCamera, location, it) }
            }
            fun showMaterials() {
                for (material in materials) {
                    paragraph(evolution("cert.material", Component.translatable(material.getString("id")),
                        format(material.getInt("required")), format(material.getInt("inventory")), format(material.getInt("ae"))))
                }
            }
            val command = Command.EVOLUTION_CERTIFY
            fun scanControl(recommended: Boolean) {
                when (node.kind) {
                    StellarEngineeringCertification.Kind.STAGE_ADVANCEMENT ->
                        control("cert_promote", evolution("promote"), manage && next && engineering.getBoolean("promote") &&
                            sync.response(Command.EVOLUTION_PROMOTE)?.pending() != true, marked = recommended) {
                            submit(Command.EVOLUTION_PROMOTE, node.id, 0)
                        }
                    StellarEngineeringCertification.Kind.OPERATION_PERMISSION -> Unit
                    else -> control("cert_scan", evolution(if (data.getCompound("history").contains("passed"))
                        "cert.revalidate" else "cert.request"), manage &&
                        status in CERTIFICATION_READY && sync.response(command)?.pending() != true, marked = recommended) {
                        submit(command, node.id, 0)
                    }
                }
            }
            var conditionsOffset = 0.0
            val preparing = status == StellarEngineeringCertification.State.SCANNING ||
                status == StellarEngineeringCertification.State.VERIFYING || status == StellarEngineeringCertification.State.REVALIDATING
            val recommendScan = hasReadings && blockers.isEmpty() && status in CERTIFICATION_READY && manage &&
                node.kind != StellarEngineeringCertification.Kind.OPERATION_PERMISSION &&
                (node.kind != StellarEngineeringCertification.Kind.STAGE_ADVANCEMENT || next && engineering.getBoolean("promote"))
            val hasRecommendation = !preparing && (supplyWait || blocking.isNotEmpty() || recommendScan)
            if (hasRecommendation) {
                heading(label("next_step.heading"))
                blockers.firstOrNull { it.getString("metric") == "coverage" }?.let { reading ->
                    val scoped = data.getList("roles", Tag.TAG_COMPOUND.toInt()).filterIsInstance<CompoundTag>().firstOrNull {
                        it.getString("role").equals(reading.getString("reference"), ignoreCase = true)
                    }
                    val gap = scoped?.let { (it.getInt("needed") - it.getInt("qualified")).coerceAtLeast(0) }
                    if (gap != null && gap > 0) paragraph(evolution("cert.next.role_gap", roman(node.tier),
                        format(reading.getString("current").toBigInteger()), format(reading.getString("target").toBigInteger()),
                        certificateReference(reading), format(gap)), CYAN)
                }
                when {
                    supplyWait -> {
                        paragraph(evolution("cert.next.wait_supply"), CYAN)
                        val expanded = node.id in expandedSupply
                        control("cert_next_supply", evolution(if (expanded) "cert.next.hide_supply" else "cert.next.show_supply"),
                            marked = true) {
                            if (!expandedSupply.remove(node.id)) expandedSupply += node.id
                        }
                        if (expanded) showMaterials()
                        if (role != null) control("cert_next_role", evolution("cert.locate_candidate")) { locatePart(role) }
                    }
                    dependency != null ->
                        control("cert_next_dependency", evolution("cert.locate", StellarResearchCanvas.name(dependency)),
                            marked = true) { focusLinked(dependency) }
                    structureBlocker != null && structure.contains("pos") ->
                        control("cert_next_structure", evolution("cert.locate_component"), marked = true) { locatePart(structure) }
                    role != null ->
                        control("cert_next_role", evolution("cert.locate_candidate"), marked = true) { locatePart(role) }
                    recommendScan -> scanControl(true)
                    else -> control("cert_next_conditions", evolution("cert.next.show_conditions"), marked = true) {
                        detailMotion.scrollTo(conditionsOffset, motion().nowMs(), reduced())
                    }
                }
            }
            if (trainingGraph == null && (next || showProject)) {
                heading(evolution("cert.project.title"))
                val projectCommand = Command.EVOLUTION_PROJECT
                val response = sync.response(projectCommand)
                fun projectControl(action: StellarEvolutionCommands.ProjectAction, title: Component, allowed: Boolean = true,
                                   ae: Boolean = false) {
                    val key = "cert_project_" + action.name + if (ae) "_ae" else ""
                    val enabled = allowed && manage && response?.pending() != true
                    control(key, title, enabled, visual = operationState(projectCommand, node.id, key, enabled)) {
                        submit(projectCommand, node.id, action.ordinal, ae, key)
                    }
                }
                if (showProject) {
                    val waiting = engineering.getString("projectWait")
                    val stateLabel = if (projectState == "ACTIVE" && waiting.isNotEmpty())
                        evolution(if (waiting == "pending") "cert.project.checking" else "cert.project.waiting")
                    else workflow("project." + projectState.lowercase(Locale.ROOT))
                    paragraph(evolution("cert.project.summary", stage(projectStage), stateLabel, format(projectSteps)), BRIGHT)
                    val role = project.getString("Role").lowercase(Locale.ROOT)
                    val scope = evolution(if (role.isEmpty()) "cert.project.all_roles" else "engineering.role.$role")
                    paragraph(evolution("cert.project.target", scope, roman(project.getInt("Tier")), project.getInt("Coverage")))
                    when (projectState) {
                        "ACTIVE" -> if (waiting.isNotEmpty() && !supplyWait) paragraph(evolution("cert.project.wait.$waiting"), CYAN)
                        "PAUSED" -> paragraph(evolution("cert.project.resume_hint"))
                        "COMPLETE" -> paragraph(evolution("cert.project.scan_hint"))
                        "EXPIRED" -> paragraph(evolution("cert.project.expired_hint"), ALERT)
                    }
                }
                if (ongoing) {
                    paragraph(evolution(if (project.getBoolean("UseAe")) "cert.source_ae" else "cert.source_inventory"))
                    val action = if (projectState == "ACTIVE") StellarEvolutionCommands.ProjectAction.PAUSE
                        else StellarEvolutionCommands.ProjectAction.RESUME
                    projectControl(action, workflow("project." + action.name.lowercase(Locale.ROOT)))
                    projectControl(StellarEvolutionCommands.ProjectAction.CANCEL, workflow("project.cancel"))
                } else if (next) {
                    if (engineering.getBoolean("formed") && engineering.getBoolean("certified")) {
                        if (projectState != "COMPLETE") paragraph(evolution("cert.project.scan_hint"))
                    } else {
                        val canStart = engineering.getBoolean("formed") && !engineering.getBoolean("certified")
                        if (!engineering.getBoolean("formed")) paragraph(evolution("cert.project.wait.structure"), ALERT)
                        else {
                            paragraph(evolution("cert.project.target", evolution("cert.project.all_roles"),
                                roman(engineering.getInt("tier")), engineering.getInt("coverage")))
                            paragraph(evolution("cert.project.start_hint"))
                        }
                        projectControl(StellarEvolutionCommands.ProjectAction.START, evolution("cert.one_click"), canStart)
                        val networks = engineering.getInt("aeNetworks")
                        if (networks > 0) projectControl(StellarEvolutionCommands.ProjectAction.START,
                            evolution("cert.one_click_ae", networks), canStart, true)
                    }
                }
                if (!manage) paragraph(operationReply("action.read_only"))
                if (response != null && requests[projectCommand]?.sequence == response.request()) {
                    paragraph(operationReply(response.message()), if (response.pending() || response.successful()) CYAN else ALERT)
                }
            }
            if (!recommendScan || supplyWait || preparing) scanControl(false)
            control("cert_diagnose", evolution(if (diagnosisOpen) "cert.close_preview" else "cert.preview")) {
                if (trainingGraph != null) trainingGraph.openDiagnostics()
                else {
                    diagnosisOpen = !diagnosisOpen
                    diagnosisPosition = structure.takeIf { it.contains("pos") }
                }
            }
            if (hasReadings) {
                conditionsOffset = row + detailsScroll - body.top
                heading(evolution("cert.conditions"))
                if (blocking.isEmpty()) paragraph(evolution("cert.next.all_met"), metColor)
                val key = "${node.id}/certificate"
                val expanded = key in expandedConditions
                if (blocking.size < conditions.size) {
                    control("cert_completed", label(if (expanded) "conditions_hide_done" else "conditions_show_done",
                        conditions.count { it.getBoolean("met") })) {
                        if (!expandedConditions.remove(key)) expandedConditions += key
                    }
                }
                for ((index, condition) in conditions.withIndex()) {
                    val required = index in blocking
                    if (!expanded && !required) continue
                    val metric = condition.getString("metric")
                    val ref = condition.getString("reference")
                    val met = condition.getBoolean("met")
                    val inset = (condition.getInt("depth") * 8).coerceAtMost(width / 4)
                    if (metric.isEmpty()) {
                        row += 3
                        conditionTitle(evolution("cert.group." + condition.getString("group"), condition.getInt("minimum")),
                            met, inset, true, required)
                        continue
                    }
                    val reference = certificateReference(condition)
                    conditionTitle(evolution("cert.metric.$metric", reference), met, inset, false, required)
                    val readingDigits = condition.getString("current")
                    val current = if (condition.contains("currentExponent")) {
                        "≈ ${readingDigits.take(1)}.${readingDigits.drop(1)}e+${condition.getInt("currentExponent")}"
                    } else format(readingDigits.toBigInteger())
                    val target = format(condition.getString("target").toBigInteger())
                    val reading = if (metric == "coverage") evolution("cert.reading_percent", current, target)
                        else evolution("cert.reading", current, target)
                    paragraph(if (!required) reading else evolution(
                        if (metric == "coverage") "cert.reading_gap_percent" else "cert.reading_gap",
                        reading, format(condition.getString("missing").toBigInteger())), MUTED, inset + 5)
                    if (required && ref in canvas.graph.byId)
                        control("cert_related_$index", evolution("cert.locate", reference), inset = inset + 5) { focusLinked(ref) }
                    if (required && (metric == "formed" || metric == "components" || metric == "coverage")) {
                        val location = if (metric == "formed") structure.takeIf { it.contains("pos") } else positions.firstOrNull {
                            next && it.getString("role").equals(ref, ignoreCase = true) && it.contains("pos")
                        }
                        paragraph(evolution(if (metric == "formed") "cert.fix_formed" else "cert.fix_role"), MUTED, inset)
                        if (location == null) {
                            paragraph(evolution("cert.no_location"), MUTED, inset)
                        } else {
                            val description = if (metric == "formed") diagnosisText(location) else evolution("cert.candidate")
                            paragraph(evolution("cert.fault_location", description,
                                BlockPos.of(location.getLong("pos")).toShortString()), MUTED, inset)
                            control("cert_fault_$index", evolution(if (metric == "formed") "cert.locate_component" else "cert.locate_candidate"),
                                inset = inset + 5) { locatePart(location) }
                        }
                    }
                    row += 2
                }
                if (next) {
                    if (!supplyWait && materials.isNotEmpty()) {
                        heading(evolution("cert.project.materials"))
                        showMaterials()
                    }
                    heading(evolution("cert.project.components"))
                    for (role in positions) {
                        if (node.definition.role.isNotEmpty() && role.getString("role") != node.definition.role) continue
                        val counts = role.getIntArray("counts")
                        paragraph(evolution("cert.role_counts", evolution("engineering.role." + role.getString("role")),
                            counts.joinToString(" / "), role.getInt("coverage"), role.getInt("missing")))
                        if (node.definition.role.isNotEmpty() && role.contains("pos"))
                            control("cert_upgrade_component", evolution("cert.upgrade_component"), manage && role.getBoolean("upgrade") &&
                                sync.response(Command.EVOLUTION_UPGRADE)?.pending() != true) {
                                sync.submit(Command.EVOLUTION_UPGRADE, false, "", role.getInt("from"), role.getLong("pos"))
                            }
                    }
                }
                val history = data.getCompound("history")
                if (!history.isEmpty) {
                    heading(evolution("cert.archive"))
                    if (status == StellarEngineeringCertification.State.CERTIFIED && row + 32 > body.top && row < body.bottom) {
                        val reveal = if (reduced()) 1.0 else canvas.certificationPulse(node.id, now) ?: 1.0
                        StellarResearchVectors.seal(g, body.right - 32, row.toDouble(), 30.0, reveal, 195)
                    }
                    if (history.contains("passed")) paragraph(evolution("cert.passed_at", history.getCompound("passed").getLong("tick")))
                    if (trainingGraph == null && ShanhaiUiClientConfig.humanisticPrompts() && history.contains("passed") &&
                        status == StellarEngineeringCertification.State.CERTIFIED &&
                        (node.kind == StellarEngineeringCertification.Kind.STRUCTURE_CERTIFICATION ||
                            node.kind == StellarEngineeringCertification.Kind.SYSTEM_CERTIFICATION)) {
                        paragraph(EngineeringRecognition.inline(Event.CERTIFICATION), GOLD)
                    }
                    for (record in history.getList("recent", Tag.TAG_COMPOUND.toInt()).filterIsInstance<CompoundTag>().asReversed())
                        paragraph(evolution("cert.receipt", record.getLong("tick"), record.getLong("revision"),
                            evolution("cert.result." + record.getString("reason"))))
                }
            } else paragraph(evolution("cert.conditions_pending"))
            heading(evolution("cert.project.context"))
            paragraph(evolution("cert.identity", "UUHI-STC-CERT/" + node.id, stage(node.stage), roman(node.tier)), CYAN)
            paragraph(evolution("cert.stages", stage(state.getInt("stage")), stage(state.getInt("certifiedStage")),
                roman(state.getInt("structureTier")), stage(state.getInt("authorizationStage")), stage(state.getInt("operating"))))
            paragraph(evolution(when {
                node.kind == StellarEngineeringCertification.Kind.STAGE_ADVANCEMENT -> "cert.impact.advancement"
                node.kind == StellarEngineeringCertification.Kind.OPERATION_PERMISSION -> "cert.impact.permission"
                node.id == StellarEngineeringCertification.certificationId(node.stage) -> "cert.impact.stage"
                node.definition.role.isNotEmpty() -> "cert.impact.role"
                else -> "cert.impact.condition"
            }))
            if (trainingGraph == null && ShanhaiUiClientConfig.humanisticPrompts()) {
                if (status == StellarEngineeringCertification.State.FAILED)
                    paragraph(EngineeringRecognition.inline(Event.CERTIFICATION_RETRY))
                if (projectStage == node.stage && projectSteps > 0) {
                    if (ongoing) paragraph(EngineeringRecognition.inline(Event.PROJECT_PROGRESS))
                    if (projectState == "COMPLETE")
                        EngineeringRecognition.lines(Event.PROJECT_COMPLETE, stage(projectStage)).forEach { paragraph(it, GOLD) }
                }
            }
        }
        finishDetails(g, body, row)
    }

    private fun drawDiagnosis(g: GuiGraphics, area: ResearchArea, mx: Int, my: Int, now: Long, still: Boolean) {
        if (terminal == null || area.width < 80 || area.height < 60) return
        surface(g, area)
        val structure = sync.group("structure")
        val target = diagnosisPosition ?: structure.takeIf { it.contains("pos") }
        val bounds = ResearchArea(area.left, area.top + 21, area.right, area.bottom - 19)
        if (target != null && target != lastDiagnosisTarget) {
            terminal.focusCertification(diagnosisCamera, target, bounds)
        }
        lastDiagnosisTarget = target
        diagnosisBounds = bounds
        diagnosisCamera.advance(now, still)
        terminal.drawCertificationPreview(g, diagnosisCamera, bounds, diagnosisRing, target, mx, my)
        val width = ((area.width - 10) / 5).toInt()
        for (ring in -1..3) {
            button(g, "diagnosis_ring_$ring", area.left.toInt() + 5 + (ring + 1) * width, area.top.toInt() + 4,
                width - 2, evolution(if (ring == -1) "cert.rings_all" else "cert.ring", ring + 1),
                marked = diagnosisRing == ring) { diagnosisRing = ring }
        }
        val text = when {
            target != null -> evolution("cert.fault_location", diagnosisText(target), BlockPos.of(target.getLong("pos")).toShortString())
            structure.getBoolean("unloaded") -> evolution("cert.unloaded")
            else -> evolution("cert.no_location")
        }
        line(g, text, area.left.toInt() + 7, area.bottom.toInt() - 14, area.width.toInt() - 14, ALERT)
    }

    private fun diagnosisText(target: CompoundTag): Component = when {
        target.getBoolean("unloaded") -> evolution("cert.unloaded")
        target.contains("from") -> evolution("cert.candidate")
        target.contains("actual") && target.contains("expected") -> evolution("cert.fault",
            Component.translatable(target.getString("actual")), Component.translatable(target.getString("expected")))
        target.contains("actual") -> evolution("cert.actual_only", Component.translatable(target.getString("actual")))
        else -> evolution("cert.scan_position")
    }

    private fun toggleSheet() {
        if (sheetFullscreen) {
            sheetFullscreen = false
            document = documentBeforeSheet
        } else {
            documentBeforeSheet = document
            document = true
            sheetFullscreen = true
        }
    }

    internal fun focusLinked(id: String) {
        if (id !in canvas.graph.byId) return
        if (id != canvas.selected && id in canvas.path) trainingEvent(StellarTrainingEvent.Type.DEPENDENCY, id)
        if (trainingGraph == null && id in canvas.graph.byId[canvas.selected]?.dependencies.orEmpty()) {
            PersonnelTraining.observe("research_dependency")
        }
        if (document && mode != View.SYSTEM) {
            canvas.focusRelated(id, null)
            selectedCue()
            return
        }
        document = false
        if (mode == View.SYSTEM) setView(View.ENGINEERING)
        canvas.pathEnabled = true
        val layout = viewLayout
        val anchor = if (layout?.floating == true) layout.right?.left?.times(.5) else null
        canvas.focusRelated(id, anchor)
        selectedCue()
    }

    private fun finishDetails(g: GuiGraphics, body: ResearchArea, lastRow: Int) {
        detailBody = body
        val content = (lastRow + detailsScroll - body.top).coerceAtLeast(0.0)
        if (readingHeight != content || readingViewport != body.height) {
            readingHeight = content
            readingViewport = body.height
            detailPosition.resize(body.height, content)
        }
        if (detailPosition.maxOffset() <= 0) return
        val height = body.height.toInt()
        val top = body.top.toInt() + detailPosition.thumbTop(height)
        val x = body.right.toInt() + 1
        g.fill(x, body.top.toInt(), x + 2, body.bottom.toInt(), 0x263f7b9d)
        g.fill(x, top, x + 2, top + detailPosition.thumbHeight(height), CYAN)
        if (detailPosition.offset() > .5)
            g.fill(body.left.toInt(), body.top.toInt(), body.right.toInt(), body.top.toInt() + 1, 0xff536c78.toInt())
        if (detailPosition.offset() < detailPosition.maxOffset() - .5)
            g.fill(body.left.toInt(), body.bottom.toInt() - 1, body.right.toInt(), body.bottom.toInt(), 0xff536c78.toInt())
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
            val ink = ResearchInk(g)
            for ((x, y, node) in mapDots) {
                val color = when {
                    node.promotes == 14 -> GOLD
                    canvas.level(node.id) > 0 -> node.branch.color
                    canvas.status(node.id).available -> 0xfff9f5d0.toInt()
                    else -> StellarResearchGraphRenderer.alpha(node.branch.color, 103)
                }
                ink.rect(cx + x - 1, cy + y - 1, cx + x + 1, cy + y + 1, color)
            }
            val actual = mapWorld(bounds, canvas.camera.visible(canvas.view))
            ink.rect(actual.left.toInt(), actual.top.toInt(), actual.right.toInt(), actual.bottom.toInt(), 0x247ccbed)
            ink.rectOutline(actual.left.toInt(), actual.top.toInt(), actual.width.roundToInt().coerceAtLeast(1),
                actual.height.roundToInt().coerceAtLeast(1), CYAN)
            canvas.graph.byId[canvas.selected]?.let { node ->
                val px = cx + ((node.x - graph.bounds.cx) * mapScale).roundToInt()
                val py = cy + ((node.y - graph.bounds.cy) * mapScale).roundToInt()
                ink.rectOutline(px - 3, py - 3, 7, 7, GOLD)
            }
            graph.landmark(canvas.activeStage)?.let { node ->
                val px = cx + ((node.x - graph.bounds.cx) * mapScale).roundToInt()
                val py = cy + ((node.y - graph.bounds.cy) * mapScale).roundToInt()
                ink.rectOutline(px - 4, py - 4, 9, 9, CYAN)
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
                if (trainingGraph == null && !certification && result) {
                    EngineeringRecognition.promotion(event.stage)?.let { milestone ->
                        EngineeringRecognition.lines(milestone).forEachIndexed { index, text ->
                            add(text to if (index == 2) MUTED else GOLD)
                        }
                    }
                }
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
                val ink = ResearchInk(g)
                val radius = 14 + bounds.width * .69 * frame.wave
                val opacity = 1 - frame.wave
                ink.outline(StellarResearchGraphRenderer.CIRCLE, x, y, radius,
                    StellarResearchGraphRenderer.alpha(color, (140 * opacity).toInt()), 1.7)
                ink.outline(StellarResearchGraphRenderer.CIRCLE, x, y, radius * .73,
                    StellarResearchGraphRenderer.alpha(GOLD, (108 * opacity).toInt()), 1.0, radius * .08, 24)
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
            val icon = ResourceLocation.tryParse(legacy.getString("Source"))?.let(ForgeRegistries.ITEMS::getValue)
            if (icon != null) g.renderItem(ItemStack(icon), x + 3, y + 3)
        }
    }


    fun press(x: Double, y: Double, button: Int) {
        if (closing) return
        if (trainingVisible) { trainingDesk?.press(x, y, button); return }
        if (skipStartup() || !inputReady) return
        if (trainingGraph?.graphPaused() == true) {
            if (button == 0) pressed = buttons.lastOrNull { it.id in TRAINING_PAUSED_BUTTONS && it.active && it.area.contains(x, y) }?.id
            return
        }
        if (searchPopup?.contains(x, y) == true) {
            if (button == 0) {
                pressed = buttons.lastOrNull { it.id.startsWith("search_result_") && it.area.contains(x, y) }?.id
                if (pressed != null) focused = pressed
            }
            return
        }
        if ((button == 0 || button == 2) && diagnosisBounds?.contains(x, y) == true &&
            (orientationModel?.contains(x, y) == true || !covered(x, y))) {
            diagnosisCamera.begin(button, motion().nowMs())
            return
        }
        if (orientation?.open == true && button != 0) return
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
            if (orientation?.open == true) return
            val body = detailBody
            if (body != null && x in body.right..body.right + 4 && y in body.top..<body.bottom &&
                detailPosition.beginDrag(y - body.top, body.height.toInt())) {
                detailMotion.synchronize()
                return
            }
            val desk = engineeringLayout
            if (desk != null && desk.inspector != null && !desk.floatingInspector &&
                y in desk.center.top..<desk.center.bottom && kotlin.math.abs(desk.inspector.left - x) <= 4) {
                panelDrag = PanelDrag(false, rightFraction)
                return
            }
            if (timelineTrack?.contains(x, y) == true && desk?.inspector?.contains(x, y) != true) {
                timelineDrag = simulation.time
                seekSimulation(x)
                return
            }
            val panes = viewLayout
            if (!document && panes != null && y in panes.area.top..<panes.area.bottom) {
                val left = panes.left
                val right = panes.right
                if (!panes.floating && left != null && kotlin.math.abs(left.right - x) <= 4) {
                    panelDrag = PanelDrag(true, leftFraction)
                    return
                }
                if (right != null && y >= right.top && kotlin.math.abs(right.left - x) <= 4) {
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
        if (engineeringLayout != null) {
            if (engineeringLayout?.inspector?.contains(x, y) != true && sheetViewport?.contains(x, y) == true) {
                if (button == 0 || button == 2) sheetCamera.begin(motion().nowMs())
                if (button == 1) diagramBoxOrigin = x to y
            }
            return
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
        if (canvas.selected != selected || (trainingGraph != null && button == 0 && canvas.hit(x, y)?.id == selected)) selectedCue()
    }

    fun drag(x: Double, y: Double, button: Int, dx: Double, dy: Double) {
        if (trainingVisible) { trainingDesk?.drag(x, y, button, dx, dy); return }
        if (!inputReady) return
        if (closing || pressed != null) return
        if (diagnosisCamera.owns(button)) {
            diagnosisBounds?.let { diagnosisCamera.drag(dx, dy, it.width.toInt(), it.height.toInt(), motion().nowMs()) }
            return
        }
        if (orientation?.open == true) return
        val resized = panelDrag
        if (button == 0 && resized != null) {
            val width = Minecraft.getInstance().window.guiScaledWidth.toDouble()
            if (resized.left) leftFraction = ((x - 6) / width).coerceIn(.12, .17)
            else rightFraction = if (viewLayout?.floating == true) ((width - 6 - x) / width).coerceIn(.26, .65)
                else ((width - 6 - x) / width).coerceIn(.20, .39)
            return
        }
        val body = detailBody
        if (timelineDrag != null) seekSimulation(x)
        else if (diagramBoxOrigin != null && button == 1) {
            val view = sheetViewport ?: return
            val (fromX, fromY) = diagramBoxOrigin ?: return
            val toX = x.coerceIn(view.left, view.right)
            val toY = y.coerceIn(view.top, view.bottom)
            diagramBox = ResearchArea(minOf(fromX, toX), minOf(fromY, toY), maxOf(fromX, toX), maxOf(fromY, toY))
        } else if (detailPosition.dragging() && body != null) {
            detailPosition.dragTo(y - body.top, body.height.toInt())
            detailMotion.synchronize()
        } else if (sheetCamera.dragging) schematicView?.let { sheetCamera.drag(dx / it.unit, dy / it.unit, motion().nowMs()) }
        else if (systemCamera.dragging) systemCamera.drag(dx, dy, motion().nowMs())
        else if (button == 0 && mapDrag != null) mapBounds?.let { moveMap(it, x, y) }
        else if (canvas.drag(button, dx, dy) && (dx != 0.0 || dy != 0.0))
            trainingEvent(StellarTrainingEvent.Type.PAN, mode.name.lowercase(Locale.ROOT))
    }

    fun release(x: Double, y: Double, button: Int) {
        if (trainingVisible) { trainingDesk?.release(x, y, button); if (trainingDesk?.visible == false) trainingVisible = false; return }
        if (trainingGraph?.graphPaused() == true) {
            val id = pressed
            pressed = null
            if (button == 0 && id in TRAINING_PAUSED_BUTTONS)
                buttons.lastOrNull { it.id == id && it.active && it.area.contains(x, y) }?.onClick?.invoke()
            return
        }
        if (!inputReady) return
        if (closing) return
        if (diagnosisCamera.owns(button)) {
            val clicked = diagnosisCamera.release(motion().nowMs())
            val bounds = diagnosisBounds
            if (clicked && bounds != null && bounds.contains(x, y)) {
                val part = StarLifterTerminalPreview.pickGuidePart(((x - bounds.left) / bounds.width).toFloat(),
                    ((y - bounds.top) / bounds.height).toFloat())
                if (part != null) {
                    if (orientation?.open == true && orientationModel != null) {
                        orientationRing = part.ring()
                        orientation?.observe(StellarOrientation.Predicate.ACTION, "orientation_model")
                        return
                    }
                    diagnosisRing = part.ring()
                    val role = when (part.surface()) {
                        StarLifterGeometry.Surface.SOCKET -> StellarStructureTiers.Role.ENERGY
                        StarLifterGeometry.Surface.CONDUIT -> StellarStructureTiers.Role.TRANSFER
                        StarLifterGeometry.Surface.EXTRACTOR -> StellarStructureTiers.Role.EXTRACTION
                        else -> null
                    }
                    val targetStage = sync.group("evolutionEngineering").getInt("stage")
                    val certificate = role?.let { StellarEngineeringCertification.roleId(targetStage, it) }
                        ?: "cert_foundation"
                    canvas.focus(certificate)
                    selectedCue()
                }
            }
            return
        }
        if (button == 0 && timelineDrag != null) {
            seekSimulation(x)
            timelineDrag = null
            return
        }
        if (button == 1 && diagramBoxOrigin != null) {
            val selection = diagramBox
            val view = schematicView
            if (selection != null && view != null && selection.width >= 8 && selection.height >= 8) {
                val scale = sheetCamera.pose.scale * minOf(view.viewport.width / selection.width, view.viewport.height / selection.height)
                sheetCamera.focus(sheetCamera.worldX(view.cameraSpace, view.localX(selection.cx)),
                    sheetCamera.worldY(view.cameraSpace, view.localY(selection.cy)), scale.coerceIn(.30, 3.0), reduced())
            }
            diagramBox = null
            diagramBoxOrigin = null
            return
        }
        if (button == 0 && detailPosition.endDrag()) return
        if ((button == 0 || button == 2) && sheetCamera.dragging) {
            sheetCamera.release(motion().nowMs(), true)
            return
        }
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
        if (orientation?.open == true) return
        if (engineeringLayout != null) return
        val selection = canvas.selected
        canvas.release(if (covered(x, y)) -1.0 else x, y, button) {
            document = true
            canvas.close()
            if (trainingGraph == null && mode != View.SYSTEM) PersonnelTraining.observe("research_node")
        }
        if (canvas.selected != selection) selectedCue()
    }

    fun scroll(x: Double, y: Double, delta: Double) {
        if (trainingVisible) { trainingDesk?.scroll(x, y, delta); return }
        if (closing || skipStartup() || !inputReady) return
        if (searchPopup?.contains(x, y) == true) {
            if (delta != 0.0) canvas.moveSearchChoice(if (delta > 0) -1 else 1)
            return
        }
        diagnosisBounds?.takeIf { it.contains(x, y) && (orientationModel != null || !covered(x, y)) }?.let {
            diagnosisCamera.wheel(delta, (x - it.cx) / it.width, (y - it.cy) / it.height, motion().nowMs())
            return
        }
        if (orientation?.open == true) {
            orientationScroll = (orientationScroll - (delta * 30).roundToInt()).coerceIn(0, orientationOverflow)
            return
        }
        engineeringLayout?.let { desk ->
            val now = motion().nowMs()
            when {
                desk.inspector?.contains(x, y) == true -> inspectionMotion.scrollBy(-delta * 30, now, reduced())
                sheetViewport?.contains(x, y) == true -> zoomSheet(delta, x, y)
                detailBody?.contains(x, y) == true -> detailMotion.scrollBy(-delta * 30, now, reduced())
            }
            return
        }
        val info = viewLayout
        if (info?.right?.contains(x, y) == true) {
            if (sheetFullscreen && sheetViewport?.contains(x, y) == true) zoomSheet(delta, x, y)
            else if (detailBody?.contains(x, y) == true) detailMotion.scrollBy(-delta * 30, motion().nowMs(), reduced())
        } else if (info?.left?.contains(x, y) == true) {
            leftScroll = (leftScroll - (delta * 27).roundToInt()).coerceIn(0, leftOverflow)
        } else {
            presentation.cameraTaken = true
            if (mapBounds?.contains(x, y) == true) zoom(delta)
            else if (mode != View.SYSTEM) {
                if (canvas.wheel(x, y, delta)) {
                    zoomCue(delta)
                    trainingEvent(StellarTrainingEvent.Type.ZOOM, mode.name.lowercase(Locale.ROOT))
                }
            } else systemViewport?.takeIf { it.contains(x, y) }?.let {
                systemChanged = 0
                systemCamera.zoom(it, x, y, delta, reduced())
            }
        }
    }

    fun key(key: Int, scan: Int, modifiers: Int) {
        if (closing) return
        if (trainingVisible) { trainingDesk?.key(key, scan, modifiers); if (trainingDesk?.visible == false) trainingVisible = false; return }
        if (!inputReady && key == GLFW.GLFW_KEY_ESCAPE) {
            collapse()
            return
        }
        if (startup.active) {
            if (key == GLFW.GLFW_KEY_TAB || key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_SPACE ||
                key in GLFW.GLFW_KEY_RIGHT..GLFW.GLFW_KEY_UP || key == GLFW.GLFW_KEY_HOME ||
                key == GLFW.GLFW_KEY_N || key == GLFW.GLFW_KEY_F || key == GLFW.GLFW_KEY_G ||
                key == GLFW.GLFW_KEY_I || key == GLFW.GLFW_KEY_EQUAL || key == GLFW.GLFW_KEY_MINUS ||
                key == GLFW.GLFW_KEY_KP_ADD || key == GLFW.GLFW_KEY_KP_SUBTRACT) skipStartup()
            return
        }
        if (!inputReady) return
        if (orientation?.open != true && !document && canvas.searching()) {
            when (key) {
                GLFW.GLFW_KEY_UP, GLFW.GLFW_KEY_DOWN -> {
                    canvas.moveSearchChoice(if (key == GLFW.GLFW_KEY_UP) -1 else 1)
                    canvas.searchChoices().getOrNull(canvas.searchChoice)?.let {
                        Minecraft.getInstance().narrator.sayNow(StellarResearchCanvas.name(it.id))
                    }
                    return
                }
                GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> {
                    canvas.searchChoices().getOrNull(canvas.searchChoice)?.let(::chooseSearch)
                    return
                }
            }
        }
        if (orientation?.open == true) {
            when (key) {
                GLFW.GLFW_KEY_ESCAPE -> { orientation?.pause(); pressed = null; return }
                GLFW.GLFW_KEY_UP, GLFW.GLFW_KEY_DOWN -> {
                    orientationScroll = (orientationScroll + if (key == GLFW.GLFW_KEY_UP) -30 else 30)
                        .coerceIn(0, orientationOverflow)
                    return
                }
                GLFW.GLFW_KEY_TAB, GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_SPACE -> Unit
                else -> return
            }
        }
        if (key in GLFW.GLFW_KEY_RIGHT..GLFW.GLFW_KEY_UP || key == GLFW.GLFW_KEY_HOME ||
            key == GLFW.GLFW_KEY_N || key == GLFW.GLFW_KEY_EQUAL || key == GLFW.GLFW_KEY_MINUS ||
            key == GLFW.GLFW_KEY_KP_ADD || key == GLFW.GLFW_KEY_KP_SUBTRACT) presentation.cameraTaken = true
        val selection = canvas.selected
        val previousSearch = if (trainingGraph == null) "" else canvas.searchText()
        if (orientation?.open != true && !document && canvas.key(key, scan, modifiers)) {
            if (canvas.selected != selection) selectedCue()
            if (trainingGraph != null) {
                val query = canvas.searchText()
                if (query != previousSearch && query.isNotBlank()) trainingEvent(StellarTrainingEvent.Type.SEARCH, query)
            }
            return
        }
        when (key) {
            GLFW.GLFW_KEY_ESCAPE -> {
                val map = mapDrag
                val resizing = panelDrag
                if (contextMenu != null) {
                    contextMenu = null
                    StarLifterTerminalSounds.TREE_BACK.research(1f)
                } else if (diagnosisOpen) {
                    diagnosisCamera.cancel(motion().nowMs())
                    diagnosisOpen = false
                } else if (timelineDrag != null) {
                    simulation.seek(requireNotNull(timelineDrag), simulationDuration)
                    timelineDrag = null
                } else if (diagramBoxOrigin != null) {
                    diagramBoxOrigin = null
                    diagramBox = null
                }
                else if (detailPosition.cancelDrag()) detailMotion.synchronize()
                else if (systemCamera.cancel()) return
                else if (resizing != null) {
                    if (resizing.left) leftFraction = resizing.original else rightFraction = resizing.original
                    panelDrag = null
                } else if (map != null) {
                    canvas.camera.restore(map)
                    mapDrag = null
                } else if (pressed != null) {
                    pressed = null
                } else if (sheetCamera.cancel()) return
                else if (sheetFullscreen) toggleSheet()
                else if (executionMenu) executionMenu = false
                else if (skipPresentation()) return
                else if (document) {
                    if (mode == View.SYSTEM) document = false else closeEngineeringWorkspace()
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
                buttons.firstOrNull { it.id == focused && it.active }?.let {
                    keyboardPressed = it.id
                    keyboardPressUntil = motion().nowMs() + 115
                    activate(it)
                }
            }
            GLFW.GLFW_KEY_LEFT -> if (!document && mode != View.SYSTEM) canvas.navigate(-1, 0) else Unit
            GLFW.GLFW_KEY_RIGHT -> if (!document && mode != View.SYSTEM) canvas.navigate(1, 0) else Unit
            GLFW.GLFW_KEY_UP -> if (document) detailMotion.scrollBy(-20.0, motion().nowMs(), reduced())
                else if (mode != View.SYSTEM) canvas.navigate(0, -1) else Unit
            GLFW.GLFW_KEY_DOWN -> if (document) detailMotion.scrollBy(20.0, motion().nowMs(), reduced())
                else if (mode != View.SYSTEM) canvas.navigate(0, 1) else Unit
            GLFW.GLFW_KEY_EQUAL, GLFW.GLFW_KEY_KP_ADD -> if (schematicView != null) zoomSheet(1.0) else if (!document) zoom(1.0)
            GLFW.GLFW_KEY_MINUS, GLFW.GLFW_KEY_KP_SUBTRACT -> if (schematicView != null) zoomSheet(-1.0) else if (!document) zoom(-1.0)
            GLFW.GLFW_KEY_HOME -> {
                if (schematicView != null) sheetCamera.focus(0.0, 0.0, 1.0, reduced())
                else if (mode == View.SYSTEM) systemCamera.focus(0.0, 0.0, 1.0)
                else if (modifiers and GLFW.GLFW_MOD_SHIFT != 0) canvas.focusResearch() else canvas.overview()
                StarLifterTerminalSounds.TREE_CENTER.research(1f)
            }
            GLFW.GLFW_KEY_PAGE_UP, GLFW.GLFW_KEY_PAGE_DOWN -> detailBody?.let {
                detailMotion.scrollBy(if (key == GLFW.GLFW_KEY_PAGE_UP) -it.height else it.height, motion().nowMs(), reduced())
            }
            GLFW.GLFW_KEY_N -> if (!document && mode != View.SYSTEM) canvas.nextAvailable() else Unit
            GLFW.GLFW_KEY_F -> canvas.focusSearch()
            GLFW.GLFW_KEY_G -> setView(View.entries[(mode.ordinal + 1) % View.entries.size])
            GLFW.GLFW_KEY_D -> if (mode == View.ENGINEERING) cycleScope()
            GLFW.GLFW_KEY_L -> canvas.showAllLinks = !canvas.showAllLinks
            GLFW.GLFW_KEY_S -> cycleFilter()
            GLFW.GLFW_KEY_I -> if (document && mode != View.SYSTEM) toggleSheet() else immersive = !immersive
        }
        if (key in GLFW.GLFW_KEY_RIGHT..GLFW.GLFW_KEY_UP || key == GLFW.GLFW_KEY_N) {
            if (canvas.selected != selection) selectedCue()
        }
    }

    private fun skipStartup(): Boolean {
        if (!startup.skip()) return false
        stopEntranceSound()
        suppressStartupAudio = true
        buttons.clear()
        StarLifterProfile.mark("stellar.research.startup.skip")
        return true
    }

    fun typed(code: Char, modifiers: Int) {
        if (trainingVisible) { trainingDesk?.typed(code, modifiers); return }
        if (!closing && inputReady && !document && orientation?.open != true) {
            val selection = canvas.selected
            if (canvas.typed(code, modifiers) && trainingGraph != null) {
                val query = canvas.searchText()
                if (query.isNotBlank()) trainingEvent(StellarTrainingEvent.Type.SEARCH, query)
                if (selection != canvas.selected) selectedCue()
            }
        }
    }

    fun pointer(x: Int, y: Int) {
        mouseX = x
        mouseY = y
    }

    private fun covered(x: Double, y: Double) = viewLayout?.left?.contains(x, y) == true ||
            viewLayout?.right?.contains(x, y) == true

    fun clearTrainingPointer() {
        stopPointer()
        canvas.close()
    }

    private fun stopPointer() {
        panelDrag = null
        contextMenu = null
        mapDrag?.let(canvas.camera::restore)
        mapDrag = null
        canvas.camera.cancel()
        systemCamera.cancel()
        diagnosisCamera.cancel(motion().nowMs())
        sheetCamera.cancel()
        timelineDrag?.let { simulation.seek(it, simulationDuration) }
        timelineDrag = null
        diagramBox = null
        diagramBoxOrigin = null
        if (detailPosition.cancelDrag()) detailMotion.synchronize()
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
                canvas.graph.nodes.lastOrNull { it.branch == branch && it.growth == 0 }?.let {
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

    private fun submit(command: Command, id: String, number: Int, priority: Boolean = false, control: String = "") {
        if (trainingGraph?.allowGraphActions() == false) return
        if (sync.submit(command, priority, id, number, 0)) {
            sync.response(command)?.let { requests[command] = Request(it.request(), id, control) }
            researchSound(StarLifterTerminalSounds.TREE_SUBMIT, 1f)
        }
    }

    internal fun selectedCue() {
        if (canvas.selected in canvas.graph.byId) {
            orientation?.observe(StellarOrientation.Predicate.SELECT, canvas.selected)
            trainingEvent(StellarTrainingEvent.Type.SELECT, canvas.selected)
            trainingEvent(StellarTrainingEvent.Type.INSPECT, canvas.selected)
        }
        if (viewLayout?.floating == true && !immersive) floatingPane = Pane.INSPECTOR
        presentation.cameraTaken = true
        val selected = canvas.selected
        if (selected.isEmpty()) return
        val status = canvas.status(selected)
        val cue = if (status.available || status == StellarResearchCanvas.Status.COMPLETE)
            StarLifterTerminalSounds.TREE_SELECT else StarLifterTerminalSounds.TREE_LOCKED
        researchSound(cue, 1f)
        Minecraft.getInstance().narrator.sayNow(lines(StellarResearchCanvas.name(selected), label(status.key)))
    }

    internal fun zoom(amount: Double) {
        val system = mode == View.SYSTEM
        val view = if (system) systemViewport ?: return else canvas.view
        val camera = if (system) systemCamera else canvas.camera
        camera.zoom(view, view.cx, view.cy, amount, reduced())
        zoomCue(amount)
        if (!system && amount != 0.0 && trainingGraph == null) PersonnelTraining.observe("research_zoom")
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
            else -> playControlSound(StarLifterTerminalSounds.TREE_SELECT)
        }
        button.onClick()
        orientation?.observe(StellarOrientation.Predicate.ACTION, button.id)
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

    private fun zoomSheet(delta: Double, x: Double? = null, y: Double? = null) {
        schematicView?.let {
            sheetCamera.zoom(it.cameraSpace, it.localX(x ?: it.viewport.cx), it.localY(y ?: it.viewport.cy),
                delta, reduced() || budget.quality == 0, .30)
        }
    }

    private fun seekSimulation(x: Double) {
        val track = timelineTrack ?: return
        simulation.seek((x - track.left) / track.width * simulationDuration, simulationDuration)
    }

    private fun playControlSound(sound: StarLifterTerminalSounds = StarLifterTerminalSounds.NAVIGATE, pitch: Float = 1f) {
        val now = motion().nowMs()
        if (now < nextControlSound && (sound == StarLifterTerminalSounds.NAVIGATE ||
                sound == StarLifterTerminalSounds.TREE_SELECT)) return
        nextControlSound = now + 90
        sound.research(pitch)
    }

    private var mouseX = -1
    private var mouseY = -1

    private fun button(g: GuiGraphics, id: String, x: Int, y: Int, w: Int, title: Component, enabled: Boolean = true,
                       marked: Boolean = false, clip: ResearchArea? = null, height: Int = 14, quiet: Boolean = false,
                       state: State = State.IDLE, progress: Float? = null, iconOnly: Boolean = false,
                       action: () -> Unit) {
        if (w < 4) return
        val area = area(x, y, w, height)
        val hit = if (clip == null) area else ResearchArea(maxOf(area.left, clip.left), maxOf(area.top, clip.top),
            minOf(area.right, clip.right), minOf(area.bottom, clip.bottom))
        if (hit.height <= 0 || hit.width <= 0) return
        val hover = hit.contains(mouseX.toDouble(), mouseY.toDouble())
        val active = enabled && state.actionable
        val focus = active && focused == id
        val down = active && (pressed == id && hover || keyboardPressed == id && frameMillis < keyboardPressUntil)
        val visual = controlMotion.state(active, marked, hover, focus, down, state)
        val inset = controlMotion.draw(g, id, x, y, w, height, visual, focus, down, marked, progress, quiet,
            glass.takeIf { glassReady })
        val textWidth = w - inset - 2
        if (!quiet && !iconOnly && textWidth >= 9) {
            line(g, title, x + inset, y + ((height - 8) / 2).coerceIn(0, 3) + if (down) 1 else 0, textWidth,
                if (active || state == State.COMPLETED || state == State.PROCESSING) BRIGHT else MUTED)
        }
        if (!quiet && hover && (iconOnly || textWidth < 9 || Minecraft.getInstance().font.width(title) > textWidth)) tooltip = title
        buttons.add(Button(id, hit, title, active, action))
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
        if (glassReady) {
            glass.panel(g, x, y, w, h, Material.DENSE, 0f)
            return
        }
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
        // ResearchInk submits directly to the GUI buffer. Flush before its scissor changes.
        g.flush()
        g.enableScissor(bounds.left.toInt(), bounds.top.toInt(), bounds.right.toInt(), bounds.bottom.toInt())
        val previous = textClip
        textClip = bounds
        try { draw() } finally {
            g.flush()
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
        private val TRAINING_PREFIXES = setOf("favorite", "queue", "research", "promote")
        private const val TRAINING_CONTROLS_Y = 86
        private const val TRAINING_GRAPH_TOP = 102
        private val TRAINING_PAUSED_BUTTONS = setOf("training_pause", "back", "training_replay")
        private val CERTIFICATION_READY = setOf(StellarEngineeringCertification.State.AVAILABLE,
            StellarEngineeringCertification.State.CERTIFIED, StellarEngineeringCertification.State.FAILED,
            StellarEngineeringCertification.State.INVALIDATED)
        private val INSPECTOR_PRIMARY = listOf(Details.OVERVIEW, Details.TECHNICAL, Details.MODIFIERS, Details.CONDITIONS)
        private val INSPECTOR_SECONDARY = listOf(Details.SCHEMATIC, Details.RELATED, Details.HISTORY)
        private val CAPACITY_METRICS = setOf("theoretical", "actual", "parallel", "parallel_before_stage_limit")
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
        fun openHumanisticChapter(anchor: String) =
            KnowledgeAccess.open(GuideDestination(GuideId("gt_shanhai", "humanistic_declaration"), anchor))
        private fun workflow(key: String, vararg values: Any) = Component.translatable(StellarEvolutionCommands.TEXT + key, *values)
        fun stage(value: Int) = StellarEvolutionCommands.stageName(value)
        fun roman(value: Int) = listOf("—", "Ⅰ", "Ⅱ", "Ⅲ", "Ⅳ").getOrElse(value) { "—" }
        fun format(amount: Any) = String.format(Locale.ROOT, "%,d", amount)
        fun compact(amount: BigInteger): String =
            StellarResearchTerminalNumbers.display(amount, StellarResearchTerminalNumbers.Notation.AUTO)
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
