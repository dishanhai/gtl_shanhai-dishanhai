package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalIcons
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalTypography
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalTypography.Role
import com.dishanhai.gt_shanhai.client.renderer.preview.MillenniumObservationPass
import com.dishanhai.gt_shanhai.client.renderer.preview.MillenniumOptics
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumControllerMachine
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumGeometry as Geometry
import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.network.chat.Component
import org.lwjgl.glfw.GLFW.*
import org.joml.Matrix4f
import kotlin.math.sqrt
import kotlin.math.abs
import kotlin.math.roundToInt

private const val PREV = 0
private const val NEXT = 1
private const val OUT = 2
private const val IN = 3
private const val RESET = 4
private const val DETAILS = 5
private const val MODEL = 6
private const val TASK = 7
private const val OBJECTS = 0
private const val PARAMETERS = 1
private const val VIEW = 2
private const val PART = TASK + 3
// The depth pass and catalogue share the immutable geometry order. Store identity, not a row
// number or a translated label: each shell has a distinct design radius, independent of rotation.
private val partIds = Geometry.LAYERS.map { "shell:${it.radius}" } + listOf("cage", "core")
private val camera = PART + partIds.size
private const val HOME_YAW = .13f
private const val HOME_PITCH = .12f

/** Controls are local to this screen. A selected part is a design reference, not a machine state. */
internal class ObservationControls(
    private val invalidate: () -> Unit,
    private val pick: (Double, Double) -> Int,
) {
    private var body: MillenniumLayout? = null
    lateinit var model: WorkbenchArea
        private set
    lateinit var panel: WorkbenchArea
        private set
    lateinit var title: WorkbenchArea
        private set
    var buttons = emptyList<WorkbenchArea>()
        private set
    var tasks = emptyList<WorkbenchArea>()
        private set
    var parts = emptyList<WorkbenchArea>()
        private set
    var viewButtons = emptyList<WorkbenchArea>()
        private set
    lateinit var fields: WorkbenchArea
        private set
    private val slide = MillenniumMotion.Panel()
    private val taskMotion = MillenniumMotion()
    private val partMotion = MillenniumMotion()
    val taskFocus get() = taskMotion.lens
    val partFocus get() = partMotion.lens
    var visible: WorkbenchArea? = null
        private set
    var task = PARAMETERS
        private set
    var drawer = false
        private set
    var wide = false
        private set
    // Keep the render index used by the depth table and existing control probes derived from the ID.
    var selected = 0
        private set
    var selectedId = partIds.first()
        private set(value) {
            selected = partIds.indexOf(value)
            field = value
        }
    var picked = false
        private set
    var ready = false
        private set
    var yaw = HOME_YAW
        private set
    var pitch = HOME_PITCH
        private set
    var zoom = 1f
        private set
    var held = -1
        private set
    private var downX = 0.0
    private var downY = 0.0
    private var originYaw = 0f
    private var originPitch = 0f
    private var rotating = false

    fun arrange(layout: MillenniumLayout) {
        if (body === layout) return
        cancelGesture()
        visible = null
        body = layout
        wide = !layout.compact
        model = layout.content
        panel = layout.observationDetails
        val area = layout.tools
        val step = if (wide) 4 else 2
        val tool = if (wide) 28 else 24
        val name = if (wide) 88 else 62
        val reset = if (wide) 54 else 36
        val details = if (wide) 68 else 46
        val strip = tool * 4 + name + reset + details + step * 6
        val gap = minOf(if (wide) 12 else 8, (area.width - strip) / 2)
        val width = strip + 2 * gap
        val x = (model.x + (model.width - width) / 2).coerceIn(area.x, area.right - width)
        fun button(left: Int, w: Int = tool) = WorkbenchArea(left, area.y, w, area.height)
        title = button(x + tool + step, name)
        val next = button(title.right + step)
        val out = button(next.right + step + gap)
        val plus = button(out.right + step)
        val home = button(plus.right + step, reset)
        buttons = listOf(button(x), next, out, plus, home, button(home.right + step + gap, details))

        val content = panel.inset(if (panel.width < 100) 5 else 8)
        val tabsY = content.y + if (content.width < 100) 19 else 22
        val tabH = if (content.width < 100) 20 else 22
        val oldTasks = tasks
        val oldParts = parts
        tasks = List(3) { i ->
            val left = i * (content.width + 2) / 3
            val right = (i + 1) * (content.width + 2) / 3 - 2
            WorkbenchArea(content.x + left, tabsY, right - left, tabH)
        }
        val start = tabsY + tabH + 4
        fields = WorkbenchArea(content.x, start, content.width, content.bottom - start)
        val cols = if (fields.height >= 22 * partIds.size) 1 else 2
        val rows = (partIds.size + cols - 1) / cols
        val stride = minOf(32, fields.height / rows)
        val size = (fields.width + 2) / cols
        parts = List(partIds.size) { i ->
            WorkbenchArea(fields.x + i % cols * size, start + i / cols * stride, size - 2, stride - 2)
        }
        fun bounds(cells: List<WorkbenchArea>): WorkbenchArea {
            val first = cells.first()
            return first.copy(width = cells.last().right - first.x, height = cells.last().bottom - first.y)
        }
        if (taskMotion.ready) taskMotion.rebase(bounds(oldTasks), bounds(tasks))
        if (partMotion.ready) {
            // A column change changes neighbours. Snap to the same part rather than cross other rows.
            if ((oldParts[0].x == oldParts[1].x) != (cols == 1)) partMotion.reset()
            else partMotion.rebase(bounds(oldParts), bounds(parts))
        }
        val unit = minOf(36, (fields.width - 4) / 3)
        val h = minOf(25, fields.height / 3)
        viewButtons = List(3) { i ->
            val left = fields.x + i * (unit + 2)
            WorkbenchArea(left, fields.bottom - h, if (i == 2) fields.right - left else unit, h)
        }
    }

    // Hit testing uses the last drawn mask, not the destination of a partially open lens.
    fun frame(nowNanos: Long, reduced: Boolean) {
        val layout = body ?: return
        slide.frame(drawer, reduced, nowNanos)
        visible = slide.visible(panel, layout.detailsOnRight)
        if (visible != null) taskMotion.frame(tasks[task], reduced, nowNanos)
        else if (taskMotion.ready) taskMotion.reset()
        if (visible != null && task == OBJECTS) partMotion.frame(parts[selected], reduced, nowNanos)
        else if (partMotion.ready) partMotion.reset()
    }

    fun present(available: Boolean) {
        ready = available
        if (!ready) {
            picked = false
            if (held == MODEL || held in OUT..RESET || held >= camera) cancelGesture()
        }
    }

    fun cancelGesture() {
        if (held == MODEL && rotating) {
            yaw = originYaw
            pitch = originPitch
            invalidate()
        }
        held = -1
    }

    fun resize() {
        cancelGesture()
        ready = false
        visible = null
        body = null
    }

    fun leave() {
        resize()
        picked = false
        drawer = false
        slide.reset()
        taskMotion.reset()
        partMotion.reset()
    }

    fun enabled(action: Int): Boolean = when (action) {
        OUT -> ready && zoom > .75f
        IN -> ready && zoom < 4f
        RESET, MODEL -> ready
        in camera..camera + 2 -> enabled(OUT + action - camera)
        else -> true
    }

    fun detailArea(): WorkbenchArea = panel

    // Missing-preview text is foreground, not part of the projection. Reserve the full inspector
    // and the native toast lane even while the drawer is moving so a failure never slides under it.
    fun unavailableArea(layout: MillenniumLayout): WorkbenchArea {
        val left = if (layout.detailsOnRight) maxOf(model.x, layout.navigation.right) else panel.right
        val right = if (layout.detailsOnRight) minOf(panel.x, layout.bar.right) else model.right
        val top = if (layout.detailsOnRight) maxOf(model.y, layout.bar.bottom) else 160
        val bottom = minOf(model.bottom, layout.observationDock.y)
        return WorkbenchArea(left + 2, top + 1, right - left - 4, bottom - top - 2)
    }

    private fun hit(mx: Double, my: Double): Int {
        val layout = body ?: return -1
        val button = buttons.indexOfFirst { it.contains(mx, my) }
        if (button >= 0) return button
        if (layout.modelBlocked(mx, my)) return -1
        val clip = visible
        if (clip != null && clip.contains(mx, my)) {
            if (!drawer) return -1
            val tab = tasks.indexOfFirst { clip.contains(it) && it.contains(mx, my) }
            if (tab >= 0) return TASK + tab
            val cells = when (task) {
                OBJECTS -> parts
                VIEW -> viewButtons
                else -> return -1
            }
            val i = cells.indexOfFirst { clip.contains(it) && it.contains(mx, my) }
            return if (i < 0) -1 else (if (task == OBJECTS) PART else camera) + i
        }
        return if (model.contains(mx, my)) MODEL else -1
    }

    fun press(mx: Double, my: Double, button: Int): Boolean {
        if (button != GLFW_MOUSE_BUTTON_LEFT || held >= 0) return false
        val action = hit(mx, my)
        if (action < 0 || !enabled(action)) return false
        held = action
        downX = mx
        downY = my
        originYaw = yaw
        originPitch = pitch
        rotating = false
        return true
    }

    fun drag(mx: Double, my: Double, button: Int): Boolean {
        if (held < 0 || button != GLFW_MOUSE_BUTTON_LEFT) return false
        if (held != MODEL) return true
        val dx = (mx - downX).toFloat()
        val dy = (my - downY).toFloat()
        if (rotating || dx * dx + dy * dy >= 9f) {
            rotating = true
            yaw = originYaw + dx * .013f
            pitch = (originPitch + dy * .013f).coerceIn(-1.52f, 1.52f)
            invalidate()
        }
        return true
    }

    fun release(mx: Double, my: Double, button: Int): Boolean {
        if (!drag(mx, my, button)) return false
        val action = held
        held = -1
        if (hit(mx, my) == action && !rotating) {
            if (action != MODEL) apply(action) else {
                val hit = pick(mx, my)
                picked = hit in partIds.indices
                if (picked) selectedId = partIds[hit]
            }
        }
        return true
    }

    fun scroll(mx: Double, my: Double, delta: Double): Boolean =
        held < 0 && delta != 0.0 && hit(mx, my) == MODEL && apply(if (delta > 0) IN else OUT)

    fun key(key: Int): Boolean {
        if (body == null || held >= 0) return false
        return when (key) {
            GLFW_KEY_LEFT -> apply(PREV)
            GLFW_KEY_RIGHT -> apply(NEXT)
            GLFW_KEY_PAGE_UP -> apply(IN)
            GLFW_KEY_PAGE_DOWN -> apply(OUT)
            GLFW_KEY_R -> apply(RESET)
            GLFW_KEY_I -> apply(DETAILS)
            GLFW_KEY_LEFT_BRACKET -> drawer && apply(TASK + Math.floorMod(task - 1, tasks.size))
            GLFW_KEY_RIGHT_BRACKET -> drawer && apply(TASK + (task + 1) % tasks.size)
            GLFW_KEY_ESCAPE -> drawer && apply(DETAILS)
            else -> false
        }
    }

    fun selectPart(index: Int) {
        if (index !in partIds.indices) return
        selectedId = partIds[index]
        picked = false
        task = PARAMETERS
        drawer = true
    }

    private fun apply(action: Int): Boolean {
        if (!enabled(action)) return false
        when (action) {
            PREV, NEXT -> {
                selectedId = partIds[Math.floorMod(selected + if (action == NEXT) 1 else -1, partIds.size)]
                picked = false
            }
            DETAILS -> drawer = !drawer
            in TASK until PART -> task = action - TASK
            in PART until camera -> {
                selectedId = partIds[action - PART]
                picked = false
            }
            in camera..camera + 2 -> return apply(OUT + action - camera)
            else -> {
                if (action == RESET) {
                    yaw = HOME_YAW
                    pitch = HOME_PITCH
                    zoom = 1f
                } else zoom = (if (action == IN) zoom * 1.2f else zoom / 1.2f).coerceIn(.75f, 4f)
                invalidate()
            }
        }
        return true
    }
}

internal class MillenniumObservation(private val machine: MillenniumControllerMachine) {
    private val pass = MillenniumObservationPass(machine)
    private val controls = ObservationControls({ pass.invalidate() }) { x, y -> pass.pick(x, y) }
    private val markerProjection = Matrix4f()
    private val markerRadii = Geometry.LAYERS.map { it.radius } + listOf(Geometry.CAGE_RADIUS, Geometry.CORE_RADIUS)
    private val markerSites = listOf(1f to 0f, .866f to -.5f, .866f to .5f,
        .707f to -.707f, .707f to .707f, .5f to -.866f, .5f to .866f)
    private fun text(key: String, vararg args: Any): Component =
        Component.translatable("gt_shanhai.millennium.ui.observation.$key", *args)
    private val actions = listOf("previous", "next", "out", "in", "reset", "inspect", "close")
    private val labels = actions.map { text(it) }
    private val tips = actions.map { text("${it}_tip") }
    private val names = Geometry.LAYERS.indices.map { text("shell", it + 1) } + listOf(text("cage"), text("star"))
    private fun units(value: Float) = value.toString().removeSuffix(".0")
    private fun measurement(key: String, value: Any, unit: String) =
        text("field_" + key) to text("unit_" + unit, value)
    private val readings = Geometry.LAYERS.map { layer ->
        listOf(measurement("radius", units(layer.radius), "blocks"), measurement("panels", layer.panels.size, "panels"),
            measurement("period", abs(layer.period), "ticks"))
    } + listOf(
        listOf(measurement("radius", units(Geometry.CAGE_RADIUS), "blocks"), measurement("struts", Geometry.CAGE.size, "struts")),
        listOf(measurement("radius", units(Geometry.CORE_RADIUS), "blocks"),
            measurement("diameter", units(Geometry.CORE_RADIUS * 2), "blocks")),
    )
    private val catalog = text("catalog")
    private val picked = text("pick")
    private val tabs = listOf("objects", "parameters", "view")
    private val taskLabels = tabs.map { text(it) }
    private val taskTips = tabs.map { text("${it}_tip") }
    private val partLabels = Geometry.LAYERS.indices.map { text("short_shell", it + 1) } +
        listOf(text("short_cage"), text("star"))
    private val gestures = listOf(text("pick_help"), text("orbit_help"), text("zoom_help"))
    private val resetKey = text("reset_key")
    private var zoomPercent = 100
    private var zoomLabel = text("zoom", zoomPercent)
    private val inspectHint = text("check")
    val ready: Boolean get() = controls.ready
    private val waiting = text("sync")
    private val off = text("off")
    private val unformed = text("unformed")
    private val failedLabel = text("failed")
    private val retry = text("retry")

    fun draw(g: GuiGraphics, layout: MillenniumLayout, letters: TerminalTypography,
             mx: Int, my: Int, partial: Float, working: Boolean, interactive: Boolean, dock: () -> Unit): Component? {
        val font = Minecraft.getInstance().font
        var tooltip: Component? = null
        fun label(source: Component, x: Int, y: Int, width: Int, color: Int, role: Role = Role.BODY,
                  em: Int = 10, center: Boolean = false) {
            val dx = if (center) (width - letters.width(font, source, em, role)).coerceAtLeast(0) / 2 else 0
            if (letters.draw(g, font, source, x + dx, y, width - dx, em, color, role)
                && mx in x until x + width && my in y until y + em + 2) tooltip = source
        }
        val c = controls
        c.arrange(layout)
        val scene = c.model
        // Selection belongs to the HUD. The shader, pose, and model materials keep their baseline draw.
        c.present(pass.present(scene, c.yaw, c.pitch, c.zoom, partial, working, -1))
        pass.withScene(MillenniumGlass::scene)
        if (!c.ready) {
            val status = when {
                pass.failed -> failedLabel
                machine.isInValid || machine.level == null || machine.level !== Minecraft.getInstance().level -> waiting
                !machine.isFormed -> unformed
                !machine.isShowEnabled -> off
                else -> waiting
            }
            val safe = c.unavailableArea(layout)
            val hint = if (pass.failed) retry else if (status === unformed) inspectHint else null
            var size = 13
            while (size > 9 && letters.width(font, status, size, Role.TITLE) > safe.width) size--
            val gap = if (safe.height < 32) 2 else 6
            val height = size + if (hint == null) 0 else gap + 9
            val y = safe.y + (safe.height - height) / 2
            label(status, safe.x, y, safe.width, M_TITLE, Role.TITLE, size, true)
            if (hint != null) label(hint, safe.x, y + size + gap, safe.width,
                if (pass.failed) M_MUTED else M_ACCENT, Role.LABEL, 9, true)
        }
        if (!interactive) return tooltip
        c.frame(System.nanoTime(), MillenniumGlass.reduceMotion)
        if (c.ready) drawMarker(g, layout, c)
        dock()
        // One inset for part selection and one for the lens, rather than six competing cards.
        fun strip(first: Int, last: Int) {
            val start = c.buttons[first]
            val end = c.buttons[last].right
            start.copy(width = end - start.x).plate(g, 0x98141a2b.toInt())
            g.fill(start.x + 5, start.y, end - 5, start.y + 1, 0x38cbd7ff)
        }
        strip(PREV, NEXT)
        strip(OUT, RESET)
        val name = names[c.selected]
        val title = c.title
        val inset = if (c.picked) 5 else 0
        val em = if (c.wide) Role.ACTION.em(g.guiWidth(), g.guiHeight(), 14) else 11
        label(name, title.x + inset, title.y + (title.height - em) / 2, title.width - inset * 2,
            M_TITLE, Role.ACTION, em, true)
        val source = if (c.picked) picked else catalog
        if (tooltip == null && title.contains(mx.toDouble(), my.toDouble())) tooltip = source
        if (c.picked) {
            val slack = (title.width - letters.width(font, name, em, Role.ACTION)) / 2
            val l = title.x + maxOf(0, slack - 7)
            val r = title.right - maxOf(0, slack - 7)
            g.fill(l, title.y + 4, l + 1, title.y + 10, M_ACCENT)
            g.fill(l, title.y + 4, l + 5, title.y + 5, M_ACCENT)
            g.fill(r - 1, title.bottom - 10, r, title.bottom - 4, M_ACCENT)
            g.fill(r - 5, title.bottom - 5, r, title.bottom - 4, M_ACCENT)
        }
        for (index in c.buttons.indices) {
            val box = c.buttons[index]
            val id = if (index == DETAILS && c.drawer) labels.lastIndex else index
            val hot = box.contains(mx.toDouble(), my.toDouble())
            val down = c.held == index && hot
            val enabled = c.enabled(index)
            val accent = index == DETAILS
            when {
                accent -> box.control(g, hot, down, c.drawer)
                down -> box.plate(g, M_ACCENT)
                hot && enabled -> box.plate(g, M_LINE)
            }
            val ink = when {
                accent -> M_ACCENT
                down -> M_SURFACE
                !enabled -> 0xff747d96.toInt()
                else -> M_TITLE
            }
            val x = box.x + box.width / 2
            val y = box.y + box.height / 2
            if (index == OUT || index == IN) {
                val size = if (c.wide) 5 else 4
                g.fill(x - size, y - 1, x + size, y + 1, ink)
                if (index == IN) g.fill(x - 1, y - size, x + 1, y + size, ink)
            } else if (index > NEXT || !arrow(g, x, y, index == NEXT, ink)) {
                val size = if (c.wide) em else 10
                label(labels[id], box.x + 2, y - size / 2, box.width - 4, ink, Role.ACTION, size, true)
            }
            if (hot) tooltip = tips[id]
        }
        val clip = c.visible
        if (clip != null) {
            g.enableScissor(clip.x, clip.y, clip.right, clip.bottom)
            try {
                val hint = inspector(g, letters, clip, mx, my)
                if (clip.contains(mx.toDouble(), my.toDouble())) tooltip = if (c.drawer) hint else null
            } finally {
                g.disableScissor()
            }
        }
        return tooltip
    }

    /** The scissor and hit testing share a single sampled reveal. No animation moves the text or camera. */
    private fun inspector(g: GuiGraphics, letters: TerminalTypography, clip: WorkbenchArea, mx: Int, my: Int): Component? {
        val c = controls
        val body = c.fields
        val font = Minecraft.getInstance().font
        var hint: Component? = null
        fun hot(cell: WorkbenchArea) = c.drawer && clip.contains(cell) && cell.contains(mx.toDouble(), my.toDouble())
        fun label(value: Component, x: Int, y: Int, w: Int, size: Int, ink: Int, role: Role = Role.BODY) {
            if (letters.draw(g, font, value, x, y, w, size, ink, role) &&
                mx in x until x + w && my in y until y + size + 2) hint = value
        }
        fun centered(cell: WorkbenchArea, value: Component, ink: Int) {
            val em = if (cell.width < 40) 9 else 10
            val offset = maxOf(0, (cell.width - letters.width(font, value, em, Role.ACTION)) / 2)
            label(value, cell.x + offset, cell.y + (cell.height - em) / 2,
                cell.width - offset, em, ink, Role.ACTION)
        }
        c.panel.glass(g, dense = true)
        val name = names[c.selected]
        val source = if (c.picked) picked else catalog
        val headY = c.panel.y + body.x - c.panel.x + 2
        val titleEm = if (body.width < 100) 12 else 14
        val sourceWidth = letters.width(font, source, 9, Role.LABEL)
        label(name, body.x, headY, body.width, titleEm, M_TITLE, Role.TITLE)
        if (letters.width(font, name, titleEm, Role.TITLE) + sourceWidth + 6 <= body.width)
            label(source, body.right - sourceWidth, headY + 2, sourceWidth, 9, M_ACCENT, Role.LABEL)
        if (my < c.tasks.first().y) hint = source

        c.taskFocus.lens(g)
        for ((i, cell) in c.tasks.withIndex()) {
            val hover = hot(cell)
            cell.tab(g, hover, hover && c.held == TASK + i, i == c.task)
            centered(cell, taskLabels[i], if (i == c.task || hover) M_TITLE else M_MUTED)
            if (hover) hint = taskTips[i]
        }
        when (c.task) {
            OBJECTS -> {
                c.partFocus.lens(g)
                for ((i, cell) in c.parts.withIndex()) {
                    val hover = hot(cell)
                    val active = i == c.selected
                    if (hover && !active) cell.plate(g, if (c.held == PART + i) M_LINE else M_SURFACE)
                    if (active) g.fill(cell.x, cell.y + 4, cell.x + 2, cell.bottom - 4, M_ACCENT)
                    val radius = readings[i].first().second
                    val rw = letters.width(font, radius, 10, Role.BODY)
                    val nw = letters.width(font, names[i], 10, Role.BODY)
                    val y = cell.y + (cell.height - 10) / 2
                    val ink = if (active || hover) M_TITLE else M_MUTED
                    if (nw + rw + 16 <= cell.width) {
                        label(names[i], cell.x + 6, y, nw, 10, ink)
                        label(radius, cell.right - rw - 5, y, rw, 10, ink)
                    } else centered(cell, if (nw + 6 <= cell.width) names[i] else partLabels[i], ink)
                    if (hover) hint = names[i]
                }
            }
            PARAMETERS -> {
                val rows = readings[c.selected]
                val stride = body.height / rows.size
                val large = stride >= 40
                val em = if (large) 14 else 10
                for ((i, row) in rows.withIndex()) {
                    val (caption, value) = row
                    val top = body.y + i * stride
                    val width = letters.width(font, value, em, Role.BODY)
                    val stack = large || letters.width(font, caption, 10, Role.BODY) + width + 5 > body.width
                    val y = top + (stride - em - if (stack) 12 else 0) / 2
                    if (i > 0) g.fill(body.x, top, body.right, top + 1, M_LINE)
                    label(caption, body.x, y, body.width, 10, M_MUTED)
                    if (stack) label(value, body.x, y + 12, body.width, em, M_TITLE)
                    else label(value, body.right - width, y, width, em, M_TITLE)
                }
            }
            VIEW -> {
                val pct = (c.zoom * 100).roundToInt()
                if (pct != zoomPercent) {
                    zoomPercent = pct
                    zoomLabel = text("zoom", pct)
                }
                val step = (c.viewButtons.first().y - body.y) / (gestures.size + 1)
                val top = body.y + (step - 10) / 2
                label(zoomLabel, body.x, top, body.width, 10, M_TITLE, Role.ACTION)
                for ((i, gesture) in gestures.withIndex())
                    label(gesture, body.x, top + step * (i + 1), body.width, 10, M_MUTED)
                for ((i, cell) in c.viewButtons.withIndex()) {
                    val hover = hot(cell)
                    val enabled = c.enabled(OUT + i)
                    cell.control(g, enabled && hover, enabled && hover && c.held == camera + i)
                    val caption = labels[OUT + i]
                    val short = OUT + i == RESET && letters.width(font, caption, 10, Role.ACTION) > cell.width - 2
                    centered(cell, if (short) resetKey else caption, if (enabled) M_TITLE else M_MUTED)
                    if (hover) hint = tips[OUT + i]
                }
            }
        }
        return hint
    }

    // Bracket the selected component's geometric envelope, not a fixed screen-centre ring.
    // Let the foreground cover a bracket in place: relocating it during a reveal would move pixels
    // outside the changing mask. The underlying scene texture never contains any of these HUD marks.
    private fun drawMarker(g: GuiGraphics, layout: MillenniumLayout, c: ObservationControls) {
        val area = c.model
        val radius = markerRadii[c.selected]
        val distance = MillenniumOptics.DISTANCE
        MillenniumOptics.project(markerProjection, area.width.toFloat() / area.height, c.zoom)
        val extent = (.5f * area.width * markerProjection.m00() * radius /
            sqrt(distance * distance - radius * radius)).roundToInt()
        val x = area.x + area.width / 2
        val y = area.y + area.height / 2
        val length = if (extent < 18) 3 else 5
        val height = if (extent < 18) 3 else 5
        val shade = if (c.picked) M_TITLE else M_ACCENT
        for (side in -1..1 step 2) for ((across, down) in markerSites) {
            val edge = x + side * ((extent + 2) * across).roundToInt()
            val atY = y + ((extent + 2) * down).roundToInt()
            val bracket = WorkbenchArea(if (side < 0) edge - length else edge, atY - height, length + 1, 2 * height + 1)
            if (!area.contains(bracket) ||
                layout.modelBlocked(bracket.x.toDouble(), bracket.y.toDouble()) ||
                layout.modelBlocked((bracket.right - 1).toDouble(), (bracket.bottom - 1).toDouble())) continue
            g.fill(edge, bracket.y, edge + 1, bracket.bottom, shade)
            g.fill(bracket.x, bracket.y, bracket.right, bracket.y + 1, shade)
            g.fill(bracket.x, bracket.bottom - 1, bracket.right, bracket.bottom, shade)
            break
        }
    }

    private fun arrow(g: GuiGraphics, x: Int, y: Int, forward: Boolean, ink: Int): Boolean {
        val r = if (controls.wide) 8 else 6
        if (!forward) return TerminalIcons.drawIfPresent(g, "back", x - r, y - r, 2 * r, ink)
        val pose = g.pose()
        pose.pushPose()
        return try {
            pose.scale(-1f, 1f, 1f)
            TerminalIcons.drawIfPresent(g, "back", -x - r, y - r, 2 * r, ink)
        } finally {
            pose.popPose()
        }
    }

    // Data workspaces keep the same sky viewport and clock without drawing a large model behind their tables.
    fun backdrop(layout: MillenniumLayout, partial: Float) {
        pass.present(layout.content, controls.yaw, controls.pitch, controls.zoom, partial, false, -1, showModel = false)
        pass.withScene(MillenniumGlass::scene)
    }

    fun selectPart(layout: MillenniumLayout, index: Int) {
        controls.arrange(layout)
        controls.selectPart(index)
    }

    fun press(mx: Double, my: Double, button: Int) = controls.press(mx, my, button)
    fun drag(mx: Double, my: Double, button: Int) = controls.drag(mx, my, button)
    fun release(mx: Double, my: Double, button: Int) = controls.release(mx, my, button)
    fun scroll(mx: Double, my: Double, delta: Double) = controls.scroll(mx, my, delta)
    fun key(key: Int) = controls.key(key)
    fun cancelGesture() = controls.cancelGesture()
    val failed get() = pass.failed
    fun switchPage() {
        controls.resize()
        // A failed target gets one fresh attempt per explicit page change, never one per frame.
        if (pass.failed) pass.close()
    }

    fun resize() {
        controls.resize()
        pass.close()
    }

    fun onLeave() {
        controls.leave()
        pass.close()
    }
}
