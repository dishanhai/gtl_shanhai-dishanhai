package com.dishanhai.gt_shanhai.common.machine.starlifter

import kotlin.math.abs

internal class StellarResearchCamera {
    data class Pose(val x: Double, val y: Double, val scale: Double)

    var pose = Pose(0.0, 0.0, .86)
        private set
    private var destination = pose
    private var frame = -1L
    private var zooming = false
    private var zoomX = 0.0
    private var zoomY = 0.0
    private var velocityX = 0.0
    private var velocityY = 0.0
    private var dragPose: Pose? = null
    private var dragSample = 0L
    private var dragDistance = 0.0
    private val frameOutput = DoubleArray(6)
    var lod = 1.7
        private set

    val dragging get() = dragPose != null

    fun worldX(view: ResearchArea, x: Double) = pose.x + (x - view.cx) / pose.scale
    fun worldY(view: ResearchArea, y: Double) = pose.y + (y - view.cy) / pose.scale
    fun screenX(view: ResearchArea, x: Double) = view.cx + (x - pose.x) * pose.scale
    fun screenY(view: ResearchArea, y: Double) = view.cy + (y - pose.y) * pose.scale

    fun visible(view: ResearchArea) = ResearchArea(worldX(view, view.left), worldY(view, view.top),
        worldX(view, view.right), worldY(view, view.bottom))

    fun advance(now: Long, reduced: Boolean) {
        val dt = if (frame < 0) 0.0 else (now - frame).coerceIn(0, 100) / 1000.0
        frame = now
        StarLifterRust.researchFrame(frameOutput, pose.x, pose.y, pose.scale, destination.x, destination.y,
            destination.scale, if (dragging) 0.0 else velocityX, if (dragging) 0.0 else velocityY,
            zoomX, zoomY, dt, lod, if (reduced) 2 else if (zooming) 1 else 0)
        lod = frameOutput[5]
        if (dragging) return
        pose = Pose(frameOutput[0], frameOutput[1], frameOutput[2])
        if (velocityX != 0.0 || velocityY != 0.0) destination = pose
        velocityX = frameOutput[3]
        velocityY = frameOutput[4]
        if (pose == destination) zooming = false
    }

    fun restore(value: Pose) {
        pose = value
        destination = value
        zooming = false
        dragPose = null
        velocityX = 0.0
        velocityY = 0.0
    }

    fun translate(x: Double, y: Double) {
        pose = pose.copy(x = pose.x + x, y = pose.y + y)
        destination = destination.copy(x = destination.x + x, y = destination.y + y)
        dragPose = dragPose?.let { it.copy(x = it.x + x, y = it.y + y) }
    }

    fun focus(x: Double, y: Double, scale: Double = destination.scale, immediate: Boolean = false) {
        restore(pose)
        destination = Pose(x, y, scale)
        if (immediate) restore(destination)
    }

    fun fit(view: ResearchArea, graph: ResearchArea, immediate: Boolean = false) =
        focus(graph.cx, graph.cy, minOf(view.width / graph.width, view.height / graph.height).coerceIn(.0001, 1.4), immediate)

    @JvmOverloads
    fun zoom(view: ResearchArea, x: Double, y: Double, wheel: Double, reduced: Boolean, minimum: Double = .0001) {
        val scale = StarLifterRust.researchZoom(destination.scale, wheel).coerceAtLeast(minimum)
        val anchorX = worldX(view, x)
        val anchorY = worldY(view, y)
        restore(pose)
        zoomX = x - view.cx
        zoomY = y - view.cy
        destination = Pose(anchorX - zoomX / scale, anchorY - zoomY / scale, scale)
        if (reduced) restore(destination) else zooming = true
    }

    fun begin(now: Long) {
        restore(pose)
        dragPose = pose
        dragDistance = 0.0
        dragSample = now
    }

    fun drag(dx: Double, dy: Double, now: Long) {
        if (!dragging) return
        val x = -dx / pose.scale
        val y = -dy / pose.scale
        pose = Pose(pose.x + x, pose.y + y, pose.scale)
        destination = pose
        dragDistance += abs(dx) + abs(dy)
        val elapsed = (now - dragSample).coerceIn(8, 120) / 1000.0
        velocityX = .35 * velocityX + .65 * x / elapsed
        velocityY = .35 * velocityY + .65 * y / elapsed
        dragSample = now
    }

    fun release(now: Long, reduced: Boolean): Boolean {
        val origin = dragPose ?: return false
        dragPose = null
        val click = dragDistance <= 2
        if (click) restore(origin)
        else if (reduced || now - dragSample > 90) restore(pose)
        return click
    }

    fun cancel(): Boolean {
        val before = dragPose ?: return false
        restore(before)
        return true
    }

}
