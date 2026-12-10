package com.dishanhai.gt_shanhai.common.machine.starlifter

import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalViewport
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalFeedback
import com.dishanhai.gt_shanhai.client.branding.BrandClient
import com.dishanhai.gt_shanhai.api.easteregg.EasterEggFormat.Event
import com.dishanhai.gt_shanhai.client.personnel.PersonnelTraining
import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterTerminalPreview
import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterProfile
import com.dishanhai.gt_shanhai.client.renderer.preview.StellarSceneGlass
import com.dishanhai.gt_shanhai.client.renderer.preview.StellarSceneGlass.Material
import com.dishanhai.gt_shanhai.common.branding.BrandRegistry
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarResearchControls.State
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.StellarSceneOption
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterTerminalSync.Command
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarTerminalPresentation.CYAN
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarTerminalPresentation.FAULT
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarTerminalPresentation.GOLD
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarTerminalPresentation.GREEN
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarTerminalPresentation.INK
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarTerminalPresentation.MUTED
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarTerminalPresentation.RULE
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarTerminalPresentation.VIOLET
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarTerminalPresentation.WARNING
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalActionStyle
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig
import com.dishanhai.gt_shanhai.config.CultureDisplayConfig
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.StarLifterVisual
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.WorkbenchMode
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.WorkbenchEffect
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.WorkbenchNavigation
import com.dishanhai.gt_shanhai.jei.JeiBookmarkBridge
import com.dishanhai.sh_better_ui.client.api.ShBetterUiApi.motion
import com.dishanhai.sh_better_ui.client.gui.display.GraphicDisplayLayout.Bounds
import com.dishanhai.sh_better_ui.client.gui.selection.IngredientValues
import com.dishanhai.sh_better_ui.client.jei.JeiIntegration
import com.dishanhai.sh_better_ui.client.jei.JeiIntegration.Direction
import com.dishanhai.sh_better_ui.client.gui.scaled.Spring
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences
import com.dishanhai.sh_better_ui.client.gui.scaled.UiSlider
import com.dishanhai.sh_better_ui.kernel.api.layout.SplitActionRow
import com.gregtechceu.gtceu.api.recipe.RecipeHelper
import com.lowdragmc.lowdraglib.gui.modular.ModularUIGuiContainer
import net.minecraft.Util
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalTypography
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalTypography.Role
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.EditBox
import net.minecraft.core.BlockPos
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.contents.TranslatableContents
import net.minecraft.world.item.ItemStack
import org.lwjgl.glfw.GLFW.*
import java.math.BigInteger
import java.util.Locale
import kotlin.math.roundToInt

/** Full-window client UI. The owning LDLib menu still ticks and carries every server-side slot and command. */
internal class StellarWorkbench(
    private val owner: ModularUIGuiContainer,
    private val frame: StarLifterTerminal.Frame,
    private val terminal: StarLifterTerminalView,
) : AutoCloseable {
    private enum class Page(val icon: String) {
        OVERVIEW("overview"), STAR("star"), EXTRACTION("extraction"), LINK("link"),
        DIAGNOSTIC("diagnostic"), POWER("power"), RENDER("render"), NETWORK("network");
        val label get() = work("page.$icon")
        val measuredNames = WorkbenchMode.entries.map { "StellarWorkbench/$name/${it.name}" }
    }

    private data class Button(val id: String, val area: WorkbenchArea, val action: (() -> Unit)?,
                              val shape: StellarSceneGlass.Geometry, val intent: Any?, val navigationY: Int?,
                              val pageY: Int?, val visible: Boolean)
    private data class Confirmation(val title: Component, val details: List<Component>, val accept: Component,
                                    val origin: String?, val action: () -> Unit, val captureSupply: Boolean = false)

    private val letters = TerminalTypography()
    private val client = Minecraft.getInstance()
    private val font get() = client.font
    private val sync = terminal.workbenchSync()
    private val engineering = StellarEngineeringInspection(sync)
    private val personality = terminal.workbenchPersonality()
    private val scene = StellarWorkbenchScene(terminal)
    private val controlMotion = StellarResearchControls()
    private val cameras = mapOf(Page.OVERVIEW to StarLifterCamera(.42f, .32f), Page.STAR to StarLifterCamera(.46f, .57f),
        Page.DIAGNOSTIC to StarLifterCamera(.5f, .48f), Page.EXTRACTION to StarLifterCamera(), Page.RENDER to StarLifterCamera())
    private val backgroundStill get() = reduced || StellarSceneOption.ANIMATION.current() == 0 ||
        ShanhaiUiClientConfig.stellarBackgroundReducedMotion()
    private val reduced get() = StarLifterTerminalView.reducedMotion()
    private val animateAccents get() = !reduced && WorkbenchEffect.VECTOR_MOTION.enabled()
    private val drawer = motion().animation(Spring.PANEL, 0f)
    private val navMotion = motion().animation(Spring.PANEL, 28f)
    private val inspectorMotion = motion().animation(Spring.PANEL, 0f)
    private val inspectorReveal = motion().animation(Spring.PANEL, 1f)
    private val selection = motion().animation(Spring.PANEL, 0f)
    private val feedbackMotion = TerminalFeedback()
    private val modalReveal = motion().animation(Spring.HOVER, 1f)
    private val guideOpacity = motion().animation(Spring.HOVER, 0f)
    private var enteredAt = -1L
    private var inspectorOpenedAt = -1L
    private var inspectorModuleChange: Pair<String, Long>? = null
    private var exploded = false
    private val transparency = motion().animation(Spring.PANEL, 0f)
    private val buttons = ArrayList<Button>(42)
    private val resources = StellarWorkbenchResources(scene.glass)
    private val captureRichText = StellarCaptureRichText()
    private val materialTargets = mutableMapOf<String, StellarCaptureRichText.Row>()
    private var materialFeedback: Pair<String, Component>? = null
    private var materialFeedbackUntil = 0L
    private var modalViewport = 0
    private var modalMaxOffset = 0
    private val search = EditBox(font, 0, 0, 80, 16, work("resource.search")).apply {
        setBordered(false)
        setMaxLength(80)
    }
    private val settingsSearch = EditBox(font, 0, 0, 80, 16, work("settings.search")).apply {
        setBordered(false)
        setMaxLength(80)
        setResponder { pageScroll[Page.RENDER.ordinal] = 0 }
    }
    private val activeSearch get() = if (page == Page.RENDER) settingsSearch else search
    private var page = Page.OVERVIEW
    private var mode = WorkbenchMode.current()
    private var beforeImmersion = WorkbenchMode.STANDARD
    private val focusMode get() = mode == WorkbenchMode.IMMERSIVE && page in listOf(Page.OVERVIEW, Page.STAR)
    private var navigation = WorkbenchNavigation.current()
    private val compact get() = navigation == WorkbenchNavigation.COMPACT ||
        navigation == WorkbenchNavigation.AUTO && mode == WorkbenchMode.PROFESSIONAL
    private var preferredInspectorWidth = ShanhaiUiClientConfig.workbenchInspectorWidth()
    private var layout = StellarWorkbenchLayout.measure(owner.width, owner.height, false, false, 0)
    private var measuredNoticeLayout: StellarWorkbenchLayout? = null
    private var ordinaryLayout = layout
    private var nativeNoticeSize = 0
    private var nativeNotice: WorkbenchArea? = null
    private var reservedNoticeLayout: StellarWorkbenchLayout? = null
    private var nextNoticeArea: WorkbenchArea? = null
    var cultureNoticeArea: WorkbenchArea? = null
        private set
    fun mayShowCultureNotice() = nextNoticeArea != null && confirmation == null && !focusMode && !openDrawer && !drawerInspectorOpen
    private var viewport: WorkbenchArea? = null
    private var tooltip: List<Component> = emptyList()
    private var pressed: String? = null
    private var pressedIntent: Any? = null
    private var focus: String? = null
    private var focusVisible = false
    private var mouseX = 0
    private var mouseY = 0
    private var now = 0L
    private var lastActivity = 0L
    private var idleNotice = false
    private var joined = false
    private var outlineCue = ""
    private var outlineStarted = Long.MIN_VALUE
    private var sweptRing = -1
    private var hoveredControl: String? = null
    private var hoveredSince = 0L
    private var hoveredDeviceSince = 0L
    private var deviceRemark = false
    private var deviceArea: WorkbenchArea? = null
    private data class Readout(var value: Any, var changed: Long)
    private val readouts = HashMap<String, Readout>(4)
    private val hiddenInspectors = mutableSetOf<String>()
    private val collapsedModules = mutableSetOf<String>()
    private val moduleOrder = mutableMapOf<String, List<String>>()
    private val pageKey get() = page.icon
    private val showInspector get() = pageKey !in hiddenInspectors
    private var openDrawer = false
    private var inventoryExtra = 0
    private var resizeStart: Pair<Int, Double>? = null
    private data class SplitDrag(val saved: Int, val shown: Int, val pointer: Double)
    private var splitDrag: SplitDrag? = null
    private var nativeGesture = -1
    private var navScroll = 0
    private val pageScroll = IntArray(Page.entries.size)
    private var inspectorScroll = 0
    private var pageContent = 0
    private var pageViewport = 0
    private var inspectorContent = 0
    private var selectedRing = -1
    private var isolatedRing = false
    private var hudLayer = 0
    private var hudOpacity = 100
    private val hudAnchors = IntArray(4)
    private var previousAtlas: StarLifterMaterialState? = null
    private val materialStats = Array(4) { IntArray(3) }
    private var compareStandard = false
    private var locateFault = false
    private var locatedFaultPosition = 0L
    private var showExtractionPreview = false
    private var selectedLink = 1
    private var verticalLinks = false
    private var activeControl: ControlCard? = null
    private var diagnosticFaultsOnly = false
    private var connectionStarted = Long.MIN_VALUE
    private var wasConnected: Boolean? = null
    private var confirmation: Confirmation? = null
    private var researchEntry = "dock.research"
    private var lastSettingGroup = 0
    private var lastChecked: Long? = null
    private var lastStructureFeedback = 0
    private var lastWorkFeedback = 0
    private var visualSource: net.minecraft.nbt.CompoundTag? = null
    private var visual = StarLifterVisualState.IDLE
    private var showStellarShell = false
    private var reason: Component? = null
    private var reasons = emptyList<Component>()
    private var reasonEvolution: net.minecraft.nbt.CompoundTag? = null
    private var reasonReserve: net.minecraft.nbt.CompoundTag? = null
    private val volumeSlider = UiSlider(Bounds(0, 0, 50, 18), 0, 100, 5, 75, UiPreferences.configured(),
        { Component.translatable("gt_shanhai.engineering.sound.volume", it) }, { }).apply {
        setOnCommit({
            ShanhaiUiClientConfig.setEngineeringVolume(it / 100.0)
            observationEvent(Event.ADJUST, "volume")
        }, {}, { sliderAvailable("volume") })
    }
    private val slidable = setOf(StellarSceneOption.BLUR, StellarSceneOption.DENSITY, StellarSceneOption.ZOOM,
        StellarSceneOption.STELLAR_SIZE, StellarSceneOption.BRIGHTNESS, StellarSceneOption.RING_FRAMING,
        StellarSceneOption.ANIMATION, StellarSceneOption.INVENTORY_DENSITY)
    private val sliders = slidable.associate { option ->
        val key = "scene_${option.name.lowercase(Locale.ROOT)}"
        val id = "setting.${option.name.lowercase(Locale.ROOT)}"
        id to UiSlider(Bounds(0, 0, 50, 18),
            option.minimum(), option.maximum(), 5, option.current(), UiPreferences.configured(),
            { work("settings.$key", it) }, option::preview).apply {
            setOnCommit({
                option.save(it)
                observationEvent(Event.ADJUST, id)
            }, { option.cancelPreview() }, { sliderAvailable(id) })
        }
    } + ("volume" to volumeSlider)
    private data class LayoutInput(val width: Int, val height: Int, val labels: Boolean, val navigation: Int,
                                   val inspector: Int, val showInspector: Boolean, val drawer: Boolean,
                                   val inventory: Int, val overlay: Boolean, val focus: Boolean, val minimum: Int,
                                   val dock: Int)
    private var terminalMetrics=TerminalViewport(owner.width,owner.height)
    private var measured: LayoutInput? = null
    private var navTarget = -1
    private var inspectorTarget = -1
    private var inspectorRequested = true

    fun researchDock(): ResearchArea? {
        val bounds = (buttons.firstOrNull { it.id == researchEntry && it.visible }
            ?: buttons.firstOrNull { it.id == "dock.research" && it.visible })?.area ?: return null
        return ResearchArea(bounds.x.toDouble(), bounds.y.toDouble(), bounds.right.toDouble(), bounds.bottom.toDouble())
    }

    fun showsStellarNetwork() = page == Page.NETWORK
    fun inventoryArea(): WorkbenchArea = layout.inventory

    private fun updateLayout(actions: List<Shortcut>) {
        val extent = drawer.sample(now, reduced).roundToInt().coerceAtLeast(0)
        if (!terminalMetrics.matches(owner.width,owner.height)) {
            terminalMetrics=TerminalViewport(owner.width,owner.height)
            cancelPress()
            splitDrag=null
            resizeStart=null
        }
        val labels = !compact && terminalMetrics.width() >= 525
        val nextNavWidth = if (labels) (Page.entries.take(Page.NETWORK.ordinal).maxOf { font.width(it.label) } + 29)
            .coerceIn(94, 155) else 28
        val nextInspectorWidth = preferredInspectorWidth.takeIf { it > 0 } ?: (owner.width / 4).coerceIn(132, 244)
        if (navTarget != nextNavWidth) {
            if (navTarget < 0) navMotion.snapTo(nextNavWidth.toFloat()) else navMotion.animateTo(nextNavWidth.toFloat(), now)
            navTarget = nextNavWidth
        }
        if (inspectorTarget != nextInspectorWidth) {
            if (inspectorTarget < 0 || splitDrag != null) inspectorMotion.snapTo(nextInspectorWidth.toFloat())
            else inspectorMotion.animateTo(nextInspectorWidth.toFloat(), now)
            inspectorTarget = nextInspectorWidth
        }
        val minimum = when (page) {
            Page.DIAGNOSTIC -> 206
            Page.EXTRACTION, Page.RENDER, Page.NETWORK -> 298
            else -> 264
        }
        val dockWidth = 8 + actions.sumOf { dockButtonWidth(it) }
        val overlay = page !in listOf(Page.EXTRACTION, Page.LINK, Page.NETWORK) ||
            owner.height < frame.inventoryHeight() + 162
        val input = LayoutInput(terminalMetrics.width(), terminalMetrics.height(), labels && navMotion.sample(now, reduced) >= 82,
            navMotion.sample(now, reduced).roundToInt(), inspectorMotion.sample(now, reduced).roundToInt(),
            showInspector, drawerInspectorOpen, extent, overlay, focusMode, minimum, dockWidth)
        if (input != measured || inspectorReveal.running()) {
            val natural = measure(input, input.showInspector)
            layout = if (natural.inspectorDrawer && !input.drawer) measure(input, false) else natural
            val docked = measure(input, true)
            val desired = !input.focus && input.showInspector && (!docked.inspectorDrawer || input.drawer)
            if (desired != inspectorRequested) {
                if (measured == null || input.focus || docked.inspectorDrawer) inspectorReveal.snapTo(if (desired) 1f else 0f)
                else TerminalFeedback.drawer(inspectorReveal, desired, now, reduced)
                if (desired) inspectorOpenedAt = now + if (measured == null) 135 else 0
                inspectorRequested = desired
            }
            if (!docked.inspectorDrawer && !input.focus) {
                val reveal = inspectorReveal.sample(now, reduced).coerceIn(0f, 1f)
                layout = measure(input, reveal > 0f, reveal)
            }
            measured = input
        }
    }

    private fun measure(input: LayoutInput, inspect: Boolean, reveal: Float = 1f) = StellarWorkbenchLayout.measure(input.width, input.height,
        !input.labels, inspect, input.inventory, input.focus, input.navigation, NAV_HEIGHT,
        input.inspector, input.minimum, input.dock, 248, input.overlay, reveal)

    private var drawerInspectorOpen = false
    private fun dockedDrawerVisible() = layout.inspectorDrawer && layout.inspector != null

    fun draw(g: GuiGraphics, mouseX: Int, mouseY: Int, partial: Float) {
        if (!StarLifterProfile.enterTerminal(this)) {
            drawWorkbench(g, mouseX, mouseY, partial)
            return
        }
        try {
            StarLifterTerminalPreview.profile("ShellCPU").use { drawWorkbench(g, mouseX, mouseY, partial) }
        } finally {
            StarLifterProfile.exitTerminal()
        }
    }

    private fun drawWorkbench(g: GuiGraphics, mouseX: Int, mouseY: Int, partial: Float) {
        now = motion().nowMs()
        if (enteredAt < 0L) enteredAt = now
        controlMotion.begin(now, 1, reduced, 1f)
        val scenePointer = sceneInput(mouseX.toDouble(), mouseY.toDouble())
        if (lastActivity == 0L || mouseX != this.mouseX || mouseY != this.mouseY) activity(now)
        this.mouseX = mouseX
        this.mouseY = mouseY
        tooltip = emptyList()
        buttons.clear()
        resources.clearVisible()
        viewport = null
        deviceArea = null
        sliders.values.forEach { it.visible = false }
        val status = sync.group("status")
        val evolutionState = sync.group("evolution")
        val reserveState = sync.group("reserve")
        if (status !== visualSource || evolutionState !== reasonEvolution || reserveState !== reasonReserve) {
            if (status !== visualSource) visual = StarLifterVisualState.load(status)
            visualSource = status; reasonEvolution = evolutionState; reasonReserve = reserveState
            reasons = terminal.workbenchReasons()
            reason = StarLifterTerminalView.joinWorkbenchReasons(reasons)
        }
        val tick = StarLifterTerminalView.frameTick(partial)
        val state = terminal.fullObservationStatus(tick)
        val statusInk = stateColor(status, tick)
        val statusSummary = if (reasons.isEmpty()) state
            else StellarEngineeringInspection.readout("blocked_count", state, reasons.size)
        val dock = dockActions()
        StarLifterTerminalPreview.profile("WorkbenchLayout").use {
            layout = ordinaryLayout
            updateLayout(dock)
            val footprint = StellarNativeNotice.size(client.toasts)
            if (ordinaryLayout !== layout || measuredNoticeLayout == null || nativeNoticeSize != footprint) {
                ordinaryLayout = layout
                nativeNoticeSize = footprint
                val width = (footprint ushr 8).coerceAtMost(owner.width)
                nativeNotice = if (width == 0) null else WorkbenchArea(owner.width-width, 0, width, footprint and 255)
                val safe = nativeNotice?.let(ordinaryLayout::excluding) ?: ordinaryLayout
                measuredNoticeLayout = safe
                nextNoticeArea = safe.cultureNotice(owner.width, font.lineHeight)?.takeUnless { nativeNotice?.overlaps(it) == true }
                reservedNoticeLayout = nextNoticeArea?.let(safe::withCultureNotice)
            }
            layout = measuredNoticeLayout ?: ordinaryLayout
            cultureNoticeArea = if (mayShowCultureNotice() &&
                com.dishanhai.gt_shanhai.client.culture.CultureClient.hasVisibleNotice()) nextNoticeArea else null
            if (cultureNoticeArea != null) reservedNoticeLayout?.let { layout = it }
            val inventoryVisible = layout.inventory.height > 0 && confirmation == null && !dockedDrawerVisible() &&
                (openDrawer || drawer.running())
            frame.layoutWorkbenchInventory(layout.inventory, inventoryVisible, openDrawer)
        }
        val structure = sync.group("structure")
        val observing = page == Page.OVERVIEW
        val diagnostic = page == Page.DIAGNOSTIC
        if (diagnostic && locateFault && (!located(structure) || structure.getLong("pos") != locatedFaultPosition)) {
            locateFault = false
            cameras.getValue(Page.DIAGNOSTIC).reset(now)
        }
        val camera = cameras[page].takeIf { StarLifterVisual.PREVIEW.enabled() }
        val cueAge = now - outlineStarted
        val cueRing = if (observing && !isolatedRing && !reduced && outlineCue == "rings" && cueAge in 0..1_319 &&
            WorkbenchEffect.SCENE_RESPONSE.enabled()) (cueAge / 330).toInt() else -1
        if (cueRing >= 0 && cueRing != sweptRing) terminal.restartRingScan()
        sweptRing = cueRing
        val environment = when (page) {
            Page.RENDER -> settingsPreview(layout.workspace.inset(3)) ?: layout.workspace
            Page.DIAGNOSTIC -> diagnosticViewport(layout.workspace.inset(3))
            else -> layout.workspace
        }
        scene.draw(g, owner.width, owner.height, environment, mouseX, mouseY, partial, tick, now,
            StellarWorkbenchScene.Framing.entries[page.ordinal], camera, backgroundStill, reduced,
            if (cueRing >= 0) cueRing else selectedRing,
            observing && isolatedRing && selectedRing >= 0, if (observing && exploded) 1f else 0f,
            if (observing || diagnostic && !compareStandard)
                transparency.sample(now, reduced) * (if (diagnostic) .24f else 1f) else 0f,
            diagnostic && compareStandard,
            if (!focusMode && located(structure) && (diagnostic && locateFault || (diagnostic || observing) && hudLayer and 8 != 0))
                terminal.workbenchFault(structure) else null,
            visual, status.getFloat("heading"), mode == WorkbenchMode.PROFESSIONAL, scenePointer, now - lastActivity,
            confirmation == null && !dockedDrawerVisible(), showStellarShell)
        val modal = confirmation
        if (modal != null || dockedDrawerVisible()) {
            this.mouseX = -1
            this.mouseY = -1
        }
        val emblem = drawHeader(g, statusSummary, statusInk)
        if (!focusMode) drawSweep(g, layout.header, now - enteredAt, 340, MUTED)
        drawNavigation(g)
        drawWorkspace(g, partial, tick)
        if (dockedDrawerVisible()) {
            this.mouseX = mouseX
            this.mouseY = mouseY
            val shade = if (reduced) 156 else (88 + 68 * ((now - inspectorOpenedAt) / 180f).coerceIn(0f, 1f)).roundToInt()
            fill(g, layout.workspace, (shade shl 24) or 0x070c14)
        }
        layout.inspector?.let { drawInspector(g, it, tick, statusSummary, statusInk) }
        layout.inspectorHandle?.let {
            val active = splitDrag != null || it.contains(mouseX.toDouble(), mouseY.toDouble())
            val x = it.x + it.width / 2
            val y = it.y + it.height / 2
            g.vLine(x, y - 12, y + 12, if (active) INK else MUTED)
        }
        drawDock(g, dock)
        if (modal == null && !dockedDrawerVisible() && !status.getBoolean("work") &&
            PersonnelTraining.guides("stellar_training_start")) {
            buttons.lastOrNull { it.id == "dock.power" && it.action != null }?.shape?.outline(g, .5f, .85f, GOLD)
        }
        this.mouseX = mouseX
        this.mouseY = mouseY
        if (modal != null) {
            buttons.clear()
            tooltip = emptyList()
            drawModal(g, modal)
        }
        val focusTarget = buttons.firstOrNull { it.id == focus && keyboardVisible(it, includeClipped = true) }
        if (focusTarget == null) changeFocus(null)
        else if (focusVisible && keyboardVisible(focusTarget)) with(focusTarget.shape) {
            TerminalActionStyle.focus(g, x(), y(), width(), height(), radius())
        }
        if (pressed in sliders && !sliderAvailable(pressed)) cancelPress()
        val hovered = hit(mouseX.toDouble(), mouseY.toDouble())?.id
        if (hovered != hoveredControl) {
            hoveredControl = hovered
            hoveredSince = now
        }
        val emblemHovered = emblem.contains(mouseX.toDouble(), mouseY.toDouble()) &&
            hovered == "terminal.emblem"
        val cultureHint = personality.hover(emblemHovered, now)
        if (tooltip.isEmpty() && cultureHint != null) tooltip = listOf(cultureHint)
        if (ambientAllowed()) {
            observationReceipts()
            if (!joined) {
                joined = true
                observationEvent(Event.TERMINAL_JOIN)
            }
            if (!idleNotice && now - lastActivity >= 180_000) {
                idleNotice = true
                observationEvent(Event.IDLE)
            }
            if (deviceArea?.contains(mouseX.toDouble(), mouseY.toDouble()) == true && hovered == null) {
                if (hoveredDeviceSince == 0L) hoveredDeviceSince = now
                if (!deviceRemark && now - hoveredDeviceSince >= 3_000) {
                    deviceRemark = true
                    observationEvent(Event.REMARK)
                }
            } else {
                hoveredDeviceSince = 0L
                deviceRemark = false
            }
            drawSceneFeedback(g, mouseX, mouseY, emblem)
        } else {
            hoveredDeviceSince = 0L
            deviceRemark = false
        }
        controlMotion.end()
    }

    private fun drawHeader(g: GuiGraphics, statusSummary: Component, ink: Int): WorkbenchArea {
        val area = layout.header
        if (area.width < 116 || area.height < 24) return WorkbenchArea(0, 0, 0, 0)
        val controlWidth = if (focusMode) 2 * 22 else 4 * 22
        val controls = WorkbenchArea(area.right - controlWidth - 3, area.y + 4, controlWidth, 18)
        val emblem = WorkbenchArea(area.x + 6, area.y + 5, 17, 17)
        if (focusMode) {
            glass(g, controls.inset(-3), Material.CLEAR)
        } else {
            glass(g, area)
            val wide = area.height == 37 && area.width >= 430
            val statusWidth = if (wide) (area.width / 3).coerceIn(140, 310) else area.width - 12
            val statusBox = WorkbenchArea(if (wide) controls.x - statusWidth - 5 else area.x + 6,
                if (wide) area.y + 3 else area.bottom - 19, statusWidth, 15)
            val titleX = area.x + 26
            val titleWidth = ((if (wide) statusBox.x else controls.x) - titleX - 5).coerceAtLeast(1)
            line(g, work("title"), titleX, area.y + 5, titleWidth, INK, Role.TITLE, 11)
            val clock = sync.group("engineeringClock")
            val device = if (clock.contains("pos", 4)) StellarEngineeringInspection.readout("star_id_chip",
                terminal.workbenchDevice(), BlockPos.of(clock.getLong("pos")).toShortString()) else terminal.workbenchDevice()
            if (wide || area.height >= 44) {
                line(g, device, titleX, area.y + 16, titleWidth, MUTED)
                deviceArea = WorkbenchArea(titleX, area.y + 16, minOf(titleWidth, font.width(device)), 9)
            }
            if (deviceArea?.contains(mouseX.toDouble(), mouseY.toDouble()) == true && clock.contains("pos",4))
                tooltip = listOf(StellarEngineeringInspection.readout("site", clock.getString("dimension"),
                    BlockPos.of(clock.getLong("pos")).toShortString()))
            button(g, "status", statusBox, statusSummary, "status_orbit", color = ink,
                intent = "conditions", detail = reason, action = ::openConditions)
            // A live fault remains visible in still mode and does not restart a flash on each snapshot.
            if (ink == WARNING || ink == FAULT) g.fill(statusBox.x + 3, statusBox.bottom - 2, statusBox.x + 13,
                statusBox.bottom - 1, ink)
            val evo = sync.group("evolution")
            val link = sync.group("link").getString("state")
            if (wide) {
                line(g, work("brand"), titleX, area.y + 26, titleWidth, GOLD)
                val available = statusBox.width - 4
                val resonance = link.takeUnless(String::isEmpty)?.let { t("link.$it") }
                val readOnly = sync.ready() && !sync.controlsAllowed()
                var next = statusBox.x + 2
                if (readOnly) {
                    // Access is information, not a disabled imitation of the power command.
                    val text = work("receipt.read_only")
                    val bounds = WorkbenchArea(next, area.y + 22, minOf(available, font.width(text) + 2), 11)
                    line(g, text, bounds.x, bounds.y, bounds.width, MUTED)
                    if (bounds.contains(mouseX.toDouble(), mouseY.toDouble())) tooltip = listOf(t("action.read_only"))
                    next += bounds.width + 6
                }
                resonance?.let {
                    val bounds = WorkbenchArea(next, area.y + 22, (statusBox.right - next).coerceAtLeast(0), 11)
                    control("status.link", bounds, it) { select(Page.LINK) }
                    line(g, it, bounds.x, bounds.y, bounds.width - 3, VIOLET)
                }
                if (sync.ready()) {
                    val tier = if (evo.contains("stage")) t("evolution.stage", StellarEvolutionCommands.stageName(evo.getInt("stage")),
                        StellarEvolutionCommands.stageName(evo.getInt("operating"))) else t("evolution.tree.system.tier", visual.engineeringTier())
                    val bounds = WorkbenchArea(controls.x, area.y + 25, controls.width, 10)
                    control("status.tier", bounds, tier) { select(Page.STAR) }
                    line(g, tier, bounds.x, bounds.y, bounds.width, MUTED)
                }
            }
        }
        BrandClient.draw(g, BrandRegistry.STELLAR, emblem.x.toFloat(), emblem.y.toFloat(), emblem.width.toFloat())
        control("terminal.emblem", emblem, work("brand")) {
            if (ambientAllowed()) personality.emblem(motion().nowMs())?.let(::showCue)
        }
        fun slot(index: Int) = WorkbenchArea(controls.x + index * 22, controls.y, 19, controls.height)
        button(g, "mode", slot(0), work("mode.${mode.name.lowercase(Locale.ROOT)}"), "workbench_panels", false, focusMode) {
            setMode(when (mode) {
                WorkbenchMode.STANDARD -> WorkbenchMode.PROFESSIONAL
                WorkbenchMode.PROFESSIONAL -> WorkbenchMode.IMMERSIVE
                WorkbenchMode.IMMERSIVE -> WorkbenchMode.STANDARD
            })
        }
        if (focusMode) {
            button(g, "return", slot(1), t("fullscreen.exit"), "fullscreen", false) { exit() }
        } else {
            button(g, "settings", slot(1), Page.RENDER.label, "render", false) { select(Page.RENDER) }
            button(g, "return", slot(2), t("fullscreen.exit"), "fullscreen", false) { exit() }
            button(g, "leave", slot(3), work("close"), "close", false) { if (frame.checkInventoryIdle()) owner.onClose() }
        }
        return emblem
    }

    private fun drawNavigation(g: GuiGraphics) {
        val area = layout.navigation
        if (area.height <= 0 || area.width <= 0) return
        glass(g, area)
        val step = NAV_STEP
        val top = area.y + NAV_HEADER
        navScroll = navScroll.coerceIn(0, (NAV_HEIGHT - area.height).coerceAtLeast(0))
        val selected = selection.sample(now, reduced).roundToInt()
        button(g, "nav", WorkbenchArea(area.x + 2, area.y + 2, area.width - 4, 15), navigationLabel(), "workbench_panels", false, compact) {
            cycleNavigation()
        }
        clip(g, WorkbenchArea(area.x, top, area.width, (area.bottom - top).coerceAtLeast(0))) {
            fun row(action: Shortcut, offset: Int, selected: Boolean = false) {
                val y = top + offset - navScroll
                val bounds = WorkbenchArea(area.x + 4, y, area.width - 7, step - 2)
                if (y >= top && y + step <= area.bottom) {
                    button(g, action.id, bounds, action.label, action.icon, layout.labels, selected,
                        navigationY = offset, action = action.action)
                } else {
                    control(action.id, bounds, navigationY = offset, visible = false, action = action.action)
                }
            }
            for (target in Page.entries.take(Page.NETWORK.ordinal)) {
                row(Shortcut("nav.${target.icon}", target.icon, target.label) { select(target) }, target.ordinal * step, target == page)
            }
            if (page != Page.NETWORK) fill(g, WorkbenchArea(area.x + 1, top + selected * step / 100 - navScroll + 2, 2, step - 5), MUTED)
            val servicesTop = top + Page.NETWORK.ordinal * step + 5 - navScroll
            val services = serviceActions()
            if (servicesTop - 3 in top until area.bottom) g.hLine(area.x + 5, area.right - 6, servicesTop - 3, RULE)
            services.forEachIndexed { index, action -> row(action, (Page.NETWORK.ordinal + index) * step + 5) }
        }
    }

    private fun drawWorkspace(g: GuiGraphics, partial: Float, tick: Double) {
        val area = layout.workspace
        if (area.width < 16 || area.height < 14) return
        val body = area.inset(3)
        pageContent = 0
        pageViewport = body.height
        if (body.height < 12) return
        clip(g, body) {
            if (focusMode) {
                drawModel(g, body, partial, tick, true)
                cameraTools(g, body, false)
                return@clip
            }
            when (page) {
                Page.OVERVIEW -> observe(g, body, partial, tick)
                Page.STAR -> stellar(g, body, partial, tick)
                Page.EXTRACTION -> extraction(g, body, partial, tick)
                Page.LINK -> resonance(g, body)
                Page.DIAGNOSTIC -> diagnostic(g, body, partial, tick)
                Page.POWER -> controls(g, body)
                Page.RENDER -> settings(g, body, partial, tick)
                Page.NETWORK -> network(g, body)
            }
        }
        // Mark the page change without dimming the central star, controls or live readings.
        val pageInk = (128 * feedbackMotion.pageAccent(now, !animateAccents)).roundToInt()
        if (pageInk > 0) g.fill(body.x, body.y, minOf(body.right, body.x + 32), body.y + 1,
            (pageInk shl 24) or (INK and 0xffffff))
    }

    private fun dockActions(): List<Shortcut> {
        val working = sync.group("status").getBoolean("work")
        val offerConditions = workBlocker(sync.group("status")) != null
        val conditions = Shortcut("conditions", "diagnostic", StellarEngineeringInspection.readout("inspect_conditions"), ::openConditions)
        val primary = if (offerConditions) conditions else
            Shortcut("power", if (working) "pause" else "play", workLabel(working)) { toggleWork(working) }
        val inventory = Shortcut("inventory", "inventory", work("inventory"), ::toggleInventory)
        val research = researchShortcut("research", "dock.research")
        return if (focusMode) listOf(primary, research, inventory) else buildList {
            add(primary)
            add(research)
            add(Shortcut("recipe", "recipe", work("recipes")) { if (frame.checkInventoryIdle()) StarLifterTerminalView.openRecipes() })
            if (!offerConditions) add(Shortcut("diagnostic", "diagnostic", Page.DIAGNOSTIC.label, ::openConditions))
            add(Shortcut("archive", "archive", t("overview.events"), terminal::openEventLog))
            add(Shortcut("workbench_panels", "workbench_panels", work("inspector"), ::toggleInspector))
            add(inventory)
        }
    }

    private fun openConditions() {
        if (!frame.checkInventoryIdle()) return
        if (focusMode) setMode(WorkbenchMode.STANDARD)
        select(Page.DIAGNOSTIC)
        val input = measured ?: return
        if (measure(input, true).inspectorDrawer) drawerInspectorOpen = true
        hiddenInspectors.remove(pageKey)
        inspectorScroll = 0
        savePageLayouts()
    }

    private fun dockButtonWidth(action: Shortcut) = when (action.id) {
        "power" -> (maxOf(font.width(workLabel(true)), font.width(workLabel(false))) + 25).coerceIn(80, 158)
        "conditions" -> (font.width(action.label) + 27).coerceIn(76, 158)
        else -> 25
    }

    private fun drawDock(g: GuiGraphics, actions: List<Shortcut>) {
        val area = layout.dock
        glass(g, area)
        val available = (area.width - 8).coerceAtLeast(0)
        val preferred = actions.sumOf(::dockButtonWidth)
        var used = 0
        for (action in actions) {
            val x = area.x + 4 + used * available / preferred
            used += dockButtonWidth(action)
            val width = (area.x + 4 + used * available / preferred - x - 2).coerceAtLeast(0)
            val bounds = WorkbenchArea(x, area.y + 3, width, 18)
            when (action.id) {
                "power" -> {
                    val status = sync.group("status")
                    val receipt = receipt(Command.WORK)
                    val blocked = workBlocker(status)
                    button(g, "dock.power", bounds, action.label, action.icon,
                        primary = true, face = receipt?.short ?: blocked?.first ?: action.label, status = receipt?.state ?: State.IDLE,
                        intent = status.getBoolean("work"), detail = receipt?.message ?: blocked?.second,
                        material = if (blocked == null) Material.ENERGY_GLASS else Material.DISABLED_GLASS,
                        responseSince = receipt?.since,
                        action = action.action.takeIf { blocked == null && receipt?.state != State.PROCESSING })
                }
                "conditions" -> button(g, "dock.conditions", bounds, action.label, action.icon,
                    primary = true, material = Material.ENERGY_GLASS, face = StellarEngineeringInspection.readout("conditions_short"),
                    detail = workBlocker(sync.group("status"))?.second, action = action.action)
                "recipe" -> {
                    val available = StarLifterTerminalView.recipesAvailable()
                    button(g, "dock.recipe", bounds, action.label, action.icon, labels = width >= 72,
                        detail = recipeUnavailable().takeUnless { available }, action = action.action.takeIf { available })
                }
                else -> button(g, "dock.${action.id}", bounds, action.label, action.icon, width >= 72,
                    action.id == "inventory" && openDrawer || action.id == "workbench_panels" && layout.inspector != null,
                    action = action.action)
            }
        }
        val inventory = layout.inventory
        if (inventory.height > 0) {
            glass(g, inventory, Material.INVENTORY)
            val center = inventory.x + inventory.width / 2
            fill(g, WorkbenchArea(center - 16, inventory.y + 2, 32, 2), RULE)
            button(g, "inventory.pin", WorkbenchArea(inventory.right - 24, inventory.y + 5, 19, 16), work("pin"),
                "locate", false, ShanhaiUiClientConfig.starLifterWorkbenchInventoryPinned()) {
                ShanhaiUiClientConfig.setStarLifterWorkbenchInventoryPinned(!ShanhaiUiClientConfig.starLifterWorkbenchInventoryPinned())
            }
        }
    }

    private fun observe(g: GuiGraphics, area: WorkbenchArea, partial: Float, tick: Double) {
        val model = WorkbenchArea(area.x, area.y + 20, area.width, (area.height - 20).coerceAtLeast(0))
        drawModel(g, model, partial, tick, false)
        cameraTools(g, area, true)
        if (area.width >= 155 && area.height >= 100 && sync.ready()) drawEngineeringStrip(g, area)
    }

    /** A low edge strip, not a replacement for the physical scene. All three readouts navigate to their source. */
    private fun drawEngineeringStrip(g: GuiGraphics, area: WorkbenchArea) {
        val evo = sync.group("evolution")
        if (!evo.contains("remaining", 8)) return
        val clock = sync.group("engineeringClock")
        val receipt = sync.group("engineeringStats")
        val cols = if (area.width >= 256) 3 else 2
        val w = minOf(area.width - 8, cols * 116)
        val strip = WorkbenchArea(area.x + (area.width - w)/2, area.bottom-28, w, 25)
        glass(g, strip, Material.DENSE)
        fun column(i: Int, key: String, value: String?, unit: String, destination: Page, ink: Int) {
            val a = WorkbenchArea(strip.x + i*w/cols + 2, strip.y+1, w/cols-4, 23)
            val title = StellarEngineeringInspection.readout(key)
            line(g, title, a.x+2, a.y+1, a.width-4, MUTED)
            val exact = value?.toBigIntegerOrNull()
            val short = if (exact == null) StellarEngineeringInspection.readout("no_data") else Component.literal(display(exact)+unit)
            line(g, short, a.x+2, a.y+12, a.width-4, if (exact == null) MUTED else ink)
            control("engineering.strip."+key, a, title) { select(destination) }
            if (a.contains(mouseX.toDouble(),mouseY.toDouble())) tooltip = listOf(title,
                if (exact == null) short else Component.literal(exact.toString()+unit))
        }
        column(0, "kpi_reserve", evo.getString("accessible"), " SU", Page.STAR, GOLD)
        val available = receipt.contains("since",4) && receipt.getLong("since") >= 0
        column(1, "kpi_cycles", if (available) receipt.getString("cycles") else null, "", Page.EXTRACTION, CYAN)
        if (cols == 3) column(2, "kpi_energy", if(clock.contains("tick",4)) evo.getString("energyBuffered") else null, " EU", Page.POWER, INK)
    }

    private fun drawModel(g: GuiGraphics, area: WorkbenchArea, partial: Float, tick: Double, star: Boolean) {
        if (area.height < 12 || area.width < 12) return
        viewport = area
        if (!sync.ready() || !StarLifterVisual.PREVIEW.enabled()) {
            line(g, t(if (sync.ready()) "visual.preview_off" else "sync"), area.x + 8, area.y + area.height / 2, area.width - 16, MUTED)
            return
        }
        val camera = cameras.getValue(page)
        val guideAlpha = guideOpacity.sample(now, reduced).coerceIn(0f, 1f)
        if (guideAlpha >= .02f) {
            val cx = area.x + area.width / 2
            val cy = area.y + area.height / 2
            val grid = ((48 * guideAlpha).roundToInt() shl 24) or 0x476078
            val axes = ((112 * guideAlpha).roundToInt() shl 24) or 0x476078
            for (x in (cx - area.width / 2 / 32 * 32)..<area.right step 32) g.vLine(x, area.y, area.bottom - 1, grid)
            for (y in (cy - area.height / 2 / 32 * 32)..<area.bottom step 32) g.hLine(area.x, area.right - 1, y, grid)
            g.vLine(cx, area.y, area.bottom - 1, axes)
            g.hLine(area.x, area.right - 1, cy, axes)
            if (area.height >= 30) line(g, work("camera.coordinates", (camera.yaw() * 57.2958).roundToInt(),
                (camera.pitch() * 57.2958).roundToInt(), (visual.ring().loadAt(tick) * 100).roundToInt()),
                area.x + 4, area.bottom - 11, area.width - 8, ((255 * guideAlpha).roundToInt() shl 24) or (MUTED and 0xffffff))
        }
    }

    private fun drawSceneFeedback(g: GuiGraphics, x: Int, y: Int, emblem: WorkbenchArea) {
        val age = now - outlineStarted
        if (outlineCue == "emblem" && age in 0..640) {
            geometry(emblem, Material.CLEAR).outline(g, .5f, .75f, fadeCue(GOLD, age))
        }
        val area = viewport?.takeIf { it.width >= 16 && it.height >= 12 } ?: return
        val projectedStar = if (WorkbenchEffect.SCENE_RESPONSE.enabled() && outlineCue == "stellar" && age in 0..640)
            StarLifterTerminalPreview.workbenchStellarCenter() else null
        if (projectedStar != null) clip(g, area) {
            val size = if (reduced) 24 else 20 + (age / 24).toInt()
            val px = (projectedStar.x * owner.width).roundToInt() - size / 2
            val py = (projectedStar.y * owner.height).roundToInt() - size / 2
            StarLifterTerminalGlyphs.draw(g, "stellar_observation_ripple", px, py, size, fadeCue(CYAN, age))
        }
        if (hudLayer != 0 && !focusMode && confirmation == null && !openDrawer)
            StarLifterTerminalPreview.profile("TelemetryHUD").use { drawEngineeringAnchors(g, area) }
        if (!sceneInput(x.toDouble(), y.toDouble())) return
        val part = StarLifterTerminalPreview.pickWorkbenchTarget(x.toFloat() / owner.width, y.toFloat() / owner.height) ?: return
        if (part.ring() < 0) {
            if (page == Page.STAR && !showStellarShell) {
                if (!focusMode && hudLayer and 2 == 0) stellarEdgeCaption(g, area, t("preview.surface"), CYAN)
            } else if (!focusMode && tooltip.isEmpty()) tooltip = listOf(t("preview.surface"))
        } else if (page != Page.STAR && !focusMode) clip(g, area) {
            val label = work("camera.ring_surface", part.ring() + 1, work("surface.${part.surface().name.lowercase(Locale.ROOT)}"))
            val labelWidth = (font.width(label) + 8).coerceAtMost(area.width - 8)
            val left = if (x + labelWidth + 14 <= area.right) x + 9 else x - labelWidth - 9
            val box = WorkbenchArea(left.coerceIn(area.x + 4, area.right - labelWidth - 4),
                (y - 6).coerceIn(area.y, area.bottom - 12), labelWidth, 12)
            val edge = if (box.x > x) box.x else box.right
            g.hLine(minOf(x, edge), maxOf(x, edge), y, GOLD)
            glass(g, box, Material.DENSE)
            line(g, label, box.x + 4, box.y + 2, box.width - 8, GOLD)
        }
    }

    /** Keep each stellar caption outside the real photosphere and within the unoccluded workspace. */
    private fun stellarEdgeCaption(g: GuiGraphics, area: WorkbenchArea, text: Component, ink: Int) {
        val center = StarLifterTerminalPreview.workbenchStellarCenter() ?: return
        val edge = StarLifterTerminalPreview.workbenchStellarUpperRight() ?: return
        val cx = (center.x * owner.width).roundToInt()
        val cy = (center.y * owner.height).roundToInt()
        val rx = ((edge.x - center.x) * owner.width).roundToInt()
        val ry = ((center.y - edge.y) * owner.height).roundToInt()
        val mark = StellarEngineeringInspection.outsideSurface(area, cx, cy, rx, ry, font.width(text) + 8) ?: return
        g.fill(mark.x, mark.y, mark.right, mark.bottom, 0xdc111f2e.toInt())
        line(g, text, mark.x + 4, mark.y + 2, mark.width - 8, ink)
    }

    private fun drawEngineeringAnchors(g: GuiGraphics, area: WorkbenchArea) {
        if (StarLifterTerminalPreview.workbenchView() == null) return
        val occupied = ArrayList<WorkbenchArea>(5)
        fun label(pos: org.joml.Vector3f?, text: Component, ink: Int) {
            if (pos == null || pos.z !in -1f..1f) return
            val px = (pos.x * owner.width).roundToInt()
            val py = (pos.y * owner.height).roundToInt()
            if (!area.contains(px.toDouble(), py.toDouble())) return
            val w = minOf(font.width(text) + 6, area.width / 2)
            val bx = if (px + w + 7 < area.right) px + 5 else px - w - 5
            val by = py - 13
            val box = WorkbenchArea(bx, by, w, 12)
            if (bx < area.x || box.right > area.right || by < area.y + 17 || box.bottom > area.bottom - 4 ||
                occupied.any { bx < it.right + 2 && box.right > it.x-2 && by < it.bottom+2 && box.bottom > it.y-2 }) return
            occupied += box
            val alphaInk = (ink and 0xffffff) or ((hudOpacity * 255 / 100) shl 24)
            g.fill(box.x, box.y, box.right, box.bottom, ((hudOpacity * 215 / 100) shl 24) or 0x13202d)
            g.fill(px-1, py-1, px+2, py+2, alphaInk)
            g.hLine(minOf(px, if (bx > px) bx else box.right), maxOf(px, if (bx > px) bx else box.right), py-1, alphaInk)
            line(g, text, bx+3, by+2, w-6, alphaInk)
        }
        if (hudLayer and 2 != 0) {
            val evo = sync.group("evolution")
            val center = StarLifterTerminalPreview.workbenchStellarCenter()
            if (evo.hasUUID("star") && center != null && StarLifterTerminalPreview.pickWorkbenchTarget(center.x,center.y)?.ring() == -1) {
                val info = StellarEngineeringInspection.readout("star_id_chip", localizedStarType(evo), evo.getUUID("star").toString().take(8))
                if (page == Page.STAR && !showStellarShell) stellarEdgeCaption(g, area, info, GOLD) else label(center, info, GOLD)
            }
        }
        if (hudLayer and 5 != 0) {
            val targets = if (selectedRing in 0..3) listOf(selectedRing) else if (area.width >= 245) listOf(0,1,2,3) else listOf(0,3)
            for (ring in targets) {
                val sample = if (hudLayer and 4 != 0) materialSamples(ring) else null
                if (hudLayer and 1 == 0 && sample == null) continue
                val badge = if (sample != null) StellarEngineeringInspection.readout("material_badge", ring + 1, sample[0], sample[1])
                    else t("preview.ring", ring+1)
                label(StarLifterTerminalPreview.workbenchRingAnchor(ring, hudAnchors), badge, if (sample == null) CYAN else GOLD)
            }
        }
    }

    private fun ringEngineeringRows(ring: Int, tick: Double): List<Pair<Component,Int>> = buildList {
        val view = StarLifterTerminalPreview.workbenchView()
        val geometry = StarLifterGeometry.RINGS[ring]
        if (view != null) {
            val period = if (geometry.spatialPeriod() == 0) geometry.rimPeriod() else geometry.spatialPeriod()
            val angle = if (geometry.spatialPeriod() == 0) geometry.rimDegrees(view.ringTicks()) else geometry.spatialDegrees(view.ringTicks())
            add(StellarEngineeringInspection.readout("ring_angle", String.format(Locale.ROOT, "%.1f", if (kotlin.math.abs(angle) < .05) 0.0 else angle.toDouble()),
                String.format(Locale.ROOT, "%.3f", (if (terminal.observationPaused()) 0.0 else 360.0*view.visual().ringSpeed(view.gameTick())/period).let { if (kotlin.math.abs(it) < .0005) 0.0 else it })) to CYAN)
        }
        val sample = materialSamples(ring)
        if (sample == null) add(StellarEngineeringInspection.readout("ring_unknown") to MUTED)
        else add(StellarEngineeringInspection.readout("ring_material", sample[0], sample[1], sample[2]) to GOLD)
        add(work("ring.global_load", (visual.ring().loadAt(tick)*100).roundToInt()) to MUTED)
    }

    private fun materialSamples(ring: Int): IntArray? {
        val atlas = StarLifterTerminalPreview.workbenchView()?.installation()?.materials() ?: return null
        if (atlas !== previousAtlas) {
            val stride = StarLifterMaterialLayout.SECTORS * StarLifterMaterialLayout.RING_SURFACES
            for (r in 0..3) {
                val sample = materialStats[r]; sample[0] = 5; sample[1] = 0; sample[2] = 0
                for (i in r*stride until minOf((r+1)*stride, atlas.size())) {
                    val tier = atlas.target(i)
                    if (tier > 0) { sample[0] = minOf(sample[0],tier); sample[1] = maxOf(sample[1],tier); sample[2]++ }
                }
            }
            previousAtlas = atlas
        }
        return materialStats[ring].takeIf { it[2] > 0 }
    }

    private fun fadeCue(ink: Int, age: Long): Int {
        val alpha = if (reduced) 120 else (180 * (1 - age / 640f)).roundToInt().coerceIn(0, 180)
        return (ink and 0xffffff) or (alpha shl 24)
    }

    private fun activity(at: Long = motion().nowMs()) {
        lastActivity = at
        idleNotice = false
    }

    private fun ambientAllowed() = sync.ready() && confirmation == null && !dockedDrawerVisible() &&
        sync.response(Command.WORK)?.pending() != true

    private fun observationEvent(event: Event, target: String = "") {
        if (!ambientAllowed()) return
        StarLifterTerminalPreview.profile("TerminalObservationEvent").use {
            personality.event(event, motion().nowMs(), target)?.let(::showCue)
        }
    }

    private fun showCue(cue: String) {
        if (cue.isEmpty()) return
        outlineCue = cue
        outlineStarted = motion().nowMs()
        if (cue == "rings" && WorkbenchEffect.SCENE_RESPONSE.enabled()) terminal.restartRingScan()
    }

    private fun observationReceipts() {
        sync.response(Command.STRUCTURE_CHECK)?.takeUnless { it.pending() || it.request() == lastStructureFeedback }?.let {
            lastStructureFeedback = it.request()
            if (it.successful()) observationEvent(Event.SCAN)
        }
        sync.response(Command.WORK)?.takeUnless { it.pending() || it.request() == lastWorkFeedback }?.let {
            lastWorkFeedback = it.request()
            if (!it.successful() && it.message() != "action.timeout") observationEvent(Event.REJECTED)
        }
    }

    private fun selectRing(ring: Int) {
        selectedRing = if (selectedRing == ring) -1 else ring
        terminal.restartRingScan()
        if (selectedRing >= 0) observationEvent(Event.RING, ring.toString())
    }

    private fun cameraTools(g: GuiGraphics, area: WorkbenchArea, rings: Boolean) {
        val camera = cameras.getValue(page)
        button(g, "camera.fit", WorkbenchArea(area.x, area.y, 18, 16), t("preview.fit"), "fit", false) { camera.reset(now) }
        button(g, "camera.pause", WorkbenchArea(area.x + 21, area.y, 18, 16),
            t(if (terminal.observationPaused()) "preview.play" else "preview.pause"),
            if (terminal.observationPaused()) "play" else "pause", false, terminal.observationPaused()) { terminal.toggleObservationPause() }
        val guides = guideOpacity.target() > 0f
        button(g, "camera.guide", WorkbenchArea(area.x + 42, area.y, 18, 16), work("camera.guides"), "chart", false, guides) {
            guideOpacity.animateTo(if (guides) 0f else 1f, motion().nowMs())
        }
        button(g, "camera.focus", WorkbenchArea(area.x + 63, area.y, 18, 16),
            t(if (focusMode) "preview.exit" else "preview.immersive"), "fullscreen", false, focusMode) {
            setMode(if (focusMode) beforeImmersion else WorkbenchMode.IMMERSIVE)
        }
        if (page == Page.STAR && area.width >= 105) {
            button(g, "camera.shell", WorkbenchArea(area.x + 87, area.y, 18, 16),
                StellarEngineeringInspection.readout("stellar_shell"), "overview", false, showStellarShell,
                detail = StellarEngineeringInspection.readout(if (!sync.group("status").getBoolean("formed"))
                    "ring_unverified" else if (StarLifterTerminalPreview.workbenchView()?.installation() != null)
                    "ring_measured" else "ring_certified")) {
                showStellarShell = !showStellarShell
            }
        }
        if (rings && area.width >= 172) {
            button(g, "camera.star", WorkbenchArea(area.x + 88, area.y, 17, 16), t("preview.focus_star"), "star", false,
                action = { selectedRing = -1; camera.fit(now) })
            for (i in 0..3) button(g, "camera.ring.$i", WorkbenchArea(area.x + 106 + i * 16, area.y, 15, 16),
                t("preview.ring", i + 1), "", selected = selectedRing == i, face = Component.literal((i + 1).toString())) {
                selectRing(i)
            }
        }
        val layersX = if (rings) 232 else if (page == Page.STAR) 108 else 85
        if (layersX + 18 <= area.width) {
            val label = StellarEngineeringInspection.readout("hud_layer", if (hudLayer >= 4)
                StellarEngineeringInspection.readout("hud_count", Integer.bitCount(hudLayer)) else
                StellarEngineeringInspection.readout(listOf("hud_off", "hud_rings", "hud_star", "hud_both")[hudLayer]))
            button(g, "camera.layers", WorkbenchArea(area.x + layersX, area.y, 18, 16),
                label, "chart", false, hudLayer != 0, detail = StellarEngineeringInspection.readout("hud_opacity", hudOpacity)) {
                if (net.minecraft.client.gui.screens.Screen.hasShiftDown()) hudOpacity = if (hudOpacity <= 50) 100 else hudOpacity - 25
                else hudLayer = (hudLayer and 12) or ((hudLayer + 1) and 3)
                savePageLayouts()
            }
        }
        if (rings && area.width >= 232) {
            button(g, "camera.isolate", WorkbenchArea(area.x + 172, area.y, 17, 16), t("preview.isolate_ring"), "ring", false,
                isolatedRing, action = if (selectedRing < 0) null else ({
                    isolatedRing = !isolatedRing
                    fadeWorkspace()
                }))
            button(g, "camera.explode", WorkbenchArea(area.x + 191, area.y, 17, 16), t("preview.exploded"), "workbench_panels", false,
                exploded) {
                exploded = !exploded
                fadeWorkspace()
            }
            button(g, "camera.translucent", WorkbenchArea(area.x + 210, area.y, 17, 16), t("preview.transparent"), "orthographic", false,
                transparency.target() > 0) { transparency.animateTo(if (transparency.target() > 0) 0f else 1f, now) }
        }
    }

    private fun stellar(g: GuiGraphics, area: WorkbenchArea, partial: Float, tick: Double) {
        val actions = stellarActions()
        val columns = if (area.width >= 270) 3 else 2
        val shelf = ((actions.size + columns - 1) / columns) * 24
        val modelHeight = (area.height - shelf - 21).coerceAtLeast(0)
        val model = WorkbenchArea(area.x, area.y + 20, area.width, modelHeight)
        drawModel(g, model, partial, tick, true)
        cameraTools(g, area, false)
        val cell = area.width / columns
        for ((index, action) in actions.withIndex()) {
            val y = model.bottom + 2 + index / columns * 24
            if (y + 21 > area.bottom) break
            val bounds = WorkbenchArea(area.x + index % columns * cell, y, cell - 4, 21)
            val captureBlocked = action.id == "reserve" && terminal.captureBlocked()
            button(g, action.id, bounds, action.label, action.icon, cell >= 56, material = Material.DENSE,
                color = if (captureBlocked) WARNING else CYAN,
                detail = if (captureBlocked) StellarCaptureSupply.recoveryHint(sync.evolvedCapture()) else null,
                action = action.action)
        }
    }

    private data class Shortcut(val id: String, val icon: String, val label: Component, val action: () -> Unit)

    private fun researchShortcut(id: String, controlId: String = id) = Shortcut(id, "chart", t("evolution.tree.title")) {
        researchEntry = controlId
        terminal.openResearchWorkspace(false)
    }

    private fun stellarActions() = listOf(
        researchShortcut("research"),
        Shortcut("cert", "diagnostic", t("evolution.engineering.title")) { terminal.openCertification("") },
        Shortcut("network", "link", t("evolution.network.title")) { select(Page.NETWORK) },
        Shortcut("reserve", "power", t("capture.supply"), ::openCaptureSupply),
    )

    private fun serviceActions() = listOf(
        researchShortcut("nav.research"),
        Shortcut("training", "overview", t("evolution.orientation.entry"), terminal::openOrientation),
        Shortcut("knowledge", "archive", work("knowledge")) { terminal.openResearchReference(null) },
    )

    private fun extraction(g: GuiGraphics, area: WorkbenchArea, partial: Float, tick: Double) {
        val selection = terminal.plasmaSelection()
        if (selection.open) {
            plasmaPanel(g, area, selection)
            return
        }
        button(g, "plasma.open", WorkbenchArea(area.x, area.y, minOf(118, area.width), 16),
            t("plasma.title"), "", color = CYAN) {
            selection.show(sync.group("evolution"))
            fadeWorkspace()
        }
        if (area.height <= 20) return
        extractionResources(g, WorkbenchArea(area.x, area.y + 20, area.width, area.height - 20), partial, tick)
    }

    private fun plasmaPanel(g: GuiGraphics, area: WorkbenchArea, selection: StellarPlasmaSpectrum.Selection) {
        val state = sync.group("evolution")
        val target = selection.target()
        val response = sync.response(Command.EVOLUTION_RECIPE)
        val recipeReceipt = receipt(Command.EVOLUTION_RECIPE)
        val enabled = state.getBoolean("canManage") && sync.ready() && response?.pending() != true
        val left = area.x + 5
        val width = minOf(330, area.width - 10)
        if (width < 90) return
        val y = area.y
        val right = left + width
        val back = Component.translatable("gui.back")
        val queued = state.getString("plasmaQueued")
        val detail = selection.detail(sync.group("plasmaCatalog"))
        val panel = WorkbenchArea(area.x, y, width + 10, 115)
        glass(g, panel, Material.DENSE)
        recipeReceipt?.let { drawReceiptSweep(g, panel, it.since, it.state, receiptColor(it.state)) }
        line(g, t("plasma.title"), left, y + 5, width - 62, CYAN)
        button(g, "plasma.back", WorkbenchArea(right - 52, y + 1, 52, 16), back, "") {
            selection.open = false
            fadeWorkspace()
        }
        fun nav(id: String, top: Int, label: Component, step: (Int) -> Unit) {
            fun move(direction: Int) {
                val before = selection.target()
                step(direction)
                if (selection.target() != before) fadeWorkspace()
            }
            button(g, "plasma.$id.prev", WorkbenchArea(left, top, 17, 15), Component.literal("<"), "") { move(-1) }
            line(g, label, left + 22, top + 3, width - 44, CYAN)
            if (WorkbenchArea(left + 20, top, width - 40, 15).contains(mouseX.toDouble(), mouseY.toDouble())) tooltip = listOf(label)
            button(g, "plasma.$id.next", WorkbenchArea(right - 17, top, 17, 15), Component.literal(">"), "") { move(1) }
        }
        nav("group", y + 21, selection.group().label(), selection::changeGroup)
        val index = selection.position().toString() + "/" + selection.size()
        nav("target", y + 39, target.label().copy().append("  " + index), selection::changeTarget)
        line(g, if (queued.isEmpty()) t("plasma.active", StellarPlasmaSpectrum.name(state.getString("harvestId")))
            else t("plasma.queued", StellarPlasmaSpectrum.name(queued)), left, y + 58, width, INK)
        line(g, if (response != null && !response.successful()) t(response.message()) else detail, left, y + 72, width, MUTED)
        val half = (width - 4) / 2
        button(g, "plasma.apply", WorkbenchArea(left, y + 88, half, 17), t("plasma.apply"), "",
            detail = if (selection.available(state)) t("plasma.switch_help") else detail,
            action = if (enabled && selection.available(state)) ({
                sync.submit(Command.EVOLUTION_RECIPE, true, target.recipe().toString(), 1, 0)
                Unit
            }) else null)
        button(g, "plasma.restore", WorkbenchArea(left + half + 4, y + 88, half, 17), t("plasma.restore"), "",
            detail = t("plasma.switch_help"), action = if (enabled) ({
                sync.submit(Command.EVOLUTION_RECIPE, true, StellarHarvestRecipe.ID.toString(), 1, 0)
                Unit
            }) else null)
    }

    private fun extractionResources(g: GuiGraphics, area: WorkbenchArea, partial: Float, tick: Double) {
        var y = area.y
        val blockers = portBlockers()
        if (blockers.isNotEmpty() || reason != null) {
            val details = if (blockers.isEmpty()) listOfNotNull(reason) else blockers + work("resource.fix_ports")
            if (details.isEmpty()) return
            glass(g, WorkbenchArea(area.x, y, area.width, 29), Material.DENSE)
            line(g, t("recipe.missing_ports").takeIf { blockers.isNotEmpty() } ?: work("blocker"), area.x + 5, y + 3, area.width - 10, WARNING)
            line(g, details.first(), area.x + 5, y + 15, area.width - 10, INK)
            if (WorkbenchArea(area.x, y, area.width, 29).contains(mouseX.toDouble(), mouseY.toDouble())) tooltip = details
            y += 33
        }
        if (y + 34 > area.bottom) return
        val left = area.x
        val icons = listOf("inventory", "extraction", "workbench_panels", "chart", "overview")
        val names = listOf(t("recipe.filter_items"), t("recipe.filter_fluids"), work("resource.list"), work("resource.sort"), work("resource.preview"))
        val selected = listOf(resources.items, !resources.items, resources.list, resources.sorted, showExtractionPreview)
        val actions = listOf<() -> Unit>({ resources.items = true }, { resources.items = false }, { resources.list = !resources.list },
            { resources.sorted = !resources.sorted }, { showExtractionPreview = !showExtractionPreview })
        for (i in icons.indices) button(g, "resource.$i", WorkbenchArea(left + i * 20, y, 18, 16), names[i], icons[i], false, selected[i]) {
            if (i >= 2 || !selected[i]) {
                actions[i]()
                fadeWorkspace()
            }
        }
        val searchBounds = WorkbenchArea(left + 103, y, area.width - 103, 16)
        if (searchBounds.width >= 28) {
            drawSearchPlate(g, searchBounds, search.isFocused)
            search.x = searchBounds.x + 5
            search.y = searchBounds.y + 4
            search.width = searchBounds.width - 10
            if (search.value.isEmpty() && !search.isFocused) line(g, work("resource.search"), search.x, search.y, search.width, MUTED)
            search.render(g, mouseX, mouseY, partial)
        }
        y += 20
        line(g, terminal.workbenchRecipeName(), area.x + 2, y, area.width - 4, CYAN)
        y += 12
        val progress = sync.group("progress")
        meter(g, WorkbenchArea(area.x, y, area.width, 2), progress.getInt("current"), progress.getInt("total"), CYAN)
        y += 6
        val previewHeight = if (showExtractionPreview && area.bottom - y >= 100) minOf(72, (area.bottom - y) / 4) else 0
        if (previewHeight > 0) drawModel(g, WorkbenchArea(area.x, y, area.width, previewHeight), partial, tick, false)
        y += previewHeight
        resources.draw(g, WorkbenchArea(area.x, y, area.width, (area.bottom - y).coerceAtLeast(0)), sync.recipe(),
            search.value, mouseX, mouseY)?.let { tooltip = it }
    }

    private fun portBlockers(): List<Component> {
        val evolution = sync.group("evolution")
        return buildList {
            if (evolution.getBoolean("missingFluidHatch")) add(t("recipe.missing_fluid_hatch"))
            if (evolution.getBoolean("missingItemBus")) add(t("recipe.missing_item_bus"))
            if (evolution.getBoolean("missingEnergyHatch")) add(t("recipe.missing_energy_hatch"))
            if (evolution.getBoolean("catalystMismatch")) add(t("recipe.catalyst_mismatch"))
        }
    }

    private fun resonance(g: GuiGraphics, area: WorkbenchArea) {
        val link = sync.group("link")
        val state = link.getString("state")
        val connected = state == "online" || state == "working"
        if (wasConnected == false && connected) connectionStarted = now
        wasConnected = connected
        if (area.height < 48) return
        val verticalAllowed = area.height >= 180
        val vertical = verticalAllowed && (verticalLinks || area.width < 188)
        val width = if (vertical) area.width else area.width / 3
        val points = List(3) { index ->
            if (vertical) area.x + 25 to area.y + 36 + index * 38
            else area.x + index * width + width / 2 to area.y + 35
        }
        if (verticalAllowed && area.width >= 188) {
            button(g, "link.layout", WorkbenchArea(area.right - 20, area.y, 20, 17), work("resonance.arrange"),
                "workbench_panels", false, verticalLinks) {
                verticalLinks = !verticalLinks
                fadeWorkspace()
            }
        }
        for (edge in 0..1) {
            val (x, y) = points[edge]
            val (nextX, nextY) = points[edge + 1]
            val linked = if (edge == 0) link.contains("pos") else connected
            val ink = if (!linked) RULE else if (selectedLink in edge..edge + 1) VIOLET else MUTED
            if (vertical) {
                g.pose().pushPose()
                g.pose().translate(x.toFloat(), y.toFloat(), 0f)
                g.pose().mulPose(com.mojang.math.Axis.ZP.rotationDegrees(90f))
                StarLifterTerminalGlyphs.draw(g, "network_edge", 0, -3, nextY - y, 6, ink, 0f)
                g.pose().popPose()
            } else StarLifterTerminalGlyphs.draw(g, "network_edge", x, y - 3, nextX - x, 6, ink, 0f)
        }
        val elapsed = if (connectionStarted == Long.MIN_VALUE) Long.MAX_VALUE else now - connectionStarted
        if (connected && !reduced && elapsed in 0..900) {
            val x = points.first().first + ((points.last().first - points.first().first) * elapsed / 900.0).roundToInt()
            val y = points.first().second + ((points.last().second - points.first().second) * elapsed / 900.0).roundToInt()
            fill(g, WorkbenchArea(x - 2, y - 1, 5, 3), INK)
        }
        val labels = listOf(Component.translatable("block.gt_shanhai.star_lifter"), work("resonance.core"), t("link.guixu"))
        val icons = listOf("overview", "link", "diagnostic")
        for (i in 0..2) {
            val (x, y) = points[i]
            button(g, "link.node.$i", WorkbenchArea(x - 14, y - 11, 28, 23), labels[i], icons[i], false,
                selectedLink == i, VIOLET) {
                if (selectedLink != i) fadeWorkspace()
                selectedLink = i
                inspectorScroll = 0
            }
            if (vertical) line(g, labels[i], x + 20, y - 4, area.right - x - 20, if (selectedLink == i) VIOLET else MUTED)
            else line(g, labels[i], area.x + width * i + 2, y + 17, width - 4, if (selectedLink == i) VIOLET else MUTED)
        }
        val detailTop = points.last().second + if (vertical) 17 else 29
        val detailBox = WorkbenchArea(area.x, detailTop, area.width, (area.bottom - detailTop).coerceAtLeast(0))
        if (detailBox.height > 0) {
            glass(g, detailBox, Material.FROSTED)
            clip(g, detailBox) { scrollRows(g, detailBox.inset(4), resonanceRows(link, state, true)) }
        }
    }

    private fun resonanceRows(link: net.minecraft.nbt.CompoundTag, state: String, instructions: Boolean): List<Pair<Component, Int>> = buildList {
        if (!instructions || layout.inspector == null || layout.inspectorDrawer) {
            when (selectedLink) {
                0 -> add(terminal.workbenchDevice() to MUTED)
                1 -> if (link.contains("pos")) add(t("link.address", link.getString("dimension"), BlockPos.of(link.getLong("pos")).toShortString()) to INK)
                2 -> if (link.contains("host")) add(t("link.host", BlockPos.of(link.getLong("host")).toShortString(),
                    t(if (link.getBoolean("hostFormed")) "state.formed" else "state.unformed")) to INK)
            }
        }
        if (!instructions) return@buildList
        add(t(if (sync.ready() && state.isNotEmpty()) "link.$state" else "sync") to VIOLET)
        if (state == "unbound") {
            add(work("resonance.step_controller") to INK)
            add(work("resonance.step_module") to INK)
        } else if (state in setOf("unavailable", "unloaded", "offline")) add(work("resonance.check.$state") to WARNING)
    }

    private var selectedStar = 0

    private fun network(g: GuiGraphics, area: WorkbenchArea) {
        val data = sync.group("evolutionNetwork")
        val evolution = sync.group("evolution")
        val stars = data.getList("stars", 10)
        val width = area.width / 2
        button(g, "network.back", WorkbenchArea(area.x, area.y, width - 3, 17), Page.STAR.label, "star") { select(Page.STAR) }
        if (stars.isEmpty()) {
            line(g, t(if (data.isEmpty && evolution.contains("stage")) "sync" else "evolution.entry.unavailable"), area.x,
                area.y + 23, area.width, MUTED)
            return
        }
        selectedStar = selectedStar.coerceIn(0, stars.lastIndex)
        val star = stars.getCompound(selectedStar)
        button(g, "network.star", WorkbenchArea(area.x + width, area.y, width, 17),
            t("evolution.network.selected", selectedStar + 1, stars.size, t("evolution.network.type.${star.getString("type")}")),
            "locate", color = if (star.getBoolean("available")) CYAN else WARNING) {
            selectedStar = (selectedStar + 1) % stars.size
            if (stars.size > 1) fadeWorkspace()
        }
        val priority = StellarStarPriority.parse(data.getString("priority")) ?: StellarStarPriority.BALANCED
        val next = StellarStarPriority.entries[(priority.ordinal + 1) % StellarStarPriority.entries.size]
        val canManage = evolution.getBoolean("canManage")
        val priorityReceipt = receipt(Command.EVOLUTION_PRIORITY)
        button(g, "network.priority", WorkbenchArea(area.x, area.y + 20, width - 3, 17), t("evolution.network.priority.${priority.id()}"),
            "workbench_panels", intent = next, status = priorityReceipt?.state ?: State.IDLE, responseSince = priorityReceipt?.since,
            action = if (canManage && priorityReceipt?.state != State.PROCESSING) ({
                val current = StellarStarPriority.parse(sync.group("evolutionNetwork").getString("priority")) ?: StellarStarPriority.BALANCED
                if (sync.controlsAllowed() && current == priority) sync.submit(Command.EVOLUTION_PRIORITY, false, next.id(), 0, 0)
            }) else null)
        val nextRecipe = StarLifterTerminalSync.nextHarvestRecipe(data)
        val recipe = data.getString("recipe")
        val recipeReceipt = receipt(Command.EVOLUTION_RECIPE)
        button(g, "network.recipe", WorkbenchArea(area.x + width, area.y + 20, width, 17), t("evolution.network.recipe", recipe), "recipe",
            intent = recipe to nextRecipe, status = recipeReceipt?.state ?: State.IDLE, responseSince = recipeReceipt?.since,
            action = if (canManage && nextRecipe.isNotEmpty() && recipeReceipt?.state != State.PROCESSING) ({
                val current = sync.group("evolutionNetwork")
                if (sync.controlsAllowed() && current.getString("recipe") == recipe &&
                    StarLifterTerminalSync.nextHarvestRecipe(current) == nextRecipe) {
                    sync.submit(Command.EVOLUTION_RECIPE, false, nextRecipe, 0, 0)
                }
            }) else null)
        val accessible = StellarTerminalPresentation.networkAccessible(star, star.getString("accessible"))
        val reserveCost = StellarTerminalPresentation.reserveCostLabel(data)
        val rows = buildList {
            feedback(Command.EVOLUTION_PRIORITY)?.let { add(it) }
            feedback(Command.EVOLUTION_RECIPE)?.let { add(it) }
            val connected = if (data.contains("connected")) data.getInt("connected") else stars.size
            add(t("evolution.network.connections", connected, data.getInt("connections")) to CYAN)
            for (key in listOf("original", "remaining", "extracted")) add(t("evolution.network.$key", star.getString(key)) to INK)
            add(accessible to INK)
            reserveCost?.let { add(it to GOLD) }
            val layers = star.getList("layers", 10)
            for (index in layers.indices) {
                val layer = layers.getCompound(index)
                add(t("evolution.network.layer", index + 1, layer.getString("remaining"), layer.getString("original")) to MUTED)
            }
            add(t("evolution.network.batches", data.getLong("batches")) to MUTED)
            add(t("evolution.network.buffer", data.getInt("outputKeys"), data.getString("outputUnits")) to GOLD)
            add(t("evolution.network.energy", data.getString("energy")) to MUTED)
            add(t("evolution.network.parallel", evolution.getLong("parallel"), evolution.getLong("theoretical")) to CYAN)
        }
        val body = WorkbenchArea(area.x, area.y + 41, area.width, (area.height - 41).coerceAtLeast(0))
        clip(g, body) {
            scrollRows(g, body, rows) { message ->
                when {
                    message === accessible -> StellarTerminalPresentation.networkAccessibleDetail(star)
                    message === reserveCost -> StellarTerminalPresentation.reserveCostDetail(data)
                    else -> null
                }
            }
        }
    }

    private fun diagnostic(g: GuiGraphics, area: WorkbenchArea, partial: Float, tick: Double) {
        val structure = sync.group("structure")
        val fault = located(structure)
        button(g, "diag.filter", WorkbenchArea(area.x, area.y, 20, 16), work("diagnostic.faults"), "workbench_panels", false,
            diagnosticFaultsOnly) {
            diagnosticFaultsOnly = !diagnosticFaultsOnly
            inspectorScroll = 0
            inspectorOpenedAt = motion().nowMs()
        }
        button(g, "diag.locate", WorkbenchArea(area.x + 23, area.y, 20, 16), t("diagnostic.locate"), "locate", false,
            locateFault, FAULT, intent = structure.getLong("pos"), action = if (fault) ({
                val current = sync.group("structure")
                if (located(current) && current.getLong("pos") == structure.getLong("pos")) locate(current)
            }) else null)
        button(g, "diag.cert", WorkbenchArea(area.x + 46, area.y, 20, 16), t("evolution.engineering.title"), "diagnostic", false) {
            terminal.openCertification("")
        }
        val receipt = receipt(Command.STRUCTURE_CHECK)
        val refreshDetail = receipt?.message ?: t("sync").takeUnless { sync.ready() }
        button(g, "diag.refresh", WorkbenchArea(area.x + 69, area.y, 20, 16), work("diagnostic.refresh"), "reset", false,
            status = receipt?.state ?: State.IDLE, detail = refreshDetail, responseSince = receipt?.since,
            action = if (sync.ready() && receipt?.state != State.PROCESSING) ({
                if (sync.requestStructureCheck()) lastChecked = client.level?.gameTime
            }) else null)
        if (refreshDetail != null) {
            val color = when (receipt?.state) {
                State.COMPLETED -> GREEN
                State.FAILED -> FAULT
                else -> CYAN
            }
            line(g, refreshDetail, area.x + 2, area.y + 20, area.width - 4, color)
        }
        val transparencyFits = area.width >= 139
        val compareWidth = (area.width - if (transparencyFits) 115 else 92).coerceIn(0, 115)
        button(g, "diag.compare", WorkbenchArea(area.x + 92, area.y, compareWidth, 16),
            work(if (compareStandard) "diagnostic.standard" else "diagnostic.actual"), "overview", area.width >= 170,
            compareStandard) {
            compareStandard = !compareStandard
            fadeWorkspace()
        }
        if (transparencyFits) {
            button(g, "diag.transparent", WorkbenchArea(area.x + 95 + compareWidth, area.y, 20, 16),
                t("preview.transparent"), "orthographic", false, !compareStandard && transparency.target() > 0f,
                action = if (compareStandard) null else ({
                    transparency.animateTo(if (transparency.target() > 0f) 0f else 1f, now)
                }))
        }
        if (terminal.captureBlocked()) {
            button(g, "diag.capture", WorkbenchArea(area.x, area.y + 32, minOf(area.width, 145), 16),
                t("capture.supply"), "power", color = WARNING,
                detail = StellarCaptureSupply.recoveryHint(sync.evolvedCapture()),
                action = ::openCaptureSupply)
        }
        val model = diagnosticViewport(area)
        val detailsHeight = area.bottom - model.bottom
        drawModel(g, model, partial, tick, false)
        if (detailsHeight >= 14) scrollRows(g, WorkbenchArea(area.x, area.bottom - detailsHeight, area.width, detailsHeight),
            diagnostics(structure))
    }

    private fun diagnosticViewport(area: WorkbenchArea): WorkbenchArea {
        val detailsHeight = if (layout.inspector == null || layout.inspectorDrawer) (area.height / 3).coerceAtMost(82) else 0
        // Reserve the recovery shortcut's space; its arrival must not move or zoom the live model.
        val toolbar = 51
        return WorkbenchArea(area.x, area.y + toolbar, area.width, (area.height - toolbar - detailsHeight).coerceAtLeast(0))
    }

    private fun located(structure: net.minecraft.nbt.CompoundTag) = structure.contains("pos") && !structure.getBoolean("unloaded") && structure.contains("actual")

    private fun locate(structure: net.minecraft.nbt.CompoundTag) {
        val camera = cameras.getValue(Page.DIAGNOSTIC)
        val bounds = viewport ?: return
        locateFault = !locateFault
        val aspect = bounds.width.toFloat() / bounds.height
        if (locateFault) {
            locatedFaultPosition = structure.getLong("pos")
            camera.aim(camera.yaw(), camera.pitch(), 1.55f, terminal.workbenchFault(structure), aspect,
                StarLifterTerminalPreview.fitSpan(aspect, 0f) * 100f / StellarSceneOption.ZOOM.current(), now)
        } else camera.reset(now)
    }

    private fun diagnostics(structure: net.minecraft.nbt.CompoundTag): List<Pair<Component, Int>> = buildList {
        val status = sync.group("status")
        reasons.forEach { add(it to WARNING) }
        if (!sync.ready()) add(t("sync") to MUTED)
        else if (structure.getBoolean("unloaded")) add(t("diagnostic.unloaded") to WARNING)
        else if (located(structure)) {
            add(work("diagnostic.position", BlockPos.of(structure.getLong("pos")).toShortString()) to FAULT)
            if (structure.contains("expected")) add(t("diagnostic.expected", if (structure.getBoolean("port"))
                t("diagnostic.port") else Component.translatable(structure.getString("expected"))) to INK)
            add(t("diagnostic.actual", Component.translatable(structure.getString("actual"))) to MUTED)
            add(work("diagnostic.repair") to INK)
        } else if (!status.getBoolean("formed")) add(work("diagnostic.no_position") to WARNING)
        else add(t("state.formed") to CYAN)
        if (status.getBoolean("formed")) {
            add(StellarEngineeringInspection.readout("stage_tier", visual.engineeringTier()) to GOLD)
            val evolution = sync.group("evolution")
            if (evolution.contains("operating")) add(StellarEngineeringInspection.readout("station_operating", evolution.getInt("operating")) to INK)
        }
        if (sync.response(Command.STRUCTURE_CHECK) != null) {
            feedback(Command.STRUCTURE_CHECK)?.let { add(it) }
        } else if (lastChecked != null) add(work("diagnostic.requested", lastChecked!!) to MUTED)
        if (!diagnosticFaultsOnly) structure.getIntArray("parts").forEachIndexed { index, count ->
            if (count > 0) add(t("diagnostic.${StarLifterTerminalSync.ABILITY_KEYS[index]}", count) to MUTED)
        }
    }

    private fun feedback(command: Command): Pair<Component, Int>? = sync.response(command)?.let {
        t(it.message()) to if (it.pending()) MUTED else if (it.successful()) CYAN else FAULT
    }

    private data class Receipt(val state: State, val short: Component, val message: Component, val since: Long)

    private fun receiptColor(state: State) = when (state) {
        State.COMPLETED -> GREEN
        State.FAILED -> FAULT
        State.PROCESSING -> TerminalActionStyle.PENDING.ink
        else -> INK
    }

    private fun receipt(command: Command): Receipt? = sync.response(command)?.let {
        val (state, label) = when {
            it.pending() -> State.PROCESSING to "pending"
            it.successful() -> State.COMPLETED to "confirmed"
            it.message() == "action.timeout" -> State.FAILED to "timeout"
            else -> State.FAILED to "rejected"
        }
        Receipt(state, work("receipt.$label"), t(it.message()), it.since())
    }

    private fun recipeUnavailable() = Component.translatable("gt_shanhai.tooltip.action.recipe_unavailable")

    private fun controls(g: GuiGraphics, area: WorkbenchArea) {
        val status = sync.group("status")
        val evolution = sync.group("evolution")
        val mayControl = sync.ready() && sync.controlsAllowed()
        val cards = mutableListOf<ControlCard>()
        val workEnabled = status.getBoolean("work")
        val show = status.getBoolean("show")
        cards += ControlCard("work", if (workEnabled) "pause" else "play", workLabel(workEnabled), work("control.work"),
            Command.WORK, workEnabled, workBlocker(status) == null) { toggleWork(workEnabled) }
        cards += ControlCard("show", "overview", t("control.show"), work("control.show"), Command.SHOW, show, mayControl) {
            if (sync.controlsAllowed() && sync.group("status").getBoolean("show") == show) sync.submit(Command.SHOW, !show)
        }
        val supplyHint = if (terminal.captureBlocked()) StellarCaptureSupply.recoveryHint(sync.evolvedCapture())
            else t(if (sync.evolvedCapture()) "capture.evolution" else "capture.confirm")
        cards += ControlCard("reactivate", "power", t("capture.supply"), supplyHint, null, false, true, ::openCaptureSupply)
        if (evolution.contains("stage")) {
            val available = StarLifterTerminalView.recipesAvailable()
            cards += ControlCard("deconstruction", "recipe", Component.translatable("gtceu.recipe_type.stellar_deconstruction"),
                if (available) work("control.deconstruction") else recipeUnavailable(), null, false, available) {
                if (frame.checkInventoryIdle()) StarLifterTerminalView.openRecipes()
            }
        } else {
            cards += ControlCard("activate", "chart", t("evolution.entry.enable"),
                t("evolution.entry.${evolution.getString("activationBlocker").ifEmpty { "unavailable" }}")
                    .takeUnless { evolution.getBoolean("canActivate") } ?: work("control.activation"),
                Command.EVOLUTION_ACTIVATE, false, mayControl && evolution.getBoolean("canActivate")) {
                confirm(t("evolution.entry.enable"), listOf(work("control.activation")), work("confirm.activate")) {
                    if (sync.controlsAllowed() && sync.group("evolution").getBoolean("canActivate")) sync.submit(Command.EVOLUTION_ACTIVATE, true)
                }
            }
        }
        val columns = if (area.width >= 390) 2 else 1
        val cellWidth = (area.width - 6 * (columns - 1)) / columns
        val heights = IntArray(columns)
        activeControl = cards.firstOrNull { it.id == activeControl?.id } ?: cards.first()
        val scroll = pageScroll[page.ordinal]
        for ((index, card) in cards.withIndex()) {
            val column = index % columns
            val x = area.x + column * (cellWidth + 6)
            val y = area.y + heights[column] - scroll
            val message = card.command?.let(::feedback)
            val lines = wrap(card.details, cellWidth - 12)
            val height = 31 + lines.size * 10 + if (message == null) 0 else 12
            val bounds = WorkbenchArea(x + 5, y + 4, cellWidth - 10, 17)
            val id = "control.${card.id}"
            val response = card.command?.let(sync::response)
            val action = card.action.takeIf { card.enabled && response?.pending() != true }?.let { perform ->
                { activeControl = card; perform() }
            }
            val pageY = heights[column] + 4
            if (y + height > area.y && y < area.bottom) {
                val cardArea = WorkbenchArea(x, y, cellWidth, height - 4)
                if (area.contains(mouseX.toDouble(), mouseY.toDouble()) &&
                    cardArea.contains(mouseX.toDouble(), mouseY.toDouble())) activeControl = card
                glass(g, cardArea, Material.DENSE)
                val label = if (card.id == "show") t("control.toggle", card.label, t(if (card.selected) "on" else "off")) else card.label
                val controlState = when {
                    response?.pending() == true -> State.PROCESSING
                    response?.successful() == true -> State.COMPLETED
                    response != null -> State.FAILED
                    else -> State.IDLE
                }
                if (bounds.y >= area.y && bounds.bottom <= area.bottom) button(g, id, bounds, label, card.icon,
                    selected = card.selected, status = controlState, pageY = pageY,
                    responseSince = response?.since(), action = action)
                lines.forEachIndexed { row, text -> letters.row(g, font, text, x + 6, y + 24 + row * 10, MUTED) }
                if (message != null) line(g, message.first, x + 6, y + 24 + lines.size * 10, cellWidth - 12, message.second)
            }
            if (bounds.y < area.y || bounds.bottom > area.bottom) {
                control(id, bounds, pageY = pageY, visible = false, action = action)
            }
            heights[column] += height
        }
        pageContent = heights.max()
    }

    private data class ControlCard(val id: String, val icon: String, val label: Component, val details: Component,
                                   val command: Command?, val selected: Boolean, val enabled: Boolean, val action: () -> Unit)

    private fun confirm(title: Component, details: List<Component>, accept: Component, action: () -> Unit) {
        if (!frame.checkInventoryIdle()) return
        showConfirmation(Confirmation(title, details, accept, focus, action))
    }

    private fun openCaptureSupply() {
        if (!frame.checkInventoryIdle()) return
        observationEvent(Event.RESERVE)
        showConfirmation(Confirmation(t("capture.supply"), emptyList(), t("capture.pay"), focus, {}, captureSupply = true))
    }

    private fun showConfirmation(modal: Confirmation) {
        cancelPress()
        confirmation = modal
        modalReveal.snapTo(.35f)
        modalReveal.animateTo(1f, motion().nowMs())
        focusVisible = true
        changeFocus("modal.cancel")
    }

    private fun closeConfirmation() {
        val modal = confirmation ?: return
        confirmation = null
        modalOffset = 0
        materialTargets.clear()
        materialFeedback = null
        cancelPress()
        changeFocus(modal.origin)
        focusVisible = true
    }

    private fun settings(g: GuiGraphics, area: WorkbenchArea, partial: Float, tick: Double) {
        val preview = settingsPreview(area)
        val fields = when {
            preview == null -> area
            preview.x > area.x -> area.copy(width = preview.x - area.x - 6)
            else -> area.copy(height = preview.y - area.y - 6)
        }
        settingsFields(g, fields, partial)
        preview?.let {
            drawModel(g, it, partial, tick, true)
            val label = work("settings.preview")
            val badge = WorkbenchArea(it.x + 3, it.y + 3, minOf(it.width - 6, font.width(label) + 12), 14)
            glass(g, badge, Material.CLEAR)
            line(g, label, badge.x + 6, badge.y + 3, badge.width - 12, INK)
        }
    }

    private fun settingsPreview(area: WorkbenchArea): WorkbenchArea? {
        if (area.width >= 448) {
            val fields = (area.width * .56f).roundToInt()
            return WorkbenchArea(area.x + fields + 6, area.y, area.width - fields - 6, area.height)
        }
        if (area.height < 180) return null
        val height = (area.height / 3).coerceAtMost(128)
        return WorkbenchArea(area.x, area.bottom - height, area.width, height)
    }

    private fun settingsFields(g: GuiGraphics, area: WorkbenchArea, partial: Float) {
        val settings = SETTING_GROUPS
        val query = settingsSearch.value.trim().lowercase(Locale.ROOT)
        drawSearchPlate(g, WorkbenchArea(area.x, area.y, area.width, 18), settingsSearch.isFocused)
        settingsSearch.x = area.x + 5
        settingsSearch.y = area.y + 4
        settingsSearch.width = (area.width - 10).coerceAtLeast(1)
        settingsSearch.render(g, mouseX, mouseY, partial)
        if (settingsSearch.value.isEmpty() && !settingsSearch.isFocused) {
            line(g, work("settings.search"), area.x + 5, area.y + 5, area.width - 10, MUTED)
        }
        val width = area.width / 4
        settings.forEachIndexed { index, key ->
            button(g, "settings.$index", WorkbenchArea(area.x + index % 4 * width, area.y + 21 + index / 4 * 19, width - 2, 16),
                work("settings.$key"), "", selected = lastSettingGroup == index) {
                if (lastSettingGroup != index) fadeWorkspace()
                lastSettingGroup = index
                pageScroll[page.ordinal] = 0
            }
        }
        val actions = mutableListOf<Shortcut>()
        fun settingsAction(key: String, label: Component, action: () -> Unit) { actions += Shortcut(key, "", label, action) }
        fun toggle(option: StarLifterVisual) {
            settingsAction(option.name, t("control.toggle", t("visual.${option.name.lowercase(Locale.ROOT)}"),
                t(if (option.enabled()) "on" else "off")), option::toggle)
        }
        fun mode(key: String, value: Enum<*>) = t("$key.${value.name.lowercase(Locale.ROOT)}")
        for (group in if (query.isEmpty()) listOf(lastSettingGroup) else settings.indices.toList()) when (group) {
            0 -> {
                val boot = ShanhaiUiClientConfig.StarLifterEntrance.current()
                settingsAction("entrance", t("boot.mode", mode("boot", boot)), boot::cycle)
                settingsAction("nav", navigationLabel(), ::cycleNavigation)
                settingsAction("pin", t("control.toggle", work("pin"), t(if (ShanhaiUiClientConfig.starLifterWorkbenchInventoryPinned()) "on" else "off"))) {
                    ShanhaiUiClientConfig.setStarLifterWorkbenchInventoryPinned(!ShanhaiUiClientConfig.starLifterWorkbenchInventoryPinned())
                }
                val culture = CultureDisplayConfig.get()
                settingsAction("ordinary_observations", t("control.toggle", work("settings.ordinary_observations"),
                    t(if (culture.interactions()) "on" else "off")), culture::toggleInteractions)
                settingsAction("rare_observations", t("control.toggle", work("settings.rare_observations"),
                    t(if (culture.rareInteractions()) "on" else "off")), culture::toggleRareInteractions)
                settingsAction("care", t("control.toggle", Component.translatable("gt_shanhai.culture.ui.toggle_care"),
                    t(if (culture.carePreference()) "on" else "off")), culture::toggleCare)
            }
            1 -> {
                toggle(StarLifterVisual.PREVIEW)
                toggle(StarLifterVisual.PREVIEW_MOTION)
                val light = ShanhaiUiClientConfig.StarLifterLight.current()
                settingsAction("light", t("preview.light", mode("preview.light", light)), light::cycle)
                for ((bit, key) in listOf(1 to "rings", 2 to "star", 4 to "material", 8 to "fault")) {
                    settingsAction("hud_" + key, t("control.toggle", StellarEngineeringInspection.readout("layer." + key),
                        t(if (hudLayer and bit != 0) "on" else "off"))) {
                        hudLayer = hudLayer xor bit
                        savePageLayouts()
                    }
                }
                settingsAction("hud_opacity", StellarEngineeringInspection.readout("opacity", hudOpacity)) {
                    hudOpacity = if (hudOpacity <= 50) 100 else hudOpacity - 25
                    savePageLayouts()
                }
            }
            2 -> StarLifterVisual.entries.drop(3).forEach(::toggle)
            3 -> ShanhaiUiClientConfig.StarLifterFx.entries.forEach { fx ->
                settingsAction(fx.name, t("control.toggle", work("settings.fx.${fx.name.lowercase(Locale.ROOT)}"),
                    t(if (fx.enabled()) "on" else "off")), fx::toggle)
            }
            4 -> {
                val quality = ShanhaiUiClientConfig.StellarBackgroundQuality.current()
                settingsAction("sky", work("settings.quality", work("quality.${quality.name.lowercase(Locale.ROOT)}"))) {
                    val values = ShanhaiUiClientConfig.StellarBackgroundQuality.entries
                    ShanhaiUiClientConfig.StellarBackgroundQuality.set(values[(quality.ordinal + 1) % values.size])
                }
                settingsAction("still", t("control.toggle", work("settings.motion"), t(if (backgroundStill) "off" else "on"))) {
                    ShanhaiUiClientConfig.setStellarBackgroundReducedMotion(!ShanhaiUiClientConfig.stellarBackgroundReducedMotion())
                }
                for (option in StellarSceneOption.entries) {
                    val key = option.name.lowercase(Locale.ROOT)
                    val value = option.current()
                    val label = if (option == StellarSceneOption.BLOOM) t(if (value == 0) "off" else "on")
                        else if (option == StellarSceneOption.FRAME_CAP && value == 0) work("settings.unlimited") else value
                    settingsAction(key, work("settings.scene_$key", label), option::cycle)
                }
            }
            5 -> {
                toggle(StarLifterVisual.TERMINAL_MOTION)
                val quality = ShanhaiUiClientConfig.StarLifterMotion.current()
                settingsAction("motion", t("motion.quality", mode("motion", quality)), quality::cycle)
                for (effect in WorkbenchEffect.entries) {
                    val key = effect.name.lowercase(Locale.ROOT)
                    settingsAction(key, t("control.toggle", work("settings.effect.$key"),
                        t(if (effect.enabled()) "on" else "off")), effect::toggle)
                }
            }
            6 -> {
                val culture = CultureDisplayConfig.get()
                settingsAction("culture_sound", t("control.toggle", work("settings.culture_sound"),
                    t(if (culture.sounds()) "on" else "off")), culture::toggleSounds)
            }
            7 -> for ((index, preset) in listOf("low", "medium", "high", "ultra", "adaptive").withIndex()) {
                settingsAction("preset.$preset", work("quality.$preset")) { ShanhaiUiClientConfig.applyStarLifterWorkbenchPreset(index) }
            }
        }
        settingsAction("reset", work("settings.reset_section")) {
            cancelPress()
            ShanhaiUiClientConfig.resetStarLifterWorkbenchSettings(lastSettingGroup)
            if (lastSettingGroup == 0) restoreLayout()
        }
        settingsAction("reset_all", work("settings.reset_all")) {
            confirm(work("settings.reset_all"), listOf(work("settings.reset_detail")), work("confirm.reset")) {
                for (group in settings.indices) ShanhaiUiClientConfig.resetStarLifterWorkbenchSettings(group)
                restoreLayout()
            }
        }
        var top = area.y + 61
        val bottom = area.bottom
        if ((lastSettingGroup == 6 && query.isEmpty() || query.isNotEmpty() &&
                work("settings.audio").string.lowercase(Locale.ROOT).contains(query)) && area.width > 8 && top + 18 <= bottom) {
            volumeSlider.x = area.x
            volumeSlider.y = top
            volumeSlider.width = area.width
            volumeSlider.visible = confirmation == null && !dockedDrawerVisible()
            if (!volumeSlider.isEditing) volumeSlider.setValue((100 * ShanhaiUiClientConfig.engineeringVolume()).roundToInt())
            control("volume", WorkbenchArea(area.x, top, area.width, 18)) { volumeSlider.setFocused(true) }
            volumeSlider.render(g, mouseX, mouseY, partial)
            top += 21
        }
        val results = if (query.isEmpty()) actions else actions.filter {
            it.label.string.lowercase(Locale.ROOT).contains(query)
        }
        val scroll = pageScroll[page.ordinal].coerceAtMost((results.size * 21 - (bottom - top)).coerceAtLeast(0))
        pageScroll[page.ordinal] = scroll
        for ((index, action) in results.withIndex()) {
            val pageY = index * 21
            val y = top + pageY - scroll
            val id = "setting.${action.id}"
            val bounds = WorkbenchArea(area.x, y, area.width, 18)
            val slider = sliders[id]
            if (y < top || bounds.bottom > bottom) {
                control(id, bounds, pageY = pageY, visible = false,
                    action = if (slider == null) action.action else ({ slider.setFocused(true) }))
                continue
            }
            if (slider != null) {
                val option = slidable.first { it.name.equals(action.id, true) }
                slider.x = bounds.x
                slider.y = bounds.y
                slider.width = bounds.width
                slider.visible = confirmation == null && !dockedDrawerVisible()
                if (slider.visible && focus == id) slider.setFocused(true)
                if (!slider.isEditing) slider.setValue(option.current())
                control(id, bounds, pageY = pageY) { slider.setFocused(true) }
                slider.render(g, mouseX, mouseY, partial)
            } else button(g, id, bounds, action.label, action.icon, pageY = pageY, action = action.action)
        }
        if (results.isEmpty() && query.isNotEmpty()) line(g, work("settings.no_results"), area.x + 4, top, area.width - 8, MUTED)
        pageViewport = (bottom - top).coerceAtLeast(0)
        pageContent = results.size * 21
    }

    private data class InspectorModule(val id: String, val title: Component,
                                       val rows: List<Pair<Component, Int>> = emptyList(), val visual: Int = 0)

    private fun drawInspector(g: GuiGraphics, panel: WorkbenchArea, tick: Double, statusSummary: Component, statusInk: Int) {
        if (panel.height < 16) return
        val status = sync.group("status")
        val phase = sync.group("progress")
        val evolution = sync.group("evolution")
        val link = sync.group("link")
        val connection = link.getString("state")
        val ready = sync.ready()
        val modules = buildList {
            if (page != Page.DIAGNOSTIC) add(InspectorModule("conditions", work("module.conditions")))
            if (ready && page in listOf(Page.OVERVIEW, Page.STAR, Page.EXTRACTION)) {
                if (page != Page.STAR || !evolution.hasUUID("star")) add(InspectorModule("reserve", work("telemetry.reserve"), buildList {
                    add(telemetry("overview.reserve", terminal.workbenchReserve(), GOLD))
                    if (evolution.contains("accessible")) add(telemetry("evolution.network.accessible", terminal.workbenchAccessible(), INK))
                }))
                val production = buildList {
                    if (evolution.contains("energyPerJob")) add(telemetry("overview.job_energy", terminal.workbenchEnergy(), GOLD))
                    else sync.recipe()?.let { add(t("recipe.energy", RecipeHelper.getInputEUt(it)) to GOLD) }
                    val total = phase.getInt("total")
                    val current = phase.getInt("current")
                    if (total > 0) add(t("recipe.progress", current, total, (total - current).coerceAtLeast(0)) to CYAN)
                }
                if (production.isNotEmpty()) add(InspectorModule("cycle", work("module.cycle"), production))
            }
            if (ready) when (page) {
                Page.OVERVIEW -> {
                    if (selectedRing >= 0) add(InspectorModule("ring", t("preview.ring", selectedRing + 1),
                        ringEngineeringRows(selectedRing, tick)))
                    add(InspectorModule("trend", t("overview.progress_history"), visual = 23))
                }
                Page.STAR -> if (evolution.contains("stage")) add(InspectorModule("research", t("evolution.tree.title"), buildList {
                    add(t("evolution.stage", StellarEvolutionCommands.stageName(evolution.getInt("stage")),
                        StellarEvolutionCommands.stageName(evolution.getInt("operating"))) to GOLD)
                    val points = StellarEngineeringInspection.number(evolution, "research")
                    if (points != null) add(t("evolution.entry.stats", display(points), evolution.getLong("parallel")) to readoutColor("research", points, INK))
                    if (evolution.contains("nextTechnology")) add(work("research.next", t("evolution.tech.${evolution.getString("nextTechnology")}")) to MUTED)
                })) else Unit
                Page.LINK -> add(InspectorModule("link", Page.LINK.label, resonanceRows(link, connection, false)))
                Page.DIAGNOSTIC -> add(InspectorModule("diagnostic", Page.DIAGNOSTIC.label, diagnostics(sync.group("structure"))))
                Page.POWER -> activeControl?.let { card ->
                    add(InspectorModule("control", card.label, buildList {
                        add(card.details to INK)
                        card.command?.let(::feedback)?.let { add(it) }
                    }))
                } ?: Unit
                Page.RENDER -> add(InspectorModule("render", work("settings.performance"), listOf(
                    work("settings.metrics", client.fps, client.window.width, client.window.height) to INK,
                    work("settings.${SETTING_GROUPS[lastSettingGroup]}_detail") to MUTED)))
                else -> Unit
            }
            if (ready) {
                val priority = if (page == Page.STAR) setOf("engineeringStar") else if (page == Page.POWER || page == Page.EXTRACTION) setOf("engineeringLedger") else emptySet()
                val (first, rest) = engineeringModules().partition { it.id in priority }
                addAll(minOf(1,size), first); addAll(rest)
            }
            if (page in listOf(Page.OVERVIEW, Page.POWER)) terminal.workbenchLatestEvent()?.let {
                add(InspectorModule("events", t("overview.events"), listOf(it to MUTED)))
            }
        }
        val preferred = moduleOrder[pageKey].orEmpty()
        val ordered = modules.sortedBy { preferred.indexOf(it.id).takeIf { index -> index >= 0 } ?: Int.MAX_VALUE }
        val readingWidth = (layout.inspectorContentWidth - 16).coerceAtLeast(1)
        // Reveal the existing glass and controls immediately. Avoid flashing isolated glyphs in a thin moving slit.
        val showReadings = panel.width >= minOf(88, layout.inspectorContentWidth)
        val heights = ordered.map { module ->
            when {
                moduleCollapsed(module.id) -> 18
                module.id == "conditions" -> 22 + CONDITION_LINE * (if (page == Page.LINK) 2 else 3)
                else -> 24 + module.visual + module.rows.sumOf { (message, _) -> wrap(message, readingWidth).size * 10 + 4 }
            }
        }
        val content = heights.sum() + 4 * (heights.size - 1).coerceAtLeast(0)
        val pager = content > panel.height && panel.height >= 48
        val bounds = if (pager) panel.copy(height = panel.height - 18) else panel
        inspectorContent = (content - bounds.height).coerceAtLeast(0)
        inspectorScroll = inspectorScroll.coerceIn(0, inspectorContent)
        var top = bounds.y - inspectorScroll
        var nextSection: Int? = null
        var previousSection = 0
        clip(g, bounds) {
            for ((index, module) in ordered.withIndex()) {
                val height = heights[index]
                val box = WorkbenchArea(bounds.x, top, bounds.width, height)
                top += height + 4
                val origin = box.y - bounds.y + inspectorScroll
                if (origin < inspectorScroll) previousSection = origin
                if (box.bottom <= bounds.y) continue
                if (pager && box.y > bounds.y && box.bottom > bounds.bottom && height <= bounds.height) {
                    if (nextSection == null) nextSection = origin
                    continue
                }
                if (box.y >= bounds.bottom) continue
                glass(g, box, if (page == Page.STAR) Material.DEEP_SPACE_GLASS else Material.DENSE)
                drawSweep(g, box, now - inspectorOpenedAt - index.coerceAtMost(5) * 44L, 340, CYAN)
                val id = module.id
                val collapsed = moduleCollapsed(id)
                val heading = box.inset(3)
                if (heading.y >= bounds.y && heading.y + 13 <= bounds.bottom) {
                    val split = SplitActionRow.of(heading.width, 16, 2)
                    val prefix = "inspector.$id"
                    button(g, "$prefix.fold", WorkbenchArea(heading.x, heading.y, split.actionWidth(), 13),
                        module.title, if (collapsed) "workbench_panels" else "", labels = true, action = {
                            val key = "$pageKey.$id"
                            if (!collapsedModules.add(key)) collapsedModules.remove(key)
                            inspectorModuleChange = key to motion().nowMs()
                            savePageLayouts()
                        })
                    if (ordered.size > 1) button(g, "$prefix.move",
                        WorkbenchArea(heading.x + split.disclosureX(), heading.y, split.disclosureWidth(), 13),
                        work("module.move", module.title), "locate", false) {
                        val names = ordered.map { it.id }.toMutableList()
                        names.removeAt(index)
                        names.add(if (index > 0) index - 1 else names.size, id)
                        moduleOrder[pageKey] = names + preferred.filter { it !in names }
                        inspectorModuleChange = "$pageKey.$id" to motion().nowMs()
                        savePageLayouts()
                    }
                }
                inspectorModuleChange?.takeIf { it.first == "$pageKey.$id" }?.let {
                    drawSweep(g, box, now - it.second, 360, CYAN, bottom = true)
                }
                if (collapsed || !showReadings) continue
                if (id == "conditions") {
                    drawConditionSummary(g, box, bounds, statusSummary, statusInk, connection)
                    continue
                }
                var rowY = box.y + 21
                for ((rowIndex, rowData) in module.rows.withIndex()) {
                    val (message, color) = rowData
                    val rowTop = rowY
                    for (row in wrap(message, readingWidth)) {
                        if (rowY + 10 > bounds.y && rowY < bounds.bottom) letters.row(g, font, row, box.x + 8, rowY, color)
                        rowY += 10
                    }
                    if (id == "diagnostic" && rowIndex == 0 && rowTop >= bounds.y && rowY <= bounds.bottom &&
                        located(sync.group("structure"))) {
                        val hit = WorkbenchArea(box.x + 5, rowTop, box.width - 10, rowY - rowTop)
                        control("inspector.diagnostic.fault", hit, message) { locate(sync.group("structure")) }
                        if (hit.contains(mouseX.toDouble(), mouseY.toDouble()) || focus == "inspector.diagnostic.fault") {
                            g.hLine(hit.x, hit.right - 1, hit.bottom - 1, color)
                            tooltip = listOf(t("diagnostic.locate"), message)
                        }
                    }
                    if (bounds.contains(mouseX.toDouble(), mouseY.toDouble()) &&
                        mouseX in box.x until box.right && mouseY in rowTop until rowY) {
                        exactTelemetry(message)?.let { tooltip = listOf(it) }
                    }
                    rowY += 4
                }
                if (id == "engineeringPlot") {
                    val controls = WorkbenchArea(box.x + 5, rowY, box.width - 10, 15)
                    if (controls.y >= bounds.y && controls.bottom <= bounds.bottom) {
                        val half = (controls.width - 2) / 2
                        button(g, "plot.metric", WorkbenchArea(controls.x, controls.y, half, 15),
                            engineering.metric(), "", labels = true) { engineering.switchMetric() }
                        button(g, "plot.range", WorkbenchArea(controls.x + half + 2, controls.y, controls.width - half - 2, 15),
                            engineering.rangeLabel(), "", labels = true) { engineering.switchRange() }
                    }
                    val chart = WorkbenchArea(box.x + 7, rowY + 18, box.width - 14, 32)
                    if (chart.y < bounds.bottom && chart.bottom > bounds.y) engineering.chart(g, chart, mouseX,
                        if (bounds.contains(mouseX.toDouble(), mouseY.toDouble())) mouseY else -1)?.let { tooltip = listOf(it) }
                }
                if (id == "engineeringJournal" && module.visual > 0 && rowY >= bounds.y && rowY + 15 <= bounds.bottom) {
                    val width = (box.width - 12) / 2
                    button(g, "engineering.filter", WorkbenchArea(box.x + 5, rowY, width, 15),
                        engineering.filterLabel(), "", labels = true) { engineering.switchFilter() }
                    button(g, "engineering.page", WorkbenchArea(box.x + width + 7, rowY, width, 15),
                        engineering.eventPage(), "", labels = true) { engineering.switchEventPage() }
                }
                if (id == "trend") {
                    if (terminal.workbenchHasProgressSamples()) terminal.workbenchProgressHistory(g, box.x + 8, rowY, box.width - 16, 18)
                    else line(g, if (ready && !status.getBoolean("work")) StellarEngineeringInspection.readout("trend_paused")
                        else work("telemetry.no_samples"), box.x + 8, rowY, box.width - 16, MUTED)
                }
            }
        }
        if (pager) {
            val bar = WorkbenchArea(panel.x, bounds.bottom + 2, panel.width, 16)
            val back = if (inspectorScroll > 0) ({ inspectorScroll = maxOf(previousSection, inspectorScroll - bounds.height + 12).coerceAtLeast(0) }) else null
            button(g, "inspector.previous", WorkbenchArea(bar.x, bar.y, 22, bar.height),
                StellarEngineeringInspection.readout("previous_readouts"), "", labels = true, face = Component.literal("‹"), action = back)
            val forward = if (inspectorScroll < inspectorContent) ({
                inspectorScroll = minOf(nextSection ?: Int.MAX_VALUE, inspectorScroll + bounds.height - 12, inspectorContent)
            }) else null
            button(g, "inspector.next", WorkbenchArea(bar.x + 25, bar.y, bar.width - 25, bar.height),
                StellarEngineeringInspection.readout(if (forward == null) "last_readouts" else "more_readouts"), "", action = forward)
        }
    }

    private fun drawConditionSummary(g: GuiGraphics, box: WorkbenchArea, bounds: WorkbenchArea,
                                     summary: Component, ink: Int, connection: String) {
        val top = box.y + 19
        val area = WorkbenchArea(box.x + 4, top, box.width - 8, CONDITION_LINE + 1)
        if (area.y >= bounds.y && area.bottom <= bounds.bottom) {
            button(g, "inspector.conditions.details", area, StellarEngineeringInspection.readout("inspect_conditions"), "",
                color = ink, face = summary, intent = "conditions", detail = reason ?: summary, action = ::openConditions)
        }
        val detailTop = top + CONDITION_LINE + 2
        reasons.firstOrNull()?.let { line(g, it, box.x + 8, detailTop, box.width - 16, WARNING) }
        if (page != Page.LINK && connection.isNotEmpty()) {
            line(g, t("link.$connection"), box.x + 8, detailTop + CONDITION_LINE, box.width - 16, VIOLET)
        }
        if (mouseY in detailTop until box.bottom && bounds.contains(mouseX.toDouble(), mouseY.toDouble()) &&
            mouseX in box.x until box.right && reasons.isNotEmpty()) {
            tooltip = reasons
        }
    }

    private var engineeringAt = -1000L
    private var engineeringPage: Page? = null
    private var engineeringMode: WorkbenchMode? = null
    private var engineeringControls = -1L
    private var engineeringRows = emptyList<InspectorModule>()

    private fun engineeringModules(): List<InspectorModule> {
        val time = Util.getMillis()
        if (engineeringPage != page || engineeringMode != mode || engineeringControls != engineering.controlsRevision || time-engineeringAt >= 500) {
            engineeringRows = collectEngineeringModules()
            engineeringAt = time; engineeringPage = page; engineeringMode = mode; engineeringControls = engineering.controlsRevision
        }
        return engineeringRows
    }

    private fun collectEngineeringModules(): List<InspectorModule> = buildList {
        val evo = sync.group("evolution")
        val stats = sync.group("engineeringStats")
        val clock = sync.group("engineeringClock")
        val site = evo.hasUUID("star")
        val recorded = stats.contains("since", 4) && stats.getLong("since") >= 0
        fun ui(key: String, vararg args: Any): Component = StellarEngineeringInspection.readout(key, *args)
        fun num(tag: net.minecraft.nbt.CompoundTag, field: String) = StellarEngineeringInspection.number(tag, field)
        fun measure(tag: net.minecraft.nbt.CompoundTag, field: String, key: String, ink: Int): Pair<Component, Int>? =
            num(tag, field)?.let { ui(key, display(it)) to ink }
        if (page == Page.STAR && site) add(InspectorModule("engineeringStar", ui("star_file"), buildList {
            add(ui("catalog_type", localizedStarType(evo), ui(if (evo.getBoolean("artificial")) "artificial" else "natural")) to GOLD)
            val remaining = num(evo, "remaining")
            val accessible = num(evo, "accessible")
            if (remaining != null && remaining == accessible) add(ui("joint_reserve", display(remaining)) to GOLD)
            else {
                remaining?.let { add(telemetry("overview.reserve", it, GOLD)) }
                accessible?.let { add(telemetry("evolution.network.accessible", it, INK)) }
            }
            measure(evo, "original", "original", INK)?.let(::add)
            measure(evo, "extracted", "extracted", INK)?.let(::add)
            num(evo, "original")?.takeIf { it.signum() > 0 }?.let { initial ->
                num(evo, "extracted")?.let { used ->
                    add(ui("fraction", used.toBigDecimal().multiply(100.toBigDecimal())
                        .divide(initial.toBigDecimal(), 2, java.math.RoundingMode.HALF_UP).toPlainString()) to GOLD)
                }
            }
        }))
        if (page == Page.OVERVIEW || page == Page.EXTRACTION || page == Page.POWER) {
            add(InspectorModule("engineeringLedger", ui("accounting"), buildList {
                if (!recorded) add(ui("not_recorded") to MUTED) else {
                    add(ui("since", stats.getLong("since")) to MUTED)
                    val fields = when (page) {
                        Page.POWER -> listOf("intakeEu" to "intake_sum", "spentEu" to "spent_sum")
                        Page.EXTRACTION -> listOf("cycles" to "settlements", "harvestSu" to "harvested",
                            "exportItems" to "export_items", "exportFluid" to "export_fluid")
                        else -> listOf("cycles" to "settlements", "runTicks" to "active_ticks")
                    }
                    for ((field, key) in fields) measure(stats, field, key, INK)?.let(::add)
                }
                if (page == Page.POWER) measure(evo, "energyBuffered", "buffer", GOLD)?.let(::add)
                if (page == Page.EXTRACTION) {
                    add(if (evo.contains("lastSettledParallel", net.minecraft.nbt.Tag.TAG_LONG.toInt()))
                        ui("parallel", evo.getLong("lastSettledParallel")) to CYAN
                    else ui("parallel_no_receipt") to MUTED)
                    StellarEngineeringInspection.parallelCap(evo)?.let { add(it to MUTED) }
                }
            }))
        }
        if ((page == Page.POWER || page == Page.EXTRACTION) && evo.contains("energyPerJob", 8)) {
            add(InspectorModule("engineeringQuote", ui("quote"), buildList {
                val cost = num(evo, "energyPerJob") ?: return@buildList
                val jobs = evo.getLong("budgetedJobs")
                val count = BigInteger.valueOf(jobs)
                val period = evo.getInt("harvestDuration")
                add(ui("quote_jobs", evo.getLong("minimumJobs"), evo.getLong("desiredJobs"), jobs) to MUTED)
                add(ui("quote_energy", display(cost), display(cost * count)) to GOLD)
                if (period > 0 && jobs > 0) add(ui("quote_power",
                    (cost * count).toBigDecimal().divide(period.toBigDecimal(), 2, java.math.RoundingMode.HALF_UP).toPlainString(), period) to INK)
                if (page == Page.EXTRACTION) {
                    for ((field,key) in listOf("itemsPerJob" to "quote_items", "fluidPerJob" to "quote_fluid")) {
                        num(evo,field)?.takeIf { it.signum() > 0 }?.let { add(ui(key, display(it * count)) to INK) }
                    }
                }
            }))
        }
        if (recorded && (page == Page.EXTRACTION || page == Page.POWER || page == Page.STAR)) {
            val advancing = sync.group("status").getString("state") == "working" &&
                sync.group("status").getBoolean("work") && sync.lastServerPacket() > 0 &&
                Util.getMillis() - sync.lastServerPacket() < 5000
            val accessible = num(evo, "accessible")
            add(InspectorModule("engineeringPlot", ui("trends"), engineering.rates(advancing, accessible).map { it to INK }, 52))
            if (page == Page.STAR && accessible != null && engineering.forecast(advancing, accessible) != null) {
                val rows = buildList<Pair<Component,Int>> {
                    val minimum = evo.getLong("minimumJobs")
                    val jobs = evo.getLong("budgetedJobs")
                    for ((field,n) in listOf("homeQuoteMin" to minimum, "homeQuoteConfigured" to jobs).distinctBy { it.second }) {
                        num(evo,field)?.takeIf { it.signum() > 0 && n > 0 }?.let { debit ->
                            add(ui("scenario", n, (accessible/debit).toString(), display(debit)) to GOLD)
                        }
                    }
                }
                if (rows.isNotEmpty()) add(InspectorModule("engineeringScenarios", ui("single_star"), rows + (ui("scenario_note") to MUTED)))
            }
        }
        if (page == Page.STAR && site) add(InspectorModule("engineeringGrowth", ui("growth"), buildList {
            measure(evo, "research", "available_rp", GOLD)?.let(::add)
            measure(evo, "invested", "spent_rp", INK)?.let(::add)
            measure(evo, "nextStageCost", "next_rp", MUTED)?.let(::add)
        }))
        if (page == Page.STAR && site) add(InspectorModule("engineeringIdentity", ui("source"), listOf(
            ui("catalog_id", evo.getUUID("star").toString()) to INK)))
        if (page == Page.POWER || page == Page.DIAGNOSTIC || mode == WorkbenchMode.PROFESSIONAL && page == Page.OVERVIEW)
            add(InspectorModule("engineeringJournal", ui("journal"),
                (if (recorded) engineering.events(5) else listOf(ui("not_recorded"))).map { it to MUTED }, if (recorded) 16 else 0))
        if (page == Page.DIAGNOSTIC || page == Page.RENDER) {
            val age = Util.getMillis() - sync.lastServerPacket()
            add(InspectorModule("engineeringSync", ui(if (clock.contains("tick", 4) && sync.lastServerPacket() > 0) "server_source" else "source"), buildList source@ {
                if (!clock.contains("tick", 4) || sync.lastServerPacket() <= 0) {
                    add(ui("not_recorded") to MUTED); return@source
                }
                val pos = BlockPos.of(clock.getLong("pos"))
                add(ui("site", clock.getString("dimension"), pos.toShortString()) to INK)
                add(ui("sync", clock.getLong("tick"), (age.coerceAtLeast(0)/1000)) to if (age < 5000) CYAN else WARNING)
                if (clock.contains("mspt", 5)) add(ui("mspt", String.format(Locale.ROOT, "%.1f", clock.getFloat("mspt"))) to INK)
                if (page == Page.RENDER) {
                    if (lastSettingGroup == 1) add(ui("layer.unavailable") to MUTED)
                    var measured = false
                    for (metric in StarLifterProfile.TerminalMetric.entries) {
                        val ns = StarLifterProfile.terminalNanoseconds(this@StellarWorkbench, metric)
                        if (ns < 0L) continue
                        measured = true
                        add(ui("probe." + metric.name.lowercase(Locale.ROOT),
                            String.format(Locale.ROOT, "%.2f", ns / 1_000_000.0)) to CYAN)
                    }
                    add(ui(if (measured) "vram_missing" else "gpu_unreported") to MUTED)
                }
            }))
        }
    }

    fun profileScene(): String = page.measuredNames[mode.ordinal]

    private fun moduleCollapsed(id: String): Boolean = "$pageKey.$id" in collapsedModules

    private fun telemetry(key: String, amount: BigInteger, ink: Int) =
        t(key, display(amount)) to readoutColor(key, amount, ink)

    private fun readoutColor(id: String, value: Any, ink: Int): Int {
        val readout = readouts.getOrPut(id) { Readout(value, now - 620) }
        if (readout.value != value) {
            readout.value = value
            readout.changed = now
        }
        val emphasis = (1f - (now - readout.changed) / 620f).coerceIn(0f, 1f)
        return StellarResearchControls.mix(ink, 0xfff3f9ff.toInt(), if (reduced) 0f else emphasis)
    }

    private fun exactTelemetry(message: Component): Component? {
        val key = (message.contents as? TranslatableContents)?.key ?: return null
        val value = when (key.removePrefix("gt_shanhai.star_lifter.terminal.")) {
            "overview.reserve" -> terminal.workbenchReserve()
            "evolution.network.accessible" -> terminal.workbenchAccessible()
            "overview.job_energy" -> terminal.workbenchEnergy()
            "evolution.entry.stats" -> {
                val evo = sync.group("evolution")
                val points = StellarEngineeringInspection.number(evo,"research") ?: return null
                return t("evolution.entry.stats", points.toString(), evo.getLong("parallel"))
            }
            else -> {
                val suffix = key.substringAfter(".engineering_station.", "")
                val statKey = when(suffix) {
                    "settlements" -> "cycles"; "active_ticks" -> "runTicks"; "harvested" -> "harvestSu"; "intake_sum" -> "intakeEu"
                    "spent_sum" -> "spentEu"; "export_items" -> "exportItems"; "export_fluid" -> "exportFluid"; else -> ""
                }
                val evoKey = when(suffix) {
                    "joint_reserve" -> "remaining"; "original","extracted","invested" -> suffix; "spent_rp" -> "invested"; "available_rp" -> "research"
                    "next_rp" -> "nextStageCost"; "buffer" -> "energyBuffered"; else -> ""
                }
                when {
                    statKey.isNotEmpty() -> StellarEngineeringInspection.number(sync.group("engineeringStats"),statKey)
                    evoKey.isNotEmpty() -> StellarEngineeringInspection.number(sync.group("evolution"),evoKey)
                    else -> null
                } ?: return null
            }
        }
        return Component.translatable(key, value.toString())
    }

    private fun localizedStarType(evo: net.minecraft.nbt.CompoundTag): Component {
        val id = evo.getString("stellarType")
        val key = StarLifterTerminal.TEXT + "evolution.network.type." + id
        return if (net.minecraft.client.resources.language.I18n.exists(key)) Component.translatable(key) else Component.literal(id)
    }

    private fun display(amount: BigInteger): String {
        val value = StellarTerminalPresentation.compact(amount)
        val exponent = value.indexOf('e')
        if (exponent < 0) return value
        val superscript = value.substring(exponent + 1).map { if (it == '-') '⁻' else "⁰¹²³⁴⁵⁶⁷⁸⁹"[it - '0'] }.joinToString("")
        return value.substring(0, exponent) + " × 10" + superscript
    }

    private fun scrollRows(g: GuiGraphics, area: WorkbenchArea, rows: List<Pair<Component, Int>>,
                           exactValue: (Component) -> Component? = ::exactTelemetry) {
        if (area.height <= 0) return
        val lines = rows.map { (message, color) -> Triple(message, wrap(message, area.width - 6), color) }
        val height = lines.sumOf { it.second.size * 10 + 4 }
        val scroll = pageScroll[page.ordinal].coerceIn(0, (height - area.height).coerceAtLeast(0))
        pageScroll[page.ordinal] = scroll
        pageContent = height
        pageViewport = area.height
        var y = area.y - scroll
        for ((message, formatted, color) in lines) {
            for (row in formatted) {
                if (y + 10 > area.y && y < area.bottom) letters.row(g, font, row, area.x + 3, y, color)
                y += 10
            }
            val box = WorkbenchArea(area.x, y - formatted.size * 10, area.width, formatted.size * 10)
            if (box.contains(mouseX.toDouble(), mouseY.toDouble()) && area.contains(mouseX.toDouble(), mouseY.toDouble())) {
                exactValue(message)?.let { tooltip = listOf(it) }
            }
            y += 4
        }
    }

    private fun drawModal(g: GuiGraphics, modal: Confirmation) {
        val reveal = modalReveal.sample(now, reduced).coerceIn(0f, 1f)
        g.fill(0, 0, owner.width, owner.height, ((176 * reveal).roundToInt() shl 24) or 0x08101b)
        materialTargets.clear()
        val width = (owner.width - 24).coerceAtMost(326)
        val supply = if (modal.captureSupply) StellarCaptureSupply.read(sync, client.player!!.inventory) else null
        val receipt = if (supply != null) receipt(Command.REACTIVATE) else null
        val details = if (supply == null) modal.details.map { it to INK } else buildList {
            receipt?.let { add(it.message to when (it.state) {
                State.COMPLETED -> GREEN
                State.FAILED -> FAULT
                else -> CYAN
            }) }
            val blocker = supply.blocker()
            if (receipt == null || blocker.isNotEmpty()) {
                add(t(blocker.ifEmpty { "capture.available" }) to if (blocker.isEmpty()) CYAN else WARNING)
            }
            if (blocker != "sync") add(supply.instructions() to INK)
        }
        val textWidth = (width - 24).coerceAtLeast(1)
        val rows = details.flatMap { (text, color) -> wrap(text, textWidth).map { it to color } }
        val materials = supply?.let { captureRichText.prepare(it.materials(), font, textWidth) }.orEmpty()
        val contentHeight = rows.size * 11 + materials.sumOf { it.block.layout().height() + 4 }
        val height = (contentHeight + 62).coerceAtMost(owner.height - 12)
        val area = WorkbenchArea((owner.width - width) / 2, (owner.height - height) / 2, width, height)
        val shape = geometry(area, Material.MODAL)
        scene.glass.panel(g, shape, Material.MODAL, (1f - reveal) * .48f)
        shape.border(g, .75f, WARNING)
        line(g, modal.title, area.x + 12, area.y + 12, width - 24, WARNING)
        val body = WorkbenchArea(area.x + 12, area.y + 29, width - 24, (height - 58).coerceAtLeast(0))
        modalViewport = body.height
        modalMaxOffset = (contentHeight - body.height).coerceAtLeast(0)
        modalOffset = modalOffset.coerceIn(0, modalMaxOffset)
        clip(g, body) {
            rows.forEachIndexed { index, (row, color) ->
                val y = body.y + index * 11 - modalOffset
                if (y in body.y - 10..<body.bottom) letters.row(g, font, row, body.x, y, color)
            }
            var offset = rows.size * 11
            for (row in materials) {
                val rowHeight = row.block.layout().height()
                val y = body.y + offset - modalOffset
                val top = maxOf(y, body.y)
                val bottom = minOf(y + rowHeight, body.bottom)
                val bounds = WorkbenchArea(body.x, top, body.width, (bottom - top).coerceAtLeast(0))
                val lookup = { lookupMaterial(row, Direction.OBTAINING) }
                materialTargets[row.id] = row
                if (bounds.height > 0) {
                    control(row.id, bounds, intent = row.material.item(), pageY = offset, action = lookup)
                    if (bounds.contains(mouseX.toDouble(), mouseY.toDouble())) {
                        fill(g, bounds, if (pressed == row.id) 0xa0254758.toInt() else 0x70254758)
                    }
                    row.block.draw(g, body.x, y, if (row.material.missing()) WARNING else INK)
                } else {
                    control(row.id, WorkbenchArea(body.x, y, body.width, rowHeight),
                        intent = row.material.item(), pageY = offset, visible = false, action = lookup)
                }
                offset += rowHeight + 4
            }
        }
        val cell = (width - 28) / 2
        button(g, "modal.cancel", WorkbenchArea(area.x + 12, area.bottom - 23, cell, 16),
            Component.translatable(if (supply == null) "gui.cancel" else "gui.back"), "") {
            closeConfirmation()
        }
        val actionArea = WorkbenchArea(area.right - 12 - cell, area.bottom - 23, cell, 16)
        when {
            supply == null -> button(g, "modal.confirm", actionArea, modal.accept, "", primary = true, color = WARNING) {
                closeConfirmation()
                modal.action()
            }
            supply.evolution() -> button(g, "modal.network", actionArea, t("evolution.network.title"), "link") {
                closeConfirmation()
                select(Page.NETWORK)
            }
            else -> button(g, "modal.confirm", actionArea, modal.accept, "", primary = true, color = WARNING,
                status = receipt?.state ?: State.IDLE, detail = receipt?.message ?: t(supply.blocker().ifEmpty { "capture.confirm" }),
                responseSince = receipt?.since,
                intent = supply.quote(), action = if (supply.blocker().isEmpty() && receipt?.state != State.PROCESSING) ({
                    sync.reactivate(supply.quote())
                }) else null)
        }
    }

    private var modalOffset = 0

    private fun materialAt(x: Double, y: Double): StellarCaptureRichText.Row? {
        val hovered = hit(x, y)
        if (hovered != null) return materialTargets[hovered.id]
        return focus.takeIf { focusVisible }?.let { id ->
            materialTargets[id]?.takeIf { buttons.any { it.id == id && keyboardVisible(it) } }
        }
    }

    private fun materialFeedback(row: StellarCaptureRichText.Row, message: Component) {
        materialFeedback = row.id to message
        materialFeedbackUntil = motion().nowMs() + 2400
    }

    private fun lookupMaterial(row: StellarCaptureRichText.Row, direction: Direction) {
        if (!frame.checkInventoryIdle()) return
        if (!JeiIntegration.isAvailable()) {
            materialFeedback(row, recipeUnavailable())
            return
        }
        val opened = StarLifterTerminalDisplay.openRecipeOverlay(owner) {
            JeiIntegration.open(IngredientValues.item(row.item), direction)
        }
        if (!opened) {
            materialFeedback(row, t(if (direction == Direction.OBTAINING) "capture.jei.no_source" else "capture.jei.no_uses"))
        }
    }

    private fun bookmarkMaterial(row: StellarCaptureRichText.Row) {
        val status = JeiBookmarkBridge.addMissing(listOf(row.item), emptyList()).status()
        materialFeedback(row, when (status) {
            JeiBookmarkBridge.MissingBookmarkStatus.ADDED -> t("capture.jei.bookmarked")
            JeiBookmarkBridge.MissingBookmarkStatus.ALREADY -> t("capture.jei.bookmark_present")
            JeiBookmarkBridge.MissingBookmarkStatus.UNAVAILABLE -> recipeUnavailable()
            else -> t("capture.jei.bookmark_failed")
        })
    }

    private fun wrap(message: Component, width: Int) = letters.wrap(font, message, width)

    private fun fill(g: GuiGraphics, box: WorkbenchArea, color: Int) { g.fill(box.x, box.y, box.right, box.bottom, color) }

    private fun drawSweep(g: GuiGraphics, area: WorkbenchArea, elapsed: Long, duration: Long, ink: Int,
                          bottom: Boolean = false) {
        if (elapsed <= 0 || elapsed >= duration || area.width < 12 || area.height < 8 || !animateAccents) return
        val progress = elapsed.toFloat() / duration
        val travel = progress * progress * (3f - 2f * progress)
        val alpha = (168 * 4f * progress * (1f - progress)).roundToInt()
        val length = (area.width / 4).coerceIn(6, 42)
        val left = area.x + 4
        val right = area.right - 4
        val head = left + ((right - left + length) * travel).roundToInt()
        val tail = maxOf(left, head - length)
        val end = minOf(right, head)
        val y = if (bottom) area.bottom - 2 else area.y + 1
        if (end > tail) g.fill(tail, y, end, y + 1, (alpha shl 24) or (ink and 0xffffff))
    }

    private fun glass(g: GuiGraphics, area: WorkbenchArea, material: Material = Material.FROSTED, emphasis: Float = 0f) =
        scene.glass.panel(g, area.x, area.y, area.width, area.height, material, emphasis)

    private fun geometry(area: WorkbenchArea, material: Material) =
        StellarSceneGlass.geometry(area.x, area.y, area.width, area.height, material)

    private fun drawSearchPlate(g: GuiGraphics, area: WorkbenchArea, editing: Boolean) {
        val shape = geometry(area, Material.FROSTED)
        control(SEARCH, area, shape = shape) { changeFocus(SEARCH) }
        scene.glass.panel(g, shape, Material.FROSTED, if (editing) .18f else 0f)
    }

    private inline fun clip(g: GuiGraphics, box: WorkbenchArea, draw: () -> Unit) {
        if (box.width <= 0 || box.height <= 0) return
        g.flush()
        g.enableScissor(box.x, box.y, box.right, box.bottom)
        try { draw(); g.flush() } finally { g.disableScissor() }
    }

    private fun line(g: GuiGraphics, message: Component, x: Int, y: Int, width: Int, color: Int,
                     role: Role = Role.BODY, slot: Int = 10) {
        if (width <= 0) return
        val em = role.em(owner.width, owner.height, slot)
        if (letters.draw(g, font, message, x, y, width, em, color, role) &&
            WorkbenchArea(x, y, width, slot).contains(mouseX.toDouble(), mouseY.toDouble())) tooltip = listOf(message)
    }

    private fun meter(g: GuiGraphics, area: WorkbenchArea, current: Int, total: Int, color: Int) {
        fill(g, area, RULE)
        if (total > 0) fill(g, area.copy(width = (area.width * current.toDouble() / total).roundToInt().coerceIn(0, area.width)), color)
    }

    private fun control(id: String, area: WorkbenchArea, intent: Any? = null,
                        shape: StellarSceneGlass.Geometry = StellarSceneGlass.Geometry(area.x, area.y, area.width, area.height, 0f),
                        navigationY: Int? = null, pageY: Int? = null, visible: Boolean = true,
                        action: (() -> Unit)?) {
        if (area.width > 0 && area.height > 0) buttons += Button(id, area, action, shape, intent, navigationY, pageY, visible)
    }

    private fun button(g: GuiGraphics, id: String, area: WorkbenchArea, label: Component, icon: String, labels: Boolean = true,
                       selected: Boolean = false, color: Int = TerminalActionStyle.SECONDARY, face: Component = label, status: State = State.IDLE,
                       intent: Any? = label, navigationY: Int? = null, pageY: Int? = null,
                       material: Material = Material.CLEAR, detail: Component? = null, responseSince: Long? = null,
                       primary: Boolean = false, action: (() -> Unit)?) {
        if (area.width < 6 || area.height < 8) return
        val shape = geometry(area, material)
        control(id, area, intent, shape, navigationY, pageY, action = action)
        val target = buttons.last()
        val hover = pointerEligible(target, mouseX.toDouble(), mouseY.toDouble())
        val down = action != null && pressed == id && pressedIntent == intent && hover
        val focused = focusVisible && focus == id && keyboardVisible(target)
        val state = controlMotion.state(action != null, selected, hover, focused, down, status)
        val feedback = controlMotion.feedback(id, state, down)
        val quiet = material == Material.CLEAR && (id.startsWith("dock.") || id.startsWith("camera."))
        val paint = if (!primary) null else when (status) {
            State.PROCESSING -> TerminalActionStyle.PENDING
            State.FAILED -> TerminalActionStyle.ERROR
            State.COMPLETED -> TerminalActionStyle.SUCCESS
            else -> TerminalActionStyle.action(action != null, color == WARNING, hover, down)
        }
        val ink = paint?.ink ?: if (status == State.IDLE) (if (action != null) color else MUTED) else receiptColor(status)
        if (paint != null) paint.paint(g, area.x, area.y, area.width, area.height, shape.radius())
        else if (!quiet || hover || focused || selected || down) scene.glass.panel(g, shape, material, feedback.emphasis)
        if (material == Material.DENSE && !selected && (hover || down)) shape.border(g, .75f, (ink and 0xffffff) or 0x78000000)
        if (selected) shape.border(g, .75f, (ink and 0xffffff) or (if (hover) 0xc0000000.toInt() else 0x88000000.toInt()))
        val size = (minOf(area.height, area.width) - 5).coerceIn(5, 13)
        val scale = 1f - if (reduced || !WorkbenchEffect.BUTTON_ELASTICITY.enabled()) 0f else .035f * feedback.press
        if (scale < 1f) {
            val centerX = area.x + area.width * .5f
            val centerY = area.y + area.height * .5f
            g.pose().pushPose()
            g.pose().translate(centerX * (1f - scale), centerY * (1f - scale), 0f)
            g.pose().scale(scale, scale, 1f)
        }
        try {
            val symbol = if (primary && status == State.PROCESSING && icon.isNotEmpty()) "clock" else icon
            if (symbol.isNotEmpty()) {
                val x = area.x + if (labels) 3 else (area.width - size) / 2
                val y = area.y + (area.height - size) / 2
                StarLifterTerminalGlyphs.draw(g, symbol, x, y, size, ink)
                if (!reduced && WorkbenchEffect.VECTOR_MOTION.enabled() && action != null && feedback.activation > .14f &&
                    (!selected || hover || focused)) {
                    val reveal = ((feedback.activation - .12f) * 1.55f).coerceIn(0f, 1f)
                    val alpha = (reveal * 117).roundToInt()
                    StellarResearchVectors.control(g, "workbench_$icon", x.toDouble(), y.toDouble(), size.toDouble(),
                        (ink and 0xffffff) or (alpha shl 24), feedback.activation.toDouble(), reveal.toDouble())
                }
            }
            val offset = if (icon.isEmpty()) 4 else size + 6
            if (labels) line(g, face, area.x + offset, area.y + (area.height - 8) / 2, area.width - offset - 2,
                if (primary || status != State.IDLE || action == null || selected || focused || hover || color == WARNING || color == FAULT) ink else INK,
                if (id == "dock.power" || id == "status") Role.ACTION else Role.BODY, minOf(area.height - 4, 11))
        } finally {
            if (scale < 1f) g.pose().popPose()
        }
        if (responseSince != null) drawReceiptSweep(g, area, responseSince, status, ink)
        if (focused && detail != null || hover && (detail != null || !labels || face != label || action == null) &&
            (detail != null || action == null || hoveredControl == id && now - hoveredSince >= 380)) tooltip = listOfNotNull(label, detail)
    }

    private fun drawReceiptSweep(g: GuiGraphics, area: WorkbenchArea, since: Long, status: State, ink: Int) {
        if (!animateAccents) return
        val age = Util.getMillis() - since
        val duration = if (status == State.FAILED) 200L else 180L
        if (age in 0 until duration) drawSweep(g, area, age, duration, ink, bottom = true)
    }

    fun drawTooltip(g: GuiGraphics, x: Int, y: Int) {
        if (confirmation?.captureSupply == true) {
            materialAt(x.toDouble(), y.toDouble())?.let { row ->
                val stack: ItemStack = row.item
                val material = row.material
                val lines = IngredientValues.itemTooltip(stack) +
                    t("capture.jei.stock", material.held(), material.required(), (material.required() - material.held()).coerceAtLeast(0)) +
                    (if (JeiIntegration.isAvailable()) t("capture.jei.keys") else recipeUnavailable())
                val feedback = materialFeedback?.takeIf { it.first == row.id && now < materialFeedbackUntil }?.second
                g.renderTooltip(font, if (feedback == null) lines else lines + feedback, stack.tooltipImage, stack, x, y)
                return
            }
        }
        if (tooltip.isEmpty()) return
        val width = (owner.width - 24).coerceIn(32, 250)
        val rows = tooltip.flatMap { font.split(it, width) }
        if (rows.isNotEmpty()) g.renderTooltip(font, rows, x, y)
    }

    private fun eligible(button: Button) = when {
        confirmation != null -> button.id.startsWith("modal.")
        dockedDrawerVisible() -> button.id.startsWith("inspector.") ||
            button.id == "dock.workbench_panels" || button.id == "return" || button.id == "leave"
        else -> !button.id.startsWith("modal.")
    }

    private fun behindInventory(button: Button) =
        !button.id.startsWith("inventory.") && !dockedDrawerVisible() && confirmation == null

    private fun pointerEligible(button: Button, x: Double, y: Double) = button.visible && eligible(button) &&
        button.shape.contains(x, y) && (!behindInventory(button) || !layout.inventory.contains(x, y))

    private fun keyboardVisible(button: Button, includeClipped: Boolean = false): Boolean {
        if (!eligible(button)) return false
        val row = button.navigationY
        if (includeClipped && row != null) {
            return layout.navigation.height >= NAV_HEADER + NAV_STEP &&
                (!button.visible || !behindInventory(button) || !button.area.overlaps(layout.inventory))
        }
        if (includeClipped && button.pageY != null && !button.visible) {
            return (if (confirmation == null) pageViewport else modalViewport) >= button.area.height
        }
        return button.visible && (row == null || row >= navScroll && row + NAV_STEP <= navScroll + layout.navigation.height - NAV_HEADER) &&
            (!behindInventory(button) || !button.area.overlaps(layout.inventory))
    }

    private fun keyboardEligible(button: Button) = button.action != null && keyboardVisible(button)

    private fun hit(x: Double, y: Double) = buttons.lastOrNull { pointerEligible(it, x, y) }

    private fun sliderAvailable(id: String?) = buttons.any { it.id == id && keyboardEligible(it) }

    private fun changeFocus(id: String?) {
        if (focus == id) return
        focus = id
        activeSearch.setFocused(id == SEARCH)
        sliders.forEach { (key, slider) -> slider.setFocused(id == key) }
    }

    private fun cancelPress() {
        sliders[pressed]?.cancelEdit()
        pressed = null
        pressedIntent = null
        resources.cancelPress()
    }

    private fun sceneInput(x: Double, y: Double) = nativeNotice?.contains(x, y) != true && confirmation == null && !dockedDrawerVisible() &&
        StarLifterVisual.PREVIEW.enabled() && viewport?.contains(x, y) == true && hit(x, y) == null &&
        !layout.navigation.contains(x, y) && (focusMode || !layout.header.contains(x, y)) &&
        !layout.dock.contains(x, y) && !layout.inventory.contains(x, y) && layout.inspector?.contains(x, y) != true

    /** True consumes input before the native menu. False passes a slot gesture to LDLib. */
    fun press(x: Double, y: Double, button: Int): Boolean {
        if (nativeNotice?.contains(x, y) == true) { cancelPress(); return true }
        activity()
        focusVisible = false
        if (!frame.canHideInventory() && confirmation == null && !dockedDrawerVisible()) {
            cancelPress()
            nativeGesture = button
            return false
        }
        val action = hit(x, y)
        if (action != null) {
            if (button == GLFW_MOUSE_BUTTON_LEFT) {
                if (action.action == null) {
                    if (ambientAllowed()) {
                        personality.disabled("workbench:${action.id}", motion().nowMs())
                        if (action.id.startsWith("camera.") || action.id.startsWith("control.")) observationEvent(Event.LOCKED, action.id)
                    }
                } else {
                    if (action.id == SEARCH && keyboardVisible(action)) {
                        changeFocus(SEARCH)
                        activeSearch.mouseClicked(x, y, button)
                    } else if (action.id != SEARCH && (action.id !in sliders || sliderAvailable(action.id))) {
                        changeFocus(action.id)
                        pressed = action.id
                        pressedIntent = action.intent
                        sliders[action.id]?.mouseClicked(x, y, button)
                    }
                }
            }
            return true
        }
        if (confirmation != null) return true
        if (dockedDrawerVisible()) {
            if (layout.inspector?.contains(x, y) != true) drawerInspectorOpen = false
            return true
        }
        if (openDrawer && layout.inventory.contains(x, y)) {
            if (button == GLFW_MOUSE_BUTTON_LEFT && y < layout.inventory.y + 5) {
                resizeStart = inventoryExtra to y
                return true
            }
            if (frame.playerInventory?.isActive == true) {
                nativeGesture = button
                changeFocus(null)
                return false
            }
            return true
        }
        if (button == GLFW_MOUSE_BUTTON_LEFT && layout.inspectorHandle?.contains(x, y) == true) {
            splitDrag = SplitDrag(preferredInspectorWidth, layout.inspector!!.width, x)
            return true
        }
        if (layout.inspector?.contains(x, y) == true || layout.navigation.contains(x, y) ||
            !focusMode && layout.header.contains(x, y) || layout.dock.contains(x, y)) return true
        changeFocus(null)
        if (page == Page.EXTRACTION && !layout.inventory.contains(x, y) && resources.press(x, y, button)) return true
        if ((button == GLFW_MOUSE_BUTTON_LEFT || button == GLFW_MOUSE_BUTTON_MIDDLE) && sceneInput(x, y)) {
            cameras[page]?.begin(button, motion().nowMs())
        }
        return true
    }

    fun drag(x: Double, y: Double, button: Int, dx: Double, dy: Double): Boolean {
        if (button == nativeGesture) return false
        val slider = sliders[pressed]
        if (slider != null) {
            if (sliderAvailable(pressed)) slider.mouseDragged(x, y, button, dx, dy) else cancelPress()
            return true
        }
        val resize = resizeStart
        val split = splitDrag
        if (split != null) {
            preferredInspectorWidth = (split.shown + (split.pointer - x).roundToInt()).coerceIn(132, 520)
            return true
        }
        if (resize != null) {
            inventoryExtra = (resize.first + (resize.second - y).roundToInt()).coerceIn(0, 64)
            drawer.snapTo((frame.inventoryHeight() + 12 + inventoryExtra).toFloat())
        } else if (confirmation == null) {
            val camera = cameras[page]
            val bounds = viewport
            if (camera != null && bounds != null && camera.owns(button)) camera.drag(dx, dy, bounds.width, bounds.height, motion().nowMs())
            if (activeSearch.isFocused) activeSearch.mouseDragged(x, y, button, dx, dy)
        }
        return true
    }

    fun release(x: Double, y: Double, button: Int): Boolean {
        activity()
        if (button == nativeGesture) {
            nativeGesture = -1
            return false
        }
        if (button == GLFW_MOUSE_BUTTON_LEFT && resizeStart != null) {
            resizeStart = null
            return true
        }
        if (button == GLFW_MOUSE_BUTTON_LEFT && splitDrag != null) {
            splitDrag = null
            ShanhaiUiClientConfig.saveWorkbenchInspectorWidth(preferredInspectorWidth)
            return true
        }
        val target = pressed
        if (button == GLFW_MOUSE_BUTTON_LEFT && target != null) {
            val intent = pressedIntent
            pressed = null
            pressedIntent = null
            val slider = sliders[target]
            if (slider != null) {
                if (slider.isEditing && sliderAvailable(target)) slider.mouseReleased(x, y, button)
                else slider.cancelEdit()
                return true
            }
            val hit = hit(x, y)
            if (hit?.id == target && hit.intent == intent) hit.action?.invoke()
            return true
        }
        if (page == Page.EXTRACTION && resources.release(x, y, button, terminal, sync.recipe(),
                confirmation == null && !dockedDrawerVisible() && !layout.inventory.contains(x, y) && hit(x, y) == null)) return true
        val camera = cameras[page] ?: return true
        if (!camera.owns(button)) return true
        val click = camera.release(motion().nowMs())
        if (!sceneInput(x, y)) return true
        if (!click) {
            if (button == GLFW_MOUSE_BUTTON_LEFT) observationEvent(Event.ORBIT)
            return true
        }
        if (button == GLFW_MOUSE_BUTTON_LEFT) {
            val part = StarLifterTerminalPreview.pickWorkbenchTarget((x / owner.width).toFloat(), (y / owner.height).toFloat())
            if (part != null && part.ring() < 0) {
                showCue("stellar")
                observationEvent(Event.STAR)
                observationEvent(Event.OBSERVATION)
            } else if (page == Page.OVERVIEW || page == Page.DIAGNOSTIC || page == Page.EXTRACTION) {
                if (part == null) selectedRing = -1 else {
                    selectRing(part.ring())
                    observationEvent(Event.OBSERVATION)
                }
            }
        }
        return true
    }

    fun scroll(x: Double, y: Double, delta: Double): Boolean {
        if (nativeNotice?.contains(x, y) == true) return true
        activity()
        val step = (delta * 18).roundToInt()
        val inspector = layout.inspector
        val model = viewport
        when {
            confirmation != null -> {
                cancelPress()
                modalOffset = (modalOffset - step).coerceIn(0, modalMaxOffset)
            }
            layout.inventory.contains(x, y) && !dockedDrawerVisible() -> Unit
            inspector?.contains(x, y) == true -> inspectorScroll = (inspectorScroll - step).coerceIn(0, inspectorContent)
            dockedDrawerVisible() -> Unit
            layout.navigation.contains(x, y) -> navScroll = (navScroll - step).coerceAtLeast(0)
            page == Page.EXTRACTION && resources.scroll(x, y, step) -> Unit
            model?.contains(x, y) == true && StarLifterVisual.PREVIEW.enabled() -> cameras[page]?.wheel(delta,
                (x - model.x) / model.width - .5, (y - model.y) / model.height - .5, motion().nowMs())
            layout.workspace.contains(x, y) -> {
                val previous = pageScroll[page.ordinal]
                pageScroll[page.ordinal] = (previous - step).coerceIn(0, (pageContent - pageViewport).coerceAtLeast(0))
                if (page == Page.RENDER && previous != pageScroll[page.ordinal] && pressed in sliders) cancelPress()
            }
        }
        return true
    }

    fun key(key: Int, scan: Int, modifiers: Int): Boolean {
        activity()
        if (key == GLFW_KEY_F11) return false
        if (key == GLFW_KEY_ESCAPE) {
            when {
                confirmation != null -> closeConfirmation()
                pressed != null || resources.isPressed -> cancelPress()
                resizeStart != null -> { inventoryExtra = resizeStart!!.first; drawer.snapTo((frame.inventoryHeight() + 12 + inventoryExtra).toFloat()); resizeStart = null }
                splitDrag != null -> {
                    preferredInspectorWidth = splitDrag!!.saved
                    splitDrag = null
                }
                activeSearch.isFocused -> changeFocus(null)
                dockedDrawerVisible() -> drawerInspectorOpen = false
                focusMode -> setMode(beforeImmersion)
                !frame.canHideInventory() -> return false
                openDrawer -> toggleInventory()
                else -> exit()
            }
            return true
        }
        if (activeSearch.isFocused && buttons.any { it.id == SEARCH && keyboardEligible(it) } &&
            activeSearch.keyPressed(key, scan, modifiers)) return true
        if (key == GLFW_KEY_TAB) {
            focusVisible = true
            cancelPress()
            val order = buttons.filter { keyboardVisible(it, includeClipped = true) }
            if (order.isEmpty()) return true
            val index = order.indexOfFirst { it.id == focus }
            val backwards = modifiers and GLFW_MOD_SHIFT != 0
            val next = (1..order.size).asSequence().map { offset ->
                order[Math.floorMod(if (backwards) maxOf(0, index) - offset else index + offset, order.size)]
            }.firstOrNull { it.action != null } ?: return true
            next.navigationY?.let { y ->
                val height = layout.navigation.height - NAV_HEADER
                navScroll = navScroll.coerceIn((y + NAV_STEP - height).coerceAtLeast(0).coerceAtMost(y), y)
            }
            next.pageY?.let { y ->
                if (confirmation != null) {
                    val height = materialTargets[next.id]?.block?.layout()?.height() ?: next.area.height
                    val high = y.coerceAtMost(modalMaxOffset)
                    val low = (y + height - modalViewport).coerceIn(0, high)
                    modalOffset = modalOffset.coerceIn(low, high)
                } else {
                    val low = (y + next.area.height - pageViewport).coerceAtLeast(0)
                    val high = minOf(y, (pageContent - pageViewport).coerceAtLeast(0))
                    pageScroll[page.ordinal] = pageScroll[page.ordinal].coerceIn(minOf(low, high), high)
                }
            }
            changeFocus(next.id)
            return true
        }
        val focused = buttons.firstOrNull { it.id == focus && keyboardEligible(it) }
        if (focused != null && sliders[focus]?.keyPressed(key, scan, modifiers) == true) return true
        if (key == GLFW_KEY_ENTER || key == GLFW_KEY_KP_ENTER || key == GLFW_KEY_SPACE) {
            val action = focused?.action
            if (action != null) { focusVisible = true; action(); return true }
        }
        if (confirmation?.captureSupply == true && modifiers == 0 &&
            (key == GLFW_KEY_A || key == GLFW_KEY_R || key == GLFW_KEY_U)) {
            val window = client.window
            val x = client.mouseHandler.xpos() * window.guiScaledWidth / window.screenWidth
            val y = client.mouseHandler.ypos() * window.guiScaledHeight / window.screenHeight
            materialAt(x, y)?.let { row ->
                when (key) {
                    GLFW_KEY_A -> bookmarkMaterial(row)
                    GLFW_KEY_R -> lookupMaterial(row, Direction.OBTAINING)
                    GLFW_KEY_U -> lookupMaterial(row, Direction.USES)
                }
            }
            return true
        }
        if (confirmation != null || dockedDrawerVisible() || activeSearch.isFocused) return true
        if (key == GLFW_KEY_I) { toggleInventory(); return true }
        if (key == GLFW_KEY_SLASH && buttons.any { it.id == SEARCH && keyboardEligible(it) }) {
            focusVisible = true
            changeFocus(SEARCH)
            return true
        }
        if (modifiers and GLFW_MOD_ALT != 0 && key in GLFW_KEY_1..GLFW_KEY_8) {
            select(Page.entries[key - GLFW_KEY_1]); return true
        }
        if (key == GLFW_KEY_R && viewport != null) { cameras[page]?.reset(motion().nowMs()); return true }
        return !(openDrawer && layout.inventory.contains(mouseX.toDouble(), mouseY.toDouble()))
    }

    fun typed(character: Char, modifiers: Int): Boolean {
        if (activeSearch.isFocused && buttons.any { it.id == SEARCH && keyboardEligible(it) }) activeSearch.charTyped(character, modifiers)
        return true
    }

    private fun select(target: Page) {
        if (target == page) return
        if (focusMode && target !in listOf(Page.OVERVIEW, Page.STAR)) {
            setMode(beforeImmersion)
            if (focusMode) return
        }
        cameras[page]?.cancel(motion().nowMs())
        cancelPress()
        if (focus == SEARCH || focus in sliders) changeFocus(null)
        page = target
        buttons.clear()
        terminal.refreshEvolutionSubscription()
        observationEvent(Event.PAGE, target.icon)
        drawerInspectorOpen = false
        val switchedAt = motion().nowMs()
        selection.animateTo(target.ordinal * 100f, switchedAt)
        fadeWorkspace(switchedAt)
        inspectorOpenedAt = switchedAt
        viewport = null
        inspectorScroll = 0
        StarLifterTerminalSounds.NAVIGATE.play()
    }

    private fun toggleInspector() {
        if (!frame.checkInventoryIdle()) return
        val input = measured ?: return
        val natural = measure(input, true)
        if (natural.inspectorDrawer) {
            drawerInspectorOpen = !drawerInspectorOpen
            cancelPress()
            if (focus == SEARCH || focus in sliders) changeFocus(null)
            hiddenInspectors.remove(pageKey)
        } else if (!hiddenInspectors.add(pageKey)) hiddenInspectors.remove(pageKey)
        savePageLayouts()
    }

    private fun navigationLabel() = work("navigation.${navigation.name.lowercase(Locale.ROOT)}")

    private fun cycleNavigation() {
        navigation = WorkbenchNavigation.entries[(navigation.ordinal + 1) % WorkbenchNavigation.entries.size]
        navigation.save()
    }

    private fun setMode(target: WorkbenchMode) {
        if (target == mode || !frame.checkInventoryIdle()) return
        if (target == WorkbenchMode.IMMERSIVE) {
            beforeImmersion = mode
            if (page !in listOf(Page.OVERVIEW, Page.STAR)) select(Page.OVERVIEW)
            if (openDrawer) toggleInventory()
        }
        mode = target
        mode.save()
        drawerInspectorOpen = false
        cancelPress()
        fadeWorkspace()
    }

    private fun fadeWorkspace(at: Long = motion().nowMs()) {
        feedbackMotion.pageChanged(at, !animateAccents)
    }

    private fun loadPageLayouts() {
        hiddenInspectors.clear()
        collapsedModules.clear()
        collapsedModules += "star.engineeringIdentity"
        collapsedModules += "diagnostic.engineeringSync"
        moduleOrder.clear()
        hudLayer = 0; hudOpacity = 100
        for (entry in ShanhaiUiClientConfig.workbenchPageLayouts().split(';')) {
            val parts = entry.split(':', limit = 4)
            if (parts.size == 3 && parts[0] == "spatialHUD") {
                hudLayer = parts[1].toIntOrNull()?.coerceIn(0,15) ?: 0
                hudOpacity = parts[2].toIntOrNull()?.coerceIn(50,100) ?: 100
                continue
            }
            if (parts.size != 4 || Page.entries.none { it.icon == parts[0] }) continue
            val key = parts[0]
            if (parts[1] == "1") hiddenInspectors += key
            // Keep persisted expansion states, including deliberately expanded secondary information.
            collapsedModules.removeAll { it.startsWith("$key.") }
            collapsedModules += parts[2].split(',').filter(String::isNotEmpty).map { "$key.$it" }
            moduleOrder[key] = parts[3].split(',').filter(String::isNotEmpty)
        }
    }

    private fun savePageLayouts() {
        val preference = Page.entries.joinToString(";") { target ->
            val key = target.icon
            val collapsed = collapsedModules.filter { it.startsWith("$key.") }.joinToString(",") { it.substringAfter('.') }
            "$key:${if (key in hiddenInspectors) 1 else 0}:$collapsed:${moduleOrder[key].orEmpty().joinToString(",")}"
        }
        ShanhaiUiClientConfig.saveWorkbenchPageLayouts("$preference;spatialHUD:$hudLayer:$hudOpacity")
    }

    private fun restoreLayout() {
        navigation = WorkbenchNavigation.current()
        mode = WorkbenchMode.current()
        preferredInspectorWidth = ShanhaiUiClientConfig.workbenchInspectorWidth()
        drawerInspectorOpen = false
        if (openDrawer) toggleInventory()
        verticalLinks = false
        loadPageLayouts()
    }

    private fun toggleInventory() {
        if (!frame.checkInventoryIdle()) return
        cancelPress()
        openDrawer = !openDrawer
        drawer.animateTo(if (openDrawer) (frame.inventoryHeight() + 12 + inventoryExtra).toFloat() else 0f, motion().nowMs())
    }

    private fun stateColor(status: net.minecraft.nbt.CompoundTag, tick: Double): Int {
        val stage = visual.stage(tick)
        return when {
            !sync.ready() || !status.contains("formed") -> MUTED
            !status.getBoolean("formed") -> WARNING
            stage == StarLifterLifecycle.Stage.EMERGENCY -> FAULT
            stage == StarLifterLifecycle.Stage.OVERLOAD -> WARNING
            !status.getBoolean("work") -> MUTED
            reason != null -> WARNING
            else -> StellarTerminalPresentation.accent(stage)
        }
    }

    private fun exit() { if (frame.checkInventoryIdle()) StarLifterTerminalDisplay.closeFor(owner) }

    private fun workLabel(working: Boolean) = t(if (working) "action.pause_harvest" else "action.resume_harvest")

    private fun workBlocker(status: net.minecraft.nbt.CompoundTag): Pair<Component, Component>? = when {
        !sync.ready() -> work("receipt.sync") to t("sync")
        !sync.controlsAllowed() -> work("receipt.read_only") to t("action.read_only")
        !status.getBoolean("work") && !status.getBoolean("formed") -> t("state.unformed") to work("control.unformed")
        else -> null
    }

    private fun toggleWork(expected: Boolean) {
        val current = sync.group("status")
        if (current.getBoolean("work") == expected && workBlocker(current) == null) sync.submit(Command.WORK, !expected)
    }

    override fun close() {
        StarLifterProfile.releaseTerminal(this)
        cancelPress()
        cameras.values.forEach(StarLifterCamera::close)
        scene.close()
        controlMotion.clear()
        personality.resetObservations()
        drawer.close()
        navMotion.close()
        inspectorMotion.close()
        inspectorReveal.close()
        selection.close()
        feedbackMotion.close()
        modalReveal.close()
        guideOpacity.close()
        transparency.close()
        slidable.forEach(StellarSceneOption::cancelPreview)
    }

    init {
        loadPageLayouts()
        if (!focusMode && ShanhaiUiClientConfig.starLifterWorkbenchInventoryPinned()) toggleInventory()
    }

    companion object {
        private const val CONDITION_LINE = 11
        private const val NAV_STEP = 20
        private const val NAV_HEADER = 20
        private const val NAV_HEIGHT = NAV_HEADER + 10 * NAV_STEP + 7
        private const val SEARCH = "search"
        private val SETTING_GROUPS = listOf("terminal", "preview", "world", "effects", "background", "motion", "audio", "performance")
        fun t(key: String, vararg arguments: Any): Component = Component.translatable(StarLifterTerminal.TEXT + key, *arguments)
        fun work(key: String, vararg arguments: Any): Component = t("workbench.$key", *arguments)
    }
}
