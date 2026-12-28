package com.dishanhai.gt_shanhai.client.gui.heliolift

import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftCanvas.Kind
import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftPlanGrid.Area
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.components.EditBox
import net.minecraft.network.chat.Component
import org.lwjgl.glfw.GLFW.*

internal fun planText(key: String, vararg args: Any) = label("industrial.$key", *args)

/** A modal page in the existing terminal. Drawing, focus, press/release and hit testing use the same cells. */
internal abstract class HelioliftPlanPanel(
    private val announce: () -> Unit,
    private val canActivate: () -> Boolean = { Minecraft.getInstance().let { it.isWindowActive && it.overlay == null } }
) {
    internal class Cell(
        val label: Component, val weight: Int = 1, val enabled: Boolean = true, val selected: Boolean = false,
        val primary: Boolean = false, val warning: Boolean = false, val hint: Component? = null,
        val confirmation: Boolean = false, val action: (() -> Unit)? = null
    )

    private data class Target(val area: Area, val cell: Cell) {
        fun matches(key: Key?) = key != null && key.area == area && key.name == cell.label.string
    }
    private data class Key(val area: Area, val name: String)
    private data class Down(val key: Key, val code: Int, val confirmation: Boolean)
    private lateinit var grid: HelioliftPlanGrid
    private lateinit var font: Font
    private val targets = mutableListOf<Target>()
    private val rows = mutableListOf<List<Cell>>()
    private class Diagram(val first: Int, val branches: HelioliftBranches)
    private val board = HelioliftTreeBoard()
    protected fun projection(group: Int, completed: Int) = board.sky(group, completed)
    private var sheet: HelioliftTreeSheet? = null
    private var diagram: Diagram? = null
    private var down: Down? = null
    private var focus: Key? = null
    private var offset = 0
    private var field: EditBox? = null
    private var title: Component = planText("title")
    private var needsNarration = true
    private var fieldRow = -1
    private var enter: (() -> Unit)? = null
    protected val value get() = this.field?.value.orEmpty()
    private val visibleField get() = this.field?.takeIf { fieldRow < 0 || fieldRow in offset until offset + grid.capacity }
    protected abstract fun back()
    protected abstract fun content(canvas: HelioliftCanvas)
    protected abstract fun beforeInput()
    protected abstract fun header(): List<Cell>
    protected abstract fun status(): Component

    fun resize(desk: HelioliftDesk, font: Font) {
        this.font = font
        grid = HelioliftPlanGrid(desk)
        board.resize(desk)
        sheet = null
        field?.width = grid.cell(0).w - desk.u(6)
        resetInput()
    }

    protected fun editText(prompt: Component, initial: String, limit: Int, numeric: Boolean, submit: () -> Unit) {
        field = EditBox(font, 0, 0, grid.cell(0).w - 6, 14, prompt).also {
            it.setMaxLength(limit)
            if (numeric) it.setFilter { text -> text.all { ch -> ch in '0'..'9' } }
            it.value = initial
            it.isFocused = true
            it.setHighlightPos(0)
        }
        enter = submit
    }

    protected fun retryInput() {
        resetInput()
        visibleField?.let {
            it.isFocused = true
            it.moveCursorToEnd()
            it.setHighlightPos(0)
        }
    }

    protected fun pageChanged() {
        field = null
        fieldRow = -1
        enter = null
        title = planText("title")
        diagram = null
        sheet = null
        rows.clear()
        offset = 0
        resetInput()
    }

    protected fun resetInput(keepFocus: Boolean = false) {
        board.cancel()
        down = null
        targets.clear()
        if (!keepFocus) focus = null
        needsNarration = true
    }

    /** A poll may temporarily disable an already focused confirmation. It cannot arm a new press. */
    protected fun register(area: Area, cell: Cell): Boolean {
        val target = Target(area, cell)
        val focused = (cell.enabled || cell.confirmation) && target.matches(focus)
        if (cell.enabled || focused) targets.add(target)
        return focused
    }

    protected fun row(vararg cells: Cell) {
        rows.add(cells.toList())
    }

    protected fun branches(model: HelioliftBranches) {
        diagram = Diagram(rows.size, model)
        repeat(6) { rows.add(emptyList()) }
    }

    protected fun treeSheet(value: HelioliftTreeSheet) {
        sheet = value
    }

    protected fun fieldRow() {
        fieldRow = rows.size
        rows.add(emptyList())
    }

    /** Wrap confirmation text into full, independently scrollable lines before exposing the commit button. */
    protected fun paragraph(c: HelioliftCanvas, text: Component, warning: Boolean = false) {
        val room = grid.cell(0).w - c.d.u(8)
        var rest = text.string.trim()
        while (rest.isNotEmpty()) {
            var end = rest.length
            if (c.width(plain(rest), c.d.rowSize) > room) {
                var lo = 1
                var hi = end
                while (lo < hi) {
                    val mid = (lo + hi + 1) / 2
                    if (c.width(plain(rest.take(mid)), c.d.rowSize) <= room) lo = mid else hi = mid - 1
                }
                end = rest.lastIndexOf(' ', lo).takeIf { it > lo / 2 } ?: lo
                if (end > 1 && rest[end - 1].isHighSurrogate()) end--
            }
            row(Cell(plain(rest.take(end)), warning = warning))
            rest = rest.substring(end).trimStart()
        }
    }

    fun narration(): Component {
        beforeInput()
        val spoken = title.copy().append(" · ").append(status())
        if (!::grid.isInitialized) return spoken
        val current = targets.firstOrNull { it.matches(focus) }?.cell
        sheet?.let { data ->
            val selected = data.branches.cells.getValue(data.branches.selected)
            spoken.append(" · ").append(data.limits).append(" · ").append(selected.hint ?: selected.label)
                .append(" · ").append(data.reason)
            data.charge?.let { spoken.append(" · ").append(it) }
            data.branches.routeHint?.let { spoken.append(" · ").append(it) }
        }
        visibleField?.takeIf { it.isFocused }?.let { return spoken.append(" · ").append(it.message).append(" ").append(value) }
        for (i in offset until minOf(rows.size, offset + grid.capacity))
            rows[i].filter { it.action == null }.forEach { spoken.append(" · ").append(it.label) }
        if (current != null) {
            spoken.append(" · ").append(current.label)
            current.hint?.let { spoken.append(" · ").append(it) }
        }
        return spoken
    }

    fun render(c: HelioliftCanvas, dt: Float) {
        beforeInput()
        targets.clear()
        rows.clear()
        fieldRow = -1
        diagram = null
        sheet = null
        content(c)
        offset = grid.offset(offset, rows.size)
        val controls = header()
        title = controls.firstOrNull { it.selected }?.label ?: planText("title")
        val bind: BranchTarget = { area, cell ->
            val focused = register(area, cell)
            HelioliftTouch(area.contains(c.mx.toDouble(), c.my.toDouble()), focused, focused && down?.key == focus)
        }
        val tree = sheet
        if (tree != null) board.draw(c, tree, controls, bind, { node ->
            val cell = tree.branches.cells.getValue(node)
            val target = board.reveal(node)
            tree.inspect(node)
            focus = Key(target, cell.label.string)
        }) { resetInput() }
        else renderRows(c, dt, controls, bind)
        if (focus != null && targets.none { it.matches(focus) }) focus = null
        c.hover?.let { c.g.renderTooltip(c.font, c.font.split(it, minOf(280, grid.width - 16)), c.mx, c.my) }
        if (needsNarration) {
            needsNarration = false
            announce()
        }
    }

    private fun renderRows(c: HelioliftCanvas, dt: Float, controls: List<Cell>, bind: BranchTarget) {
        c.pane(grid.x, grid.y, grid.width, grid.height)
        drawRow(c, 0, controls)
        drawRow(c, 1, listOf(Cell(status())))
        for (i in 0 until minOf(grid.capacity, rows.size - offset)) {
            val index = offset + i
            diagram?.let { if (index == maxOf(it.first, offset) && index < it.first + 6) drawBranches(c, it, bind) }
            if (index != fieldRow) drawRow(c, i + 2, rows[index])
            else field?.let {
                val area = grid.cell(i + 2)
                it.x = area.x + 3
                it.y = area.y + (area.h - it.height) / 2
                it.render(c.g, c.mx, c.my, dt)
            }
        }
        val end = minOf(offset + grid.capacity, rows.size)
        val page = if (rows.size > grid.capacity) plain("${offset + 1}–$end / ${rows.size}") else planText("keys")
        drawRow(c, grid.rows - 1, listOf(
            Cell(planText("before"), enabled = offset > 0) { move(-grid.capacity) },
            Cell(page, weight = 3),
            Cell(planText("after"), enabled = end < rows.size) { move(grid.capacity) }
        ))
    }

    private fun drawBranches(c: HelioliftCanvas, tree: Diagram, bind: BranchTarget) {
        val start = tree.first - offset + 2
        val top = grid.cell(start)
        val area = top.copy(h = grid.cell(start + 5).bottom - top.y)
        val first = grid.cell(2)
        val window = first.copy(h = grid.cell(1 + grid.capacity).bottom - first.y)
        val clip = area.clip(window) ?: return
        val chart = HelioliftBranchLayout.Chart(area, c.d, true, mini = true)
        HelioliftBranchChart.draw(c, chart, clip, tree.branches, bind, mini = true)
    }

    private fun drawRow(c: HelioliftCanvas, line: Int, cells: List<Cell>) {
        val count = cells.sumOf { it.weight }
        var index = 0
        for (cell in cells) {
            val area = grid.cell(line, index, count, cell.weight)
            index += cell.weight
            val (x, y, w, h) = area
            val over = area.contains(c.mx.toDouble(), c.my.toDouble())
            if (cell.action == null) {
                val size = c.d.rowSize
                c.text(cell.label, x + c.d.u(3), y + (h - c.d.u(size)) / 2 + 1,
                    w - c.d.u(6), size, if (cell.warning) c.palette.warning else c.palette.dim)
            } else {
                val focused = register(area, cell)
                val pressed = cell.enabled && focused && down?.key == focus
                c.control(x, y, w, h, if (cell.primary) Kind.PRIMARY else Kind.TIER,
                    null, cell.label, null, cell.enabled, cell.enabled && (over || focused), cell.selected, pressed, focused)
            }
            if (over && cell.hint != null) c.hover = cell.label.copy().append(" · ").append(cell.hint)
        }
    }

    /** Keep checking expiry and attachment, but do not start a read between confirmation press and release. */
    protected fun tickInput(active: Boolean): Boolean {
        if (!active) {
            down = null
            if (board.cancel()) resetInput()
        }
        field?.tick()
        return active && down?.confirmation != true
    }

    private fun move(by: Int) {
        val next = grid.offset(offset + by, rows.size)
        if (next == offset) return
        offset = next
        if (visibleField == null) field?.isFocused = false
        resetInput()
    }

    fun scroll(x: Double, y: Double, delta: Double): Boolean {
        beforeInput()
        if (sheet != null) {
            if (board.zoom(x, y, delta)) resetInput()
            return true
        }
        if (delta.isFinite() && delta != 0.0) move(if (delta > 0) -1 else 1)
        return true
    }

    private fun press(index: Int, code: Int) {
        down = null
        val target = targets.getOrNull(index) ?: run { focus = null; return }
        if (!target.cell.enabled) return
        field?.isFocused = false
        val key = Key(target.area, target.cell.label.string)
        focus = key
        down = Down(key, code, target.cell.confirmation)
    }

    private fun activate(code: Int, index: Int) {
        beforeInput()
        val initial = down ?: return
        if (initial.code != code) return
        down = null
        val target = targets.getOrNull(index) ?: return
        if (target.cell.enabled && target.matches(initial.key) && canActivate()) target.cell.action?.invoke()
    }

    fun click(x: Double, y: Double, button: Int): Boolean {
        beforeInput()
        down = null
        if (sheet != null && board.press(x, y, button, targets.none { it.area.contains(x, y) })) {
            focus = null
            return true
        }
        if (button != GLFW_MOUSE_BUTTON_LEFT) return true
        if (visibleField?.mouseClicked(x, y, button) == true) {
            focus = null
            return true
        }
        press(targets.indexOfFirst { it.area.contains(x, y) }, -1)
        return true
    }

    fun drag(x: Double, y: Double, button: Int, dx: Double, dy: Double): Boolean {
        beforeInput()
        if (sheet != null && board.drag(button, dx, dy)) {
            targets.clear()
            return true
        }
        if (down?.key?.area?.contains(x, y) == false) down = null
        visibleField?.mouseDragged(x, y, button, dx, dy)
        return true
    }

    fun release(x: Double, y: Double, button: Int): Boolean {
        if (sheet != null && board.release(button)) {
            resetInput()
            return true
        }
        if (button == GLFW_MOUSE_BUTTON_LEFT) activate(-1, targets.indexOfFirst { it.area.contains(x, y) })
        else beforeInput()
        visibleField?.mouseReleased(x, y, button)
        return true
    }

    fun typed(ch: Char, mods: Int): Boolean {
        beforeInput()
        visibleField?.charTyped(ch, mods)
        return true
    }

    fun keyDown(key: Int, scan: Int, mods: Int): Boolean {
        beforeInput()
        if (down?.code == key) return true
        down = null
        val box = visibleField
        val index = targets.indexOfFirst { it.matches(focus) }
        when {
            key == GLFW_KEY_ESCAPE -> if (board.cancel()) resetInput() else back()
            sheet != null && board.shortcut(key) -> resetInput()
            key == GLFW_KEY_TAB || box?.isFocused != true && key in GLFW_KEY_RIGHT..GLFW_KEY_UP -> {
                val step = if (mods and GLFW_MOD_SHIFT != 0 || key == GLFW_KEY_LEFT || key == GLFW_KEY_UP) -1 else 1
                val stops = targets.size + if (box != null) 1 else 0
                if (stops == 0) return true
                val current = if (box?.isFocused == true) targets.size else if (index == -1 && step < 0) 0 else index
                val next = Math.floorMod(current + step, stops)
                box?.isFocused = next == targets.size
                focus = targets.getOrNull(next)?.let { Key(it.area, it.cell.label.string) }
                needsNarration = true
            }
            key == GLFW_KEY_PAGE_DOWN || key == GLFW_KEY_PAGE_UP ->
                move(if (key == GLFW_KEY_PAGE_DOWN) grid.capacity else -grid.capacity)
            box?.isFocused == true && (key == GLFW_KEY_ENTER || key == GLFW_KEY_KP_ENTER) -> enter?.invoke()
            box?.isFocused == true -> box.keyPressed(key, scan, mods)
            key == GLFW_KEY_ENTER || key == GLFW_KEY_KP_ENTER || key == GLFW_KEY_SPACE -> press(index, key)
        }
        return true
    }

    fun keyUp(key: Int): Boolean {
        if (key >= 0) activate(key, targets.indexOfFirst { it.matches(focus) })
        return true
    }
}
