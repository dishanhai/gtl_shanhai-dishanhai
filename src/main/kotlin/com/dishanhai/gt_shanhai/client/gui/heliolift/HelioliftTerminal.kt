package com.dishanhai.gt_shanhai.client.gui.heliolift

import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftCanvas.Kind
import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftLens.View
import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftProductionReadout.Action
import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftProductionReadout.JobKey
import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftProductionReadout.Jump
import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftProductionReadout.Section
import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftStatusSession.State
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftAnchorEntity
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftPlanService.View as MachineView
import com.dishanhai.gt_shanhai.network.HelioliftPlanNetwork
import com.dishanhai.gt_shanhai.network.HelioliftStatusNetwork
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftStatus.Detail
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftStatus.PortState
import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftSurvey.Status
import com.dishanhai.gt_shanhai.client.gui.heliolift.StationPage.*
import com.dishanhai.gt_shanhai.client.gui.millennium.drawResearchDust
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalFeedback
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalTypography
import com.dishanhai.gt_shanhai.client.renderer.preview.StellarSceneGlass
import com.dishanhai.gt_shanhai.client.gui.tooltip.HelioliftTooltip
import com.dishanhai.gt_shanhai.client.loading.BrandLoading
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftBlocks
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftControllerMachine
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftPart
import com.dishanhai.sh_better_ui.client.api.ShBetterUiApi
import com.dishanhai.sh_better_ui.client.gui.scaled.InterruptibleAnimation
import com.dishanhai.sh_better_ui.client.gui.scaled.Spring
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences
import net.minecraft.Util
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.ComponentPath
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.AbstractButton
import net.minecraft.client.gui.narration.NarratedElementType
import net.minecraft.client.gui.narration.NarrationElementOutput
import net.minecraft.client.gui.navigation.FocusNavigationEvent
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.multiplayer.ClientLevel
import net.minecraft.core.BlockPos
import net.minecraft.network.chat.Component
import net.minecraft.world.item.ItemStack
import org.lwjgl.glfw.GLFW.*
import kotlin.math.roundToInt

private fun preferences() = UiPreferences.configured().withTheme(ShBetterUiApi.themes().global())

/** Survey, read-only production observation and a separate owner-authorized industrial workbench. */
internal class HelioliftTerminal private constructor(
    private val world: ClientLevel, private val origin: BlockPos, material: String,
    private val site: HelioliftSurvey.Site?, private val controller: HelioliftControllerMachine? = null
) : Screen(label("title")) {
    companion object {
        @JvmStatic fun open(target: BlockPos) {
            val client = Minecraft.getInstance()
            val level = client.level ?: return
            val part = level.getBlockState(target).block as? HelioliftPart ?: return
            if (!client.isRunning || client.screen != null) return
            val site = HelioliftSurvey.locateForTerminal(level, target)
            if (site != null && site.structure().findBuild(target.subtract(site.center())) >= site.layout().size()) {
                val host = site.center().offset(site.layout().controller())
                val chunk = level.chunkSource.getChunkNow(host.x shr 4, host.z shr 4)
                val machine = HelioliftControllerMachine.loaded(chunk, host, site.layout())
                if (machine != null && client.player?.let { host.distToCenterSqr(it.x, it.y, it.z) <= 64.0 } == true
                    && openController(host, machine)) return
            }
            client.setScreen(HelioliftTerminal(level, target.immutable(), part.material(), site))
        }

        @JvmStatic fun openController(target: BlockPos, machine: HelioliftControllerMachine): Boolean {
            val client = Minecraft.getInstance()
            val level = client.level ?: return false
            if (!client.isRunning || client.screen != null) return false
            val site = HelioliftSurvey.controllerSite(level, target, machine) ?: return false
            client.setScreen(HelioliftTerminal(level, target.immutable(),
                site.layout().material(site.layout().anchorIndex()), site, machine))
            return true
        }
    }

    private val art = HelioliftArt()
    private val glass = StellarSceneGlass()
    private val opening = HelioliftOpening(preferences().reducedMotion() || BrandLoading.reducedMotion())
    private var slim = false
    private var actions = 0
    private var pin: HelioliftCanvas.Pin? = null
    private var pinnedChannel = -1
    private var beamHover = -1
    private var hoverX = 0
    private var hoverY = 0
    private var pressedBeam = -1
    private var grabX = 0.0
    private var grabY = 0.0
    private var camera = HelioliftCamera()
    private var savedCamera: HelioliftCamera? = null
    private var savedOrbit = false
    private var preview: View? = null
    private var previewStar = ReferenceStar.O
    private var viewBarUntil = 0L
    private var keyboardBar = false
    private var viewStarted = Util.getMillis()
    private val opened = viewStarted
    private var letters = TerminalTypography.forChaos()
    private val installed = site?.layout()?.tier()
    private var reading = site?.let { HelioliftSurvey.read(world, it) }
    private var scan = site?.let { HelioliftSurvey.Scan(it) }
    private var page = if (site == null) PLAN else SITE
    private val stationPlan = site?.structure()?.universal() ?: (HelioliftTooltip.count(material, Tier.O) > 0)
    private var bays = site?.structure()?.let { it.universal() && it == HelioliftLayout.expanded() } == true
    private var plan = installed ?: if (stationPlan) Tier.O else Tier.entries.first { HelioliftTooltip.count(material, it) > 0 }
    private var star = ReferenceStar.representative(plan)
    private var part = material
    private var locating = false
    private var channel = reading?.let { firstDiagnostic(it.channels()) } ?: 0
    private var channelChosen = false
    private var desk = HelioliftDesk(480, 270)
    private val picker = HelioliftSkyPicker(HelioliftSkyPreferences.load())
    private val skyMotion = HelioliftSkyMotion()
    private var lastTree: HelioliftTreeSky? = null
    private var lastTreeStill = false
    private var lastTreeContrast = false
    private var skyLayout = SkyPickerLayout(desk)
    private var skySavedUntil = 0
    private var pendingStyleFocus = false
    private val feedback = TerminalFeedback()
    private val drawer = InterruptibleAnimation(Spring.PANEL, 1f)
    private var inspecting = true
    private var tickAge = 0
    private var sampledLocal = 0
    private var scroll = 0
    private var limit = 0
    private var pendingPage = 0
    private var orbit = !preferences().reducedMotion()
    private var resumeOnCancel = false
    private var cancelHeld = false
    private var toggleHeld = -1
    private var hasModel = true
    private var frame: HelioliftCanvas? = null
    private var spoken: Component = label("title")
    private val materials = mutableMapOf<HelioliftLayout, List<String>>()
    private val samples = mutableMapOf<String, ItemStack>()
    private val actual get() = page == SITE || page == PATHS
    private val tier get() = if (actual) installed ?: plan else if (page == STARS) star.tier else plan
    private val blueprint: HelioliftLayout get() = when {
        actual -> scan?.structure() ?: site?.structure() ?: HelioliftLayout.of(tier)
        page == PLAN && stationPlan -> if (bays) HelioliftLayout.expanded() else HelioliftLayout.unified()
        else -> HelioliftLayout.of(tier)
    }
    private val scanning get() = scan?.complete() == false
    private val originPlayer = Minecraft.getInstance().player
    private val originWire = Minecraft.getInstance().connection?.connection
    private var anchorToken = site?.anchor()?.let(::anchorAt)
    private val panel = HelioliftProductionReadout()
    private var serverView = false
    private var session: HelioliftStatusSession? = null
    private var machineReader: HelioliftPlanSession? = null
    private var industrial: MachineView? = null
    private var planner: HelioliftPlanner? = null
    private var firstLine = 0
    private var lineLimit = 0
    private var reveal: Action? = null
    private var held: Held? = null
    private var announce = false
    private var disclosed = false
    private var released = false
    private val rowKeys = mutableListOf<Key>()
    private val showing get() = planner == null && serverView && actual && inspecting && !picker.editing && preview == null
    private val fresh get() = showing && (session?.state == State.FRESH || industrial != null)
    private val sourceName get() = production(if (serverView) "source.local" else "source.production")

    private fun anchorAt(pos: BlockPos) =
        world.chunkSource.getChunkNow(pos.x shr 4, pos.z shr 4)?.blockEntities?.get(pos) as? HelioliftAnchorEntity

    /** Recheck the two clicked/anchoring cells without loading a chunk or rescanning the structure. */
    private fun eligible() = showing && attached()

    private fun attached(): Boolean {
        val client = Minecraft.getInstance()
        val player = client.player ?: return false
        if (released || !client.isRunning || client.screen !== this || client.level !== world || player !== originPlayer ||
            client.connection?.connection !== originWire || !player.isAlive || player.isSpectator ||
            origin.distToCenterSqr(player.x, player.y, player.z) > 144.0 || site == null) return false
        val token = anchorToken
        if (token == null) {
            // A short client view can reach the east host before it can see the pole. controllerSite
            // verifies the exact holder and server formation, then defers to a loaded pole permanently.
            if (controller?.unified() != true || HelioliftSurvey.controllerSite(world, origin, controller) != site)
                return false
            anchorToken = anchorAt(site.anchor())
            return true
        }
        if (token.isRemoved || token.level !== world || token.layout() !== site.layout() ||
            token !== anchorAt(site.anchor()) || world.getBlockState(site.anchor()) !== token.blockState) return false
        val chunk = world.chunkSource.getChunkNow(origin.x shr 4, origin.z shr 4) ?: return false
        if (controller != null) return HelioliftControllerMachine.loaded(chunk, origin, site.layout()) === controller
        val index = site.structure().findBuild(origin.subtract(site.center()))
        return index >= 0 && chunk.getBlockState(origin) === HelioliftBlocks.state(site.structure(), index)
    }

    private fun inControlRange(): Boolean {
        val player = originPlayer ?: return false
        val anchor = site?.anchor() ?: return false
        return anchor.distToCenterSqr(player.x, player.y, player.z) <= 64.0 ||
            controller != null && origin.distToCenterSqr(player.x, player.y, player.z) <= 64.0
    }

    private fun controlAttached() = attached() && inControlRange()

    private fun startSession() {
        if (!showing || site == null || session != null) return
        session = HelioliftStatusSession(originWire, origin, world.dimension().location(), site,
            ::eligible, ::onSnapshot)
        checkReadings()
        announce = true
    }

    /** P never submits controls. D1 is authoritative for classic production, including its restrictions. */
    private fun checkReadings(poll: Boolean = false) {
        val observer = session ?: return
        observer.check(poll)
        if (machineReader == null && poll && observer.canQueryMachine && eligible() && site != null &&
            inControlRange() && HelioliftPlanNetwork.extended(originWire)) {
            val reader = HelioliftPlanSession(site.anchor(), site.layout().tier(),
                { session === observer && showing && controlAttached() && HelioliftStatusNetwork.supported(originWire) },
                HelioliftPlanSession.Channel(originWire, world.dimension().location())) { _, view ->
                onMachineSnapshot(observer, view)
            }
            machineReader = reader
            reader.withdrawn = {
                clearProduction()
                announce = showing
            }
        }
        machineReader?.check(poll)
    }

    private fun onMachineSnapshot(observer: HelioliftStatusSession, view: MachineView) {
        if (session !== observer || !observer.acceptMachine(view)) {
            machineReader?.close()
            return
        }
        val previous = industrial
        if (view.selected() < 0 || view.machine()?.industrial() == null) {
            // A confirmed return to classic needs its own D1 frame. No fallback loop on denial.
            machineReader?.close()
            if (previous != null) {
                endSession()
                startSession()
            }
            return
        }
        if (previous == null || previous.revision() != view.revision() || previous.selected() != view.selected() ||
            previous.machine()?.connection() != view.machine()?.connection()) {
            clearProduction()
            announce = true
        } else if (previous.mode() != view.mode() || previous.limit() != view.limit() ||
            previous.machine()?.industrial()?.step()?.condition() != view.machine()?.industrial()?.step()?.condition()) {
            announce = true
        }
        industrial = view
        disclosed = true
    }

    private fun endSession() {
        val previous = session
        session = null
        machineReader?.close()
        machineReader = null
        previous?.close()
        announce = false
    }

    private fun onSnapshot(detail: Detail?) {
        if (detail == null) {
            clearProduction()
            announce = showing
        } else {
            if (!disclosed || session?.statusChanged == true) announce = true
            disclosed = true
            // A job can disappear or be replaced between mouse down and up.
            for (key in rowKeys) {
                val job = key.target?.action as? JobKey ?: continue
                if (detail.jobs()[HelioliftProductionReadout.slot(job.beam, job.rank, detail.calibration().beams())]
                        .jobNumber() != job.number) {
                    if (held?.key === key) held = null
                    if (focused === key) focusKey(Kind.SOURCE)
                    key.hideRow()
                }
            }
        }
    }

    private fun clearProduction() {
        industrial = null
        if (disclosed) Minecraft.getInstance().narrator.clear()
        disclosed = false
        held = null
        reveal = null
        firstLine = 0
        lineLimit = 0
        pendingPage = 0
        panel.reset(keepSection = true)
        pin = null
        pinnedChannel = -1
        beamHover = -1
        pressedBeam = -1
        frame?.hover = null
        spoken = label("title")
        // TerminalTypography owns a small window-local cache of shaped text.
        letters = TerminalTypography.forChaos()
        val current = (focused as? Key)?.kind
        if (current == Kind.ROW || current == Kind.SECTION) focusKey(Kind.SOURCE)
        for (key in rowKeys) key.hideRow()
        for (key in children()) if (key is Key && key.kind == Kind.SECTION) {
            key.active = false
            key.visible = false
        }
    }

    private fun toggleSource() {
        if (!actual || picker.editing) return
        val next = !serverView
        if (!next) endSession()
        serverView = next
        panel.select(if (page == PATHS) Section.PATH else Section.WORK)
        if (!inspecting) expand(true)
        startSession()
        refreshKeys(preferences().reducedMotion())
        focusKey(Kind.SOURCE)
        announce = true
    }

    private fun openPlanner() {
        if (!actual || picker.editing || preview != null || planner != null || site == null) return
        cancelDrag()
        endSession()
        planner = HelioliftPlanner(site.anchor(), site.layout().tier(), world.dimension().location(),
            originWire, ::controlAttached, site.structure().universal(), { triggerImmediateNarration(false) }, {
                Minecraft.getInstance().narrator.clear()
                letters = TerminalTypography.forChaos()
                spoken = label("title")
                frame?.hover = null
                held = null
            }) {
            planner?.close()
            planner = null
            reading = HelioliftSurvey.read(world, site)
            sampledLocal = tickAge
            rebuildWidgets()
            startSession()
            focusKey(Kind.INDUSTRIAL)
        }
        rebuildWidgets()
    }

    private fun section(next: Section) {
        if (!fresh) return
        panel.select(next)
        firstLine = 0
        lineLimit = 0
        reveal = null
        held = null
        for (key in rowKeys) key.hideRow()
        if ((focused as? Key)?.kind == Kind.ROW) focusKey(Kind.SOURCE)
        announce = true
    }

    private fun inspect(action: Action) {
        if (!fresh) return
        if (action is Jump) {
            action.beam?.let { selectChannel(it) }
            section(action.section)
            panel.activate(action)
            if (action.beam != null) refocus(Kind.CHANNEL)
        } else {
            panel.activate(action)
            reveal = action
        }
        announce = true
    }

    private fun parts() = materials.getOrPut(blueprint) {
        val layout = blueprint
        val ids = linkedSetOf<String>()
        repeat(if (layout.universal()) layout.buildSize() else layout.size()) { ids += layout.material(it) }
        ids.sortedBy(HelioliftMesh::id)
    }

    private val showRack get() = page == PLAN && desk.hasRack && !picker.editing && preview == null &&
        parts().size in 1..16

    private fun sample(id: String) = samples.getOrPut(id) { ItemStack(HelioliftBlocks.get(id)) }

    private fun selectPart(index: Int) {
        if (page != PLAN || picker.editing || preview != null) return
        val id = parts().getOrNull(index) ?: return
        held = null
        part = id
        scroll = 0
        pendingPage = 0
        if (!inspecting) expand(true)
        if ((focused as? Key)?.kind == Kind.PART) refocus(Kind.PART)
        announce = true
    }

    override fun isPauseScreen() = false
    override fun getNarrationMessage(): Component {
        if (opening.active) return opening.narration()
        planner?.let { return it.narration() }
        checkReadings()
        return spoken
    }

    override fun removed() {
        releaseResources()
        super.removed()
    }

    // Forge closes themes in GameShuttingDownEvent, before the last runTick draws its screen.
    private fun stopped(client: Minecraft): Boolean {
        if (!client.isRunning) releaseResources()
        return released
    }

    private fun releaseResources() {
        if (released) return
        released = true
        planner?.close()
        planner = null
        endSession()
        serverView = false
        held = null
        cancelDrag()
        picker.cancel()
        drawer.close()
        feedback.close()
        glass.close()
        art.close()
    }

    override fun tick() {
        val client = Minecraft.getInstance()
        if (stopped(client)) return
        val player = client.player
        if (client.level !== world || player == null || !player.isAlive ||
            player.distanceToSqr(origin.x + .5, origin.y + .5, origin.z + .5) > 144.0) {
            onClose()
            return
        }
        val focusedWindow = client.isWindowActive && client.overlay == null
        if (!focusedWindow) {
            opening.lostFocus()
            held = null
            cancelDrag()
            cancelHeld = false
            toggleHeld = -1
        }
        tickAge++
        planner?.let {
            it.tick(focusedWindow)
            return
        }
        checkReadings(poll = focusedWindow)
        if (site != null) {
            if (tickAge % 4 == 0) {
                reading = HelioliftSurvey.read(world, site)
                sampledLocal = tickAge
            }
            scan?.advance(world, 2048)
        }
        if (hasModel && orbit && !camera.dragging && !preferences().reducedMotion()) camera.turn(.002f, 0f)
    }

    private fun cancelDrag() {
        pressedBeam = -1
        if (camera.dragging) {
            camera.end(true)
            orbit = resumeOnCancel
        }
    }

    private fun expand(open: Boolean) {
        if (!open) endSession()
        cancelDrag()
        val from = (focused as? Key)?.kind
        if (!open && from == Kind.CHANNEL) {
            setFocused(children().firstOrNull { it is Key && it.kind == Kind.TOGGLE })
        }
        inspecting = open
        if (open) startSession()
        val quiet = preferences().reducedMotion()
        val now = Util.getMillis()
        TerminalFeedback.drawer(drawer, inspecting, now, quiet)
        desk.positionInspector(drawer.sample(now, quiet))
        refreshKeys(quiet)
    }

    private fun visit(next: StationPage) {
        if (site == null && (next == SITE || next == PATHS)) return
        if (!inspecting) expand(true)
        if (next == page) {
            refreshKeys(preferences().reducedMotion())
            return
        }
        held = null
        cancelDrag()
        if (next != SITE && next != PATHS) {
            endSession()
            serverView = false
        }
        locating = false
        page = next
        if (serverView) section(if (page == SITE) Section.WORK else Section.PATH)
        if (serverView && !fresh) panel.select(if (page == SITE) Section.WORK else Section.PATH)
        if (page == PLAN) {
            if (stationPlan) {
                plan = Tier.O
                scan?.takeIf { it.bayKnown() }?.let { bays = it.structure() == HelioliftLayout.expanded() }
            }
            if (HelioliftTooltip.count(part, blueprint) == 0) part = parts().first()
        }
        if (page == PATHS && !channelChosen) channel = firstDiagnostic(reading!!.channels())
        scroll = if (page == STARS) desk.reveal(star) else 0
        limit = 0
        feedback.pageChanged(Util.getMillis(), preferences().reducedMotion())
        rebuildWidgets()
    }

    private val locatorLabel get() = label(if (locating) "opticalView" else "locatePart")

    private fun toggleLocator() {
        if (page != PLAN || picker.editing || preview != null || (!hasModel && !locating)) return
        held = null
        cancelDrag()
        locating = !locating
        refreshKeys(preferences().reducedMotion())
        announce = true
    }

    private fun choose(t: Tier) {
        held = null
        if (!inspecting) expand(true)
        if (page == STARS) star = ReferenceStar.representative(t)
        else {
            plan = t
            if (HelioliftTooltip.count(part, t) == 0) part = when (t) {
                Tier.STANDARD -> "amber"
                Tier.AB -> "ice"
                Tier.O -> "violet"
            }
        }
        scroll = if (page == STARS) desk.reveal(star) else 0
        pendingPage = 0
        refreshKeys(preferences().reducedMotion())
        if ((focused as? Key)?.kind == Kind.PART) refocus(Kind.PART)
        announce = true
    }

    private fun cycle(by: Int) {
        when (page) {
            PATHS -> {
                channelChosen = true
                channel = Math.floorMod(channel + by, blueprint.beams().size)
                if (serverView) section(panel.section)
                if ((focused as? Key)?.kind == Kind.CHANNEL) refocus(Kind.CHANNEL)
            }
            PLAN -> return parts().let { selectPart(Math.floorMod(it.indexOf(part) + by, it.size)) }
            STARS -> star = ReferenceStar.entries[Math.floorMod(star.ordinal + by, ReferenceStar.entries.size)]
            else -> return
        }
        scroll = if (page == STARS) desk.reveal(star) else 0
    }

    private fun rescan() {
        if (showing) {
            endSession()
            startSession()
            return
        }
        if (site == null || scanning) return
        scan = HelioliftSurvey.Scan(site)
        refreshKeys(preferences().reducedMotion())
        scroll = 0
    }

    private fun resetView() {
        orbit = false
        camera.reset()
        if (preview != null) viewStarted = Util.getMillis()
    }

    private fun viewTitle(view: View) = label("preview." + view.name.lowercase(), previewStar.name)

    private fun view(view: View) {
        preview = view
        resetView()
        viewBarUntil = viewStarted + 1800L
        spoken = viewTitle(view).append(" · ").append(label("preview.keys"))
        announce = true
    }

    /** Enter a reference model with a separate camera. No stale production rows behind its controls. */
    private fun togglePreview() {
        cancelDrag()
        held = null
        keyboardBar = false
        setFocused(null)
        if (preview != null) {
            preview = null
            camera = checkNotNull(savedCamera)
            savedCamera = null
            orbit = savedOrbit
            spoken = label("title")
            rebuildWidgets()
            startSession()
            setFocused(children().firstOrNull {
                it is Key && it.kind == Kind.TOOL && it.shortcut == GLFW_KEY_V && it.active && it.visible
            })
            announce = true
        } else if (!picker.editing && hasModel) {
            endSession()
            savedCamera = camera
            savedOrbit = orbit
            camera = HelioliftCamera()
            previewStar = if (page == STARS) star else ReferenceStar.O
            view(View.MATCH)
            rebuildWidgets()
        }
    }

    private fun cameraArea(x: Double, y: Double) =
        if (preview != null) x >= 0 && x < width && y >= 0 && y < height &&
            (camera.dragging || !desk.viewBarAt(x, y))
        else desk.cameraArea(x, y)

    private fun zoom(steps: Double) {
        camera.magnify(steps)
        if (preview != null) viewBarUntil = Util.getMillis() + 1100L
    }

    private fun stepViewFocus(backwards: Boolean) {
        val keys = children().filterIsInstance<Key>().filter { it.visible && it.active }
        if (keys.isEmpty()) return
        keyboardBar = true
        val current = keys.indexOfFirst { it === focused }
        val next = when {
            current < 0 -> if (backwards) keys.lastIndex else 0
            backwards -> Math.floorMod(current - 1, keys.size)
            else -> (current + 1) % keys.size
        }
        setFocused(keys[next])
    }

    private fun previewKey(key: Int, mods: Int): Boolean {
        when (key) {
            in GLFW_KEY_1..GLFW_KEY_4 -> {
                toggleHeld = key
                view(View.entries[key - GLFW_KEY_1])
                if (keyboardBar) setFocused(children().firstOrNull { it is Key && it.kind == Kind.VIEW && it.selected() })
            }
            GLFW_KEY_RIGHT, GLFW_KEY_LEFT, GLFW_KEY_UP, GLFW_KEY_DOWN -> {
                orbit = false
                val step = if (mods and GLFW_MOD_SHIFT != 0) .25f else 1f
                when (key) {
                    GLFW_KEY_RIGHT -> camera.turn(.16f * step, 0f)
                    GLFW_KEY_LEFT -> camera.turn(-.16f * step, 0f)
                    GLFW_KEY_UP -> camera.turn(0f, -.12f * step)
                    else -> camera.turn(0f, .12f * step)
                }
            }
            GLFW_KEY_EQUAL, GLFW_KEY_KP_ADD -> zoom(1.0)
            GLFW_KEY_MINUS, GLFW_KEY_KP_SUBTRACT -> zoom(-1.0)
            GLFW_KEY_R -> {
                resetView()
                viewBarUntil = viewStarted + 1100L
            }
            GLFW_KEY_TAB -> stepViewFocus(mods and GLFW_MOD_SHIFT != 0)
            GLFW_KEY_SPACE, GLFW_KEY_ENTER, GLFW_KEY_KP_ENTER -> {
                toggleHeld = key
                val control = focused as? Key
                if (control != null && keyboardBar) press(control, key)
                else if (key == GLFW_KEY_SPACE && !preferences().reducedMotion()) {
                    orbit = !orbit
                    viewBarUntil = Util.getMillis() + 1100L
                } else stepViewFocus(false)
            }
            else -> return false
        }
        return true
    }

    private fun toggleSky() {
        if (picker.editing) {
            finishSky(false)
            return
        }
        cancelDrag()
        endSession()
        picker.open(inspecting)
        skySavedUntil = 0
        if (!inspecting) expand(true)
        rebuildWidgets()
        focusStyle()
    }

    private fun finishSky(save: Boolean) {
        if (save) {
            if (!picker.save()) {
                refreshKeys(preferences().reducedMotion())
                focusKey(Kind.SAVE)
                return
            }
            skySavedUntil = tickAge + 40
        } else picker.cancel()
        pendingStyleFocus = false
        if (!picker.restoreInspector) expand(false)
        startSession()
        rebuildWidgets()
        focusKey(Kind.SKY)
    }

    private fun focusKey(kind: Kind) {
        setFocused(children().firstOrNull {
            it is Key && it.kind == kind && it.active && it.visible && (kind != Kind.STYLE || it.selected())
        })
    }

    private fun focusStyle() {
        focusKey(Kind.STYLE)
        // A folded column has to slide into view before its selection accepts input.
        pendingStyleFocus = focused == null
    }

    private inner class Held(val key: Key, val code: Int) {
        private val left = key.x
        private val top = key.y
        private val target = key.target?.action
        private val sourceTier = tier
        private val sourcePart = part
        fun stillHere() = key in children() && key.active && key.visible && key.x == left && key.y == top &&
            (key.kind != Kind.PART || showRack && tier == sourceTier && part == sourcePart) &&
            key.target?.action == target && (preview != null ||
                key.kind == Kind.PART ||
                key.kind == Kind.LOCATE && page == PLAN && !picker.editing ||
                (key.kind == Kind.SOURCE || key.kind == Kind.INDUSTRIAL) && actual && !picker.editing || fresh)
    }

    private inner class Key(
        val kind: Kind, x: Int, y: Int, w: Int, h: Int, name: Component,
        private val icon: String?, private val fallback: String?, val shortcut: Int,
        val selected: () -> Boolean, private val action: () -> Unit
    ) : AbstractButton(x, y, w, h, name) {
        private val initialX = x
        val deferred get() = preview != null || kind == Kind.SOURCE || kind == Kind.INDUSTRIAL ||
            kind == Kind.LOCATE || kind == Kind.PART || kind == Kind.SECTION || kind == Kind.ROW
        var target: HelioliftReadout.Target? = null
        private var sampleLayout: HelioliftLayout? = null

        // The rack is one Tab stop. Arrows traverse the live catalog, including after a tier change.
        override fun nextFocusPath(event: FocusNavigationEvent): ComponentPath? {
            if (kind == Kind.PART && event is FocusNavigationEvent.TabNavigation && !selected()) return null
            return super.nextFocusPath(event)
        }

        fun hideRow() {
            visible = false
            active = false
            message = Component.empty()
            target = null
        }
        private var pressed = -100
        private val turns get() = icon == "play"
        private val rescan get() = icon == "reset"

        fun refresh(quiet: Boolean) {
            when (kind) {
                Kind.SOURCE -> message = sourceName
                Kind.PART -> {
                    val id = if (showRack) parts().getOrNull(shortcut) else null
                    visible = id != null
                    active = visible
                    if (id != null && sampleLayout !== blueprint) {
                        sampleLayout = blueprint
                        message = label("sample", materialName(id), number(HelioliftTooltip.count(id, blueprint)))
                    }
                }
                Kind.LOCATE -> {
                    active = hasModel || locating
                    val next = locatorLabel
                    if (message != next) message = next
                }
                Kind.SECTION -> {
                    x = desk.left + initialX
                    visible = fresh && x < desk.width
                    active = visible && desk.right <= desk.width
                }
                Kind.ROW -> return
                Kind.TOOL -> {
                    visible = hasModel
                    active = visible && when (icon) {
                        "play" -> !quiet
                        "plus" -> camera.canZoomIn()
                        "minus" -> camera.canZoomOut()
                        "immersion" -> !picker.editing
                        else -> true
                    }
                }
                Kind.TOGGLE, Kind.DRAWER -> {
                    val next = label(if (inspecting) "hide" else "show")
                    if (message != next) message = next
                }
                Kind.CHANNEL, Kind.STYLE, Kind.MOTION, Kind.SAVE, Kind.CANCEL -> {
                    x = desk.left + initialX
                    visible = x < desk.width
                    active = inspecting && x + width <= desk.width && !(kind == Kind.MOTION && quiet)
                    val next = when (kind) {
                        Kind.CHANNEL -> reading!!.pathSummary(shortcut)
                        Kind.MOTION -> picker.motionLabel(quiet)
                        Kind.SAVE -> label(if (picker.failed) "sky.retry" else "sky.save")
                        else -> message
                    }
                    if (message != next) message = next
                }
                Kind.PRIMARY -> {
                    if (rescan) message = if (showing) production("source.refresh") else label("rescan")
                    active = !rescan || showing || !scanning
                }
                else -> Unit
            }
            if ((!visible || !active) && this@HelioliftTerminal.focused === this) {
                this@HelioliftTerminal.setFocused(null)
            }
        }

        override fun onPress() {
            if (!active || !visible) return
            pressed = tickAge
            if (kind == Kind.ROW) target?.let { inspect(it.action) } else action()
        }

        private fun help(): Component = when {
            kind == Kind.VIEW -> message.copy().append(" · ").append(shortcut.toString())
            kind == Kind.LOCATE -> message.copy().append(" · L")
            kind == Kind.TOOL && shortcut == GLFW_KEY_V ->
                if (picker.editing) label("sky.leave") else message.copy().append(" · ").append(label("preview.keys"))
            kind == Kind.TOOL && icon == "fit" -> message.copy().append(" · R")
            kind == Kind.TOOL && (icon == "minus" || icon == "plus") ->
                message.copy().append(" · ").append(label("preview.fine"))
            kind == Kind.SOURCE -> production("source.switch", "P", sourceName)
            kind == Kind.INDUSTRIAL -> planText("open")
            kind == Kind.ROW -> message
            !active && kind == Kind.TAB -> label("detached")
            kind == Kind.DIRECTORY -> label(if (active) "toggleNavigation" else "navigation")
            kind == Kind.CHANNEL -> label("inspectPath", shortcut + 1).append(" · ").append(reading!!.pathStatus(shortcut))
            kind == Kind.SKY || kind == Kind.CANCEL -> label(if (picker.editing) "sky.leave" else "sky.open")
            kind == Kind.MOTION -> if (active) label("sky.motionHint") else message
            kind == Kind.SAVE -> label(if (picker.failed) "sky.failed" else "sky.saveHint")
            turns -> if (!active) label("still") else message.copy().append(" · ").append(label(if (orbit) "orbitOn" else "orbitOff"))
            rescan && !showing && scanning -> label("inProgress")
            selected() -> message.copy().append(" · ").append(label("selected"))
            else -> message
        }

        override fun updateWidgetNarration(output: NarrationElementOutput) {
            defaultButtonNarrationText(output)
            val hint = help()
            if (hint != message) output.add(NarratedElementType.HINT, hint)
        }

        override fun renderWidget(g: GuiGraphics, mx: Int, my: Int, dt: Float) {
            val c = frame ?: return
            if (kind == Kind.PART) {
                val id = parts().getOrNull(shortcut) ?: return
                val down = held?.key === this || tickAge - pressed < 3
                c.face(x, y, width, height, selected(), isHovered, down, socket = true)
                val pad = desk.u(2)
                c.item(sample(id), x + pad, y + pad + if (down) 1 else 0, width - 2 * pad)
                if (isFocused) c.box(x, y, width, height, 2, 0, c.palette.text)
                if (isHovered) c.hover = help()
                return
            }
            if (preview != null) {
                val symbol = if (turns && orbit && active) "pause" else icon
                val text = if (kind == Kind.VIEW) plain(shortcut.toString()) else Component.empty()
                c.control(x, y, width, height, Kind.TOOL, symbol, text, fallback?.let(::plain),
                    active, active && (isHovered || isFocused), selected(), held?.key === this || tickAge - pressed < 3, isFocused)
                if (isHovered) c.hover = help()
                return
            }
            if (kind == Kind.SOURCE || kind == Kind.INDUSTRIAL) {
                c.sourceKey(x, y, width, height, serverView, isHovered, held?.key === this, isFocused, kind == Kind.INDUSTRIAL)
                if (isHovered) c.hover = help()
                return
            }
            if (kind == Kind.ROW) {
                if (held?.key === this || isFocused)
                    c.box(x, y, width, height, 2, if (held?.key === this) 0x38ffcc84 else 0, c.palette.text)
                return
            }
            if (kind == Kind.CHANNEL) {
                // The readout paints the lamps. Expose the very same rectangles to Tab and narration.
                if (isFocused && active) c.box(x, y, width, height, 2, 0, c.palette.text)
                return
            }
            val symbol = when {
                turns -> if (orbit && active) "pause" else "play"
                kind == Kind.TOGGLE -> if (inspecting) "fullscreen" else "restore"
                kind == Kind.LOCATE && locating -> "overview"
                kind == Kind.MOTION -> if (picker.draft.reducedMotion) "play" else "pause"
                else -> icon
            }
            val caption = when {
                kind == Kind.SECTION -> Component.empty()
                kind == Kind.LOCATE && width < desk.u(52) -> Component.empty()
                kind == Kind.DIRECTORY || kind == Kind.TAB -> if (desk.labelled) message else Component.empty()
                kind == Kind.CHECK || kind == Kind.DRAWER ->
                    if (desk.paired) Component.empty() else if (kind == Kind.DRAWER) label("drawer") else message
                kind == Kind.TOGGLE || kind == Kind.TOOL || kind == Kind.CLOSE || kind == Kind.SKY -> Component.empty()
                rescan && !showing && scanning -> label("inProgress")
                else -> message
            }
            c.control(x, y, width, height, kind, symbol, caption, fallback?.let(::plain),
                active, active && (isHovered || isFocused), selected(), held?.key === this || tickAge - pressed < 3, isFocused)
            if (isHovered) {
                if (kind == Kind.TAB && active) c.hover = help().copy().append("  ·  ").append(shortcut.toString())
                else if (fallback != null || !active || kind == Kind.MOTION || kind == Kind.SAVE || kind == Kind.CANCEL)
                    c.hover = help()
            }
        }
    }

    private fun refreshKeys(quiet: Boolean) {
        for (key in children()) if (key is Key) key.refresh(quiet)
        if (pendingStyleFocus) {
            if (focused == null) focusStyle() else pendingStyleFocus = false
        }
    }

    override fun init() {
        if (stopped(Minecraft.getInstance())) return
        held = null
        rowKeys.clear()
        val resized = desk.width != width || desk.height != height
        desk = HelioliftDesk(width, height, slim)
        planner?.let {
            it.resize(desk, font)
            return
        }
        pin = null
        pinnedChannel = -1
        beamHover = -1
        actions = 0
        skyLayout = SkyPickerLayout(desk)
        limit = 0
        pendingPage = 0
        val quiet = preferences().reducedMotion()
        desk.positionInspector(drawer.sample(Util.getMillis(), quiet))
        if (resized && page == STARS) scroll = desk.reveal(star)
        cancelDrag()
        val d = desk
        val y = if (preview != null) d.indexY else d.headerButtonY
        fun key(kind: Kind, x: Int, top: Int, w: Int, name: Component, icon: String? = null,
                fallback: String? = null, h: Int = d.button, shortcut: Int = 0,
                selected: () -> Boolean = { false }, act: () -> Unit) =
            addRenderableWidget(Key(kind, x, top, w, h, name, icon, fallback, shortcut, selected, act))

        if (preview != null) {
            key(Kind.CLOSE, d.viewBackX, y, d.button, label("preview.leave"), "restore", "V") { togglePreview() }
            for ((i, preset) in View.entries.withIndex()) {
                key(Kind.VIEW, d.viewX(i), y, d.button, viewTitle(preset), shortcut = i + 1,
                    selected = { preview == preset }) { view(preset) }
            }
            key(Kind.TOOL, d.viewToolX(0), y, d.button, label("reset"), "fit", "R") { resetView() }
            key(Kind.TOOL, d.viewToolX(1), y, d.button, label("orbit"), "play", "↻",
                selected = { orbit && !preferences().reducedMotion() }) { orbit = !orbit }
            key(Kind.TOOL, d.viewToolX(2), y, d.button, label("zoomOut"), "minus", "−") { zoom(-1.0) }
            key(Kind.TOOL, d.viewToolX(3), y, d.button, label("zoomIn"), "plus", "+") { zoom(1.0) }
            refreshKeys(quiet)
            return
        }
        key(Kind.CLOSE, d.closeX, y, d.button, label("close"), "close", "×") { onClose() }
        if (!picker.editing) {
            key(Kind.TOGGLE, d.toggleX, y, d.button, label("hide"), fallback = "F") { expand(!inspecting) }
        }
        key(Kind.SKY, d.skyX, y, d.button, label(if (picker.editing) "sky.leave" else "sky.open"),
            "render", "B", selected = { picker.editing }) { toggleSky() }
        key(Kind.DIRECTORY, d.directoryX, d.directoryY, d.modeWidth, label("navigation"), "navigation", "≡",
            h = d.directoryHeight) {
            slim = !slim
            rebuildWidgets()
            focusKey(Kind.DIRECTORY)
        }.active = !d.narrow
        for (p in StationPage.entries) {
            val i = p.ordinal
            val tab = key(Kind.TAB, d.modeX(i), d.modeY(i), d.modeWidth, label("nav." + p.key),
                p.symbol, (i + 1).toString(), h = d.modeHeight, shortcut = i + 1, selected = { p == page }) { visit(p) }
            tab.active = site != null || (p != SITE && p != PATHS)
        }
        if (page == PLAN && stationPlan) {
            val start = d.tierStart(0)
            val span = d.tierStart(Tier.entries.size) - start
            for (i in 0..1) {
                val extended = i == 1
                key(Kind.TIER, start + i * span / 2, d.tierY, span / 2 - d.u(2),
                    label(if (extended) "plan.expanded" else "plan.core"), selected = { bays == extended }) {
                    if (bays != extended) {
                        cancelDrag()
                        held = null
                        bays = extended
                        scroll = 0
                        pendingPage = 0
                        if (!inspecting) expand(true)
                        refreshKeys(preferences().reducedMotion())
                        announce = true
                    }
                }
            }
        } else if (!actual) {
            for (t in Tier.entries) {
                val x = d.tierStart(t.ordinal)
                key(Kind.TIER, x, d.tierY, d.tierStart(t.ordinal + 1) - x - d.u(2), HelioliftArt.tier(t),
                    selected = { tier == t }) { choose(t) }
            }
        }
        fun tool(i: Int, name: String, icon: String, fallback: String, act: () -> Unit) =
            key(Kind.TOOL, d.toolStart(i), d.toolY, d.toolSize, label(name), icon, fallback, h = d.toolSize, act = act)
        tool(0, "reset", "fit", "R") { resetView() }
        tool(1, "orbit", "play", "↻") { orbit = !orbit }
        tool(2, "zoomOut", "minus", "−") { camera.magnify(-1.0) }
        tool(3, "zoomIn", "plus", "+") { camera.magnify(1.0) }
        key(Kind.TOOL, d.toolStart(4), d.toolY, d.toolSize, label("preview.open"), "immersion", "V",
            h = d.toolSize, shortcut = GLFW_KEY_V) { togglePreview() }
        if (picker.editing) {
            val layout = skyLayout
            for (choice in SkyStyle.entries) {
                val i = choice.ordinal
                key(Kind.STYLE, layout.x(i), layout.y(i), layout.column, label("sky." + choice.key),
                    choice.symbol, h = layout.rowH, selected = { picker.draft.style(page) == choice }) {
                    picker.preview(page, choice)
                }
            }
            key(Kind.MOTION, 0, layout.motionY, d.span, picker.motionLabel(quiet), h = layout.actionH,
                selected = { picker.draft.reducedMotion }) {
                picker.toggleMotion(preferences().reducedMotion())
                refreshKeys(preferences().reducedMotion())
            }
            key(Kind.CANCEL, 0, layout.actionY, layout.column, label("sky.cancel"),
                "close", h = layout.actionH) { finishSky(false) }
            key(Kind.SAVE, layout.x(1), layout.actionY, layout.column, label("sky.save"),
                "archive", h = layout.actionH) { finishSky(true) }
        } else {
            if (page == PLAN && d.hasRack) {
                repeat(16) { i ->
                    key(Kind.PART, d.partX(i), d.partY(i), d.slot, Component.empty(), h = d.slot, shortcut = i,
                        selected = { parts().getOrNull(i) == part }) { selectPart(i) }
                }
            }
            if (actual) {
                val count = blueprint.beams().size
                repeat(count) { i ->
                    val x = d.channelStart(i, count)
                    key(Kind.CHANNEL, x - d.left, d.channelTop(page),
                        d.channelStart(i + 1, count) - x - d.channelGap, reading!!.pathSummary(i),
                        shortcut = i, selected = { page == PATHS && channel == i }) { selectChannel(i) }
                }
                for (by in listOf(-1, 1)) {
                    val earlier = by < 0
                    key(Kind.SECTION, if (earlier) 0 else d.span - d.button, d.channelEnd(page), d.button,
                        production(if (earlier) "section.prev" else "section.next"),
                        if (earlier) "previous" else "next", if (earlier) "[" else "]", shortcut = by) {
                        section(panel.section.turn(by))
                    }
                }
            }
            val first = when (page) {
                SITE -> label("rescan")
                THEORY -> label("toPlan")
                else -> label("prev")
            }
            val second = when (page) {
                SITE -> label("pathTitle")
                THEORY -> null
                else -> label("next")
            }
            val gap = d.u(3)
            fun buttonWidth(text: Component, fold: Boolean = false): Int {
                if (d.paired && fold) return d.u(21)
                val measure = letters.width(font, text, d.u(if (d.narrow) 8 else 10), TerminalTypography.Role.BODY)
                return (measure + d.u(26)).coerceAtMost((width - d.margin * 2) / 3)
            }
            val arrowLimit = if (actual || page == PLAN)
                (width - 2 * (d.margin + d.gap + d.button + d.pad) - 2 * gap) / 3 else width
            val primary = minOf(if (page == SITE) maxOf(buttonWidth(first), buttonWidth(production("source.refresh")))
                else buttonWidth(first), arrowLimit)
            val next = second?.let { minOf(buttonWidth(it, page == SITE), arrowLimit) } ?: 0
            val drawerWidth = minOf(buttonWidth(label("drawer"), true), arrowLimit)
            actions = 2 * d.pad + primary + gap + (if (second == null) 0 else next + gap) + drawerWidth
            val x = d.actionX(actions) + d.pad
            val row = d.actionY
            when (page) {
                SITE -> {
                    key(Kind.PRIMARY, x, row, primary, first, "reset", h = d.actionHeight) { rescan() }
                    key(Kind.CHECK, x + primary + gap, row, next, second!!, "link", "2", h = d.actionHeight) { visit(PATHS) }
                }
                THEORY -> key(Kind.PRIMARY, x, row, primary, first, "next", h = d.actionHeight) { visit(PLAN) }
                else -> {
                    key(Kind.STEP, x, row, primary, first, "previous", h = d.actionHeight) { cycle(-1) }
                    key(Kind.STEP, x + primary + gap, row, next, second!!, "next", h = d.actionHeight) { cycle(1) }
                }
            }
            key(Kind.DRAWER, x + actions - 2 * d.pad - drawerWidth, row, drawerWidth, label("hide"),
                "workbench_panels", "F", h = d.actionHeight) { expand(!inspecting) }
            if (page == PLAN) {
                val room = d.sourceWidth(actions)
                key(Kind.LOCATE, width - d.margin - room, row, room, locatorLabel, "locate", "L",
                    h = d.actionHeight, shortcut = GLFW_KEY_L) { toggleLocator() }
            }
            if (actual) {
                val room = d.sourceWidth(actions)
                key(Kind.INDUSTRIAL, d.margin, row, room, planText("title"), h = d.actionHeight) { openPlanner() }
                key(Kind.SOURCE, width - d.margin - room, row, room, sourceName, h = d.actionHeight) { toggleSource() }
            }
        }
        refreshKeys(quiet)
    }

    private fun selectChannel(index: Int) {
        channel = index
        channelChosen = true
        visit(PATHS)
        if (serverView) section(panel.section)
        scroll = 0
        refocus(Kind.CHANNEL)
    }

    private fun sceneCaption(): Component = when {
        !hasModel -> label("diagram")
        page == STARS -> label("spectral", star.name)
        page == THEORY -> label("prototype")
        page == PLAN -> label(if (site == null) "unlinked" else "viewPlan")
        page == PATHS -> label("pathFocus", channel + 1)
        else -> label("render")
    }

    private fun scanStatus(): Component? {
        if (!actual) return null
        val pass = scan ?: return null
        val paths = reading ?: return null
        val fault = paths.firstFault()
        if (fault >= 0) return paths.pathSummary(fault)
        return label(when {
            !paths.mounted() -> "unmounted"
            pass.mismatched() > 0 -> "different"
            scanning -> "inProgress"
            pass.unloaded() > 0 || paths.unknown() > 0 -> "partial"
            else -> "complete"
        })
    }

    private fun HelioliftSurvey.Reading.siteIssue(): BlockPos? =
        if (!mounted()) site?.anchor() else channels().getOrNull(firstFault())?.issue() ?: scan?.issue()

    private fun diagnostic(c: HelioliftCanvas, projection: HelioliftProjection) {
        val current = reading ?: return
        if (!actual || site == null || picker.editing) return
        val center = site.center()
        val detail = session?.detail
        val machine = industrial?.machine()
        val ports = machine?.ports() ?: detail?.ports()
        if (fresh && ports != null && page == SITE && panel.section == Section.PORTS) {
            panel.port?.let { role ->
                val port = ports.getValue(role.name)
                val state = when (port.state()) {
                    PortState.UNKNOWN -> Status.UNLOADED
                    PortState.LINKED -> Status.CLEAR
                    else -> Status.BLOCKED
                }
                val name = HelioliftProductionReadout.portLabel(role, machine != null).append(" · ")
                    .append(HelioliftProductionReadout.portStatus(port))
                c.pin(projection.project(port.offset()), name, state)
                return
            }
        }
        if (!current.mounted()) {
            c.pin(projection.project(site.anchor().subtract(center)), label("anchor"), Status.LENS)
            return
        }
        val index = if (page == PATHS) channel else current.firstFault()
        if (index < 0) {
            val issue = scan?.issue() ?: return
            c.pin(projection.project(issue.subtract(center)), label("issue"), Status.BLOCKED)
            return
        }
        val target = current.channels()[index]
        if (fresh && page == PATHS && target.issue() == null) {
            val step = machine?.industrial()?.step()
            val issues = step?.issues() ?: detail?.sample()?.issues()
            issues?.firstOrNull { it.beam() == index }?.let {
                val name = production("source.server").append(" " + channelId(index) + " · ")
                    .append(production("fault." + it.fault().name))
                val state = if (detail != null) HelioliftProductionReadout.path(detail.sample(), index)
                    else HelioliftProductionReadout.path(step, index)
                c.pin(projection.path(blueprint, index, it.offset()), name, state)
                return
            }
        }
        val point = target.issue()?.subtract(center) ?: blueprint.beams()[index].sink()
        val name = if (showing) production("source.shortLocal").append(" ") else Component.empty()
        name.append(channelId(index)).append("  ").append(
            if (target.status() == Status.CLEAR) label("sink") else current.pathStatus(index))
        pin = c.pin(projection.path(blueprint, index, point), name, target.status())
        pinnedChannel = index
    }

    private fun positionRow(key: Key) {
        val at = (key.target?.line ?: return) - firstLine
        key.x = desk.left
        key.y = desk.productionY(page, at)
        key.visible = at in 0 until desk.productionRows(page) && desk.right <= width
        key.active = key.visible && fresh
    }

    private fun syncTargets(view: HelioliftReadout.Viewport) {
        val focusedRow = (focused as? Key)?.takeIf { it.kind == Kind.ROW }
        val keep = focusedRow?.target?.action
        while (rowKeys.size < view.targets.size) {
            val key = Key(Kind.ROW, 0, 0, desk.span, desk.productionPitch, Component.empty(), null, null,
                0, { false }) {}
            rowKeys += addRenderableWidget(key)
        }
        firstLine = view.offset
        lineLimit = view.limit
        for ((index, key) in rowKeys.withIndex()) {
            val target = view.targets.getOrNull(index)
            if (target == null) {
                key.hideRow()
                continue
            }
            key.target = target
            key.message = target.message
            positionRow(key)
        }
        val wanted = reveal ?: keep
        if (wanted != null) {
            val key = rowKeys.firstOrNull { it.active && it.target?.action == wanted }
            if (key != null) {
                if (key !== focused) setFocused(key)
            } else if (focusedRow != null) focusKey(Kind.SOURCE)
        }
        reveal = null
        if (held?.stillHere() == false) held = null
    }

    private fun drawServer(log: HelioliftReadout, current: HelioliftSurvey.Reading) {
        val observation = session
        val machine = industrial
        val age = tickAge - sampledLocal
        val rows = if (machine != null) panel.industrialRows(machine, current, channel, age, machineReader?.ageTicks)
        else {
            val state = when (machineReader?.state) {
                HelioliftPlanSession.State.LOADING -> State.PENDING
                HelioliftPlanSession.State.TIMEOUT -> State.STALE
                else -> observation?.state ?: State.LOCAL_ONLY
            }
            val classic = panel.rows(state, observation?.detail, current, channel, age, observation?.receivedTicks)
            if (observation?.canQueryMachine == true && !inControlRange() && HelioliftPlanNetwork.extended(originWire))
                classic + HelioliftProductionReadout.Row(production("control.RANGE"))
            else classic
        }
        val view = log.drawProduction(current, channel, panel.section, fresh, rows, firstLine, reveal)
        syncTargets(view)
        spoken = log.spoken
    }

    private fun scrollBy(lines: Int) {
        held = null
        reveal = null
        firstLine = (firstLine.toLong() + lines).coerceIn(0L, lineLimit.toLong()).toInt()
    }

    private fun focusNextRow(backwards: Boolean): Boolean {
        val active = rowKeys.filter { it.target != null }
        val current = active.indexOfFirst { it === focused }
        if (current == 0 && backwards) {
            reveal = null
            focusKey(Kind.SOURCE)
            return true
        }
        val next = when {
            current >= 0 -> current + if (backwards) -1 else 1
            !backwards && (focused as? Key)?.kind == Kind.SOURCE -> 0
            else -> return false
        }
        val key = active.getOrNull(next) ?: run {
            reveal = null
            return false
        }
        // Multiple key events may precede the next render. Transfer focus now so
        // a following Space/Enter (or another Tab) cannot act on the previous row.
        val target = key.target ?: return false
        firstLine = desk.productionOffset(page, firstLine, lineLimit, target.line)
        for (row in active) positionRow(row)
        reveal = target.action
        setFocused(key.takeIf { it.active })
        return true
    }

    private fun readout(c: HelioliftCanvas, caption: Component, status: Component?, quiet: Boolean, saved: Component?) {
        val identity = if (blueprint.universal()) label("tier.unified") else HelioliftArt.tier(tier)
        val intro = title.copy().append(". ").append(label("tab." + page.key)).append(". ")
            .append(if (actual) label("local", identity) else identity)
            .append(". ").append(caption).append(". ")
        if (saved != null) intro.append(saved).append(". ")
        val current = reading
        if (current != null && status != null) {
            fun describe(message: Component, point: BlockPos?, key: String = "issue") {
                intro.append(message).append(". ")
                if (point != null) intro.append(label(key)).append(" ").append(point.toShortString()).append(". ")
            }
            // Keep header warnings audible when the readout is replaced by the sky picker.
            val hidden = !inspecting || picker.editing
            if ((hidden && (page == SITE || !current.mounted())) || (page == PATHS && current.firstFault() != channel)) {
                describe(status, current.siteIssue(), if (current.mounted()) "issue" else "anchor")
            }
            if (page == PATHS && hidden && current.mounted()) {
                describe(current.pathSummary(channel), current.channels()[channel].issue())
            }
        }
        if (picker.editing) {
            spoken = intro.append(picker.draw(c, page, skyLayout, quiet))
            return
        }
        if (!inspecting) {
            spoken = intro.copy().append(label("show"))
            if (desk.split >= width) return
        }
        val log = HelioliftReadout(c, page, blueprint, scroll, inspecting, intro, beamHover)
        if (showing) {
            drawServer(log, current!!)
            return
        }
        limit = log.draw(reading, scan, channel) {
            when (page) {
                SITE -> overview(site!!, reading!!, scan!!)
                PATHS -> paths(site!!, reading!!, channel)
                PLAN -> plan(part, parts(), sample(part), site == null, hasModel, locating)
                STARS -> stars(star)
                THEORY -> theory()
            }
        }
        if (inspecting) spoken = log.spoken
        scroll = (scroll + pendingPage).coerceIn(0, limit)
        pendingPage = 0
    }

    private fun renderPreview(g: GuiGraphics, mx: Int, my: Int, dt: Float, view: View, now: Long) {
        val prefs = preferences()
        val reference = when (view) {
            View.DETAIL -> 14.6f
            View.SECTION -> 23f
            else -> 6f
        }
        val time = reference + if (prefs.reducedMotion()) 0f else (now - viewStarted) * .001f
        hasModel = art.preview(g, camera, view, previewStar, time, prefs.highContrast())
        if (!hasModel) {
            togglePreview()
            return
        }
        refreshKeys(prefs.reducedMotion())
        // Keep the sky clean once the initial controls have been discovered. Focus and an active
        // press always win over the timeout. Motion preferences never gate manual camera operation.
        if (!camera.dragging && (keyboardBar || held != null || now < viewBarUntil ||
                my in 0 until desk.viewBarEnd + desk.pad)) {
            val c = HelioliftCanvas(g, font, letters, desk, mx, my, prefs, 0f, glass)
            try {
                frame = c
                c.viewBar(viewTitle(view), label("preview.short." + view.name.lowercase(), previewStar.name), camera.zoom)
                super.render(g, mx, my, dt)
            } finally {
                frame = null
            }
            c.hover?.let { g.renderTooltip(font, it, mx, my) }
        }
        if (announce) {
            announce = false
            triggerImmediateNarration(false)
        }
    }

    /** Coordinate labels only go on the actual HLL1 mesh. A selected optical path uses its own axis. */
    private fun needsBlocks(): Boolean {
        if (page == PLAN) return locating
        if (!actual || picker.editing) return false
        val current = reading ?: return false
        if (!current.mounted()) return true
        if (page != SITE) return false
        if (fresh && panel.section == Section.PORTS && panel.port != null) return true
        return current.firstFault() < 0 && scan?.issue() != null
    }

    override fun render(g: GuiGraphics, mouseX: Int, mouseY: Int, dt: Float) {
        if (stopped(Minecraft.getInstance())) return
        checkReadings()
        val now = Util.getMillis()
        val prefs = preferences()
        val quiet = prefs.reducedMotion()
        if (opening.active) {
            opening.frame(now, quiet || BrandLoading.reducedMotion())
            if (!opening.active) announce = true
        }
        val mx = if (opening.active) -1 else mouseX
        val my = if (opening.active) -1 else mouseY
        preview?.let { return renderPreview(g, mx, my, dt, it, now) }
        val d = desk
        d.positionInspector(drawer.sample(now, quiet))
        val overPin = page == SITE && pin?.hit(mx.toDouble(), my.toDouble()) == true
        pin = null
        pinnedChannel = -1
        val mask = if (actual) reading?.channels()?.foldIndexed(0) { index, sum, ch ->
            if (ch.status() == Status.CLEAR) sum or (1 shl index) else sum
        } ?: 0 else 255
        val tree = planner?.treeSky()
        val contrast = prefs.highContrast()
        val stillSky = if (tree == null) picker.quiet(quiet) else quiet || contrast
        val refresh = tree != lastTree || tree != null && (lastTreeStill != stillSky || lastTreeContrast != contrast)
        lastTree = tree
        lastTreeStill = stillSky
        lastTreeContrast = contrast
        val rate = if (tree == null) {
            skyMotion.sample(now, picker.draft.style(page).resolve(page), page.illustration(tier, star), stillSky)
            skyMotion.captureRate(d, stillSky, contrast)
        } else if (stillSky) -1 else 24
        glass.appearance(mx.toFloat() / width, my.toFloat() / height,
            !quiet && mx in 0 until width && my in 0 until height, contrast, now, quiet)
        // Retain the same target between pages. The graph and its controls are composed at native resolution.
        glass.drawScene(g, width, height, 2_304_000, 0, 100, !quiet, star.ordinal, tier.ordinal,
            now, rate, refresh, true) {
            if (tree == null) art.drawSky(g, d, tier, contrast, skyMotion)
            else if (contrast) g.fill(0, 0, width, height, 0xff030814.toInt())
            else {
                val phase = if (stillSky) 0f else (now % 54_000L * (2 * Math.PI / 54_000L)).toFloat()
                if (!HelioliftArt.drawTreeSky(g, d, tree.x, tree.y, tree.engineering, tree.group, tree.progress, phase)) {
                    g.fill(0, 0, width, height, 0xff070e21.toInt())
                    drawResearchDust(g, if (tree.engineering) .24f else .72f)
                }
            }
        }
        planner?.let {
            it.render(HelioliftCanvas(g, font, letters, d, mx, my, prefs, 0f, glass), dt)
            return
        }
        val layer = if (page == SITE && !quiet && scanning && !opening.opaque)
            scan!!.sweepLayer(dt) else -128f
        val segment = if (fresh && panel.section == Section.BUILD)
            session?.detail?.calibration()?.quote()?.segment() ?: 0 else 0
        val blocks = needsBlocks()
        val selectable = !opening.active && actual && !blocks && !picker.editing && reading?.mounted() == true &&
            held == null && !camera.dragging && !overPin
        hoverX = mx
        hoverY = my
        beamHover = art.hover(d, camera, blueprint.beams().size, if (selectable) mask else 0, mx, my)
        val focus = when {
            beamHover >= 0 -> beamHover
            page == PATHS -> channel
            page == SITE && inspecting && !picker.editing ->
                d.channelAt(page, blueprint.beams().size, mx.toDouble(), my.toDouble())
                    ?: if (segment > 0) (segment - 1) % blueprint.beams().size else -1
            else -> -1
        }
        val seconds = 6f + if (quiet) 0f else (now - opened) * .001f
        val projection = art.drawModel(g, d, blueprint, camera, page.illustration(tier, star), seconds,
            helioliftPhase(now, quiet), prefs.highContrast(), mask, focus, blocks,
            if (page == PLAN && blocks) part else null, layer)
        hasModel = projection != null
        if (!hasModel) cancelDrag()
        checkReadings()
        refreshKeys(quiet)
        val c = HelioliftCanvas(g, font, letters, d, mx, my, prefs, feedback.pageAccent(now, quiet), glass)
        val caption = sceneCaption()
        g.pose().pushPose()
        try {
            frame = c
            g.pose().translate(0f, 0f, 215f)
            if (projection != null) {
                c.lens(camera, showRack, blocks)
                diagnostic(c, projection)
            }
            val warning = actual && (reading?.mounted() == false || (scan?.mismatched() ?: 0) > 0 ||
                (reading?.firstFault() ?: -1) >= 0)
            val status = scanStatus()?.let {
                if (showing) production("source.shortLocal").append(" · ").append(it) else it
            }
            val saved = if (tickAge < skySavedUntil) label("sky.saved") else null
            val summary = if (actual) reading?.summary() else null
            c.frame(page, tier, if (actual) site?.anchor() else null, status, warning,
                summary, camera.zoom.takeIf { hasModel }, saved, actions, picker.editing,
                unified = blueprint.universal(), showEmblem = !opening.active)
            if (showRack) c.parts(parts().indexOf(part), parts().size)
            if (hasModel && mx in d.toolStart(3) - d.percentWidth until d.toolStart(3) &&
                my in d.toolY until d.toolY + d.toolSize) {
                val guide = label("drag").append(" · ").append(label("preview.fine"))
                if (actual && !blocks && !picker.editing && mask != 0) guide.append(" · ").append(label("preview.beam"))
                c.hover = guide
            }
            readout(c, caption, status, quiet, saved)
            if (beamHover >= 0 && projection != null && c.hover == null)
                c.hover = label("inspectPath", beamHover + 1).append(" · ").append(reading!!.pathStatus(beamHover))
            super.render(g, mx, my, dt)
        } finally {
            frame = null
            g.pose().popPose()
        }
        if (opening.active) {
            opening.draw(c, glass, scanStatus())
            opening.painted(Util.getMillis())
            return
        }
        c.hover?.let { g.renderTooltip(font, it, mx, my) }
        if (announce) {
            announce = false
            triggerImmediateNarration(false)
        }
    }

    private fun press(key: Key, code: Int) {
        if (!key.active || !key.visible) return
        held = Held(key, code)
        setFocused(key)
    }

    private fun release(code: Int, x: Double? = null, y: Double? = null): Boolean {
        val down = held ?: return false
        if (down.code != code) return false
        checkReadings()
        val client = Minecraft.getInstance()
        val key = down.key
        val inside = if (x != null && y != null) key.isMouseOver(x, y) else focused === key
        val ok = held === down && down.stillHere() && inside &&
            client.screen === this && client.isWindowActive && client.overlay == null
        held = null
        if (ok) {
            key.playDownSound(client.soundManager)
            key.onPress()
        }
        if (preview != null && code == -1 && !keyboardBar) setFocused(null)
        return true
    }

    override fun mouseClicked(x: Double, y: Double, button: Int): Boolean {
        if (opening.click(button)) return true
        planner?.let { return it.click(x, y, button) }
        checkReadings()
        held = null
        if (preview != null) keyboardBar = false
        if (!camera.dragging && button == GLFW_MOUSE_BUTTON_LEFT) {
            val key = children().firstOrNull { it is Key && it.deferred && it.isMouseOver(x, y) } as? Key
            if (key != null) {
                press(key, -1)
                return true
            }
        }
        if (camera.dragging) {
            if (button == GLFW_MOUSE_BUTTON_RIGHT) cancelDrag()
            return true
        }
        if (preview != null && button == GLFW_MOUSE_BUTTON_RIGHT) {
            togglePreview()
            return true
        }
        if (super.mouseClicked(x, y, button)) {
            // Vanilla assigns the original focus after the callback may already have rebuilt the page.
            val target = focused
            if (target is Key) {
                if (preview != null && target !in children()) setFocused(null)
                else if (target !in children() || (picker.editing && target.kind == Kind.TAB)) refocus(target.kind)
                else if (!target.active || !target.visible) setFocused(null)
            }
            return true
        }
        if (button != GLFW_MOUSE_BUTTON_LEFT) return false
        val d = desk
        if (preview != null && d.viewBarAt(x, y)) return true
        if (preview == null && page == SITE && pinnedChannel >= 0 && pin?.hit(x, y) == true) {
            selectChannel(pinnedChannel)
            return true
        }
        if (hasModel && cameraArea(x, y)) {
            pendingStyleFocus = false
            setFocused(null)
            resumeOnCancel = orbit
            orbit = false
            grabX = x
            grabY = y
            pressedBeam = if (preview == null && actual && !picker.editing &&
                kotlin.math.abs(x - hoverX) < 2 && kotlin.math.abs(y - hoverY) < 2) beamHover else -1
            camera.begin()
            return true
        }
        if (picker.editing) return x >= d.split
        if (!inspecting || !d.inReadout(x, y)) return false
        if (page == STARS) {
            star = d.starAt(x, y, scroll) ?: return false
            scroll = d.reveal(star)
        } else return false
        setFocused(null)
        return true
    }

    override fun mouseDragged(x: Double, y: Double, button: Int, dx: Double, dy: Double): Boolean {
        if (opening.active) return true
        planner?.let { return it.drag(x, y, button, dx, dy) }
        if (button == GLFW_MOUSE_BUTTON_LEFT && held?.code == -1) {
            if (held?.key?.isMouseOver(x, y) != true) held = null
            return true
        }
        if (camera.dragging && button == GLFW_MOUSE_BUTTON_LEFT) {
            if (!dx.isFinite() || !dy.isFinite()) return true
            val beam = pressedBeam >= 0
            if (beam && nearGrab(x, y)) return true
            pressedBeam = -1
            val diameter = if (preview == null) desk.diameter else minOf(width, height).coerceAtLeast(1)
            val per = 4f / (diameter * camera.zoom.coerceAtLeast(1f)) * if (hasShiftDown()) .25f else 1f
            camera.turn((if (beam) x - grabX else dx).toFloat() * per, (if (beam) y - grabY else dy).toFloat() * per)
            return true
        }
        return super.mouseDragged(x, y, button, dx, dy)
    }

    private fun nearGrab(x: Double, y: Double): Boolean {
        val radius = desk.u(2)
        return (x - grabX) * (x - grabX) + (y - grabY) * (y - grabY) <= radius * radius
    }

    override fun mouseReleased(x: Double, y: Double, button: Int): Boolean {
        if (opening.active) return true
        planner?.let { return it.release(x, y, button) }
        if (button == GLFW_MOUSE_BUTTON_LEFT && release(-1, x, y)) return true
        if (camera.dragging && button == GLFW_MOUSE_BUTTON_LEFT) {
            val client = Minecraft.getInstance()
            if (!client.isWindowActive || client.overlay != null || !cameraArea(x, y)) cancelDrag()
            else if (pressedBeam >= 0) {
                val index = pressedBeam
                cancelDrag()
                val current = reading
                if (client.screen === this && nearGrab(x, y) && actual && preview == null &&
                    current?.mounted() == true && current.channels().getOrNull(index)?.status() == Status.CLEAR)
                    selectChannel(index)
            } else camera.end(false)
            return true
        }
        return super.mouseReleased(x, y, button)
    }

    override fun mouseScrolled(x: Double, y: Double, delta: Double): Boolean {
        if (opening.active) return true
        planner?.let { return it.scroll(x, y, delta) }
        checkReadings()
        if (camera.dragging || !delta.isFinite()) return false
        if (hasModel && cameraArea(x, y)) zoom(if (hasShiftDown()) delta * .25 else delta)
        else if (preview != null) return true
        else if (picker.editing) return x >= desk.split
        else if (inspecting && desk.inReadout(x, y)) {
            if (showing) scrollBy(-delta.coerceIn(-1000.0, 1000.0).roundToInt())
            else scroll = (scroll - delta * desk.u(18)).coerceIn(0.0, limit.toDouble()).roundToInt()
        } else return super.mouseScrolled(x, y, delta)
        return true
    }

    override fun keyReleased(key: Int, scanCode: Int, mods: Int): Boolean {
        if (opening.release(key)) return true
        if (key == GLFW_KEY_ESCAPE) cancelHeld = false
        if (key == toggleHeld) toggleHeld = -1
        planner?.let { return it.keyUp(key) }
        if (key >= 0 && release(key)) return true
        return super.keyReleased(key, scanCode, mods)
    }

    private fun focusTab() {
        val tab = label("nav." + page.key)
        setFocused(children().firstOrNull { it is Key && it.kind == Kind.TAB && it.message == tab })
    }

    private fun refocus(previous: Kind) {
        when {
            previous == Kind.DIRECTORY -> focusKey(Kind.DIRECTORY)
            picker.editing -> focusStyle()
            previous == Kind.CHANNEL || previous == Kind.PART -> setFocused(children().firstOrNull {
                it is Key && it.kind == previous && it.selected() && it.active && it.visible
            })
            previous == Kind.SKY || previous == Kind.SAVE || previous == Kind.CANCEL -> focusKey(Kind.SKY)
            else -> focusTab()
        }
    }

    private fun skyKey(key: Int, mods: Int): Boolean {
        when (key) {
            GLFW_KEY_LEFT, GLFW_KEY_UP -> picker.cycle(page, -1)
            GLFW_KEY_RIGHT, GLFW_KEY_DOWN -> picker.cycle(page, 1)
            GLFW_KEY_HOME -> picker.preview(page, SkyStyle.AUTO)
            GLFW_KEY_END -> picker.preview(page, SkyStyle.LIMB)
            GLFW_KEY_F, GLFW_KEY_PAGE_UP, GLFW_KEY_PAGE_DOWN -> return true
            GLFW_KEY_S -> {
                if (mods and GLFW_MOD_CONTROL == 0) return false
                toggleHeld = key
                finishSky(true)
                return true
            }
            else -> return false
        }
        focusStyle()
        return true
    }

    override fun resize(client: Minecraft, w: Int, h: Int) {
        checkReadings()
        val prior = focused as? Key
        val row = prior?.target?.action
        super.resize(client, w, h)
        if (row != null && fresh) reveal = row
        else if (prior != null) setFocused(children().firstOrNull {
            it is Key && it.active && it.visible && it.kind == prior.kind &&
                (if (it.kind == Kind.CHANNEL) it.shortcut == prior.shortcut else it.message == prior.message)
        })
    }

    override fun charTyped(codePoint: Char, modifiers: Int): Boolean =
        opening.active || (planner?.typed(codePoint, modifiers) ?: super.charTyped(codePoint, modifiers))

    override fun keyPressed(key: Int, scanCode: Int, mods: Int): Boolean {
        if (opening.press(key)) return true
        planner?.let {
            if (key == GLFW_KEY_ESCAPE) {
                if (cancelHeld) return true
                cancelHeld = true
            }
            return it.keyDown(key, scanCode, mods)
        }
        checkReadings()
        if (key == held?.code && key >= 0) return true
        held = null
        // GLFW repeats go through keyPressed too. A single Escape cancels one action.
        if (key == GLFW_KEY_ESCAPE) {
            if (cancelHeld) return true
            cancelHeld = true
            when {
                camera.dragging -> cancelDrag()
                preview != null -> togglePreview()
                picker.editing -> finishSky(false)
                else -> onClose()
            }
            return true
        }
        if (key == toggleHeld && key != -1) return true
        val activate = key == GLFW_KEY_ENTER || key == GLFW_KEY_KP_ENTER || key == GLFW_KEY_SPACE
        val from = (focused as? Key)?.kind
        if (key == GLFW_KEY_F || key == GLFW_KEY_B ||
            (activate && (picker.editing || from == Kind.TOGGLE || from == Kind.SKY ||
                from == Kind.DIRECTORY || from == Kind.DRAWER))) toggleHeld = key
        if (camera.dragging) {
            if (key in GLFW_KEY_LEFT_SHIFT..GLFW_KEY_RIGHT_SUPER) return false
            cancelDrag()
            if (activate) return true
        }
        if (key == GLFW_KEY_V && !picker.editing && mods and (GLFW_MOD_CONTROL or GLFW_MOD_ALT or GLFW_MOD_SUPER) == 0) {
            toggleHeld = key
            togglePreview()
            return true
        }
        if (preview != null) return previewKey(key, mods)
        if (activate && (focused as? Key)?.shortcut == GLFW_KEY_V) toggleHeld = key
        if (picker.editing && skyKey(key, mods)) return true
        if (key == GLFW_KEY_L && page == PLAN && !picker.editing && mods == 0) {
            toggleHeld = key
            toggleLocator()
            return true
        }
        if (key == GLFW_KEY_I && actual && !picker.editing && mods == 0) {
            toggleHeld = key
            openPlanner()
            return true
        }
        if (key == GLFW_KEY_P && actual && !picker.editing) {
            toggleHeld = key
            toggleSource()
            return true
        }
        if (fresh && (key == GLFW_KEY_LEFT_BRACKET || key == GLFW_KEY_RIGHT_BRACKET)) {
            toggleHeld = key
            section(panel.section.turn(if (key == GLFW_KEY_LEFT_BRACKET) -1 else 1))
            return true
        }
        if (key == GLFW_KEY_TAB && fresh && focusNextRow(mods and GLFW_MOD_SHIFT != 0)) return true
        val target = focused as? Key
        if (activate && target?.deferred == true) {
            toggleHeld = key
            press(target, key)
            return true
        }
        when (key) {
            GLFW_KEY_B -> toggleSky()
            GLFW_KEY_F -> expand(!inspecting)
            in GLFW_KEY_1..GLFW_KEY_5 -> {
                val hadFocus = focused is Key
                visit(StationPage.entries[key - GLFW_KEY_1])
                if (picker.editing) focusStyle() else if (hadFocus) focusTab()
            }
            GLFW_KEY_LEFT, GLFW_KEY_RIGHT -> {
                val by = if (key == GLFW_KEY_LEFT) -1 else 1
                if (page == SITE || page == THEORY || hasShiftDown()) {
                    if (!hasModel) return false
                    orbit = false
                    camera.turn(.16f * by, 0f)
                } else cycle(by)
            }
            GLFW_KEY_UP, GLFW_KEY_DOWN -> {
                if (target?.kind == Kind.PART && mods == 0 && showRack) {
                    cycle(if (key == GLFW_KEY_UP) -4 else 4)
                    return true
                }
                if (!hasModel) return false
                orbit = false
                camera.turn(0f, if (key == GLFW_KEY_UP) -.12f else .12f)
            }
            GLFW_KEY_PAGE_UP, GLFW_KEY_PAGE_DOWN -> {
                if (serverView) {
                    if (!inspecting) expand(true)
                    scrollBy(if (key == GLFW_KEY_PAGE_UP) -desk.productionStep(page) else desk.productionStep(page))
                    return true
                }
                // A closed inspector has no measured document after a resize. Use the next layout's limit.
                val step = desk.pageStep(page)
                val by = if (key == GLFW_KEY_PAGE_UP) -step else step
                if (inspecting && limit > 0) scroll = (scroll + by).coerceIn(0, limit)
                else pendingPage += by
                if (!inspecting) expand(true)
            }
            GLFW_KEY_R -> if (hasModel) resetView() else return false
            GLFW_KEY_EQUAL, GLFW_KEY_KP_ADD -> if (hasModel) camera.magnify(1.0) else return false
            GLFW_KEY_MINUS, GLFW_KEY_KP_SUBTRACT -> if (hasModel) camera.magnify(-1.0) else return false
            else -> {
                val old = focused
                val used = super.keyPressed(key, scanCode, mods)
                if (used && old is Key && (old !in children() ||
                    (picker.editing && activate && old.kind == Kind.TAB))) refocus(old.kind)
                return used || key == GLFW_KEY_TAB && focused != null
            }
        }
        return true
    }
}
