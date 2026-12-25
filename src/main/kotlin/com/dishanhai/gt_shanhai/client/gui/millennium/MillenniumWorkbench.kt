package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalActionStyle
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalIcons
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalTypography
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalTypography.Role
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumGeometry
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTelemetry.Snapshot
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterTerminalGlyphs
import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea
import com.dishanhai.sh_better_ui.client.gui.scaled.InterruptibleAnimation
import com.dishanhai.sh_better_ui.client.gui.scaled.InterruptibleAnimation.BlendCurve.SMOOTHSTEP
import com.dishanhai.sh_better_ui.client.gui.scaled.Spring
import com.mojang.blaze3d.systems.RenderSystem
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt

internal fun wb(id: String, vararg args: Any) =
    Component.translatable("gt_shanhai.millennium.ui.bench." + id, *args)

internal fun benchGlyph(g: GuiGraphics, icon: String, box: WorkbenchArea, side: Int, ink: Int) {
    val x = box.x + (box.width - side) / 2
    val y = box.y + (box.height - side) / 2
    if (icon.startsWith("millennium/")) TerminalIcons.drawIfPresent(g, icon, x, y, side, ink)
    else StarLifterTerminalGlyphs.drawResource(g, "/assets/gt_shanhai/textures/gui/star_lifter/$icon.svg",
        x, y, side, side, ink, 0f)
}

private val starArt = (1..6).map { ResourceLocation("gt_shanhai", "textures/gui/millennium/star_$it.png") }

internal fun drawMillenniumStar(g: GuiGraphics, box: WorkbenchArea, grade: Int) {
    val image = starArt.getOrNull(grade - 1) ?: return
    val size = minOf(box.width, box.height)
    if (size < 1) return
    g.flush()
    RenderSystem.enableBlend()
    RenderSystem.defaultBlendFunc()
    g.blit(image, box.x + (box.width - size) / 2, box.y + (box.height - size) / 2, size, size,
        0f, 0f, 128, 128, 128, 128)
    RenderSystem.disableBlend()
}

/** Model viewport in both pages, independent of the inspection camera and of the installed grade. */
internal class MillenniumBenchCamera {
    private val home = MillenniumCameraPose(.38f, -.385f, 1.12f)
    private var yaw = home.yaw
    private var pitch = home.pitch
    var zoom = home.zoom
        private set
    var isolate = 0
        private set
    var grid = false
    var spinning = false
    private var stamp = Long.MIN_VALUE
    private val turn = InterruptibleAnimation(Spring.PANEL, 1f)
    private val lens = InterruptibleAnimation(Spring.STAGGER)
    private var fromYaw = yaw
    private var fromPitch = pitch
    private var arc = 0f
    private var targetZoom = zoom
    private var origin: MillenniumCameraPose? = null
    private var x = 0.0
    private var y = 0.0
    val dragging get() = origin != null
    fun rotating(reduced: Boolean) = spinning && !reduced

    fun begin(mx: Double, my: Double) {
        if (dragging || !mx.toFloat().isFinite() || !my.toFloat().isFinite()) return
        // Take over the last displayed frame, including an interrupted return or zoom.
        turn.snapTo(1f)
        lens.snapTo(ln(zoom))
        targetZoom = zoom
        origin = MillenniumCameraPose(yaw, pitch, zoom)
        x = mx
        y = my
    }

    fun drag(mx: Double, my: Double) {
        val from = origin ?: return
        val nextYaw = from.yaw + ((mx - x) * .012).toFloat()
        val nextPitch = from.pitch + ((my - y) * .012).toFloat()
        if (!nextYaw.isFinite() || !nextPitch.isFinite()) return finish(true)
        yaw = nextYaw
        pitch = nextPitch.coerceIn(-1.55f, 1.55f)
    }

    fun release(mx: Double, my: Double, cameraReady: Boolean, cancel: Boolean) {
        val restore = cancel || !cameraReady
        if (!restore) drag(mx, my)
        finish(restore)
    }

    fun finish(cancel: Boolean) {
        if (cancel) origin?.let {
            yaw = it.yaw
            pitch = it.pitch
            zoom = it.zoom
            targetZoom = it.zoom
            turn.snapTo(1f)
            lens.snapTo(ln(zoom))
        }
        origin = null
    }

    fun magnify(delta: Double) {
        if (dragging || !delta.isFinite()) return
        val next = (targetZoom + delta.coerceIn(-1.0, 1.0).toFloat() * .10f).coerceIn(.55f, 2.3f)
        if (next != targetZoom) aim(next, 145)
    }

    private fun aim(next: Float, duration: Long) {
        targetZoom = next
        lens.snapTo(ln(zoom))
        if (zoom != next && stamp != Long.MIN_VALUE)
            lens.blendTo(ln(next), stamp / 1_000_000L, 0, duration, SMOOTHSTEP)
    }

    fun reset() {
        fromYaw = yaw
        fromPitch = pitch
        arc = Math.IEEEremainder((home.yaw - yaw).toDouble(), Math.TAU).toFloat()
        turn.snapTo(0f)
        if (stamp == Long.MIN_VALUE) {
            yaw = home.yaw
            pitch = home.pitch
        } else if (arc != 0f || pitch != home.pitch) {
            turn.blendTo(1f, stamp / 1_000_000L, 0, 245L, SMOOTHSTEP)
        }
        aim(home.zoom, 245)
    }

    fun focus(layer: Int) {
        if (layer !in 0..4 && layer != 6) return
        // The core's optical scale would crop the full assembly. Ease within the
        // new layer's own framing as soon as its geometry is selected.
        if (layer != isolate) zoom = home.zoom * .84f
        isolate = layer
        reset()
    }

    fun pose(now: Long, reduced: Boolean, grade: Int): MillenniumCameraPose {
        val t = now / 1_000_000L
        if (turn.running()) {
            if (reduced) turn.finish()
            val amount = if (turn.running()) turn.sample(t) else 1f
            yaw = if (turn.running()) fromYaw + arc * amount else home.yaw
            pitch = if (turn.running()) fromPitch + (home.pitch - fromPitch) * amount else home.pitch
        } else if (rotating(reduced) && !dragging && stamp != Long.MIN_VALUE)
            yaw += (now - stamp).coerceIn(0, 100_000_000L) * 1.7e-10f
        if (reduced) lens.finish() else if (lens.running()) lens.sample(t)
        zoom = if (lens.running()) exp(lens.value()) else targetZoom
        stamp = now
        // A missing or stale sample says nothing about which shells are still installed.
        if (grade in 1..6 && isolate in 1..4 && isolate > grade) isolate = 0
        val scale = when (isolate) {
            6 -> 79f / MillenniumGeometry.CORE_RADIUS
            in 1..4 -> 108f / MillenniumGeometry.LAYERS[isolate - 1].radius()
            // Deployed radiator tips need additional space above the KPI strip. Grade VI
            // already fits its inclined belts in the shared projection pass.
            else -> when (grade) {
                5 -> .78f
                6 -> .81f
                else -> .96f
            }
        }
        return MillenniumCameraPose(yaw, pitch, zoom * scale)
    }
}

/** The same rectangles bound the glass, pointer targets and keyboard focus.
 * Lose the percentage before dropping the observation shortcut in narrow views. */
internal class MillenniumCameraStrip(area: WorkbenchArea, compact: Boolean, grade: Int, upgrade: Boolean) {
    val side = if (compact) 16 else (10 + area.height / 36).coerceIn(16, 20)
    val layers = grade.coerceIn(0, 4)
    // Reserve clickable controls first. A percentage label must never displace
    // the assembly, star or installed shell selectors at large GUI scales.
    val parts = !upgrade && area.width >= side * (8 + layers) + 6
    private val reserved = if (parts) side * (8 + layers) + 6 else side * 6 + 4
    val percent = if (area.width - reserved >= 35) 35 else 0
    val observe = area.width >= side * 6 + 4
    private val zoomWidth = when {
        observe -> 3 * side + percent
        area.width >= side * 3 + 4 -> 2 * side
        else -> 0
    }
    val group = when {
        parts -> 5 + layers
        area.width >= zoomWidth + side * 3 + 4 -> 3
        else -> 1
    }
    val tools = area.copy(width = group * side, height = side)
    val zoom = area.copy(x = area.right - zoomWidth, width = zoomWidth, height = side)

    fun toolsVisible(cover: WorkbenchArea?) = cover?.overlaps(tools) != true
    fun zoomVisible(cover: WorkbenchArea?) = zoom.width > 0 && cover?.overlaps(zoom) != true
}

internal class MillenniumBenchFrame(val a: MillenniumLayout, val g: GuiGraphics, val type: TerminalTypography,
                                    val mx: Int, val my: Int, val dock: MillenniumDock?,
                                    private val touch: MillenniumMotion.Touch? = null,
                                    private val cover: WorkbenchArea? = null,
                                    val cameraReady: Boolean = true, val cameraNotice: Component? = null) {
    val font = Minecraft.getInstance().font
    var hint: Component? = null
    val compact = !a.sideBySide
    private var clip: WorkbenchArea? = null
    fun clipped(area: WorkbenchArea, paint: () -> Unit) {
        val prior = clip
        clip = area
        try { area.clipped(g, paint) } finally { clip = prior }
    }
    fun hot(box: WorkbenchArea) = dock != null && box.contains(mx.toDouble(), my.toDouble()) &&
        clip?.contains(mx.toDouble(), my.toDouble()) != false
    fun text(box: WorkbenchArea, label: Component, color: Int = M_TEXT, em: Int = 10,
             role: Role = Role.BODY, center: Boolean = false, right: Boolean = false) {
        if (box.width < 1 || box.height < 1 || clip?.overlaps(box) == false) return
        val size = type.fittedEm(font, label, box.width, role, em, 8)
        if (type.cellInk(g, font, label, box, size, color, role, center, right) && hot(box)) hint = label
    }

    fun action(box: WorkbenchArea, id: String, caption: Component, selected: Boolean = false,
               primary: Boolean = false, icon: String? = null, label: Component? = null, run: (() -> Unit)?) {
        if (box.width < 1 || box.height < 1) return
        val hover = hot(box)
        dock?.bind(box, MillenniumDockAction(id, caption, run))
        val down = dock?.down(box) == true
        val light = touch?.value("bench:$id", hover && run != null, down) ?: if (hover) 1f else 0f
        val ink = when {
            run == null -> M_MUTED
            primary -> M_SURFACE
            selected -> M_GOLD
            hover -> M_TITLE
            else -> M_TEXT
        }
        if (primary && run != null) box.primary(g, hover, down, light)
        else if (selected || hover || down || primary || light > .01f) box.control(g, hover, down, selected, light)
        if (icon != null) benchGlyph(g, icon, box, minOf(12, box.height - 5), ink)
        else text(box.inset(2), label ?: caption, ink, if (compact || box.height <= 18) 9 else 10, Role.ACTION, center = true)
        if (dock?.focused(box) == true) TerminalActionStyle.focus(g, box.x, box.y, box.width, box.height, 4f)
        if (hover) hint = caption
    }

    fun paragraph(box: WorkbenchArea, msg: Component, color: Int = M_MUTED, lines: Int = 2): Int {
        val parts = type.wrap(font, msg, box.width, 9)
        val count = minOf(lines, parts.size)
        val limit = clip
        for (i in 0 until count) {
            val y = box.y + i * 12
            if (limit != null && (y + 12 <= limit.y || y >= limit.bottom)) continue
            type.inkRow(g, font, parts[i], box.x, y, color, 9)
        }
        if (hot(box.copy(height = count * 12))) hint = msg
        return count * 12
    }

    fun readings(sample: Snapshot?, stale: Boolean, reveal: Float = 1f, close: () -> Unit) {
        val view = a.foreground
        val width = minOf(342, view.width - 16)
        val height = minOf(if (g.guiHeight() >= 480) 228 else 212, view.height - 4)
        val panel = WorkbenchArea(view.x + (view.width - width) / 2, view.y + (view.height - height) / 2, width, height)
        val t = if (MillenniumGlass.reduceMotion) 1f else reveal.coerceIn(0f, 1f)
        val shade = if (MillenniumGlass.reduceTransparency) 1f else t
        g.fill(0, 0, g.guiWidth(), g.guiHeight(), ((92 + 92 * shade).roundToInt() shl 24) or 0x050d19)
        MillenniumGlass.draw(g, panel, 3, 0f, .80f + .20f * shade)
        val body = panel.inset(7)
        val head = body.copy(height = 20)
        benchGlyph(g, "millennium/data", head.copy(width = 15), 13, M_GOLD)
        text(head.copy(x = head.x + 19, width = head.width - 73), Component.translatable("gt_shanhai.millennium.ui.readings.report"),
            M_TITLE, 12, Role.TITLE)
        action(head.copy(x = head.right - 52, width = 52), "gt:back", techText("up"), run = close)
        val mid = head.x + head.width / 2
        val left = head.x + ((mid - head.x) * (1f - t)).roundToInt()
        g.fill(left, head.bottom, head.right - (left - head.x), head.bottom + 1, M_RULE)
        if (sample == null || stale) {
            text(body, techText(if (stale) "stale" else "refresh"), M_WARN, center = true)
            return
        }
        val pitch = (body.height - 22) / 8
        var row = 0
        fun line(key: String, value: Component) {
            // A pair always appears together. Do not interpolate numbers, move the close
            // action or let a hidden row produce a tooltip over another service.
            val index = row++
            val ink = millenniumReadingInk(t, index)
            if (ink < .05f) return
            val box = body.copy(y = head.bottom + 2 + index * pitch, height = pitch)
            val first = box.copy(width = box.width * 44 / 100)
            val alpha = (ink * 255f).roundToInt() shl 24
            val tone = when (index) { 4 -> M_GOLD; 5, 6 -> M_GOOD; else -> M_TITLE }
            val hover = hot(box)
            if (hover || index % 2 == 0) g.fill(box.x, box.y, box.right, box.bottom,
                ((ink * if (hover) 82f else 28f).roundToInt() shl 24) or 0x536595)
            if (hover) g.fill(box.x, box.y + 2, box.x + 2, box.bottom - 2, tone)
            text(first.copy(x = first.x + 5, width = first.width - 6), millenniumWorkLabel(key),
                (M_MUTED and 0xffffff) or alpha, 9)
            text(box.copy(x = first.right, width = box.right - first.right - 4), value,
                (tone and 0xffffff) or alpha, 10, right = true)
        }
        line("permission", Component.translatable("gt_shanhai.millennium.ui.readings." +
            if (sample.enabled()) "enabled" else "disabled"))
        line("mode", millenniumModeName(sample.mode()))
        line("batch_mode", sample.job()?.let { millenniumModeName(it.mode()) } ?: millenniumWorkLabel("no_batch"))
        line("batch", sample.job()?.let { millenniumWorkLabel("progress", it.progress(), it.duration()) }
            ?: millenniumWorkLabel("no_batch"))
        line("power_limit", quantity(sample.maxVoltage(), "eut"))
        line("available", quantity(sample.available(), "cwu"))
        line("capacity", quantity(sample.capacity(), "cwu"))
        line("observations", if (sample.research().techIssue(false) == null)
            millenniumWorkLabel("points_unit", sample.research().current().points()) else millenniumWorkLabel("unknown"))
    }

    fun camera(area: WorkbenchArea, view: MillenniumBenchCamera, grade: Int, upgrade: Boolean,
               observe: () -> Unit) {
        val strip = MillenniumCameraStrip(area, compact, grade, upgrade)
        val h = strip.side
        if (!area.contains(strip.tools)) return
        if (!cameraReady) {
            val eye = WorkbenchArea(area.right - h, area.y, h, h)
            if (cover?.overlaps(eye) != true) {
                eye.glass(g, true)
                action(eye, "camera:observe", wb("observe"), icon = "millennium/observe", run = observe)
            }
            val status = cameraNotice ?: Component.translatable("gt_shanhai.millennium.ui.observation.failed")
            val height = minOf(h + 6, area.height - h - 3)
            if (height < 12) return
            val width = minOf(area.width, type.width(font, status, 10, Role.BODY) + 20)
            val box = WorkbenchArea(area.x + (area.width - width) / 2,
                maxOf(eye.bottom + 3, area.y + (area.height - height) / 2), width, height)
            if (cover?.overlaps(box) != true) {
                box.glass(g, true)
                text(box.inset(3), status, M_TITLE, center = true)
            }
            return
        }
        if (view.grid) {
            val step = (area.width / 12).coerceAtLeast(18)
            for (x in area.x until area.right step step) g.fill(x, area.y, x + 1, area.bottom, 0x23b1b7ec)
            for (y in area.y until area.bottom step step) g.fill(area.x, y, area.right, y + 1, 0x23b1b7ec)
        }
        var left = area.x
        fun tool(id: String, icon: String, active: Boolean, task: () -> Unit) {
            val box = WorkbenchArea(left, area.y, h, h)
            action(box, "camera:$id", wb(id), active, icon = icon, run = task)
            left += h
        }
        // The settings sheet can intersect just the last digits of the zoom label.
        // Withhold both paint and focus targets for the covered group, without reflow.
        if (strip.toolsVisible(cover)) {
            strip.tools.glass(g, true)
            tool("reset", "fit", false, view::reset)
            if (strip.group >= 3) {
                if (MillenniumGlass.reduceMotion) {
                    val disabled = wb("rotate").append(" · ").append(Component.translatable("gt_shanhai.star_lifter.terminal.motion.reduced"))
                    action(WorkbenchArea(left, area.y, h, h), "camera:rotate", disabled, icon = "play", run = null)
                    left += h
                } else {
                    tool("rotate", if (view.spinning) "pause" else "play", view.spinning) { view.spinning = !view.spinning }
                }
                tool("grid", "machine_parts", view.grid) { view.grid = !view.grid }
            }
            if (strip.parts) {
                tool("assembly", "overview", view.isolate == 0) { view.focus(0) }
                tool("star", "star", view.isolate == 6) { view.focus(6) }
                for (level in 1..strip.layers) {
                    action(WorkbenchArea(left, area.y, h, h), "camera:$level",
                        techText("step.$level", gradeNumber(level)), view.isolate == level,
                        label = Component.literal(gradeNumber(level))) { view.focus(level) }
                    left += h
                }
            }
        }
        if (!strip.zoomVisible(cover)) return
        left = strip.zoom.x
        strip.zoom.glass(g, true)
        tool("out", "millennium/zoom_out", false) { view.magnify(-1.0) }
        if (strip.percent > 0) {
            text(WorkbenchArea(left, area.y, strip.percent, h), millenniumWorkLabel("percent", (view.zoom * 100).roundToInt()),
                M_MUTED, 9, Role.FIGURE, true)
            left += strip.percent
        }
        tool("in", "millennium/zoom_in", false) { view.magnify(1.0) }
        if (strip.observe) tool("observe", "millennium/observe", false, observe)
    }
}
