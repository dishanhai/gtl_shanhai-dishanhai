package com.dishanhai.gt_shanhai.client.gui.millennium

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
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner
import net.minecraft.core.BlockPos
import net.minecraft.network.chat.Component
import org.joml.Vector2i
import org.lwjgl.glfw.GLFW.*

internal const val M_TITLE = 0xfff4f6ff.toInt()
internal const val M_TEXT = 0xffd6dff5.toInt()
internal const val M_MUTED = 0xffafbcd6.toInt()
internal const val M_ACCENT = 0xffc6c1ff.toInt()
internal const val M_WARN = 0xfff2be73.toInt()
internal const val M_ERROR = 0xfff49790.toInt()
internal const val M_LINE = 0xff414c65.toInt()
internal const val M_SURFACE = 0xff101529.toInt()

internal fun WorkbenchArea.plate(g: GuiGraphics, face: Int, edge: Int = 0) =
    RoundedCorners.draw(g, x.toFloat(), y.toFloat(), width.toFloat(), height.toFloat(), 5f,
        if (edge == 0) 0f else 1f, edge, face)

private const val KEY = "gt_shanhai.millennium.ui.shell."
private fun label(id: String) = Component.translatable(KEY + id)

// Anchor the native tooltip by its measured bottom edge. A cursor offset alone can put it
// across the last inspector row at 320x240, or over the last GT reading at 480x270.
private val aboveDock = ClientTooltipPositioner { _, _, x, y, _, height -> Vector2i(x, y - height) }

internal fun MillenniumLayout.railHint(g: GuiGraphics, font: Font, tip: Component, observing: Boolean,
                                       readingBottom: Int, stackedGesture: Component? = null, elapsed: Long = 0L): Boolean {
    val left = (if (observing && !detailsOnRight) observationDetails.right else navigation.right) + 8
    val bottom = (if (observing) observationDock else dock).y - 8
    if (!observing && (readingBottom == 0 || bottom - readingBottom < 18)) return false
    val right = if (observing && detailsOnRight) observationDetails.x else foreground.right
    val width = right - left - 8
    val text = if (stackedGesture != null && font.width(tip) > width) stackedGesture else tip
    val lines = font.split(text, width)
    if (!observing && bottom - lines.size * 10 < readingBottom + 8) return false
    // A toast stack can leave space for only one line. Keep complete lines and step
    // through them without scrolling or covering the open rail or the selected part.
    val top = maxOf(if (notice != null && notice.x < right) notice.bottom else 0,
        if (canExpand) expandedRail.bottom else 0, if (observing) content.y + content.height * 2 / 3 + 2 else 0)
    val rows = maxOf(1, (bottom - top - 6) / 10)
    val visible = if (lines.size <= rows) lines else lines.chunked(rows).let { pages ->
        pages[((elapsed / 1_500_000_000L) % pages.size).toInt()]
    }
    g.renderTooltip(font, visible, aboveDock, left, bottom)
    return true
}

internal class MillenniumShell(val machine: MillenniumControllerMachine, val host: ModularUIGuiContainer) {
    private val client = Minecraft.getInstance()
    private val letters = TerminalTypography.forChaos()
    private val identity = Component.translatable("block.gt_shanhai.millennium_stars")
    private val pages = MillenniumOpsPage.entries
    private val backIndex = pages.size
    private val labels = pages.map { label("ops_" + it.key) } + label("panel")
    private val compactLabels = pages.map { label("ops_short_" + it.key) }
    private val icons = arrayOf("terminal", "order", "cal", "network", "chambers", "scan", "binding", "mirror")
    private val motion = MillenniumMotion()
    private val touch = MillenniumMotion.Touch()
    private val routes = MillenniumMotion.Pages()
    private val retiring = arrayOfNulls<MillenniumWorkspace>(pages.size)
    private val railPanel = MillenniumMotion.Panel()
    private val reportPanel = MillenniumMotion.Panel()
    private val appearancePanel = MillenniumMotion.Panel()
    private var tooltipKey: Component? = null
    private var tooltipAfter = 0L
    private var gestureUntil = 0L
    private val preferences = arrayOf(label("glass_quality"), label("glass_opaque"), label("glass_still"), label("glass_close"))
    private val qualityNames = arrayOf(label("glass_low"), label("glass_medium"), label("glass_high"))
    private val appearance = label("appearance")
    private val compactIdentity = label("identity_short")
    private val skyShortcut = Component.literal("B")
    private val displayShortcut = Component.literal("V")
    private val click = Component.translatable("gt_shanhai.millennium.ui.observation.click")
    private val rotate = Component.translatable("gt_shanhai.millennium.ui.observation.drag")
    private val gesture = Component.translatable(KEY + "gesture", click, rotate)
    private val gestureRows = Component.empty().append(click).append("\n").append(rotate)
    private val help = label("hint")
    private val expand = label("nav_open")
    private val collapse = label("nav_close")
    private val keys = label("keys")
    private val skies = arrayOf(label("tide"), label("vangogh"), label("sky_off"), label("eternal"))
    private val shortSkies = arrayOf(label("tide_short"), label("vangogh_short"), label("off_short"), label("eternal_short"))
    private val dark = label("sky_dark")
    private var announceSky = false
    private val reportTag = Component.translatable("gt_shanhai.millennium.ui.readings.report")
    private val closeReport = label("close_report")
    private var reportOpen = false
    private var reportFocus: Pair<Int, String?>? = null
    private val dock = MillenniumDock()
    private val options = MillenniumDockAction("display", appearance, ::toggleOptions)
    private val toggle = MillenniumDockAction("expand", expand, ::toggleRail)
    private val fold = MillenniumDockAction("fold", collapse, ::toggleRail)
    private val skyAction = MillenniumDockAction("sky", label("sky"), ::cycleSky)
    private val reportAction = MillenniumDockAction("report", reportTag, ::toggleReport)
    private val reportDismiss = MillenniumDockAction("dismiss", closeReport, ::toggleReport)
    private val observe = MillenniumDockAction("observe", label("view"), { navigate(MillenniumOpsPage.OBSERVATION, -1) })
    private val plan = MillenniumDockAction("structure", labels[MillenniumOpsPage.STRUCTURE.ordinal],
        { navigate(MillenniumOpsPage.STRUCTURE, -1) })
    private val signature = MillenniumDockAction("inspect-part", label("view_action"),
        { navigate(MillenniumOpsPage.OBSERVATION, observation.selectedPart) })
    private val details = listOf("inspect", "close").map {
        MillenniumDockAction("details:" + it, Component.translatable("gt_shanhai.millennium.ui.observation." + it),
            { observation.key(GLFW_KEY_I) })
    }
    private val diagnose = MillenniumDockAction("diagnose-structure",
        Component.translatable("gt_shanhai.millennium.ui.work.view_diagnostics"),
        { navigate(MillenniumOpsPage.DIAGNOSTICS, -1) })
    private val home = MillenniumDockAction("home", labels[0], { open(0); input.sync(page) })
    private var expanded = false
    private var returning: MillenniumDockAction? = null
    private val input = MillenniumInput(::open)
    private val readings = MillenniumReadings(machine, host)
    private val view = lazy(LazyThreadSafetyMode.NONE) { MillenniumObservation(machine) }
    private val observation by view
    private val actions = MillenniumActions(machine, host)
    private var workspace = MillenniumWorkspace(::navigate, ::command, ::openPort, machine)
        .also { it.nativeReadings = readings }
    private var layout = MillenniumLayout(host.width, host.height)
    private var rail = layout.navigation
    private var tiles = layout.tabs
    private var page = MillenniumOpsPage.OVERVIEW.ordinal
    // Save a caption and an intent key, never the old callback or telemetry.
    private val origins = mutableListOf<Triple<Int, Component, Pair<Int, String?>>>()
    private val observing get() = page == MillenniumOpsPage.OBSERVATION.ordinal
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
        // A reflow isn't a departure: keep selection, drawer progress, report and the live subscription.
        val keep = shown && available()
        val focus = input.focused
        val action = dock.focusId
        cancel(keepView = keep)
        layout = MillenniumLayout(host.width, host.height, StellarWorkbenchFoundation.notice(host.width, client))
        reflowRail()
        if (layout.deferHeader && input.optionsOpen) input.toggleOptions()
        if (keep) {
            if (layout.hasRail || focus == backIndex) input.restore(focus)
            dock.restore(action)
        }
        if (!available()) shown = false
    }

    fun reopen(): Boolean {
        if (!available() || host.lastFocus != null || host.draggingElement != null ||
            host.quickCrafting || host.quickCraftSlots.isNotEmpty() ||
            readings.mainPanel() == null) return false
        for (button in 0..GLFW_MOUSE_BUTTON_LAST)
            if (glfwGetMouseButton(client.window.window, button) != GLFW_RELEASE) return false
        input.sync(page)
        shown = true
        announce = true
        return true
    }

    fun cancel(keepView: Boolean = false) {
        input.cancel(keepView)
        if (view.isInitialized()) {
            if (keepView) observation.resize() else observation.onLeave()
        }
        dock.cancel()
        announceSky = false
        if (!keepView) {
            reportOpen = false
            reportFocus = null
            expanded = false
            readings.reset()
            motion.reset()
            routes.reset()
            retiring.fill(null)
            railPanel.reset()
            appearancePanel.reset()
            reportPanel.reset()
            reflowRail()
            actions.update(active = false, detailed = false)
        }
        workspace.cancel(keepView)
        touch.clear()
        tooltipKey = null
        gestureUntil = 0L
        heldKey = null
        dragButton = -1
        buttons = 0
        exit = false
    }

    fun blur() {
        if (suspended) return
        suspended = true
        val (railFocus, dockFocus) = dock.bookmark(input.focused)
        cancelGesture()
        restoreFocus(railFocus to dockFocus)
        heldKey = null
        buttons = 0
        exit = false
        if (view.isInitialized()) observation.pause()
    }

    private fun open(index: Int) {
        expanded = false
        if (index == backIndex) {
            exit = true
        } else if (index in pages.indices && page != index) {
            origins.clear()
            switchTo(index)
        }
    }

    private fun switchTo(index: Int) {
        if (view.isInitialized()) observation.switchPage()
        reportOpen = false
        readings.reset()
        workspace.cancel(keepView = true)
        if (!observing) retiring[page] = workspace
        if (index != MillenniumOpsPage.OBSERVATION.ordinal) {
            workspace = workspace.resume(retiring[index])
            retiring[index] = null
        }
        dock.cancel()
        returning = origins.lastOrNull()?.let { (source, caption) ->
            MillenniumDockAction("back:" + source, Component.translatable(KEY + "back_to", caption),
                { returnToSource() })
        }
        dragButton = -1
        page = index
        announce = true
    }

    private fun restoreFocus(position: Pair<Int, String?>) {
        if (layout.hasRail || position.first == backIndex) input.restore(position.first)
        dock.restore(position.second)
    }

    private fun navigate(target: MillenniumOpsPage, part: Int) {
        if (target.ordinal != page) {
            val old = origins.indexOfFirst { it.first == target.ordinal }
            val prior = origins.getOrNull(old)?.third
            if (old >= 0) origins.subList(old, origins.size).clear()
            else {
                val detail = if (pages[page] == MillenniumOpsPage.JOB) workspace.subTitle else null
                origins.add(Triple(page, detail ?: compactLabels[page], dock.bookmark(input.focused)))
            }
            switchTo(target.ordinal)
            input.sync(page)
            if (prior != null) restoreFocus(prior)
        }
        if (target == MillenniumOpsPage.OBSERVATION && part >= 0) {
            observation.selectPart(layout, part)
        }
    }

    private fun returnToSource(): Boolean {
        val origin = origins.removeLastOrNull() ?: return false
        switchTo(origin.first)
        input.sync(page)
        restoreFocus(origin.third)
        return true
    }

    private fun close() {
        shown = false
        cancel()
    }

    private fun command(kind: String, value: Int) {
        if (suspended || !shown || client.screen !== host || client.player?.containerMenu !== host.menu) return
        when (kind) {
            "enable" -> if (value == 0 || value == 1) actions.setEnabled(value != 0)
            "mode" -> if (value in machine.recipeTypes.indices) {
                actions.setMode(value)
                if (readings.mainPanel() == null) close()
            }
            "directions" -> if (actions.openDirections() || readings.mainPanel() == null) close()
            "sky" -> cycleSky()
            "panel" -> open(backIndex)
            "report" -> if (!reportOpen) toggleReport()
            "glass" -> if (!input.optionsOpen) toggleOptions()
        }
    }

    private fun openPort(pos: BlockPos) {
        if (suspended || !shown || client.screen !== host || client.player?.containerMenu !== host.menu) return
        if (actions.openPort(pos) || readings.mainPanel() == null) close()
    }

    private fun inside(x: Double, y: Double) = x >= 0 && x < host.width && y >= 0 && y < host.height

    private fun toggleReport() {
        if (!reportOpen) reportFocus = dock.bookmark(input.focused)
        dock.cancel()
        input.cancel()
        workspace.cancel(keepView = true)
        reportOpen = !reportOpen
        if (!reportOpen) {
            reportFocus?.let(::restoreFocus)
            reportFocus = null
        }
        if (reportOpen && reportPanel.value == 0f) readings.reset()
        client.narrator.sayNow(if (reportOpen) reportTag else labels[page])
    }

    private fun optionValue(row: Int): Component = when {
        row == 0 -> qualityNames[MillenniumGlass.quality]
        MillenniumGlass.locked(row) -> label("glass_system")
        row == 1 -> label(if (MillenniumGlass.reduceTransparency) "glass_yes" else "glass_no")
        else -> label(if (MillenniumGlass.reduceMotion) "glass_yes" else "glass_no")
    }

    private fun announceOption() {
        val row = input.option
        client.narrator.sayNow(when (row) {
            -1 -> if (reportOpen) reportTag else labels[page]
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
        MillenniumSky.cycle()
        announceSky = true
    }

    private fun obscured(x: Double, y: Double) = layout.notice?.contains(x, y) == true

    private fun reflowRail() {
        if (!layout.canExpand) {
            expanded = false
            railPanel.reset()
        }
        rail = layout.railAt(railPanel.value)
        tiles = layout.tabsAt(rail)
    }

    private val optionsArea get() = appearancePanel.left(layout.appearance)

    // A retreating modal owns the strip it still covers, but owns no actions there.
    private fun covered(x: Double, y: Double): Boolean =
        (!input.optionsOpen && appearancePanel.value > 0f && layout.appearance.contains(x, y) &&
            optionsArea.contains(x, y)) ||
        (!reportOpen && reportPanel.value > 0f && readings.contains(x, y))

    private fun hit(x: Double, y: Double) = if (covered(x, y)) -1 else layout.hit(x, y, expanded, tiles)

    private fun exposed(x: Double, y: Double) = !rail.contains(x, y) &&
        (!routes.moving || routes.clip(page, layout.foreground).contains(x, y))

    fun press(x: Double, y: Double, button: Int): Boolean {
        val here = inside(x, y)
        if (suspended) return here
        if (!here && buttons == 0) return false
        val busy = buttons != 0
        buttons = buttons or (1 shl button)
        if (busy || !here || obscured(x, y) || heldKey != null) return true
        tooltipKey = null
        if (input.optionsOpen) {
            if (button == 0) input.pressOption(optionsArea, x, if (layout.appearance.contains(x, y)) y else -1.0)
            return true
        }
        if (covered(x, y)) return true
        if (button == 0) {
            if (dock.press(x, y, input.focused)) {
                input.cancel()
                return true
            }
            // An unbound dock (between frames) must not fall through to an old details target.
            if (observing && layout.action.contains(x, y)) return true
            if (!reportOpen && input.press(hit(x, y))) return true
        }
        input.cancel()
        if (expanded || reportOpen || layout.deferSheet || !exposed(x, y)) return true
        if (observing) {
            if (observation.press(x, y, button)) dragButton = button
        } else workspace.press(x, y, button)
        return true
    }

    fun drag(x: Double, y: Double, button: Int): Boolean {
        if (buttons and (1 shl button) == 0) return buttons != 0 || inside(x, y)
        if (input.optionsOpen) {
            if (button == 0) input.dragOption(optionsArea, x, if (layout.appearance.contains(x, y)) y else -1.0)
        } else if (button == 0 && dock.captured) dock.drag(x, y)
        else if (button == 0 && input.captured) input.drag(hit(x, y))
        else if (dragButton == button) observation.drag(x, y, button)
        else if (workspace.captured) workspace.drag(x, y, button)
        return true
    }

    fun release(x: Double, y: Double, button: Int): Boolean {
        val bit = 1 shl button
        if (buttons and bit == 0) return buttons != 0 || inside(x, y)
        buttons = buttons and bit.inv()
        if (input.optionsOpen) {
            if (button == 0 && input.optionPressed != null) {
                input.releaseOption(optionsArea, x, if (layout.appearance.contains(x, y)) y else -1.0)
                announceOption()
            }
        } else if (button == 0 && dock.captured) dock.release(x, y)
        else if (button == 0 && input.captured) {
            val hit = hit(x, y)
            val collapse = expanded && hit == page && input.pressed == hit
            input.release(hit)
            if (collapse) toggleRail()
        } else if (workspace.captured) {
            workspace.release(x, y, button)
            dock.begin()
        } else if (dragButton == button) {
            dragButton = -1
            observation.release(x, y, button)
        }
        if (exit && heldKey == null && buttons == 0) close()
        return true
    }

    fun scroll(x: Double, y: Double, delta: Double): Boolean {
        if (!inside(x, y)) return buttons != 0
        if (!suspended && buttons == 0 && !input.optionsOpen && !expanded && !layout.deferSheet &&
            !obscured(x, y) && !covered(x, y) && (reportOpen || exposed(x, y))) when {
            reportOpen -> readings.scroll(x, y, delta)
            observing -> observation.scroll(x, y, delta)
            else -> if (workspace.scroll(x, y, delta)) dock.begin()
        }
        return true
    }

    private fun cancelGesture() {
        input.cancel(keepOptions = true)
        dock.cancel()
        workspace.cancel(keepView = true)
        if (dragButton >= 0) observation.cancelGesture()
        dragButton = -1
    }

    fun key(key: Int, scan: Int, modifiers: Int) {
        if (suspended || heldKey != null) return
        gestureUntil = 0L
        val escape = key == GLFW_KEY_ESCAPE
        if (escape || client.options.keyInventory.matches(key, scan)) {
            // One physical Escape handles at most one layer, including when the OS repeats it.
            heldKey = key
            when {
                buttons != 0 -> cancelGesture()
                input.optionsOpen -> toggleOptions()
                expanded -> toggleRail()
                reportOpen -> toggleReport()
                !escape -> exit = true
                !layout.deferSheet && (if (observing) observation.key(key) else workspace.key(key)) -> dock.begin()
                !returnToSource() -> exit = true
            }
            return
        }
        if (buttons != 0) return
        val plain = modifiers == 0
        val tab = key == GLFW_KEY_TAB && (plain || modifiers == GLFW_MOD_SHIFT)
        val activate = plain && (key == GLFW_KEY_SPACE || key == GLFW_KEY_ENTER || key == GLFW_KEY_KP_ENTER)
        if (input.optionsOpen) {
            if (plain && key == GLFW_KEY_V) {
                heldKey = key
                toggleOptions()
            } else if (input.optionKey(key, modifiers)) {
                heldKey = key
                announceOption()
            }
            return
        }
        if (reportOpen) {
            if (plain && key == GLFW_KEY_G || activate && dock.focused) {
                heldKey = key
                toggleReport()
            } else if (tab) {
                dock.step(false) ?: dock.step(false)
                client.narrator.sayNow(closeReport)
            } else if (plain && !layout.deferSheet) readings.key(key)
            return
        }
        if (!expanded && plain && key == GLFW_KEY_V && !layout.deferHeader) {
            heldKey = key
            toggleOptions()
            return
        }
        if (!expanded && !observing && !layout.deferSheet && modifiers == GLFW_MOD_CONTROL &&
            (key == GLFW_KEY_LEFT || key == GLFW_KEY_RIGHT)) {
            if (workspace.stepTab(if (key == GLFW_KEY_LEFT) -1 else 1)) {
                input.cancel()
                dock.cancel()
                heldKey = key
            }
            return
        }
        if (!expanded && plain && key == GLFW_KEY_B) {
            heldKey = key
            cycleSky()
            return
        }
        if (!expanded && plain && key == GLFW_KEY_G && !layout.deferSheet) {
            heldKey = key
            toggleReport()
            return
        }
        if (plain && key == GLFW_KEY_3 && observing && !expanded && !layout.deferSheet && observation.diagnose) {
            heldKey = key
            diagnose.run?.invoke()
            dock.blur()
            if (layout.hasRail) input.restore(page)
            return
        }
        val oldFocus = input.focused
        val reverse = modifiers == GLFW_MOD_SHIFT
        val lastRail = if (expanded) pages.lastIndex else backIndex
        if (tab && (dock.focused || oldFocus == (if (reverse && layout.hasRail) 0 else lastRail))) {
            input.cancel()
            val prompt = dock.step(reverse)
            if (prompt == null) {
                input.focusEdge(reverse || !layout.hasRail)
                if (expanded && reverse) input.key(GLFW_KEY_UP, 0)
                client.narrator.sayNow(labels[input.focused])
            } else client.narrator.sayNow(prompt)
            return
        }
        if (activate && dock.focused) {
            heldKey = key
            dock.activate()
            return
        }
        if (oldFocus < 0 && !dock.focused && plain && !expanded && !observing && !layout.deferSheet &&
            (key == GLFW_KEY_UP || key == GLFW_KEY_DOWN || key == GLFW_KEY_HOME || key == GLFW_KEY_END) &&
            workspace.key(key)) {
            dock.begin()
            return
        }
        if (!layout.hasRail && tab) {
            input.focusEdge(true)
            client.narrator.sayNow(labels[backIndex])
        } else if (expanded && activate && oldFocus == page) {
            heldKey = key
            toggleRail()
        } else if ((layout.hasRail || activate && oldFocus == backIndex) && input.key(key, modifiers)) {
            dock.blur()
            if (expanded && input.focused == backIndex) {
                if (key == GLFW_KEY_END) input.key(GLFW_KEY_UP, 0)
                else input.key(if (reverse || key == GLFW_KEY_UP) GLFW_KEY_UP else GLFW_KEY_DOWN, 0)
            }
            if (observing && input.focused == page && (tab || key == GLFW_KEY_UP || key == GLFW_KEY_DOWN))
                gestureUntil = System.nanoTime() + 3_360_000_000L
            if (exit || activate) heldKey = key
            if (activate && !exit && !expanded) input.cancel()
            if (!announce && input.focused != oldFocus && input.focused >= 0)
                client.narrator.sayNow(labels[input.focused])
        } else if (plain && !expanded && !layout.deferSheet) {
            if (observing) {
                if (observation.key(key)) {
                    if (key == GLFW_KEY_I) heldKey = key
                    input.cancel()
                    dock.blur()
                }
            } else if ((!activate || !routes.moving) && workspace.key(key)) {
                if (activate) heldKey = key
                if (!input.optionsOpen) input.cancel()
                dock.cancel()
            }
        }
    }
    fun keyUp(key: Int) {
        if (heldKey != key) return
        heldKey = null
        if (exit && buttons == 0) close()
    }

    fun draw(g: GuiGraphics, mx: Int, my: Int, partial: Float) {
        if (client.isWindowActive) suspended = false else blur()
        val notice = StellarWorkbenchFoundation.notice(host.width, client)
        if (notice != layout.notice) {
            cancelGesture()
            layout = MillenniumLayout(host.width, host.height, notice)
            if (layout.deferHeader && input.optionsOpen) input.toggleOptions()
            reflowRail()
        }
        dock.begin()
        val domain = pages[page]
        val detail = when (domain) {
            MillenniumOpsPage.JOB, MillenniumOpsPage.IO, MillenniumOpsPage.STRUCTURE,
            MillenniumOpsPage.DIAGNOSTICS -> true
            else -> false
        }
        actions.update(active = shown, detailed = detail)
        val snapshot = actions.snapshot
        val phase = if (snapshot?.formed() == true) snapshot.phase() else "unavailable"
        val readKey = "gt_shanhai.millennium.ui.readings."
        val structure = snapshot?.let { if (it.formed()) "formed" else "unformed" } ?: "unknown_structure"
        val setting = snapshot?.let { if (it.enabled()) "enabled" else "disabled" } ?: "unknown_setting"
        val operation = if (snapshot != null) phase else if (actions.stale) "stale" else "pending"
        val status = when {
            actions.stale -> Component.translatable(readKey + "stale")
            snapshot == null -> Component.translatable(readKey + "pending")
            else -> Component.translatable(KEY + "status", Component.translatable(readKey + structure),
                Component.translatable(readKey + setting), Component.translatable(readKey + operation))
        }
        if (announce && !suspended) {
            client.narrator.sayNow(Component.translatable(KEY + "page", identity, labels[page], status))
            announce = false
        }
        val now = System.nanoTime()
        val track = !suspended && !obscured(mx.toDouble(), my.toDouble())
        MillenniumGlass.begin(if (track) mx else -1, if (track) my else -1)
        val still = MillenniumGlass.reduceMotion
        routes.frame(page, still, now)
        railPanel.frame(expanded, still, now)
        appearancePanel.frame(input.optionsOpen, still || layout.deferHeader, now)
        reportPanel.frame(reportOpen, still || layout.deferSheet, now)
        reflowRail()
        touch.begin(now, still)
        val blocked = input.optionsOpen || suspended || obscured(mx.toDouble(), my.toDouble()) ||
            covered(mx.toDouble(), my.toDouble())
        val pointerX = if (blocked) -1 else mx
        val pointerY = if (blocked) -1 else my
        val x = pointerX.toDouble()
        val y = pointerY.toDouble()
        val a = layout
        val hot = if (reportOpen) -1 else hit(x, y)
        val normal = !suspended && !expanded && !input.optionsOpen && !reportOpen
        val sheet = !suspended && !a.deferSheet
        val font = client.font
        var tooltip: Component? = null

        fun size(role: Role, slot: Int) = role.em(host.width, host.height, slot)
        fun text(value: Component, cell: WorkbenchArea, role: Role, color: Int, center: Boolean = false,
                 em: Int = size(role, cell.height)) {
            if (letters.cellInk(g, font, value, cell, em, color, role, center) && cell.contains(x, y))
                tooltip = value
        }

        fun focus(cell: WorkbenchArea) {
            if (dock.focused(cell)) TerminalActionStyle.focus(g, cell.x, cell.y, cell.width, cell.height, 5f)
        }

        fun button(cell: WorkbenchArea, action: MillenniumDockAction, primary: Boolean = false,
                   active: Boolean = false, hint: Component? = null, bind: Boolean = normal) {
            if (bind) dock.bind(cell, action)
            val hover = bind && cell.contains(x, y)
            val enabled = action.run != null
            val down = bind && enabled && dock.down(cell)
            val light = touch.value(action.id, hover && enabled, down)
            if (primary && enabled && bind) cell.primary(g, hover, down, light)
            else cell.control(g, hover && enabled, down, active && enabled, light)
            val ink = when {
                !enabled || !bind -> M_MUTED
                primary -> M_SURFACE
                hover || active -> M_TITLE
                else -> M_TEXT
            }
            val role = if (primary) Role.ACTION else Role.BODY
            val slot = cell.inset(2)
            val em = letters.fittedEm(font, action.label, slot.width, role, size(role, slot.height))
            text(action.label, slot, role, ink, true, em)
            if (bind) focus(cell)
            if (hover) tooltip = action.reason ?: hint ?: tooltip
        }

        fun keycap(value: Component, cell: WorkbenchArea) {
            if (cell.width < 11 || cell.height < 11) return
            cell.plate(g, 0x45242b43, 0x888aa6d5.toInt())
            text(value, cell, Role.LABEL, M_TITLE, true, 9)
        }

        fun caption(index: Int, cell: WorkbenchArea, em: Int): Component =
            if (letters.width(font, labels[index], em, Role.ACTION) <= cell.width) labels[index] else compactLabels[index]

        fun stateCell(i: Int, token: String, icon: String, color: Int) {
            val state = a.state
            val start = state.x + state.width * i / 3
            val end = state.x + state.width * (i + 1) / 3
            val side = if (state.width >= 201) 13 else 0
            if (i > 0) g.fill(start, state.y + 4, start + 1, state.bottom - 4, M_LINE)
            if (side > 0) TerminalIcons.drawIfPresent(g, icon, start + 5, state.y + (state.height - side) / 2,
                side, if (color == M_WARN) color else M_MUTED)
            val x0 = start + if (side > 0) side + 6 else 2
            val slot = state.copy(x = x0, width = end - x0 - 2)
            val long = if (token == "stale" || token.startsWith("unknown_")) null else Component.translatable(readKey + token)
            val value = if (long != null && letters.width(font, long, 10, Role.ACTION) <= slot.width) long
                else label("state_" + token)
            val em = letters.fittedEm(font, value, slot.width, Role.ACTION, size(Role.ACTION, slot.height - 4))
            text(value, slot, Role.ACTION, color, true, em)
        }

        g.flush()
        g.pose().pushPose()
        try {
            // Present the single, live viewport before the first foreground pixel on every page.
            if (suspended) {
                if (view.isInitialized()) observation.showPausedBackdrop()
            } else observation.backdrop(a, partial, phase == "working", snapshot, actions.stale, domain)
            g.pose().translate(0f, 0f, 800f)
            if (suspended) {
                text(label("paused"), a.panel, Role.BODY, M_MUTED, true)
            } else if (sheet) {
                val bounds = a.foreground
                val hasSwitch = actions.hasSwitch
                val hasModes = actions.hasModes
                val hasDirections = actions.hasDirections
                // One camera, one subscription, one action owner. Only live, disjoint areas
                // of retiring pages are painted; the destination alone receives input.
                fun paint(index: Int, clip: WorkbenchArea) {
                    val incoming = index == page
                    val live = incoming && normal && clip.contains(x, y) && !rail.contains(x, y)
                    val px = if (live) pointerX else -1
                    val py = if (live) pointerY else -1
                    val part = pages[index]
                    if (part == MillenniumOpsPage.OBSERVATION) {
                        val tip = observation.draw(g, a, letters, px, py, true) {
                            if (!a.toolsTop) a.observationDock.smoke(g)
                        }
                        if (live) tooltip = tip
                        if (observation.diagnose) {
                            val box = observation.detailsButton
                            val detail = details[if (observation.detailsOpen) 1 else 0]
                            button(box, detail, hint = observation.detailsHint, bind = incoming && normal &&
                                clip.contains(box) && !rail.overlaps(box))
                        }
                        return
                    }
                    val work = if (incoming) workspace else retiring[index] ?: return
                    val lift = routes.lift(clip, bounds)
                    work.observationPart = observation.selectedPart
                    work.observationZoom = observation.zoom
                    val tip = work.draw(g, a, letters, px, py, part, snapshot,
                        actions.pending, actions.targetEnabled, actions.targetMode, actions.feedback, actions.stale,
                        hasSwitch, hasModes, hasDirections, lift, now, rail)
                    if (live) tooltip = tip
                    if (!incoming) work.releaseTargets()
                    if (part == MillenniumOpsPage.OVERVIEW) {
                        fun usable(cell: WorkbenchArea) = incoming && normal && clip.contains(cell) &&
                            !rail.overlaps(cell)
                        val entry = a.overviewOpen.moved(0, lift)
                        if (!rail.overlaps(entry)) {
                            entry.smoke(g)
                            button(entry, observe, hint = gesture, bind = usable(entry))
                        }
                        if (a.showStructure && !rail.overlaps(a.overviewStructure.moved(0, lift))) {
                            val structureCell = a.overviewStructure.moved(0, lift)
                            structureCell.smoke(g)
                            button(structureCell, plan, bind = usable(structureCell))
                        }
                        val badge = a.signature.moved(0, lift)
                        if (usable(badge)) dock.bind(badge, signature)
                        val hint = observation.signature(g, badge, letters, px, py)
                        if (live && hint != null) tooltip = hint
                        if (usable(badge)) focus(badge)
                    }
                }
                if (routes.moving) {
                    for (i in pages.indices) {
                        val clip = routes.clip(i, bounds)
                        if (clip.height > 0 || i == page) clip.clipped(g) { paint(i, clip) }
                        else retiring[i] = null
                    }
                } else {
                    retiring.fill(null)
                    paint(page, bounds)
                }
                if (reportPanel.value > 0f) {
                    val clip = millenniumReportArea(a.workspace)
                    clip.clipped(g) {
                        val tip = readings.draw(g, a.workspace, letters, snapshot?.phase() ?: "unavailable",
                            if (reportOpen) pointerX else -1, if (reportOpen) pointerY else -1, reportPanel)
                        if (reportOpen) tooltip = tip
                    }
                }
            }

            if (!a.deferHeader) {
                a.bar.smoke(g)
                if (normal) dock.bind(a.header, options)
                val titleRoom = a.header.width - 2
                val titleSize = size(Role.TITLE, if (a.stacked) 10 else a.header.height - 4)
                val title = if (letters.width(font, identity, titleSize, Role.TITLE) <= titleRoom) identity else compactIdentity
                val titleEm = letters.fittedEm(font, title, titleRoom, Role.TITLE, titleSize, 9)
                val emblem = if (a.stacked) 13 else if (a.compact) 15 else 19
                val titleOffset = if (letters.width(font, title, titleEm, Role.TITLE) <= a.header.width - emblem - 4 &&
                    TerminalIcons.drawIfPresent(g, "parts", a.header.x, a.header.y + (a.header.height - emblem) / 2,
                        emblem, if (dock.down(a.header)) M_TITLE else M_ACCENT)) emblem + 3 else 0
                val titleSlot = a.header.copy(x = a.header.x + titleOffset, width = a.header.width - titleOffset)
                text(title, titleSlot, Role.TITLE, if (normal && a.header.contains(x, y)) M_ACCENT else M_TITLE, em = titleEm)
                if (titleSlot.width - letters.width(font, title, titleEm, Role.TITLE) >= 20)
                    keycap(displayShortcut, WorkbenchArea(a.header.right - 16, a.header.y + (a.header.height - 13) / 2, 13, 13))
                if (normal) {
                    a.header.reflection(g, touch.value("title", a.header.contains(x, y), dock.down(a.header)))
                    if (a.header.contains(x, y)) tooltip = Component.translatable(KEY + "glass_tip", identity)
                    focus(a.header)
                }
                val pageSlot = a.pageTitle.inset(1)
                val pageEm = size(Role.ACTION, pageSlot.height - 3)
                g.fill(pageSlot.x - 3, pageSlot.y + 3, pageSlot.x - 2, pageSlot.bottom - 3, M_LINE)
                val sub = when {
                    reportOpen -> reportTag
                    sheet && !observing -> workspace.subTitle
                    else -> null
                }
                val breadcrumb = sub?.let { Component.translatable(KEY + "nav_tip", labels[page], it) }
                val name = if (breadcrumb != null && letters.width(font, breadcrumb, pageEm, Role.ACTION) <= pageSlot.width)
                    breadcrumb else caption(page, pageSlot, 10)
                text(name, pageSlot, Role.ACTION, M_ACCENT, true,
                    letters.fittedEm(font, name, pageSlot.width, Role.ACTION, pageEm))
                val pos = machine.pos
                val place = Component.translatable("gt_shanhai.millennium.ui.work.position", pos.x, pos.y, pos.z)
                val face = Component.translatable("gt_shanhai.millennium.ui.work." + machine.frontFacing.serializedName)
                val location = Component.translatable(KEY + "nav_tip", place, face)
                if (a.location.width > 0) {
                    g.fill(a.location.x, a.location.y + 6, a.location.x + 1, a.location.bottom - 6, M_LINE)
                    val slot = a.location.inset(3)
                    text(location, slot, Role.LABEL, M_TEXT, true,
                        letters.fittedEm(font, location, slot.width, Role.LABEL, size(Role.BODY, slot.height)))
                }
                if (a.pageTitle.contains(x, y)) tooltip = Component.translatable(KEY + "nav_tip", breadcrumb ?: labels[page], location)
                stateCell(0, structure, "chambers", if (structure == "unformed") M_WARN else M_TEXT)
                stateCell(1, setting, "binding", if (setting == "enabled") M_TITLE else M_TEXT)
                stateCell(2, operation, "order", when {
                    actions.stale || operation == "waiting" -> M_WARN
                    operation == "working" -> M_TITLE
                    else -> M_TEXT
                })
                if (a.state.contains(x, y)) tooltip = status
            }

            if (!suspended && a.hasRail) {
                val iconsOnly = a.twoColumn && rail == a.navigation
                if (rail.width > a.navigation.width) {
                    MillenniumGlass.draw(g, rail, 3, 0f)
                    rail.seam(g, false, railPanel.value)
                } else rail.smoke(g)
                val pressed = input.pressed.takeIf { it in pages.indices && it == hot && MillenniumGlass.effectiveQuality > 0 } ?: -1
                motion.frame(a, page, pressed, still, now)
                val divider = (tiles[3].bottom + tiles[4].y) / 2
                g.fill(rail.x + 8, divider, rail.right - 8, divider + 1, M_LINE)
                tiles.forEachIndexed { i, cell ->
                    val on = i == page
                    val down = input.pressed == i && hot == i
                    cell.lens(g, motion, a.tabs[i], if (on && motion.pressIndex == i) motion.pressure else 0f)
                    val light = touch.value("rail:$i", hot == i, down)
                    if (!on && (down || hot == i)) cell.tab(g, hot == i, down, false)
                    cell.reflection(g, light)
                    if (on) {
                        val extent = motion.weight(a.tabs[i])
                        if (a.twoColumn) {
                            val mid = cell.x + cell.width / 2
                            val length = maxOf(2, ((cell.width / 2 - 6) * extent).toInt())
                            g.fill(mid - length, cell.bottom - 3, mid + length, cell.bottom - 2, M_ACCENT)
                        } else {
                            val mid = cell.y + cell.height / 2
                            val length = maxOf(2, ((cell.height / 2 - 4) * extent).toInt())
                            g.fill(cell.x + 3, mid - length, cell.x + 5, mid + length, M_ACCENT)
                        }
                    }
                    val ink = if (on || hot == i) M_TITLE else M_MUTED
                    val iconX = cell.x + minOf(8, (cell.width - 16) / 2)
                    val loaded = TerminalIcons.drawIfPresent(g, icons[i], iconX, cell.y + (cell.height - 16) / 2,
                        16, if (on) M_ACCENT else ink)
                    if (!iconsOnly && cell.width > 30) {
                        val slot = cell.copy(x = cell.x + 27, width = a.expandedTabs[i].width - 30)
                        val title = caption(i, slot, 10)
                        val em = letters.fittedEm(font, title, slot.width, Role.ACTION, size(Role.ACTION, slot.height - 4))
                        val full = a.expandedTabs[i].width
                        val tone = if (cell.width == full) ink else
                            cell.railInk(full, letters.width(font, title, em, Role.ACTION), ink)
                        if (tone != 0) text(title, slot, Role.ACTION, tone, em = em)
                    } else if (!loaded) text(compactLabels[i], cell, Role.ACTION, ink, true, 9)
                    if ((normal || expanded) && input.focused == i) TerminalActionStyle.focus(g, cell.x, cell.y, cell.width, cell.height, 5f)
                    if (hot == i) tooltip = if (observing && i == page) gesture
                        else Component.translatable(KEY + "nav_tip", labels[i], keys)
                }
                if (a.canExpand) {
                    a.railToggle.smoke(g)
                    button(a.railToggle, if (expanded) fold else toggle, active = expanded, bind = normal || expanded)
                }
            }

            if (!suspended) {
                if (!sheet || !observing || a.toolsTop || routes.moving) a.dock.smoke(g)
                run {
                    val sky = a.sky
                    val theme = MillenniumSky.theme()
                    val active = if (observation.failed) 2 else MillenniumSky.effectiveTheme()
                    // Reserve the shortcut only if every theme's brief label fits beside it.
                    val showKey = sky.width >= 66 && shortSkies.all {
                        letters.width(font, it, 9, Role.BODY) <= sky.width - 24
                    }
                    val room = sky.width - if (showKey) 24 else 4
                    val value = when {
                        theme != active -> dark
                        letters.width(font, skies[active], 10, Role.BODY) <= room -> skies[active]
                        else -> shortSkies[active]
                    }
                    if (normal) dock.bind(sky, skyAction)
                    val overSky = normal && sky.contains(x, y)
                    sky.control(g, overSky, dock.down(sky), light = touch.value("sky", overSky, dock.down(sky)))
                    text(value, sky.copy(x = sky.x + if (showKey) 6 else 2, width = room), Role.BODY,
                        M_TITLE, center = !showKey,
                        em = letters.fittedEm(font, value, room, Role.BODY, size(Role.BODY, sky.height - 4), 9))
                    if (showKey) keycap(skyShortcut, sky.copy(x = sky.right - 16,
                        y = sky.y + (sky.height - 13) / 2, width = 13, height = 13))
                    focus(sky)
                    if (overSky || announceSky) {
                        val key = if (theme == active) "sky_tip" else "sky_fallback"
                        val hint = Component.translatable(KEY + key, skies[theme], skies[MillenniumSky.nextTheme()])
                        if (overSky) tooltip = hint
                        if (announceSky) {
                            client.narrator.sayNow(if (theme == active) skies[active] else hint)
                            announceSky = false
                        }
                    }
                    if (reportOpen) {
                        button(a.report, reportDismiss, active = true, hint = label("report_close_tip"),
                            bind = !input.optionsOpen)
                    } else if (sheet) button(a.report, reportAction, hint = label("report_tip"))
                    if (sheet) {
                        val secondary = when {
                            observing -> returning ?: home
                            workspace.returnsToBatch -> workspace.secondaryAction
                            else -> returning ?: workspace.secondaryAction
                        }
                        if (secondary != null) button(a.secondary, secondary)
                        if (observing) {
                            if (observation.diagnose) button(a.action, diagnose, primary = true, hint = observation.inspectHint)
                            else button(a.action, details[if (observation.detailsOpen) 1 else 0],
                                primary = true, hint = observation.detailsHint)
                        } else workspace.mainAction?.let { button(a.action, it, primary = true) }
                    } else if (!reportOpen) text(label("notice"), a.report.copy(width = a.action.right - a.report.x),
                        Role.BODY, M_MUTED, true, 10)
                    val back = a.back
                    val backDown = input.pressed == backIndex && hot == backIndex
                    back.control(g, hot == backIndex, backDown, light = touch.value("back", hot == backIndex, backDown))
                    text(labels[backIndex], back.inset(2), Role.BODY, M_TEXT, true,
                        letters.fittedEm(font, labels[backIndex], back.width - 4, Role.BODY, size(Role.BODY, back.height - 4)))
                    if (normal && input.focused == backIndex) TerminalActionStyle.focus(g, back.x, back.y, back.width, back.height, 5f)
                    if (hot == backIndex) tooltip = help
                }
            }
            if (!suspended && !a.deferHeader && appearancePanel.value > 0f) a.appearance.clipped(g) {
                if (input.optionsOpen) tooltip = null
                val sheet = optionsArea
                MillenniumGlass.draw(g, sheet, 3, 0f)
                sheet.seam(g, false, appearancePanel.value)
                val titleArea = WorkbenchArea(sheet.x + 9, sheet.y + 4, sheet.width - 18, 16)
                text(appearance, titleArea, Role.ACTION, M_TITLE, em = 11)
                val effective = Component.translatable(KEY + "glass_session", qualityNames[MillenniumGlass.effectiveQuality])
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
                        text(value, box.copy(x = slot.right, width = size), Role.ACTION, M_ACCENT, true, 10)
                        if (hover) tooltip = label(if (disabled) "glass_locked" else "glass_hint_" + i)
                    }
                    if (input.option == i) TerminalActionStyle.focus(g, box.x, box.y, box.width, box.height, 5f)
                }
            }
            if (!suspended && !input.optionsOpen) dock.finish(routes.moving || railPanel.moving)
            // A deliberate keyboard visit can discover the same gestures without parking a mouse
            // on the icon. Pointer hints win; changing focus, opening a modal or leaving ends it.
            val keyHint = normal && sheet && observing && a.hasRail && !blocked && tooltip == null &&
                input.focused == page && now < gestureUntil
            if (keyHint) tooltip = gesture
            // A navigation click must not immediately cover the first reading with a tooltip.
            val tip = if (buttons == 0 && !routes.moving && !railPanel.moving &&
                !appearancePanel.moving && !reportPanel.moving) tooltip else null
            if (tip != tooltipKey) {
                tooltipKey = tip
                tooltipAfter = now + 360_000_000L
            } else if (tip != null && now >= tooltipAfter) {
                val navigation = hot in pages.indices || keyHint
                if (!navigation || !sheet || !a.railHint(g, font, tip, observing, workspace.readingBottom,
                        if (tip === gesture) gestureRows else null, now - tooltipAfter)) {
                    val y0 = if (navigation) minOf(rail.bottom + 19, a.dock.y - 14) else my
                    g.renderTooltip(font, tip, mx, y0)
                }
            }
            g.flush()
        } finally {
            g.pose().popPose()
        }
    }
}
