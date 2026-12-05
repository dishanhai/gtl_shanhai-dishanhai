package com.dishanhai.gt_shanhai.client.loading

import com.dishanhai.gt_shanhai.client.branding.BrandArtwork
import java.awt.Shape
import java.awt.geom.PathIterator
import kotlin.math.hypot

/** Converts the official, painted SVG shapes into triangles and physical-pixel coverage edges. */
internal object GenesisMark {
    private const val ROOT = "/assets/gt_shanhai/branding/cosmos_union/group/"
    const val STRIDE = 10

    @JvmStatic
    fun load(): FloatArray {
        val artwork = requireNotNull(javaClass.getResourceAsStream(ROOT + "mark.svg")).use { svg ->
            requireNotNull(javaClass.getResourceAsStream(ROOT + "animation.json")).use { timeline ->
                BrandArtwork.load(svg, timeline, true)
            }
        }
        val vertices = ArrayList<Float>()
        var layer = 0
        artwork.forEachLayerShape { name, ink, shape ->
            append(vertices, contours(shape), layer + if (name == BrandArtwork.ACCENT) .5f else 0f,
                ink ?: GenesisTheme.SILVER)
            layer++
        }
        check(vertices.isNotEmpty()) { "The Genesis SVG has no painted geometry" }
        return vertices.toFloatArray()
    }

    private fun contours(shape: Shape): List<List<Point>> = buildList {
        val iterator = shape.getPathIterator(null, .00018)
        val xy = DoubleArray(6)
        var points = ArrayList<Point>()
        while (!iterator.isDone) {
            when (iterator.currentSegment(xy)) {
                PathIterator.SEG_MOVETO, PathIterator.SEG_LINETO -> {
                    val point = Point(xy[0], xy[1])
                    if (point != points.lastOrNull()) points.add(point)
                }
                PathIterator.SEG_CLOSE -> {
                    if (points.first() == points.last()) points.removeLast()
                    if (points.size >= 3) add(points)
                    points = ArrayList()
                }
            }
            iterator.next()
        }
    }

    private fun append(out: MutableList<Float>, contours: List<List<Point>>, layer: Float, ink: Int) {
        val red = (ink shr 16 and 255) / 255f
        val green = (ink shr 8 and 255) / 255f
        val blue = (ink and 255) / 255f
        fun emit(p: Point, edgeX: Double = 0.0, edgeY: Double = 0.0, coverage: Float = 1f) {
            out.add((p.x - .5).toFloat())
            out.add((p.y - .5).toFloat())
            out.add(layer)
            out.add(edgeX.toFloat())
            out.add(edgeY.toFloat())
            out.add(coverage)
            out.add(red)
            out.add(green)
            out.add(blue)
            out.add(((p.x + .46 * p.y) / 1.46).toFloat())
        }

        // JSVG normalizes painted coverage into an Area. Its boundary crossings alternate
        // between filled and empty within a strip, including the inner edges of stroked loops.
        val edges = contours.flatMap { points ->
            points.indices.mapNotNull { i ->
                val a = points[i]
                val b = points[(i + 1) % points.size]
                when {
                    a.y < b.y -> Edge(a, b)
                    b.y < a.y -> Edge(b, a)
                    else -> null
                }
            }
        }
        val rows = contours.flatten().map(Point::y).distinct().sorted()
        for (i in 0 until rows.lastIndex) {
            val top = rows[i]
            val bottom = rows[i + 1]
            if (bottom - top < 1e-10) continue
            val middle = (top + bottom) * .5
            val crossings = edges.filter { middle > it.top.y && middle < it.bottom.y }.sortedBy { it.x(middle) }
            check(crossings.size % 2 == 0) { "Unpaired Genesis SVG boundary" }
            for (j in crossings.indices step 2) {
                val left = crossings[j]
                val right = crossings[j + 1]
                val a = Point(left.x(top), top)
                val b = Point(right.x(top), top)
                val c = Point(right.x(bottom), bottom)
                val d = Point(left.x(bottom), bottom)
                if (b.x > a.x) { emit(a); emit(b); emit(c) }
                if (c.x > d.x) { emit(a); emit(c); emit(d) }
            }
        }

        for (points in contours) {
            val normals = points.indices.map { i -> points[i].outwardTo(points[(i + 1) % points.size]) }
            val joins = points.indices.map { i ->
                val a = normals[(i + points.lastIndex) % points.size]
                val b = normals[i]
                val divisor = (1 + a.x * b.x + a.y * b.y).coerceAtLeast(.35)
                Point((a.x + b.x) / divisor, (a.y + b.y) / divisor)
            }
            for (i in points.indices) {
                val next = (i + 1) % points.size
                val a = points[i]
                val b = points[next]
                val na = joins[i]
                val nb = joins[next]
                emit(a); emit(b); emit(b, nb.x, nb.y, 0f)
                emit(a); emit(b, nb.x, nb.y, 0f); emit(a, na.x, na.y, 0f)
            }
        }
    }

    private data class Edge(val top: Point, val bottom: Point) {
        fun x(y: Double) = top.x + (bottom.x - top.x) * ((y - top.y) / (bottom.y - top.y))
    }

    private data class Point(val x: Double, val y: Double) {
        fun outwardTo(next: Point): Point {
            // Area traversal keeps the filled side to the right of each directed edge.
            val dx = next.x - x
            val dy = next.y - y
            val length = hypot(dx, dy)
            return Point(-dy / length, dx / length)
        }
    }
}
