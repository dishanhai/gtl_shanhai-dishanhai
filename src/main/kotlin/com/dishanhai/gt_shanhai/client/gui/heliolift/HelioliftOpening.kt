package com.dishanhai.gt_shanhai.client.gui.heliolift

import com.dishanhai.gt_shanhai.client.branding.BrandAnimation
import com.dishanhai.gt_shanhai.client.branding.BrandClient
import com.dishanhai.gt_shanhai.client.branding.BrandLines
import com.dishanhai.gt_shanhai.client.gui.millennium.ChartLines
import com.dishanhai.gt_shanhai.client.gui.millennium.fittedEm
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalTypography.Role
import com.dishanhai.gt_shanhai.client.renderer.preview.StellarSceneGlass
import com.dishanhai.gt_shanhai.common.branding.BrandRegistry
import net.minecraft.network.chat.Component
import org.lwjgl.glfw.GLFW.*
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** One presentation per screen. Scanning and the camera keep their own clocks. */
internal class HelioliftOpening(reduced: Boolean) {
    private var started = -1L
    private var skipping = false
    private val down = mutableSetOf<Int>()
    var elapsed = if (reduced) DURATION else 0L
        private set
    val active get() = elapsed < DURATION
    val opaque get() = elapsed <= REVEAL

    // Resolve the whole frame, including its scan layer, before drawing any part of it.
    fun frame(now: Long, reduced: Boolean) {
        if (!active) return
        if (reduced || skipping) elapsed = DURATION
        else if (started >= 0) elapsed = (now - started).coerceIn(elapsed, DURATION)
    }

    // Cold model and shader setup must not consume the opening. Resizing keeps the same clock.
    fun painted(now: Long) {
        if (started < 0) started = now
    }

    // Keep the cover modal until an uncovered frame has actually been drawn.
    fun click(button: Int): Boolean {
        if (active && button == GLFW_MOUSE_BUTTON_LEFT) skipping = true
        return active
    }

    fun press(key: Int): Boolean {
        if (!active) return key in down
        if (key == GLFW_KEY_ESCAPE) return false
        if (key >= 0) down.add(key)
        if (key == GLFW_KEY_SPACE || key == GLFW_KEY_ENTER || key == GLFW_KEY_KP_ENTER) skipping = true
        return true
    }

    fun release(key: Int) = down.remove(key) || active
    fun lostFocus() = down.clear()

    private val title by lazy { label("terminal") }
    private val skip by lazy { Component.translatable("gt_shanhai.millennium.ui.opening.skip") }
    fun narration(): Component = title.copy().append(". ").append(skip)

    class Frame(d: HelioliftDesk, anchored: Boolean, private val time: Long) {
        fun cue(a: Int, b: Int) = BrandAnimation.ease((time - a).toFloat() / (b - a))
        val cover = 1f - cue(REVEAL, DURATION.toInt())
        val group = 1f - cue(1550, 1880)
        val name = cue(740, 1060) * (1f - cue(1670, 1930))
        val reading = cue(1000, 1230) * (1f - cue(1630, 1850))
        val split = cue(460, 990)
        private val transfer = cue(1770, 2300)
        val cx = d.width * .5f
        val cy = d.height * .39f
        val side = minOf(d.height * .30f, d.width * .32f, 144f)
        val left = cx - side * .60f * split
        val right = cx + side * .60f
        val size = side + (d.emblemSize - side) * transfer
        // Travel left before rising, clear of the live heading and scan readout.
        val x = right + (d.emblemX + d.emblemSize * .5f - right) * cue(1770, 2240)
        val y = cy + (d.emblemY(anchored) + d.emblemSize * .5f - cy) * cue(1840, 2350)
        val top = (cy + side * .64f).roundToInt()
        val em = (d.height / 15).coerceIn(15, 32)
        val detailY = top + em + d.u(7)
        val skipY = d.height - d.u(if (d.short) 17 else 25)
    }

    fun draw(c: HelioliftCanvas, glass: StellarSceneGlass, status: Component?) {
        val g = c.g
        val d = c.d
        val f = Frame(d, status != null, elapsed)
        val p = c.palette
        g.flush()
        g.pose().pushPose()
        try {
            g.pose().translate(0f, 0f, 600f)
            // Reuse the exact sky below the live interface, including the player's selected style.
            if (!p.contrast && glass.sceneAvailable()) {
                glass.coverChrome(g, d.width, d.height, f.cover)
                g.fill(0, 0, d.width, d.height, ink(0x060816, .34f * f.cover))
            } else g.fill(0, 0, d.width, d.height, ink(p.recess, f.cover))
            if (f.group > 0) {
                BrandClient.drawAnimated(g, BrandRegistry.GROUP, f.left - f.side / 2, f.cy - f.side / 2,
                    f.side, f.cue(0, 690), f.group)
            }
            val mark = f.cue(610, 970) * (1f - f.cue(1780, 2070))
            if (mark > 0) collector(ChartLines(g), BrandLines(g), f, p, mark)
            g.flush()
            // This is the only header emblem until the normal canvas takes over.
            val icon = f.cue(1780, 2050)
            if (icon > 0) c.glyph("ring", (f.x - f.size / 2).roundToInt(), (f.y - f.size / 2).roundToInt(),
                f.size.roundToInt(), ink(p.accent, icon))

            fun caption(text: Component, top: Int, em: Int, role: Role, color: Int, alpha: Float) {
                // Vanilla Font promotes alpha values below four to opaque.
                if (alpha < .02f) return
                val room = d.width - 2 * d.margin
                val fitted = c.letters.fittedEm(c.font, text, room, role, em, 9)
                val span = minOf(room, c.letters.width(c.font, text, fitted, role))
                c.letters.draw(g, c.font, text, (d.width - span) / 2, top, room, fitted, ink(color, alpha), role)
            }
            caption(BrandRegistry.GROUP.label(), f.top, minOf(20, f.em), Role.TITLE, p.text,
                f.cue(60, 310) * (1f - f.cue(510, 750)))
            caption(title, f.top, f.em, Role.TITLE, p.text, f.name)
            if (f.detailY + d.u(14) < f.skipY) {
                caption(status ?: label("head.plan"), f.detailY, d.u(11), Role.BODY, p.accent, f.reading)
            }
            caption(skip, f.skipY, d.u(10), Role.LABEL, p.dim, f.cue(0, 160) * (1f - f.cue(1770, 2040)))
            g.flush()
        } finally {
            g.pose().popPose()
        }
    }

    /** Two inclined arcs meet at the equator. The eight collectors focus on the same star as the header glyph. */
    private fun collector(lines: ChartLines, star: BrandLines, f: Frame, palette: HelioliftPalette, a: Float) {
        val x = f.x.toDouble()
        val y = f.y.toDouble()
        val r = f.size * .45
        val accent = ink(palette.accent, a)
        val light = ink(palette.text, a)
        val violet = ink(palette.pending, a * .82f)
        val pen = maxOf(.85, r * .039)
        val focus = f.cue(760, 1350)
        if (!palette.contrast) {
            lines.glow(x, y, r * 1.45, ink(0x9563ed, .24f * a))
            lines.glow(x, y, r * .62, ink(palette.accent, .55f * a))
        }
        val sweep = f.cue(660, 1430) * 48
        for (pole in -1..1 step 2) {
            for (i in 0 until 48) {
                if (i >= sweep) break
                val t = (sweep - i).coerceAtMost(1f)
                val u = pole * r * orbitX[i]
                val v = pole * r * orbitY[i]
                val du = pole * r * orbitX[i + 1] - u
                val dv = pole * r * orbitY[i + 1] - v
                lines.stroke(x + u, y + v, x + u + du * t * 1.04, y + v + dv * t * 1.04, accent, pen)
                if (i % 3 != 2) lines.stroke(x + u * 1.13, y + v * 1.13,
                    x + (u + du * t) * 1.13, y + (v + dv * t) * 1.13, violet, pen * .42)
                if (i % 12 == 0) {
                    lines.glow(x + u, y + v, pen * 3.5, ink(palette.accent, .7f * a * t))
                    lines.stroke(x + u, y + v, x + u * (1 - .60 * focus), y + v * (1 - .60 * focus),
                        ink(palette.accent, a * .45f * t), pen * .53)
                }
            }
        }
        lines.glow(x, y, r * .31, accent)
        lines.glow(x, y, r * .16, light)
        val ray = f.size * (.07f + .07f * focus)
        val core = ray * .15f
        for (sign in -1..1 step 2) {
            star.triangle(f.x + sign * ray, f.y, f.x, f.y - sign * core, f.x, f.y + sign * core, light)
            star.triangle(f.x, f.y + sign * ray, f.x + sign * core, f.y, f.x - sign * core, f.y, light)
        }
    }

    companion object {
        const val DURATION = 2500L
        private const val REVEAL = 1900
        private fun ink(rgb: Int, alpha: Float) = (alpha * 255).roundToInt() shl 24 or (rgb and 0xffffff)
        private val orbitX = DoubleArray(49) { .866 * cos(it * PI / 48) + .228 * sin(it * PI / 48) }
        private val orbitY = DoubleArray(49) { -.5 * cos(it * PI / 48) + .394 * sin(it * PI / 48) }
    }
}
