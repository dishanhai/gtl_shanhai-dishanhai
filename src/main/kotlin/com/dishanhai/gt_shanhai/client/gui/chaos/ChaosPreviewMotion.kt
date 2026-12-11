package com.dishanhai.gt_shanhai.client.gui.chaos

import com.dishanhai.gt_shanhai.client.renderer.chaos.OrbitalTerminalStructure.View
import kotlin.math.PI
import kotlin.math.abs

/** A single camera move from the last drawn pose. No motion is driven by telemetry. */
internal class ChaosPreviewMotion {
    enum class Kind(val duration: Float) { INTRO(480f), ROUTE(350f), FOCUS(450f), RESET(410f) }

    private data class Leg(val from: View, val goal: View, val kind: Kind, val begin: Long)
    private var leg: Leg? = null
    val running: Kind? get() = leg?.kind

    fun stop() { leg = null }

    fun begin(from: View, to: View, kind: Kind, now: Long, reduced: Boolean): View {
        val first = from.at(from.cx(), from.cy(), from.cz(), to.selected())
        val target = to.at(to.gx(), to.gy(), to.gz(), to.selected())
        if (reduced || first == target) {
            stop()
            return target
        }
        leg = Leg(first, target, kind, now)
        return first
    }

    fun sample(now: Long, reduced: Boolean): View? {
        val move = leg ?: return null
        val p = ((now-move.begin)/move.kind.duration).coerceIn(0f,1f)
        if (reduced || p >= 1f) {
            stop()
            return move.goal
        }
        val eased = p*p*p*(10f+p*(-15f+6f*p))
        fun mix(a: Float, b: Float) = a + (b-a)*eased
        val a = move.from
        val b = move.goal
        val yaw = a.yaw() + Math.IEEEremainder((b.yaw()-a.yaw()).toDouble(),2*PI).toFloat()*eased
        val x = mix(a.cx(),b.cx())
        val y = mix(a.cy(),b.cy())
        val z = mix(a.cz(),b.cz())
        return View(yaw,mix(a.pitch(),b.pitch()),mix(a.zoom(),b.zoom()),b.selected(),x,y,z,x,y,z)
    }

    companion object {
        private fun View.at(x: Float,y: Float,z: Float,part: Int) =
            View(yaw(),pitch(),zoom(),part,x,y,z,x,y,z)

        fun intro(target: View) = View(target.yaw()-.24f,target.pitch()+.12f,target.zoom()*.76f,
            target.selected(),target.cx(),target.cy(),target.cz(),target.cx(),target.cy(),target.cz())

        fun route(from: View, oldHeight: Int, height: Int): View {
            if (height < 1 || oldHeight < 1) return from
            val scale=(oldHeight.toFloat()/height).coerceIn(.83f,1.12f)
            if (abs(scale-1f)<.025f) return from
            return View(from.yaw(),from.pitch(),(from.zoom()*scale).coerceIn(.48f,3.1f),
                from.selected(),from.cx(),from.cy(),from.cz(),from.cx(),from.cy(),from.cz())
        }

        fun pulse(now: Long, started: Long, reduced: Boolean): Float {
            if (reduced || started<0) return 0f
            return (1f-(now-started)/310f).coerceIn(0f,1f)
        }
    }
}
