package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea
import com.dishanhai.sh_better_ui.client.gui.scaled.NavigationRailState
import net.minecraft.network.chat.Component
import org.lwjgl.glfw.GLFW.*

// Follow the header gear, including when a notification shifts the tool strip left.
internal val MillenniumLayout.appearance get() =
    WorkbenchArea(maxOf(bar.x, bar.right - 200), navigation.y, minOf(200, bar.width), 122)

internal fun WorkbenchArea.optionAt(i: Int) = WorkbenchArea(x + 7, y + 32 + 22 * i, width - 14, 20)

/** Bind only the visible surfaces of the current layer. A press never retains a stale command. */
internal class MillenniumDock {
    private val visible = linkedMapOf<WorkbenchArea, MillenniumDockAction>()
    private val keyboardOnly = mutableSetOf<WorkbenchArea>()
    private var pressed: WorkbenchArea? = null
    private var pressX = 0.0
    private var pressY = 0.0
    private var intent: String? = null
    private var focus: String? = null
    private var pressOrigin: Pair<Int, String?>? = null
    val focusId get() = focus
    val captured get() = pressed != null
    val focused get() = focus != null

    fun begin() {
        visible.clear()
        keyboardOnly.clear()
    }
    fun bind(box: WorkbenchArea, target: MillenniumDockAction, pointer: Boolean = true) {
        // A lifting button can move between press and release. Transfer only the same intent
        // while the pointer remains in it. Drag-out or a different command still cancels.
        if (pointer) {
            keyboardOnly.remove(box)
            if (intent == target.id && box.contains(pressX, pressY)) pressed = box
        } else keyboardOnly.add(box)
        visible[box] = target
    }
    /** True exactly once if a live press loses its target, not on ordinary drag-out or release. */
    fun finish(keepFocus: Boolean = false): Boolean {
        if (!keepFocus && focus != null && visible.values.none { it.id == focus }) blur()
        val held = intent ?: return false
        val target = pressed?.let { visible[it] }
        if (target?.id == held && target.run != null && pressed !in keyboardOnly) return false
        intent = null
        return true
    }
    fun down(box: WorkbenchArea) = box !in keyboardOnly && pressed == box && intent != null && intent == visible[box]?.id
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
        val cell = visible.entries.firstOrNull { it.key !in keyboardOnly && it.key.contains(x, y) }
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
        // Drawing order follows compositing; keyboard order follows the visible rows.
        val items = visible.keys.sortedWith(compareBy({ it.y }, { it.x })).map { visible.getValue(it) }
        val index = items.indexOfFirst { it.id == focus }
        val next = items.getOrNull(if (reverse) (if (index < 0) items.size else index) - 1 else index + 1)
        focus = next?.id
        return next?.let { it.reason ?: it.description ?: it.label }
    }

    fun activate() {
        val action = visible.values.firstOrNull { it.id == focus }?.run ?: return
        begin()
        action()
    }
}

/** Keep semantic destinations distinct when a task link opens another context on the same page. */
internal class MillenniumRouteHistory<T> {
    class Entry<T>(val page: Int, val state: T)
    private val entries = mutableListOf<Entry<T>>()
    val previous get() = entries.lastOrNull()

    fun visit(from: Int, to: Int, contextual: Boolean, save: () -> T): T? {
        val diagnosis = MillenniumOpsPage.DIAGNOSTICS.ordinal
        val structure = MillenniumOpsPage.STRUCTURE.ordinal
        val checkPair = from == diagnosis && to == structure || from == structure && to == diagnosis
        val prior = if (contextual && !checkPair) -1 else entries.indexOfLast { it.page == to }
        if (prior >= 0) {
            val state = entries[prior].state
            entries.subList(prior, entries.size).clear()
            return state
        }
        // Preserve nested task links without growing indefinitely if someone keeps cycling.
        if (entries.size >= 2 * MillenniumOpsPage.entries.size) entries.removeAt(0)
        entries.add(Entry(from, save()))
        return null
    }

    fun back() = entries.removeLastOrNull()
}

/** Only drawn working destinations are focusable. Observation retains its explicit shortcut. */
internal class MillenniumInput(private val choose: (Int) -> Unit) {
    private val railCount = MillenniumOpsPage.OBSERVATION.ordinal
    private val rail = NavigationRailState(railCount, 0) { true }
    // A key that starts during an unpainted frame, resize, modal or pointer capture is spent.
    // Never transfer a repeat into a newly live machine action; only its own release re-arms it.
    private val activation = mutableSetOf<Int>()
    fun firstPress(key: Int, opening: Boolean = false): Boolean {
        // Swallow repeats from the intro one key at a time. Holding a movement key
        // must not prevent a different key from skipping the intro or closing the menu.
        return if (opening || key == GLFW_KEY_SPACE || key == GLFW_KEY_ENTER || key == GLFW_KEY_KP_ENTER)
            activation.add(key)
        else key !in activation
    }
    fun keyUp(key: Int) { activation.remove(key) }
    fun resume(down: (Int) -> Boolean) {
        activation.removeIf { it !in GLFW_KEY_SPACE..GLFW_KEY_LAST || !down(it) }
        for (key in intArrayOf(GLFW_KEY_SPACE, GLFW_KEY_ENTER, GLFW_KEY_KP_ENTER))
            if (down(key)) activation.add(key)
    }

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
        if (index in 0 until railCount) rail.select(index)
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

    fun key(key: Int, modifiers: Int, painted: Array<WorkbenchArea>? = null): Boolean {
        if (captured) {
            if (key != GLFW_KEY_ESCAPE) return false
            cancel()
            return true
        }
        if (modifiers and (GLFW_MOD_CONTROL or GLFW_MOD_ALT or GLFW_MOD_SUPER) != 0) return false
        val reverse = modifiers and GLFW_MOD_SHIFT != 0
        if (reverse && key != GLFW_KEY_TAB) return false
        if (painted != null && keyboard && key in GLFW_KEY_RIGHT..GLFW_KEY_UP) {
            val current = rail.focusedIndex()
            if (current in painted.indices) restore(millenniumRailStep(painted, current, key))
            // At an edge, the focused rail still owns the arrow; never pass it into work or view.
            return true
        }
        when (key) {
            GLFW_KEY_ENTER, GLFW_KEY_KP_ENTER, GLFW_KEY_SPACE -> {
                if (!keyboard) return false
                if (rail.activate()) choose(rail.selectedIndex())
                return true
            }
            in GLFW_KEY_1..GLFW_KEY_3 -> {
                if (key == GLFW_KEY_2) {
                    cancel()
                    choose(MillenniumOpsPage.OBSERVATION.ordinal)
                    return true
                }
                keyboard = true
                val target = (if (key == GLFW_KEY_1) MillenniumOpsPage.OVERVIEW else MillenniumOpsPage.DIAGNOSTICS).ordinal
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

internal fun millenniumRailStep(tiles: Array<WorkbenchArea>, index: Int, key: Int): Int {
    val current = tiles.getOrNull(index) ?: return index
    return tiles.indices.asSequence().filter { i ->
        val next = tiles[i]
        when (key) {
            GLFW_KEY_LEFT -> next.y == current.y && next.x < current.x
            GLFW_KEY_RIGHT -> next.y == current.y && next.x > current.x
            GLFW_KEY_UP -> next.x == current.x && next.y < current.y
            GLFW_KEY_DOWN -> next.x == current.x && next.y > current.y
            else -> false
        }
    }.minByOrNull { i ->
        kotlin.math.abs(tiles[i].x - current.x) + kotlin.math.abs(tiles[i].y - current.y)
    } ?: index
}
