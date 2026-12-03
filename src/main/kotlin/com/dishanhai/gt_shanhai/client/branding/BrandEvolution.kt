// Author: dishanhai
package com.dishanhai.gt_shanhai.client.branding

import com.dishanhai.gt_shanhai.common.branding.BrandRegistry
import com.dishanhai.sh_better_ui.client.gui.scaled.UiKeyframeAnimation
import com.google.gson.Gson
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.util.Mth
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

internal object BrandEvolution {
    enum class Preset { EPIC, STANDARD, ENGINEERING, DAILY, REDUCED }
    enum class Mode { MAIN, GENESIS_ARCHIVE }

    private data class Config(val version: Int, val acts: FloatArray, val presets: Map<String, List<LongArray>>,
                              val transition: Long, val linkParticles: Int, val historicalNodes: List<FloatArray>,
                              val historicalEdges: List<IntArray>)
    private data class Geometry(val version: Int, val tracks: List<Track>, val nodes: List<FloatArray>,
                                val sequence: List<FloatArray>)
    private data class Track(val id: String, val from: List<FloatArray>, val to: List<FloatArray>,
                             val width: FloatArray, val colors: List<String>, val window: FloatArray) {
        val fromRgb get() = colors[0].substring(1).toInt(16)
        val toRgb get() = colors[1].substring(1).toInt(16)
    }
    private val config = read("opening.json", Config::class.java)
    private val geo = read("evolution_geometry.json", Geometry::class.java)
    private val presets = Preset.entries.associateWith { preset ->
        config.presets.getValue(preset.name.lowercase(java.util.Locale.ROOT)).map {
            UiKeyframeAnimation.Keyframe(it[0], it[1].toFloat())
        }
    }
    private val colors = geo.tracks.map { it.fromRgb to it.toRgb }
    val transition get() = config.transition
    val duration get() = config.acts.last()
    private val nodes = config.historicalNodes
    fun hasScore(preset: Preset) = preset != Preset.DAILY && preset != Preset.REDUCED

    init {
        require(config.version == 1 && geo.version == 1)
        require(config.acts.size == 9 && config.acts.first() == 0f &&
            (1 until config.acts.size).all { config.acts[it] > config.acts[it - 1] })
        require(presets.values.all { frames ->
            frames.first().atMs() == 0L && frames.size >= 2 && frames.last().value() <= duration &&
                frames.zipWithNext().all { (a, b) -> b.atMs() > a.atMs() && b.value() > a.value() }
        })
        require(geo.nodes.size == 12 && geo.sequence.size == 24)
        require(geo.tracks.map { it.id }.distinct().size == geo.tracks.size)
        require(geo.tracks.all { t -> t.from.size == t.to.size && t.from.size >= 3 &&
            (t.from + t.to).all { it.size == 2 && it.all(Float::isFinite) } &&
            t.window.size == 2 && t.window[0] < t.window[1] && t.window.last() <= duration &&
            t.width.size == 2 && t.width.all { it.isFinite() && it >= 0f } })
        require(config.historicalEdges.all { it.size == 2 && it.all(nodes.indices::contains) })
        require(config.linkParticles in 0..16 && transition in 100..500)
    }

    fun clock(preset: Preset) = UiKeyframeAnimation(presets.getValue(preset))
    fun act(time: Float) = (config.acts.indexOfLast { time >= it }).coerceIn(0, config.acts.lastIndex - 1)
    fun handoff(time: Float) = cue(time, 7)

    private fun <T> read(file: String, type: Class<T>): T = requireNotNull(
        BrandEvolution::class.java.getResourceAsStream("/assets/gt_shanhai/${BrandRegistry.FOLDER}$file")
    ).bufferedReader(Charsets.UTF_8).use { Gson().fromJson(it, type) }

    private fun ramp(time: Float, from: Float, to: Float) = BrandAnimation.ease((time - from) / (to - from))
    private fun cue(time: Float, act: Int) = ramp(time, config.acts[act], config.acts[act + 1])
    private fun mixRgb(from: Int, to: Int, amount: Float): Int {
        fun channel(shift: Int) = Mth.lerp(amount, (from shr shift and 255).toFloat(), (to shr shift and 255).toFloat()).toInt()
        return channel(16) shl 16 or (channel(8) shl 8) or channel(0)
    }

    private val histories = mapOf(
        Mode.MAIN to listOf(BrandRegistry.BLUE_STAR) + List(3) { BrandRegistry.ANONYMOUS },
        Mode.GENESIS_ARCHIVE to listOf(BrandRegistry.BLUE_STAR) + BrandRegistry.genesisArchives()
    )

    fun warm(g: GuiGraphics, preset: Preset, mode: Mode, map: BrandCollection.Map, diameter: Float) {
        if (preset == Preset.EPIC || preset == Preset.STANDARD) {
            histories.getValue(mode).forEach { BrandClient.prefetch(g, it, diameter*.25f) }
            BrandClient.prefetch(g, BrandRegistry.COMMUNITY, diameter*.63f)
        }
        if (preset != Preset.REDUCED) BrandClient.prefetch(g, BrandRegistry.GROUP, diameter*.68f)
        BrandCollection.warm(g, map, diameter)
    }

    fun draw(g: GuiGraphics, time: Float, cx: Float, cy: Float, diameter: Float, mode: Mode,
             map: BrandCollection.Map, still: Boolean, railX: Float, railY: Float, railSize: Float, opacity: Float) {
        if (still) {
            BrandCollection.draw(g, map, cx, cy, diameter, opacity = opacity)
            return
        }
        val act = act(time)
        val dissolve = cue(time, 7)
        val groupSize = diameter * .68f
        if (act <= 3 || time < 9300f) drawHistories(g, time, cx, cy, diameter, histories.getValue(mode), opacity)
        if (time in 6500f..12500f) drawMorph(g, time, cx, cy, diameter*.68f, opacity)
        if (time >= 10350f && act < 6) {
            BrandClient.drawAnimated(g, BrandRegistry.GROUP, cx-groupSize/2, cy-groupSize/2, groupSize,
                ramp(time, 10350f, 12250f), ramp(time, 10350f, 11900f) * opacity)
        }
        if (act >= 6) {
            val collection = cue(time, 6)
            val start = map.core.side * diameter
            if (collection < 1f) {
                val size = Mth.lerp(collection, groupSize, start)
                BrandCollection.draw(g, map, cx, cy, diameter, collection, opacity = opacity, drawCore = false)
                BrandClient.drawAnimated(g, map.root, cx-size/2, cy-size/2, size, 1f, opacity)
            } else {
                BrandCollection.draw(g, map, cx, cy, diameter, opacity = opacity*(1f-dissolve), drawCore = false)
                val size = Mth.lerp(dissolve, start, railSize)
                val x = Mth.lerp(dissolve, cx, railX)
                val y = Mth.lerp(dissolve, cy, railY)
                BrandClient.drawAnimated(g, map.root, x-size/2, y-size/2, size, 1f,
                    opacity*(1f-ramp(dissolve, .64f, 1f)))
            }
        }
    }

    private fun drawHistories(g: GuiGraphics, time: Float, cx: Float, cy: Float, diameter: Float,
                              histories: List<BrandRegistry.Brand>, opacity: Float) {
        val trackSize = diameter*.685f
        val travel = cue(time, 1)
        val link = cue(time, 2)
        val become = cue(time, 3)
        val withdraw = 1f-ramp(time, 8500f, 9280f)
        val lines = BrandLines(g)
        if (time < 1800f) {
            val spark = ramp(time, 0f, 720f) * (1f-ramp(time, 900f, 1800f))
            val size = 2f + 5f * spark
            val ink = BrandLines.ink(0xd5b77b, spark * opacity)
            lines.triangle(cx, cy-size, cx+size*.34f, cy, cx-size*.34f, cy, ink)
            lines.triangle(cx, cy+size, cx-size*.34f, cy, cx+size*.34f, cy, ink)
        }
        for ((index, linkIds) in config.historicalEdges.withIndex()) {
            val amount = ramp(link, index*.12f, .54f+index*.13f)
            val from = nodes[linkIds[0]]
            val to = nodes[linkIds[1]]
            val x = cx + from[0]*diameter
            val y = cy + from[1]*diameter
            val dx = (to[0]-from[0])*diameter
            val dy = (to[1]-from[1])*diameter
            lines.line(x+dx*.15f, y+dy*.15f, x+dx*(.15f+.7f*amount), y+dy*(.15f+.7f*amount), 1f,
                BrandLines.ink(0x7fa9c6, amount*(1f-become)*.65f * opacity))
            for (particle in 0 until config.linkParticles / config.historicalEdges.size) {
                val t = (time/910f + index*.23f + particle*.5f) % 1f
                if (t in .15f..(.15f+.7f*amount)) {
                    val px = x+dx*t
                    val py = y+dy*t
                    lines.line(px-1, py, px+1, py, 1.8f, BrandLines.ink(0xd5b77b, amount*(1f-become) * opacity))
                }
            }
        }
        if (become > 0f) {
            for ((i, position) in geo.nodes.withIndex()) {
                val angle = i * PI / 6
                val x = cx + Mth.lerp(become, sin(angle).toFloat()*.30f*diameter, (position[0]-128)*trackSize/256)
                val y = cy + Mth.lerp(become, -cos(angle).toFloat()*.30f*diameter, (position[1]-128)*trackSize/256)
                val size = Mth.lerp(become, .5f, 2.2f)
                lines.triangle(x, y-size, x+size, y, x-size, y, BrandLines.ink(0xe2e9f0, become * opacity))
                lines.triangle(x, y+size, x-size, y, x+size, y, BrandLines.ink(0xe2e9f0, become * opacity))
            }
        }
        g.flush()
        for ((i, brand) in histories.withIndex()) {
            val present = if (i == 0) 1f else ramp(time, 1650f + i*340f, 2625f + i*405f)
            val point = nodes[i]
            val x = cx + point[0]*diameter * if (i == 0) travel else 1.7f - .7f*present
            val y = cy + point[1]*diameter * if (i == 0) travel else 1.7f - .7f*present
            val side = diameter * if (i == 0) Mth.lerp(travel, .51f, .20f) else (.16f + present*.04f)
            BrandClient.drawAnimated(g, brand, x-side/2, y-side/2, side, if (i == 0) cue(time, 0) else present,
                present * (1f - become*.67f) * withdraw * opacity)
        }
        val complete = ramp(time, 7230f, 8350f) * (1f-ramp(time, 8510f, 9300f))
        if (complete > 0f) BrandClient.drawAnimated(g, BrandRegistry.COMMUNITY,
            cx-trackSize/2, cy-trackSize/2, trackSize, 1f, complete * opacity)
    }

    private fun drawMorph(g: GuiGraphics, time: Float, cx: Float, cy: Float, size: Float, opacity: Float) {
        val assemble = ramp(time, 6530f, 8320f)
        val lock = 1f-ramp(time, 11400f, 12250f)
        val pixels = size / 256
        val lines = BrandLines(g)
        for ((index, track) in geo.tracks.withIndex()) {
            val phase = ramp(time, track.window[0], track.window[1])
            val count = min(track.from.lastIndex, (assemble * track.from.lastIndex).toInt())
            val ink = BrandLines.ink(mixRgb(colors[index].first, colors[index].second, phase), assemble*lock * opacity)
            var x = cx + (Mth.lerp(phase, track.from[0][0], track.to[0][0])-128)*pixels
            var y = cy + (Mth.lerp(phase, track.from[0][1], track.to[0][1])-128)*pixels
            for (i in 1..count) {
                val nx = cx + (Mth.lerp(phase, track.from[i][0], track.to[i][0])-128)*pixels
                val ny = cy + (Mth.lerp(phase, track.from[i][1], track.to[i][1])-128)*pixels
                if (track.id == "starfire") lines.triangle(cx, cy, x, y, nx, ny, ink)
                else lines.line(x, y, nx, ny, Mth.lerp(phase, track.width[0], track.width[1])*pixels, ink)
                x = nx
                y = ny
            }
        }
        for ((i, point) in geo.sequence.withIndex()) {
            val shift = (i % 6)*135f
            val amount = ramp(time, 8600f+shift, 10300f+shift)
            if (amount <= 0f) continue
            val angle = (point[0]+90)*PI/180
            val dx = cos(angle).toFloat()*4.2f*pixels
            val dy = sin(angle).toFloat()*4.2f*pixels
            val spread = Mth.lerp(amount, 1.24f, 1f)
            val x = cx+(point[1]-128)*pixels*spread
            val y = cy+(point[2]-128)*pixels*spread
            lines.line(x-dx,y-dy,x+dx,y+dy,4.5f*pixels, BrandLines.ink(0xe2e9f0, amount*lock * opacity))
        }
        g.flush()
    }
}
