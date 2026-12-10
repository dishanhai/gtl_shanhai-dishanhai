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

/** The seal and live workbench share a scene and a final anchor. This is not a fictitious boot progress bar. */
internal class ChaosShiftOpening(connection: Any?) {
    var showing = connection != null && last.get() !== connection
        private set
    private var start = -1L

    init { if (showing) last = WeakReference(connection) }

    fun elapsed(now: Long, skip: Boolean): Long? {
        if (skip) dismiss()
        if (!showing) return null
        if (start < 0) start = now
        val elapsed=(now-start).coerceAtLeast(0L)
        if (elapsed >= DURATION) { dismiss(); return null }
        return elapsed
    }

    fun dismiss(): Boolean {
        val was=showing
        showing=false
        return was
    }
    fun replay(now: Long) { start=now; showing=true }

    fun draw(g:GuiGraphics,font:Font,letters:TerminalTypography,w:Int,h:Int,header:WorkbenchArea,
             time:Long,readings:ChaosWorkbenchReadings) {
        val t=time/DURATION.toFloat()
        val dock=smooth((t-.70f)/.30f)
        val reveal=smooth(t/.10f)
        val large=(minOf(w,h)*.24f).coerceIn(44f,96f)
        val x=(w*.106f)*(1-dock)+(header.x+8)*dock
        val y=(h*.35f)*(1-dock)+(header.y+(header.height-19)/2)*dock
        val size=large+(19-large)*dock
        val veil=(.48f*(1-dock)*reveal)
        if (veil>0f) {
            // The right-hand machine stays in the same real 3D pass. No second starfield, capture or FBO.
            g.fillGradient(0,0,w,h,ink(0x081320,veil*.58f),ink(0x070b14,veil))
        }
        BrandClient.drawCeremonial(g,x,y,size,BrandClient.Tone.MONO_LIGHT,reveal.coerceAtLeast(.03f))
        val left=x.roundToInt()
        val baseline=(h*.35f+large+9).roundToInt()
        val textW=(w-left-9).coerceAtLeast(20)
        fun line(source:Component,dy:Int,em:Int,rgb:Int,opacity:Float,role:Role) {
            if (opacity<.04f) return
            letters.draw(g,font,source,left,baseline+dy,textW,role.em(w,h,em),ink(rgb,opacity),role)
        }
        val brand=reveal*(1-smooth((t-.28f)/.13f))
        val ops=smooth((t-.34f)/.13f)*(1-dock)
        line(chaosText("r6.group"),0,if (w<420) 18 else 24,0xf1f2f6,brand,Role.TITLE)
        line(chaosText("ops.openSeal"),if(w<420) 20 else 27,10,0xc2c8d1,brand,Role.LABEL)
        line(chaosText("workbench.shortBrand"),0,if (w<420) 18 else 24,0xf1f2f6,ops,Role.TITLE)
        val status = if(readings.controllerCurrent) chaosText("ops.openLink",readings.phase)
                     else chaosText("ops.openWait")
        line(status,if(w<420) 20 else 27,10,0xd5d8de,ops,Role.LABEL)
        if (t < .92f) letters.draw(g,font,chaosText("ops.skip"),left,h-16,textW,
            Role.LABEL.em(w,h,9),0xffadb4c1.toInt(),Role.LABEL)
    }

    companion object {
        const val DURATION=5600L
        private var last=WeakReference<Any?>(null)
        private fun smooth(v:Float):Float { val x=v.coerceIn(0f,1f); return x*x*(3f-2f*x) }
        private fun ink(rgb:Int,opacity:Float)=rgb or ((opacity.coerceIn(0f,1f)*255).roundToInt() shl 24)
    }
}
