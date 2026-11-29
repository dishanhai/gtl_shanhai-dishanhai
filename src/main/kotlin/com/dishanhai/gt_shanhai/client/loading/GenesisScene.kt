package com.dishanhai.gt_shanhai.client.loading

import java.nio.FloatBuffer
import kotlin.math.*

/** Physical-pixel geometry for the Universal Genesis stage. */
internal class GenesisScene {
    private fun interface CurveSampler { fun evaluate(position: Double) }

    private val path = Stroke()
    private val point = FloatArray(3)
    private val orbit = DoubleArray(9)
    private lateinit var vertices: FloatBuffer
    private var seconds = 0.0
    private var radius = 0.0
    private var cx = 0.0
    private var cy = 0.0
    private var fold = 0.0
    private var immersion = 0.0
    private var assembly = 0.0
    private var contraction = 0.0

    fun build(out: FloatBuffer, width: Int, height: Int, time: Double, progress: Float,
              exit: Float, activity: Float, detail: Int) {
        vertices = out
        cx = width * .5
        cy = height * .5
        radius = min(width / 3.45, height / 2.64)
        seconds = time
        contraction = exit.toDouble()
        val laws = stage(progress, .17f, .39f)
        fold = stage(progress, .18f, .52f)
        immersion = stage(progress, .42f, .72f)
        assembly = stage(progress, .60f, .87f)
        val connect = stage(progress, .72f, .92f)
        val concrete = stage(progress, .86f, 1f)
        val energy = activity.toDouble()
        val convergence = 1 - .32 * contraction

        if (laws > 0) {
            val rows = if (detail >= 2) 2 else 4
            for (i in -rows..rows) {
                val lane = i / rows.toDouble()
                for (axis in 0..1) {
                    val reveal = (laws * 1.34 - .34 * abs(lane)).coerceIn(0.0, 1.0)
                    if (reveal <= 0) continue
                    curve(0.0, reveal, false, max(.62, radius * .0027),
                        if (axis == 0) GenesisTheme.BLUE else GenesisTheme.VIOLET,
                        .34 * (1 - .67 * concrete) * (1 - contraction), .95, 1.0) { t ->
                        val u = 2 * t - 1
                        val a = if (axis == 0) u else lane
                        val b = if (axis == 0) lane else u
                        val bend = exp(-2.1 * (a * a + b * b))
                        val twist = fold * bend * sin(3.2 * a - 2.8 * b + .24 * sin(seconds * .64))
                        val x = (1.48 * a + .24 * b + .30 * b * twist) * convergence
                        val y = (.53 * b - .26 * a + .51 * twist) * convergence
                        val z = -.43 + .31 * b + .73 * twist + immersion * .18 * sin(6 * (a + b))
                        project(x, y, z)
                    }
                }
            }
        }

        if (fold > 0) {
            for (i in 0 until if (detail == 0) 4 else 3) {
                val extent = (fold * 1.38 - i * .12).coerceIn(0.0, 1.0)
                if (extent <= 0) continue
                configureOrbit(i)
                val start = i * .19
                val travel = start + seconds * (if (i % 2 == 0) .072 / (i + 1) else -.043)
                val scale = (1.29 - i * .15 - .15 * concrete) * convergence
                curve(start, start + extent, extent == 1.0, max(.84, radius * .0042),
                    if (i % 2 == 0) GenesisTheme.BLUE else GenesisTheme.VIOLET,
                    (.48 - i * .075) * (1 - .25 * concrete) * (1 - .78 * contraction), travel, energy) { t ->
                    val angle = t * TAU
                    val wave = angle * (2 + i % 2) + i
                    val shape = 1 + (.12 + .07 * immersion - .09 * concrete) * sin(wave)
                    val x = scale * shape * cos(angle)
                    val y = scale * (.75 + .055 * i) * shape * sin(angle)
                    val z = scale * (.12 + .26 * immersion) * sin(2 * angle + i * 1.7) * (1 - .60 * assembly)
                    project(orbit[0] * x + orbit[1] * y + orbit[2] * z,
                        orbit[3] * x + orbit[4] * y + orbit[5] * z,
                        orbit[6] * x + orbit[7] * y + orbit[8] * z)
                }
            }
        }

        if (detail < 2 && immersion > 0 && contraction < 1) {
            // Infall trajectories terminate on the four lobes of the mark.
            for (i in 0 until 4) {
                val heading = i * PI / 2 + .26
                curve(0.0, immersion, false, max(.70, radius * .0032), GenesisTheme.GOLD,
                    (.62 - .29 * concrete) * (1 - contraction), seconds * .105 + i * .39, energy) { t ->
                    val sweep = heading + (1 - t) * (1 - .46 * assembly)
                    val distance = (.34 + .90 * (1 - t).pow(1.4)) * convergence
                    project(cos(sweep) * distance, sin(sweep) * distance * .78,
                        .42 * sin(PI * t + i * .52) + .17)
                }
            }
        }

        if (detail < 2 && connect > 0 && contraction < 1) {
            for (i in 0 until 6) {
                val sign = if (i < 3) -1 else 1
                val lane = i % 3 - 1
                val reveal = (connect * 1.22 - .11 * abs(lane)).coerceIn(0.0, 1.0)
                curve(0.0, reveal, false, max(.71, radius * .003), GenesisTheme.BLUE,
                    .65 * (1 - contraction), seconds * .095 + i * .22, energy) { t ->
                    val x = sign * (.43 + 1.12 * t) * convergence
                    val y = (lane * (.09 + .35 * soft(t, .32, .69)) - .10 * sign) * convergence
                    project(x, y, -.1 + .14 * lane)
                }
                if (reveal == 1.0) {
                    project(sign * 1.55 * convergence, (lane * .44 - .10 * sign) * convergence, -.1 + .14 * lane)
                    diamond(point[0], point[1], point[2], max(1.5, radius * .011), GenesisTheme.GOLD, .80 * (1 - contraction))
                }
            }
        }

    }

    private fun configureOrbit(i: Int) {
        val tilt = tilts[i] + .26 * sin(seconds * rates[i] + i * 1.62) * (1 - contraction)
        val heading = headings[i] + .21 * sin(seconds * rates[(i + 1) % rates.size])
        val roll = .25 * sin(seconds * rates[i] * .73 + i * .92) + .30 * fold
        val ct = cos(tilt); val st = sin(tilt)
        val ch = cos(heading); val sh = sin(heading)
        val cr = cos(roll); val sr = sin(roll)
        // Independent inclination and precession, composed as Rz(heading) Rx(tilt) Ry(roll).
        orbit[0] = ch * cr - sh * st * sr
        orbit[1] = -sh * ct
        orbit[2] = ch * sr + sh * st * cr
        orbit[3] = sh * cr + ch * st * sr
        orbit[4] = ch * ct
        orbit[5] = sh * sr - ch * st * cr
        orbit[6] = -ct * sr
        orbit[7] = st
        orbit[8] = ct * cr
    }

    private fun project(x: Double, y: Double, z: Double, scale: Double = 3.8 / (3.8 - z)) {
        point[0] = (cx + radius * x * scale).toFloat()
        point[1] = (cy + radius * y * scale).toFloat()
        point[2] = z.toFloat()
    }

    private fun curve(start: Double, end: Double, closed: Boolean, half: Double,
                      rgb: Int, alpha: Double, travel: Double, energy: Double,
                      sampler: CurveSampler) {
        path.clear()
        sampler.evaluate(start)
        path.push(start, point[0], point[1], point[2])
        // Seed the adaptive search to avoid missing an inflection or a multi-lobed interval.
        val seeds = 16
        for (i in 1..seeds) {
            val next = start + (end - start) * i / seeds
            sampler.evaluate(next)
            subdivide(next, point[0], point[1], point[2], 0, sampler)
            if (next >= end) break
        }
        ribbon(closed, half.toFloat(), rgb, alpha, travel, energy)
    }

    private fun subdivide(t: Double, x: Float, y: Float, z: Float, depth: Int, sampler: CurveSampler) {
        val last = path.count - 1
        val mid = (path.t[last] + t) * .5
        sampler.evaluate(mid)
        val mx = point[0]; val my = point[1]; val mz = point[2]
        if (depth < 5 && needsSplit(last, t, x, y, mx, my, sampler)) {
            subdivide(mid, mx, my, mz, depth + 1, sampler)
            subdivide(t, x, y, z, depth + 1, sampler)
        } else path.push(t, x, y, z)
    }

    private fun needsSplit(last: Int, t: Double, x: Float, y: Float, mx: Float, my: Float,
                           sampler: CurveSampler): Boolean {
        val ax = path.x[last]; val ay = path.y[last]
        if (chordError(ax, ay, x, y, mx, my, .5) > ERROR_SQUARED) return true
        val from = path.t[last]
        sampler.evaluate(from + (t - from) * .25)
        if (chordError(ax, ay, x, y, point[0], point[1], .25) > ERROR_SQUARED) return true
        sampler.evaluate(from + (t - from) * .75)
        return chordError(ax, ay, x, y, point[0], point[1], .75) > ERROR_SQUARED
    }

    private fun ribbon(closed: Boolean, half: Float, color: Int, alpha: Double, travel: Double, energy: Double) {
        val last = path.count - 1
        for (i in 0..last) {
            val before = if (i > 0) i - 1 else if (closed) last - 1 else 0
            val after = if (i < last) i + 1 else if (closed) 1 else last
            val dx = path.x[after] - path.x[before]
            val dy = path.y[after] - path.y[before]
            val tangentLength = max(.001f, sqrt(dx * dx + dy * dy))
            val edge = half + 1f
            val legX = path.x[after] - path.x[i]
            val legY = path.y[after] - path.y[i]
            val legLength = max(.001f, sqrt(legX * legX + legY * legY))
            val corner = if (after != i) abs((dx * legX + dy * legY) / (tangentLength * legLength)) else 1f
            val miter = edge / max(.50f, corner)
            path.nx[i] = -dy * miter / tangentLength
            path.ny[i] = dx * miter / tangentLength
            val angle = (path.t[i] - travel) * TAU
            val highlight = max(0.0, cos(angle)).pow(48.0) * energy
            val near = soft(path.z[i].toDouble(), -.95, .70)
            path.light[i] = (.33 + .46 * near + .51 * highlight).coerceAtMost(1.0).toFloat()
            path.alpha[i] = (alpha * (.54 + .46 * near) + .29 * highlight * alpha).coerceAtMost(1.0).toFloat()
        }
        for (i in 0 until last) {
            emitSection(i, i + 1, half, color, false, false)
        }
        if (!closed && last > 0) {
            emitSection(0, 0, half, color, true, false)
            emitSection(last, last, half, color, false, true)
        }
    }

    private fun emitSection(a: Int, b: Int, half: Float, color: Int, first: Boolean, last: Boolean) {
        val aCap = if (first) -1 else 0
        val bCap = if (last) 1 else 0
        val cap = if (first || last) 0f else 1f
        strokeVertex(a, -1, half, color, aCap, cap)
        strokeVertex(a, 1, half, color, aCap, cap)
        strokeVertex(b, 1, half, color, bCap, cap)
        strokeVertex(a, -1, half, color, aCap, cap)
        strokeVertex(b, 1, half, color, bCap, cap)
        strokeVertex(b, -1, half, color, bCap, cap)
    }

    private fun strokeVertex(i: Int, side: Int, half: Float, color: Int, extension: Int, cap: Float) {
        val nx = path.nx[i]
        val ny = path.ny[i]
        val along = extension / max(.001f, sqrt(nx * nx + ny * ny))
        vertex(path.x[i] + side * nx + ny * along, path.y[i] + side * ny - nx * along, path.z[i],
            side * (half + 1), half, color, path.light[i], path.alpha[i], if (extension == 0) cap else -1f)
    }

    private fun diamond(x: Float, y: Float, z: Float, radius: Double, color: Int, alpha: Double) {
        val extent = (radius + sqrt(2.0)).toFloat()
        val half = (radius / sqrt(2.0)).toFloat()
        vertex(x, y, z, 0f, half, color, 1f, alpha.toFloat())
        for (i in 0..3) {
            val dx = if (i % 2 == 0) extent * (1 - i) else 0f
            val dy = if (i % 2 != 0) extent * (2 - i) else 0f
            val nextX = if (i % 2 != 0) extent * (i - 2) else 0f
            val nextY = if (i % 2 == 0) extent * (1 - i) else 0f
            if (i != 0) vertex(x, y, z, 0f, half, color, 1f, alpha.toFloat())
            val edge = half + 1
            vertex(x + dx, y + dy, z, edge, half, color, 1f, alpha.toFloat())
            vertex(x + nextX, y + nextY, z, edge, half, color, 1f, alpha.toFloat())
        }
    }

    private fun vertex(x: Float, y: Float, z: Float, edge: Float, half: Float, color: Int, light: Float,
                       alpha: Float, cap: Float = 1f) {
        vertices.put(x).put(y).put(z).put(edge).put(half).put(cap)
            .put(channel(color shr 16, light)).put(channel(color shr 8, light)).put(channel(color, light)).put(alpha)
    }

    private fun channel(color: Int, light: Float) = (color and 255) / 255f * (.53f + .47f * light)

    private class Stroke {
        val t = DoubleArray(1025)
        val x = FloatArray(1025)
        val y = FloatArray(1025)
        val z = FloatArray(1025)
        val nx = FloatArray(1025)
        val ny = FloatArray(1025)
        val light = FloatArray(1025)
        val alpha = FloatArray(1025)
        var count = 0

        fun clear() { count = 0 }
        fun push(time: Double, px: Float, py: Float, depth: Float) {
            t[count] = time
            x[count] = px
            y[count] = py
            z[count++] = depth
        }
    }

    companion object {
        private const val TAU = 2 * PI
        private const val ERROR_SQUARED = .12 * .12
        private val tilts = doubleArrayOf(.98, 1.22, .82, 1.38)
        private val headings = doubleArrayOf(-.35, .53, -1.12, 1.26)
        private val rates = doubleArrayOf(.374, .283, .194, .133)

        private fun stage(value: Float, start: Float, end: Float) = soft(value.toDouble(), start.toDouble(), end.toDouble())
        private fun soft(value: Double, start: Double, end: Double): Double {
            val t = ((value - start) / (end - start)).coerceIn(0.0, 1.0)
            return t * t * (3 - 2 * t)
        }

        private fun chordError(ax: Float, ay: Float, bx: Float, by: Float, mx: Float, my: Float, along: Double): Double {
            val dx = mx - (ax + (bx - ax) * along)
            val dy = my - (ay + (by - ay) * along)
            return dx * dx + dy * dy
        }
    }
}
