package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea
import com.dishanhai.sh_better_ui.client.gui.scaled.NavigationRailState
import net.minecraft.network.chat.Component
import org.lwjgl.glfw.GLFW.*

// The sheet covers the rail while active. Even the smallest layout keeps it left of the toast lane.
internal val MillenniumLayout.appearance get() =
    WorkbenchArea(bar.x, navigation.y, minOf(200, bar.width), 138)

internal fun WorkbenchArea.optionAt(i: Int) = WorkbenchArea(x + 7, y + 35 + 25 * i, width - 14, 21)

/** Bind only the visible surfaces of the current layer. A press never retains a stale command. */
internal class MillenniumDock {
    private val visible = linkedMapOf<WorkbenchArea, MillenniumDockAction>()
    private var pressed: WorkbenchArea? = null
    private var pressX = 0.0
    private var pressY = 0.0
    private var intent: String? = null
    private var focus: String? = null
    private var pressOrigin: Pair<Int, String?>? = null
    val focusId get() = focus
    val captured get() = pressed != null
    val focused get() = focus != null

    fun begin() = visible.clear()
    fun bind(box: WorkbenchArea, target: MillenniumDockAction) {
        // A lifting button can move between press and release. Transfer only the same intent
        // while the pointer remains in it. Drag-out or a different command still cancels.
        if (intent == target.id && box.contains(pressX, pressY)) pressed = box
        visible[box] = target
    }
    fun finish(keepFocus: Boolean = false) {
        if (!keepFocus && focus != null && visible.values.none { it.id == focus }) blur()
        val target = pressed?.let { visible[it] }
        if (target?.id != intent || target?.run == null) intent = null
    }
    fun down(box: WorkbenchArea) = pressed == box && intent != null && intent == visible[box]?.id
    fun focused(box: WorkbenchArea) = focus != null && focus == visible[box]?.id
    fun blur() { focus = null }
    fun bookmark(rail: Int) = pressOrigin ?: (rail to focus)
    // A bookmark is only the previous action's identity. Its handler always comes from this frame.
    fun restore(id: String?) {
        cancel()
        focus = id
    }
    fun cancel() {
        pressOrigin = null
        pressed = null
        intent = null
        blur()
        begin()
    }

    fun press(x: Double, y: Double, rail: Int = -1): Boolean {
        val cell = visible.entries.firstOrNull { it.key.contains(x, y) }
        // The source focus belongs to the press, not to the later release frame.
        pressOrigin = if (cell?.value?.run != null) rail to focus else null
        blur()
        if (cell == null) return false
        pressed = cell.key
        pressX = x
        pressY = y
        intent = cell.value.takeIf { it.run != null }?.id
        return true
    }

    fun drag(x: Double, y: Double) {
        pressX = x
        pressY = y
        if (pressed?.contains(x, y) != true) intent = null
    }

    fun release(x: Double, y: Double) {
        val cell = pressed ?: return
        val target = if (down(cell) && cell.contains(x, y)) visible[cell] else null
        pressed = null
        intent = null
        try {
            if (target != null) {
                begin()
                target.run?.invoke()
            }
        } finally {
            pressOrigin = null
        }
    }

    fun step(reverse: Boolean): Component? {
        val items = visible.values.toList()
        val index = items.indexOfFirst { it.id == focus }
        val next = items.getOrNull(if (reverse) (if (index < 0) items.size else index) - 1 else index + 1)
        focus = next?.id
        return next?.let { it.reason ?: it.label }
    }

    fun activate() {
        val action = visible.values.firstOrNull { it.id == focus }?.run ?: return
        begin()
        action()
    }
}

/** The last rail item returns to the native container. Preserve the three original shortcuts. */
internal class MillenniumInput(private val choose: (Int) -> Unit) {
    private val rail = NavigationRailState(MillenniumOpsPage.entries.size + 1, 0) { true }
    private var keyboard = false
    val focused get() = if (keyboard) rail.focusedIndex() else -1
    val pressed get() = rail.pressedIndex()
    var captured = false
        private set
    var option = -1
        private set
    val optionsOpen get() = option >= 0
    var optionPressed: Int? = null
        private set

    fun toggleOptions() {
        optionPressed = null
        option = if (optionsOpen) -1 else 0
    }

    private fun optionHit(area: WorkbenchArea, x: Double, y: Double): Int? {
        if (!area.contains(x, y)) return -1
        return (0..3).firstOrNull { area.optionAt(it).contains(x, y) }
    }

    fun pressOption(area: WorkbenchArea, x: Double, y: Double) {
        optionPressed = optionHit(area, x, y)
        optionPressed?.takeIf { it >= 0 }?.let { option = it }
    }

    fun dragOption(area: WorkbenchArea, x: Double, y: Double) {
        if (optionPressed != optionHit(area, x, y)) optionPressed = null
    }

    fun releaseOption(area: WorkbenchArea, x: Double, y: Double) {
        val held = optionPressed ?: return
        optionPressed = null
        if (optionHit(area, x, y) != held) return
        if (held == -1 || held == 3) toggleOptions() else MillenniumGlass.change(held, true)
    }

    fun optionKey(key: Int, modifiers: Int): Boolean {
        if (key == GLFW_KEY_TAB && modifiers == GLFW_MOD_SHIFT) {
            option = (option + 3) % 4
            return true
        }
        if (modifiers != 0) return false
        when (key) {
            GLFW_KEY_UP -> option = (option + 3) % 4
            GLFW_KEY_TAB, GLFW_KEY_DOWN -> option = (option + 1) % 4
            GLFW_KEY_HOME -> option = 0
            GLFW_KEY_END -> option = 3
            GLFW_KEY_RIGHT, GLFW_KEY_LEFT -> if (option != 3) MillenniumGlass.change(option, key == GLFW_KEY_RIGHT)
            GLFW_KEY_SPACE, GLFW_KEY_ENTER, GLFW_KEY_KP_ENTER ->
                if (option == 3) toggleOptions() else MillenniumGlass.change(option, true)
            else -> return false
        }
        return true
    }

    fun sync(index: Int) {
        cancel()
        rail.select(index)
    }

    fun focusEdge(last: Boolean) {
        rail.focusEntered()
        rail.edge(last)
        keyboard = true
    }

    fun restore(index: Int) {
        if (!rail.isEnabled(index)) return
        focusEdge(false)
        repeat(index) { rail.move(1) }
    }

    fun cancel(keepOptions: Boolean = false) {
        rail.cancel()
        captured = false
        keyboard = false
        if (!keepOptions) option = -1
        optionPressed = null
    }

    fun press(index: Int): Boolean {
        if (captured) return true
        if (!rail.press(index)) return false
        keyboard = false
        captured = true
        return true
    }

    fun drag(index: Int): Boolean {
        if (!captured) return false
        // Keep this release on the rail even after crossing out of the original target.
        rail.drag(index)
        return true
    }

    fun release(index: Int): Boolean {
        if (!captured) return false
        captured = false
        if (rail.release(index)) choose(index)
        return true
    }

    fun key(key: Int, modifiers: Int): Boolean {
        if (captured) {
            if (key != GLFW_KEY_ESCAPE) return false
            cancel()
            return true
        }
        if (modifiers and (GLFW_MOD_CONTROL or GLFW_MOD_ALT or GLFW_MOD_SUPER) != 0) return false
        val reverse = modifiers and GLFW_MOD_SHIFT != 0
        if (reverse && key != GLFW_KEY_TAB) return false
        when (key) {
            GLFW_KEY_ENTER, GLFW_KEY_KP_ENTER, GLFW_KEY_SPACE -> {
                if (!keyboard) return false
                if (rail.activate()) choose(rail.selectedIndex())
                return true
            }
            in GLFW_KEY_1..GLFW_KEY_3 -> {
                keyboard = true
                val target = when (key) {
                    GLFW_KEY_1 -> MillenniumOpsPage.OVERVIEW
                    GLFW_KEY_2 -> MillenniumOpsPage.OBSERVATION
                    else -> MillenniumOpsPage.DIAGNOSTICS
                }.ordinal
                val changed = rail.select(target)
                rail.focusEntered()
                if (changed) choose(target)
                return true
            }
            GLFW_KEY_TAB, GLFW_KEY_UP, GLFW_KEY_DOWN, GLFW_KEY_HOME, GLFW_KEY_END -> {
                if (!keyboard) rail.focusEntered()
                when (key) {
                    GLFW_KEY_HOME, GLFW_KEY_END -> rail.edge(key == GLFW_KEY_END)
                    GLFW_KEY_UP -> rail.move(-1)
                    GLFW_KEY_DOWN -> rail.move(1)
                    else -> if (reverse || keyboard) rail.move(if (reverse) -1 else 1)
                }
                keyboard = true
                return true
            }
            else -> return false
        }
    }
}
