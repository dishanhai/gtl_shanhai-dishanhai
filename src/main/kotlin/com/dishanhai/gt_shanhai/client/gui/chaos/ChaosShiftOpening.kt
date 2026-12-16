package com.dishanhai.gt_shanhai.client.gui.chaos

import com.dishanhai.gt_shanhai.client.branding.BrandClient
import com.dishanhai.gt_shanhai.client.gui.starlifter.StellarEngineeringArt
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalTypography
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalTypography.Role
import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.network.chat.Component
import java.lang.ref.WeakReference
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** One continuous identity over the live sky. The animation owns no machine or camera state. */
internal class ChaosShiftOpening(connection: Any?, station: Any) {
    private var duration = when {
        connection == null -> 0L
        last.get() === connection && lastStation == station -> QUICK
        else -> DURATION
    }
    val showing get() = duration > 0L
    val ceremonial get() = duration == DURATION
    private var start = -1L
    private var presented = -1L
    data class Tail(val sample: Long, val full: Boolean, val progress: Float)
    private var outgoing: Tail? = null
    private var skippedAt = -1L

    init { if (ceremonial) { last = WeakReference(connection); lastStation = station } }

    fun elapsed(now: Long, reduced: Boolean): Long? {
        if (reduced) { dismiss(); outgoing = null }
        if (!showing) return null
        if (start < 0L) start = now
        val time = (now-start).coerceAtLeast(0L)
        if (time >= duration) { dismiss(); return null }
        presented = time
        return time
    }

    fun dismiss(): Boolean {
        val was = showing
        duration = 0L
        return was
    }

    /** Input switches immediately. A stalled frame must not jump forward to the key's wall time. */
    fun skip(now: Long, reduced: Boolean): Boolean {
        if (!showing) return false
        if (presented >= 0L && !reduced) {
            outgoing = Tail(presented, ceremonial, 0f)
            skippedAt = now
        }
        return dismiss()
    }

    fun tail(now: Long): Tail? {
        val leg = outgoing ?: return null
        val p = ease(now-skippedAt, 0L, 180L)
        if (p >= 1f) { outgoing = null; return null }
        return leg.copy(progress = p)
    }

    fun replay(now: Long) { start = now; presented = -1L; outgoing = null; duration = DURATION }

    data class Layers(val identity: Float, val navigation: Float, val content: Float, val commands: Float)

    fun docked(time: Long): Boolean = time >= DOCKED_AT

    fun layers(time: Long, full: Boolean, blend: Float): Layers {
        fun reveal(from: Long, to: Long) = mix(ease(time, from, to), 1f, blend)
        if (!full) {
            val v = reveal(0, QUICK)
            return Layers(v, v, v, v)
        }
        return Layers(reveal(4360, DOCKED_AT), reveal(4560, 5080), reveal(4750, 5300), reveal(4950, 5490))
    }

    fun layers(time: Long) = layers(time, ceremonial, 0f)

    // A single fixed projection. Only the already rendered transparent archive quad changes placement.
    fun silhouette(frame: ChaosArchiveChoreography.Frame, width: Int, time: Long, handoff: Float):
            ChaosArchiveChoreography.Frame {
        val distance = (1f - .28f*ease(time, 640, 3290) - .72f*ease(time, 3070, 4860)) * (1f-handoff)
        if (distance <= 0f) return frame
        val clip = frame.clip
        val centre = clip.x + clip.width * .5f
        val halfFootprint = .5f * minOf(clip.width.toFloat(), 1.5f * clip.height)
        val shift = minOf(.70f*width-centre, width-centre-.88f*halfFootprint).coerceAtLeast(0f) * distance
        val inset = .12f * distance
        return frame.copy(x = frame.x + shift + frame.width*inset*.5f, y = frame.y + frame.height*inset*.5f,
            clip = clip.copy(x = clip.x + shift.roundToInt()), scale = frame.scale*(1f-inset))
    }

    // prepareGeometry() may publish its first mesh during the blit. Sample readiness *before* that
    // call so the upload frame remains clear and the first visible pixels have a bounded ramp.
    private val quickEntry = duration == QUICK
    private var waitingForMesh = showing
    private var sawEmptyFrame = false
    private var visibleSince = -1L

    fun meshInk(now: Long, ready: Boolean, reduced: Boolean, time: Long?, handoff: Float): Float {
        val level = if (time == null) 1f else exposure(time, handoff)
        if (!waitingForMesh) return level
        if (reduced) { waitingForMesh = false; return 1f }
        // A warm revisit must not blank out a mesh already present on the first frame.
        // A cold revisit can publish *after* QUICK has ended, so its ramp owns a separate clock.
        if (quickEntry && ready && !sawEmptyFrame) { waitingForMesh = false; return level }
        if (!ready) { sawEmptyFrame = true; visibleSince = -1L; return 0f }
        if (visibleSince < 0) visibleSince = now
        val reveal = ease(now-visibleSince, 0L, if (quickEntry) 160L else 340L)
        if (reveal >= 1f) waitingForMesh = false
        return level*reveal
    }

    /** Cue levels are exposure, not a synthetic indication of work completed. */
    fun exposure(time: Long, handoff: Float) = mix(.12f + .13f*ease(time, 1340, 3290) +
        .40f*ease(time, 3220, 4460) + .35f*ease(time, 4250, 5110), 1f, handoff)

    data class DockAnchor(val x: Int, val y: Int, val side: Int, val textX: Int, val textY: Int,
                          val room: Int, val textSlot: Int)

    data class Mark(val x: Float, val y: Float, val side: Float, val textX: Float, val textY: Float,
                    val groupX: Float, val groupY: Float, val titleEm: Float, val groupEm: Float,
                    val crest: Float, val title: Float, val group: Float, val seal: Float, val accent: Float)

    /** Resolve the wordmark beside the emblem before lifting the two lines into the real header. */
    fun pose(w: Int, h: Int, a: DockAnchor, time: Long, handoff: Float,
             titleWidth: Int, groupWidth: Int): Mark {
        val compact = w < 525 || h < 330
        val arrival = 1f - (1f-ease(time, 0, 620)) * (1f-handoff)
        val exchange = mix(ease(time, 890, 1480), 1f, smooth(handoff * 3f))
        val dock = mix(ease(time, 3370, DOCKED_AT), 1f, handoff)
        val beside = smooth(dock / .62f)
        val lift = smooth((dock-.58f) / .42f)
        val diameter = (.177f * minOf(w,h)).coerceIn(34f, 98f)
        val side = mix(diameter*(.92f + .08f*arrival), a.side.toFloat(), dock)
        val cx = mix(w*.5f, a.x+a.side*.5f, dock)
        val cy = mix(h*.258f+4f*(1f-arrival), a.y+a.side*.5f, dock) -
            4f*dock*(1f-dock)*minOf(h*.044f, 25f)
        val x = cx-side*.5f
        val y = cy-side*.5f
        val initialEm = if (compact) 17f else 23f
        val titleEm = mix(initialEm, a.textSlot.toFloat(), dock)
        val groupEm = mix(mix(initialEm, if (compact) 10f else 12f, exchange), 8f, dock)
        val below = y + side + (if (compact) 8f else 11f)
        val aligned = x + side + (a.textX-a.x-a.side)
        val titleX = mix(cx - titleWidth*titleEm/(2*a.textSlot), aligned, beside)
        val groupX = mix(cx - groupWidth*groupEm/16f, aligned, beside)
        val titleY = mix(below-6f*(1f-exchange), y + (a.textY-a.y), lift)
        val groupY = titleY + mix(6f,titleEm+5f,exchange) - 4f*lift
        return Mark(x, y, side, titleX, titleY, groupX, groupY, titleEm, groupEm,
            .14f+.86f*arrival, mix(ease(time, 1260, 1640), 1f, smooth((handoff-.23f)/.77f)),
            mix(ease(time, 65, 550),1f,handoff), ease(time, 220, 650)*(1f-ease(time, 770, 1050))*(1f-smooth(handoff*4f)),
            exchange*(1f-dock))
    }

    fun draw(g: GuiGraphics, font: Font, letters: TerminalTypography, w: Int, h: Int,
             header: WorkbenchArea, time: Long, readings: ChaosWorkbenchReadings, link: Component,
             handoff: Float, notice: WorkbenchArea?, mouseX: Int, mouseY: Int, groupRoom: Int) {
        val a = anchor(header)
        val title = chaosText("workbench.shortBrand")
        val group = chaosText("r6.group")
        val titleWidth = letters.width(font,title,a.textSlot,Role.TITLE)
        val groupWidth = letters.width(font,group,8,Role.LABEL)
        val p = pose(w,h,a,time,handoff,titleWidth,groupWidth)
        // Fit once at the destination font size; animate the transform, never font sizes or string truncation.
        fun line(text: Component, x: Float, y: Float, room: Int, em: Int, rgb: Int, alpha: Float, role: Role,
                 scale: Float = 1f) {
            // Vanilla promotes text with near-zero alpha back to solid ink.
            if (alpha < .035f || room <= 0) return
            val stack = g.pose()
            stack.pushPose()
            try {
                stack.translate(x,y,0f)
                stack.scale(scale,scale,1f)
                letters.draw(g,font,text,0,0,room,em,rgba(rgb,alpha),role)
            } finally { stack.popPose() }
        }

        BrandClient.drawCeremonial(g,p.x,p.y,p.side,BrandClient.Tone.MONO_LIGHT,p.crest)
        orbit(g,p,time,handoff)
        line(title,p.textX,p.textY,a.room,a.textSlot,TITLE_RGB,p.title,Role.TITLE,p.titleEm/a.textSlot)
        val groupInk = tint(TITLE_RGB,0xb7c2cc,mix(ease(time,890,1480),1f,handoff))
        line(group,p.groupX,p.groupY,groupRoom,8,tint(groupInk,GOLD,p.accent),p.group,Role.LABEL,p.groupEm/8f)
        if (p.seal > .035f) {
            val seal = chaosText("ops.openSeal")
            val em = if (h < 330) 10 else 12
            val room = letters.width(font,seal,em,Role.LABEL).coerceAtMost((w-12).coerceAtLeast(0))
            line(seal,(w-room)*.5f,p.groupY+p.groupEm+6f,room,em,GOLD,p.seal,Role.LABEL)
        }

        val compact = h < 330 || w < 525
        val exit = (1f-ease(time, 3270, 3850))*(1f-handoff)
        val rows = ease(time, 1510, 1900)*exit
        if (rows > .035f) {
            val pitch = if (compact) 15 else 19
            val em = if (compact) 10 else 12
            val left = ((w - (w*.46f).roundToInt().coerceIn(230,390))/2).coerceAtLeast(8)
            val y = minOf((h*.532f).roundToInt(), h-5*pitch-10)
            val room = w-2*left
            val state = if (readings.controllerCurrent || readings.condition in UNAVAILABLE)
                readings.phase else chaosText("ops.openWait")
            val signal = when {
                readings.condition == "fault" -> 0xffa7a6
                readings.canInspect || !readings.controllerCurrent -> GOLD
                else -> TITLE_RGB
            }
            // A local reading veil only; never darken or replace the sky or the entire scene.
            g.fillGradient(left-5,y-5,w-left+5,y+pitch*5,rgba(0x080e1b,.28f*rows),rgba(0x070c14,.53f*rows))
            fun row(i: Int, key: String, value: Component, ink: Int = TITLE_RGB) {
                val begin = 1510L + i*288L
                val alpha = ease(time,begin,begin+360)*exit
                if (alpha < .035f) return
                val label = chaosText(key)
                val labelWidth = minOf(letters.width(font,label,em,Role.BODY),room/2)
                val valueWidth = minOf(letters.width(font,value,em,Role.BODY),room-labelWidth-9)
                val top = (y + i*pitch).toFloat()
                line(label,left.toFloat(),top,labelWidth,em,0xc7cfdd,alpha,Role.BODY)
                line(value,(w-left-valueWidth).toFloat(),top,valueWidth,em,ink,alpha,Role.BODY)
                if (i < 4) StellarEngineeringArt.vector(g).line(left.toFloat(),top+pitch-3,w-left.toFloat(),top+pitch-3,
                    rgba(0x8e9baa,.22f*alpha),.55f)
            }
            row(0,"transport",link)
            row(1,"spatial.formation",readings.formationText())
            row(2,"workbench.permission",readings.flags("enabled"))
            row(3,"computing",readings.flags("computing"))
            row(4,"r6.current",state,signal)
        }

        val hint = (1f-handoff)*(1f-ease(time,3910,4420))
        if (hint > .035f) {
            val skip = Component.translatable("gt_shanhai.engineering.boot.skip")
            val span = letters.width(font,skip,10,Role.ACTION)
            val box = WorkbenchArea(w-span-30,9,span+20,18)
            val y = if (notice != null && notice.overlaps(box)) h-28 else box.y
            val over = mouseX in box.x until box.right && mouseY in y until y+box.height
            g.fill(box.x,y,box.right,y+box.height,rgba(0x233044,(if (over) .85f else .46f)*hint))
            g.renderOutline(box.x,y,box.width,box.height,rgba(0xc3cfdf,(if (over) .86f else .43f)*hint))
            line(skip,box.x+10f,y+4f,span,10,TITLE_RGB,hint,Role.ACTION)
            if (over) {
                val label = chaosText("ops.skip")
                val room = minOf(w-12,letters.width(font,label,9,Role.LABEL))
                line(label,(w-room-10).toFloat(),if (y==box.y) y+22f else y-14f,room,9,TITLE_RGB,hint,Role.LABEL)
            }
        }
    }

    /** Two opposing arcs converge on the full group artwork; they never stand for progress. */
    private fun orbit(g: GuiGraphics, p: Mark, time: Long, handoff: Float) {
        val alpha = ease(time,210,850)*(1f-ease(time,3070,3820))*(1f-handoff)
        if (alpha < .035f) return
        val art = StellarEngineeringArt.vector(g)
        val cx = p.x+p.side*.5f
        val cy = p.y+p.side*.5f
        val r = p.side*(.61f-.052f*p.accent)
        val phase = 1.45f*ease(time,225,1760)+.72f*ease(time,1190,3900)
        val sweep = .33f + 1.7f*ease(time,210,1340) - 1.1f*ease(time,1570,3380)
        for (sign in -1..1 step 2) {
            var x = cx+sign*r*cos(phase)
            var y = cy+sign*r*sin(phase)
            art.diamond(x,y,1.55f,rgba(GOLD,.9f*alpha))
            for (i in 1..20) {
                val t = phase - i*sweep/20
                val nx = cx+sign*r*cos(t)
                val ny = cy+sign*r*sin(t)
                art.line(x,y,nx,ny,rgba(0xc8d5ec,alpha*(.58f-i*.024f)),.67f)
                x = nx; y = ny
            }
        }
    }

    companion object {
        fun anchor(header: WorkbenchArea): DockAnchor = DockAnchor(header.x+6,header.y+(header.height-20)/2,
            20,header.x+37,header.y+2,(header.width-41).coerceAtLeast(0),13)
        const val TITLE_RGB = 0xf2f2f4
        private const val GOLD = 0xe8c294
        const val DURATION = 5600L
        const val QUICK = 320L
        private const val DOCKED_AT = 4840L
        private val UNAVAILABLE = setOf("fault","stale","link")
        private var last = WeakReference<Any?>(null)
        private var lastStation: Any? = null
        private fun smooth(t: Float): Float {
            val p = t.coerceIn(0f,1f)
            return p*p*(3f-2f*p)
        }
        private fun ease(now: Long, from: Long, to: Long) = smooth((now-from)/(to-from).toFloat())
        private fun mix(a: Float, b: Float, ratio: Float) = a+(b-a)*ratio
        private fun tint(a: Int, b: Int, t: Float): Int {
            fun channel(bit: Int) = mix((a shr bit and 255).toFloat(),(b shr bit and 255).toFloat(),t).roundToInt() shl bit
            return channel(16) or channel(8) or channel(0)
        }
        private fun rgba(rgb: Int, opacity: Float) = rgb or ((opacity.coerceIn(0f,1f)*255).roundToInt() shl 24)
    }
}
