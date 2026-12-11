package com.dishanhai.gt_shanhai.client.gui.chaos

import kotlin.math.roundToInt
import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea

/** All values are sampled with the frame's monotonic time. Retargeting preserves the displayed value and speed. */
internal class ChaosTransitionCoordinator {
    data class Motion(val value: Float, val speed: Float)
    class Track(initial: Float, private val bounded: Boolean = true) {
        private var from = Motion(initial, 0f)
        private var target = initial
        private var since = 0L
        private var length = 0L

        fun snap(value: Float) {
            from = Motion(value, 0f)
            target = value
            length = 0L
        }

        fun to(value: Float, now: Long, duration: Long) {
            if (value == target) return
            from = sample(now)
            target = value
            since = now
            length = duration
        }

        fun sample(now: Long): Motion {
            if (length <= 0L || now - since >= length) return Motion(target, 0f)
            val p = ((now - since).coerceAtLeast(0L) / length.toFloat()).coerceAtMost(1f)
            val p2 = p*p
            val p3 = p2*p
            val p4 = p3*p
            val p5 = p4*p
            val ease = 10*p3 - 15*p4 + 6*p5
            val tangent = p - 6*p3 + 8*p4 - 3*p5
            val delta = target - from.value
            val value = from.value + delta*ease + from.speed*length*tangent
            val velocity = delta*(30*p2 - 60*p3 + 30*p4)/length +
                from.speed*(1 - 18*p2 + 32*p3 - 15*p4)
            return if (bounded && (value < 0f || value > 1f)) Motion(value.coerceIn(0f, 1f), 0f)
                else Motion(value, velocity)
        }
    }

    /** A closed panel stops handling input immediately but paints its last measured contents to the end of its fade. */
    class Panel<T>(private val opening:Long, private val closing:Long) {
        data class Paint<T>(val content:T, val alpha:Float, val interactive:Boolean)
        private val opacity=Track(0f)
        private var last:T?=null
        private var desired=false
        fun frame(content:T?,now:Long,reduced:Boolean):Paint<T>? {
            if(content!=null)last=content
            if((content!=null)!=desired) {
                desired=content!=null
                val ms=if(reduced)110L else if(desired)opening else closing
                opacity.to(if(desired)1f else 0f,now,ms)
            }
            val amount=opacity.sample(now).value
            if(!desired && amount<=0f)last=null
            return last?.let { Paint(it,amount,desired) }
        }
        fun clear() { last=null; desired=false; opacity.snap(0f) }
    }

    class Viewport {
        private var axes: List<Track>? = null
        fun reset() { axes=null }
        fun frame(goal: WorkbenchArea, now: Long, duration: Long): WorkbenchArea {
            val values=intArrayOf(goal.x,goal.y,goal.width,goal.height)
            val channels=axes ?: values.map { Track(it.toFloat(),false) }.also { axes=it }
            val sample=IntArray(values.size) { i ->
                val channel=channels[i]
                if(duration==0L) channel.snap(values[i].toFloat())
                else channel.to(values[i].toFloat(),now,duration)
                channel.sample(now).value.roundToInt()
            }
            return WorkbenchArea(sample[0],sample[1],sample[2].coerceAtLeast(1),sample[3].coerceAtLeast(1))
        }
    }

    private data class Destination(val id: Any, val apply: () -> Unit)
    private val page = Track(1f)
    val drawer = Track(0f)
    val observation = Viewport()
    private var pending: Destination? = null
    private var arrival = 200L
    private var handoffAt = 0L
    private var routeTarget: Any? = null
    val destination get() = routeTarget
    private var lastFrameAt=Long.MIN_VALUE
    var displayMillis=0L
        private set

    // A stalled frame cannot consume every unseen pose. Do not carry the lost time
    // into the next frame or use this clock for telemetry, audio, or timeouts.
    private fun advanceDisplay(now: Long) {
        if(lastFrameAt!=Long.MIN_VALUE) displayMillis+=(now-lastFrameAt).coerceIn(0L,32L)
        lastFrameAt=maxOf(lastFrameAt,now)
    }

    fun request(id: Any, visible: Any, immediate: Boolean, reduced: Boolean, incoming: Long, apply: () -> Unit) {
        routeTarget=id
        if (immediate) {
            pending = null
            page.snap(1f)
            if (id != visible) apply()
            return
        }
        if (pending?.id == id) return
        if (id == visible) {
            pending = null
            page.to(1f, displayMillis, if (reduced) 60L else 170L)
            return
        }
        if(pending==null) handoffAt=displayMillis + (if(reduced) 50L else 120L)
        pending = Destination(id, apply)
        page.to(0f, displayMillis, if (reduced) 50L else 120L)
        arrival = if (reduced) 60L else incoming
    }

    fun frame(now: Long): Float {
        advanceDisplay(now)
        val next = pending
        if (next != null && displayMillis >= handoffAt) {
            pending = null
            next.apply()
            // Commit at the rendered zero; a late frame does not also tick the new route.
            page.snap(0f)
            page.to(1f, displayMillis, arrival)
        }
        return page.sample(displayMillis).value
    }

    fun settled(): Boolean = pending == null && page.sample(displayMillis).value >= .99999f
}
