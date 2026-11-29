package com.dishanhai.gt_shanhai.client.loading

import com.github.weisj.jsvg.geometry.path.BuildHistory
import com.github.weisj.jsvg.geometry.path.PathParser
import org.w3c.dom.Element
import java.awt.geom.Path2D
import java.awt.geom.PathIterator
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.hypot

/** Immutable, resolution-independent triangles and one-pixel coverage edges for the official SVG. */
internal object GenesisMark {
    private const val SOURCE = "/assets/gt_shanhai/branding/cosmos_union/group/mark.svg"
    private val groups = listOf("outer_frame", "secondary_orbit", "central_axis", "core", "primary_orbit", "accent")

    @JvmStatic
    fun load(): FloatArray {
        val factory = DocumentBuilderFactory.newInstance().apply {
            setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
            setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "")
            setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "")
        }
        val document = requireNotNull(javaClass.getResourceAsStream(SOURCE)).use { factory.newDocumentBuilder().parse(it) }
        require(document.documentElement.getAttribute("viewBox") == "0 0 1024 1024")
        val layers = document.getElementsByTagName("g")
        val vertices = ArrayList<Float>()
        val counts = IntArray(groups.size)
        for (i in 0 until layers.length) {
            val layer = layers.item(i) as Element
            val id = groups.indexOf(layer.getAttribute("id"))
            require(id >= 0)
            val paths = layer.getElementsByTagName("path")
            for (j in 0 until paths.length) {
                val geometry = Path2D.Double()
                val history = BuildHistory()
                val data = (paths.item(j) as Element).getAttribute("d")
                for (command in PathParser(data).parsePathCommand()) command.appendPath(geometry, history)
                // At 4K the logo is smaller than the 1024-unit view box.
                val iterator = geometry.getPathIterator(null, .10)
                val coordinates = DoubleArray(6)
                val contour = ArrayList<Point>()
                while (!iterator.isDone) {
                    when (iterator.currentSegment(coordinates)) {
                        PathIterator.SEG_MOVETO, PathIterator.SEG_LINETO ->
                            contour.add(Point(coordinates[0], coordinates[1]))
                        PathIterator.SEG_CLOSE -> {
                            if (contour.first() == contour.last()) contour.removeLast()
                            append(vertices, contour, id, counts[id]++)
                            contour.clear()
                        }
                    }
                    iterator.next()
                }
                require(contour.isEmpty())
            }
        }
        require(counts.all { it > 0 })
        return vertices.toFloatArray()
    }

    private fun append(out: MutableList<Float>, polygon: List<Point>, layer: Int, section: Int) {
        val order = polygon.indices.toMutableList()
        val area = polygon.indices.sumOf { polygon[it].cross(polygon[(it + 1) % polygon.size]) }
        if (area < 0) order.reverse()
        val outline = order.toList()
        val reveal = polygon.map { point -> ((point.x + .46 * point.y - 166) / 1148).toFloat() }

        fun emit(index: Int, offset: Point = Point.ZERO, coverage: Float = 1f) {
            val p = polygon[index]
            out.add((p.x / 1024 - .5).toFloat())
            out.add((p.y / 1024 - .5).toFloat())
            out.add(layer.toFloat())
            out.add(offset.x.toFloat())
            out.add(offset.y.toFloat())
            out.add(coverage)
            out.add(section.toFloat())
            out.add(reveal[index])
        }

        while (order.size > 2) {
            val ear = order.indices.firstOrNull { i ->
                val a = order[(i + order.size - 1) % order.size]
                val b = order[i]
                val c = order[(i + 1) % order.size]
                val p = polygon[a]; val q = polygon[b]; val r = polygon[c]
                (q - p).cross(r - p) > 1e-8 && order.none { index ->
                    if (index == a || index == b || index == c) false else {
                        val s = polygon[index]
                        (q - p).cross(s - p) >= -1e-8 && (r - q).cross(s - q) >= -1e-8 &&
                            (p - r).cross(s - r) >= -1e-8
                    }
                }
            } ?: error("Cannot triangulate Genesis logo layer $layer contour $section")
            emit(order[(ear + order.size - 1) % order.size])
            emit(order[ear])
            emit(order[(ear + 1) % order.size])
            order.removeAt(ear)
        }

        val offsets = outline.indices.map { i ->
            val prev = polygon[outline[(i + outline.size - 1) % outline.size]]
            val p = polygon[outline[i]]
            val next = polygon[outline[(i + 1) % outline.size]]
            val a = (p - prev).normal()
            val b = (next - p).normal()
            (a + b) * (1 / (1 + a.dot(b)).coerceAtLeast(.35))
        }
        for (i in outline.indices) {
            val next = (i + 1) % outline.size
            val a = outline[i]; val b = outline[next]
            emit(a); emit(b); emit(b, offsets[next], 0f)
            emit(a); emit(b, offsets[next], 0f); emit(a, offsets[i], 0f)
        }
    }

    private data class Point(val x: Double, val y: Double) {
        operator fun plus(other: Point) = Point(x + other.x, y + other.y)
        operator fun minus(other: Point) = Point(x - other.x, y - other.y)
        operator fun times(amount: Double) = Point(x * amount, y * amount)
        fun cross(other: Point) = x * other.y - y * other.x
        fun dot(other: Point) = x * other.x + y * other.y
        fun normal(): Point {
            val length = hypot(x, y)
            return Point(y / length, -x / length)
        }

        companion object { val ZERO = Point(0.0, 0.0) }
    }
}
