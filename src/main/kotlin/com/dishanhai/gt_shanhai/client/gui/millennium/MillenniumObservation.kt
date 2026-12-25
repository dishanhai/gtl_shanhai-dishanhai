package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalIcons
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalActionStyle
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalTypography
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalTypography.Role
import com.dishanhai.gt_shanhai.client.renderer.preview.MillenniumObservationPass
import com.dishanhai.gt_shanhai.client.renderer.preview.MillenniumOptics
import com.dishanhai.gt_shanhai.client.renderer.preview.MillenniumSky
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
private val toolbarKeys = intArrayOf(GLFW_KEY_LEFT, GLFW_KEY_RIGHT, GLFW_KEY_PAGE_DOWN, GLFW_KEY_PAGE_UP, GLFW_KEY_R)
private const val MODEL = 6
private const val TASK = 7
private const val OBJECTS = 0
private const val PARAMETERS = 1
private const val VIEW = 2
private const val PART = TASK + 3
// The depth pass and catalogue share the immutable geometry order. Store identity, not a row
// number or a translated label: each shell has a distinct design radius, independent of rotation.
private val partIds = Geometry.LAYERS.map { "shell:${it.radius}" } + listOf("cage", "core")
private val touchIds = List(PART + partIds.size) { it.toString() }
private const val HOME_YAW = .13f
private const val HOME_PITCH = .12f
private const val OBSERVATION_ZOOM = 1.12f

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
    MillenniumOpsPage.OBSERVATION -> MillenniumCameraPose(.02f, .10f, OBSERVATION_ZOOM)
}

// The equatorial rotors extend beyond the optical shell. In a tall cell fit the whole
// home silhouette horizontally; keep both depth picking and the HUD on the same projection.
internal fun WorkbenchArea.previewZoom(zoom: Float): Float =
    zoom * minOf(1f, width / (minOf(width, height).coerceAtLeast(1) * 1.46f))

// Keep short instructions in the left third of the lens. If even two lines cannot fit,
// the native hint layout can still use the full row or its timed fallback.
internal fun MillenniumLayout.stackObservationGesture(textWidth: Int, lineHeight: Int): Boolean =
    textWidth + 12 > sceneAnchor.width / 3 &&
        hintSpace(true, 0, navigation).any { it.height >= 12 + 2 * maxOf(10, lineHeight + 1) }

internal val MillenniumOpsPage.hasModel get() =
    this == MillenniumOpsPage.OVERVIEW || this == MillenniumOpsPage.OBSERVATION

internal fun Snapshot?.liveModelGrade(stale: Boolean): Int {
    if (stale || this == null || !formed() || unloaded() || !enabled()) return 0
    return research().work().grade().takeIf { it in 1..6 } ?: 0
}

/** Reading pages show the verified physical installation, never a stock model of a missing machine. */
internal fun MillenniumOpsPage.readTone(snapshot: Snapshot?, stale: Boolean, quality: Int): Float {
    if (hasModel || quality <= 0 || snapshot.liveModelGrade(stale) == 0) return 0f
    return when (this) {
        MillenniumOpsPage.STRUCTURE -> .15f
        MillenniumOpsPage.DIAGNOSTICS -> .23f
        else -> .38f
    }
}

/** The fixed ruler grows upward from zero, in the same block units as the readout. */
internal fun observationRadiusMark(top: Int, bottom: Int, radius: Float, outer: Float) =
    bottom - ((bottom - top) * radius / outer).roundToInt()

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
    lateinit var scale: WorkbenchArea
        private set
    lateinit var fields: WorkbenchArea
        private set
    lateinit var viewFields: WorkbenchArea
        private set
    private lateinit var viewPanel: WorkbenchArea
    val presentedPanel get() = if (task == VIEW) viewPanel else panel
    private val slide = MillenniumMotion.Panel()
    val reveal get() = slide.value
    // The type never rides a fractional scissor: the entire line bed fits before ink fades in.
    val ink get() = ((reveal - .44f) / .47f).coerceIn(0f, 1f)
    val actionable get() = drawer && visible != null && ink >= .95f
    val deferred get() = body?.observationDeferred == true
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
    private var builtShells = Geometry.LAYERS.size
    fun installed(index: Int) = index in partIds.indices &&
        (index < builtShells || index >= Geometry.LAYERS.size)

    fun installedGrade(grade: Int) {
        if (grade !in 1..6) return
        val next = minOf(grade, Geometry.LAYERS.size)
        if (next == builtShells) return
        builtShells = next
        if (held == MODEL || held >= PART && !installed(held - PART)) cancelGesture()
        if (!installed(selected)) {
            selectedId = partIds.first()
            picked = false
            partMotion.reset()
        }
        invalidate()
    }
    // resize() only retires the old depth buffer. The next draw must already carry the real pick.
    val pickedLayer get() = if (picked) selected else -1
    // Signed, one-based shader channel: a list reference lights the actual visible material
    // in lilac, never the silver contact pulse of a depth pick. No inspection marks on Home.
    val opticalTarget get() = when {
        framingPage != MillenniumOpsPage.OBSERVATION -> 0
        picked -> pickedLayer + 1
        else -> -selected - 1
    }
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
    private var leftCanvas = false

    // Targets stay exact for repeated input. Project, label and pick the *displayed* pose.
    private val aperture = MillenniumMotion(MillenniumMotion.Pages.DURATION_MS)
    val scene get() = if (aperture.ready) aperture.lens else body?.sceneAnchor ?: model
    private val lens = InterruptibleAnimation(Spring.STAGGER)
    private val home = InterruptibleAnimation(Spring.PANEL, 1f)
    private var fromYaw = HOME_YAW
    private var fromPitch = HOME_PITCH
    private var returnArc = 0f
    private var framingPage: MillenniumOpsPage? = null
    private var framingVisible = false
    private val observing get() = framingPage == null || framingPage == MillenniumOpsPage.OBSERVATION
    // Outside the fitted pose a bright rotor can pass under the UI. Protect just those local
    // reading surfaces through the return to overview, until the displayed lens fits again.
    val dense get() = ready && framingPage?.hasModel == true && shownZoom > OBSERVATION_ZOOM
    private var userPose: MillenniumCameraPose? = null
    private var restoreFraming = false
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
        tapped == PREV || tapped == NEXT || tapped in PART until touchIds.size -> response(tapped)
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

    // The stage is fixed across reading and observation. Route angles can travel; neither
    // an inspector reveal nor a rectangular pointer capture retargets the optical centre.
    fun sceneFrame(nowNanos: Long, reduced: Boolean, page: MillenniumOpsPage, passive: Boolean = false): WorkbenchArea {
        val shown = page.hasModel || passive
        val snap = reduced || !aperture.ready || !shown || !framingVisible
        framingVisible = shown
        cameraFrame(nowNanos, snap, page)
        return aperture.frame(checkNotNull(body).sceneAnchor, snap, cameraClock * 1_000_000L)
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
        if (page != null && (page != framingPage || restoreFraming)) {
            val first = framingPage == null
            framingPage = page
            restoreFraming = false
            val target = (if (page == MillenniumOpsPage.OBSERVATION) userPose else null) ?: page.framing()
            followingFraming = !first && !reduced
            aim(target, if (followingFraming) MillenniumMotion.Pages.DURATION_MS else 0L)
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
        if (body?.sceneAnchor?.let { it != layout.sceneAnchor } == true) aperture.reset()
        cancelGesture()
        visible = null
        body = layout
        wide = !layout.compact
        model = layout.observationModel
        panel = layout.observationDetails
        val area = layout.tools
        val step = 1
        val tool = 24
        val name = 62
        val reset = tool
        val gap = if (wide) 4 else 2
        val scaleW = area.width - tool * 4 - name - reset - step * 6 - gap
        val x = area.x
        fun button(left: Int, w: Int = tool) = WorkbenchArea(left, area.y, w, area.height)
        title = button(x + tool + step, name)
        val next = button(title.right + step)
        val out = button(next.right + step + gap)
        scale = button(out.right + step, scaleW)
        val plus = button(scale.right + step)
        val home = button(plus.right + step, reset)
        buttons = listOf(button(x), next, out, plus, home, layout.observationInspect)

        if (layout.observationDeferred) {
            fields = panel.copy(height = 0)
            viewFields = fields
            viewPanel = panel
            tasks = emptyList()
            parts = emptyList()
            taskMotion.reset()
            partMotion.reset()
            return
        }
        // Tall 320-wide windows have the largest projected core. Preserve three real 24-unit
        // buttons even there rather than squeezing a tab or covering the star at 4×.
        val tight = panel.height < 130
        val padding = if (tight) 5 else if (panel.width < 126) 6 else 8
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
        // View is a short control legend. Exactly the same optical aperture continues behind it;
        // freed pixels are background, never a second implicit pick or scroll area.
        viewFields = fields.copy(height = minOf(fields.height, if (fields.width < 126) 54 else 62))
        viewPanel = panel.copy(height = viewFields.bottom + padding - panel.y)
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
    }

    // Hit testing uses the last drawn mask, not the destination of a partially open lens.
    fun frame(nowNanos: Long, reduced: Boolean) {
        val layout = body ?: return
        touch.beginConfigured(nowNanos, reduced)
        slide.frame(drawer && !layout.observationDeferred, reduced || layout.observationDeferred, nowNanos)
        // A native toast stack can temporarily exhaust the inspector lane. Preserve the
        // selection, but neither paint nor accept clipped controls beneath the stack.
        val inset = ((1f - reveal) * 8f).roundToInt()
        val face = presentedPanel
        visible = when {
            reveal <= 0f || layout.observationDeferred -> null
            inset == 0 -> face
            else -> face.copy(x = face.x + inset, width = face.width - inset)
        }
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
            if (held == MODEL || held in OUT..RESET) cancelGesture()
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

    fun resize(transfer: Boolean = false) {
        if (!transfer) aperture.reset()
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
        framingVisible = false
        drawer = false
        slide.reset()
        taskMotion.reset()
        partMotion.reset()
    }

    fun enabled(action: Int): Boolean = when (action) {
        OUT -> ready && zoom > .75f
        IN -> ready && zoom < 4f
        RESET, MODEL -> ready
        in PART until touchIds.size -> installed(action - PART)
        else -> true
    }

    fun detailArea(): WorkbenchArea = presentedPanel

    // An unavailable projection leaves the entire inspector usable for reference.
    fun unavailableArea(layout: MillenniumLayout): WorkbenchArea {
        val top = maxOf(model.y, layout.bar.bottom)
        val notice = layout.notice
        val right = if (notice != null && notice.bottom > top) minOf(notice.x, model.right) else model.right
        return WorkbenchArea(model.x + 2, top + 1, right - model.x - 4, model.bottom - top - 2)
    }

    private fun hit(mx: Double, my: Double): Int {
        if (!mx.isFinite() || !my.isFinite()) return -1
        val layout = body ?: return -1
        if (!observing || layout.deferSheet || layout.notice?.contains(mx, my) == true) return -1
        val clip = visible
        if (clip != null && clip.contains(mx, my)) {
            if (!actionable) return -1
            val tab = tasks.indexOfFirst { clip.contains(it) && it.contains(mx, my) }
            if (tab >= 0) return TASK + tab
            if (task != OBJECTS) return -1
            val i = parts.indexOfFirst { clip.contains(it) && it.contains(mx, my) }
            return if (i < 0) -1 else PART + i
        }
        val button = buttons.indexOfFirst { it.contains(mx, my) }
        if (button >= 0) return button
        return if (aperture.moving || layout.modelBlocked(mx, my)) -1 else MODEL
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
        leftCanvas = false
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
        // A sub-threshold excursion across the canvas seam still revokes the click. Keep
        // capture so a drag that started on the very last texel can continue outside it.
        if (!rotating && !leftCanvas && hit(mx, my) != MODEL) leftCanvas = true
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
        if (!rotating && !leftCanvas && hit(mx, my) == action) {
            if (action != MODEL) apply(action) else {
                val hit = pick(mx, my)
                if (hit == MillenniumOptics.UNAVAILABLE) return true
                picked = installed(hit)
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
        if (!observing || body?.deferSheet != false || held >= 0) return false
        return when (key) {
            GLFW_KEY_LEFT -> apply(PREV)
            GLFW_KEY_RIGHT -> apply(NEXT)
            GLFW_KEY_PAGE_UP -> apply(IN)
            GLFW_KEY_PAGE_DOWN -> apply(OUT)
            GLFW_KEY_R -> apply(RESET)
            GLFW_KEY_I -> apply(DETAILS)
            GLFW_KEY_LEFT_BRACKET -> drawer && !deferred && apply(TASK + Math.floorMod(task - 1, tasks.size))
            GLFW_KEY_RIGHT_BRACKET -> drawer && !deferred && apply(TASK + (task + 1) % tasks.size)
            GLFW_KEY_ESCAPE -> drawer && apply(DETAILS)
            else -> false
        }
    }

    class Bookmark internal constructor(
        internal val id: String, internal val pane: Int, internal val drawer: Boolean,
        internal val picked: Boolean, internal val view: MillenniumCameraPose?,
    )

    fun bookmark() = Bookmark(selectedId, task, drawer, picked, userPose)

    fun restore(bookmark: Bookmark) {
        val installed = installed(partIds.indexOf(bookmark.id))
        selectedId = if (installed) bookmark.id else partIds.first()
        task = bookmark.pane
        drawer = bookmark.drawer
        picked = installed && bookmark.picked
        if (bookmark.view != userPose) {
            userPose = bookmark.view
            restoreFraming = true
        }
        lockedAt = -1000L
        tapped = -1
        invalidate()
    }

    fun selectPart(index: Int) {
        if (!installed(index)) return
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
                val direction = if (action == NEXT) 1 else -1
                var next = selected
                do { next = Math.floorMod(next + direction, partIds.size) } while (!installed(next))
                selectedId = partIds[next]
                picked = false
            }
            DETAILS -> drawer = !drawer
            in TASK until PART -> task = action - TASK
            in PART until touchIds.size -> {
                selectedId = partIds[action - PART]
                picked = false
            }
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
    private val outerRadius = markerRadii.max()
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
    private val toolScopes = listOf(text("scope_shell"), text("scope_component"))
    private val toolCaptions = toolScopes.map { scope -> taskLabels.map { text("scope_mode", scope, it) } }
    private val taskTips = tabs.map { text("${it}_tip") }
    private val taskIcons = listOf("millennium/part_select", "millennium/parameters", "millennium/view")
    private val partLabels = Geometry.LAYERS.indices.map { text("short_shell", it + 1) } +
        listOf(text("short_cage"), text("star"))
    private val design = text("design")
    private val reference = text("reference")
    private val pickHint = text("pick_help")
    private val absent = text("not_built")
    private val camera = text("camera")
    private val rulerTip = text("ruler_tip", units(outerRadius))
    private val cameraActions = listOf(text("orbit_action"), text("zoom_action"), labels[RESET])
    private val cameraInputs = listOf(text("drag_key"), text("wheel_key"), text("reset_key"))
    private val cameraTips = listOf(text("drag"), text("zoom_keys"), tips[RESET])
    private fun percent(value: Int) = Component.translatable("gt_shanhai.millennium.ui.work.percent", value)
    private var scaleLabel = percent(100)
    private var zoomPercent = 100
    private var zoomLabel = text("zoom", zoomPercent)
    val inspectHint = text("check")
    private var previewState = "pending"
    val diagnose get() = !ready && previewState == "unformed"
    val detailsButton get() = controls.buttons[DETAILS]
    private val reserved = text("toast_reserved")
    val detailsHint get() = if (controls.deferred) reserved else tips[if (detailsOpen) labels.lastIndex else DETAILS]
    private val pending = Component.translatable("gt_shanhai.millennium.ui.readings.pending")
    private val staleLabel = Component.translatable("gt_shanhai.millennium.ui.shell.state_stale")
    val ready: Boolean get() = controls.ready
    val selectedPart get() = controls.selected
    val zoom get() = controls.shownZoom
    val dense get() = controls.dense
    val picked: Boolean get() = controls.picked
    val detailsOpen get() = controls.drawer
    private val waiting = text("sync")
    private val off = text("off")
    private val unformed = text("unformed")
    private val failedLabel = text("failed")
    private val retry = text("retry")

    val cameraNotice: Component get() = when (previewState) {
        "pending" -> pending
        "stale" -> staleLabel
        "unformed" -> unformed
        "off" -> off
        "failed" -> failedLabel
        else -> waiting
    }

    fun draw(g: GuiGraphics, layout: MillenniumLayout, letters: TerminalTypography,
             mx: Int, my: Int, interactive: Boolean, keyboard: MillenniumDock?, dock: () -> Unit): Component? {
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
            val status = cameraNotice
            val safe = c.unavailableArea(layout)
            val hint = if (diagnose) inspectHint else if (status === failedLabel) retry else null
            var size = if (hint != null && safe.height < 24) 9 else 13
            while (size > 9 && letters.width(font, status, size, Role.TITLE) > safe.width) size--
            val gap = if (safe.height < 24) 1 else if (safe.height < 32) 2 else 6
            val height = size + if (hint == null) 0 else gap + 9
            val y = safe.y + (safe.height - height) / 2
            label(status, safe.x, y, safe.width, M_TITLE, Role.TITLE, size, true)
            if (hint != null) label(hint, safe.x, y + size + gap, safe.width,
                if (diagnose) M_GOLD else M_MUTED, Role.LABEL, 9, true)
        }
        if (!interactive) return tooltip
        c.frame(System.nanoTime(), MillenniumGlass.reduceMotion)
        if (c.ready && (c.task != VIEW || c.picked)) drawMarker(g, layout, c)
        dock()
        // The two wells share one row. The drawer explains these controls; it never duplicates them.
        if (layout.toolsTop) {
            val first = c.buttons[PREV]
            val zoom = c.buttons[OUT]
            val layer = if (c.dense) 4 else 0
            MillenniumGlass.draw(g, first.copy(width = c.buttons[NEXT].right - first.x), layer, 0f)
            MillenniumGlass.draw(g, zoom.copy(width = c.buttons[RESET].right - zoom.x), layer, 0f)
        }
        val pct = (c.shownZoom * 100).roundToInt()
        if (pct != zoomPercent) {
            zoomPercent = pct
            zoomLabel = text("zoom", pct)
            scaleLabel = percent(pct)
        }
        val scale = c.scale
        if (c.ready) {
            val room = scale.width - 2
            val atTen = letters.width(font, scaleLabel, 10, Role.BODY).coerceAtLeast(1)
            val em = (room * 10 / atTen).coerceIn(1, 10)
            label(scaleLabel, scale.x + 1, scale.y + (scale.height - em) / 2, room, M_TITLE, Role.BODY, em, true)
            if (scale.contains(mx.toDouble(), my.toDouble())) tooltip = zoomLabel
        }
        val name = names[c.selected]
        val title = c.title
        val inset = if (c.picked) 4 else 2
        val titleW = title.width - inset * 2
        val em = letters.fittedEm(font, name, titleW, Role.BODY, 10, 9)
        val group = if (c.selected in Geometry.LAYERS.indices) 0 else 1
        val caption = toolCaptions[group][c.task]
        val short = if (letters.width(font, caption, 8, Role.LABEL) <= titleW) caption else toolScopes[group]
        label(short, title.x + inset, title.y + 2, titleW, M_MUTED, Role.LABEL, 8, true)
        label(name, title.x + inset, title.bottom - em - 2, titleW, M_TITLE, Role.BODY, em, true)
        val source = if (c.picked) pickSource else catalog
        if (c.focus > 0f) title.reflection(g, c.focus * 1.8f)
        if (tooltip == null && title.contains(mx.toDouble(), my.toDouble()))
            tooltip = text("scope_mode", caption, source)
        if (c.picked) {
            val slack = (title.width - letters.width(font, name, em, Role.BODY)) / 2
            val l = title.x + maxOf(0, slack - 7)
            val r = title.right - maxOf(0, slack - 7)
            g.fill(l, title.y + 4, l + 1, title.y + 10, M_GOLD)
            g.fill(l, title.y + 4, l + 5, title.y + 5, M_GOLD)
            g.fill(r - 1, title.bottom - 10, r, title.bottom - 4, M_GOLD)
            g.fill(r - 5, title.bottom - 5, r, title.bottom - 4, M_GOLD)
        }
        // The dock owns both the drawing and the press/release identity of the details action.
        for (index in PREV..RESET) {
            val box = c.buttons[index]
            val hot = box.contains(mx.toDouble(), my.toDouble())
            val down = c.held == index && hot
            val enabled = c.enabled(index)
            val action: (() -> Unit)? = if (enabled) ({ c.key(toolbarKeys[index]); Unit }) else null
            val unavailable = if (!c.ready && index in OUT..RESET) cameraNotice else null
            keyboard?.bind(box, MillenniumDockAction("observing-tool:" + index, tips[index], action, unavailable),
                pointer = false)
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
            if (index == RESET) {
                if (!TerminalIcons.drawIfPresent(g, "millennium/reset_view", x - 6, y - 6, 12, ink))
                    label(labels[RESET], box.x, y - 4, box.width, ink, Role.LABEL, 8, true)
            } else if (index == OUT || index == IN) {
                val size = (if (c.wide) 5 else 4) + step
                val glyph = if (index == IN) "millennium/zoom_in" else "millennium/zoom_out"
                if (!TerminalIcons.drawIfPresent(g, glyph, x - size, y - size, size * 2, ink)) {
                    g.fill(x - size, y - 1, x + size, y + 1, ink)
                    if (index == IN) g.fill(x - 1, y - size, x + 1, y + size, ink)
                }
            } else if (!arrow(g, x, y, index == NEXT, ink))
                label(labels[index], box.x + 2, y - 5, box.width - 4, ink, Role.BODY, 10, true)
            if (keyboard?.focused(box) == true)
                TerminalActionStyle.focus(g, box.x, box.y, box.width, box.height, 5f)
            if (hot) tooltip = unavailable ?: tips[index]
        }
        val clip = c.visible
        if (clip != null) {
            g.enableScissor(clip.x, clip.y, clip.right, clip.bottom)
            try {
                val hint = inspector(g, letters, clip, mx, my)
                clip.seam(g, layout.detailsOnRight, c.reveal)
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
        val body = if (c.task == VIEW) c.viewFields else c.fields
        val font = Minecraft.getInstance().font
        var hint: Component? = null
        MillenniumGlass.draw(g, clip, if (c.dense) 4 else 1, 0f, c.reveal)
        if (c.ink < .03f) return null
        fun tint(color: Int) = (color and 0xffffff) or (((color ushr 24) * c.ink).roundToInt() shl 24)
        fun hot(cell: WorkbenchArea) = c.actionable && clip.contains(cell) && cell.contains(mx.toDouble(), my.toDouble())
        fun label(value: Component, x: Int, y: Int, w: Int, size: Int, ink: Int, role: Role = Role.BODY) {
            if (letters.ink(g, font, value, x, y, w, size, tint(ink), role) &&
                mx in x until x + w && my in y until y + size + 2) hint = value
        }
        fun centered(cell: WorkbenchArea, value: Component, ink: Int) {
            val em = if (cell.width < 40) 9 else 10
            val offset = maxOf(0, (cell.width - letters.width(font, value, em, Role.ACTION)) / 2)
            label(value, cell.x + offset, cell.y + (cell.height - em) / 2,
                cell.width - offset, em, ink, Role.ACTION)
        }
        val source = when (c.task) {
            OBJECTS -> if (c.picked) pickSource else reference
            PARAMETERS -> design
            else -> null
        }
        val headY = c.panel.y + body.x - c.panel.x + 2
        val titleEm = if (body.width < 110) 12 else 14
        val sourceWidth = source?.let { letters.width(font, it, 8, Role.LABEL) } ?: 0
        val room = if (source == null) body.width else body.width - sourceWidth - 6
        val name = names[c.selected]
        val title = when {
            c.task == VIEW -> camera
            letters.width(font, name, titleEm, Role.TITLE) <= room -> name
            else -> partLabels[c.selected]
        }
        label(title, body.x, headY, room, titleEm, M_TITLE, Role.TITLE)
        if (source != null) label(source, body.right - sourceWidth, headY + 3, sourceWidth,
            8, if (c.task == OBJECTS && c.picked) M_TITLE else M_MUTED, Role.LABEL)
        if (my < c.tasks.first().y && hint == null) hint = when (c.task) {
            OBJECTS -> if (c.picked) pickSource else pickHint
            PARAMETERS -> catalog
            else -> taskTips[c.task]
        }

        for ((i, cell) in c.tasks.withIndex()) {
            val hover = hot(cell)
            val light = c.light(TASK + i, hover)
            cell.lens(g, c.taskMotion, pressure = light.coerceAtMost(1f), ink = c.ink)
            cell.tab(g, hover, hover && c.held == TASK + i, i == c.task, tint(M_GOLD))
            cell.reflection(g, light * c.ink)
            val color = if (i == c.task || hover) M_TITLE else M_MUTED
            val title = taskLabels[i]
            val em = if (cell.width < 40) 9 else 10
            val tw = letters.width(font, title, em, Role.ACTION)
            val left = cell.x + (cell.width - tw - 13) / 2
            val marked = tw + 17 <= cell.width && TerminalIcons.drawIfPresent(
                g, taskIcons[i], left, cell.y + (cell.height - 10) / 2, 10, tint(color))
            if (marked) label(title, left + 13, cell.y + (cell.height - em) / 2, tw, em, color, Role.ACTION)
            else centered(cell, title, color)
            if (hover) hint = taskTips[i]
        }
        when (c.task) {
            OBJECTS -> {
                val stroke = tint(M_RULE)
                for ((i, cell) in c.parts.withIndex()) {
                    val allowed = c.installed(i)
                    val hover = hot(cell) && allowed
                    val active = i == c.selected
                    val color = if (active && c.picked) M_TITLE else if (active) M_GOLD else M_MUTED
                    val light = c.light(PART + i, hover)
                    cell.lens(g, c.partMotion, pressure = light.coerceAtMost(1f), ink = c.ink)
                    cell.reflection(g, light * c.ink)
                    if (hover && !active) cell.tab(g, true, c.held == PART + i, false)
                    val mid = cell.y + cell.height / 2
                    // Structure order, not a live load display. A filled contact and a hollow
                    // reference are distinct even when highlights are disabled.
                    val node = cell.x + 5
                    g.fill(node, cell.y + 1, node + 1, cell.bottom, stroke)
                    g.fill(node, mid, node + 5, mid + 1, stroke)
                    val mark = tint(color)
                    g.fill(node - 2, mid - 2, node + 3, mid - 1, mark)
                    g.fill(node - 2, mid + 2, node + 3, mid + 3, mark)
                    g.fill(node - 2, mid - 1, node - 1, mid + 2, mark)
                    g.fill(node + 2, mid - 1, node + 3, mid + 2, mark)
                    if (active && c.picked) g.fill(node - 1, mid - 1, node + 2, mid + 2, mark)
                    val x = cell.x + 12
                    val room = cell.right - x - 4
                    val em = if (cell.width < 58) 9 else 10
                    val radius = readings[i].first().second
                    val rw = letters.width(font, radius, 9, Role.LABEL)
                    val nw = letters.width(font, names[i], em, Role.BODY)
                    val textColor = if (active || hover) M_TITLE else M_MUTED
                    if (nw + rw + 8 <= room) {
                        label(names[i], x, mid - em / 2, nw, em, textColor)
                        label(radius, cell.right - rw - 4, mid - 4, rw, 9, M_MUTED, Role.LABEL)
                    } else label(if (nw <= room) names[i] else partLabels[i], x, mid - em / 2, room, em, textColor)
                    if (hot(cell)) hint = if (allowed) names[i] else text("scope_mode", names[i], absent)
                }
            }
            PARAMETERS -> {
                // The fixed edge scale uses the maximum design radius for every part; there is no
                // telemetry on this axis. Keep the ruler lighter than the number at either scale.
                val rail = body.right - 4
                val topTick = body.y + 4
                val bottomTick = body.bottom - 4
                val stroke = tint(M_RULE)
                g.fill(rail, topTick, rail + 1, bottomTick + 1, stroke)
                for (tick in 0..6) {
                    val y = topTick + (bottomTick - topTick) * tick / 6
                    g.fill(rail - if (tick % 3 == 0) 5 else 3, y, rail, y + 1, stroke)
                }
                val radius = markerRadii[c.selected]
                val yMark = observationRadiusMark(topTick, bottomTick, radius, outerRadius)
                val shade = tint(if (c.picked) M_TITLE else M_GOLD)
                g.fill(rail - 7, yMark, rail + 2, yMark + 1, shade)
                g.fill(rail - 3, yMark - 2, rail, yMark + 3, shade)
                if (mx in rail - 9 until body.right && my in body.y until body.bottom) hint = rulerTip
                val right = rail - 11
                val width = right - body.x
                val rows = readings[c.selected]
                val stride = body.height / rows.size
                val large = stride >= 37
                for ((i, row) in rows.withIndex()) {
                    val (caption, value) = row
                    val top = body.y + i * stride
                    val em = letters.fittedEm(font, value, width, Role.BODY, if (i == 0 && large) 15 else if (large) 13 else 10, 9)
                    val numberWidth = letters.width(font, value, em, Role.BODY)
                    val stack = large || letters.width(font, caption, 9, Role.LABEL) + numberWidth + 4 > width
                    val y = top + (stride - em - if (stack) 10 else 0) / 2
                    if (i > 0) g.fill(body.x, top, right, top + 1, stroke)
                    label(caption, body.x, y, if (stack) width else width - numberWidth - 4, 9, M_MUTED, Role.LABEL)
                    label(value, if (stack) body.x else right - numberWidth, y + if (stack) 10 else 0,
                        if (stack) width else numberWidth, em, M_TITLE)
                }
            }
            VIEW -> {
                // No controls in this card; the fixed toolbar remains the single mouse target.
                val step = body.height / cameraActions.size
                for (i in cameraActions.indices) {
                    val y = body.y + i * step
                    val key = cameraInputs[i]
                    val keyWidth = letters.width(font, key, 9, Role.LABEL)
                    val keyX = body.right - keyWidth - 6
                    val textY = y + (step - 9) / 2
                    val badge = WorkbenchArea(keyX - 5, textY - 2, keyWidth + 10, 13)
                    badge.plate(g, tint(0x3b536885), tint(0x66778cab))
                    label(cameraActions[i], body.x, textY, badge.x - body.x - 4, 9, if (c.ready) M_TITLE else M_MUTED)
                    label(key, keyX, textY, keyWidth, 9, if (c.ready) M_GOLD else M_MUTED, Role.LABEL)
                    if (my in y until y + step && mx in body.x until body.right)
                        hint = if (c.ready) cameraTips[i] else cameraNotice
                }
            }
        }
        return hint
    }

    // Bracket the selected component's geometric envelope, not a fixed screen-centre ring.
    // Let the foreground cover a bracket in place: relocating it during a reveal would move pixels
    // outside the changing mask. The underlying scene texture never contains any of these HUD marks.
    private fun drawMarker(g: GuiGraphics, layout: MillenniumLayout, c: ObservationControls) {
        val area = c.scene
        val radius = markerRadii[c.selected]
        val distance = MillenniumOptics.DISTANCE
        MillenniumOptics.project(markerProjection, area.width.toFloat() / area.height, area.previewZoom(c.shownZoom))
        val extent = (.5f * area.width * markerProjection.m00() * radius /
            sqrt(distance * distance - radius * radius)).roundToInt()
        val x = area.x + area.width / 2
        val y = area.y + area.height / 2
        val pointerArea = c.model
        if (!pointerArea.contains(x.toDouble(), y.toDouble())) return
        val length = if (extent < 18) 3 else 5
        val boost = maxOf(c.glint, c.focus)
        val reach = (boost * if (c.wide) 9 else 5).roundToInt()
        val shade = if (c.picked) M_TITLE else M_GOLD
        fun free(mark: WorkbenchArea) = pointerArea.contains(mark) &&
            !layout.modelBlocked(mark.x.toDouble(), mark.y.toDouble()) &&
            !layout.modelBlocked((mark.right - 1).toDouble(), (mark.bottom - 1).toDouble())
        for (side in -1..1 step 2) {
            val margin = if (side < 0) pointerArea.x else pointerArea.right - 1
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

    /** The research board borrows the local scene without moving the user's observation camera. */
    fun researchBackdrop(area: WorkbenchArea, partial: Float, snapshot: Snapshot?, showModel: Boolean) {
        val frame = if (showModel) area.copy(y = area.y - area.height / 20) else area
        pass.present(frame, .02f, .20f, area.previewZoom(1.04f), partial,
            snapshot?.millenniumOperation() == "working", MillenniumGlass.reduceMotion,
            MillenniumGlass.effectiveQuality,
            allowModel = showModel && snapshot?.let { it.formed() && !it.unloaded() } == true,
            route = MillenniumOpsPage.CONTROL, readTone = .15f)
    }

    fun workbench(area: WorkbenchArea, partial: Float, sample: Snapshot?, stale: Boolean,
                  camera: MillenniumBenchCamera, preview: Int): Boolean {
        val liveGrade = sample.liveModelGrade(stale)
        val reduced = MillenniumGlass.reduceMotion
        val grade = when (preview) {
            0 -> liveGrade
            in 1..6 -> preview
            else -> 0
        }
        val pose = camera.pose(System.nanoTime(), reduced, grade)
        val available = pass.present(area, pose.yaw, pose.pitch, area.previewZoom(pose.zoom), partial,
            preview == 0 && sample?.millenniumOperation() == "working", reduced, MillenniumGlass.effectiveQuality,
            allowModel = grade > 0, previewGrade = preview, isolate = camera.isolate, liveGrade = liveGrade)
        // A design plate is independent of the host's operating state. Sky alone cannot own a drag.
        previewState = if (preview != 0 && !available) "failed" else sample.millenniumPreviewState(stale, pass.failed)
        if (!available) camera.finish(true)
        return available
    }

    /** One presentation before any foreground on all eight pages. No tool or panel owns a camera. */
    fun backdrop(layout: MillenniumLayout, partial: Float, working: Boolean = false,
                 snapshot: Snapshot? = null, stale: Boolean = false, page: MillenniumOpsPage = MillenniumOpsPage.OVERVIEW) {
        controls.arrange(layout)
        if (!stale) snapshot?.research()?.work()?.let { controls.installedGrade(it.grade()) }
        val reduced = MillenniumGlass.reduceMotion
        val quality = MillenniumGlass.effectiveQuality
        val tone = if (MillenniumSky.canTemper()) page.readTone(snapshot, stale, quality) else 0f
        val grade = snapshot.liveModelGrade(stale)
        val active = page.hasModel && grade > 0
        val area = controls.sceneFrame(System.nanoTime(), reduced, page, passive = tone > 0f)
        val available = pass.present(area, controls.shownYaw, controls.shownPitch, area.previewZoom(controls.shownZoom),
            partial, working, reduced, quality, controls.opticalTarget, active || tone > 0f, controls.wave,
            controls.glint, route = page, pickArea = if (page == MillenniumOpsPage.OBSERVATION) controls.model else null,
            readTone = tone, liveGrade = grade)
        if (page.hasModel) controls.present(available)
        previewState = snapshot.millenniumPreviewState(stale, pass.failed)
    }

    fun selectPart(layout: MillenniumLayout, index: Int) {
        controls.arrange(layout)
        controls.selectPart(index)
    }

    fun bookmark() = controls.bookmark()
    fun restore(bookmark: ObservationControls.Bookmark) = controls.restore(bookmark)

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
    fun coversWindow(w: Int, h: Int) = pass.coversWindow(w, h)
    val failed get() = pass.failed
    fun switchPage() {
        controls.resize(transfer = true)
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
