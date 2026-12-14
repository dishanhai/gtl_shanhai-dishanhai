package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalActionStyle
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalIcons
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalTypography
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalTypography.Role
import com.dishanhai.gt_shanhai.client.renderer.preview.MillenniumSky
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumControllerMachine
import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea
import com.dishanhai.sh_better_ui.client.gui.scaled.RoundedCorners
import com.lowdragmc.lowdraglib.gui.modular.ModularUIGuiContainer
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.core.BlockPos
import net.minecraft.network.chat.Component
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
    private val preferences = arrayOf(label("glass_quality"), label("glass_opaque"), label("glass_still"), label("glass_close"))
    private val qualityNames = arrayOf(label("glass_low"), label("glass_medium"), label("glass_high"))
    private val appearance = label("appearance")
    private val compactIdentity = label("identity_short")
    private val skyShortcut = Component.literal("B")
    private val displayShortcut = Component.literal("V")
    private val click = Component.translatable("gt_shanhai.millennium.ui.observation.click")
    private val rotate = Component.translatable("gt_shanhai.millennium.ui.observation.drag")
    private val gesture = Component.translatable(KEY + "gesture", click, rotate)
    private val help = label("hint")
    private val returnLabel = label("ops_return")
    private val keys = label("keys")
    private val skies = arrayOf(label("tide"), label("vangogh"), label("sky_off"), label("eternal"))
    private val shortSkies = arrayOf(label("tide_short"), label("vangogh_short"), skies[2], label("eternal_short"))
    private val dark = label("sky_dark")
    private var announceSky = false
    private val reportTag = Component.translatable("gt_shanhai.millennium.ui.readings.report")
    private val closeReport = label("close_report")
    private var reportOpen = false
    private var tool: WorkbenchArea? = null
    private val input = MillenniumInput(::open)
    private val readings = MillenniumReadings(machine, host)
    private val view = lazy(LazyThreadSafetyMode.NONE) { MillenniumObservation(machine) }
    private val observation by view
    private val actions = MillenniumActions(machine, host)
    private val workspace = MillenniumWorkspace(::navigate, ::command, ::openPort, machine)
    private var layout = MillenniumLayout(host.width, host.height)
    private var page = MillenniumOpsPage.OVERVIEW.ordinal
    private var observationOrigin: Int? = null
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
        cancel(keepView = shown && available())
        layout = MillenniumLayout(host.width, host.height)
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
        tool = null
        announceSky = false
        if (!keepView) {
            reportOpen = false
            readings.reset()
            motion.reset()
            actions.update(active = false, detailed = false)
        }
        workspace.cancel(keepView)
        heldKey = null
        dragButton = -1
        buttons = 0
        exit = false
    }

    fun blur() {
        if (!suspended) cancel()
        suspended = true
    }

    private fun open(index: Int) {
        if (index == backIndex) {
            exit = true
        } else if (index in pages.indices && page != index) {
            observationOrigin = null
            switchTo(index)
        }
    }

    private fun switchTo(index: Int) {
        if (view.isInitialized()) observation.switchPage()
        reportOpen = false
        readings.reset()
        workspace.cancel()
        tool = null
        dragButton = -1
        page = index
        announce = true
    }

    private fun navigate(target: MillenniumOpsPage, part: Int) {
        val oldPage = page
        if (target.ordinal != page) {
            switchTo(target.ordinal)
            input.sync(page)
        }
        if (target == MillenniumOpsPage.OBSERVATION && part >= 0) {
            if (oldPage != page) observationOrigin = oldPage
            observation.selectPart(layout, part)
        } else if (target != MillenniumOpsPage.OBSERVATION) observationOrigin = null
    }

    private fun returnFromObservation(): Boolean {
        val origin = observationOrigin ?: return false
        observationOrigin = null
        switchTo(origin)
        input.sync(page)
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
            "report" -> if (!observing && !reportOpen) toggleReport()
            "glass" -> if (!input.optionsOpen) toggleOptions()
        }
    }

    private fun openPort(pos: BlockPos) {
        if (suspended || !shown || client.screen !== host || client.player?.containerMenu !== host.menu) return
        if (actions.openPort(pos) || readings.mainPanel() == null) close()
    }

    private fun inside(x: Double, y: Double) = x >= 0 && x < host.width && y >= 0 && y < host.height

    private fun toggleReport() {
        reportOpen = !reportOpen
        readings.reset()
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
        input.toggleOptions()
        announceOption()
    }

    private fun cycleSky() {
        MillenniumSky.cycle()
        announceSky = true
    }

    fun press(x: Double, y: Double, button: Int): Boolean {
        if (suspended) return inside(x, y)
        val here = inside(x, y)
        if (!here && buttons == 0) return false
        buttons = buttons or (1 shl button)
        if (!here || heldKey != null || input.captured || workspace.captured || dragButton >= 0 || tool != null) return true
        if (input.optionsOpen) {
            if (button == 0) input.pressOption(layout.appearance, x, y)
            return true
        }
        if (button == 0) {
            tool = when {
                layout.header.contains(x, y) -> layout.header
                layout.sky.contains(x, y) -> layout.sky
                observing && observationOrigin != null && layout.returnOrigin.contains(x, y) -> layout.returnOrigin
                !observing && layout.report.contains(x, y) -> layout.report
                else -> null
            }
            if (tool != null) return true
            if (input.press(layout.hit(x, y))) return true
        }
        input.cancel()
        if (!reportOpen && observing && observation.press(x, y, button)) dragButton = button
        else if (!reportOpen && !observing) workspace.press(x, y, button)
        return true
    }

    fun drag(x: Double, y: Double, button: Int): Boolean {
        if (buttons and (1 shl button) == 0) return buttons != 0 || inside(x, y)
        if (input.optionsOpen) {
            if (button == 0) input.dragOption(layout.appearance, x, y)
        } else if (button == 0 && tool != null) {
            if (tool?.contains(x, y) != true) tool = null
        } else if (button == 0 && input.captured) input.drag(layout.hit(x, y))
        else if (dragButton == button) observation.drag(x, y, button)
        else if (workspace.captured) workspace.drag(x, y, button)
        return true
    }

    fun release(x: Double, y: Double, button: Int): Boolean {
        val bit = 1 shl button
        if (buttons and bit == 0) return buttons != 0 || inside(x, y)
        buttons = buttons and bit.inv()
        val pressed = tool
        if (input.optionsOpen) {
            if (button == 0 && input.optionPressed != null) {
                input.releaseOption(layout.appearance, x, y)
                announceOption()
            }
        } else if (button == 0 && pressed != null) {
            tool = null
            if (pressed.contains(x, y)) {
                when (pressed) {
                    layout.header -> toggleOptions()
                    layout.sky -> cycleSky()
                    layout.returnOrigin -> returnFromObservation()
                    else -> toggleReport()
                }
            }
        } else if (button == 0 && input.captured) input.release(layout.hit(x, y))
        else if (workspace.captured) workspace.release(x, y, button)
        else if (dragButton == button) {
            dragButton = -1
            observation.release(x, y, button)
        }
        if (exit && heldKey == null && buttons == 0) close()
        return true
    }

    fun scroll(x: Double, y: Double, delta: Double): Boolean {
        if (!inside(x, y)) return buttons != 0
        if (!suspended && buttons == 0 && !input.optionsOpen) when {
            reportOpen -> readings.scroll(x, y, delta)
            observing -> if (observationOrigin == null || !layout.returnOrigin.contains(x, y))
                observation.scroll(x, y, delta)
            else -> workspace.scroll(x, y, delta)
        }
        return true
    }

    fun key(key: Int, scan: Int, modifiers: Int) {
        if (suspended || heldKey != null) return
        val escape = key == GLFW_KEY_ESCAPE
        if (escape || client.options.keyInventory.matches(key, scan)) {
            // One physical Escape handles at most one layer, even when the OS repeats the key.
            heldKey = key
            if (input.optionsOpen) {
                toggleOptions()
            } else if (input.captured || dragButton >= 0 || tool != null || workspace.captured) {
                input.cancel()
                workspace.cancel()
                tool = null
                if (dragButton >= 0) observation.cancelGesture()
                dragButton = -1
            } else if (escape && reportOpen) {
                toggleReport()
            } else if (escape && observing && (observation.key(key) || returnFromObservation())) {
                return
            } else if (escape && !observing && workspace.key(key)) {
                return
            } else exit = true
            return
        }
        if (buttons != 0) return
        if (modifiers == 0 && key == GLFW_KEY_V) {
            heldKey = key
            toggleOptions()
            return
        }
        if (input.optionsOpen) {
            if (input.optionKey(key, modifiers)) {
                heldKey = key
                announceOption()
            }
            return
        }
        if (!observing && !reportOpen && modifiers == GLFW_MOD_CONTROL &&
            (key == GLFW_KEY_LEFT || key == GLFW_KEY_RIGHT)) {
            if (workspace.stepTab(if (key == GLFW_KEY_LEFT) -1 else 1)) {
                input.cancel()
                heldKey = key
            }
            return
        }
        if (modifiers == 0 && key == GLFW_KEY_B) {
            heldKey = key
            cycleSky()
            return
        }
        if (modifiers == 0 && !observing && key == GLFW_KEY_G) {
            heldKey = key
            toggleReport()
            return
        }
        val oldFocus = input.focused
        if (oldFocus < 0 && modifiers == 0 && !reportOpen && !observing &&
            (key == GLFW_KEY_UP || key == GLFW_KEY_DOWN || key == GLFW_KEY_HOME || key == GLFW_KEY_END) &&
            workspace.key(key)) return
        if (input.key(key, modifiers)) {
            if (exit) heldKey = key
            else if (!announce && input.focused != oldFocus && input.focused >= 0)
                client.narrator.sayNow(labels[input.focused])
        } else if (modifiers == 0) when {
            reportOpen -> readings.key(key)
            observing -> if (observation.key(key)) {
                if (key == GLFW_KEY_I) heldKey = key
                input.cancel()
            }
            else -> if (workspace.key(key)) {
                if (key == GLFW_KEY_SPACE || key == GLFW_KEY_ENTER || key == GLFW_KEY_KP_ENTER) heldKey = key
                if (!input.optionsOpen) input.cancel()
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
        val domain = pages[page]
        val detail = when (domain) {
            MillenniumOpsPage.JOB, MillenniumOpsPage.IO, MillenniumOpsPage.STRUCTURE,
            MillenniumOpsPage.DIAGNOSTICS -> true
            else -> false
        }
        actions.update(active = !suspended && shown, detailed = detail)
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
        val pointerX = if (input.optionsOpen || suspended) -1 else mx
        val pointerY = if (input.optionsOpen || suspended) -1 else my
        val x = pointerX.toDouble()
        val y = pointerY.toDouble()
        val a = layout
        val hot = a.hit(x, y)
        val font = client.font
        var tooltip: Component? = null

        fun text(value: Component, cell: WorkbenchArea, role: Role, color: Int, center: Boolean = false,
                 em: Int = role.em(host.width, host.height, cell.height)) {
            val offset = if (center) maxOf(0, (cell.width - letters.width(font, value, em, role)) / 2) else 0
            if (letters.draw(g, font, value, cell.x + offset, cell.y + (cell.height - em) / 2,
                    cell.width - offset, em, color, role) && cell.contains(x, y)) tooltip = value
        }

        fun button(cell: WorkbenchArea, title: Component, down: Boolean, active: Boolean = false) {
            val hover = cell.contains(x, y)
            cell.control(g, hover, down, active)
            text(title, cell.inset(2), Role.BODY, if (hover || active) M_TITLE else M_TEXT, true,
                if (a.compact) 10 else 11)
        }

        fun keycap(value: Component, cell: WorkbenchArea) {
            if (cell.width < 11 || cell.height < 11) return
            cell.plate(g, 0xff242b43.toInt(), 0xff46516d.toInt())
            text(value, cell, Role.LABEL, M_TITLE, true, 9)
        }

        fun caption(index: Int, cell: WorkbenchArea, em: Int): Component =
            if (letters.width(font, labels[index], em, Role.ACTION) <= cell.width) labels[index] else compactLabels[index]

        fun stateCell(i: Int, token: String, icon: String, color: Int) {
            val state = a.state
            val start = state.x + state.width * i / 3
            val end = state.x + state.width * (i + 1) / 3
            val side = if (state.width >= 201) 13 else 0
            val em = if (state.width < 180) 10 else 11
            if (i > 0) g.fill(start, state.y + 4, start + 1, state.bottom - 4, M_LINE)
            if (side > 0) TerminalIcons.drawIfPresent(g, icon, start + 5, state.y + (state.height - side) / 2,
                side, if (color == M_WARN) color else M_MUTED)
            val x0 = start + if (side > 0) side + 6 else 2
            val slot = state.copy(x = x0, width = end - x0 - 2)
            val long = if (token == "stale" || token.startsWith("unknown_")) null else Component.translatable(readKey + token)
            val value = if (long != null && letters.width(font, long, em, Role.ACTION) <= slot.width) long
                else label("state_" + token)
            text(value, slot, Role.ACTION, color, true, em)
        }

        g.flush()
        g.pose().pushPose()
        try {
            MillenniumGlass.begin()
            g.pose().translate(0f, 0f, 800f)
            // The FBO owns the background and the model as one composition. Chrome is always last.
            g.fillGradient(0, 0, host.width, host.height, 0xff11172b.toInt(), 0xff060914.toInt())
            g.flush()
            if (observing && !suspended) {
                tooltip = observation.draw(g, a, letters, pointerX, pointerY, partial, phase == "working", true) {
                    a.observationDock.smoke(g)
                }
            } else {
                if (suspended) text(label("paused"), a.panel, Role.BODY, M_MUTED, true)
                else observation.backdrop(a, partial)
                a.dock.smoke(g)
                val workspaceX = if (reportOpen) -1 else pointerX
                val workspaceY = if (reportOpen) -1 else pointerY
                if (!observing) tooltip = workspace.draw(g, a, letters, workspaceX, workspaceY, domain, snapshot,
                    actions.pending, actions.targetEnabled, actions.targetMode, actions.feedback, actions.stale,
                    actions.hasSwitch, actions.hasModes, actions.hasDirections)
            }
            a.bar.smoke(g)
            a.navigation.smoke(g)
            val titleEm = if (a.stacked) 10 else if (a.compact) 12 else 15
            val title = if (letters.width(font, identity, titleEm, Role.TITLE) <= a.header.width - 2) identity else compactIdentity
            val emblem = if (a.stacked) 13 else if (a.compact) 15 else 19
            val titleOffset = if (letters.width(font, title, titleEm, Role.TITLE) <= a.header.width - emblem - 4 &&
                TerminalIcons.drawIfPresent(g, "parts", a.header.x, a.header.y + (a.header.height - emblem) / 2,
                    emblem, if (tool == a.header) M_TITLE else M_ACCENT)) emblem + 3 else 0
            val titleSlot = a.header.copy(x = a.header.x + titleOffset, width = a.header.width - titleOffset)
            text(title, titleSlot, Role.TITLE, if (a.header.contains(x, y)) M_ACCENT else M_TITLE, em = titleEm)
            if (titleSlot.width - letters.width(font, title, titleEm, Role.TITLE) >= 20)
                keycap(displayShortcut, WorkbenchArea(a.header.right - 16, a.header.y + (a.header.height - 13) / 2, 13, 13))
            if (a.header.contains(x, y)) tooltip = Component.translatable(KEY + "glass_tip", identity)
            val pageSlot = a.pageTitle.inset(1)
            val pageEm = if (a.twoColumn) 10 else 12
            g.fill(pageSlot.x - 3, pageSlot.y + 3, pageSlot.x - 2, pageSlot.bottom - 3, M_LINE)
            text(caption(page, pageSlot, pageEm), pageSlot, Role.ACTION, M_ACCENT, true, pageEm)
            if (a.pageTitle.contains(x, y)) tooltip = labels[page]
            stateCell(0, structure, "chambers", if (structure == "unformed") M_WARN else M_TEXT)
            stateCell(1, setting, "binding", if (setting == "enabled") M_TITLE else M_TEXT)
            stateCell(2, operation, "order", when {
                actions.stale || operation == "waiting" -> M_WARN
                operation == "working" -> M_TITLE
                else -> M_TEXT
            })
            if (a.state.contains(x, y)) tooltip = status

            val pressed = input.pressed.takeIf { it in pages.indices && it == hot && MillenniumGlass.effectiveQuality > 0 } ?: -1
            motion.frame(a, page, pressed, MillenniumGlass.reduceMotion, System.nanoTime())
            val divider = (a.tabs[3].bottom + a.tabs[4].y) / 2
            g.fill(a.navigation.x + 8, divider, a.navigation.right - 8, divider + 1, M_LINE)
            motion.lens.lens(g, if (motion.pressIndex == page) motion.pressure else 0f)
            a.tabs.forEachIndexed { i, cell ->
                val on = i == page
                val down = input.pressed == i && hot == i
                if (!on && MillenniumGlass.effectiveQuality > 0 && motion.pressIndex == i && motion.pressure > 0f) {
                    val shift = 0.008f * motion.pressure
                    RoundedCorners.draw(g, cell.x + cell.width * shift, cell.y + cell.height * shift,
                        cell.width * (1f - 2 * shift), cell.height * (1f - 2 * shift), 8f, 1f, M_ACCENT, 0xff333956.toInt())
                } else if (!on && (down || hot == i)) cell.tab(g, hot == i, down, false)
                if (on) {
                    if (a.twoColumn) g.fill(cell.x + 9, cell.bottom - 4, cell.right - 9, cell.bottom - 3, M_ACCENT)
                    else g.fill(cell.x + 3, cell.y + 7, cell.x + 5, cell.bottom - 7, M_ACCENT)
                }
                val ink = if (on || hot == i) M_TITLE else if (motion.moving) M_TEXT else M_MUTED
                if (a.twoColumn) text(compactLabels[i], cell.inset(1), Role.ACTION, ink, true, 10)
                else {
                    TerminalIcons.drawIfPresent(g, icons[i], cell.x + 8, cell.y + (cell.height - 16) / 2, 16,
                        if (on) M_ACCENT else ink)
                    val slot = cell.copy(x = cell.x + 27, width = cell.width - 30)
                    text(caption(i, slot, 11), slot, Role.ACTION, ink, em = 11)
                }
                if (!input.optionsOpen && input.focused == i)
                    TerminalActionStyle.focus(g, cell.x, cell.y, cell.width, cell.height, 8f)
                if (hot == i) tooltip = if (observing && i == page) gesture
                    else Component.translatable(KEY + "nav_tip", labels[i], keys)
            }
            if (observing && observationOrigin != null) {
                val cell = a.returnOrigin
                button(cell, returnLabel, tool == cell)
                if (cell.contains(x, y)) tooltip = label("ops_return_tip")
            }
            val b = a.back
            button(b, labels[backIndex], input.pressed == backIndex && hot == backIndex)
            if (!input.optionsOpen && input.focused == backIndex) TerminalActionStyle.focus(g, b.x, b.y, b.width, b.height, 5f)
            if (hot == backIndex) tooltip = help

            run {
                val sky = a.sky
                val theme = MillenniumSky.theme()
                val active = if (suspended || observation.failed) 2 else MillenniumSky.effectiveTheme()
                val caption = when {
                    theme != active -> dark
                    letters.width(font, skies[active], 10, Role.BODY) <= sky.width - 24 -> skies[active]
                    else -> shortSkies[active]
                }
                val tipCell = sky.copy(x = sky.right - 16, y = sky.y + (sky.height - 13) / 2, width = 13, height = 13)
                sky.control(g, sky.contains(x, y), tool == sky)
                text(caption, sky.copy(x = sky.x + 6, width = (sky.width - 24).coerceAtLeast(1)),
                    Role.BODY, M_TITLE, em = 10)
                keycap(skyShortcut, tipCell)
                if (sky.contains(x, y) || announceSky) {
                    val key = if (theme == active) "sky_tip" else "sky_fallback"
                    val hint = Component.translatable(KEY + key, skies[theme], skies[MillenniumSky.nextTheme()])
                    if (sky.contains(x, y)) tooltip = hint
                    if (announceSky) {
                        client.narrator.sayNow(if (theme == active) skies[active] else hint)
                        announceSky = false
                    }
                }
            }
            if (!observing) {
                button(a.report, if (reportOpen) closeReport else reportTag, tool == a.report, reportOpen)
                if (a.report.contains(x, y)) tooltip = label(if (reportOpen) "report_close_tip" else "report_tip")
                if (reportOpen) readings.draw(g, a.workspace, letters, snapshot?.phase() ?: "unavailable",
                    pointerX, pointerY)?.let { tooltip = it }
            }
            if (input.optionsOpen) {
                tooltip = null
                val sheet = a.appearance
                sheet.glass(g, dense = true)
                val titleArea = WorkbenchArea(sheet.x + 9, sheet.y + 4, sheet.width - 18, 16)
                text(appearance, titleArea, Role.ACTION, M_TITLE, em = 11)
                val effective = Component.translatable(KEY + "glass_session", qualityNames[MillenniumGlass.effectiveQuality])
                text(effective, titleArea.copy(y = titleArea.bottom, height = 11), Role.LABEL, M_MUTED, em = 9)
                preferences.forEachIndexed { i, option ->
                    val box = sheet.optionAt(i)
                    val hover = box.contains(mx.toDouble(), my.toDouble())
                    val disabled = MillenniumGlass.locked(i)
                    box.control(g, hover && !disabled, input.optionPressed == i && !disabled, i == input.option)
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
            tooltip?.let { g.renderTooltip(font, it, mx, my) }
            g.flush()
        } finally {
            MillenniumGlass.clearScene()
            g.pose().popPose()
        }
    }
}
