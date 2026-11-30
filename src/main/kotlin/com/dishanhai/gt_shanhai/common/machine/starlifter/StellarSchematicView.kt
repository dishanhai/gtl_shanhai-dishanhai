package com.dishanhai.gt_shanhai.common.machine.starlifter

/** The fixed plate is independent of scissor, GUI scale and document scroll. */
internal class StellarSchematicView(val viewport: ResearchArea) {
    val unit = minOf(viewport.width / 276, viewport.height / 148)
    val cameraSpace = ResearchArea(-viewport.width / (2 * unit), -viewport.height / (2 * unit),
        viewport.width / (2 * unit), viewport.height / (2 * unit))

    fun localX(x: Double) = (x - viewport.cx) / unit
    fun localY(y: Double) = (y - viewport.cy) / unit
    fun x(camera: StellarResearchCamera, world: Double) = viewport.cx + camera.screenX(cameraSpace, world) * unit
    fun y(camera: StellarResearchCamera, world: Double) = viewport.cy + camera.screenY(cameraSpace, world) * unit
    fun plate(camera: StellarResearchCamera) = ResearchArea(x(camera, -128.0), y(camera, -64.0),
        x(camera, 128.0), y(camera, 64.0))
}

/** Stages illustrate the schematic. Server telemetry never drives or derives from this clock. */
internal class StellarSchematicPlayback {
    var time = 0.0
        private set
    var playing = false
        private set
    var looping = false
    private var rateIndex = 2
    val rate get() = RATES[rateIndex]
    private var lastFrame = -1L

    fun cycleRate() { rateIndex = (rateIndex + 1) % RATES.size }
    fun suspend() { lastFrame = -1L }
    fun seek(position: Double, duration: Double) { time = position.coerceIn(0.0, duration); suspend() }
    fun toggle(duration: Double) {
        if (!playing && time >= duration) seek(0.0, duration)
        playing = !playing
        suspend()
    }
    fun reset() { time = 0.0; playing = false; suspend() }
    fun replay(duration: Double) { seek(0.0, duration); playing = true }
    fun step(duration: Double) {
        playing = false
        seek((kotlin.math.floor(time / STAGE_SECONDS) + 1) * STAGE_SECONDS, duration)
    }
    fun sample(now: Long, duration: Double): Boolean {
        val previous = lastFrame
        lastFrame = now
        if (!playing || previous < 0 || now - previous !in 0..250) return false
        time += (now - previous) * .001 * rate
        if (time < duration) return false
        if (looping) time %= duration else { time = duration; playing = false }
        return !looping
    }

    companion object {
        const val STAGE_SECONDS = 1.25
        private val RATES = doubleArrayOf(.25, .5, 1.0, 2.0, 4.0)
    }
}
