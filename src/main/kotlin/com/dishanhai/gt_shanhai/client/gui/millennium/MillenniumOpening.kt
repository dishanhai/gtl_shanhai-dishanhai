package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.client.branding.BrandAnimation
import com.dishanhai.gt_shanhai.client.branding.BrandClient
import com.dishanhai.gt_shanhai.client.branding.BrandLines
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalIcons
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalTypography
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalTypography.Role
import com.dishanhai.gt_shanhai.common.branding.BrandRegistry
import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.renderer.RenderType
import net.minecraft.network.chat.Component
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

internal val MillenniumLayout.terminalEmblem: WorkbenchArea
    get() {
        val side = if (stacked) 13 else minOf(20, bar.height - 12)
        val room = if (stacked) header.height else bar.height - 6
        return WorkbenchArea(header.x, header.y + (room - side) / 2, side, side)
    }

/** One overlay on the live terminal. No second screen, camera, menu or simulated machine checks. */
internal class MillenniumOpening {
    var layout: MillenniumLayout? = null
    var status: Component? = null
    private val letters = TerminalTypography.forMillennium()
    private val group = BrandRegistry.GROUP.label()
    private val project = Component.translatable("gt_shanhai.millennium.ui.opening.title")
    private val skip = Component.translatable("gt_shanhai.millennium.ui.opening.skip")
    private val station = Component.translatable("gt_shanhai.millennium.ui.shell.station_title")

    /** Absolute cues keep the two marks and the real header registered through stalls and resizes. */
    internal class Frame(width: Int, height: Int, elapsedMs: Long, layout: MillenniumLayout?) {
        private val time = elapsedMs.coerceIn(0L, DURATION_MS).toFloat()
        fun cue(start: Int, end: Int) = BrandAnimation.ease((time - start) / (end - start))
        val progress = time / DURATION_MS
        val cover = 1f - cue(2280, 2780)
        private val split = cue(560, 1150)
        val title = cue(900, 1240) * (1f - cue(2050, 2320))
        val reading = cue(1240, 1560) * (1f - cue(2020, 2260))
        val groupInk = 1f - cue(1940, 2240)
        val transfer = cue(2170, 2710)
        val mark = cue(730, 1030) * (1f - cue(2430, 2630))
        val icon = cue(2430, 2630) * (1f - cue(2710, DURATION_MS.toInt()))

        private val notice = layout?.notice
        val span = if (notice != null && notice.bottom > height * .21f) notice.x else width
        val cx = span * .5f
        val cy = height * .39f
        val side = minOf(span * .34f, height * .30f, 136f)
        val groupX = cx - split * side * .60f
        val captionY = (cy + side * .63f).roundToInt()
        val titleEm = (height / 15).coerceIn(16, 30)
        val statusY = captionY + titleEm + 9
        val skipY = height - 25

        private val home = layout?.takeUnless { it.deferHeader }?.terminalEmblem
        private val startX = cx + side * .60f
        val size = side + ((home?.width?.toFloat() ?: side) - side) * transfer
        val x = startX + ((home?.let { it.x + it.width * .5f } ?: startX) - startX) * transfer
        val y = cy + ((home?.let { it.y + it.height * .5f } ?: cy) - cy) * transfer
    }

    fun draw(g: GuiGraphics, width: Int, height: Int, elapsedMs: Long) {
        if (elapsedMs >= DURATION_MS || MillenniumGlass.reduceMotion) return
        val frame = Frame(width, height, elapsedMs, layout)
        val pose = g.pose()
        g.flush()
        pose.pushPose()
        try {
            // The shell is at 800 and native tooltips can add another 400.
            pose.translate(0f, 0f, 1250f)
            if (frame.cover > 0f) {
                g.fillGradient(0, 0, width, height, color(0x070a16, frame.cover), color(0x0d162a, frame.cover))
                sky(g, frame, width, height)
            }
            if (frame.groupInk > 0f) {
                BrandClient.drawAnimated(g, BrandRegistry.GROUP, frame.groupX - frame.side * .5f,
                    frame.cy - frame.side * .5f, frame.side, frame.cue(0, 740), frame.groupInk)
            }
            if (frame.mark > 0f) astrolabe(g, frame)
            g.flush()
            if (frame.icon > 0f) {
                val size = frame.size.roundToInt()
                TerminalIcons.drawIfPresent(g, "millennium/system", (frame.x - size * .5f).roundToInt(),
                    (frame.y - size * .5f).roundToInt(), size, color(M_WARN, frame.icon))
            }
            captions(g, frame)
            g.flush()
        } finally {
            pose.popPose()
        }
    }

    private fun captions(g: GuiGraphics, f: Frame) {
        val font = Minecraft.getInstance().font
        val room = f.span - 18
        fun caption(text: Component, top: Int, preferred: Int, role: Role, rgb: Int, opacity: Float) {
            // Font treats alpha below four as opaque.
            if (opacity < .02f || room <= 0) return
            val em = letters.fittedEm(font, text, room, role, preferred, 9)
            val width = letters.width(font, text, em, role).coerceAtMost(room)
            val left = (f.span - width) / 2
            letters.draw(g, font, text, left, top, f.span - left - 9, em, color(rgb, opacity), role)
        }
        caption(group, f.captionY, minOf(f.titleEm, 18), Role.TITLE, M_TITLE,
            f.cue(130, 460) * (1f - f.cue(680, 900)))
        caption(project, f.captionY, f.titleEm, Role.TITLE, M_TITLE, f.title)
        if (f.reading > 0f && f.statusY + 16 < f.skipY) {
            val headline = status?.let {
                val full = Component.translatable("gt_shanhai.millennium.ui.shell.nav_tip", station, it)
                if (letters.width(font, full, 9, Role.BODY) <= room) full else it
            } ?: station
            caption(headline, f.statusY, 11, Role.BODY, M_ACCENT, f.reading)
        }
        caption(skip, f.skipY, 10, Role.LABEL, M_TEXT, f.cue(0, 190) * (1f - f.cue(2170, 2460)))
    }

    private fun sky(g: GuiGraphics, f: Frame, width: Int, height: Int) {
        val light = (.45f + .55f * f.cue(0, 760)) * f.cover
        glow(g, f.cx, f.cy, height * .94f, height * .65f, 0x564887, .35f * light)
        glow(g, f.groupX, f.cy, f.side, f.side, 0x468bbc, .16f * light * f.groupInk)
        val lines = BrandLines(g)
        for (star in stars) {
            val x = star.x * width
            val y = star.y * height
            val brightness = .65f + .35f * sin(star.x * 28f + f.progress * 5f)
            val ink = color(0xc7daff, light * brightness * star.strength)
            val radius = star.strength * .87f
            lines.line(x - radius, y, x + radius, y, radius * 1.5f, ink)
            if (star.strength > .83f) spark(lines, x, y, radius * 3.2f, ink)
        }
        // Short light trails frame the pair without passing through the lettering.
        val extent = f.cue(450, 1570) * (1f - f.cue(1920, 2300))
        val end = minOf(f.side * 1.8f, f.cx - 9f)
        for (direction in -1..1 step 2) {
            val from = f.side * 1.15f
            if (end <= from) continue
            val x = f.cx + direction * (from + extent * (end - from))
            lines.line(f.cx + direction * from, f.cy, x, f.cy, .65f, color(M_ACCENT, .47f * extent))
            spark(lines, x, f.cy, 2.7f * extent, color(M_WARN, extent))
        }
    }

    private fun astrolabe(g: GuiGraphics, f: Frame) {
        val size = f.size
        val x = f.x
        val y = f.y
        val alpha = f.mark
        val ignite = f.cue(760, 1210)
        val flare = ignite * (1f - f.cue(1210, 1770))
        glow(g, x, y, size * .81f, size * .81f, 0x8d79ff, .31f * alpha)
        glow(g, x, y, size * .26f, size * .26f, 0xffb88c, (.45f + flare * .3f) * alpha)
        glow(g, x, y, size * (.12f + flare * .05f), size * .09f, 0xfff2cb, alpha)
        val lines = BrandLines(g)
        val shell = f.cue(800, 1540)
        val orbit = f.cue(980, 1860)
        val stroke = maxOf(.8f, size * .018f)
        val edge = color(M_ACCENT, alpha)
        val gold = color(M_WARN, alpha)
        val white = color(M_TITLE, alpha)
        // Two opposed polar arcs and the inclined equator build from the centre outwards.
        for (pole in 0..1) {
            val start = pole * SEGMENTS / 2
            trace(lines, circle, start + 2, shell * (SEGMENTS / 2 - 4), x, y, size * .34f, stroke, edge)
            trace(lines, circle, start + 5, shell * (SEGMENTS / 2 - 10), x, y, size * .30f,
                stroke * .5f, color(M_ACCENT, alpha * .62f))
        }
        trace(lines, meridian, 0, shell * SEGMENTS, x, y, size * .34f, stroke * .61f,
            color(M_TITLE, alpha * .72f))
        trace(lines, equator, 0, orbit * SEGMENTS, x, y, size * .49f, stroke, gold)
        val turn = f.cue(1180, 2190)
        val starX = x + size * .34f
        val starY = y - size * .37f
        spark(lines, starX, starY, size * .112f * turn, gold)
        spark(lines, x, y, size * (.109f + .045f * flare) * ignite, white)
    }

    /** Radial falloff in the current GUI batch. No temporary target or per-frame texture uploads. */
    private fun glow(g: GuiGraphics, x: Float, y: Float, rx: Float, ry: Float, rgb: Int, opacity: Float) {
        val matrix = g.pose().last().pose()
        val buffer = g.bufferSource().getBuffer(RenderType.gui())
        val center = color(rgb, opacity)
        for (i in 0 until SEGMENTS step 4) {
            val a = circle[i]
            val b = circle[(i + 4) % SEGMENTS]
            buffer.vertex(matrix, x, y, 0f).color(center).endVertex()
            buffer.vertex(matrix, x + rx * b.x, y + ry * b.y, 0f).color(rgb).endVertex()
            buffer.vertex(matrix, x + rx * a.x, y + ry * a.y, 0f).color(rgb).endVertex()
            buffer.vertex(matrix, x, y, 0f).color(center).endVertex()
        }
    }

    private fun trace(lines: BrandLines, path: Array<Point>, start: Int, extent: Float,
                      x: Float, y: Float, r: Float, weight: Float, ink: Int) {
        for (i in 0 until SEGMENTS) {
            if (i >= extent) break
            val a = path[(start + i) % SEGMENTS]
            val b = path[(start + i + 1) % SEGMENTS]
            val fraction = minOf(1f, extent - i)
            val px = x + r * a.x
            val py = y + r * a.y
            val right = px + r * (b.x - a.x) * fraction
            val bottom = py + r * (b.y - a.y) * fraction
            lines.line(px, py, right, bottom, weight, ink)
            if (i + 1 >= extent && extent < SEGMENTS) spark(lines, right, bottom, weight * 2.3f, ink)
        }
    }

    private fun spark(lines: BrandLines, x: Float, y: Float, r: Float, ink: Int) {
        val waist = r * .20f
        lines.triangle(x, y - r, x - waist, y, x + waist, y, ink)
        lines.triangle(x, y + r, x + waist, y, x - waist, y, ink)
        lines.triangle(x - r, y, x, y + waist, x, y - waist, ink)
        lines.triangle(x + r, y, x, y - waist, x, y + waist, ink)
    }

    private class Point(val x: Float, val y: Float)
    private class Star(val x: Float, val y: Float, val strength: Float)
    companion object {
        const val DURATION_MS = 2800L
        private const val SEGMENTS = 128
        private val stars = Random(1000).let { random ->
            Array(184) { Star(random.nextFloat(), random.nextFloat(), .25f + .63f * random.nextFloat()) }
        }
        private val circle = Array(SEGMENTS) {
            val t = 2.0 * PI * it / SEGMENTS
            Point(sin(t).toFloat(), -cos(t).toFloat())
        }
        private fun ellipse(angle: Double, ratio: Float): Array<Point> {
            val c = cos(angle * PI / 180.0).toFloat()
            val s = sin(angle * PI / 180.0).toFloat()
            return Array(SEGMENTS) {
                val p = circle[it]
                Point(c * p.x - s * p.y * ratio, s * p.x + c * p.y * ratio)
            }
        }
        private val equator = ellipse(-21.0, .27f)
        private val meridian = ellipse(-65.0, .40f)
        private fun color(rgb: Int, opacity: Float) = BrandLines.ink(rgb and 0xffffff, opacity)
    }
}
