package com.dishanhai.gt_shanhai.common.machine.starlifter

import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarResearchGraphRenderer.Companion.CIRCLE
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarResearchGraphRenderer.Companion.alpha
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarResearchWorkspace.Companion.CYAN
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarResearchWorkspace.Companion.GOLD
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.network.chat.Component
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

internal class StellarResearchStartupArt {
    data class Balance(val text: Component, val x: Int, val y: Int, val opacity: Int)
    var balance: Balance? = null

    fun drawBalance(g: GuiGraphics) {
        val value = balance ?: return
        balance = null
        g.drawString(Minecraft.getInstance().font, value.text, value.x, value.y, alpha(GOLD, value.opacity), true)
    }

    fun protocol(g: GuiGraphics, timing: StellarResearchStartup, view: ResearchArea, light: Boolean) {
        val fade = 1.0 - timing.section(.47, .68)
        val power = timing.section(.03, .20) * fade
        if (power <= 0.0) return
        val x = view.cx
        val y = view.cy - view.height * .14
        val radius = minOf(view.width, view.height).times(.23).coerceIn(15.0, 55.0)
        val spin = timing.section(.10, .46)
        val certification = timing.section(.24, .46)
        val ink = ResearchInk(g)
        ink.fill(CIRCLE, x, y, 2.2 + 2.4 * spin, alpha(CYAN, (90 * power).roundToInt()))
        ink.outline(CIRCLE, x, y, radius, alpha(CYAN, (135 * power).roundToInt()), .8,
            spin * .75, trim = spin)
        if (!light) {
            ink.outline(CIRCLE, x, y, radius * 1.12, alpha(CYAN, (83 * power).roundToInt()), .75,
                -.8 * spin, trim = spin)
            for (i in 0 until (spin * 24).toInt()) {
                val angle = i * PI / 12 - spin * .38
                val dx = cos(angle)
                val dy = sin(angle)
                val length = if (i % 6 == 0) 4.6 else 2.2
                ink.line(x + dx * radius * 1.17, y + dy * radius * 1.17, x + dx * (radius * 1.17 + length),
                    y + dy * (radius * 1.17 + length), alpha(CYAN, (129 * power).roundToInt()), .8)
            }
        }
        ink.outline(CIRCLE, x, y, radius * 1.30, alpha(GOLD, (214 * power).roundToInt()), 1.05,
            -PI / 2, trim = certification)

        if (view.height < 99 || view.width < 128) return
        val font = Minecraft.getInstance().font
        val blend = (255 * timing.section(.16, .26) * (1 - timing.section(.45, .61))).roundToInt()
        if (blend < 12) return
        fun label(key: String, line: Int, color: Int) {
            val text = StellarResearchWorkspace.label("startup.$key")
            val width = font.width(text)
            if (width < view.width - 8)
                g.drawString(font, text, (x - width / 2.0).roundToInt(), (y - radius * 1.30).roundToInt() + line,
                    alpha(color, blend), true)
        }
        label("brand", -27, GOLD)
        label("network", -14, CYAN)
        label(if (timing.position >= .41f) "link" else "initialize", (radius * 2.60).roundToInt() + 9, CYAN)
    }

    companion object {
        fun grid(ink: ResearchInk, view: ResearchArea, camera: StellarResearchCamera, timing: StellarResearchStartup?,
                 light: Boolean) {
            val cell = if (light) 48.0 else 32.0
            val referenceX = camera.screenX(view, 0.0)
            val referenceY = camera.screenY(view, 0.0)
            val opening = timing?.section(0.0, if (timing.protocol) .48 else .70) ?: 1.0
            val fade = if (timing?.mode == StellarResearchStartup.Mode.STILL) opening else 1.0
            val reach = if (timing?.mode == StellarResearchStartup.Mode.STILL) 1.0 else StellarResearchStartup.ease(opening)
            if (reach <= 0.0 || fade <= 0.0) return
            val wave = timing?.takeIf { it.protocol && !light }?.section(.24, .56) ?: 1.0
            val xRange = view.width * reach / 2
            val yRange = view.height * reach / 2
            var x = view.cx - ((view.cx - referenceX) % cell)
            x -= kotlin.math.floor((x - view.cx + xRange) / cell) * cell
            while (x <= view.cx + xRange) {
                val distance = abs(x - view.cx) * 2 / view.width
                val charge = if (wave in 0.0..<1.0) (1 - abs(distance - wave) * 12).coerceAtLeast(0.0) * (1 - wave) else 0.0
                ink.line(x, view.cy - yRange, x, view.cy + yRange, alpha(CYAN, ((19 + 52 * charge) * fade).roundToInt()), .65)
                x += cell
            }
            var y = view.cy - ((view.cy - referenceY) % cell)
            y -= kotlin.math.floor((y - view.cy + yRange) / cell) * cell
            while (y <= view.cy + yRange) {
                val distance = abs(y - view.cy) * 2 / view.height
                val charge = if (wave in 0.0..<1.0) (1 - abs(distance - wave) * 12).coerceAtLeast(0.0) * (1 - wave) else 0.0
                ink.line(view.cx - xRange, y, view.cx + xRange, y, alpha(CYAN, ((19 + 52 * charge) * fade).roundToInt()), .65)
                y += cell
            }
        }
    }
}
