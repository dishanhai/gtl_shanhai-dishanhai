
package com.dishanhai.gt_shanhai.client.gui.chaos

import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea
import kotlin.math.abs
import kotlin.math.min

/**
 * Presentation coordinates only: the archive keeps one render target, camera and projection.
 * The visible transform and its picking inverse always come from the same frame.
 */
internal class ChaosArchiveChoreography {
    data class Frame(val raster: WorkbenchArea,val clip: WorkbenchArea,val x: Float,val y: Float,val scale: Float) {
        val width get()=raster.width*scale
        val height get()=raster.height*scale
        fun u(screenX: Double)=(screenX-x)/width
        fun v(screenY: Double)=(screenY-y)/height
        fun screenX(u: Float)=x+u*width
        fun screenY(v: Float)=y+v*height
        fun contains(px: Double,py: Double)=clip.contains(px,py) && u(px) in 0.0..<1.0 && v(py) in 0.0..<1.0
    }

    private var shown: Frame?=null
    private var origin: Frame?=null
    private var target: Frame?=null
    private var start=0L
    private var duration=365L
    val moving get()=origin!=null

    fun hide() { shown=null; origin=null; target=null }

    fun present(raster: WorkbenchArea, area: WorkbenchArea, now: Long, reduced: Boolean, millis: Long = 365L): Frame? {
        if(raster.width<10 || raster.height<10 || area.width<10 || area.height<10) {
            hide()
            return null
        }
        // Allow air outside the silhouette; the clip still masks any manually zoomed geometry.
        val footprint=min(raster.width.toFloat(),1.50f*raster.height)
        val scale=min(1f,min(area.width/footprint,area.height.toFloat()/raster.height))
        val goal=Frame(raster,area,area.x+(area.width-raster.width*scale)/2f,
            area.y+(area.height-raster.height*scale)/2f,scale)
        val before=shown
        if(reduced || before==null || before.raster!=raster) {
            origin=null
            target=goal
            shown=goal
            return goal
        }
        if(goal!=target) {
            origin=before
            target=goal
            start=now
            duration=millis
        }
        val a=origin ?: return goal.also { shown=it }
        val t=((now-start)/duration.toFloat()).coerceIn(0f,1f)
        if(t>=1f) {
            origin=null
            shown=goal
            return goal
        }
        val e=t*t*t*(10f+t*(-15f+6f*t))
        fun m(a: Float,b: Float)=a+(b-a)*e
        fun m(a: Int,b: Int)=m(a.toFloat(),b.toFloat()).toInt()
        return Frame(raster,WorkbenchArea(
            m(a.clip.x,area.x),m(a.clip.y,area.y),m(a.clip.width,area.width),m(a.clip.height,area.height)),
            m(a.x,goal.x),m(a.y,goal.y),m(a.scale,goal.scale)).also { shown=it }
    }

    /** Bounded and reversible from the last visible fraction. Clickable bounds never derive from this. */
    class Drawer {
        private var last=0f
        private var from=0f
        private var goal=0f
        private var start=0L

        fun reset() {last=0f;from=0f;goal=0f;start=0L}

        fun sample(open: Boolean, now: Long, reduced: Boolean): Float {
            val to=if(open) 1f else 0f
            if(reduced) {
                last=to;from=to;goal=to
                return to
            }
            if(to!=goal) {
                from=last
                goal=to
                start=now
            }
            val t=((now-start)/260f).coerceIn(0f,1f)
            val e=t*t*(3f-2f*t)
            last=from+(goal-from)*e
            return last
        }
    }

    /** Only genuine visible pins can originate a trail. No old position is presented as the target. */
    class Anchor {
        data class Trail(val x: Int,val y: Int,val alpha: Float)
        private var key: String?=null
        private var visible=false
        private var px=0
        private var py=0
        private var startX=0
        private var startY=0
        private var start=-1L

        fun hide() { visible=false;start=-1L }

        fun point(id: String,x: Int,y: Int,now: Long,reduced: Boolean): Trail? {
            if(id!=key) {
                start=if(visible && !reduced && abs(x-px)+abs(y-py)>12) now else -1L
                startX=px;startY=py;key=id
            }
            px=x;py=y;visible=true
            if(reduced || start<0) {start=-1L;return null}
            val t=((now-start)/225f).coerceIn(0f,1f)
            if(t>=1f) {start=-1L;return null}
            val e=1f-(1f-t)*(1f-t)*(1f-t)
            return Trail((startX+(x-startX)*e).toInt(),(startY+(y-startY)*e).toInt(),1f-t)
        }
    }
}
