package com.dishanhai.gt_shanhai.common.machine.starlifter

import com.dishanhai.gt_shanhai.client.personnel.PersonnelTraining

import com.dishanhai.gt_shanhai.GTDishanhaiMod
import com.dishanhai.gt_shanhai.client.culture.CultureClient
import com.dishanhai.gt_shanhai.client.guide.UniverseAmbience.Scene
import com.dishanhai.gt_shanhai.common.branding.BrandRegistry
import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterTerminalPreview
import com.dishanhai.gt_shanhai.client.renderer.preview.StellarBackgroundRenderer
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarTrainingEvent.Type
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarTrainingNarrative.Address
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarTrainingNarrative.Moment
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig
import com.dishanhai.sh_better_ui.client.api.ShBetterUiApi.motion
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.core.BlockPos
import net.minecraft.nbt.CompoundTag
import net.minecraft.network.chat.Component
import org.lwjgl.glfw.GLFW
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** The original container stays open and only the active training session supplies data. */
internal class StellarTrainingDesk(
    private val ruleData: () -> CompoundTag, private val openKnowledge: (String) -> Unit,
    private val formalCertification: () -> Unit
) : AutoCloseable {
    private enum class Page { WELCOME, CHAPTERS, ARCHIVE, READING, TERMINAL, STAR, TREE, CONSTRUCTION, DIAGNOSTICS }
    private data class Action(val id: String, val area: ResearchArea, val text: Component,
                              val enabled: Boolean, val chamfered: Boolean = false, val invoke: () -> Unit) {
        fun contains(x: Double, y: Double) = area.contains(x, y) &&
            (!chamfered || x < area.right - 3 || y >= area.top +
                if (x < area.right - 1) 1 else 3)
    }
    private data class ReplayCheckpoint(val session: CompoundTag, val view: CompoundTag, val page: Page,
                                        val part: StellarTrainingStructure.Part, val component: BlockPos?, val scanned: Boolean,
                                        val locate: Boolean, val verified: Boolean, val paletteOpen: Boolean)
    private data class Demo(var session: StellarTrainingSession, val playback: StellarTrainingPlayback,
                            val enrollment: PersonnelTraining.DemonstrationAttempt?, val watched: MutableSet<String>,
                            val previousPage: Page, val previousView: CompoundTag, val previousGraph: StellarResearchWorkspace?,
                            val previousFeedback: Component?, val previousPalette: Int, val previousTier: Int,
                            val previousScanned: Boolean, val previousLocate: Boolean, val previousPause: Boolean,
                            var component: BlockPos?, val previousScanRevision: Long?,
                            val previousWorkView: WorkView,
                            var target: ResearchArea? = null, var fromX: Double = 0.0, var fromY: Double = 0.0,
                            var waiting: Int = 0, var stepping: Boolean = false, var certificateAfter: Long = 0,
                            var fault: String? = null, var intent: StellarTrainingSnapshot? = null,
                            val checkpoints: MutableMap<Int, ReplayCheckpoint> = linkedMapOf(),
                            var graphVisited: Boolean = false)
    private val mc get() = Minecraft.getInstance()
    private val controls = StellarResearchControls()
    private val background = StellarBackgroundRenderer()
    private val viewport = StellarTrainingViewport()
    private val actions = arrayListOf<Action>()
    private val narrative = StellarTrainingNarrative()
    private var clock = 0L
    private var address: Address? = Address.INDUCTION
    private var previewChapter: String? = null
    private var previewYaw = .5f
    private var previewZoom = .9f
    private var previewDragging = false
    private var draggingPart = false
    private var previewBounds: ResearchArea? = null
    private var objectiveBounds: ResearchArea? = null
    private var telemetryBounds: ResearchArea? = null
    private var applyingDemo = false
    private var profile: StellarTrainingArchive? = null
    private var course: StellarTrainingCourse? = null
    private var lesson: StellarTrainingLesson? = null
    private var engine: StellarTrainingEngine? = null
    private var active: StellarTrainingSession? = null
    private var rules: StellarEvolutionRules? = null
    private var rulesSource: CompoundTag? = null
    private var graph: StellarResearchWorkspace? = null
    private var page = Page.WELCOME
    private var mode = StellarTrainingMode.SPECIALIZED
    private var paused = false
    private var confirmReset = false
    private var paletteIndex = 0
    private var tier = 1
    private var workTarget: BlockPos? = null
    private var scanRevision: Long? = null
    private var paletteOpen = false
    private var paletteQuery = ""
    private var paletteScroll = 0
    private var paletteOverflow = 0
    private enum class WorkView { OVERVIEW, RING, LOCAL, COMPONENT }
    private var workView = WorkView.LOCAL
    private var scanStarted = -1L
    private var placementStarted = -1L
    private var placedAt: BlockPos? = null
    private val recentParts = ArrayDeque<Char>()
    private var frame: StellarTrainingSnapshot? = null
    private var graphFocus = ""
    private var scanned = false
    private var locate = false
    private var models = false
    private var lowMotion = false
    var sound = true
        private set
    fun ambienceScene(): Scene? {
        if (!sound) return null
        return when {
            page == Page.READING -> Scene.CIVILIZATION
            page in BENCH_PAGES -> Scene.PRACTICE
            else -> Scene.TRAINING
        }
    }

    private var demo: Demo? = null
    private var timeline: ResearchArea? = null
    private var timelineDrag: Int? = null
    private var feedback: Component? = null
    private var lastBalance = ""
    private val history = ArrayDeque<Float>()
    private var checkpointTicks = 0
    private var savedSimulationRevision = -1L
    private var startedAt = 0L
    private var outcomeAt = 0L
    private var dirty = false
    private var recorded = false
    private var mx = 0
    private var my = 0
    private var width = 0
    private var height = 0
    private var pressed: String? = null
    private var focus: String? = null
    private var tooltip: Component? = null
    private var scroll = 0
    private var overflow = 0
    private var objectiveWidth: Double? = null
    private var objectiveHeight: Double? = null
    private var objectiveGrip: ResearchArea? = null
    private var objectiveResize: ObjectiveResize? = null
    private var courseOverview = false
    private var completedOverview = false
    private data class ObjectiveResize(val bottom: Boolean, val initial: Double?)
    var visible = false
        private set

    private val current get() = demo?.session ?: active
    private val reduced get() = lowMotion || StellarResearchWorkspace.reduced()
    private val archive get() = profile ?: mc.player?.uuid?.let(::StellarTrainingArchive)?.also {
        profile = it
        narrative.restore(it.progress.notices)
    }

    fun welcomePending() = archive?.let { !it.loadFailed && it.progress.welcome } == true

    private val constructionCourse get() = lesson?.id == "construction"

    private fun snapshot(): StellarTrainingSnapshot? {
        val sim = current ?: return null
        val driver = engine ?: return null
        val playback = demo
        val structure = sim.structure
        val selected = viewport.selection.lastOrNull()
        val target = when {
            playback != null -> playback.component
            constructionCourse -> workTarget
            driver.mode == StellarTrainingMode.ASSESSMENT -> null
            else -> selected
        }
        return StellarTrainingSnapshot(sim.id, structure.revision, driver.pending,
            driver.completed.toSet(), driver.phase, target, selected, viewport.selection.size,
            target?.let(structure::actual), target?.let(structure::target), toolPart(),
            sim.diagnosticsClear, scanRevision, playback?.playback?.cue)
    }

    private fun toolPart() = StellarTrainingStructure.Part(PALETTE[paletteIndex.coerceIn(PALETTE.indices)], tier)

    private fun guidedWork(step: String) = constructionCourse && demo == null && engine?.pending?.id == step

    private fun selectTool(symbol: Char, rank: Int = tier) {
        paletteIndex = PALETTE.indexOf(symbol).takeIf { it >= 0 } ?: return
        tier = rank
        recentParts.remove(symbol)
        recentParts.addFirst(symbol)
        if (recentParts.size > 4) recentParts.removeLast()
        dirty = true
    }

    fun open() {
        visible = true
        course = StellarTrainingCourseResources.course
        startedAt = motion().nowMs()
        if (profile?.loadFailed == true) profile = null
        val records = archive
        if (records?.loadFailed == true) page = Page.WELCOME
        else narrative.post(if (records?.progress?.welcome == true) Moment.ARRIVAL else Moment.RETURN, clock)
    }

    fun suspend(keep: Boolean) {
        finishObjectiveResize(cancel = true)
        visible = false
        background.close()
        pressed = null
        viewport.cancel()
        previewDragging = false
        draggingPart = false
        if (demo != null) cancelDemo()
        save()
        archive?.rememberNotices(narrative.snapshot())
        if (!keep) {
            graph?.dispose()
            graph = null
            active = null
            engine = null
            lesson = null
            page = Page.WELCOME
        }
        releaseModel()
        controls.clear()
    }

    override fun close() = suspend(false)

    private fun releaseModel() {
        if (models) StarLifterTerminalPreview.closeArchive()
        models = false
    }

    fun knowledge(reference: String) {
        if (reference.isBlank()) return
        save()
        openKnowledge(reference)
    }

    fun tick() {
        if (!visible) return
        clock++
        if (page !in BENCH_PAGES) return
        val sim = current ?: return
        val replay = demo
        if (replay != null) {
            tickDemo(replay)
            return
        }
        if (paused) return
        engine?.tick()
        sim.tick()
        if (++checkpointTicks >= 40) {
            checkpointTicks = 0
            save()
        }
        val state = sim.group("evolution")
        val balance = state.getString("research")
        if (lastBalance != balance) {
            lastBalance = balance
            history.addLast(state.getInt("starReservePermille").coerceIn(0, 1000) / 1000f)
            if (history.size > 96) history.removeFirst()
        }
    }

    fun observe(type: Type, target: String = "") {
        active?.takeIf { demo == null && !paused }?.let { observe(StellarTrainingEvent(it.id, type, target)) }
    }

    private fun observe(event: StellarTrainingEvent) {
        val simulation = active ?: return
        if (simulation.id != event.instance || recorded || demo != null || paused) return
        dirty = true
        val driver = engine ?: return
        if (event.type == Type.FAILURE || event.type == Type.SCANNED && event.target == "fault") {
            if (event.type == Type.FAILURE) {
                feedback = responseText(event.target)
                CultureClient.localInteraction(if (archive?.recordFirstFailureAfterSkip() == true)
                    "training_retry_after_skip" else "training_mistake")
            } else narrative.post(Moment.DISCOVERED, clock)
        }
        val correcting = driver.needsCorrection
        val pending = driver.pending
        val advanced = driver.observe(event)
        if (correcting && !driver.needsCorrection && simulation.diagnosticsClear &&
            (event.type == Type.FAULT_REPAIRED || event.type == Type.SCANNED && event.target == "clear")) {
            narrative.post(Moment.RECOVERED, clock)
        }
        if (event.type == Type.CERTIFIED) narrative.post(Moment.CERTIFICATE_VERIFIED, clock)
        if (!advanced) return
        if (pending != driver.pending) {
            scroll = 0
            if (event.type != Type.SCANNED || event.target != "fault") feedback = null
        }
        outcomeAt = motion().nowMs()
        play(when (event.type) {
            Type.CERTIFIED, Type.PROMOTED -> StarLifterTerminalSounds.TREE_UPGRADE
            Type.CERTIFICATION_INVALIDATED -> StarLifterTerminalSounds.TREE_GATE
            Type.RESEARCH -> StarLifterTerminalSounds.TREE_UNLOCK
            else -> StarLifterTerminalSounds.TREE_SELECT
        })
        if (event.type == Type.CERTIFIED && lesson?.id == "certification" &&
            driver.pending?.type == Type.CERTIFICATION_INVALIDATED) simulation.invalidateStructure()
        if (driver.complete && driver.mode == StellarTrainingMode.GUIDED) submit()
    }

    private fun begin(chapter: StellarTrainingLesson, mode: StellarTrainingMode,
                      checkpoint: StellarTrainingArchive.Checkpoint? = null) {
        val saved = checkpoint?.takeUnless { chapter.id == "construction" &&
            !it.session.getCompound("view").contains("workTarget") }
        val catalog = course ?: return
        val scenario = catalog.scenarios[chapter.scenario] ?: return
        val source = ruleData()
        val simulation = try {
            if (rules == null || source != rulesSource) {
                rules = StellarTrainingSession.onlineRules(source)
                rulesSource = source.copy()
            }
            val configuredRules = rules ?: run {
                feedback = text(if (source.getBoolean("ready")) "unavailable" else "waiting")
                return
            }
            require(catalog.validate(chapter, configuredRules))
            StellarTrainingSession(configuredRules, scenario, saved?.session, mc.level?.recipeManager)
        } catch (error: RuntimeException) {
            GTDishanhaiMod.LOGGER.warn("Failed to initialize stellar training scenario {}", chapter.id, error)
            feedback = text("unavailable")
            return
        }
        page = Page.WELCOME
        recorded = false
        courseOverview = false
        completedOverview = false
        lesson = chapter
        engine = StellarTrainingEngine(simulation.id, chapter, mode, saved?.engine)
        active = simulation
        simulation.onEvent = ::observe
        simulation.authorize = requireNotNull(engine)::allows
        graph?.dispose()
        graph = null
        viewport.reset(simulation.structure)
        graphFocus = ""
        paused = false
        confirmReset = false
        scanned = false
        scanRevision = null
        paletteOpen = false
        paletteQuery = ""
        workView = WorkView.LOCAL
        paletteIndex = 0
        tier = 1
        workTarget = simulation.structure.faults.firstOrNull()
        if (chapter.id == "construction") workTarget?.let { site ->
            simulation.structure.actual(site)?.let { selectTool(it.symbol, 2) }
        }
        locate = false
        feedback = null
        history.clear()
        lastBalance = ""
        go(Page.TERMINAL)
        saved?.session?.getCompound("view")?.takeUnless { it.isEmpty }?.let { view ->
            viewport.restore(simulation.structure, view)
            paletteIndex = view.getInt("palette")
            tier = view.getInt("tier").coerceIn(1, 4)
            scanned = view.getBoolean("scanned")
            if (view.contains("workTarget")) workTarget = BlockPos.of(view.getLong("workTarget"))
            if (view.getBoolean("scanVerified") && simulation.diagnosticsClear) scanRevision = simulation.structure.revision
            locate = view.getBoolean("locate")
            val restore = Page.entries.firstOrNull { it.name == view.getString("page") }
            if (restore in BENCH_PAGES) go(requireNotNull(restore))
        }
        narrative.post(when {
            saved != null -> Moment.RESUMED
            archive?.beginPractice() == true -> Moment.INDUCTED
            mode == StellarTrainingMode.ASSESSMENT -> Moment.INDEPENDENT
            else -> Moment.ASSISTED
        }, clock)
        if (saved != null && engine?.complete == true && mode == StellarTrainingMode.GUIDED) submit()
        dirty = true
        save()
    }

    private fun save() {
        val catalog = course ?: return
        val chapter = lesson ?: return
        val driver = engine ?: return
        val simulation = active ?: return
        if (recorded || !dirty && savedSimulationRevision == simulation.checkpointRevision) return
        val archive = archive ?: return
        val saved = simulation.checkpoint()
        saved.put("view", viewport.save().apply {
            putString("page", page.name)
            putInt("palette", paletteIndex)
            putInt("tier", tier)
            putBoolean("scanned", scanned)
            putBoolean("locate", locate)
            workTarget?.let { putLong("workTarget", it.asLong()) }
            putBoolean("scanVerified", scanRevision == simulation.structure.revision)
        })
        if (archive.checkpoint(catalog, chapter, driver, saved)) {
            savedSimulationRevision = simulation.checkpointRevision
            dirty = false
        }
        checkpointTicks = 0
    }

    private fun resume() {
        if (active != null && lesson != null) {
            go(returnPage)
            setPaused(false)
            return
        }
        val catalog = course ?: return
        val saved = archive?.restore(catalog) ?: return
        catalog.lessons.firstOrNull { it.id == saved.lesson }?.let { begin(it, saved.mode, saved) }
    }

    private fun submit() {
        val catalog = course ?: return
        val chapter = lesson ?: return
        val driver = engine ?: return
        val sim = active ?: return
        val target = sim.scenario.targetStage
        val eligible = sim.operatingStage >= target && sim.diagnosticsClear && !sim.working &&
            sim.certified(StellarEngineeringCertification.certificationId(target))
        val records = archive
        val firstGraduation = records?.progress?.graduatedAt == 0L
        val requiresVerification = chapter.requireOperatingStage || driver.mode == StellarTrainingMode.ASSESSMENT
        val ready = driver.complete && (!requiresVerification || eligible)
        val passed = ready && records?.complete(catalog, chapter, driver, verified = eligible) == true
        feedback = when {
            passed -> text(if (driver.mode == StellarTrainingMode.ASSESSMENT) "passed" else "completed")
            ready && records != null -> text("archive_save_failed")
            driver.mode == StellarTrainingMode.ASSESSMENT && sim.working -> text("assessment_safe_stop")
            !driver.complete -> text("not_completed")
            requiresVerification && !eligible -> text("assessment_conditions", StellarEvolutionCommands.stageName(target))
            else -> text("blocked")
        }
        if (passed) {
            narrative.post(if (driver.mode == StellarTrainingMode.ASSESSMENT) Moment.ASSESSMENT_VERIFIED
                else Moment.LESSON_VERIFIED, clock)
            if (firstGraduation && (records?.progress?.graduatedAt ?: 0) > 0) {
                narrative.post(Moment.GRADUATED, clock)
                CultureClient.localInteraction("training_graduated")
            }
            records?.rememberNotices(narrative.snapshot())
            recorded = true
            dirty = false
            outcomeAt = motion().nowMs()
            play(StarLifterTerminalSounds.TREE_UPGRADE)
        } else if (!ready && driver.mode == StellarTrainingMode.ASSESSMENT) {
            if (records?.attempt(catalog, chapter, driver) == false) feedback = text("archive_save_failed")
        }
    }

    private fun go(next: Page) {
        if (next == page) return
        finishObjectiveResize(cancel = true)
        objectiveGrip = null
        if (next == Page.WELCOME && page in BENCH_PAGES) returnPage = page
        page = next
        scroll = 0
        pressed = null
        draggingPart = false
        paletteOpen = false
        focus = null
        if (next in BENCH_PAGES) {
            if (models && next in BUILD_PAGES + Page.TREE) releaseModel()
            dirty = true
            observe(Type.VIEW, next.name.lowercase(Locale.ROOT))
        }
        if (next == Page.TREE && graph == null) {
            val simulation = current ?: return
            graph = StellarResearchWorkspace(simulation, this).also { it.begin(bounds(width, height), false, false) }
        }
    }

    private var returnPage = Page.TERMINAL

    fun returnFromGraph() {
        graph?.clearTrainingPointer()
        go(Page.TERMINAL)
    }

    fun graphHeading(instruction: Component? = null): Component {
        val driver = engine ?: return text("simulated")
        val title = when {
            demo != null -> StellarTrainingNarrative.phase(StellarTrainingEngine.Phase.DEMONSTRATING)
            paused -> text("paused")
            recorded -> text("completed")
            else -> instruction ?: driver.pending?.let { goal ->
                lesson?.let { objectiveInstruction(goal, it, driver) } ?: goalInstruction(goal, null)
            }
                ?: StellarTrainingNarrative.phase(driver.phase)
        }
        return Component.empty().append(text("simulated")).append("  ·  ").append(title)
    }

    fun allowGraphActions() = !paused && (demo == null || applyingDemo)

    fun graphGoal() = cue()

    fun graphAnchor(goal: StellarTrainingGoal): String =
        when (goal.anchor) {
            "certify" -> "cert_scan"
            "scan", "find_fault", "install" -> "cert_diagnose"
            "promote" -> "cert_promote"
            else -> goal.anchor
        }

    fun graphNode(goal: StellarTrainingGoal): String = when (goal.anchor) {
        "promote" -> current?.scenario?.targetStage?.let(StellarEngineeringCertification::promotionId).orEmpty()
        "search", "dependency" -> lesson?.technology.orEmpty()
        else -> goal.target.takeIf { it == goal.anchor || goal.anchor == "certify" ||
            goal.type == Type.RESEARCH || goal.type == Type.QUEUE_CHANGED }.orEmpty()
    }

    private fun goalInstruction(goal: StellarTrainingGoal, chapter: StellarTrainingLesson?): Component {
        if (chapter?.assessment == true ||
            goal.title != StarLifterTerminal.TEXT + "training.goal." + goal.type.name.lowercase(Locale.ROOT))
            return Component.translatable(goal.title)
        val target = goal.target
        return when {
            goal.type == Type.SEARCH -> {
                val technology = chapter?.technology.orEmpty()
                if (technology.isEmpty()) text("guide.search_example", StellarResearchCanvas.name("stellar_core_matrix"))
                else text("guide.search_node", StellarResearchCanvas.name(technology))
            }
            goal.type == Type.SELECT && target.isNotEmpty() && target == goal.anchor ->
                text("guide.select_node", StellarResearchCanvas.name(target))
            goal.type == Type.INSPECT && target.isNotEmpty() && target == goal.anchor && target != "star" ->
                text("guide.inspect_node", StellarResearchCanvas.name(target))
            goal.type == Type.VIEW && goal.anchor == "view_$target" ->
                text("guide.open_view", StellarResearchCanvas.label("view.$target"))
            goal.type == Type.ZOOM -> text("guide.zoom")
            goal.type == Type.PAN -> text("guide.pan")
            else -> Component.translatable(goal.title)
        }
    }

    private fun assessmentPage(goal: StellarTrainingGoal): Page? = when (goal.type) {
        Type.SCANNED -> Page.DIAGNOSTICS
        Type.FAULT_REPAIRED -> Page.CONSTRUCTION
        Type.RESEARCH, Type.CERTIFIED, Type.PROMOTED -> Page.TREE
        Type.START, Type.STOP -> Page.TERMINAL
        Type.HARVEST -> Page.STAR
        else -> null
    }

    private fun objectiveInstruction(goal: StellarTrainingGoal, chapter: StellarTrainingLesson,
                                     driver: StellarTrainingEngine): Component {
        val instruction = goalInstruction(goal, chapter)
        if (driver.mode != StellarTrainingMode.ASSESSMENT) return instruction
        val target = assessmentPage(goal) ?: return instruction
        return if (target != page) text("guide.direction", text(target.name.lowercase(Locale.ROOT)), instruction)
            else instruction
    }

    private fun finishObjectiveResize(cancel: Boolean) {
        val resize = objectiveResize ?: return
        if (cancel) {
            if (resize.bottom) objectiveHeight = resize.initial else objectiveWidth = resize.initial
        }
        objectiveResize = null
    }

    fun strongFocus() = demo == null && !paused && engine?.mode == StellarTrainingMode.GUIDED && !recorded

    fun isDemonstrating() = demo != null

    fun graphPaused() = paused

    fun graphCanDemo() = demo == null && engine?.mode != StellarTrainingMode.ASSESSMENT &&
        lesson?.demonstration?.isNotEmpty() == true

    fun graphHint() = requestHint()

    fun graphDemo() = startDemo()

    fun graphPause() = setPaused(!paused)

    private fun beginGuided(chapter: StellarTrainingLesson) = begin(chapter,
        if (chapter.assessment) StellarTrainingMode.ASSESSMENT else StellarTrainingMode.GUIDED)

    data class Practice(val stage: Component, val certification: String, val complete: Boolean) {
        val label get() = text(if (complete) "practice_done" else "practice_goal", stage)
    }

    fun practice(state: CompoundTag, certificates: CompoundTag): Practice? {
        val idOfDevice = device(state) ?: return null
        val target = archive?.progress?.practice?.get(idOfDevice) ?: return null
        val id = StellarEngineeringCertification.certificationId(target)
        val complete = state.getInt("operating") >= target && certificates.getCompound("states").getByte(id).toInt() ==
            StellarEngineeringCertification.State.CERTIFIED.ordinal
        return Practice(Component.literal(StellarEvolutionCommands.stageName(target)), id, complete)
    }

    fun trackPractice(state: CompoundTag, maximumStage: Int): String? {
        val account = archive ?: return null
        if (account.progress.graduatedAt <= 0) return null
        val device = device(state) ?: return null
        val stage = account.progress.practice[device] ?: (state.getInt("stage") + 1).coerceAtMost(maximumStage)
        if (!account.pinPractice(device, stage)) {
            feedback = text("archive_save_failed")
            return null
        }
        return StellarEngineeringCertification.certificationId(stage)
    }

    private fun device(state: CompoundTag) = if (state.hasUUID("star")) state.getUUID("star") else null

    fun openDiagnostics() {
        graph?.clearTrainingPointer()
        go(Page.DIAGNOSTICS)
    }

    private fun openGraph(id: String = "") {
        graphFocus = id
        go(Page.TREE)
    }

    private fun official() {
        val records = archive
        if (records?.loadFailed != true) {
            narrative.post(Moment.LEAVING, clock)
            if (records?.dismissWelcome() == true) CultureClient.localInteraction("training_skipped")
        }
        suspend(keep = false)
    }

    private fun startDemo(replayTo: Int = -1, replay: Demo? = null) {
        val sim = active ?: return
        val chapter = lesson ?: return
        if (chapter.demonstration.isEmpty()) return
        val practice = StellarTrainingSession(requireNotNull(rules), sim.scenario, recipes = mc.level?.recipeManager)
        val cues = chapter.demonstration.flatMap { cue ->
            val repair = listOf("find_fault", "select_fault", "palette", "select_type", "select_tier", "install")
            when (cue) {
                "repair_all" -> List(practice.structure.faults.size) { repair }.flatten()
                "repair_once" -> repair
                else -> listOf(cue)
            }
        }
        if (cues.isEmpty()) return
        if (replay == null && modeAllowsAssistance()) engine?.useDemonstration()
        dirty = true
        val enrollment = if (replay == null) PersonnelTraining.demonstrationAttempt() else replay.enrollment
        demo = Demo(practice, StellarTrainingPlayback(cues), enrollment, replay?.watched ?: linkedSetOf(),
            page, viewport.save(), graph, feedback,
            paletteIndex, tier, scanned, locate, paused, practice.structure.faults.firstOrNull(),
            scanRevision, workView, fromX = width / 2.0, fromY = height / 2.0)
        demoSeek = replayTo
        if (replayTo == 0) demo?.playback?.playing = false
        graph = null
        graphFocus = ""
        paused = false
        scanned = false
        locate = false
        workView = WorkView.LOCAL
        scanRevision = null
        paletteOpen = false
        paletteQuery = ""
        paletteIndex = 0
        tier = 2
        viewport.reset(practice.structure)
        engine?.suspend(forDemo = true)
        go(Page.TERMINAL)
        feedback = text("demonstrating")
        rememberReplay(requireNotNull(demo))
    }

    private var demoSeek = -1
    private fun modeAllowsAssistance() = engine?.mode in listOf(StellarTrainingMode.SPECIALIZED, StellarTrainingMode.ASSESSMENT)

    private fun tickDemo(demo: Demo) {
        val player = demo.playback
        if (!player.playing) return
        val sim = demo.session
        val cue = player.cue ?: return
        val chapter = lesson ?: return
        if (page == Page.TREE) demo.graphVisited = true
        if (cue == "find_fault" && demo.intent == null) demo.component = sim.structure.faults.firstOrNull()
        val box = demo.component
        val expected = box?.let(sim.structure::target)
        val targetId = when (cue) {
            "technology", "search", "zoom", "pan", "dependency", "favorite" -> cue
            "queue" -> "queue_one_" + chapter.technology
            "research" -> "research_1_" + chapter.technology
            "certify" -> if (page == Page.TREE) "cert_scan" else "certify"
            "promote" -> "cert_promote"
            "promotion_node" -> "technology"
            "work_ring" -> "ring_" + (box?.let(viewport::ringFor) ?: -1)
            "select_type" -> "part_" + expected?.symbol
            "select_tier" -> "tier_" + expected?.tier
            "upgrade_tier" -> "tier_" + (expected?.tier?.plus(1) ?: -1)
            "upgrade_part" -> "install"
            else -> cue
        }
        val technology = if (cue == "promotion_node")
            StellarEngineeringCertification.promotionId(sim.scenario.targetStage)
        else chapter.technology.ifBlank { "stellar_core_matrix" }
        val target = when (cue) {
            "wait_research", "wait_certification", "wait_batch" -> null
            "invalidate" -> graph?.trainingCue("cert_scan") ?: graph?.trainingCue("tree")
            "select_fault" -> box?.let { pos ->
                viewport.screenPoint(pos)?.let { point -> ResearchArea(point.x - .5, point.y - .5, point.x + .5, point.y + .5) }
            }
            else -> if (page == Page.TREE) graph?.trainingCue(targetId, technology)
                else actions.lastOrNull { it.id == targetId && it.enabled }?.area
        }
        demo.target = target
        fun ready() = when (cue) {
            "wait_research" -> sim.group("evolutionResearch").getCompound("levels").getInt(chapter.technology) > 0
            "wait_certification" -> sim.certified(chapter.certification) &&
                sim.certificationHistory(chapter.certification).getCompound("passed").getLong("tick") > demo.certificateAfter
            "wait_batch" -> (sim.lastBatch?.parallel() ?: 0) > 0
            else -> target != null
        }
        if (!ready()) {
            repeat(player.speed) {
                if (ready()) return@repeat
                if (cue.startsWith("wait_")) sim.tick()
                demo.waiting++
            }
            if (demo.waiting > 400) pauseReplay(demo, "demo_unavailable")
            return
        }
        if (cue in STRUCTURE_CUES) {
            val state = snapshot() ?: return
            val intent = demo.intent ?: state.also { demo.intent = it }
            if (state.instance != intent.instance || state.revision != intent.revision ||
                state.target != intent.target || state.selected != intent.selected || state.tool != intent.tool) {
                pauseReplay(demo, "demo_drift")
                return
            }
        }
        val previous = player.fraction
        val due = player.tick(reduced || demoSeek >= 0, true)
        if (page == Page.TREE && target != null) {
            graph?.advanceTrainingGesture(targetId, technology, previous, player.fraction)
        }
        if (!due) return
        if (targetId == "cert_scan") {
            demo.certificateAfter = sim.certificationHistory(chapter.certification).getCompound("passed").getLong("tick")
        }
        applyingDemo = true
        val before = snapshot()
        try {
            if (target != null) {
                when {
                    cue == "invalidate" -> sim.invalidateStructure()
                    page == Page.TREE -> if (graph?.applyTrainingCue(targetId, technology) != true) {
                        if (++demo.waiting > 400) pauseReplay(demo, "demo_unavailable")
                        return
                    }
                    cue == "select_fault" -> {
                        viewport.press(target.cx, target.cy, 0)
                        viewport.release(target.cx, target.cy, 0, false)
                    }
                    else -> actions.lastOrNull { it.id == targetId && it.enabled }?.invoke?.invoke()
                }
                demo.fromX = target.cx
                demo.fromY = target.cy
                play(StarLifterTerminalSounds.TREE_FOCUS)
            }
        } finally {
            applyingDemo = false
        }
        val after = snapshot()
        val valid = when (cue) {
            "work_ring" -> box?.let(viewport::ringFor) == viewport.ring
            "work_region" -> box?.let(viewport::regionFor) == viewport.region
            "select_fault", "inspect_component", "compare_component" -> after?.selectedTarget == true
            "select_type" -> expected != null && after?.tool?.symbol == expected.symbol
            "select_tier", "upgrade_tier" -> expected != null && after?.tool?.tier ==
                expected.tier + (if (cue == "upgrade_tier") 1 else 0)
            "install", "upgrade_part" -> before != null && after != null && before.revision != after.revision &&
                after.selectedTarget && after.current == before.tool
            "undo", "redo" -> before != null && after != null && before.revision != after.revision &&
                after.current == if (cue == "undo") expected else expected?.let { it.copy(tier = it.tier + 1) }
            "verify_install" -> after?.matches == true
            "verify_engineering" -> after?.verified == true && (after.current?.tier ?: 0) > (expected?.tier ?: 0)
            else -> true
        }
        if (!valid) {
            pauseReplay(demo, "demo_drift")
            return
        }
        if (!cue.startsWith("wait_")) repeat(8) { sim.tick() }
        if (demoSeek < 0) demo.watched.add(cue)
        player.advance()
        if (player.cue == null) PersonnelTraining.recordDemonstration(demo.enrollment, demo.watched.toList())
        demo.waiting = 0
        demo.target = null
        demo.intent = null
        rememberReplay(demo)
        if (demo.stepping || demoSeek == player.index || player.cue == null) {
            demo.stepping = false
            demoSeek = -1
            player.playing = false
        }
    }

    private fun rememberReplay(replay: Demo) {
        if (replay.graphVisited || page == Page.TREE) return
        replay.checkpoints[replay.playback.index] = ReplayCheckpoint(replay.session.checkpoint(), viewport.save(),
            page, toolPart(), replay.component, scanned, locate, scanRevision == replay.session.structure.revision, paletteOpen)
    }

    private fun seekReplay(node: Int) {
        val replay = demo ?: return
        val position = node.coerceIn(0, replay.playback.cues.size)
        val checkpoint = replay.checkpoints[position]
        if (checkpoint == null) {
            if (position > replay.playback.index && replay.fault == null) {
                demoSeek = position
                replay.playback.playing = true
            } else {
                cancelDemo()
                startDemo(position, replay)
            }
            return
        }
        // The checkpoint owns its own simulation, including undo and redo.
        graph?.dispose()
        graph = null
        graphFocus = ""
        replay.graphVisited = false
        replay.session = replay.session.restoreReplay(checkpoint.session)
        page = checkpoint.page
        viewport.restore(replay.session.structure, checkpoint.view)
        replay.component = checkpoint.component
        selectTool(checkpoint.part.symbol, checkpoint.part.tier)
        scanned = checkpoint.scanned
        locate = checkpoint.locate
        scanRevision = replay.session.structure.revision.takeIf { checkpoint.verified }
        paletteOpen = checkpoint.paletteOpen
        replay.playback.seek(position)
        replay.playback.playing = false
        replay.stepping = false
        replay.fault = null
        replay.intent = null
        replay.target = null
        replay.waiting = 0
        demoSeek = -1
        feedback = text("demonstrating")
    }

    private fun pauseReplay(replay: Demo, reason: String) {
        replay.fault = reason
        replay.playback.playing = false
        demoSeek = -1
        feedback = text(reason)
    }

    private fun cancelDemo() {
        val running = demo ?: return
        demo = null
        demoSeek = -1
        timeline = null
        timelineDrag = null
        graph?.dispose()
        graph = running.previousGraph
        graphFocus = ""
        feedback = running.previousFeedback
        page = running.previousPage
        paletteIndex = running.previousPalette
        tier = running.previousTier
        scanned = running.previousScanned
        scanRevision = running.previousScanRevision
        workView = running.previousWorkView
        locate = running.previousLocate
        paletteOpen = false
        active?.let { viewport.restore(it.structure, running.previousView) }
        setPaused(running.previousPause, announce = false)
    }

    private fun setPaused(value: Boolean, announce: Boolean = true) {
        val changed = paused != value
        paused = value
        if (value) {
            viewport.cancel()
            graph?.clearTrainingPointer()
            engine?.suspend()
        } else engine?.resume()
        if (changed && announce) narrative.post(if (value) Moment.PAUSED else Moment.RESUMED, clock)
        save()
    }

    private fun play(sound: StarLifterTerminalSounds) {
        if (this.sound) sound.research(1f)
    }


    fun draw(g: GuiGraphics, w: Int, h: Int, mouseX: Int, mouseY: Int) {
        if (!visible || w < 1 || h < 1) return
        width = w
        height = h
        mx = mouseX
        my = mouseY
        val previousObjectives = objectiveBounds
        previewBounds = null
        objectiveBounds = null
        actions.clear()
        tooltip = null
        if (page == Page.TREE) {
            background.close()
            val nested = graph ?: return
            val graphHeight = if (demo == null) h else (h - 36).coerceAtLeast(1)
            nested.frame(bounds(w, graphHeight))
            if (graphFocus.isNotBlank()) {
                nested.focusTrainingNode(graphFocus)
                graphFocus = ""
            }
            nested.pointer(mx, my)
            if (demo == null) nested.draw(g, w, h, mx, my)
            else {
                g.enableScissor(0, 0, w, graphHeight)
                try { nested.draw(g, w, graphHeight, mx, my) } finally { g.disableScissor() }
                controls.begin(motion().nowMs(), 1, reduced, ShanhaiUiClientConfig.researchMotion())
                drawDemo(g)
                controls.end()
            }
            return
        }
        val now = motion().nowMs()
        controls.begin(now, 1, reduced, ShanhaiUiClientConfig.researchMotion())
        val session = current
        val reading = page == Page.READING
        val readable = previousObjectives?.let { StellarBackgroundRenderer.Readable(it.left.toFloat(),
            it.top.toFloat(), it.right.toFloat(), it.bottom.toFloat()) }
        background.draw(g, 0, 0, w, h, mx, my,
            if (page in BUILD_PAGES) StellarBackgroundRenderer.Page.CERTIFICATION else StellarBackgroundRenderer.Page.TRAINING,
            session?.observation() ?: StarLifterVisualState.IDLE, session?.observationTick() ?: 0.0,
            0f, 1f, 1f, reduced || paused || reading, when {
                confirmReset || paletteOpen -> .91f
                page in BENCH_PAGES -> .67f
                else -> .38f
            }, StellarBackgroundRenderer.ALL, 3, readable)
        g.fill(0, 0, w, 30, 0xff18273a.toInt())
        val edge = if (reduced) w else ((now - startedAt) * w / 900).toInt().coerceIn(0, w)
        if (edge > 0) g.fill(0, 28, edge, 30, GOLD)
        val brand = BrandRegistry.HEAVY_INDUSTRIES
        StellarResearchVectors.control(g, "insignia", 8.0, 3.0, 13.0, GOLD, 0.0)
        val identity = brand.label().takeIf { mc.font.width(it) <= w / 3 - 24 } ?: Component.literal(brand.code)
        line(g, identity, 23, 6, w / 3, GOLD)
        val titleX = minOf(w / 3 + 24, mc.font.width(identity) + 31)
        line(g, text("title"), titleX, 6, w - titleX - 8, BRIGHT)
        val sessionId = active?.id
        line(g, if (sessionId == null) text("designation") else text("session", sessionId.toString().take(8)),
            9, 17, w - 18, MUTED)
        when (page) {
            Page.WELCOME -> drawWelcome(g)
            Page.CHAPTERS -> drawList(g, false)
            Page.ARCHIVE -> drawList(g, true)
            Page.READING -> drawReading(g)
            else -> drawBench(g, now)
        }
        controls.end()
        tooltip?.let {
            com.dishanhai.gt_shanhai.client.gui.ShanhaiTooltips.renderLines(g, mc.font,
                mc.font.split(it, (g.guiWidth() - 20).coerceIn(1, 230)), mx, my,
                com.dishanhai.sh_better_ui.kernel.api.tooltip.TooltipTypes.ACTION)
        }
    }

    private fun drawWelcome(g: GuiGraphics) {
        val w = width
        val h = height
        if (archive?.loadFailed == true) {
            paragraph(g, text("archive_load_failed"), 9, 39, w - 18, GOLD, 4)
            button(g, "official", 8, h - 19, w - 16, quiet = true, invoke = ::official)
            return
        }
        val catalog = course
        val progress = archive?.progress
        val done = progress?.completed.orEmpty()
        val total = catalog?.lessons?.size ?: 0
        val completed = catalog?.lessons?.count { it.id in done } ?: 0
        val assessment = catalog?.lessons?.firstOrNull { it.assessment }
        val assessmentOpen = assessment != null && done.containsAll(assessment.prerequisites)
        val saved = catalog?.let { data -> progress?.checkpoint?.takeIf { it.version == data.version && it.lesson in data.byId } }
        val checkpoint = lesson?.takeIf { active != null && !recorded } ?: saved?.let { catalog?.byId?.get(it.lesson) }
        val next = catalog?.nextGuided(done) ?: catalog?.lessons?.firstOrNull()
        val display = checkpoint ?: next
        val footer = h - 19
        val compactFeedback = feedback.takeIf { footer <= 189 }
        val modelWide = w >= 340 && compactFeedback == null
        val split = if (modelWide) (w * .48).toInt() else 8
        val x = split + 6
        val wide = w - x - 10
        line(g, text("simulated"), 9, 32, w / 2, CYAN)
        line(g, text("progress", completed, total), w / 2, 32, w / 2 - 8, MUTED)
        g.fill(8, 44, w - 8, 46, 0xff24384a.toInt())
        g.fill(8, 44, 8 + (w - 16) * completed / total.coerceAtLeast(1), 46, CYAN)
        g.fill(split, 53, w - 8, minOf(119, footer), 0xff182738.toInt())
        g.fill(split, 53, split + 2, minOf(119, footer), GOLD)
        line(g, display?.let { Component.translatable(it.title) } ?: text("waiting"), x, 58, wide, GOLD)
        val goal = if (checkpoint != null) engine?.takeIf { lesson == checkpoint }?.pending ?: checkpoint.goals.firstOrNull {
            (saved?.engine?.getCompound("Counts")?.getLong(it.id) ?: 0L) < it.amount
        } else display?.goals?.firstOrNull()
        if (compactFeedback != null) paragraph(g, compactFeedback, x, 70, wide, GOLD, 2)
        else goal?.let { paragraph(g, goalInstruction(it, display), x, 70, wide, BRIGHT, 2) }
        if (checkpoint != null) button(g, "resume", x, 94, wide, marked = true, size = 20, invoke = ::resume)
        else button(g, "start", x, 94, wide, enabled = next != null, marked = true, size = 20) {
            next?.let(::beginGuided)
        }
        val col = (wide - 4) / 2
        val compact = footer < 170
        val modules = listOf("free", "specialized", "assessment", "archive")
        modules.forEachIndexed { i, id ->
            button(g, id, x + i % 2 * (col + 4), (if (compact) 118 else 124) + i / 2 * (if (compact) 16 else 22), col,
                enabled = if (id == "assessment") assessmentOpen else id == "archive" || total > 0,
                size = if (compact) 14 else 19, quiet = true) {
                when (id) {
                    "archive" -> go(Page.ARCHIVE)
                    "assessment" -> assessment?.let { begin(it, StellarTrainingMode.ASSESSMENT) }
                    else -> { mode = if (id == "free") StellarTrainingMode.FREE else StellarTrainingMode.SPECIALIZED; go(Page.CHAPTERS) }
                }
            }
            if (id == "assessment" && !assessmentOpen && actions.lastOrNull()?.id == id &&
                actions.last().contains(mx.toDouble(), my.toDouble())) {
                val pending = assessment?.prerequisites.orEmpty().filterNot(done::contains)
                    .mapNotNull { catalog?.byId?.get(it) }
                tooltip = text("route_requirements", pending.joinToString(" / ") {
                    Component.translatable(it.title).string
                })
            }
        }
        if (footer >= 230 && catalog != null) {
            drawRoute(g, catalog, progress, x, 177, wide, checkpoint?.id, footer)
        } else if (catalog != null && footer >= 154) {
            button(g, "course_overview", x, footer - 16, wide, quiet = true) {
                mode = StellarTrainingMode.SPECIALIZED
                go(Page.CHAPTERS)
            }
        }
        val hovered = actions.lastOrNull { it.area.contains(mx.toDouble(), my.toDouble()) }?.id
        val preview = when (hovered) {
            "assessment" -> catalog?.lessons?.firstOrNull { it.assessment }
            "free", "specialized" -> catalog?.lessons?.firstOrNull { it.animation == "installation" }
            else -> hovered?.removePrefix("preview_")?.let { catalog?.byId?.get(it) }
                ?: previewChapter?.let { catalog?.byId?.get(it) } ?: display
        }
        if (modelWide) {
            model(g, ResearchArea(8.0, 65.0, (split - 8).toDouble(), (footer - 16).toDouble()), chapter = preview)
            preview?.let { line(g, Component.translatable(it.title), 12, footer - 14, split - 22, CYAN) }
        } else if (footer > 201) model(g, ResearchArea(8.0, 173.0, (w - 8).toDouble(), (footer - 2).toDouble()), chapter = preview)
        val notice = feedback ?: narrative.recent?.takeIf { ShanhaiUiClientConfig.humanisticPrompts() }?.text()
        if (footer > 189) notice?.let { line(g, it, x, 165, wide, MUTED) }
        val nav = (w - 16) / 3
        button(g, if (welcomePending()) "skip" else "official", 8, footer, nav - 2, quiet = true, invoke = ::official)
        button(g, "reading", 8 + nav, footer, nav - 2, quiet = true) { showReading(Address.INDUCTION) }
        button(g, "humanistic_declaration", 8 + nav * 2, footer, nav - 2, quiet = true) {
            StellarResearchWorkspace.openHumanisticChapter(HumanisticDeclarationOpening.COVER_ANCHOR)
        }
    }

    private fun drawRoute(g: GuiGraphics, catalog: StellarTrainingCourse, progress: StellarTrainingArchive.Progress?,
                          x: Int, top: Int, w: Int, checkpoint: String?, bottom: Int) {
        val steps = catalog.lessons
        val done = progress?.completed.orEmpty()
        val cols = minOf(steps.size, if (w >= 265) 10 else 5)
        val cell = w / cols
        if (cell < 10) return
        val rows = (steps.size + cols - 1) / cols
        fun point(index: Int): Pair<Double, Double> {
            val row = index / cols
            val col = if (row % 2 == 0) index % cols else cols - 1 - index % cols
            return (x + cell * col + cell / 2.0) to (top + 11.0 + row * 16)
        }
        val positions = steps.mapIndexed { index, chapter -> chapter.id to point(index) }.toMap()
        val ink = ResearchInk(g)
        for (chapter in steps) {
            val (bx, by) = positions.getValue(chapter.id)
            chapter.prerequisites.mapNotNull(positions::get).forEach { (ax, ay) ->
                ink.line(ax, ay, bx, by, if (chapter.id in done) SUCCESS else 0xff4b6578.toInt(), 1.0)
            }
        }
        fun state(chapter: StellarTrainingLesson): String = when {
            chapter.assessment && (progress?.graduatedAt ?: 0) > 0 -> "route_certified"
            chapter.id in done -> "completed"
            chapter.id == checkpoint -> "route_active"
            progress?.history?.any { it.lesson == chapter.id && !it.passed } == true -> "route_retry"
            done.containsAll(chapter.prerequisites) -> "route_available"
            else -> "route_unopened"
        }
        for (chapter in steps) {
            val (cx, cy) = positions.getValue(chapter.id)
            val status = state(chapter)
            val color = when (status) {
                "route_certified", "completed" -> SUCCESS
                "route_active" -> CYAN
                "route_retry" -> ALERT
                "route_available" -> GOLD
                else -> MUTED
            }
            val rect = ResearchArea(cx - 6, cy - 6, cx + 7, cy + 7)
            val id = "preview_" + chapter.id
            val hover = rect.contains(mx.toDouble(), my.toDouble())
            ink.mark(cx, cy, 5.5, if (hover || focus == id) BRIGHT else color)
            ink.mark(cx, cy, 3.2, 0xff142233.toInt())
            val name = Component.translatable(chapter.title)
            if (hover) tooltip = name.copy().append(" · ").append(text(status))
            actions += Action(id, rect, name, true) { previewChapter = chapter.id }
        }
        val summaryTop = top + rows * 16 + 5
        val selected = steps.firstOrNull { positions.getValue(it.id).let { (px, py) ->
            kotlin.math.abs(mx - px) <= 6 && kotlin.math.abs(my - py) <= 6
        } } ?: previewChapter?.let(catalog.byId::get) ?: checkpoint?.let(catalog.byId::get) ?: catalog.nextGuided(done)
        if (selected != null && summaryTop + 10 < bottom) {
            line(g, Component.translatable(selected.title).append(" · ").append(text(state(selected))),
                x, summaryTop, w, CYAN)
            val required = selected.prerequisites.filterNot(done::contains).mapNotNull(catalog.byId::get)
            if (summaryTop + 21 < bottom)
                line(g, if (required.isEmpty()) text("route_ready")
                    else text("route_requirements", required.joinToString(" / ") { Component.translatable(it.title).string }),
                    x, summaryTop + 11, w, MUTED)
        }
        if (summaryTop + 33 < bottom) progress?.history?.firstOrNull()?.let { entry ->
            catalog.byId[entry.lesson]?.let { chapter ->
                line(g, text("route_recent", Component.translatable(chapter.title)), x, summaryTop + 22, w, MUTED)
            }
        }
    }

    private fun drawList(g: GuiGraphics, records: Boolean) {
        val top = 51
        val bottom = (height - 23).coerceAtLeast(top)
        val profile = archive?.progress
        line(g, text(if (records) "archive" else "select_lesson"), 9, 36, width - 18, CYAN)
        var row = top - scroll
        g.enableScissor(8, top, width - 8, bottom)
        try {
            if (records && (profile?.graduatedAt ?: 0) > 0) {
                if (row >= top && row + 32 <= bottom) {
                    StellarResearchVectors.seal(g, 10.0, row.toDouble(), 32.0, 1.0, 220)
                    line(g, text("passed"), 47, row + 10, width - 55, GOLD)
                    line(g, text("designation"), 47, row + 21, width - 55, MUTED)
                }
                row += 35
                if (row >= top && row + 14 <= bottom)
                    button(g, "graduation_address", 10, row, width - 20) { showReading(Address.GRADUATION) }
                row += 17
                val locale = Locale.forLanguageTag(mc.languageManager.selected.replace('_', '-'))
                val completedAt = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT).withLocale(locale)
                    .withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(requireNotNull(profile).graduatedAt))
                row += paragraph(g, text("graduated_at", completedAt), 10, row, width - 20, MUTED, 3) + 3
            }
            course?.lessons?.forEach { chapter ->
                val record = profile?.records?.values?.lastOrNull { it.lesson == chapter.id }
                val label = Component.translatable(chapter.title)
                if (row >= top && row + 14 <= bottom) {
                    if (records) {
                        button(g, "retrain_" + chapter.id, 10, row, width / 2 - 12, label, marked = record != null) {
                            begin(chapter, StellarTrainingMode.SPECIALIZED)
                        }
                        line(g, if (record == null) text("not_completed") else text("record", record.score, record.hints),
                            width / 2 + 12, row + 3, width / 2 - 22, if (record == null) MUTED else CYAN)
                    } else {
                        val done = profile?.completed.orEmpty()
                        button(g, "lesson_" + chapter.id, 10, row, width - 22, Component.translatable(chapter.title),
                            enabled = !chapter.assessment || done.containsAll(chapter.prerequisites),
                            marked = chapter.id in done) {
                            begin(chapter, if (chapter.assessment) StellarTrainingMode.ASSESSMENT else mode)
                        }
                    }
                }
                row += 16
            }
            if (records) profile?.history?.forEach { record ->
                val title = course?.byId?.get(record.lesson)?.let { Component.translatable(it.title) } ?: Component.literal(record.lesson)
                if (row + 46 >= top && row < bottom) {
                    line(g, title, 10, row, width - 20, GOLD)
                    line(g, text(if (!record.passed) "assessment_incomplete" else if (record.independent)
                        "assessment_independent" else "assessment_verified"),
                        10, row + 11, width - 20, if (record.passed) SUCCESS else ALERT)
                    val metrics = text("assessment_metrics", record.verifiedGoals, record.goalCount, record.hints,
                        record.errors.values.sum(), record.corrections).copy()
                    record.operationAccuracy?.let { metrics.append(" · ").append(text("assessment_accuracy", it)) }
                    line(g, metrics, 10, row + 22, width - 20, BRIGHT)
                    val errors = Component.empty()
                    record.errors.entries.take(3).forEachIndexed { index, (reason, count) ->
                        if (index > 0) errors.append(" · ")
                        errors.append(text("assessment_error", if (reason == "structure") text("status_mismatch")
                            else responseText(reason), count))
                    }
                    line(g, errors, 10, row + 33, width - 20, ALERT)
                }
                row += 46
            }
        } finally {
            g.disableScissor()
        }
        overflow = (row + scroll - bottom).coerceAtLeast(0)
        button(g, "leave", 8, height - 18, 88) { go(Page.WELCOME) }
        if (records && (profile?.graduatedAt ?: 0) > 0)
            button(g, "practice", 99, height - 18, 85) { formalCertification() }
        if (records && (profile?.graduatedAt ?: 0) == 0L && width >= 305)
            button(g, "narrative_review", 99, height - 18, 82) { showReading(null) }
        if (overflow > 0) {
            button(g, "previous", width - 124, height - 18, 55, enabled = scroll > 0) { scroll = (scroll - 48).coerceAtLeast(0) }
            button(g, "next", width - 66, height - 18, 58, enabled = scroll < overflow) { scroll = (scroll + 48).coerceAtMost(overflow) }
        }
    }

    private fun showReading(document: Address?) {
        readingReturn = page
        address = document
        readingAt = motion().nowMs()
        go(Page.READING)
    }

    private var readingReturn = Page.WELCOME
    private var readingAt = 0L

    private fun drawReading(g: GuiGraphics) {
        val x = maxOf(12, (width - 410) / 2)
        val w = width - 2 * x
        val bottom = height - 23
        val document = address
        g.fill(x - 5, 39, width - x + 5, bottom, 0xff121e2c.toInt())
        val alpha = if (reduced) 255 else (160 + (motion().nowMs() - readingAt) / 4).toInt().coerceIn(160, 255)
        g.enableScissor(x, 43, width - x, bottom - 1)
        try {
            var y = 48 - scroll
            if (document == null) {
                y += paragraph(g, text("narrative_review"), x, y, w, GOLD, 2) + 10
                narrative.review().forEach { y += paragraph(g, it.text(), x, y, w, BRIGHT, 5) + 7 }
            } else {
                val key = "address." + document.name.lowercase(Locale.ROOT)
                y += paragraph(g, text("$key.title"), x, y, w, GOLD, 2) + 12
                for (part in 1..3)
                    y += paragraph(g, text("$key.$part"), x, y, w, (alpha shl 24) or (BRIGHT and 0xffffff), 16) + 10
                y += paragraph(g, text("signature." + document.source), x, y, w, MUTED, 3)
            }
            overflow = (y + scroll - bottom + 5).coerceAtLeast(0)
        } finally {
            g.disableScissor()
        }
        button(g, "leave", x, height - 18, 65, text("reading_back")) { go(readingReturn) }
        val remaining = (w - 71) / 2
        button(g, "narrative_review", x + 68, height - 18, remaining, quiet = true) {
            address = if (document == null) Address.INDUCTION else null
            scroll = 0
        }
        val prompts = ShanhaiUiClientConfig.humanisticPrompts()
        button(g, if (prompts) "humanistic_on" else "humanistic_off", x + 71 + remaining,
            height - 18, remaining, quiet = true, marked = prompts) { ShanhaiUiClientConfig.setHumanisticPrompts(!prompts) }
    }

    private fun drawBench(g: GuiGraphics, now: Long) {
        val sim = current ?: return
        val chapter = lesson ?: return
        val driver = engine ?: return
        frame = snapshot()
        val tabWidth = (width - 16) / BENCH_PAGES.size
        BENCH_PAGES.forEachIndexed { index, tab ->
            val id = tab.name.lowercase(Locale.ROOT)
            button(g, id, 8 + index * tabWidth, 34, tabWidth - 2, enabled = !paused,
                marked = tab == page, quiet = tab != Page.CONSTRUCTION) { go(tab) }
        }
        val side = width >= 305 || height < 210
        val right = if (side) objectiveWidth?.let { (it * width).toInt() }
            ?: minOf(if (page in BUILD_PAGES) 228 else 164, width / 3) else 0
        val bottom = (height - 38).coerceAtLeast(64)
        val usable = bottom - 51
        val taskHeight = (objectiveHeight?.let { (it * usable).toInt() } ?: 56)
            .coerceIn(0, (usable - 76).coerceAtLeast(0))
        val bodyBottom = if (side) bottom else bottom - taskHeight
        val body = ResearchArea(8.0, 51.0, (width - 8 - right).toDouble(), bodyBottom.toDouble())
        objectiveGrip = if (side) ResearchArea(body.right - 2, body.top, body.right + 5, body.bottom)
            else ResearchArea(body.left, body.bottom - 4, body.right, body.bottom + 2)
        telemetryBounds = null
        when (page) {
            in BUILD_PAGES -> drawConstruction(g, sim, body)
            Page.TERMINAL, Page.STAR -> drawTelemetry(g, sim, body)
            else -> Unit
        }
        if (bodyBottom <= bottom) {
            val info = if (right == 0) ResearchArea(8.0, body.bottom, (width - 8).toDouble(), bottom.toDouble())
                else ResearchArea(body.right + 5, 51.0, (width - 8).toDouble(), bottom.toDouble())
            drawObjectives(g, driver, chapter, info, now)
        }
        drawBenchFocus(g, body, now)
        objectiveGrip?.let {
            val color = if (objectiveResize != null || it.contains(mx.toDouble(), my.toDouble())) CYAN else 0xff42617a.toInt()
            val cx = it.cx.toInt()
            val cy = it.cy.toInt()
            if (side) g.fill(cx, cy - 12, cx + 1, cy + 12, color)
            else g.fill(cx - 12, cy, cx + 12, cy + 1, color)
        }
        if (draggingPart && page in BUILD_PAGES) {
            val selected = part(sim.structure, PALETTE[paletteIndex.coerceIn(PALETTE.indices)], tier)
            val x = (mx + 8).coerceIn(8, (width - 90).coerceAtLeast(8))
            val y = (my - 15).coerceAtLeast(32)
            val w = minOf(width - x - 5, mc.font.width(selected) + 8)
            g.fill(x, y, x + w, y + 13, 0xff1a3042.toInt())
            g.renderOutline(x, y, w, 13, CYAN)
            line(g, selected, x + 4, y + 2, w - 8, BRIGHT)
        }
        if (demo != null) {
            drawDemo(g)
            return
        }
        val next = if (recorded && driver.mode == StellarTrainingMode.GUIDED)
            course?.nextGuided(archive?.progress?.completed.orEmpty()) else null
        val keys = listOf("hint", "demo", "knowledge", if (paused) "unpause" else "pause",
            if (confirmReset) "confirm_reset" else "reset", if (next == null) "submit" else "next")
        val w = (width - 16) / keys.size
        keys.forEachIndexed { n, key ->
            val allowed = when (key) {
                "hint" -> !driver.complete
                "demo" -> driver.mode != StellarTrainingMode.ASSESSMENT && chapter.demonstration.isNotEmpty()
                "knowledge" -> chapter.knowledge.isNotBlank()
                "submit" -> (driver.complete || driver.mode == StellarTrainingMode.ASSESSMENT) && !recorded
                else -> true
            }
            button(g, key, 8 + n * w, height - 35, w - 2, enabled = demo == null && allowed) {
                when (key) {
                    "hint" -> requestHint()
                    "demo" -> startDemo()
                    "knowledge" -> knowledge(chapter.knowledge)
                    "pause", "unpause" -> setPaused(!paused)
                    "reset" -> confirmReset = true
                    "confirm_reset" -> {
                        val checkpoint = if (chapter.reset == StellarTrainingLesson.Reset.CHECKPOINT)
                            course?.let { archive?.restore(it) }?.takeIf { it.lesson == chapter.id } else null
                        begin(chapter, driver.mode, checkpoint)
                    }
                    "next" -> next?.let(::beginGuided)
                    "submit" -> submit()
                }
            }
        }
        button(g, "leave", 8, height - 18, 57) { save(); go(Page.WELCOME) }
        button(g, "sound", 68, height - 18, 45, marked = sound) { sound = !sound }
        button(g, "motion", 116, height - 18, 50, marked = !lowMotion) { lowMotion = !lowMotion }
        val officialLabel = text("official")
        val officialWidth = (mc.font.width(officialLabel) + 16).coerceAtMost(width - 176)
        button(g, "official", width - officialWidth - 8, height - 18, officialWidth, officialLabel, invoke = ::official)
    }

    private fun requestHint() {
        val driver = engine ?: return
        val before = driver.hintLevel
        locate = driver.hint() >= 3 && scanned && driver.mode != StellarTrainingMode.ASSESSMENT
        if (before != driver.hintLevel) narrative.post(Moment.ASSISTED, clock)
        dirty = true
        if (driver.hintLevel == 4 && driver.mode != StellarTrainingMode.ASSESSMENT &&
            lesson?.demonstration?.isNotEmpty() == true) startDemo()
    }

    private fun cue(): StellarTrainingGoal? = engine?.takeIf {
        !recorded && !paused && demo == null &&
            (it.mode == StellarTrainingMode.GUIDED || it.mode == StellarTrainingMode.SPECIALIZED)
    }?.pending

    private fun benchTargets(goal: StellarTrainingGoal) = targetIds(goal) + goal.related

    private fun targetIds(goal: StellarTrainingGoal): Set<String> {
        val build = page in BUILD_PAGES
        if (constructionCourse) return setOf(when (goal.id) {
            "view" -> "construction"
            "ring" -> (workTarget?.let(viewport::ringFor) ?: viewport.ring).let {
                if (it == StellarTrainingViewport.FIXTURES) "fixtures" else "ring_" + it
            }
            "region" -> "work_region"
            "block" -> "work_component"
            "type" -> if (paletteOpen) "part_" + (frame?.expected?.symbol ?: toolPart().symbol) else "palette"
            "tier" -> "tier_" + (frame?.expected?.tier ?: tier)
            "upgrade" -> {
                val rank = (frame?.expected?.tier ?: tier) + 1
                if (rank == tier) "install" else "tier_" + rank
            }
            "rescan", "verify" -> if (page == Page.DIAGNOSTICS) goal.anchor else "diagnostics"
            else -> goal.anchor
        })
        return when (goal.anchor) {
            "inspect", "start_work", "stop_work", "parallel", "faster" -> when {
                build -> setOf("terminal", "star")
                goal.type == Type.HARVEST -> setOf("start_work", "faster", "star")
                goal.anchor == "parallel" -> setOf("parallel", "faster", "slower")
                else -> setOf(goal.anchor, if (goal.anchor == "inspect") "terminal" else goal.anchor)
            }
            "star" -> setOf(if (page == Page.STAR && goal.type == Type.INSPECT) "efficiency" else "star")
            "scan" -> setOf(if (page == Page.DIAGNOSTICS) "scan" else "diagnostics")
            "find_fault" -> when {
                page != Page.DIAGNOSTICS -> setOf("diagnostics")
                !scanned -> setOf("scan", "energy", "resonance")
                else -> setOf("find_fault", "region_previous", "region", "region_next", "palette", "tier", "install",
                    "fixtures", "ring_0", "ring_1", "ring_2", "ring_3", "energy", "resonance", "scan")
            }
            "install", "construction" -> if (!build) setOf("construction", "diagnostics")
                else setOf("find_fault", "region_previous", "region", "region_next", "palette", "tier", "install",
                    "fixtures", "ring_0", "ring_1", "ring_2", "ring_3", "energy", "resonance")
            "certify" -> setOf(if (page == Page.DIAGNOSTICS) "certify" else "diagnostics", "tree")
            "undo", "redo" -> setOf(if (page == Page.CONSTRUCTION) goal.anchor else "construction")
            "terminal", "diagnostics" -> setOf(goal.anchor)
            else -> setOf("tree")
        }
    }

    private fun drawBenchFocus(g: GuiGraphics, body: ResearchArea, now: Long) {
        if (engine?.mode == StellarTrainingMode.ASSESSMENT) {
            if (paused || demo != null || recorded) return
            val destination = engine?.pending?.let(::assessmentPage)?.takeUnless { it == page } ?: return
            val target = actions.firstOrNull { it.id == destination.name.lowercase(Locale.ROOT) && allowed(it) } ?: return
            StellarTrainingFocus.draw(g, bounds(width, height), listOf(target.area), false, .55, chamfered = target.chamfered)
            return
        }
        val goal = cue() ?: return
        val ids = benchTargets(goal)
        val matching = actions.filter { it.id in ids && allowed(it) }
        val world = if (page in BUILD_PAGES && constructionCourse && goal.id == "block")
            frame?.target?.let { viewport.componentBounds(it) } else null
        val primary = matching.firstOrNull { it.id == goal.anchor } ?: matching.firstOrNull()
        val readouts = telemetryBounds?.takeIf { goal.type in TELEMETRY_GOALS }
        val target = world ?: primary?.area ?: readouts ?: return
        val related = matching.filter { it.area != target }.map(Action::area)
        val targets = listOf(target) + related
        val pulse = if (reduced) .8 else
            (.25 + (engine?.idleTicks ?: 0) / 600.0 + (1 - (now - outcomeAt) / 300.0).coerceAtLeast(0.0) * .4)
                .coerceAtMost(1.0)
        val curtain = ResearchArea(body.left, 33.0, width - 8.0, maxOf(body.bottom, objectiveBounds?.bottom ?: body.bottom))
        val context = listOfNotNull(objectiveBounds, readouts) + actions.filter {
            it.enabled && it.id in SAFETY_CONTROLS
        }.map(Action::area)
        StellarTrainingFocus.draw(g, curtain, targets, strongFocus(), pulse, objectiveBounds,
            chamfered = world == null && primary?.chamfered == true, context = context)
    }

    private fun drawDemo(g: GuiGraphics) {
        val running = demo ?: return
        val player = running.playback
        val top = height - 36
        g.fill(0, top, width, height, 0xff172537.toInt())
        val track = ResearchArea(8.0, top.toDouble(), width - 8.0, top + 9.0)
        timeline = track
        val progress = timelineDrag?.toDouble() ?: (player.index + player.fraction)
        val cursor = track.left.toInt() + (track.width * progress / player.cues.size).toInt()
        g.fill(8, top + 4, width - 8, top + 6, 0xff35526a.toInt())
        g.fill(8, top + 4, cursor, top + 6, CYAN)
        for (node in 0..player.cues.size) {
            val x = (track.left + track.width * node / player.cues.size).toInt()
            g.fill(x - 1, top + 2, x + 1, top + 8, if (node <= progress) CYAN else MUTED)
        }
        g.fill(cursor - 2, top + 1, cursor + 3, top + 9, BRIGHT)
        val buttons = listOf(if (player.playing) "pause" else "unpause", "demo_previous", "demo_step", "demo_speed",
            "demo_current", "demo_replay", "dismiss")
        val col = (width - 16) / buttons.size
        buttons.forEachIndexed { index, id ->
            button(g, id, 8 + col * index, top + 10, col - 2,
                title = when (id) {
                    "demo_speed" -> text(id, player.speed)
                    "pause" -> text("demo_pause")
                    "unpause" -> text("demo_resume")
                    else -> text(id)
                }, quiet = true,
                enabled = id !in listOf("unpause", "demo_step") || player.cue != null && running.fault == null) {
                when (id) {
                    "dismiss" -> cancelDemo()
                    "demo_replay" -> seekReplay(0)
                    "demo_previous" -> seekReplay(player.index - 1)
                    "demo_current" -> seekReplay(player.index.coerceAtMost(player.cues.lastIndex))
                    "demo_step" -> { running.stepping = true; player.playing = true }
                    "demo_speed" -> player.changeSpeed()
                    else -> { running.stepping = false; player.playing = !player.playing }
                }
            }
        }
        val label = running.fault?.let { text(it) }
            ?: playbackLabel(player.cues.getOrNull(timelineDrag ?: player.index))
        line(g, label, 8, top + 26, width - 16, if (running.fault == null) CYAN else ALERT)
        val target = running.target ?: return
        if (target.cy >= top) return
        val isPan = player.cue == "pan"
        val t = if (reduced) 1.0 else (player.fraction * if (isPan) 2.25 else 1.35).coerceAtMost(1.0)
        val eased = t * t * (3 - 2 * t)
        val drag = if (isPan) ((player.fraction - .45) / .55).coerceIn(0.0, 1.0) else 0.0
        val x = (running.fromX + (target.cx - running.fromX) * eased + drag * 18).toInt()
        val y = (running.fromY + (target.cy - running.fromY) * eased + drag * 8).toInt()
        StellarTrainingFocus.draw(g, bounds(width, top), listOf(target), false, 1.0)
        if (!reduced) for (i in 1..5) {
            val k = eased * i / 6
            val px = (running.fromX + (target.cx - running.fromX) * k).toInt()
            val py = (running.fromY + (target.cy - running.fromY) * k).toInt()
            g.fill(px, py, px + 2, py + 2, 0x8866c3d7.toInt())
        }
        val click = if (player.fraction > .80) 2 else 0
        g.renderOutline(x - 6 + click, y - 6 + click, 13 - 2 * click, 13 - 2 * click, CYAN)
        g.fill(x - 3, y, x + 4, y + 1, BRIGHT)
        g.fill(x, y - 3, x + 1, y + 4, BRIGHT)
    }

    private fun playbackLabel(cue: String?): Component {
        if (cue == null) return text("demo_verified")
        val step = when (cue) {
            "work_ring" -> "ring"
            "work_region" -> "region"
            "select_fault" -> "block"
            "select_type" -> "type"
            "select_tier" -> "tier"
            "upgrade_tier", "upgrade_part" -> "upgrade"
            "verify_engineering" -> "verify"
            else -> null
        }
        return if (step != null) text("step." + step)
            else actions.firstOrNull { it.id == cue }?.text ?: when (cue) {
                "technology", "wait_research" -> lesson?.technology?.takeUnless(String::isBlank)
                    ?.let(StellarResearchCanvas::name) ?: text("demonstrating")
                "wait_certification" -> text("certify")
                "wait_batch" -> text("throughput_pending")
                else -> text("demonstrating")
            }
    }

    private fun timelineNode(x: Double): Int {
        val track = timeline ?: return 0
        val size = demo?.playback?.cues?.size ?: 0
        return kotlin.math.round((x - track.left) / track.width * size).toInt().coerceIn(0, size)
    }

    private fun drawObjectives(g: GuiGraphics, driver: StellarTrainingEngine, chapter: StellarTrainingLesson,
                               area: ResearchArea, now: Long) {
        if (area.height < 14) return
        objectiveBounds = area
        if (page in BUILD_PAGES) {
            frame?.let { drawEngineeringStatus(g, it, driver, chapter, area) }
            return
        }
        val x = area.left.toInt() + 4
        val y = area.top.toInt()
        val right = area.right.toInt()
        val bottom = area.bottom.toInt()
        val w = right - x - 4
        g.fill(x - 4, y, right, bottom, 0xff152334.toInt())
        g.enableScissor(x, y, right, bottom)
        try {
            var row = y + 3 - scroll
            val compact = area.height < 65
            val current = driver.pending.takeIf { demo == null }
            if (!compact) {
                row += paragraph(g, Component.translatable(chapter.title), x, row, w, GOLD, 2)
                if (demo != null) {
                    row += paragraph(g, StellarTrainingNarrative.phase(driver.phase), x, row, w, CYAN, 2)
                    feedback?.let { paragraph(g, it, x, row, w, BRIGHT, 4) }
                    return
                }
                line(g, text("progress", driver.completed.size, chapter.goals.size), x, row, w, CYAN)
                row += 11
            }
            g.fill(x, row, right - 4, row + 2, 0xff30465c.toInt())
            val end = x + w * driver.completed.size / chapter.goals.size.coerceAtLeast(1)
            if (end > x) g.fill(x, row, end, row + 2,
                if (!reduced && now - outcomeAt < 400) 0xfff2dca2.toInt() else CYAN)
            row += 5
            current?.let {
                val start = row
                row += paragraph(g, objectiveInstruction(it, chapter, driver), x, row, w, BRIGHT, 3)
                if (start >= y && row <= bottom) objectiveBounds = area
            }
            feedback?.let { row += paragraph(g, it, x, row, w, GOLD, 3) }
            row += paragraph(g, StellarTrainingNarrative.phase(driver.phase), x, row, w,
                when (driver.phase) {
                    StellarTrainingEngine.Phase.CORRECTING -> ALERT
                    StellarTrainingEngine.Phase.COMPLETED -> SUCCESS
                    else -> CYAN
                }, 2)
            current?.let { goal ->
                if (driver.hintLevel > 0 && goal.hints.isNotEmpty())
                    row += paragraph(g, Component.translatable(goal.hints[(driver.hintLevel - 1).coerceIn(goal.hints.indices)]),
                        x, row, w, CYAN, 6)
            }
            if (driver.phase == StellarTrainingEngine.Phase.CORRECTING && driver.errors.values.sum() >= 2 &&
                chapter.knowledge.isNotBlank()) row += paragraph(g, text(if (driver.mode == StellarTrainingMode.ASSESSMENT)
                "assessment_help" else "correction_help"), x, row, w, ALERT, 3)
            if (demo == null && ShanhaiUiClientConfig.humanisticPrompts()) {
                narrative.recent?.takeIf { clock - it.tick < 140 }?.let {
                    row += paragraph(g, it.text(), x, row, w, MUTED, 4) + 2
                }
            }
            row = drawCourseOverview(g, driver, chapter, x, row, w, y, bottom)
            overflow = (row + scroll - bottom + 4).coerceAtLeast(0)
        } finally {
            g.disableScissor()
        }
    }

    private fun drawCourseOverview(g: GuiGraphics, driver: StellarTrainingEngine, chapter: StellarTrainingLesson,
                                   x: Int, start: Int, width: Int, top: Int, bottom: Int): Int {
        var row = start
        fun toggle(id: String, title: Component, expanded: Boolean, action: () -> Unit) {
            if (row >= top && row + 14 <= bottom) button(g, id, x, row, width, title, marked = expanded, invoke = action)
            row += 16
        }
        toggle("course_overview", text(if (courseOverview) "guide.hide_overview" else "guide.show_overview"), courseOverview) {
            courseOverview = !courseOverview
        }
        if (!courseOverview) return row
        row += paragraph(g, Component.translatable(chapter.description), x, row, width, MUTED, Int.MAX_VALUE) + 4
        val complete = chapter.goals.filter { it.id in driver.completed }
        if (complete.isNotEmpty()) {
            toggle("completed_steps", text(if (completedOverview) "guide.hide_done" else "guide.show_done", complete.size),
                completedOverview) { completedOverview = !completedOverview }
        }
        if (completedOverview) for (goal in complete) {
            row += paragraph(g, goalInstruction(goal, chapter), x, row, width, MUTED, 4) + 3
        }
        chapter.goals.filterNot { it.id in driver.completed }.forEach { goal ->
            row += paragraph(g, goalInstruction(goal, chapter), x, row, width, BRIGHT, 4) + 3
        }
        return row
    }

    private fun drawEngineeringStatus(g: GuiGraphics, state: StellarTrainingSnapshot, driver: StellarTrainingEngine,
                                      chapter: StellarTrainingLesson, area: ResearchArea) {
        val x = area.left.toInt() + 5
        val top = area.top.toInt()
        val right = area.right.toInt() - 5
        val bottom = area.bottom.toInt()
        val w = right - x
        val sim = current ?: return
        g.fill(x - 5, top, right + 5, bottom, 0xff132131.toInt())
        g.enableScissor(x, top, right, bottom)
        try {
            var row = top + 5 - if (paletteOpen) 0 else scroll
            val playback = demo
            line(g, Component.translatable(chapter.title), x, row, w, GOLD)
            row += 12
            val step = if (playback != null) playbackLabel(playback.playback.cue)
                else if (state.task?.anchor == "find_fault" && !scanned && driver.mode != StellarTrainingMode.ASSESSMENT)
                    text("scan_required")
                else state.task?.let { objectiveInstruction(it, chapter, driver) } ?: text("status_matched")
            row += paragraph(g, step, x, row, w, BRIGHT, 3)
            val count = if (playback == null) state.completed.size else playback.playback.index
            val total = if (playback == null) chapter.goals.size else playback.playback.cues.size
            val segment = w.toDouble() / total.coerceAtLeast(1)
            repeat(total) { i ->
                val left = x + (i * segment).toInt()
                g.fill(left, row, maxOf(left + 1, x + ((i + 1) * segment).toInt() - 1), row + 3,
                    if (i < count) SUCCESS else if (i == count) CYAN else 0xff31495c.toInt())
            }
            row += 7
            feedback?.takeUnless { playback != null && playback.fault == null }?.let {
                row += paragraph(g, it, x, row, w, ALERT, 4) + 2
            }
            val reveal = driver.mode != StellarTrainingMode.ASSESSMENT
            val target = state.target.takeIf { reveal }
            val site = target ?: state.selected
            if (site != null) {
                line(g, text(if (target == null) "component_position" else "work_target_at", site.toShortString()),
                    x, row, w, CYAN)
                row += 12
                val actual = site.let(sim.structure::actual)
                val expected = if (reveal) state.expected else if (scanned && site in sim.structure.faults)
                    sim.structure.target(site) else null
                val gap = 4
                val column = if (expected == null) w else (w - gap) / 2
                fun card(left: Int, label: String, part: StellarTrainingStructure.Part?, color: Int): Int {
                    val name = part?.let { sim.structure.componentName(it.symbol) } ?: text("empty")
                    val lines = mc.font.split(name, column - 8).size.coerceIn(1, 5)
                    val cardHeight = 37 + lines * 10
                    g.fill(left, row, left + column, row + cardHeight, 0xff203448.toInt())
                    line(g, text(label), left + 4, row + 4, column - 8, color)
                    if (part != null && row + 31 >= top && row + 15 <= bottom) {
                        g.renderItem(viewport.materials.stack(part), left + 3, row + 14)
                        line(g, text("tier", part.tier), left + 21, row + 18, column - 23, color)
                    }
                    paragraph(g, name, left + 4, row + 34, column - 8, BRIGHT, 5)
                    return cardHeight
                }
                val a = card(x, "component_current", actual, MUTED)
                val b = if (expected != null) card(x + column + gap, "component_expected", expected, CYAN) else 0
                row += maxOf(a, b) + 5
                if (reveal) {
                    row += paragraph(g, part(sim.structure, state.tool.symbol, state.tool.tier), x, row, w, GOLD, 4) + 3
                    val checks = listOf("check_location" to state.selectedTarget, "check_type" to
                        (state.current?.symbol == state.expected?.symbol), "check_tier" to
                        ((state.current?.tier ?: 0) >= (state.expected?.tier ?: 1)), "check_scan" to state.verified)
                    for ((id, ok) in checks) {
                        g.fill(x, row + 2, x + 3, row + 7, if (ok) SUCCESS else MUTED)
                        row += paragraph(g, text(id), x + 8, row, w - 8, if (ok) SUCCESS else MUTED, 2)
                    }
                }
            }
            row += paragraph(g, text("materials", sim.materialsRemaining), x, row + 3, w, MUTED, 2) + 3
            if (driver.hintLevel > 0 && playback == null)
                state.task?.hints?.getOrNull(driver.hintLevel - 1)?.let {
                    row += paragraph(g, Component.translatable(it), x, row, w, CYAN, 4)
                }
            if (playback == null && ShanhaiUiClientConfig.humanisticPrompts()) {
                narrative.recent?.takeIf { clock - it.tick < 140 }?.let {
                    row += paragraph(g, it.text(), x, row + 3, w, MUTED, 3) + 3
                }
            }
            if (!paletteOpen) {
                if (playback == null) row = drawCourseOverview(g, driver, chapter, x, row, w, top, bottom)
                overflow = (row + scroll - bottom + 3).coerceAtLeast(0)
            }
        } finally {
            g.disableScissor()
        }
    }


    private fun drawTelemetry(g: GuiGraphics, sim: StellarTrainingSession, area: ResearchArea) {
        val x = area.left.toInt() + 3
        val top = area.top.toInt()
        val w = area.width.toInt() - 6
        val compact = width < 305 && area.height < 94
        val previewW = if (!compact && w > 245) w / 2 else 0
        val infoX = x + previewW + if (previewW > 0) 6 else 0
        val infoWidth = w - (infoX - x)
        val readoutHeight = if (compact) 22 else 42
        telemetryBounds = ResearchArea(infoX.toDouble(), top.toDouble(),
            (infoX + infoWidth).toDouble(), (top + readoutHeight).toDouble())
        if (previewW > 0) {
            model(g, ResearchArea(x.toDouble(), top.toDouble(), (x + previewW).toDouble(), area.bottom), sim)
            if (page == Page.STAR && history.size > 1) {
                val start = area.bottom.toInt() - 25
                g.fill(x, start, x + previewW, start + 25, 0xcc101c2b.toInt())
                history.forEachIndexed { index, fraction ->
                    val col = x + (previewW - 1) * index / (history.size - 1)
                    val row = start + 23 - (fraction * 22).toInt()
                    g.fill(col, row, col + 1, row + 1, CYAN)
                }
            }
        }
        val effective = minOf(sim.parallelLimit, sim.theoreticalParallel)
        val readings = listOf(
            text("stage", if (sim.operatingStage < 0) "—" else sim.operatingStage) to GOLD,
            text("balance", sim.points) to CYAN,
            text("reserve", sim.remaining) to CYAN,
            text("parallel_value", effective, sim.theoreticalParallel) to BRIGHT
        )
        val columns = if (compact) 2 else 1
        val columnWidth = infoWidth / columns
        readings.forEachIndexed { index, (reading, color) ->
            val column = index % columns
            line(g, reading, infoX + column * columnWidth, top + 2 + index / columns * 10, columnWidth - 2, color)
        }
        var y = top + readoutHeight + 1
        val enabled = !paused
        val cols = (infoWidth - 3) / 2
        val tab = if (page == Page.STAR) "efficiency" else "inspect"
        button(g, tab, infoX, y, cols, enabled = enabled) {
            if (page == Page.STAR) {
                observe(Type.INSPECT, "star")
                observe(Type.INSPECT, "efficiency")
                feedback = sim.lastBatch?.let { text("throughput", it.parallel()) } ?: text("throughput_pending")
            } else {
                observe(Type.SELF_TEST, "terminal")
                observe(Type.INSPECT, "terminal")
                feedback = text(if (sim.structure.formed) "self_test_formed" else "self_test_unformed")
            }
        }
        button(g, if (sim.working) "stop_work" else "start_work", infoX + cols + 3, y, cols, enabled = enabled) {
            if (!sim.setWorking(!sim.working)) {
                feedback = when {
                    sim.working -> text("blocked")
                    !sim.structure.formed -> text("self_test_unformed")
                    sim.operatingStage < 0 -> text("start_no_stage")
                    else -> text("blocked")
                }
                if (demo == null) engine?.reject(if (!sim.structure.formed) "structure" else "startup")
                dirty = true
            }
        }
        y += 16
        button(g, "slower", infoX, y, cols, enabled = enabled && effective > 1) {
            sim.setParallelLimit((effective / 2).coerceAtLeast(1))
        }
        button(g, "faster", infoX + cols + 3, y, cols, enabled = enabled && effective < sim.theoreticalParallel) {
            sim.setParallelLimit(effective + minOf(sim.theoreticalParallel - effective, effective.coerceAtLeast(1)))
        }
        if (y + 30 <= area.bottom) {
            val rank = sim.structure.componentSite('J')?.let { sim.structure.actual(it)?.tier } ?: 1
            button(g, "parallel", infoX, y + 16, infoWidth, text("compute", rank), enabled = enabled) {
                sim.setComputeTier(rank % 4 + 1)
            }
        }
    }

    private fun drawConstruction(g: GuiGraphics, sim: StellarTrainingSession, area: ResearchArea) {
        val left = area.left.toInt()
        val top = area.top.toInt()
        val right = area.right.toInt()
        val bottom = area.bottom.toInt()
        val w = right - left
        val enabled = !paused
        val structure = sim.structure
        val session = frame ?: return
        val teaching = constructionCourse || demo != null
        val assessment = engine?.mode == StellarTrainingMode.ASSESSMENT
        val group = w / 5
        for (ring in 0 until StellarTrainingViewport.FIXTURES) button(g, "ring_" + ring, left + ring * group, top, group - 2, text("ring", ring + 1),
            enabled, marked = ring == viewport.ring) {
            viewport.showRing(structure, ring)
            workView = WorkView.LOCAL
            viewport.transition(motion().nowMs())
            observe(Type.SELECT, "ring_" + (ring + 1))
            if (workTarget?.let(viewport::ringFor) == ring) observe(Type.SELECT, "work_ring")
        }
        button(g, "fixtures", left + 4 * group, top, group - 2, enabled = enabled,
            marked = viewport.ring == StellarTrainingViewport.FIXTURES) {
            viewport.showRing(structure, StellarTrainingViewport.FIXTURES)
            if (workTarget?.let(viewport::ringFor) == StellarTrainingViewport.FIXTURES)
                observe(Type.SELECT, "work_ring")
            dirty = true
        }
        val sectionWidth = w / 5
        val browseY = top + 15
        button(g, "region_previous", left, browseY, sectionWidth - 2, Component.literal("‹"),
            enabled = enabled && viewport.regionCount > 1) { browseRegion(-1) }
        if (session.target != null && teaching && (demo != null || guidedWork("region"))) {
            button(g, "work_region", left + sectionWidth, browseY, sectionWidth * 2 - 2,
                text("region", viewport.regionFor(session.target) + 1, viewport.regionCount),
                enabled = enabled && viewport.ring == viewport.ringFor(session.target)) {
                if (viewport.openRegionFor(session.target)) {
                    workView = WorkView.LOCAL
                    viewport.transition(motion().nowMs())
                    observe(Type.SELECT, "work_region")
                    dirty = true
                }
            }
        } else button(g, "region", left + sectionWidth, browseY, sectionWidth * 2 - 2,
            if (viewport.region >= 0) text("region", viewport.region + 1, viewport.regionCount) else text("find_fault"),
            enabled = enabled && viewport.regionCount > 1) { browseRegion(8) }
        button(g, "region_next", left + sectionWidth * 3, browseY, sectionWidth - 2, Component.literal("›"),
            enabled = enabled && viewport.regionCount > 1) { browseRegion(1) }
        if (!teaching) button(g, "focus_all", left + 4 * sectionWidth, browseY, sectionWidth - 2, text("select_region"),
            enabled = enabled) { viewport.selectAll(structure); dirty = true }
        val compact = area.height < 125
        val viewTop = area.top + if (compact) 30 else 44
        val view = ResearchArea(area.left, viewTop, area.right, (area.bottom - if (compact) 32 else 45).coerceAtLeast(viewTop))
        val cameraY = top + 30
        val cameraWidth = (w - 3) / 7
        if (!compact) {
            WorkView.entries.forEachIndexed { i, viewMode ->
                val id = "view_" + viewMode.name.lowercase(Locale.ROOT)
                button(g, id, left + i * cameraWidth, cameraY, cameraWidth - 1, enabled = enabled &&
                    (viewMode != WorkView.COMPONENT || session.selected != null), marked = workView == viewMode, quiet = true, size = 13) {
                    val selected = session.selected
                    workView = viewMode
                    if (viewMode == WorkView.COMPONENT && selected != null) {
                        viewport.show(structure, selected)
                        viewport.selection.add(selected)
                    }
                    viewport.transition(motion().nowMs())
                }
            }
            button(g, if (viewport.perspective) "projection_perspective" else "projection_ortho",
                left + 4 * cameraWidth, cameraY, cameraWidth - 1, enabled = enabled, quiet = true, size = 13) {
                viewport.perspective = !viewport.perspective
            }
            button(g, "exploded", left + 5 * cameraWidth, cameraY, cameraWidth - 1,
                enabled = enabled, marked = viewport.exploded, quiet = true, size = 13) {
                viewport.exploded = !viewport.exploded
                viewport.transition(motion().nowMs())
            }
            button(g, "camera_reset", left + 6 * cameraWidth, cameraY, cameraWidth - 1,
                enabled = enabled, quiet = true, size = 13) { viewport.resetCamera() }
        }
        val now = motion().nowMs()
        if (guidedWork("block")) workView = WorkView.LOCAL
        if (workView == WorkView.OVERVIEW || workView == WorkView.RING) {
            model(g, view, sim)
        } else {
            if (guidedWork("block") && session.target != null && viewport.screenPoint(session.target) == null) {
                viewport.openRegionFor(session.target)
                viewport.resetCamera()
            }
            val pointerPreview = if (draggingPart) viewport.positionAt(mx.toDouble(), my.toDouble()) else null
            viewport.draw(g, view, structure, mx, my, scanned && (locate || assessment),
                pointerPreview ?: session.selected.takeIf { session.replayCue == "install" || guidedWork("place") },
                session.tool, now, reduced, revealGhosts = !assessment,
                installed = placedAt.takeIf { !reduced && now - placementStarted in 0..220 },
                installation = ((now - placementStarted) / 220.0).coerceIn(0.0, 1.0))
        }
        if (view.width >= 170 && view.height >= 82) {
            StellarTrainingMap.draw(g, ResearchArea(view.right - 76, view.top + 3, view.right - 3, view.top + 52),
                viewport.ring, viewport.center, session.target.takeUnless { assessment }, sim.working)
            val ink = ResearchInk(g)
            val originX = view.left + 13
            val originY = view.bottom - 13
            ink.line(originX, originY, originX + 12, originY, 0xffff9d8c.toInt(), 1.0)
            ink.line(originX, originY, originX, originY - 12, 0xff9ee6ac.toInt(), 1.0)
            ink.line(originX, originY, originX - 7, originY + 6, CYAN, 1.0)
            line(g, Component.literal("X"), originX.toInt() + 14, originY.toInt() - 3, 10, 0xffff9d8c.toInt())
            line(g, Component.literal("Y"), originX.toInt() - 2, originY.toInt() - 21, 10, 0xff9ee6ac.toInt())
            line(g, Component.literal("Z"), originX.toInt() - 11, originY.toInt() + 5, 10, CYAN)
        }
        if (!reduced && view.height >= 12 && now - scanStarted in 0..580) {
            val y = (view.top + view.height * (now - scanStarted) / 580.0).toInt()
            g.fill(view.left.toInt(), y, view.right.toInt(), y + 1, CYAN)
        }
        if (!reduced && now - placementStarted in 0..330) {
            placedAt?.let { viewport.componentBounds(it) }?.let { mark ->
                val inset = ((330 - (now - placementStarted)) / 70).toInt()
                val x = mark.left.toInt() - inset
                val y = mark.top.toInt() - inset
                g.renderOutline(x, y, mark.width.toInt() + inset * 2, mark.height.toInt() + inset * 2, SUCCESS)
            }
        }
        val pos = viewport.selection.lastOrNull()
        val actual = pos?.let(structure::actual)
        val palette = session.tool.symbol
        val y = bottom - 43
        val col = w / 4
        if (!compact) line(g, if (pos == null) text("materials", sim.materialsRemaining) else text("selected_at",
            pos.toShortString(), actual?.let { part(structure, it.symbol, it.tier) } ?: text("empty")),
            left + 3, y, w - 6, BRIGHT)
        button(g, "palette", left, y + 11, col - 2, text("tool_select", structure.componentName(palette)),
            enabled, marked = paletteOpen) {
            paletteOpen = !paletteOpen
            paletteQuery = ""
            paletteScroll = 0
        }
        if (actions.lastOrNull()?.id == "palette" && actions.last().area.contains(mx.toDouble(), my.toDouble()) &&
            !paletteOpen) tooltip = part(structure, palette, tier)
        val rankWidth = (col - 2) / 4
        for (rank in 1..4) button(g, "tier_" + rank, left + col + (rank - 1) * rankWidth, y + 11, rankWidth,
            Component.literal(rank.toString()), enabled, marked = rank == tier, quiet = true) {
            selectTool(palette, rank)
            if (snapshot()?.expected?.tier == rank) observe(Type.SELECT, "work_tier")
        }
        button(g, "install", left + col * 2, y + 11, col - 2, enabled = enabled && viewport.selection.isNotEmpty()) {
            installParts(sim, viewport.selection)
        }
        val stageAction = if (demo != null) session.replayCue else session.task?.anchor
        if (teaching && stageAction in listOf("inspect_component", "compare_component", "verify_install", "verify_engineering")) {
            val id = requireNotNull(stageAction)
            button(g, id, left + col * 3, y + 11, col - 2, enabled = enabled && session.selectedTarget) {
                val check = snapshot() ?: return@button
                val receipt = when (id) {
                    "inspect_component" -> "work_current"
                    "compare_component" -> "work_target"
                    "verify_install" -> "work_install".takeIf { check.matches }
                    else -> "work_verified".takeIf { check.verified && check.current?.symbol == check.expected?.symbol &&
                        (check.current?.tier ?: 0) > (check.expected?.tier ?: 0) }
                }
                if (receipt == null) feedback = text("verification_pending") else observe(Type.INSPECT, receipt)
            }
        } else if (!constructionCourse) button(g, "remove", left + col * 3, y + 11, col - 2,
            enabled = enabled && viewport.selection.isNotEmpty(), quiet = true) {
            if (!sim.replace(viewport.selection, '\u0000', 0)) feedback = text("remove_rejected")
        }
        if (page == Page.DIAGNOSTICS) {
            val diagnostic = w / 5
            button(g, "scan", left, y + 27, diagnostic - 2, enabled = enabled && engine?.allows(Type.SCANNED) != false) {
                val clear = sim.scanStructure()
                scanStarted = motion().nowMs()
                scanned = true
                scanRevision = structure.revision.takeIf { clear }
                val faults = structure.faults
                val issue = faults.firstOrNull()
                feedback = when {
                    clear -> text("status_matched")
                    issue == null -> text(if (!sim.group("status").getBoolean("energy")) "fault_energy" else "fault_resonance")
                    assessment -> text("assessment_faults", faults.size)
                    else -> text("fault_at", issue.toShortString(),
                        structure.target(issue)?.let { part(structure, it.symbol, it.tier) } ?: text("empty"))
                }
                if (issue != null && demo == null && (assessment || (engine?.errors?.get("structure") ?: 0) >= 2)) {
                    locateFault(structure, issue)
                }
                play(if (clear) StarLifterTerminalSounds.TREE_UNLOCK else StarLifterTerminalSounds.TREE_GATE)
            }
            button(g, "find_fault", left + diagnostic, y + 27, diagnostic - 2,
                enabled = enabled && scanned && structure.hasFaults) {
                val fault = demo?.component ?: structure.faults.firstOrNull() ?: return@button
                locateFault(structure, fault)
            }
            button(g, "energy", left + diagnostic * 2, y + 27, diagnostic - 2, enabled = enabled) {
                sim.setEnergyConnected(!sim.group("status").getBoolean("energy"))
            }
            val resonant = sim.group("status").getBoolean("resonance")
            button(g, "resonance", left + diagnostic * 3, y + 27, diagnostic - 2,
                text(if (resonant) "resonance_off" else "resonance_on"), enabled) {
                sim.setResonance(!resonant)
            }
            button(g, "certify", left + diagnostic * 4, y + 27, diagnostic - 2, enabled = enabled) {
                openGraph(lesson?.certification.orEmpty().ifBlank { "certification_0" })
            }
        } else {
            button(g, "undo", left, y + 27, col - 2, enabled = enabled, quiet = true) { editHistory(sim, false) }
            button(g, "redo", left + col, y + 27, col - 2, enabled = enabled, quiet = true) { editHistory(sim, true) }
            button(g, if (viewport.ghosts) "ghost_on" else "ghost_off", left + col * 2, y + 27, col - 2,
                text(if (viewport.ghosts) "ghost_off" else "ghost_on"), enabled) {
                viewport.ghosts = !viewport.ghosts
                dirty = true
            }
            button(g, if (viewport.slice) "slice_on" else "slice_off", left + col * 3, y + 27, col - 2,
                text(if (viewport.slice) "slice_off" else "slice_on"), enabled) {
                viewport.slice = !viewport.slice
                dirty = true
            }
        }
        if (viewport.slice && view.height >= 66 && workView in listOf(WorkView.LOCAL, WorkView.COMPONENT)) {
            val size = minOf(106, w / 2)
            val xx = right - size - 3
            val yy = view.bottom.toInt() - 16
            button(g, "section_back", xx, yy, 12, Component.literal("−"), quiet = true) { viewport.moveSection(-1) }
            button(g, "section_axis", xx + 13, yy, size - 26,
                text("section_axis", viewport.sliceAxis.name, viewport.sectionLevel()), quiet = true) {
                viewport.cycleSectionAxis()
            }
            button(g, "section_forward", right - 15, yy, 12, Component.literal("+"), quiet = true) { viewport.moveSection(1) }
        }
        if (paletteOpen) drawPalette(g, structure, if (compact)
            ResearchArea(area.left, area.top, area.right, area.bottom - 15) else view, session, teaching && !assessment)
        if (guidedWork("block") && session.target != null) {
            val point = viewport.screenPoint(session.target)
            val hit = viewport.componentBounds(session.target)
            if (point != null && hit != null) actions += Action("work_component", hit, text("step.block"), true) {
                viewport.press(point.x, point.y, 0)
                viewport.release(point.x, point.y, 0, false)?.let(::observeSelection)
            }
        }
    }

    private fun locateFault(structure: StellarTrainingStructure, fault: BlockPos) {
        viewport.focusFault(structure, fault)
        viewport.resetCamera()
        workView = WorkView.LOCAL
        viewport.transition(motion().nowMs())
        locate = true
        dirty = true
    }

    private fun editHistory(sim: StellarTrainingSession, redo: Boolean) {
        if (constructionCourse && demo == null && !recorded && engine?.mode != StellarTrainingMode.FREE &&
            !guidedWork(if (redo) "redo" else "undo")) {
            feedback = text("placement_step")
            return
        }
        val before = snapshot() ?: return
        val changed = if (redo) sim.redo() else sim.undo()
        if (!changed) {
            feedback = text("verification_pending")
            return
        }
        if (constructionCourse && before.expected != null) {
            val expected = if (redo) before.expected.copy(tier = before.expected.tier + 1) else before.expected
            if (snapshot()?.current == expected) observe(if (redo) Type.REDO else Type.UNDO, "work_history")
        }
    }

    private fun drawPalette(g: GuiGraphics, structure: StellarTrainingStructure, area: ResearchArea,
                            session: StellarTrainingSnapshot, narrow: Boolean) {
        val x = area.left.toInt() + 2
        val top = area.top.toInt() + 2
        val right = area.right.toInt() - 2
        val bottom = area.bottom.toInt() - 2
        val w = right - x
        if (bottom - top < 34) return
        g.fill(x, top, right, bottom, 0xff172b3c.toInt())
        line(g, text("tool_search", paletteQuery), x + 5, top + 5, w - 10, CYAN)
        val candidates = if (narrow && session.task?.id == "type") {
            listOfNotNull(session.current?.symbol, session.expected?.symbol, session.tool.symbol).distinct()
        } else (recentParts + PALETTE).distinct()
        val matches = candidates.filter { structure.componentName(it).string.contains(paletteQuery, ignoreCase = true) ||
            it.toString().equals(paletteQuery, true) }
        val columns = if (w >= 225) 2 else 1
        val cell = w / columns
        val visible = ((bottom - top - 16) / 27).coerceAtLeast(1) * columns
        val primary = if (narrow && (session.task?.id == "type" || demo != null)) matches.indexOf(session.expected?.symbol) else -1
        paletteOverflow = ((matches.size - visible + columns - 1) / columns).coerceAtLeast(0) * 27
        val offset = if (primary >= visible) primary / columns * columns
            else (paletteScroll.coerceAtMost(paletteOverflow) / 27) * columns
        for ((index, symbol) in matches.drop(offset).take(visible).withIndex()) {
            val xx = x + index % columns * cell
            val yy = top + 16 + index / columns * 27
            val part = StellarTrainingStructure.Part(symbol, tier)
            val name = structure.componentName(symbol)
            val id = "part_" + symbol
            val bounds = ResearchArea((xx + 1).toDouble(), yy.toDouble(), (xx + cell - 1).toDouble(), (yy + 25).toDouble())
            val hovered = bounds.contains(mx.toDouble(), my.toDouble())
            g.fill(xx + 1, yy, xx + cell - 1, yy + 25, if (symbol == session.tool.symbol || hovered)
                0xff2b495a.toInt() else 0xff1d3549.toInt())
            if (focus == id) g.renderOutline(xx + 1, yy, cell - 2, 25, CYAN)
            g.renderItem(viewport.materials.stack(part), xx + 3, yy + 4)
            paragraph(g, name, xx + 23, yy + 2, cell - 25, BRIGHT, 2)
            if (hovered)
                tooltip = if (narrow && symbol == session.expected?.symbol) text("tool_compatible", name) else name
            actions += Action(id, bounds, name, true) {
                selectTool(symbol)
                closePalette()
                if (symbol == snapshot()?.expected?.symbol) observe(Type.SELECT, "work_type")
                else if (guidedWork("type")) feedback = text("placement_type")
            }
        }
    }

    private fun closePalette() {
        paletteOpen = false
        paletteQuery = ""
        paletteScroll = 0
        focus = "palette"
    }

    private fun browseRegion(amount: Int) {
        if (page !in BUILD_PAGES || demo != null || paused) return
        viewport.moveRegion(amount)
        workView = WorkView.LOCAL
        viewport.transition(motion().nowMs())
        dirty = true
    }

    private fun part(structure: StellarTrainingStructure, symbol: Char, tier: Int): Component =
        Component.empty().append(structure.componentName(symbol)).append(" · ").append(text("tier", tier))

    private fun installParts(sim: StellarTrainingSession, positions: Collection<BlockPos>): Boolean {
        val state = snapshot() ?: return false
        val upgrade = demo?.playback?.cue == "upgrade_part" || guidedWork("upgrade")
        val error = if (demo != null || constructionCourse && !recorded && engine?.mode != StellarTrainingMode.FREE) {
            when {
                demo == null && !guidedWork("place") && !guidedWork("upgrade") -> "placement_step"
                positions.size != 1 || positions.single() != state.target -> "placement_target"
                else -> state.placementIssue(upgrade)
            }
        } else if (positions.isNotEmpty() && positions.all { sim.structure.actual(it) == state.tool }) "placement_same" else null
        if (error != null) {
            feedback = text(error)
            if (demo == null) engine?.reject(error)
            dirty = true
            return false
        }
        if (!sim.replace(positions, state.tool.symbol, state.tool.tier)) {
            feedback = text("placement_rejected", sim.materialsRemaining)
            if (demo == null) engine?.reject("placement")
            dirty = true
            return false
        }
        if (constructionCourse) observe(Type.BLOCK_REPLACED, if (upgrade) "work_upgrade" else "work_install")
        placedAt = positions.singleOrNull()
        placementStarted = motion().nowMs()
        play(StarLifterTerminalSounds.TREE_SUBMIT)
        return true
    }

    private fun model(g: GuiGraphics, area: ResearchArea, sim: StellarTrainingSession? = null, chapter: StellarTrainingLesson? = lesson) {
        if (area.width < 20 || area.height < 20) return
        val elapsed = (motion().nowMs() - startedAt).coerceAtLeast(0)
        val tick = if (reduced || paused) 0.0 else elapsed / 50.0
        val scan = if (page == Page.WELCOME && !reduced) (elapsed / 560f).coerceAtMost(1f) else 1f
        val state = if (sim?.working == true || page == Page.WELCOME && chapter?.animation == "harvest")
            StarLifterVisualState(StarLifterVisualState.Mode.RUNNING, 0, false)
            else StarLifterVisualState.IDLE
        val w = area.width.toFloat()
        val h = area.height.toFloat()
        val animation = chapter?.animation
        val engineering = animation in setOf("installation", "diagnosis", "certification", "promotion")
        val ring = if (page in BUILD_PAGES) viewport.ring.takeIf { workView == WorkView.RING && it < 4 } ?: -1
            else if (engineering) previewRing(chapter) else -1
        val view = StarLifterTerminalPreview.View(previewYaw, .23f, previewZoom, 0f, 0f, 0f, tick,
            ring, page in BUILD_PAGES && workView == WorkView.RING && ring >= 0, if (page == Page.STAR || animation == "harvest") .55f else 0f,
            if (animation == "telemetry") .7f else 0f, ShanhaiUiClientConfig.StarLifterMotion.current(),
            state, tick, tick, StarLifterTerminalPreview.fitSpan(w / h, 0f), 1f, 1f, scan, .78f,
            if (engineering) 1f else 0f, scan, if (engineering) .75f else 0f, 0f, null, 1)
        g.fill(area.left.toInt(), area.top.toInt(), area.right.toInt(), area.bottom.toInt(), 0xff0d1723.toInt())
        StarLifterTerminalPreview.drawArchive(g, area.left.toFloat(), area.top.toFloat(), w, h, view, -1f, -1f)
        previewBounds = area
        if (engineering && area.height > 35 && (animation != "installation" || sim != null)) {
            val sweep = if (!reduced && page == Page.WELCOME) (elapsed % 2350) / 2350f else scan
            val y = (area.top + (area.height - 4) * sweep).toInt()
            g.fill(area.left.toInt() + 2, y, area.right.toInt() - 2, y + 1, 0x8954b9cd.toInt())
        }
        if (page == Page.WELCOME && animation == "telemetry") {
            val flow = ResearchArea(area.left + 4, area.bottom - 22, area.right - 4, area.bottom - 2)
            StellarResearchVectors.flow(g, area, flow, if (reduced) 0.0 else (elapsed % 2400) / 1000.0, !reduced)
        }
        models = true
    }

    private fun previewRing(chapter: StellarTrainingLesson?): Int =
        if (page in BUILD_PAGES) viewport.ring.coerceAtMost(3) else when (chapter?.animation) {
            "installation" -> 0
            "diagnosis" -> 1
            "certification" -> 2
            "promotion" -> 3
            else -> -1
        }

    private fun button(g: GuiGraphics, id: String, x: Int, y: Int, w: Int, title: Component = text(id),
                       enabled: Boolean = true, marked: Boolean = false, size: Int = 14, quiet: Boolean = false,
                       invoke: () -> Unit) {
        if (w < 5 || y < 0 || y + size > height) return
        val bounds = ResearchArea(x.toDouble(), y.toDouble(), (x + w).toDouble(), (y + size).toDouble())
        val action = Action(id, bounds, title, enabled, !quiet, invoke)
        val hover = action.contains(mx.toDouble(), my.toDouble())
        val interactive = allowed(action)
        val focused = focus == id
        val down = pressed == id && hover
        val visual = controls.state(interactive, marked, hover, focused, down, StellarResearchControls.State.IDLE)
        val inset = controls.draw(g, id, x, y, w, size, visual, focused, down, marked, null, quiet)
        if (quiet && marked) g.fill(x + 1, y + size - 2, x + w - 1, y + size - 1, CYAN)
        val labelWidth = w - inset - 2
        line(g, title, x + inset, y + (size - 8) / 2, labelWidth, if (interactive) BRIGHT else MUTED)
        if (hover && mc.font.width(title) > labelWidth) tooltip = title
        actions += action
    }

    private fun line(g: GuiGraphics, label: Component, x: Int, y: Int, w: Int, color: Int) {
        if (w < 3) return
        val font = mc.font
        val visual = net.minecraft.locale.Language.getInstance().getVisualOrder(font.substrByWidth(label, w))
        g.drawString(font, visual, x, y, color, false)
    }

    private fun paragraph(g: GuiGraphics, label: Component, x: Int, y: Int, w: Int, color: Int, rows: Int): Int {
        if (w < 3) return 0
        val lines = mc.font.split(label, w).take(rows)
        lines.forEachIndexed { index, line -> g.drawString(mc.font, line, x, y + index * 10, color, false) }
        return lines.size * 10
    }

    private fun allowed(action: Action): Boolean {
        if (!action.enabled) return false
        val id = action.id
        if (demo != null) return id in DEMO_CONTROLS
        if (paletteOpen) return id == "palette" || id.startsWith("part_")
        val goal = cue() ?: return true
        if (!strongFocus() || id in SAFETY_CONTROLS) return true
        if (constructionCourse && (id in BENCH_IDS || id in PRACTICAL_CONTROLS ||
                id.startsWith("ring_") || id in REGION_CONTROLS || id.startsWith("part_") || id.startsWith("tier_")))
            return id in benchTargets(goal)
        return id in benchTargets(goal) || id !in PRACTICAL_CONTROLS
    }

    private fun hit(x: Double, y: Double) = actions.lastOrNull {
        it.id != "work_component" && allowed(it) && it.contains(x, y)
    }

    fun press(x: Double, y: Double, button: Int) {
        if (page == Page.TREE && demo == null) { graph?.press(x, y, button); return }
        if (button == 0 && demo != null && timeline?.contains(x, y) == true) {
            demo?.playback?.playing = false
            timelineDrag = timelineNode(x)
            return
        }
        if (button == 0 && page in BENCH_PAGES && !paletteOpen && objectiveGrip?.contains(x, y) == true) {
            val bottom = width < 305 && height >= 210
            objectiveResize = ObjectiveResize(bottom, if (bottom) objectiveHeight else objectiveWidth)
            return
        }
        if (button == 0) hit(x, y)?.let { pressed = it.id; focus = it.id; return }
        if (paletteOpen) return
        if (button == 0 && demo == null && previewBounds?.contains(x, y) == true) {
            previewDragging = true
            return
        }
        if (page in BUILD_PAGES && demo == null && !paused && workView in listOf(WorkView.LOCAL, WorkView.COMPONENT))
            viewport.press(x, y, button)
    }

    fun drag(x: Double, y: Double, button: Int, dx: Double, dy: Double) {
        if (button == 0) objectiveResize?.let {
            if (it.bottom) {
                val bottom = (height - 38).coerceAtLeast(64)
                objectiveHeight = ((bottom - y) / (bottom - 51)).coerceIn(.20, .62)
            } else objectiveWidth = ((width - 8 - x) / width).coerceIn(.23, .55)
            return
        }
        if (timelineDrag != null && button == 0) { timelineDrag = timelineNode(x); return }
        if (page == Page.TREE && demo == null) graph?.drag(x, y, button, dx, dy)
        else if (previewDragging && button == 0) previewYaw += dx.toFloat() * .018f
        else if (pressed?.startsWith("part_") == true && button == 0 && demo == null && !paused &&
            actions.none { it.id == pressed && it.area.contains(x, y) }) {
            val symbol = requireNotNull(pressed).last()
            selectTool(symbol)
            closePalette()
            draggingPart = true
        }
        else if (page in BUILD_PAGES && pressed == null && demo == null && !paused) {
            viewport.drag(button, dx, dy)
            dirty = true
        }
    }

    fun release(x: Double, y: Double, button: Int) {
        if (button == 0 && objectiveResize != null) {
            finishObjectiveResize(cancel = false)
            return
        }
        if (timelineDrag != null && button == 0) {
            timelineDrag = null
            seekReplay(timelineNode(x))
            return
        }
        if (page == Page.TREE && demo == null) { graph?.release(x, y, button); return }
        if (button == 0 && previewDragging) {
            previewDragging = false
            return
        }
        if (button == 0 && draggingPart) {
            draggingPart = false
            pressed = null
            if (!paused) viewport.positionAt(x, y)?.let { pos -> active?.let { installParts(it, listOf(pos)) } }
            return
        }
        if (button == 0 && pressed != null) {
            val previous = pressed
            pressed = null
            hit(x, y)?.takeIf { it.id == previous }?.let(::activate)
            return
        }
        if (page in BUILD_PAGES && demo == null && !paused) {
            viewport.release(x, y, button, net.minecraft.client.gui.screens.Screen.hasShiftDown())?.let(::observeSelection)
        }
    }

    private fun observeSelection(pos: BlockPos) {
        observe(Type.SELECT, "voxel_" + pos.asLong())
        observe(Type.INSPECT, "component")
        if (guidedWork("block")) {
            if (snapshot()?.selectedTarget == true) observe(Type.SELECT, "work_component")
            else feedback = text("placement_target")
        }
        play(StarLifterTerminalSounds.TREE_SELECT)
    }

    fun scroll(x: Double, y: Double, delta: Double) {
        when {
            page == Page.TREE && demo == null -> graph?.scroll(x, y, delta)
            paletteOpen -> paletteScroll = (paletteScroll - (delta * 27).toInt()).coerceIn(0, paletteOverflow)
            objectiveBounds?.contains(x, y) == true ->
                scroll = (scroll - (delta * 27).toInt()).coerceIn(0, overflow)
            previewBounds?.contains(x, y) == true && demo == null ->
                previewZoom = (previewZoom + delta.toFloat() * .09f).coerceIn(.5f, 1.8f)
            page in BUILD_PAGES && net.minecraft.client.gui.screens.Screen.hasShiftDown() && delta != 0.0 ->
                browseRegion(if (delta > 0) -1 else 1)
            page in BUILD_PAGES && demo == null && !paused && viewport.wheel(x, y, delta) -> dirty = true
            else -> scroll = (scroll - (delta * 27).toInt()).coerceIn(0, overflow)
        }
    }

    fun key(key: Int, scan: Int, modifiers: Int) {
        if (page == Page.TREE && demo == null) {
            when (key) {
                GLFW.GLFW_KEY_F6 -> graphPause()
                GLFW.GLFW_KEY_F7 -> graphHint()
                GLFW.GLFW_KEY_F8 -> if (graphCanDemo()) graphDemo()
                else -> graph?.key(key, scan, modifiers)
            }
            return
        }
        when (key) {
            GLFW.GLFW_KEY_ESCAPE -> when {
                objectiveResize != null -> finishObjectiveResize(cancel = true)
                demo != null -> cancelDemo()
                draggingPart -> { draggingPart = false; pressed = null }
                paletteOpen -> closePalette()
                viewport.cancel() -> Unit
                confirmReset -> confirmReset = false
                page == Page.READING -> go(readingReturn)
                page != Page.WELCOME -> { save(); go(Page.WELCOME) }
                else -> official()
            }
            GLFW.GLFW_KEY_TAB -> {
                val enabled = actions.filter(::allowed)
                if (enabled.isEmpty()) return
                val it = enabled.indexOfFirst { it.id == focus }
                val backwards = modifiers and GLFW.GLFW_MOD_SHIFT != 0
                val next = if (it < 0) if (backwards) enabled.lastIndex else 0
                else Math.floorMod(it + if (backwards) -1 else 1, enabled.size)
                focus = enabled[next].id
                mc.narrator.sayNow(enabled[next].text)
            }
            GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_SPACE -> actions.firstOrNull { allowed(it) && it.id == focus }?.let(::activate)
            GLFW.GLFW_KEY_PAGE_UP -> if (paletteOpen) paletteScroll = (paletteScroll - 27).coerceAtLeast(0)
                else if (page in BUILD_PAGES) browseRegion(-1) else scroll = (scroll - 48).coerceAtLeast(0)
            GLFW.GLFW_KEY_PAGE_DOWN -> if (paletteOpen) paletteScroll = (paletteScroll + 27).coerceAtMost(paletteOverflow)
                else if (page in BUILD_PAGES) browseRegion(1) else scroll = (scroll + 48).coerceAtMost(overflow)
            GLFW.GLFW_KEY_BACKSPACE -> if (paletteOpen) { paletteQuery = paletteQuery.dropLast(1); paletteScroll = 0 }
            GLFW.GLFW_KEY_Z -> if (page in BUILD_PAGES && demo == null && !paused && modifiers and GLFW.GLFW_MOD_CONTROL != 0) {
                val id = if (modifiers and GLFW.GLFW_MOD_SHIFT != 0) "redo" else "undo"
                actions.firstOrNull { it.id == id && allowed(it) }?.let(::activate)
            }
        }
    }

    private fun activate(action: Action) {
        play(StarLifterTerminalSounds.TREE_SELECT)
        action.invoke()
    }

    fun typed(code: Char, modifiers: Int) {
        if (paletteOpen && !code.isISOControl() && paletteQuery.length < 32) {
            paletteQuery += code
            paletteScroll = 0
        } else if (page == Page.TREE && demo == null) graph?.typed(code, modifiers)
    }

    companion object {
        private val BUILD_PAGES = listOf(Page.CONSTRUCTION, Page.DIAGNOSTICS)
        private val BENCH_PAGES = listOf(Page.TERMINAL, Page.STAR, Page.TREE) + BUILD_PAGES
        private val PALETTE = StellarTrainingStructure.symbols.filter { it != '~' }.sorted()
        private val BENCH_IDS = BENCH_PAGES.map { it.name.lowercase(Locale.ROOT) }.toSet()
        private val REGION_CONTROLS = setOf("fixtures", "work_region", "region_previous", "region", "region_next", "focus_all")
        private val DEMO_CONTROLS = setOf("pause", "unpause", "demo_previous", "demo_step", "demo_speed",
            "demo_current", "demo_replay", "dismiss")
        private val STRUCTURE_CUES = setOf("work_ring", "work_region", "find_fault", "select_fault", "select_type",
            "select_tier", "upgrade_tier", "install", "upgrade_part", "undo", "redo", "scan")
        private val SAFETY_CONTROLS = setOf("stop_work")
        private val TELEMETRY_GOALS = setOf(Type.SELF_TEST, Type.START, Type.STOP, Type.HARVEST, Type.PARALLEL_CHANGED)
        private val PRACTICAL_CONTROLS = setOf("inspect", "efficiency", "start_work", "slower", "faster", "parallel",
            "install", "remove", "scan", "find_fault", "energy", "resonance", "certify", "undo", "redo", "tier", "palette",
            "inspect_component", "compare_component", "verify_install", "verify_engineering")
        private const val BRIGHT = 0xfff1f2ee.toInt()
        private const val MUTED = 0xff9eb4c7.toInt()
        private const val GOLD = 0xffdfbb82.toInt()
        private const val CYAN = 0xff8cd5e2.toInt()
        private const val SUCCESS = 0xff92d2af.toInt()
        private const val ALERT = 0xffebb481.toInt()
        private fun bounds(w: Int, h: Int) = ResearchArea(0.0, 0.0, w.toDouble(), h.toDouble())
        fun responseText(key: String): Component = when (key) {
            "action.pending" -> StellarTrainingNarrative.phase(StellarTrainingEngine.Phase.VALIDATING)
            "action.applied" -> text("operation_received")
            "action.rejected", "changed", "startup", "placement", "other" -> text("error." + key.substringAfterLast('.'))
            else -> if (key.startsWith("action.")) Component.translatable(StarLifterTerminal.TEXT + key) else text("blocked")
        }
        fun text(key: String, vararg args: Any): Component =
            Component.translatable(StarLifterTerminal.TEXT + "training." + key, *args)
    }
}

