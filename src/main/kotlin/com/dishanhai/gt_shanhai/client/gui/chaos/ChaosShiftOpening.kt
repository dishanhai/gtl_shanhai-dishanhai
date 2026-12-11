package com.dishanhai.gt_shanhai.client.gui.chaos

import com.dishanhai.gt_shanhai.client.branding.BrandClient
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalTypography
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalTypography.Role
import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.network.chat.Component
import java.lang.ref.WeakReference
import kotlin.math.roundToInt

/** One identity over the live scene, then the same crest docks into the workbench. */
internal class ChaosShiftOpening(connection: Any?, station: Any) {
    private var duration = when {
        connection == null -> 0L
        last.get() === connection && lastStation==station -> QUICK
        else -> DURATION
    }
    val showing get() = duration > 0L
    val ceremonial get() = duration == DURATION
    private var start = -1L
    data class Tail(val sample: Long, val full: Boolean, val progress: Float)
    private var outgoing: Tail? = null
    private var skippedAt = -1L

    init { if (duration == DURATION) { last = WeakReference(connection); lastStation=station } }

    fun elapsed(now: Long, reduced: Boolean): Long? {
        if (reduced) { dismiss(); outgoing=null }
        if (!showing) return null
        if (start < 0L) start = now
        val time = (now-start).coerceAtLeast(0L)
        if (time >= duration) { dismiss(); return null }
        return time
    }

    fun dismiss(): Boolean {
        val was = showing
        duration = 0L
        return was
    }

    /** Logic/input hand over immediately; the last presented artwork can still dock locally. */
    fun skip(now: Long,reduced: Boolean): Boolean {
        if(!showing)return false
        if(start>=0 && !reduced) {
            outgoing=Tail((now-start).coerceIn(0,duration),ceremonial,0f)
            skippedAt=now
        }
        return dismiss()
    }
    fun tail(now: Long): Tail? {
        val leg=outgoing ?: return null
        val p=ease(now-skippedAt,0L,180L)
        if(p>=1f){outgoing=null;return null}
        return leg.copy(progress=p)
    }
    fun replay(now: Long) { start = now; outgoing=null; duration = DURATION }

    data class Layers(val identity: Float,val navigation: Float,val content: Float,val commands: Float)

    fun docked(time: Long): Boolean = time >= DOCKED_AT

    fun layers(time: Long, full: Boolean, blend: Float): Layers {
        val draw=if (!full) {
        val v=ease(time,0L,QUICK)
        Layers(v,v,v,v)
    } else Layers(ease(time,4880L,5120L),ease(time,4980L,5300L),
        ease(time,5080L,5400L),ease(time,5180L,5500L))
        fun enter(v:Float)=v+(1f-v)*blend
        return Layers(enter(draw.identity),enter(draw.navigation),enter(draw.content),enter(draw.commands))
    }
    fun layers(time: Long): Layers=layers(time,ceremonial,0f)

    /** Dissolves a single drawing of the real chrome over the same underlying scene. */
    fun chrome(time: Long): Float = if (duration == QUICK) ease(time,0L,QUICK) else ease(time,4880L,5500L)

    fun draw(g: GuiGraphics, font: Font, letters: TerminalTypography, w: Int, h: Int,
             header: WorkbenchArea, time: Long, readings: ChaosWorkbenchReadings, link: Component, handoff: Float=0f) {
        val arrival = ease(time, 0, 650)
        val morph = ease(time, 1550, 2350)
        val normalDock=ease(time,3800,DOCKED_AT)
        val dock=normalDock+(1f-normalDock)*handoff
        val anchor=anchor(header)
        val stageOut = (1f-ease(time,4380,4800))*(1f-handoff)
        val compact = w < 525
        val left = (w * (if (compact) .075f else .104f)).roundToInt()
        val top = (h * .235f).roundToInt()
        val large = (minOf(w, h) * .22f).roundToInt().coerceIn(44, 91)
        val badge = if (compact) minOf(large, 34) else 52
        val fixedEdge = (w * if (compact) .56f else .48f).roundToInt()
        val titleTop = minOf(top + large + 12, (h * .53f).roundToInt())
        val beginWidth = (fixedEdge - left).coerceAtLeast(72)

        // Left-local exposure control and a ceremonial keyline. Never cover the right-hand scene in black.
        if (stageOut > 0f) {
            g.fill(0, 0, fixedEdge, h, rgba(0x081320, .50f * arrival * stageOut))
            for (i in 0 until 8) {
                val edgeWidth = (w*.016f).roundToInt().coerceAtLeast(2)
                val strength = .50f * (1f - (i+.5f)/8f) * arrival * stageOut
                g.fill(fixedEdge+i*edgeWidth,0,fixedEdge+(i+1)*edgeWidth,h,rgba(0x081320,strength))
            }
            g.fill(left,top-14,left+(beginWidth*.86f*arrival).roundToInt(),top-13,rgba(0xb6c0d3,.55f*stageOut))
        }

        val crestX = mix(mix(left,left+4,morph),anchor.x,dock)
        val crestY = mix(top,anchor.y,dock)
        val crestSide = mix(mix(large,badge,morph),anchor.side,dock)
        BrandClient.drawCeremonial(g,crestX.toFloat(),crestY.toFloat(),crestSide.toFloat(),
            BrandClient.Tone.MONO_LIGHT, (.30f + .70f*(arrival+(1f-arrival)*handoff)).coerceAtMost(1f))

        val textRise = (5f*(1f-arrival)).roundToInt()
        fun draw(source: Component, x: Int, y: Int, width: Int, em: Int, rgb: Int, opacity: Float, role: Role) {
            // Vanilla treats very low text alpha as absent alpha; don't submit those frames.
            if (opacity < .035f) return
            letters.draw(g,font,source,x,y,width,em,rgba(rgb,opacity),role)
        }
        val headingEm = if (compact) 18 else 25
        val companyOpacity = (1f-handoff)*arrival * (1f - ease(time, 1550, 1910))
        draw(chaosText("r6.group"),left,titleTop+textRise,beginWidth,headingEm,0xf3f3f5,companyOpacity,Role.TITLE)
        draw(chaosText("ops.openSeal"),left,titleTop+headingEm+10,beginWidth,if(compact) 9 else 11,
            0xc5cddd,companyOpacity,Role.LABEL)

        val terminalX = mix(left,anchor.textX,dock)
        val terminalY = mix(titleTop,anchor.textY,dock)
        val terminalWidth = mix(beginWidth,anchor.room,dock).coerceAtLeast(8)
        val terminalEm = mix(headingEm,Role.TITLE.em(w,h,anchor.textSlot),dock)
        val nativeIdentity=ease(time,1875,2290)
        val identity=nativeIdentity+(1f-nativeIdentity)*handoff
        draw(chaosText("workbench.shortBrand"),terminalX,terminalY,terminalWidth,terminalEm,TITLE_RGB,
            identity,Role.TITLE)

        val diagnostics = ease(time,1750,2210)*stageOut
        if (diagnostics>.035f) {
            val y = titleTop + headingEm + 13
            val high = if (readings.condition == "fault") 0xffa7a6 else
                if (readings.canInspect || !readings.controllerCurrent) 0xffd49c else 0xdfebfc
            val controller = if (readings.controllerCurrent || (readings.condition == "fault" || readings.condition == "stale" || readings.condition == "link"))
                readings.phase else chaosText("ops.openWait")
            g.fill(left,y+1,left+2,y+31,rgba(high,.85f*diagnostics))
            draw(chaosText("field",chaosText("r6.current"),controller),left+8,y,beginWidth-8,10,high,diagnostics,Role.ACTION)
            draw(chaosText("field",chaosText("spatial.formation"),readings.formationText()),left+8,y+13,
                beginWidth-8,10,0xcbd4e1,ease(time,1940,2340)*stageOut,Role.BODY)
            if (y+44 < h-23) draw(chaosText("field",chaosText("transport"),link),left+8,y+26,beginWidth-8,9,
                0xb9c4d5,ease(time,2120,2480)*stageOut,Role.LABEL)
        }

        val hint = (1f-handoff)*ease(time, 500, 950) * (1f - ease(time, 4400, DOCKED_AT))
        draw(chaosText("ops.skip"),left,h-21,beginWidth+42,9,0xc5cfdd,hint,Role.LABEL)
    }

    data class DockAnchor(val x:Int,val y:Int,val side:Int,val textX:Int,val textY:Int,val room:Int,val textSlot:Int)
    companion object {
        fun anchor(header:WorkbenchArea):DockAnchor=DockAnchor(header.x+6,header.y+(header.height-20)/2,
            20,header.x+37,header.y+2,(header.width-41).coerceAtLeast(0),13)
        const val TITLE_RGB=0xf2f2f4
        const val DURATION = 5600L
        const val QUICK = 320L
        private const val DOCKED_AT = 5120L
        private var last = WeakReference<Any?>(null)
        private var lastStation: Any? = null
        private fun ease(now: Long, from: Long, to: Long): Float {
            val x = ((now-from)/(to-from).toFloat()).coerceIn(0f,1f)
            return x*x*(3f-2f*x)
        }
        private fun mix(a: Int, b: Int, ratio: Float) = (a + (b-a)*ratio).roundToInt()
        private fun rgba(rgb: Int, opacity: Float) = rgb or ((opacity.coerceIn(0f,1f)*255).roundToInt() shl 24)
    }
}
