package com.dishanhai.gt_shanhai.client.gui.asteria

import com.dishanhai.gt_shanhai.client.branding.BrandAnimation
import com.dishanhai.gt_shanhai.client.branding.BrandClient
import com.dishanhai.gt_shanhai.client.branding.BrandLines
import com.dishanhai.gt_shanhai.client.branding.BrandLines.Companion.ink
import com.dishanhai.gt_shanhai.client.gui.millennium.MillenniumOpening
import com.dishanhai.gt_shanhai.client.gui.millennium.fittedEm
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalIcons
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalTypography
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalTypography.Role
import com.dishanhai.gt_shanhai.common.branding.BrandRegistry
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterTerminalSounds
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.network.chat.Component
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** Sample the same presentation clock as Millennium. Resize against the actual destination icon. */
internal class OpeningFrame(layout: ConsoleLayout, private val time: Long) {
    fun cue(start: Int, end: Int) = BrandAnimation.ease((time - start).toFloat() / (end - start))
    val cx = layout.w * .5f
    val cy = layout.h * .395f
    val side = minOf(layout.h * .32f, layout.w * .26f, 184f)
    val groupX = cx - side * .61f * cue(540, 1020)
    val titleY = (cy + side * .64f).roundToInt()
    val group = 1f - cue(1880, 2160)
    val main = cue(760, 1430)
    val tilt = cue(1000, 1750)
    val detail = 1f - cue(2000, 2370)
    val cover = if (time < REVEAL) .50f + .50f * cue(1970, REVEAL) else 1f - cue(REVEAL, 2720)
    val title = cue(850, 1170) * (1f - cue(1910, 2160))
    val reading = cue(1190, 1450) * (1f - cue(1900, 2090))
    val morph = cue(2290, 2540)
    // This is the only copy of the mark until the first fully interactive frame.
    val icon = if (time < MillenniumOpening.DURATION_MS) morph else 0f
    private val home = layout.emblem
    private val travel = cue(2110, 2710)
    private fun move(a: Float, b: Float) = a + (b - a) * travel
    val x = move(cx + side * .61f, home.x + home.width * .5f)
    val y = move(cy, home.y + home.height * .5f)
    val size = move(side, home.width.toFloat())

    companion object { const val REVEAL = 2140 }
}

/** The two sweeps follow the ellipses of asteria/ring.svg. No synthetic work ticks or scan results. */
internal class AsteriaOpening(private val letters: TerminalTypography) {
    private val name = Component.translatable("block.gt_shanhai.asteria")
    private val skip = Component.translatable("gt_shanhai.millennium.ui.opening.skip")
    private val group = BrandRegistry.GROUP.label()
    var announce = true

    fun draw(g: GuiGraphics, l: ConsoleLayout, time: Long, position: String, phase: Component) {
        val client = Minecraft.getInstance()
        if (announce && client.isWindowActive) {
            announce = false
            client.narrator.sayNow(name.copy().append("  ").append(skip))
            StarLifterTerminalSounds.OPEN.play()
        }
        val f = OpeningFrame(l,time)
        g.flush()
        g.pose().pushPose()
        try {
            g.pose().translate(0f,0f,800f)
            if (f.cover > 0f) g.fillGradient(0,0,l.w,l.h,ink(0x060c1c,f.cover),ink(0x111731,f.cover))
            if (f.group > 0f) BrandClient.drawAnimated(g,BrandRegistry.GROUP,
                f.groupX-f.side*.5f,f.cy-f.side*.5f,f.side,f.cue(0,740),f.group)
            if (f.main > 0f && f.morph < 1f) {
                val pen = BrandLines(g)
                orbit(pen,f,equator,f.main,GOLD)
                orbit(pen,f,inclined,f.tilt,VIOLET)
                core(pen,f)
                g.flush()
            }
            if (f.icon > 0f) TerminalIcons.drawIfPresent(g,"asteria/ring",
                (f.x-f.size*.5f).roundToInt(),(f.y-f.size*.5f).roundToInt(),f.size.roundToInt(),ink(GOLD,f.icon))

            fun label(text: Component, y: Int, size: Int, role: Role, rgb: Int, alpha: Float) {
                if (alpha < .02f) return
                val em = letters.fittedEm(client.font,text,l.w-48,role,size,10)
                val left = maxOf(24,(l.w-letters.width(client.font,text,em,role))/2)
                letters.draw(g,client.font,text,left,y,l.w-left-12,em,ink(rgb,alpha),role)
            }
            label(group,f.titleY,21,Role.TITLE,WHITE,f.cue(90,360)*(1f-f.cue(600,835)))
            label(name,f.titleY,29,Role.TITLE,WHITE,f.title)
            if (f.reading > 0f) label(Component.literal("ASTERIA    ·    $position    ·    ").append(phase),
                f.titleY+43,13,Role.BODY,GOLD,f.reading)
            label(skip,l.h-37,12,Role.LABEL,WHITE,f.cue(0,200)*(1f-f.cue(2110,2380)))
            g.flush()
        } finally { g.pose().popPose() }
    }

    private fun orbit(pen: BrandLines, f: OpeningFrame, path: Array<Point>, fraction: Float, rgb: Int) {
        val r = f.size * (10f/24f)
        val width = maxOf(1f, f.size * .019f)
        val stop = fraction * SEGMENTS
        val alpha = 1f-f.morph
        for (i in 0 until SEGMENTS) {
            if (i >= stop) break
            val a = path[i]
            val b = path[i+1]
            val ax = f.x + a.x*r
            val ay = f.y + a.y*r
            val t = minOf(1f,stop-i)
            val x = ax + (b.x-a.x)*r*t
            val y = ay + (b.y-a.y)*r*t
            pen.line(ax,ay,x,y,width*3,ink(rgb,.13f*alpha))
            pen.line(ax,ay,x,y,width,ink(rgb,alpha))
            if (i % 4 == 0) {
                val len = if (i%16 == 0) 1.19f else 1.105f
                pen.line(ax+a.x*r*.06f,ay+a.y*r*.06f,f.x+a.x*r*len,f.y+a.y*r*len,
                    width*.44f,ink(rgb,f.detail*.8f))
            }
            if (i+1 >= stop && fraction < 1f) spark(pen,x,y,width*2.6f,alpha)
        }
    }

    private fun core(pen: BrandLines, f: OpeningFrame) {
        val r = f.size * .122f * f.cue(770,1120)
        val x = f.x
        val y = f.y
        val a = f.detail * f.cue(770,1080)
        // Cut across two facets, then expose a gold seam as the second orbit closes.
        val gap = r*.13f*f.cue(1310,1680)
        pen.triangle(x-gap,y-r,x-r-gap,y-.28f*r,x-gap,y+.1f*r,ink(WHITE,a))
        pen.triangle(x-gap,y+.1f*r,x-r-gap,y-.28f*r,x-.46f*r-gap,y+.86f*r,ink(VIOLET,a))
        pen.triangle(x+gap,y-r,x+gap,y+.1f*r,x+r+gap,y+.31f*r,ink(0x9884d7,a))
        pen.triangle(x+r+gap,y+.31f*r,x+gap,y+.1f*r,x-.46f*r+gap,y+.86f*r,ink(0x68589c,a))
        pen.line(x,y-r,x,y+.1f*r,gap,ink(GOLD,a))
        pen.line(x,y+.1f*r,x-.46f*r,y+.86f*r,gap,ink(GOLD,a))
        spark(pen,x,y-r,r*.52f,a*f.cue(1320,1600)*(1f-f.cue(1640,2000)))
    }

    private fun spark(pen: BrandLines, x: Float, y: Float, r: Float, alpha: Float) {
        for (dir in -1..1 step 2) {
            pen.triangle(x+dir*r,y,x,y-r*.17f,x,y+r*.17f,ink(WHITE,alpha))
            pen.triangle(x,y+dir*r,x-r*.17f,y,x+r*.17f,y,ink(WHITE,alpha))
        }
    }

    private class Point(val x: Float,val y: Float)
    companion object {
        private const val GOLD = 0xffc57a
        private const val VIOLET = 0xc5baff
        private const val WHITE = 0xf3f5ff
        private const val SEGMENTS = 128
        private val equator = ellipse(0.0,1)
        private val inclined = ellipse(-55.0,-1)
        private fun ellipse(degrees: Double, direction: Int): Array<Point> {
            val angle = Math.toRadians(degrees)
            return Array(SEGMENTS+1) {
                val t = 2.0*PI*it/SEGMENTS
                val x = direction*cos(t)
                val y = .5*sin(t)
                Point((x*cos(angle)-y*sin(angle)).toFloat(),(x*sin(angle)+y*cos(angle)).toFloat())
            }
        }
    }
}
