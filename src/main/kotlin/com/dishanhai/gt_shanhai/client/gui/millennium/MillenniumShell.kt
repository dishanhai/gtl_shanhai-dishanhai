package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.client.ShanhaiKeyMappings.MILLENNIUM_DISPLAY
import com.dishanhai.gt_shanhai.client.ShanhaiKeyMappings.MILLENNIUM_SKY
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalActionStyle
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalIcons
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalTypography
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalTypography.Role
import com.dishanhai.gt_shanhai.client.renderer.preview.MillenniumSky
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumControllerMachine
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarWorkbenchFoundation
import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea
import com.dishanhai.sh_better_ui.client.gui.scaled.RoundedCorners
import com.lowdragmc.lowdraglib.gui.modular.ModularUIGuiContainer
import com.mojang.blaze3d.platform.InputConstants
import net.minecraft.client.KeyMapping
import net.minecraft.client.Minecraft
import net.minecraftforge.client.settings.KeyModifier
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner
import net.minecraft.core.BlockPos
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.contents.TranslatableContents
import org.joml.Vector2i
import org.lwjgl.glfw.GLFW.*

internal const val M_TITLE = 0xfff6faff.toInt()
internal const val M_TEXT = 0xffe1eeff.toInt()
internal const val M_MUTED = 0xffbbcee7.toInt()
internal const val M_ACCENT = 0xffd1ccff.toInt()
internal const val M_WARN = 0xfff2be73.toInt()
internal const val M_ERROR = 0xfff49790.toInt()
internal const val M_LINE = 0x4bbfcddd
internal const val M_SURFACE = 0xff0e1c2d.toInt()

internal fun WorkbenchArea.plate(g: GuiGraphics, face: Int, edge: Int = 0) =
    RoundedCorners.draw(g, x.toFloat(), y.toFloat(), width.toFloat(), height.toFloat(), 5f,
        if (edge == 0) 0f else 1f, edge, face)

private const val KEY = "gt_shanhai.millennium.ui.shell."
private fun label(id: String) = Component.translatable(KEY + id)
private val skyTitles = listOf("tide", "vangogh", "sky_off", "eternal", "aurora", "nebula", "binary", "auto",
    "sundown", "lunar", "heliosphere", "rings")
internal fun skyTitle(id: Int) = label(skyTitles.getOrElse(id) { "auto" })
private fun MillenniumDockAction.at(region: String) =
    MillenniumDockAction(region + ":" + id, label, run, reason, description)

// Anchor the native tooltip by its measured bottom edge. A cursor offset alone can put it
// across the last inspector row at 320x240 or the final step in a compact task.
private val aboveDock = ClientTooltipPositioner { _, _, x, y, _, height -> Vector2i(x, y - height) }

// Native pointer placement can cover the selected quality or the next switch. Use the
// gap to the left of the sheet, or the strip below it while keeping the dock exposed.
internal fun MillenniumLayout.preferenceHintSpace(): WorkbenchArea {
    val sheet = appearance
    val gap = sheet.x - bar.x
    if (gap >= 180) {
        val width = minOf(340, gap)
        return WorkbenchArea(sheet.x - width, sheet.y, width, 60)
    }
    val end = if (notice == null || notice.bottom <= sheet.bottom) foreground.right - bar.x else bar.right
    return WorkbenchArea(bar.x, sheet.bottom, minOf(340, end - bar.x), minOf(48, dock.y - sheet.bottom))
}

internal fun MillenniumLayout.railHint(g: GuiGraphics, font: Font, tip: Component, observing: Boolean,
                                       readingBottom: Int, compact: Component? = null, elapsed: Long = 0L,
                                       rail: WorkbenchArea = navigation): Boolean {
    val space = hintSpace(observing, readingBottom, rail)
    val lineH = maxOf(10, font.lineHeight + 1)
    fun height(count: Int) = if (count == 1) maxOf(8, font.lineHeight - 1) else count * lineH
    for (text in listOfNotNull(tip, compact).distinct()) {
        for (box in space) {
            val lines = font.split(text, box.width - 12)
            if (lines.isNotEmpty() && height(lines.size) <= box.height - 12) {
                g.renderTooltip(font, lines, aboveDock, box.x + 6, box.bottom - 6)
                return true
            }
        }
    }
    // At minimum size the two gestures may need their own beats. Never put a pop-up
    // over the table to make it fit; keep complete lines in the same measured safe band.
    if (observing && !MillenniumGlass.reduceMotion) {
        val box = space.maxByOrNull { it.width } ?: return false
        val available = box.height - 12
        val rows = if (available >= height(1)) maxOf(1, available / lineH) else 0
        if (rows <= 0) return false
        val lines = font.split(compact ?: tip, box.width - 12)
        if (lines.isNotEmpty()) {
            val chunks = lines.chunked(rows)
            g.renderTooltip(font, chunks[((elapsed / 1_500_000_000L) % chunks.size).toInt()],
                aboveDock, box.x + 6, box.bottom - 6)
            return true
        }
    }
    return false
}

internal class MillenniumShell(val machine: MillenniumControllerMachine, val host: ModularUIGuiContainer) {
    private val client = Minecraft.getInstance()
    private val letters = TerminalTypography.forMillennium()
    private val identity = label("station_title")
    private val pages = MillenniumOpsPage.entries
    private val labels = pages.map { label("ops_" + it.key) }
    private val compactLabels = pages.map { label("ops_short_" + it.key) }
    private val railIcons = arrayOf("overview", "extraction", "network", "distinct_io", "machine_parts", "diagnostic", "power")
    private val visualOrder = listOf(0, 7, 1, 2, 3, 4, 5, 6)
    private var windowed = false
    private var folded = false
    private var upgrading = false
    private var readings = false
    private val stages = MillenniumStageView()
    private val homeCamera = MillenniumBenchCamera()
    private val camera get() = if (upgrading) stages.camera else homeCamera
    private var cameraReady = false
    private val tree get() = research.visible && !upgrading
    private fun cameraArea() = if (upgrading) MillenniumStageLayout(layout).model else layout.overviewModel
    private fun cameraHit(x: Double, y: Double) =
        cameraReady && (upgrading || page == 0) && cameraArea().contains(x, y)

    private val motion = MillenniumMotion()
    private val entrance = MillenniumMotion.Entrance()
    private var introductionAnnounced = false
    private val opening by lazy(LazyThreadSafetyMode.NONE) { MillenniumOpening() }
    private val touch = MillenniumMotion.Touch()
    private val routes = MillenniumMotion.Pages()
    private val railPanel = MillenniumMotion.Panel()
    private val appearancePanel = MillenniumMotion.Panel()
    private val reportCue = MillenniumMotion.Cue<Boolean>(180L)
    private val stateCue = MillenniumMotion.Cue<String>(410L)
    private val windowPanel = MillenniumMotion.Panel(240L, 220L)
    private var windowAmount = 0f
    private var tooltipKey: Component? = null
    private var tooltipAfter = 0L
    private var gestureUntil = 0L
    private val preferences = arrayOf(label("glass_quality"), label("glass_opaque"), label("glass_still"), label("glass_close"))
    private val qualityNames = arrayOf(label("glass_low"), label("glass_medium"), label("glass_high"))
    private val appearance = label("appearance")
    private val compactIdentity = label("identity_short")

    // The two Forge mappings are editable. Reserved controls and duplicate bindings never
    // steal focus traversal, activation, native inventory, or observation gestures.
    private fun usable(key: KeyMapping?): Boolean {
        if (key == null || key.isUnbound || key.key.type == InputConstants.Type.MOUSE ||
            key.key == client.options.keyInventory.key) return false
        if (MILLENNIUM_SKY.key == MILLENNIUM_DISPLAY.key &&
            MILLENNIUM_SKY.keyModifier == MILLENNIUM_DISPLAY.keyModifier) return false
        return key.key.type != InputConstants.Type.KEYSYM || when (key.key.value) {
            GLFW_KEY_ESCAPE, GLFW_KEY_TAB, GLFW_KEY_ENTER, GLFW_KEY_KP_ENTER, GLFW_KEY_SPACE,
            GLFW_KEY_LEFT_BRACKET, GLFW_KEY_RIGHT_BRACKET, GLFW_KEY_I, GLFW_KEY_R,
            in GLFW_KEY_1..GLFW_KEY_3, in GLFW_KEY_RIGHT..GLFW_KEY_END -> false
            else -> true
        }
    }

    private fun shortcut(mapping: KeyMapping?): Component = when {
        mapping == null || mapping.isUnbound -> label("shortcut_off")
        !usable(mapping) -> label("shortcut_reserved")
        else -> mapping.translatedKeyMessage
    }

    private fun matches(mapping: KeyMapping, key: Int, scan: Int, modifiers: Int) =
        usable(mapping) && (modifiers == 0 || mapping.keyModifier != KeyModifier.NONE) &&
            mapping.isActiveAndMatches(InputConstants.getKey(key, scan))

    private val click = Component.translatable("gt_shanhai.millennium.ui.observation.click")
    private val rotate = Component.translatable("gt_shanhai.millennium.ui.observation.drag")
    private val gesture = Component.translatable(KEY + "gesture", click, rotate)
    private val gestureRows = Component.empty().append(click).append("\n").append(rotate)
    private val help = label("close_terminal_hint")
    private val expand = label("nav_open")
    private val collapse = label("nav_close")
    private val keys = label("keys")
    private var announceSky = false
    private var nativeFocus: Pair<Int, String?>? = null
    private val dock = MillenniumDock()
    private val headerOptions = MillenniumDockAction("header:display", appearance, ::toggleOptions)
    private val closePanel = MillenniumDockAction("exit", label("close_terminal"), { exit = true })
    private val toggle = MillenniumDockAction("expand", expand, ::toggleRail)
    private val fold = MillenniumDockAction("fold", collapse, ::toggleRail)
    private val headerToggle = toggle.at("header")
    private val headerFold = fold.at("header")
    private val skyAction = MillenniumDockAction("sky", label("sky"), ::cycleSky)
    private val readingsAction = MillenniumDockAction("gt", wb("readings"), ::showReadings)
    private val catalogAction = MillenniumDockAction("recipes", wb("recipes"), { recipes(null) })
    private val exitStage = MillenniumDockAction("exit-preview", techText("up"), ::exitPreview)
    private val unsent = label("unsent")
    private val reviewTarget = label("target_changed")
    private var reviewUntil = 0L
    private val observe = MillenniumDockAction("observe", label("view"), { navigate(MillenniumOpsPage.OBSERVATION, -1) })
    private val details = listOf("inspect", "close").map {
        MillenniumDockAction("details:" + it, Component.translatable("gt_shanhai.millennium.ui.observation." + it),
            { observation.key(GLFW_KEY_I) })
    }
    private val headerDetails = details.map { it.at("header") }
    private val diagnose = MillenniumDockAction("diagnose-structure",
        Component.translatable("gt_shanhai.millennium.ui.work.view_diagnostics"),
        { navigate(MillenniumOpsPage.DIAGNOSTICS, -1) })
    private val leaveObservation = MillenniumDockAction("exit-observation", label("exit_observation"), {
        if (!returnToSource()) { open(0); input.sync(page) }
    })
    private var expanded = false
    private var returning: MillenniumDockAction? = null
    private val input = MillenniumInput(::open)
    private val view = lazy(LazyThreadSafetyMode.NONE) { MillenniumObservation(machine) }
    private val observation by view
    fun coversWorld() = !production.visible && !miningDesk.visible && !suspended && view.isInitialized() &&
        observation.coversWindow(client.window.width, client.window.height)
    private val actions = MillenniumActions(machine, host)
    val production = com.dishanhai.gt_shanhai.client.gui.terminal.ProductionDesk(host, true)
    private val research = MillenniumTechBoard(letters, actions)
    private var researchFocus: Pair<Int, String?>? = null
    private val miningDesk = MillenniumMiningDesk(letters, actions, ::leaveMining)
    private var miningFocus: Pair<Int, String?>? = null
    private val workspace = MillenniumWorkspace(::navigate, ::command, ::openPort, machine)
    init {
        MillenniumResearchSky.enter(net.minecraft.Util.getMillis())
        workspace.onResearch = { openResearch() }
        workspace.onProduction = { if (workReady) production.open() }
        workspace.onUpgrade = { upgrade() }
        research.onStructure = { upgrade() }
        research.onRecipe = { recipes(it) }
    }

    private fun measure() = MillenniumLayout(host.width, host.height,
        StellarWorkbenchFoundation.notice(host.width, client), windowed, folded, windowAmount)
    private var layout = MillenniumLayout(host.width, host.height)
    private var rail = layout.navigation
    private var tiles = layout.tabs
    private var page = MillenniumOpsPage.OVERVIEW.ordinal
    // Return to a live route and its selection, never an old callback or a cached machine sample.
    private data class Origin(
        val caption: Component,
        val focus: Pair<Int, String?>,
        val selection: Pair<Int, List<MillenniumWorkspace.Cursor>>?,
        val observed: ObservationControls.Bookmark?,
        val research: MillenniumTechBoard.Bookmark? = null,
        val parkedJob: Pair<Int, List<MillenniumWorkspace.Cursor>>? = null,
    )
    private var origins = MillenniumRouteHistory<Origin>()
    private var navigationOrigin: Pair<Int, String?>? = null
    private var railKeyboard = false
    private val observing get() = !upgrading && page == MillenniumOpsPage.OBSERVATION.ordinal
    private val railVisible get() = !observing && layout.hasRail
    private var announce = true
    private var exit = false
    private var heldKey: Int? = null
    private var dragButton = -1
    private var buttons = 0
    private var suspended = false
    var shown = available()
        private set

    private fun available() = host.width >= 320 && host.height >= 240 && host.menu.carried.isEmpty

    fun resize() {
        // A reflow isn't a departure: keep selection, drawer progress and the live subscription.
        val keep = shown && available()
        val focus = input.focused
        val action = dock.focusId
        cancel(keepView = keep)
        layout = measure()
        reflowRail()
        if (layout.deferHeader && input.optionsOpen) input.toggleOptions()
        if (keep) {
            if (railVisible) input.restore(focus)
            dock.restore(action)
        }
        if (!available()) shown = false
    }

    val returningHome get() = actions.atController && !actions.transferring
    fun switchingEditor(x: Double, y: Double) = actions.switchingEditor(x, y)

    fun resumeController() {
        if (!available()) {
            close()
            return
        }
        input.sync(page)
        nativeFocus?.let(::restoreFocus)
        nativeFocus = null
        input.resume { glfwGetKey(client.window.window, it) != GLFW_RELEASE }
        shown = true
        announce = true
    }

    fun cancel(keepView: Boolean = false) {
        stages.cancelDrag()
        if (miningDesk.visible) {
            if (keepView) miningDesk.interrupt() else miningDesk.leave()
        }
        if (!keepView) miningFocus = null
        input.cancel(keepView)
        navigationOrigin = null
        if (view.isInitialized()) {
            if (keepView) observation.resize() else observation.onLeave()
        }
        dock.cancel()
        camera.finish(true)
        if (keepView) research.cancelGesture() else {
            readings = false
            upgrading = false
            research.leave()
            researchFocus = null
        }
        announceSky = false
        if (!keepView) {
            expanded = false
            motion.reset()
            routes.reset()
            railPanel.reset()
            appearancePanel.reset()
            reflowRail()
            actions.update(active = false, detailed = false)
        }
        routes.invalidate()
        workspace.cancel(keepView)
        touch.clear()
        tooltipKey = null
        gestureUntil = 0L
        heldKey = null
        dragButton = -1
        buttons = 0
        exit = false
        if (!keepView) production.dispose()
    }

    fun blur() {
        production.blur()
        if (suspended) return
        entrance.pause()
        suspended = true
        val (railFocus, dockFocus) = dock.bookmark(input.focused)
        cancelGesture()
        if (research.visible) research.interrupt()
        if (miningDesk.visible) miningDesk.interrupt()
        restoreFocus(railFocus to dockFocus)
        heldKey = null
        buttons = 0
        exit = false
        if (view.isInitialized()) observation.pause()
    }

    private fun resizeDesk(size: Boolean) {
        cancelGesture()
        if (size) windowed = !windowed else folded = !folded
        layout = measure()
        reflowRail()
        routes.invalidate()
        MillenniumTechSounds.play("select")
    }

    private fun canOpenMining() = shown && !suspended && !tree && !upgrading && !readings &&
        !production.visible && !miningDesk.visible && !input.optionsOpen && !workspace.confirmingChange &&
        !actions.pending && !actions.stale && actions.snapshot != null && workReady

    private fun openMining() {
        if (!canOpenMining()) return
        miningFocus = dock.bookmark(input.focused)
        workspace.leavePage()
        cancelGesture()
        expanded = false
        cameraReady = false
        if (view.isInitialized()) observation.pause()
        miningDesk.open()
    }

    private fun leaveMining() {
        miningDesk.leave()
        cancelGesture()
        miningFocus?.let(::restoreFocus)
        miningFocus = null
        announce = true
    }

    private fun openResearch() {
        if (input.optionsOpen || suspended) return
        if (!research.visible) {
            researchFocus = dock.bookmark(input.focused)
            workspace.leavePage()
            research.open()
        }
        cancelGesture()
        expanded = false
        upgrading = false
    }

    private fun upgrade() {
        if (suspended || input.optionsOpen) return
        MillenniumResearchSky.change(net.minecraft.Util.getMillis(), false)
        cancelGesture()
        expanded = false
        workspace.leavePage()
        stages.open(actions.snapshot?.research(), research.selectedNode.takeIf { research.visible }, actions.constructionReply)
        cameraReady = false
        upgrading = true
        reflowRail()
        MillenniumTechSounds.play("select")
        client.narrator.sayNow(techText("upgrade"))
    }

    private fun exitPreview() {
        stages.camera.finish(true)
        cameraReady = false
        upgrading = false
        dock.cancel()
        reflowRail()
    }

    private fun showReadings() {
        cancelGesture()
        reportCue.reset()
        readings = true
        client.narrator.sayNow(wb("readings"))
    }

    private fun recipes(node: String?) {
        val job = MillenniumOpsPage.JOB
        if (node != null && tree) {
            val source = origin().copy(caption = millenniumWorkLabel("research"),
                focus = researchFocus ?: dock.bookmark(input.focused),
                research = research.bookmark(),
                parkedJob = if (page == job.ordinal) null else workspace.bookmark(job))
            research.leave()
            researchFocus = null
            // A new catalogue on JOB is still a distinct task, even if JOB was behind the tree.
            origins.visit(page, job.ordinal, true) { source }
            switchTo(job.ordinal)
            input.sync(page)
        } else {
            if (research.visible) research.leave()
            if (upgrading) exitPreview()
            navigate(job, contextual = true)
        }
        workspace.showRecipes(node)
    }

    fun charTyped(c: Char) {
        if (tree && !suspended) research.charTyped(c)
    }

    private fun open(index: Int) {
        if (upgrading) {
            if (research.visible) research.leave()
            exitPreview()
        }
        expanded = false
        if (index in pages.indices && page != index) {
            navigate(pages[index])
            if (railKeyboard && railVisible && input.focused < 0 && !dock.focused) input.restore(index)
        }
    }

    private fun switchTo(index: Int) {
        MillenniumResearchSky.change(net.minecraft.Util.getMillis(), false)
        MillenniumTechSounds.play("move")
        if (view.isInitialized()) observation.switchPage()
        workspace.leavePage()
        routes.invalidate()
        dock.cancel()
        returning = origins.previous?.let { previous ->
            MillenniumDockAction("back:" + previous.page, Component.translatable(KEY + "back_to", previous.state.caption),
                { returnToSource() })
        }
        dragButton = -1
        page = index
        reviewUntil = 0L
        reflowRail()
        gestureUntil = if (observing) System.nanoTime() + 3_360_000_000L else 0L
        announce = true
    }

    private fun restoreFocus(position: Pair<Int, String?>) {
        if (railVisible) input.restore(position.first)
        dock.restore(position.second)
    }

    private fun restoreOrigin(origin: Origin, returnToResearch: Boolean = false) {
        origin.parkedJob?.let { workspace.restore(MillenniumOpsPage.JOB, it) }
        origin.selection?.let { workspace.restore(pages[page], it) }
        origin.observed?.let { observation.restore(it) }
        restoreFocus(origin.focus)
        if (returnToResearch) origin.research?.let {
            researchFocus = origin.focus
            research.restore(it)
        }
    }

    private fun origin(): Origin {
        val detail = if (pages[page] == MillenniumOpsPage.JOB) workspace.subTitle else null
        return Origin(detail ?: compactLabels[page], navigationOrigin ?: dock.bookmark(input.focused),
            if (observing) null else workspace.bookmark(pages[page]),
            if (observing && view.isInitialized()) observation.bookmark() else null)
    }

    /** Native LDLib → recipe viewer → same live native menu. Carry only UI values; in particular no
     * container, player, widget, GPU target, machine reading or actionable command crosses screens. */
    fun nativeReturn(): (MillenniumShell) -> Unit {
        val trail = origins
        val current = origin()
        val landing = nativeFocus
        val index = page
        val summary = workspace.overviewVisible
        return { next ->
            next.entrance.skip()
            next.origins = trail
            next.switchTo(index)
            next.input.sync(index)
            next.restoreOrigin(current)
            next.nativeFocus = landing
            if (!summary) next.workspace.foldOverview()
            next.shown = false // Check the actual LDLib page on the next draw, including JEI returns.
        }
    }

    private fun navigate(target: MillenniumOpsPage, part: Int = -1, contextual: Boolean = false) {
        if (upgrading) {
            if (research.visible) research.leave()
            exitPreview()
        }
        if (target.ordinal != page) {
            val prior = origins.visit(page, target.ordinal, contextual, ::origin)
            switchTo(target.ordinal)
            input.sync(page)
            if (prior != null) restoreOrigin(prior)
            else if (target == MillenniumOpsPage.DIAGNOSTICS) workspace.beginDiagnosis()
            // A global entry is not a return link, even when it hits a saved page in the trail.
            if (!contextual && target == MillenniumOpsPage.IO) workspace.beginPorts()
        }
        if (target == MillenniumOpsPage.OBSERVATION && part >= 0) {
            observation.selectPart(layout, part)
        }
    }

    private fun returnToSource(): Boolean {
        val origin = origins.back() ?: return false
        switchTo(origin.page)
        input.sync(page)
        restoreOrigin(origin.state, returnToResearch = true)
        return true
    }

    private fun close() {
        if (client.screen === host && client.player?.containerMenu === host.menu) host.onClose()
    }

    private fun yieldToEditor() {
        if (nativeFocus == null) nativeFocus = dock.bookmark(input.focused)
        shown = false
        cancel()
    }

    private fun command(kind: String, value: Int) {
        if (suspended || !shown || client.screen !== host || client.player?.containerMenu !== host.menu) return
        // Every route (dock, focused control or a keyboard shortcut) reaches this dispatch gate.
        if ((kind == "enable" || kind == "mode" || kind == "directions") && !workReady) return
        when (kind) {
            "enable" -> if (value == 0 || value == 1) actions.setEnabled(value != 0)
            "mode" -> if (value in machine.recipeTypes.indices) {
                actions.setMode(value)
                if (!actions.atController) yieldToEditor()
            }
            "directions" -> if (actions.openDirections() || !actions.atController) yieldToEditor()
            "research" -> if (workReady) openResearch()
            "sky" -> cycleSky()
            "glass" -> if (!input.optionsOpen) toggleOptions()
        }
    }

    private val workReady get() = routes.accepts(page) && workspace.layerStable

    private fun openPort(pos: BlockPos) {
        if (!workReady || suspended || !shown || client.screen !== host || client.player?.containerMenu !== host.menu) return
        if (actions.openPort(pos, workspace::validPortContext) || !actions.atController) yieldToEditor()
        else flagReview()
    }

    private fun flagReview() {
        reviewUntil = System.nanoTime() + 2_400_000_000L
        client.narrator.sayNow(reviewTarget)
    }

    private fun inside(x: Double, y: Double) = x >= 0 && x < host.width && y >= 0 && y < host.height

    private fun optionValue(row: Int): Component = when {
        row == 0 -> qualityNames[MillenniumGlass.quality]
        MillenniumGlass.locked(row) -> label("glass_system")
        row == 1 -> label(if (MillenniumGlass.reduceTransparency) "glass_yes" else "glass_no")
        else -> label(if (MillenniumGlass.reduceMotion) "glass_yes" else "glass_no")
    }

    private fun announceOption() {
        val row = input.option
        client.narrator.sayNow(when (row) {
            -1 -> labels[page]
            3 -> preferences[row]
            else -> Component.translatable(KEY + "page", appearance, preferences[row], optionValue(row))
        })
    }

    private fun toggleOptions() {
        dock.begin()
        workspace.cancel(keepView = true)
        input.toggleOptions()
        announceOption()
    }

    private fun toggleRail() {
        dock.begin()
        workspace.cancel(keepView = true)
        expanded = !expanded
        client.narrator.sayNow(if (expanded) collapse else labels[page])
    }

    private fun cycleSky() {
        MillenniumTechSounds.play("select")
        MillenniumSky.cycle()
        announceSky = true
    }

    private fun obscured(x: Double, y: Double) = layout.notice?.contains(x, y) == true

    private fun reflowRail() {
        if (!railVisible || !layout.canExpand) {
            expanded = false
            railPanel.reset()
        }
        rail = layout.railAt(railPanel.value)
        tiles = layout.tabsAt(rail)
    }

    private val optionsArea get() = appearancePanel.right(layout.appearance)

    // A retreating modal owns the strip it still covers, but owns no actions there.
    private fun covered(x: Double, y: Double): Boolean =
        !input.optionsOpen && appearancePanel.value > 0f &&
            layout.appearance.contains(x, y) && optionsArea.contains(x, y)

    private fun hit(x: Double, y: Double): Int {
        if (covered(x, y)) return -1
        val hit = layout.hit(x, y, expanded, tiles)
        return if (railVisible) hit else -1
    }

    private fun exposed(x: Double, y: Double) = routes.accepts(page) && (!railVisible || !rail.contains(x, y))

    fun press(x: Double, y: Double, button: Int): Boolean {
        val here = inside(x, y)
        if (miningDesk.visible) {
            if (!suspended && here && !obscured(x, y) && heldKey == null && buttons == 0) {
                buttons = 1 shl button
                miningDesk.press(x, y, button)
            }
            return true
        }
        if (entrance.active) {
            if (!suspended && here && button == GLFW_MOUSE_BUTTON_LEFT && !obscured(x, y)) entrance.requestSkip()
            return true
        }
        if (suspended || windowPanel.moving) return here
        if (!here && buttons == 0) return false
        val busy = buttons != 0
        buttons = buttons or (1 shl button)
        if (busy || !here || obscured(x, y) || heldKey != null) return true
        tooltipKey = null
        if (readings) {
            if (button == 0) dock.press(x, y)
            return true
        }
        if (tree) {
            research.press(x, y, button)
            return true
        }
        if (input.optionsOpen) {
            if (button == 0) input.pressOption(optionsArea, x, if (layout.appearance.contains(x, y)) y else -1.0)
            return true
        }
        if (covered(x, y)) return true
        val prior = dock.bookmark(input.focused)
        if (button == 0) {
            if (dock.press(x, y, input.focused)) {
                MillenniumTechSounds.play("move")
                input.cancel()
                return true
            }
            // An unbound dock (between frames) must not fall through to an old details target.
            if (observing && layout.dock.contains(x, y)) return true
            if (input.press(hit(x, y))) {
                navigationOrigin = prior
                return true
            }
        }
        input.cancel()
        if (expanded || layout.deferSheet || !exposed(x, y)) return true
        if (cameraHit(x, y) && button == 0) camera.begin(x, y)
        else if (upgrading) {
            if (button == 0) stages.press(x, y)
        }
        else if (observing) {
            if (observation.press(x, y, button)) dragButton = button
        } else if (workspace.press(x, y, button)) navigationOrigin = prior
        return true
    }

    fun drag(x: Double, y: Double, button: Int): Boolean {
        if (miningDesk.visible) {
            if (!suspended && buttons and (1 shl button) != 0) {
                if (inside(x, y) && !obscured(x, y)) miningDesk.drag(x, y)
                else miningDesk.drag(-1.0, -1.0)
            }
            return true
        }
        if (buttons and (1 shl button) == 0) return buttons != 0 || inside(x, y)
        if (tree) {
            research.drag(x, y, button)
        } else if (camera.dragging && button == 0) {
            camera.drag(x, y)
        } else if (input.optionsOpen) {
            if (button == 0) input.dragOption(optionsArea, x, if (layout.appearance.contains(x, y)) y else -1.0)
        } else if (button == 0 && stages.dragging) stages.drag(y)
        else if (button == 0 && dock.captured) dock.drag(x, y)
        else if (button == 0 && input.captured) input.drag(hit(x, y))
        else if (dragButton == button) observation.drag(x, y, button)
        else if (workspace.captured) workspace.drag(x, y, button)
        return true
    }

    fun release(x: Double, y: Double, button: Int): Boolean {
        val bit = 1 shl button
        if (miningDesk.visible) {
            if (buttons and bit != 0) {
                buttons = buttons and bit.inv()
                if (!suspended && inside(x, y) && !obscured(x, y)) miningDesk.release(x, y, button)
                else miningDesk.release(-1.0, -1.0, button)
            }
            return true
        }
        if (buttons and bit == 0) return buttons != 0 || inside(x, y)
        buttons = buttons and bit.inv()
        if (camera.dragging && button == 0) {
            camera.release(x, y, cameraReady, !inside(x, y) || obscured(x, y))
            return true
        }
        if (tree) {
            research.release(x, y, button)
            return true
        }
        if (input.optionsOpen) {
            if (button == 0 && input.optionPressed != null) {
                input.releaseOption(optionsArea, x, if (layout.appearance.contains(x, y)) y else -1.0)
                announceOption()
            }
        } else if (button == 0 && stages.dragging) stages.drag(y, release = true)
        else if (button == 0 && dock.captured) dock.release(x, y)
        else if (button == 0 && input.captured) {
            val hit = hit(x, y)
            val collapse = expanded && hit == page && input.pressed == hit
            try {
                input.release(hit)
                if (collapse) toggleRail()
            } finally {
                navigationOrigin = null
            }
        } else if (workspace.captured) {
            try {
                workspace.release(x, y, button)
                dock.begin()
            } finally {
                navigationOrigin = null
            }
        } else if (dragButton == button) {
            dragButton = -1
            observation.release(x, y, button)
        }
        if (exit && heldKey == null && buttons == 0) close()
        return true
    }

    fun scroll(x: Double, y: Double, delta: Double): Boolean {
        if (miningDesk.visible) {
            if (!suspended && buttons == 0 && inside(x, y) && !obscured(x, y)) miningDesk.scroll(x, y, delta)
            return true
        }
        if (entrance.active || windowPanel.moving) return true
        if (!inside(x, y)) return buttons != 0
        if (readings) return true
        if (tree) {
            if (!suspended && buttons == 0 && !obscured(x, y)) research.scroll(x, y, delta)
            return true
        }
        if (!suspended && buttons == 0 && !input.optionsOpen && !expanded && !layout.deferSheet &&
            !obscured(x, y) && !covered(x, y) && exposed(x, y)) when {
            cameraHit(x, y) -> camera.magnify(delta)
            upgrading -> if (MillenniumStageLayout(layout).details.contains(x, y)) stages.scroll(delta)
            observing -> observation.scroll(x, y, delta)
            else -> if (workspace.scroll(x, y, delta)) dock.begin()
        }
        return true
    }

    private fun cancelGesture() {
        input.cancel(keepOptions = true)
        dock.cancel()
        research.cancelGesture()
        stages.cancelDrag()
        camera.finish(true)
        navigationOrigin = null
        workspace.cancel(keepView = true)
        if (dragButton >= 0) observation.cancelGesture()
        dragButton = -1
    }

    private fun railKey(key: Int, modifiers: Int): Boolean {
        navigationOrigin = dock.bookmark(input.focused)
        railKeyboard = true
        try {
            return input.key(key, modifiers, tiles)
        } finally {
            railKeyboard = false
            navigationOrigin = null
        }
    }

    fun key(key: Int, scan: Int, modifiers: Int) {
        if (!input.firstPress(key, entrance.active) || suspended || heldKey != null) return
        if (entrance.active) {
            when {
                key == GLFW_KEY_ESCAPE || key == GLFW_KEY_ENTER || key == GLFW_KEY_KP_ENTER ||
                    key == GLFW_KEY_SPACE -> entrance.requestSkip()
                client.options.keyInventory.matches(key, scan) -> {
                    heldKey = key
                    exit = true
                }
            }
            return
        }
        gestureUntil = 0L
        val escape = key == GLFW_KEY_ESCAPE
        if (miningDesk.visible) {
            val back = escape || client.options.keyInventory.matches(key, scan)
            if (back || key == GLFW_KEY_ENTER || key == GLFW_KEY_KP_ENTER || key == GLFW_KEY_SPACE) heldKey = key
            if (buttons != 0) {
                if (back) miningDesk.interrupt()
            } else miningDesk.key(if (back) GLFW_KEY_ESCAPE else key, modifiers)
            return
        }
        if (readings && buttons == 0) {
            when (if (client.options.keyInventory.matches(key, scan)) GLFW_KEY_ESCAPE else key) {
                GLFW_KEY_ESCAPE, GLFW_KEY_G, GLFW_KEY_ENTER, GLFW_KEY_KP_ENTER, GLFW_KEY_SPACE -> {
                    heldKey = key
                    readings = false
                    dock.cancel()
                }
                GLFW_KEY_TAB -> dock.step(false)?.let(client.narrator::sayNow)
            }
            return
        }
        if (escape || !(tree && research.searching) && client.options.keyInventory.matches(key, scan)) {
            // One physical Escape handles at most one layer, including when the OS repeats it.
            heldKey = key
            when {
                buttons != 0 -> cancelGesture()
                input.optionsOpen -> toggleOptions()
                upgrading -> exitPreview()
                tree -> research.back()
                expanded -> toggleRail()
                !escape -> exit = true
                routes.accepts(page) && (if (observing) observation.key(key) else workspace.key(key, dock)) -> dock.begin()
                !returnToSource() -> exit = true
            }
            return
        }
        if (buttons != 0) return
        val plain = modifiers == 0
        if (plain && key == GLFW_KEY_M && !matches(MILLENNIUM_DISPLAY, key, scan, modifiers) &&
            !matches(MILLENNIUM_SKY, key, scan, modifiers) && canOpenMining()) {
            heldKey = key
            return openMining()
        }
        if (plain && key == GLFW_KEY_P && !tree && !upgrading && !input.optionsOpen && !expanded &&
            !workspace.confirmingChange && workReady) return production.open()
        val tab = key == GLFW_KEY_TAB && (plain || modifiers == GLFW_MOD_SHIFT)
        val activate = plain && (key == GLFW_KEY_SPACE || key == GLFW_KEY_ENTER || key == GLFW_KEY_KP_ENTER)
        if (tree) {
            val toggleReadings = plain && key == GLFW_KEY_G && !research.searching
            research.key(key, modifiers)
            if (activate || toggleReadings) heldKey = key
            return
        }
        if (input.optionsOpen) {
            if (matches(MILLENNIUM_DISPLAY, key, scan, modifiers)) {
                heldKey = key
                toggleOptions()
            } else if (input.optionKey(key, modifiers)) {
                heldKey = key
                announceOption()
            }
            return
        }
        if (modifiers == GLFW_MOD_ALT && key in GLFW_KEY_1..GLFW_KEY_8) {
            heldKey = key
            open(visualOrder[key - GLFW_KEY_1])
            return
        }
        if (modifiers == GLFW_MOD_CONTROL && (key == GLFW_KEY_ENTER || key == GLFW_KEY_KP_ENTER)) {
            heldKey = key
            resizeDesk(true)
            return
        }
        if (!expanded && plain && key == GLFW_KEY_G && !matches(MILLENNIUM_DISPLAY, key, scan, modifiers) &&
            !matches(MILLENNIUM_SKY, key, scan, modifiers)) {
            heldKey = key
            showReadings()
            return
        }
        if (upgrading && plain && (key == GLFW_KEY_PAGE_UP || key == GLFW_KEY_PAGE_DOWN)) {
            stages.scroll(if (key == GLFW_KEY_PAGE_UP) 1.0 else -1.0)
            return
        }
        if (!expanded && matches(MILLENNIUM_DISPLAY, key, scan, modifiers) && !layout.deferHeader) {
            heldKey = key
            toggleOptions()
            return
        }
        if (!expanded && !observing && !upgrading && routes.accepts(page) && modifiers == GLFW_MOD_CONTROL &&
            (key == GLFW_KEY_LEFT || key == GLFW_KEY_RIGHT)) {
            if (workspace.stepTab(if (key == GLFW_KEY_LEFT) -1 else 1)) {
                input.cancel()
                dock.cancel()
                heldKey = key
            }
            return
        }
        if (!expanded && matches(MILLENNIUM_SKY, key, scan, modifiers)) {
            heldKey = key
            cycleSky()
            return
        }
        val arrow = plain && key in GLFW_KEY_RIGHT..GLFW_KEY_UP
        if (arrow && dock.focused) return
        val oldFocus = input.focused
        val oldPage = page
        val reverse = modifiers == GLFW_MOD_SHIFT
        val lastRail = tiles.lastIndex
        if (tab && !expanded && (!railVisible || dock.focused || oldFocus == (if (reverse) 0 else lastRail))) {
            input.cancel()
            val prompt = dock.step(reverse)
            if (prompt == null && railVisible) {
                input.focusEdge(reverse)
                client.narrator.sayNow(labels[input.focused])
            } else (prompt ?: dock.step(reverse))?.let(client.narrator::sayNow)
            return
        }
        if (activate && dock.focused) {
            heldKey = key
            MillenniumTechSounds.play("move")
            dock.activate()
            return
        }
        if (oldFocus < 0 && !dock.focused && plain && !expanded && !observing && !upgrading && routes.accepts(page) &&
            (key == GLFW_KEY_UP || key == GLFW_KEY_DOWN || key == GLFW_KEY_HOME || key == GLFW_KEY_END) &&
            workspace.key(key)) {
            dock.begin()
            return
        }
        if (expanded && activate && oldFocus == page) {
            heldKey = key
            toggleRail()
        } else if ((!arrow || oldFocus >= 0 || expanded) &&
            (railVisible || key in GLFW_KEY_1..GLFW_KEY_3 && !layout.deferSheet) && railKey(key, modifiers)) {
            if (page != oldPage) {
                // Enter opens the highlighted work page, so the next arrow belongs to its rows.
                // A restored source focus and numbered page shortcuts keep their own identity.
                if (activate && oldFocus == page && input.focused == page && !dock.focused &&
                    !observing && pages[page] != MillenniumOpsPage.OVERVIEW) input.cancel()
                heldKey = key
                return
            }
            dock.blur()
            if (observing && input.focused == page && (tab || key == GLFW_KEY_UP || key == GLFW_KEY_DOWN))
                gestureUntil = System.nanoTime() + 3_360_000_000L
            if (exit || activate) heldKey = key
            if (activate && !exit && !expanded) input.cancel()
            if (!announce && input.focused != oldFocus && input.focused >= 0)
                client.narrator.sayNow(labels[input.focused])
        } else if (plain && !expanded && routes.accepts(page) && !dock.focused) {
            if (observing) {
                if (observation.key(key)) {
                    if (key == GLFW_KEY_I) heldKey = key
                    input.cancel()
                    dock.blur()
                }
            } else if (!upgrading && workspace.key(key)) {
                if (activate) heldKey = key
                if (!input.optionsOpen) input.cancel()
                dock.cancel()
            }
        }
    }
    fun keyUp(key: Int) {
        input.keyUp(key)
        if (miningDesk.visible) miningDesk.keyUp(key)
        if (heldKey != key) return
        heldKey = null
        if (exit && buttons == 0) close()
    }

    fun draw(g: GuiGraphics, mx: Int, my: Int, partial: Float) {
        if (client.isWindowActive) {
            if (suspended) input.resume { glfwGetKey(client.window.window, it) != GLFW_RELEASE }
            suspended = false
        } else blur()
        val notice = StellarWorkbenchFoundation.notice(host.width, client)
        val now = System.nanoTime()
        val amount = windowPanel.frame(windowed, MillenniumGlass.reduceMotion || suspended, now)
        if (notice != layout.notice || amount != windowAmount) {
            val focus = dock.bookmark(input.focused)
            if (miningDesk.visible && buttons != 0) miningDesk.drag(-1.0, -1.0)
            cancelGesture()
            windowAmount = amount
            layout = measure()
            if (layout.deferHeader && input.optionsOpen) input.toggleOptions()
            reflowRail()
            restoreFocus(focus)
        }
        // A wide native notification can leave no room for the title or skip hint.
        if (entrance.active && layout.deferHeader) entrance.skip()
        if (!research.visible) researchFocus?.let {
            researchFocus = null
            restoreFocus(it)
        }
        dock.begin()
        val domain = pages[page]
        val sourcePage = origins.previous?.page
        actions.update(active = shown, detailed = upgrading || research.visible || domain.needsDetails(sourcePage))
        research.observe(suspended)
        if (miningDesk.visible) {
            val track = !suspended && !obscured(mx.toDouble(), my.toDouble())
            miningDesk.draw(g, host.width, host.height, notice, if (track) mx else -1, if (track) my else -1, suspended)
            return
        }
        if (tree) {
            val track = !suspended && !obscured(mx.toDouble(), my.toDouble())
            research.draw(g, host.width, host.height, notice, if (track) mx else -1, if (track) my else -1,
                partial, observation, suspended)
            return
        }
        val snapshot = actions.snapshot
        val phase = snapshot?.millenniumOperation() ?: "unavailable"
        val readKey = "gt_shanhai.millennium.ui.readings."
        val status = when {
            actions.stale -> Component.translatable(readKey + "stale")
            snapshot == null -> Component.translatable(readKey + "pending")
            else -> snapshot.millenniumHeadline()
        }
        val contextLine = snapshot?.millenniumSubtitle() ?: label("unsynced")
        val requestTarget = actions.targetEnabled?.let {
            Component.translatable(readKey + if (it) "enabled" else "disabled")
        } ?: actions.targetMode?.let(::millenniumModeName)
        if (announce && !suspended && !entrance.active) {
            val summary = Component.translatable(KEY + "nav_tip", status, contextLine)
            client.narrator.sayNow(Component.translatable(KEY + "page", identity, labels[page], summary))
            announce = false
        }
        val track = !suspended && !entrance.active && !obscured(mx.toDouble(), my.toDouble())
        MillenniumGlass.begin(if (track) mx else -1, if (track) my else -1)
        val still = MillenniumGlass.reduceMotion
        if (!suspended) MillenniumSky.begin(still, buttons != 0 || input.optionsOpen || readings ||
            actions.pending || workspace.confirmingChange || dock.captured || camera.dragging)
        routes.frame(page, still, now)
        railPanel.frame(expanded, still, now)
        appearancePanel.frame(input.optionsOpen, still || layout.deferHeader, now)
        reflowRail()
        touch.beginConfigured(now, still)
        val blocked = entrance.active || readings || input.optionsOpen || suspended || obscured(mx.toDouble(), my.toDouble()) ||
            covered(mx.toDouble(), my.toDouble())
        val pointerX = if (blocked) -1 else mx
        val pointerY = if (blocked) -1 else my
        val x = pointerX.toDouble()
        val y = pointerY.toDouble()
        val a = layout
        val hot = hit(x, y)
        val normal = !readings && !suspended && !expanded && !input.optionsOpen
        val sheet = !suspended && !a.deferSheet
        val clearLayer = !appearancePanel.moving && !railPanel.moving && !windowPanel.moving
        val pageReady = normal && sheet && clearLayer && !routes.moving
        routes.present(page, pageReady)
        val font = client.font
        var tooltip: Component? = null

        fun size(role: Role, slot: Int) = role.em(host.width, host.height, slot)
        fun text(value: Component, cell: WorkbenchArea, role: Role, color: Int, center: Boolean = false,
                 em: Int = size(role, cell.height)) {
            if (letters.cellInk(g, font, value, cell, em, color, role, center) && cell.contains(x, y))
                tooltip = value
        }

        val cover = a.appearance.takeIf { appearancePanel.value > 0f && !a.deferHeader }
        fun WorkbenchArea.frameGlass() {
            if (observation.dense) MillenniumGlass.draw(g, this, 4, 0f) else smoke(g)
        }
        fun focus(cell: WorkbenchArea) {
            if (dock.focused(cell)) TerminalActionStyle.focus(g, cell.x, cell.y, cell.width, cell.height, 5f)
        }

        fun glyph(name: String, fallback: String, cell: WorkbenchArea, side: Int, ink: Int): Boolean {
            val left = cell.x + (cell.width - side) / 2
            val top = cell.y + (cell.height - side) / 2
            return TerminalIcons.drawIfPresent(g, "millennium/" + name, left, top, side, ink) ||
                TerminalIcons.drawIfPresent(g, fallback, left, top, side, ink)
        }

        fun actionIcon(action: MillenniumDockAction): String {
            val key = (action.label.contents as? TranslatableContents)?.key.orEmpty().substringAfterLast('.')
            return when {
                key.startsWith("confirm_") -> "confirm"
                key.startsWith("cancel_") -> "cancel"
                key.contains("pause") || key == "disable" || key == "stop" || key.startsWith("review_stop") -> "pause"
                key.contains("resume") || key == "enable" || key.startsWith("review_start") -> "resume"
                key == "open_inventory" || key.contains("open_port") || key.contains("chamber") -> "open_chamber"
                key == "port_info" -> "locate_port"
                key == "compare" || key == "check_io" || key.contains("input") || key.contains("review") -> "verify_input"
                key.contains("recipe") || key.contains("catalog") -> "recipe"
                key.contains("diagnos") || key.contains("evidence") || key == "check_idle" || key == "check_reason" -> "diagnostics"
                key == "review_control" -> "control"
                key.contains("structure") || key.contains("frame") -> "structure"
                action.id.startsWith("back") || key.startsWith("back_") -> "back"
                else -> "work"
            }
        }

        fun button(cell: WorkbenchArea, action: MillenniumDockAction, primary: Boolean = false,
                   active: Boolean = false, hint: Component? = null, bind: Boolean = normal,
                   icon: String? = null, fallback: String = "order", iconOnly: Boolean = false) {
            if (cell.width <= 0 || cell.height <= 0) return
            if (bind) dock.bind(cell, action)
            val hover = bind && cell.contains(x, y)
            val enabled = action.run != null
            val down = bind && enabled && dock.down(cell)
            val light = touch.value(action.id, hover && enabled, down)
            // Travel is not a disabled state. Keep the task visually anchored without arming it.
            val arriving = !bind && primary && enabled && normal && sheet && clearLayer &&
                routes.moving && !workspace.confirmingChange
            val leading = primary && enabled && (bind || arriving)
            if (leading) cell.primary(g, hover, down, light)
            else if (active || hover || down || !enabled) cell.control(g, hover && enabled, down, active && enabled, light)
            val ink = when {
                leading -> M_SURFACE
                !enabled || !bind -> M_MUTED
                active -> M_GOLD
                icon == "close" && hover -> M_ERROR
                hover -> M_TITLE
                else -> stellarChrome.text
            }
            val slot = cell.inset(3)
            val role = if (primary) Role.ACTION else Role.BODY
            val symbol = icon ?: actionIcon(action)
            val side = minOf(slot.height, if (iconOnly) 11 else 13).coerceAtLeast(9)
            if (iconOnly) {
                if (!glyph(symbol, fallback, cell, side, ink))
                    text(action.label, slot, Role.LABEL, ink, true, 9)
            } else {
                // Centre the symbol and its caption as a unit. Drop the symbol before shrinking a long label.
                val em = letters.fittedEm(font, action.label, slot.width, role, minOf(size(role, slot.height),
                    if (primary) 12 else 10), 9)
                val measured = letters.width(font, action.label, em, role)
                val slack = slot.width - measured - side - 4
                val start = slot.x + slack / 2
                val show = slack >= 0 && action.id != "waiting" &&
                    glyph(symbol, fallback, slot.copy(x = start, width = side), side, ink)
                val textSlot = if (show) slot.copy(x = start + side + 4, width = measured) else slot
                text(action.label, textSlot, role, ink, !show, em)
            }
            if (bind) focus(cell)
            if (hover) tooltip = action.reason ?: action.description ?: hint ?: action.label
        }

        fun caption(index: Int, cell: WorkbenchArea, em: Int, role: Role = Role.BODY): Component =
            if (letters.width(font, labels[index], em, role) <= cell.width) labels[index] else compactLabels[index]

        g.flush()
        g.pose().pushPose()
        try {
            // Present the single, live viewport before the first foreground pixel on every page.
            cameraReady = false
            if (suspended) {
                if (view.isInitialized()) observation.showPausedBackdrop()
            } else if ((upgrading || page == 0) && sheet) {
                cameraReady = observation.workbench(if (upgrading) cameraArea() else a.overviewFrame, partial, snapshot, actions.stale,
                    camera, if (upgrading) stages.grade else 0)
            } else observation.backdrop(a, partial, phase == "working", snapshot, actions.stale, domain)
            val cameraNotice = if (!cameraReady && sheet && (upgrading || page == 0)) observation.cameraNotice else null
            val frame = MillenniumBenchFrame(a, g, letters, pointerX, pointerY, dock.takeIf { pageReady }, touch, cover,
                cameraReady, cameraNotice)
            val bright = !suspended && !observation.failed && MillenniumSky.effectiveTheme() == 1
            g.pose().translate(0f, 0f, 800f)
            if (suspended) {
                text(label("paused"), a.panel, Role.BODY, M_MUTED, true)
            } else if (sheet) {
                val bounds = a.foreground
                val hasSwitch = actions.hasSwitch
                val hasModes = actions.hasModes
                val hasDirections = actions.hasDirections
                // The destination alone owns ink, geometry and interactive controls. Travel is
                // carried by the lens, model and a seam in the gutter, never by retiring readouts.
                val px = if (pageReady && (!railVisible || !rail.contains(x, y))) pointerX else -1
                val py = if (px >= 0) pointerY else -1
                if (upgrading) {
                    stages.draw(frame, snapshot?.research(), actions.stale, actions, research.plan, ::openResearch, { target, review ->
                        openResearch()
                        research.focusNode(target)
                        if (review) research.requestNode()
                    }) { navigate(MillenniumOpsPage.OBSERVATION) }
                } else if (observing) {
                    tooltip = observation.draw(g, a, letters, px, py, true, dock.takeIf { pageReady }) {
                        if (!a.toolsTop) a.observationDock.frameGlass()
                    }
                } else {
                    workspace.observationPart = observation.selectedPart
                    workspace.returnPage = origins.previous?.let { pages[it.page] }
                    tooltip = workspace.draw(g, a, letters, px, py, domain, snapshot,
                        actions.pending, actions.targetEnabled, actions.targetMode, actions.feedback, actions.stale,
                        hasSwitch, hasModes, hasDirections, now = now, rail = rail, focusDock = dock.takeIf { pageReady },
                        bright = bright, protectModel = observation.dense)
                    if (domain == MillenniumOpsPage.OVERVIEW) {
                        frame.camera(a.overviewModel, homeCamera, snapshot?.research()?.work()?.grade() ?: 0, false) {
                            navigate(MillenniumOpsPage.OBSERVATION)
                        }
                    }
                }
                if (routes.moving && a.workspace.x - rail.right >= 3) {
                    val clip = routes.clip(page, bounds)
                    val at = if (clip.y > bounds.y) clip.y else clip.bottom
                    val seam = a.workspace.x - 2
                    g.fill(seam, maxOf(bounds.y, at - 9), seam + 1, minOf(bounds.bottom, at + 9), 0x88b5caff.toInt())
                }
            }

            if (!a.deferHeader) {
                a.bar.frameGlass()
                val emblem = a.terminalEmblem.width
                benchGlyph(g, "millennium/system", a.terminalEmblem, emblem, M_GOLD)
                val start = a.header.x + emblem + 5
                val pageName = if (upgrading) techText("upgrade") else labels[page]
                val emTitle = if (a.stacked) 10 else minOf(12, a.header.height - 3)
                val main = a.header.copy(x = start, width = (a.header.right - start).coerceAtLeast(1))
                text(pageName, main, Role.TITLE, M_TITLE,
                    em = letters.fittedEm(font, pageName, main.width, Role.TITLE, emTitle, 8))
                val trail = start + letters.width(font, pageName, emTitle, Role.TITLE) + 12
                val right = if (a.stacked) a.pageTitle.right else a.header.right
                if (right - trail >= 50) {
                    g.fill(trail - 6, main.y + 2, trail - 5, main.bottom - 2, M_RULE)
                    text(if (a.stacked) compactIdentity else identity, main.copy(x = trail, width = right - trail),
                        Role.LABEL, M_MUTED, em = 9)
                }
                val pos = machine.pos
                val place = millenniumWorkLabel("position", pos.x, pos.y, pos.z)
                val face = millenniumWorkLabel(machine.frontFacing.serializedName)
                val location = Component.translatable(KEY + "nav_tip", place, face)
                if (!a.stacked) {
                    val sub = if (sheet && !observing && !upgrading) workspace.subTitle else null
                    val line = if (sub == null) location else Component.translatable(KEY + "path", sub, location)
                    text(line, main.copy(y = a.location.y, height = a.location.height), Role.LABEL, M_MUTED, em = 9)
                }
                if (a.header.contains(x, y)) tooltip = Component.translatable(KEY + "nav_tip", pageName, location)
                val attention = actions.stale || snapshot?.millenniumAttention() != null
                val stateBox = a.state.copy(height = a.context.bottom - a.state.y)
                if (pageReady) {
                    dock.bind(stateBox, diagnose.at("header"))
                    focus(stateBox)
                }
                val signal = when {
                    attention -> M_WARN
                    phase == "working" -> M_GOOD
                    else -> M_MUTED
                }
                if (!a.stacked) {
                    val hotState = pageReady && stateBox.contains(x, y)
                    val alpha = if (hotState) 32 else 13
                    stateBox.plate(g, (alpha shl 24) or (signal and 0xffffff))
                    g.fill(stateBox.x, stateBox.y + 4, stateBox.x + 1, stateBox.bottom - 4, signal)
                }
                val change = stateCue.frame(actions.feedback ?: phase, now / 1_000_000L, still)
                if (change < 1f) stateBox.seam(g, false, change)
                stateBox.reflection(g, touch.value("header:diagnose", pageReady && stateBox.contains(x, y),
                    dock.down(stateBox)))
                val grade = snapshot?.research()?.takeIf { it.techIssue(actions.stale) == null }?.work()?.grade()
                val markWidth = if (a.state.width >= 217 && grade != null) minOf(a.state.width / 2, 110) else 0
                if (markWidth > 0 && grade != null) {
                    val badge = stateBox.copy(x = stateBox.right - markWidth, width = markWidth - 6)
                    frame.text(badge, techText(if (grade < 4) "unprotected" else "protected", gradeNumber(grade)),
                        if (grade < 4) M_WARN else M_GOOD, 9, right = true)
                    if (frame.hot(badge)) frame.hint = protection(grade)
                }
                val head = a.state.inset(1).copy(x = a.state.x + 4, width = a.state.width - markWidth - 6)
                val em = letters.fittedEm(font, status, head.width, Role.ACTION, minOf(11, head.height - 2), 9)
                val mark = head.width - letters.width(font, status, em, Role.ACTION) >= 19 && head.height >= 11
                if (mark) glyph(if (attention) "warning" else "overview", if (attention) "scan" else "order",
                    head.copy(width = 16), minOf(13, head.height), signal)
                val slot = if (mark) head.copy(x = head.x + 18, width = head.width - 18) else head
                text(status, slot, Role.ACTION, if (attention) M_WARN else M_TITLE, em = em)
                if (a.state.contains(x, y)) tooltip = status

                val context = a.context.copy(x = head.x, width = head.width)
                val observationStatus = if (requestTarget == null) null else
                    millenniumReceiptForHeader(actions.feedback, workspace.confirmingChange)?.let { label("setting_" + it) }
                val receiptWidth = observationStatus?.let {
                    minOf(context.width / 2, letters.width(font, it, 9, Role.LABEL) + 8)
                } ?: 0
                val align = if (mark && context.width - receiptWidth >= 114) 18 else 0
                val secondary = WorkbenchArea(context.x + align, context.y, context.width - receiptWidth - align - 2,
                    context.height)
                val labelSize = 9
                val changed = now < reviewUntil
                val line = when {
                    changed -> reviewTarget
                    workspace.confirmingChange -> unsent
                    snapshot != null && letters.width(font, contextLine, labelSize, Role.LABEL) > secondary.width ->
                        snapshot.millenniumSubtitle(compact = true)
                    else -> contextLine
                }
                text(line, secondary, Role.LABEL, if (changed || workspace.confirmingChange) M_WARN else M_MUTED,
                    em = letters.fittedEm(font, line, secondary.width, Role.LABEL, labelSize, 8))
                if (secondary.contains(x, y)) tooltip = if (changed) line else contextLine
                if (observationStatus != null) {
                    val feedback = secondary.copy(x = secondary.right + 2, width = receiptWidth)
                    val tint = if (actions.feedback == "pending" || actions.feedback == "matched") M_TEXT else M_WARN
                    text(observationStatus, feedback, Role.LABEL, tint, true,
                        letters.fittedEm(font, observationStatus, feedback.width, Role.LABEL, 9, 8))
                    if (feedback.contains(x, y))
                        tooltip = Component.translatable(KEY + "nav_tip", observationStatus, requireNotNull(requestTarget))
                }
                if (observing) {
                    button(a.headerTools[0], headerDetails[if (observation.detailsOpen) 1 else 0],
                        active = observation.detailsOpen, hint = observation.detailsHint, bind = pageReady,
                        icon = if (observation.detailsOpen) "inspector_hide" else "inspector_show",
                        fallback = "parts", iconOnly = true)
                } else if (a.canExpand) {
                    button(a.headerTools[0], if (expanded) headerFold else headerToggle, active = expanded,
                        bind = normal || expanded, icon = "nav_toggle", fallback = "parts", iconOnly = true)
                }
                button(a.headerTools[1], headerOptions, hint = Component.translatable(KEY + "glass_tip", identity, shortcut(MILLENNIUM_DISPLAY)),
                    icon = "settings", fallback = "binding", iconOnly = true)
                button(a.headerTools[2], MillenniumDockAction("size", wb(if (windowed) "maximize" else "window"),
                    { resizeDesk(true) }), bind = pageReady, icon = if (windowed) "fullscreen" else "exit_fullscreen",
                    fallback = "mirror", iconOnly = true)
                button(a.close, closePanel, hint = help, bind = !suspended && !input.optionsOpen,
                    icon = "close", fallback = "close", iconOnly = true)
            }

            if (!suspended && railVisible) {
                val curtain = optionsArea.takeIf { appearancePanel.value > 0f && !a.deferHeader }
                fun obscured(area: WorkbenchArea) = curtain != null && curtain.x <= area.x &&
                    curtain.right >= area.right && curtain.y <= area.y && curtain.bottom >= area.bottom
                if (rail.width > a.navigation.width) {
                    MillenniumGlass.draw(g, rail, 3, 0f)
                    rail.seam(g, false, railPanel.value)
                } else rail.frameGlass()
                val pressed = input.pressed.takeIf { it in pages.indices && it == hot && MillenniumGlass.effectiveQuality > 0 } ?: -1
                motion.frame(a, page, pressed, still, now)
                // The compact two-column layout has an independent expansion and icon grid.
                // Only slide a marker along a continuous, unobscured rail.
                val gliding = !upgrading && !a.twoColumn && curtain == null &&
                    !MillenniumGlass.reduceTransparency && motion.lens != a.tabs[page]
                if (gliding) stellarChrome.marker(g, motion.lens)
                val heading = a.railToggle.copy(x = rail.x + 3, width = rail.width - 6)
                if (!obscured(heading)) {
                    val nav = when {
                        expanded -> fold
                        folded -> MillenniumDockAction("restore", expand, { resizeDesk(false) })
                        a.canExpand -> toggle
                        else -> MillenniumDockAction("collapse", collapse, { resizeDesk(false) })
                    }
                    if (normal || expanded) dock.bind(heading, nav)
                    if (heading.width >= 64) {
                        benchGlyph(g, "navigation", heading.copy(x = heading.x + 4, width = 13), 10, M_GOLD)
                        text(label("nav_title"), heading.copy(x = heading.x + 19, width = heading.width - 21),
                            Role.LABEL, M_MUTED, em = 9)
                    } else text(label("nav_title"), heading, Role.LABEL, M_MUTED, true, 9)
                    if (heading.contains(x, y)) tooltip = nav.label
                    focus(heading)
                }
                val divider = (tiles.last().bottom + a.quick(rail, 3).y) / 2
                g.fill(rail.x + 7, divider, rail.right - 7, divider + 1, M_RULE)
                val miningTitle = pulseText("mining")
                val miningHint = if (client.options.keyInventory.matches(GLFW_KEY_M, 0) ||
                    matches(MILLENNIUM_DISPLAY, GLFW_KEY_M, 0, 0) || matches(MILLENNIUM_SKY, GLFW_KEY_M, 0, 0))
                    miningTitle else pulseText("shortcut", "M")
                val shortcuts = listOf(
                    MillenniumDockAction("rail:observe", labels.last(), { navigate(MillenniumOpsPage.OBSERVATION) }),
                    MillenniumDockAction("rail:research", millenniumWorkLabel("research"), ::openResearch),
                    MillenniumDockAction("rail:upgrade", techText("upgrade"), ::upgrade),
                    MillenniumDockAction("rail:mining", miningTitle, if (canOpenMining()) ::openMining else null,
                        description = miningHint))
                shortcuts.forEachIndexed { i, shortcut ->
                    val box = a.quick(rail, i)
                    if (obscured(box)) return@forEachIndexed
                    val on = i == 2 && upgrading
                    if ((normal || expanded) && clearLayer && !routes.moving) dock.bind(box, shortcut)
                    val hover = box.contains(x, y)
                    val shimmer = touch.value(shortcut.id, hover, dock.down(box))
                    if (on) box.selectedRail(g, dock.down(box))
                    else if (hover || dock.down(box)) box.control(g, hover, dock.down(box), false, shimmer)
                    else box.reflection(g, shimmer)
                    val ink = if (shortcut.run == null) M_MUTED else if (on) M_GOLD else if (hover) M_TITLE else M_TEXT
                    val display = box.width >= 46 || i == 3
                    val icon = when (i) { 0 -> "star"; 1 -> "chart"; 2 -> "layers"; else -> "status_orbit" }
                    if (!display) {
                        val slot = box.railCaption()
                        val top = slot.y - box.y
                        benchGlyph(g, icon, box.copy(height = top), minOf(11, top - 1), if (i == 1) M_GOLD else ink)
                        val title = when (i) {
                            1 -> label("ops_short_research")
                            2 -> label("ops_short_upgrade")
                            else -> compactLabels.last()
                        }
                        text(title, slot, Role.LABEL, ink, true, letters.fittedEm(font, title, slot.width, Role.LABEL, 9, 8))
                    } else {
                        val cell = box.railSideCaption()
                        benchGlyph(g, icon, box.copy(width = cell.x - box.x), 11, if (i == 1) M_GOLD else ink)
                        val title = if (i == 3 && box.width < 64) millenniumWorkLabel("mining") else shortcut.label
                        text(title, cell, Role.BODY, ink,
                            em = letters.fittedEm(font, title, cell.width, Role.BODY, 10, 8))
                    }
                    if (hover) tooltip = shortcut.description ?: shortcut.label
                    focus(box)
                }
                tiles.forEachIndexed { i, cell ->
                    if (obscured(cell)) return@forEachIndexed
                    val on = !upgrading && i == page
                    val down = input.pressed == i && hot == i
                    if (!upgrading && !MillenniumGlass.reduceTransparency)
                        cell.lens(g, motion, a.tabs[i], if (on && motion.pressIndex == i) motion.pressure else 0f, .34f)
                    if (on && !gliding) cell.selectedRail(g, down)
                    else if (gliding) {
                        val weight = motion.weight(a.tabs[i])
                        if (weight > 0f) cell.plate(g, stellarChrome.tint((35 * weight).toInt()))
                    }
                    val light = touch.value("rail:$i", hot == i, down)
                    if (!on && (down || hot == i)) cell.tab(g, hot == i, down, false)
                    cell.reflection(g, light)
                    val ink = if (on || hot == i) M_TITLE else stellarChrome.text
                    val tint = if (on) M_GOLD else ink
                    val iconInk = if (on || hot == i || MillenniumGlass.reduceTransparency) tint else stellarChrome.muted
                    if (a.twoColumn && cell.width < 46) {
                        // All seven work routes remain visible before expanding.
                        val slot = cell.railCaption()
                        val top = slot.y - cell.y
                        benchGlyph(g, railIcons[i], cell.copy(height = top), minOf(11, top - 1), iconInk)
                        val title = compactLabels[i]
                        text(title, slot, Role.LABEL, ink, true,
                            letters.fittedEm(font, title, slot.width, Role.LABEL, 9, 8))
                    } else {
                        benchGlyph(g, railIcons[i], cell.copy(x = cell.x + 4, width = 13), 10, iconInk)
                        val slot = cell.copy(x = cell.x + 19, width = a.expandedTabs[i].width - 21)
                        val railRole = if (on) Role.ACTION else Role.BODY
                        val railEm = if (a.stacked || cell.height < 20) 10 else 11
                        val title = caption(i, slot, railEm, railRole)
                        val em = letters.fittedEm(font, title, slot.width, railRole, minOf(railEm, slot.height - 4), 9)
                        val full = a.expandedTabs[i].width
                        val tone = if (cell.width == full) tint else
                            cell.railInk(full, letters.width(font, title, em, railRole), ink)
                        if (tone != 0) text(title, slot, railRole, tone, em = em)
                    }
                    if ((normal || expanded) && input.focused == i) TerminalActionStyle.focus(g, cell.x, cell.y, cell.width, cell.height, 5f)
                    if (hot == i) tooltip = Component.translatable(KEY + "nav_tip", labels[i], keys)
                }
            }

            if (!suspended) {
                var returnDrawn = false
                val bench = sheet && (upgrading || domain == MillenniumOpsPage.OVERVIEW)
                val review = sheet && !bench && !observing && workspace.confirmingChange
                val setting = sheet && !bench && !observing && !review && workspace.switchSite(a) != null &&
                    workspace.mainAction != null
                when {
                    bench -> a.taskBar
                    review || a.hasUtilities && !setting -> a.shortDock
                    else -> a.dock
                }.frameGlass()
                if (bench) {
                    val buttons = a.commands
                    val task = if (upgrading) observe else workspace.mainTask ?: MillenniumDockAction("waiting", status, null)
                    button(buttons[0], task, primary = !upgrading, bind = pageReady, icon = if (upgrading) "observe" else null)
                    button(buttons[1], readingsAction, bind = pageReady, icon = "data", iconOnly = true)
                    val divider = (buttons[2].right + buttons[3].x) / 2
                    g.fill(divider, buttons[3].y + 4, divider + 1, buttons[3].bottom - 4, M_LINE)
                    if (upgrading) {
                        button(buttons[2], catalogAction, bind = pageReady, icon = "recipe", iconOnly = true)
                        button(buttons[3], exitStage, bind = pageReady, icon = "back")
                        returnDrawn = true
                    } else {
                        val on = workspace.overviewVisible
                        val inspect = MillenniumDockAction("inspector", label(if (on) "hide_summary" else "show_summary"),
                            { workspace.foldOverview() })
                        button(buttons[2], inspect, active = on, bind = pageReady, iconOnly = true,
                            icon = if (on) "inspector_hide" else "inspector_show")
                        val power = workspace.overviewSwitch ?: workspace.secondaryAction
                        if (power != null) button(buttons[3], power, bind = pageReady, icon = "control")
                        else text(label("unsynced"), buttons[3].inset(3), Role.LABEL, M_MUTED, true, 9)
                    }
                } else if (sheet && observing) {
                    val fromTask = sourcePage != null && sourcePage != MillenniumOpsPage.OVERVIEW.ordinal
                    val task = if (fromTask) returning else snapshot?.let { s ->
                        val (caption, visit) = workspace.nextStep(s)
                        MillenniumDockAction("task:" + s.millenniumTaskIdentity(), caption, visit)
                    }
                    button(a.action, task ?: leaveObservation, primary = true, bind = pageReady,
                        icon = if (task == null || fromTask) "back" else null)
                    returnDrawn = task != null && task === returning
                    if (task != null) button(a.dockObservation, leaveObservation, bind = pageReady,
                        icon = "exit_fullscreen", fallback = "back", iconOnly = true)
                    button(a.observationInspect, details[if (observation.detailsOpen) 1 else 0],
                        active = observation.detailsOpen, hint = observation.detailsHint, bind = pageReady,
                        icon = if (observation.detailsOpen) "inspector_hide" else "inspector_show",
                        fallback = "parts", iconOnly = true)
                    if (observation.diagnose && sourcePage != MillenniumOpsPage.DIAGNOSTICS.ordinal &&
                        (fromTask || snapshot?.millenniumNextStep() == "check_frame"))
                        button(a.secondary, diagnose, hint = observation.inspectHint, bind = pageReady,
                            icon = "diagnostics", fallback = "scan", iconOnly = true)
                } else if (review) {
                    // The initiating control cannot submit the review. Only the leading button can do so.
                    workspace.mainTask?.let { button(a.action, it, primary = true, bind = workReady) }
                    workspace.secondaryAction?.let { button(a.reviewCancel, it, bind = workReady) }
                } else if (setting) {
                    // Let the actual permission/mode command own a labelled target, even when
                    // the supporting link is already the user's return route.
                    val related = workspace.mainTask ?: returning ?: diagnose
                    returnDrawn = related === returning
                    button(a.action, related, bind = workReady, icon = if (returnDrawn) "back" else null)
                    button(a.secondary, readingsAction, bind = pageReady, icon = "data", iconOnly = true)
                    button(a.settingAction, requireNotNull(workspace.mainAction), primary = true, bind = workReady)
                } else if (sheet) {
                    val secondary = if (workspace.returnsToBatch) workspace.secondaryAction else returning ?: workspace.secondaryAction
                    secondary?.let {
                        button(a.secondary, it, bind = workReady, icon = if (it === returning) "back" else null, iconOnly = true)
                        returnDrawn = it === returning
                    }
                    val task = workspace.mainTask ?: MillenniumDockAction("waiting",
                        if (snapshot == null) status else label("no_task"), null, contextLine)
                    button(a.action, task, primary = true, bind = workReady)
                    button(a.dockObservation, observe, hint = gesture, bind = pageReady,
                        icon = "observe", fallback = "mirror", iconOnly = true)
                    if (domain != MillenniumOpsPage.DIAGNOSTICS) {
                        button(a.observationInspect, diagnose, bind = pageReady, icon = "diagnostics", fallback = "scan", iconOnly = true)
                    }
                } else {
                    text(label("notice"), a.action.copy(width = a.observationInspect.right - a.action.x),
                        Role.BODY, M_MUTED, true, 10)
                }
                if (sheet && !review) {
                    val theme = MillenniumSky.theme()
                    val active = if (observation.failed) 2 else MillenniumSky.effectiveTheme()
                    val auto = theme == 7 && active != 2
                    val current = if (auto) Component.translatable(KEY + "auto_name", skyTitle(active)) else skyTitle(theme)
                    val skyHint = Component.translatable(KEY + when {
                        auto -> "auto_tip"
                        theme == active -> "sky_tip"
                        else -> "sky_fallback"
                    }, current, skyTitle(MillenniumSky.nextTheme()), shortcut(MILLENNIUM_SKY))
                    if (!bench && !setting) button(a.dockSettings, readingsAction, bind = pageReady, icon = "data", iconOnly = true)
                    if (a.hasUtilities) {
                        val first = if (returnDrawn) 1 else 0
                        val start = a.utilities[first]
                        val end = a.utilities.last()
                        WorkbenchArea(start.x - 2, start.y - 2, end.right - start.x + 4, start.height + 4).frameGlass()
                        button(a.utilities[first], MillenniumDockAction("sound", MillenniumTechSounds.toggleLabel, MillenniumTechSounds::toggle),
                            bind = pageReady, icon = MillenniumTechSounds.icon, iconOnly = true)
                        button(a.utilities[first + 1], skyAction, hint = skyHint, bind = pageReady,
                            icon = "orbit", fallback = "mirror", iconOnly = true)
                        // A stable action ID has one focus target. The right utility is the fallback,
                        // not a second copy of the return already in the task dock.
                        if (!returnDrawn) {
                            val back = returning ?: closePanel.at("dock")
                            button(a.utilities[2], back, bind = pageReady, icon = "back", iconOnly = true)
                        }
                    } else if (!bench && !setting) {
                        button(a.sky, skyAction, hint = skyHint, bind = pageReady, icon = "orbit", fallback = "mirror", iconOnly = true)
                    }
                    if (announceSky) {
                        client.narrator.sayNow(if (theme == active || auto) current else skyHint)
                        announceSky = false
                    }
                }
            }
            if (!suspended && !a.deferHeader && appearancePanel.value > 0f) a.appearance.clipped(g) {
                if (input.optionsOpen) tooltip = null
                val sheet = optionsArea
                // The optical pass erases color, not depth. Keep the local settings sheet above
                // the neighboring glyphs' depth, including during a partial overlap in flight.
                g.flush()
                g.pose().translate(0f, 0f, 24f)
                MillenniumGlass.draw(g, sheet, 3, 0f)
                sheet.seam(g, true, appearancePanel.value)
                val titleArea = WorkbenchArea(sheet.x + 9, sheet.y + 4, sheet.width - 18, 16)
                text(appearance, titleArea, Role.ACTION, M_TITLE, em = 11)
                val effective = if (MillenniumGlass.optical) Component.translatable(KEY + "glass_session",
                    qualityNames[MillenniumGlass.effectiveQuality]) else label("flat_session")
                text(effective, titleArea.copy(y = titleArea.bottom, height = 11), Role.LABEL, M_MUTED, em = 9)
                preferences.forEachIndexed { i, option ->
                    val box = sheet.optionAt(i)
                    val hover = input.optionsOpen && a.appearance.contains(mx.toDouble(), my.toDouble()) &&
                        box.contains(mx.toDouble(), my.toDouble())
                    val disabled = MillenniumGlass.locked(i)
                    val down = input.optionPressed == i && !disabled
                    box.control(g, hover && !disabled, down, i == input.option,
                        touch.value("option:$i", hover && !disabled, down))
                    if (i == 3) text(option, box.inset(2), Role.ACTION, M_TITLE, true, 10)
                    else {
                        val value = optionValue(i)
                        val size = maxOf(28, letters.width(font, value, 10, Role.ACTION) + 4)
                        val slot = box.copy(x = box.x + 6, width = box.width - 10 - size)
                        text(option, slot, Role.BODY, if (disabled) M_MUTED else M_TEXT, em = 10)
                        text(value, box.copy(x = slot.right, width = size), Role.ACTION, M_GOLD, true, 10)
                        if (hover) tooltip = label(if (disabled) "glass_locked" else "glass_hint_" + i)
                    }
                    if (input.option == i) TerminalActionStyle.focus(g, box.x, box.y, box.width, box.height, 5f)
                }
                g.flush()
                g.pose().translate(0f, 0f, -24f)
            }
            frame.hint?.let { tooltip = it }
            if (readings && !suspended) {
                dock.begin()
                g.flush()
                g.pose().translate(0f, 0f, 32f)
                val reveal = reportCue.frame(true, now / 1_000_000L, still)
                val report = MillenniumBenchFrame(a, g, letters, mx, my, dock, touch)
                report.readings(snapshot, actions.stale, reveal) {
                    readings = false
                    dock.cancel()
                }
                tooltip = report.hint
                g.flush()
                g.pose().translate(0f, 0f, -32f)
            }
            // Preserve only an identity while a closing sheet withholds its targets. Notify once
            // when an armed task disappears instead of releasing into its replacement.
            if (!suspended && !input.optionsOpen &&
                (dock.finish(routes.moving || !clearLayer || !observing && !workspace.layerStable) or workspace.finishPress())) {
                flagReview()
            }
            // A deliberate keyboard visit can discover the same gestures without parking a mouse
            // on the icon. Pointer hints win; changing focus, opening a modal or leaving ends it.
            if (observing && buttons != 0) gestureUntil = 0L
            val keyHint = normal && sheet && observing && observation.ready && !observation.detailsOpen &&
                !blocked && tooltip == null &&
                (input.focused == page || input.focused < 0 && !dock.focused) && now < gestureUntil
            if (keyHint) tooltip = gesture
            // A navigation click must not immediately cover the first reading with a tooltip.
            val tip = if (buttons == 0 && !routes.moving && !railPanel.moving &&
                !appearancePanel.moving) tooltip else null
            if (tip != tooltipKey) {
                tooltipKey = tip
                tooltipAfter = now + 360_000_000L
            } else if (tip != null && now >= tooltipAfter) {
                val navigation = hot in pages.indices || keyHint || tip === gesture
                val readable = letters.selectedFace(tip, Role.BODY)
                if (input.optionsOpen) {
                    val room = a.preferenceHintSpace()
                    g.renderTooltip(font, font.split(readable, room.width - 14), aboveDock, room.x + 7, room.bottom - 7)
                } else if (navigation) {
                    val separate = (if (tip === gesture) gestureRows else labels.getOrNull(hot))
                        ?.let { letters.selectedFace(it, Role.BODY) }
                    if (sheet && observing && tip === gesture && separate != null &&
                        a.stackObservationGesture(font.width(readable), font.lineHeight)) {
                        a.railHint(g, font, separate, true, 0, readable, now - tooltipAfter, rail)
                    } else if (sheet) a.railHint(g, font, readable, observing, a.hintReadingBottom(domain, workspace.readingBottom),
                        separate, now - tooltipAfter, rail)
                } else if (y >= a.dock.y) {
                    // A dock tooltip goes above the controls, not over the paired actions.
                    val span = minOf(host.width - 12, 330).coerceAtLeast(1)
                    val left = (mx - span / 2).coerceIn(6, maxOf(6, host.width - span - 6))
                    g.renderTooltip(font, font.split(readable, span), aboveDock, left, a.dock.y - 6)
                } else g.renderTooltip(font, readable, mx, my)
            }
            g.flush()
        } finally {
            g.pose().popPose()
        }
        if (entrance.active && !suspended) {
            entrance.frame(net.minecraft.Util.getMillis(), still)
            if (entrance.active) {
                if (!introductionAnnounced) {
                    introductionAnnounced = true
                    client.narrator.sayNow(Component.translatable("gt_shanhai.millennium.ui.opening.title")
                        .append("  ").append(Component.translatable("gt_shanhai.millennium.ui.opening.skip")))
                    MillenniumTechSounds.play("enter")
                }
                opening.layout = a
                opening.status = status
                opening.draw(g, host.width, host.height, entrance.elapsed)
            }
        }
    }
}
