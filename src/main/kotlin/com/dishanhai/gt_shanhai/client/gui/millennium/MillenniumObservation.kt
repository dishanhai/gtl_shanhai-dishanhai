package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalIcons
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalTypography
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalTypography.Role
import com.dishanhai.gt_shanhai.client.renderer.preview.MillenniumObservationPass
import com.dishanhai.gt_shanhai.client.renderer.preview.MillenniumOptics
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumControllerMachine
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumGeometry as Geometry
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTelemetry.Snapshot
import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea
import com.dishanhai.sh_better_ui.client.gui.scaled.InterruptibleAnimation
import com.dishanhai.sh_better_ui.client.gui.scaled.InterruptibleAnimation.BlendCurve.SMOOTHSTEP
import com.dishanhai.sh_better_ui.client.gui.scaled.Spring
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.network.chat.Component
import org.lwjgl.glfw.GLFW.*
import org.joml.Matrix4f
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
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
private val touchIds = List(camera + 3) { it.toString() }
private const val HOME_YAW = .13f
private const val HOME_PITCH = .12f

internal data class MillenniumCameraPose(val yaw: Float, val pitch: Float, val zoom: Float)

internal fun MillenniumOpsPage.framing(): MillenniumCameraPose = when (this) {
    MillenniumOpsPage.OVERVIEW -> MillenniumCameraPose(HOME_YAW, HOME_PITCH, 1f)
    // Three angles through the real opening, rather than an x-ray or a hidden layer.
    MillenniumOpsPage.JOB -> MillenniumCameraPose(.02f, -.16f, 1.29f)
    MillenniumOpsPage.RESOURCES -> MillenniumCameraPose(-.13f, .16f, 1.23f)
    MillenniumOpsPage.DIAGNOSTICS -> MillenniumCameraPose(.17f, -.14f, 1.13f)
    MillenniumOpsPage.STRUCTURE -> MillenniumCameraPose(.89f, -.20f, .94f)
    // The fixed sockets are on local +X. Installation heading cancels in the model/view pair.
    MillenniumOpsPage.IO -> MillenniumCameraPose(-1.26f, .22f, 1.05f)
    MillenniumOpsPage.CONTROL -> MillenniumCameraPose(-1.75f, .42f, 1.14f)
    MillenniumOpsPage.OBSERVATION -> MillenniumCameraPose(.02f, .10f, 1.12f)
}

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
    val taskMotion = MillenniumMotion()
    val partMotion = MillenniumMotion()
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
    // resize() only retires the old depth buffer. The next draw must already carry the real pick.
    val pickedLayer get() = if (picked) selected else -1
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

    // Targets stay exact for repeated input. Project, label and pick the *displayed* pose.
    private val lens = InterruptibleAnimation(Spring.STAGGER)
    private val home = InterruptibleAnimation(Spring.PANEL, 1f)
    private var fromYaw = HOME_YAW
    private var fromPitch = HOME_PITCH
    private var returnArc = 0f
    private var framingPage: MillenniumOpsPage? = null
    private var userPose: MillenniumCameraPose? = null
    private var followingFraming = false
    var shownYaw = HOME_YAW
        private set
    var shownPitch = HOME_PITCH
        private set
    var shownZoom = 1f
        private set
    private var last = Long.MIN_VALUE
    private var clock = 0L
    private var cameraClock = 0L
    private var lockedAt = -1000L
    private var turnedAt = -1000L
    private var tappedAt = -1000L
    private var tapped = -1
    private val touch = MillenniumMotion.Touch()
    val wave get() = if (picked) ((clock - lockedAt) / 680f).coerceAtMost(1f) else 1f
    var glint = 0f
        private set
    private fun tap(action: Int) {
        tapped = action
        tappedAt = clock
    }

    fun light(action: Int, hot: Boolean) =
        maxOf(touch.value(touchIds[action], hot, hot && held == action), response(action) * 1.7f)

    val focus: Float get() = when {
        tapped == MODEL && picked -> 1f - wave
        tapped == PREV || tapped == NEXT || tapped in PART until camera -> response(tapped)
        else -> 0f
    }

    private fun response(action: Int): Float {
        if (tapped != action) return 0f
        val t = ((clock - tappedAt) / 300f).coerceAtMost(1f)
        return (1f - t) * (1f - t)
    }

    fun pause() {
        cancelGesture()
        last = Long.MIN_VALUE
    }

    // Sample once, before the shared scene pass, never once per widget or per page.
    fun cameraFrame(nowNanos: Long, reduced: Boolean, page: MillenniumOpsPage? = null) {
        val now = nowNanos / 1_000_000L
        val delta = if (last == Long.MIN_VALUE) 0L else (now - last).coerceIn(0L, 100L)
        clock += delta
        // Don't let the lens slide out from under a pending click. A drag takes ownership
        // at the press pose and release resumes any unfinished zoom without catching up.
        if (held != MODEL) cameraClock += delta
        last = now
        if (page != null && page != framingPage) {
            val first = framingPage == null
            framingPage = page
            val target = (if (page == MillenniumOpsPage.OBSERVATION) userPose else null) ?: page.framing()
            followingFraming = !first && !reduced
            aim(target, if (followingFraming) 298L + (abs(shortArc(target.yaw)) * 47f).toLong() else 0L)
        }
        if (reduced) {
            lens.finish()
            home.finish()
            lockedAt = -1000L
            turnedAt = -1000L
            tapped = -1
        }
        val t = if (home.running()) home.sample(cameraClock) else 1f
        shownYaw = if (home.running()) fromYaw + returnArc * t else yaw
        shownPitch = if (home.running()) fromPitch + (pitch - fromPitch) * t else pitch
        if (lens.running()) lens.sample(cameraClock)
        shownZoom = if (lens.running()) exp(lens.value()).coerceIn(.75f, 4f) else zoom
        if (!home.running() && !lens.running()) followingFraming = false
        val turn = ((clock - turnedAt - 70) / 250f).coerceIn(0f, 1f)
        val afterglow = 1f - turn * turn * (3f - 2f * turn)
        glint = if (reduced) 0f else maxOf(afterglow, 4f * t * (1f - t),
            (abs(lens.velocity()) * .60f).coerceAtMost(1f), if (held == MODEL) .37f else 0f)
    }

    private fun shortArc(target: Float) =
        Math.IEEEremainder((target - shownYaw).toDouble(), Math.TAU).toFloat()

    /** Shared route/reset tracks. Retarget from the last rendered triple, never an unseen pose. */
    private fun aim(target: MillenniumCameraPose, duration: Long) {
        fromYaw = shownYaw
        fromPitch = shownPitch
        returnArc = shortArc(target.yaw)
        yaw = target.yaw
        pitch = target.pitch
        zoom = target.zoom
        home.snapTo(1f)
        lens.snapTo(ln(shownZoom))
        if (duration > 0L) {
            if (returnArc != 0f || fromPitch != pitch) {
                home.snapTo(0f)
                home.blendTo(1f, cameraClock, 0, duration, SMOOTHSTEP)
            }
            if (shownZoom != zoom) lens.blendTo(ln(zoom), cameraClock, 0, duration, SMOOTHSTEP)
        }
    }

    private fun takeFraming() {
        if (!followingFraming) return
        followingFraming = false
        aim(MillenniumCameraPose(shownYaw, shownPitch, shownZoom), 0L)
    }

    private fun rememberView() {
        if (framingPage == MillenniumOpsPage.OBSERVATION) userPose = MillenniumCameraPose(yaw, pitch, zoom)
    }

    private fun magnify(next: Float) {
        zoom = next
        // Equal travel time per notch at 75% and 400%, with no outgoing kick on reversal.
        val target = ln(next)
        if (lens.velocity() * (target - lens.value()) <= 0f) lens.snapTo(ln(shownZoom))
        lens.animateTo(target, cameraClock)
        invalidate()
    }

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
        val strip = tool * 4 + name + reset + step * 5
        val gap = minOf(if (wide) 12 else 8, area.width - strip)
        val width = strip + gap
        val x = if (layout.toolsTop) area.x else area.x + (area.width - width) / 2
        fun button(left: Int, w: Int = tool) = WorkbenchArea(left, area.y, w, area.height)
        title = button(x + tool + step, name)
        val next = button(title.right + step)
        val out = button(next.right + step + gap)
        val plus = button(out.right + step)
        val home = button(plus.right + step, reset)
        buttons = listOf(button(x), next, out, plus, home, layout.action)

        // Tall 320-wide windows have the largest projected core. Preserve three real 24-unit
        // buttons even there rather than squeezing a tab or covering the star at 4×.
        val tight = panel.height < 130
        val padding = if (tight) 2 else if (panel.width < 100) 5 else 8
        val content = panel.inset(minOf(padding, (panel.width - 76) / 2).coerceAtLeast(0))
        val tabsY = content.y + if (tight) 18 else if (content.width < 100) 19 else 22
        val tabH = if (tight || content.width < 100) 20 else 22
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
        touch.begin(nowNanos, reduced)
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
            lockedAt = -1000L
            turnedAt = -1000L
            if (held == MODEL || held in OUT..RESET || held >= camera) cancelGesture()
        }
    }

    fun cancelGesture() {
        if (held == MODEL && rotating) {
            yaw = originYaw
            pitch = originPitch
            rememberView()
            turnedAt = -1000L
            invalidate()
        }
        held = -1
    }

    fun resize() {
        touch.clear()
        cancelGesture()
        ready = false
        visible = null
        body = null
    }

    fun leave() {
        resize()
        picked = false
        tapped = -1
        turnedAt = -1000L
        last = Long.MIN_VALUE
        lens.finish()
        home.finish()
        followingFraming = false
        framingPage = null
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

    // A missing structure has no zoom target. Keep catalogue details here, off the primary action.
    fun detailsButton(diagnose: Boolean): WorkbenchArea {
        if (!diagnose) return buttons[DETAILS]
        val left = buttons[OUT]
        return left.copy(width = buttons[RESET].right - left.x)
    }

    // Missing-preview text is foreground, not part of the projection. Reserve the full inspector
    // and the native toast lane even while the drawer is moving so a failure never slides under it.
    fun unavailableArea(layout: MillenniumLayout): WorkbenchArea {
        val left = if (layout.detailsOnRight) maxOf(model.x, layout.navigation.right) else panel.right
        val right = if (layout.detailsOnRight) panel.x else model.right
        val top = maxOf(model.y, layout.bar.bottom, layout.notice?.bottom ?: 0,
            if (layout.toolsTop) layout.tools.bottom else 0)
        val bottom = minOf(model.bottom, layout.observationDock.y)
        return WorkbenchArea(left + 2, top + 1, right - left - 4, bottom - top - 2)
    }

    private fun hit(mx: Double, my: Double): Int {
        val layout = body ?: return -1
        if (layout.deferSheet || layout.notice?.contains(mx, my) == true) return -1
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
        val button = buttons.indexOfFirst { it.contains(mx, my) }
        if (button >= 0) return button
        return if (model.contains(mx, my) && !layout.modelBlocked(mx, my)) MODEL else -1
    }

    fun press(mx: Double, my: Double, button: Int): Boolean {
        if (button != GLFW_MOUSE_BUTTON_LEFT || held >= 0) return false
        val action = hit(mx, my)
        if (action < 0 || !enabled(action)) return false
        held = action
        downX = mx
        downY = my
        originYaw = if (home.running()) shownYaw else yaw
        originPitch = if (home.running()) shownPitch else pitch
        rotating = false
        return true
    }

    fun drag(mx: Double, my: Double, button: Int): Boolean {
        if (held < 0 || button != GLFW_MOUSE_BUTTON_LEFT) return false
        if (!mx.isFinite() || !my.isFinite()) {
            cancelGesture()
            return true
        }
        if (held != MODEL) {
            // A tool press, unlike an orbit, loses capture permanently when it leaves its slot.
            if (hit(mx, my) != held) cancelGesture()
            return true
        }
        val dx = (mx - downX).toFloat()
        val dy = (my - downY).toFloat()
        if (!dx.isFinite() || !dy.isFinite()) {
            cancelGesture()
            return true
        }
        if (rotating || dx * dx + dy * dy >= 9f) {
            if (!rotating) {
                takeFraming()
                if (home.running()) {
                    // Pick up the pose the pointer saw, not the still-distant home orientation.
                    home.finish()
                    yaw = originYaw
                    pitch = originPitch
                }
            }
            rotating = true
            val nextYaw = originYaw + dx * .013f
            val nextPitch = (originPitch + dy * .013f).coerceIn(-1.52f, 1.52f)
            // Release often repeats the last drag sample. Its displayed depth is still valid.
            if (nextYaw != yaw || nextPitch != pitch) {
                yaw = nextYaw
                pitch = nextPitch
                turnedAt = clock
                invalidate()
            }
        }
        return true
    }

    fun release(mx: Double, my: Double, button: Int): Boolean {
        if (!drag(mx, my, button)) return false
        if (held < 0) return true
        val action = held
        held = -1
        if (action == MODEL && rotating) rememberView()
        if (hit(mx, my) == action && !rotating) {
            if (action != MODEL) apply(action) else {
                val hit = pick(mx, my)
                if (hit == MillenniumOptics.UNAVAILABLE) return true
                picked = hit in partIds.indices
                if (picked) {
                    selectedId = partIds[hit]
                    lockedAt = clock
                }
                tap(MODEL)
            }
        }
        return true
    }

    fun scroll(mx: Double, my: Double, delta: Double): Boolean =
        held < 0 && delta.isFinite() && delta != 0.0 && hit(mx, my) == MODEL && ready && zoomBy(delta)

    private fun zoomBy(delta: Double): Boolean {
        takeFraming()
        val next = (zoom * 1.2.pow(delta.coerceIn(-10.0, 10.0))).coerceIn(.75, 4.0).toFloat()
        if (next == zoom) return false
        tap(if (delta > 0.0) IN else OUT)
        magnify(next)
        rememberView()
        return true
    }

    fun key(key: Int): Boolean {
        if (body?.deferSheet != false || held >= 0) return false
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
        tap(PART + index)
    }

    private fun apply(action: Int): Boolean {
        if (!enabled(action)) return false
        tap(action)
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
            RESET -> {
                followingFraming = false
                aim((framingPage ?: MillenniumOpsPage.OVERVIEW).framing(), 380L)
                rememberView()
                invalidate()
            }
            IN, OUT -> return zoomBy(if (action == IN) 1.0 else -1.0)
        }
        return true
    }
}

internal class MillenniumObservation(private val machine: MillenniumControllerMachine) {
    private val pass = MillenniumObservationPass(machine)
    private val controls = ObservationControls({ pass.invalidate() }) { x, y -> pass.pick(x, y) }
    private val markerProjection = Matrix4f()
    private val markerRadii = Geometry.LAYERS.map { it.radius } + listOf(Geometry.CAGE_RADIUS, Geometry.CORE_RADIUS)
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
    private val pickSource = text("pick")
    private val tabs = listOf("objects", "parameters", "view")
    private val taskLabels = tabs.map { text(it) }
    private val taskTips = tabs.map { text("${it}_tip") }
    private val partLabels = Geometry.LAYERS.indices.map { text("short_shell", it + 1) } +
        listOf(text("short_cage"), text("star"))
    private val gestures = listOf(text("pick_help"), text("orbit_help"), text("zoom_help"))
    private val resetKey = text("reset_key")
    private var zoomPercent = 100
    private var zoomLabel = text("zoom", zoomPercent)
    val inspectHint = text("check")
    private var previewState = "pending"
    val diagnose get() = !ready && previewState == "unformed"
    val detailsButton get() = controls.detailsButton(diagnose)
    val detailsHint get() = tips[if (detailsOpen) labels.lastIndex else DETAILS]
    private val pending = Component.translatable("gt_shanhai.millennium.ui.readings.pending")
    private val staleLabel = Component.translatable("gt_shanhai.millennium.ui.shell.state_stale")
    val ready: Boolean get() = controls.ready
    val selectedPart get() = controls.selected
    val zoom get() = controls.shownZoom
    val picked: Boolean get() = controls.picked
    val detailsOpen get() = controls.drawer
    private val waiting = text("sync")
    private val off = text("off")
    private val unformed = text("unformed")
    private val failedLabel = text("failed")
    private val retry = text("retry")

    private fun unavailable() = when (previewState) {
        "pending" -> pending
        "stale" -> staleLabel
        "unformed" -> unformed
        "off" -> off
        "failed" -> failedLabel
        else -> waiting
    }

    /** Static geometry is labelled as a catalogue entry until an actual depth hit selects it. */
    fun signature(g: GuiGraphics, area: WorkbenchArea, letters: TerminalTypography, mx: Int, my: Int): Component? {
        val hot = area.contains(mx.toDouble(), my.toDouble())
        val font = Minecraft.getInstance().font
        val source = if (!ready) unavailable() else if (picked) pickSource else catalog
        val (field, radius) = readings[selectedPart].first()
        val valueW = letters.width(font, radius, 10, Role.BODY)
        val capW = letters.width(font, field, 9, Role.LABEL)
        val name = names[selectedPart]
        val mid = area.y + area.height / 2
        val x = area.x + 9
        val end = area.right - 9
        val split = end - valueW - 8
        area.smoke(g)
        if (hot || picked) g.fill(area.x + 3, area.y + 5, area.x + 5, area.bottom - 5, M_ACCENT)
        if (area.height >= 36) {
            letters.ink(g, font, source, x, mid - 13, end - capW - 8 - x, 9, M_MUTED, Role.LABEL)
            letters.ink(g, font, field, end - capW, mid - 13, capW, 9, M_MUTED, Role.LABEL)
            letters.ink(g, font, name, x, mid, split - x, 12, M_TITLE, Role.ACTION)
            letters.ink(g, font, radius, end - valueW, mid + 1, valueW, 10, M_ACCENT, Role.BODY)
        } else {
            val nameW = letters.width(font, name, 10, Role.ACTION)
            letters.ink(g, font, name, x, mid - 5, nameW, 10, M_TITLE, Role.ACTION)
            val start = x + nameW + 8
            letters.ink(g, font, source, start, mid - 5, split - capW - 8 - start, 9, M_MUTED, Role.LABEL)
            letters.ink(g, font, field, split - capW, mid - 5, capW, 9, M_MUTED, Role.LABEL)
            letters.ink(g, font, radius, end - valueW, mid - 5, valueW, 10, M_ACCENT, Role.BODY)
        }
        return if (hot) source else null
    }

    fun draw(g: GuiGraphics, layout: MillenniumLayout, letters: TerminalTypography,
             mx: Int, my: Int, interactive: Boolean, dock: () -> Unit): Component? {
        if (layout.deferSheet) return null
        val font = Minecraft.getInstance().font
        var tooltip: Component? = null
        fun label(source: Component, x: Int, y: Int, width: Int, color: Int, role: Role = Role.BODY,
                  em: Int = 10, center: Boolean = false) {
            val dx = if (center) (width - letters.width(font, source, em, role)).coerceAtLeast(0) / 2 else 0
            if (letters.ink(g, font, source, x + dx, y, width - dx, em, color, role)
                && mx in x until x + width && my in y until y + em + 2) tooltip = source
        }
        val c = controls
        if (!c.ready) {
            val status = unavailable()
            val safe = c.unavailableArea(layout)
            val hint = if (diagnose) inspectHint else if (status === failedLabel) retry else null
            var size = if (hint != null && safe.height < 24) 9 else 13
            while (size > 9 && letters.width(font, status, size, Role.TITLE) > safe.width) size--
            val gap = if (safe.height < 24) 1 else if (safe.height < 32) 2 else 6
            val height = size + if (hint == null) 0 else gap + 9
            val y = safe.y + (safe.height - height) / 2
            label(status, safe.x, y, safe.width, M_TITLE, Role.TITLE, size, true)
            if (hint != null) label(hint, safe.x, y + size + gap, safe.width,
                if (diagnose) M_ACCENT else M_MUTED, Role.LABEL, 9, true)
        }
        if (!interactive) return tooltip
        c.frame(System.nanoTime(), MillenniumGlass.reduceMotion)
        if (c.ready) drawMarker(g, layout, c)
        dock()
        // The compact toolbar already lives on the dock. Only floating controls need a surface.
        if (layout.toolsTop) {
            val first = c.buttons[PREV]
            val zoom = c.buttons[OUT]
            first.copy(width = c.buttons[NEXT].right - first.x).smoke(g)
            zoom.copy(width = c.buttons[RESET].right - zoom.x).smoke(g)
        }
        val name = names[c.selected]
        val title = c.title
        val inset = if (c.picked) 5 else 0
        val em = if (c.wide) Role.ACTION.em(g.guiWidth(), g.guiHeight(), 14) else 11
        label(name, title.x + inset, title.y + (title.height - em) / 2, title.width - inset * 2,
            M_TITLE, Role.ACTION, em, true)
        val source = if (c.picked) pickSource else catalog
        if (c.focus > 0f) title.reflection(g, c.focus * 1.8f)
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
        // The dock owns both the drawing and the press/release identity of the details action.
        for (index in PREV..(if (diagnose) NEXT else RESET)) {
            val box = c.buttons[index]
            val hot = box.contains(mx.toDouble(), my.toDouble())
            val down = c.held == index && hot
            val enabled = c.enabled(index)
            val light = c.light(index, enabled && hot)
            if (enabled && light > .01f) {
                box.plate(g, ((43 * light).toInt() shl 24) or 0x9baaf9)
                box.reflection(g, light)
            }
            val ink = if (enabled) M_TITLE else M_MUTED
            val direction = if (index == NEXT) 1 else if (index == PREV) -1 else 0
            val step = if (MillenniumGlass.reduceMotion) 0 else (1.4f * light).roundToInt().coerceAtMost(2)
            val x = box.x + box.width / 2 + direction * step
            val y = box.y + box.height / 2 + if (down && !MillenniumGlass.reduceMotion) 1 else 0
            if (index == OUT || index == IN) {
                val size = (if (c.wide) 5 else 4) + step
                g.fill(x - size, y - 1, x + size, y + 1, ink)
                if (index == IN) g.fill(x - 1, y - size, x + 1, y + size, ink)
            } else if (index > NEXT || !arrow(g, x, y, index == NEXT, ink)) {
                val size = if (c.wide) em else 10
                label(labels[index], box.x + 2, y - size / 2, box.width - 4, ink, Role.ACTION, size, true)
            }
            if (hot) tooltip = tips[index]
        }
        val clip = c.visible
        if (clip != null) {
            g.enableScissor(clip.x, clip.y, clip.right, clip.bottom)
            try {
                val hint = inspector(g, letters, clip, mx, my)
                clip.seam(g, layout.detailsOnRight, clip.width.toFloat() / c.panel.width)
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
            if (letters.ink(g, font, value, x, y, w, size, ink, role) &&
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
        val source = if (c.picked) pickSource else catalog
        val headY = c.panel.y + body.x - c.panel.x + 2
        val titleEm = if (body.width < 100) 12 else 14
        val sourceWidth = letters.width(font, source, 9, Role.LABEL)
        label(name, body.x, headY, body.width, titleEm, M_TITLE, Role.TITLE)
        if (letters.width(font, name, titleEm, Role.TITLE) + sourceWidth + 6 <= body.width)
            label(source, body.right - sourceWidth, headY + 2, sourceWidth, 9, M_ACCENT, Role.LABEL)
        if (my < c.tasks.first().y) hint = source

        for ((i, cell) in c.tasks.withIndex()) {
            val hover = hot(cell)
            val light = c.light(TASK + i, hover)
            cell.lens(g, c.taskMotion, pressure = light.coerceAtMost(1f))
            cell.tab(g, hover, hover && c.held == TASK + i, i == c.task)
            cell.reflection(g, light)
            centered(cell, taskLabels[i], if (i == c.task || hover) M_TITLE else M_MUTED)
            if (hover) hint = taskTips[i]
        }
        when (c.task) {
            OBJECTS -> {
                for ((i, cell) in c.parts.withIndex()) {
                    val hover = hot(cell)
                    val light = c.light(PART + i, hover)
                    cell.lens(g, c.partMotion, pressure = light.coerceAtMost(1f))
                    cell.reflection(g, light)
                    val active = i == c.selected
                    if (hover && !active) cell.tab(g, true, c.held == PART + i, false)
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
                    if (i > 0) {
                        g.fill(body.x, top, body.right, top + 1, M_LINE)
                        val end = body.x + (body.width * (1f - c.focus)).toInt()
                        if (end < body.right) g.fill(end, top, body.right, top + 1, M_ACCENT)
                    }
                    label(caption, body.x, y, body.width, 10, M_MUTED)
                    if (stack) label(value, body.x, y + 12, body.width, em, M_TITLE)
                    else label(value, body.right - width, y, width, em, M_TITLE)
                }
            }
            VIEW -> {
                val pct = (c.shownZoom * 100).roundToInt()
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
                    cell.control(g, enabled && hover, enabled && hover && c.held == camera + i,
                        light = c.light(camera + i, enabled && hover))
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
        MillenniumOptics.project(markerProjection, area.width.toFloat() / area.height, c.shownZoom)
        val extent = (.5f * area.width * markerProjection.m00() * radius /
            sqrt(distance * distance - radius * radius)).roundToInt()
        val x = area.x + area.width / 2
        val y = area.y + area.height / 2
        val length = if (extent < 18) 3 else 5
        val boost = maxOf(c.glint, c.focus)
        val reach = (boost * if (c.wide) 9 else 5).roundToInt()
        val shade = if (c.picked) M_TITLE else M_ACCENT
        fun free(mark: WorkbenchArea) = area.contains(mark) &&
            !layout.modelBlocked(mark.x.toDouble(), mark.y.toDouble()) &&
            !layout.modelBlocked((mark.right - 1).toDouble(), (mark.bottom - 1).toDouble())
        for (side in -1..1 step 2) {
            val margin = if (side < 0) maxOf(area.x, layout.navigation.right) else area.right - 1
            val limit = (margin - x) * side - length - 1
            val reachToEdge = limit - extent - 2
            // Crossfade on the equator before the limb leaves the view. Stepping to the next
            // 30-degree site would teleport the marker by half a radius on a single wheel notch.
            val opacity = (reachToEdge / 6f).coerceIn(0f, 1f)
            if (opacity > 0f) {
                val edge = x + side * (extent + 2)
                val bracket = WorkbenchArea(if (side < 0) edge - length else edge, y - length,
                    length + 1, 2 * length + 1)
                if (!free(bracket)) continue
                val ink = (shade and 0xffffff) or ((255 * opacity).toInt() shl 24)
                g.fill(edge, bracket.y, edge + 1, bracket.bottom, ink)
                g.fill(bracket.x, bracket.y, bracket.right, bracket.y + 1, ink)
                g.fill(bracket.x, bracket.bottom - 1, bracket.right, bracket.bottom, ink)
                if (reach > 0) {
                    val tick = edge + side * (length + 2 + reach)
                    val bar = WorkbenchArea(tick - 1, y - 2, 2, 5)
                    if (free(bar)) g.fill(bar.x, bar.y, bar.right, bar.bottom,
                        ((245 * boost * opacity).toInt() shl 24) or 0xcdc7ff)
                }
            }
            // An off-screen direction is not a smaller, false radius.
            if (opacity < 1f) {
                val tip = x + side * (limit - reach / 2)
                val mark = WorkbenchArea(if (side < 0) tip else tip - 4, y - 3, 5, 7)
                val ink = (shade and 0xffffff) or ((255 * (1f - opacity)).toInt() shl 24)
                if (free(mark)) for (i in -3..3) {
                    val left = tip - side * abs(i) - if (side > 0) 1 else 0
                    g.fill(left, y + i, left + 2, y + i + 1, ink)
                }
            }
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

    /** One presentation before any foreground on all eight pages. No tool or panel owns a camera. */
    fun backdrop(layout: MillenniumLayout, partial: Float, working: Boolean = false,
                 snapshot: Snapshot? = null, stale: Boolean = false, page: MillenniumOpsPage = MillenniumOpsPage.OVERVIEW) {
        controls.arrange(layout)
        val reduced = MillenniumGlass.reduceMotion
        controls.cameraFrame(System.nanoTime(), reduced, page)
        controls.present(pass.present(controls.model, controls.shownYaw, controls.shownPitch, controls.shownZoom,
            partial, working, reduced, MillenniumGlass.effectiveQuality, controls.pickedLayer,
            stale || snapshot?.let { it.formed() && it.enabled() } != false, controls.wave, controls.glint, route = page))
        previewState = snapshot.millenniumPreviewState(stale, pass.failed)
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
    fun pause() {
        controls.pause()
        pass.pause()
    }
    fun showPausedBackdrop() = pass.showPausedBackdrop()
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
