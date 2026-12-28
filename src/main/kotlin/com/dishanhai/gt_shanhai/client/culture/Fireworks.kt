package com.dishanhai.gt_shanhai.client.culture

import kotlin.math.*

/** Match the seeded strokes in the ink illustration, including its unsigned 32-bit wrap. */
internal class InkRandom(private var state: Int) {
    fun next(): Float {
        state = state * 1664525 + 1013904223
        return (state ushr 8) / 16777216f
    }
}

internal class Fireworks {
    private enum class Ink(val night: Int, val day: Int) {
        CLAY(0xd97757, 0xcf6746), MIDDLE(0xb0aea5, 0x645e54), SHADE(0x64635d, 0x949281), PEN(0xfaf9f5, 0x25231e);
        fun color(light: Boolean) = if (light) day else night
    }

    private class Center(val x: Float, val y: Float, val r: Float)
    private class Ray(val vx: Float, val vy: Float, val speed: Float, val width: Float, val delay: Float, val phase: Float)
    private val seed = InkRandom(522)
    private val main = Center(496.4f, 113.85f, 110.22f)
    private val left = Center(346.8f, 163.02f, 48.83f)
    private val right = Center(635.12f, 71.61f, 35.71f)
    private val groups = arrayOf(
        Burst(0, main, -1400, 5.95f, Ink.CLAY, 45), Burst(1, left, 1500, 5.1f, Ink.MIDDLE, 26),
        Burst(2, right, 3340, 4.92f, Ink.CLAY, 18), Burst(3, main, 5290, 7.2f, Ink.CLAY, 49),
        Burst(4, left, 8040, 5.3f, Ink.PEN, 25), Burst(5, main, 10250, 6.6f, Ink.CLAY, 43),
        Burst(6, right, 12480, 5.42f, Ink.MIDDLE, 19), Burst(7, left, 13990, 5.32f, Ink.CLAY, 24),
        Burst(8, main, 16850, 12.9f, Ink.CLAY, 52), Burst(9, right, 18940, 8.1f, Ink.SHADE, 22),
        Burst(10, left, 20280, 6.96f, Ink.MIDDLE, 27)
    )

    fun popBetween(from: Long, to: Long) = groups.any { from < it.start + 70 && to >= it.start + 70 }

    fun draw(paper: Paper, day: Boolean, time: Float) {
        for (group in groups) group.draw(paper, day, time)
    }

    private inner class Burst(val id: Int, center: Center, val start: Int, val span: Float, val ink: Ink, count: Int) {
        val x = center.x
        val y = center.y
        val r = center.r
        val k = .62f + min(1f, r / 76) * .48f
        val rays = Array(count) { i ->
            val angle = (i + (seed.next() - .5f) * .4f) * 2 * PI.toFloat() / count + id
            val length = r * (.69f + .35f * seed.next()) * if (i % 5 == 2) .82f else 1f
            Ray(cos(angle) * length, sin(angle) * length, .93f + seed.next() * .3f,
                .6f + seed.next(), seed.next() * .26f, seed.next() * 2 * PI.toFloat())
        }

        fun draw(paper: Paper, day: Boolean, t: Float) = with(paper) {
            val age = t - start / 1000f
            if (age < -1.42f || age >= span) return
            val tint = ink.color(day)
            if (age < .55f) {
                val rise = ((age + 1.42f) / 1.42f).coerceIn(0f, 1f)
                val tail = smooth(-1.26f, .48f, age)
                val mid = (rise + tail) / 2
                val drift = if (id % 2 == 1) -17.8f else 13.6f
                fun px(u: Float) = x + drift * (1 - u) * (1 + u * .76f)
                fun py(u: Float) = y + (244.15f - y) * (1 - u).pow(1.69f)
                val a = 1 - smooth(0f, .55f, age)
                thread(px(tail), py(tail), px(mid), py(mid), px(rise), py(rise), 1.8f, tint, a)
                for (j in 1..10) {
                    val u = tail + (rise - tail) * j * .08f
                    spark(px(u) + sin(j * 3.5f) * 2.35f, py(u), .5f, tint, a)
                }
                spark(px(rise), py(rise), 1.15f + rise * 2.4f, tint, a)
            }
            if (age <= 0) return
            val power = smooth(0f, .17f, age) * (1 - smooth(span * .59f, span, age))
            val open = 1 - max(0f, 1 - age / 2.2f).pow(3)
            spark(x, y, k * (4f + 4f * sin(PI.toFloat() * open)), tint, power)
            val sag = r * (.049f + .143f * age / span)
            for ((i, b) in rays.withIndex()) {
                val u = ((age - b.delay) / 2.48f * b.speed).coerceIn(0f, 1f)
                if (u <= 0) continue
                val m = 1 - (1 - u).pow(3.1f)
                val tx = b.vx * m
                val ty = b.vy * m + sag * m * m
                val mx = tx * .46f + sin(b.phase) * r * .076f * m
                val my = b.vy * m * .5f - sag * m * .27f
                fun px(v: Float) = x + 2 * (1 - v) * v * mx + v * v * tx
                fun py(v: Float) = y + 2 * (1 - v) * v * my + v * v * ty
                val a = power * (.82f + .13f * cos(age * 2 + b.phase))
                val head = .84f + .07f * sin(i * 3.9f)
                val base = .034f + b.delay * .39f
                val half = .5f * head + .06f
                val pen = if (i % 4 == 1) Ink.MIDDLE.color(day) else tint
                val width = k * b.width * if (i % 4 == 0) 1.7f else 1f
                thread(px(base), py(base), 2 * px(half) - (px(base) + px(head)) / 2,
                    2 * py(half) - (py(base) + py(head)) / 2, px(head), py(head), width, pen, a)
                thread(px(head + .055f), py(head + .055f), px(.955f), py(.955f), x + tx, y + ty, k, pen, a, 2)
                if (m > .63f) {
                    val size = if (i % 11 == 0) 2.4f + sin(age * 2 + b.phase) else b.width * .86f
                    spark(px(1.06f), py(1.06f), k * size, pen, a * smooth(.63f, .96f, m))
                    if (i % 3 == 0) spark(px(1.13f), py(1.13f), .62f * k, Ink.MIDDLE.color(day), a)
                }
                if (i % 2 == 0 && r > 47) {
                    thread(px(base), py(base), (x + px(.58f)) / 2 - ty * .031f, (y + py(.58f)) / 2 + tx * .031f,
                        px(.58f) - ty * .042f, py(.58f) + tx * .042f, k * .69f, pen, a * .68f, 3)
                }
            }
            val ripples = InkRandom(317 + id)
            repeat(46) { i ->
                val z = ripples.next()
                val u = (ripples.next() + ripples.next() - 1) * r * .51f
                val row = 251.15f + z * 77.85f
                val center = x + u + sin(z * 17 + t * 1.65f + i * .21f) * z * 7
                val length = (3 + ripples.next() * (2 + z * 25)) * .52f
                val a = open * power * (.32f + ripples.next() * .63f) * (1 - z * .5f)
                thread(center - length, row, center, row - .5f, center + length, row + .2f,
                    .73f + ripples.next() * 1.78f, tint, a, 2)
            }
        }
    }
}
