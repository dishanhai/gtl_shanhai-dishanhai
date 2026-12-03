// Author: dishanhai
package com.dishanhai.gt_shanhai.client.branding

import com.dishanhai.gt_shanhai.common.branding.BrandRegistry
import com.dishanhai.gt_shanhai.common.branding.BrandRegistry.Brand
import com.dishanhai.gt_shanhai.common.branding.BrandRegistry.Asset
import com.mojang.blaze3d.vertex.VertexConsumer
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.renderer.RenderType
import net.minecraft.util.Mth
import org.joml.Matrix4f
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** Positions describe visual composition. Only the registered relationships can produce graph edges. */
internal object BrandCollection {
    data class Node(val brand: Brand, val x: Float, val y: Float, val side: Float, val ring: Int)
    data class Edge(val from: Node, val to: Node)

    private val layout = BrandRegistry.LAYOUT
    private val terminus = listOf(-73f, 107f)
    private data class Point(val x: Float, val y: Float)
    private val rings = listOf(layout.inner, layout.outer, layout.boundary).map { radius ->
        terminus.map { start -> List(49) { i ->
            val angle = (start + i * (146f / 48f)) * PI / 180
            Point(cos(angle).toFloat() * radius, sin(angle).toFloat() * radius)
        } }
    }

    class Map(val root: Brand, members: List<Brand>, visualEdges: Boolean = false) {
        val core = Node(root, 0f, 0f, layout.center, 0)
        val nodes = listOf(core) + (1..2).flatMap { ring ->
            val row = if (root == BrandRegistry.GROUP) members.filter { it.collection == ring }
            else if (ring == 1) members else emptyList()
            val expanded = row.size > 12
            val radius = if (ring == 1) layout.inner else layout.outer
            val size = (if (ring == 1) layout.innerMark else layout.outerMark)
                .coerceAtMost(if (expanded) 4.8f * radius / row.size else 1f)
            row.mapIndexed { index, brand ->
                val theta = -PI / 2 + (index + if (ring == 2) .5 else 0.0) * (2 * PI / row.size)
                Node(brand, cos(theta).toFloat() * radius, sin(theta).toFloat() * radius, size, ring)
            }
        }
        private val byId = nodes.associateBy { it.brand.id }
        private val satellites = nodes.drop(1)
        val breaks = rings.map { pair -> pair.map { arc ->
            arc.map { p -> satellites.any { n ->
                hypot(p.x-n.x, p.y-n.y) <= n.side*.48f
            } }
        } }
        val edges = satellites.mapNotNull { node ->
            val parent = node.brand.visualParent?.let(byId::get)
                ?: core.takeIf { visualEdges }
            parent?.let { Edge(it, node) }
        }
    }

    val full = Map(BrandRegistry.GROUP, BrandRegistry.members(BrandRegistry.GROUP), true)
    fun graph(root: Brand, members: List<Brand> = BrandRegistry.members(root)) = Map(root, members)
    fun joint(vararg projects: Brand) = Map(BrandRegistry.GROUP,
        projects.flatMap { listOf(it) + BrandRegistry.members(it) }.distinct(), true)

    fun draw(g: GuiGraphics, map: Map, cx: Float, cy: Float, diameter: Float, progress: Float = 1f,
             hot: Brand? = null, tone: BrandClient.Tone = BrandClient.Tone.DARK_SURFACE, opacity: Float = 1f,
             drawCore: Boolean = true) {
        val inner = BrandAnimation.ease(progress * 1.8f)
        val outer = BrandAnimation.ease((progress - .27f) * 1.37f)
        val lines = BrandLines(g)
        for ((index, pair) in rings.withIndex()) {
            val visible = if (index == 0) inner else outer
            val ink = BrandLines.ink(0x7fa9c6, (.47f - index * .085f) * visible * opacity)
            for ((track, arc) in pair.withIndex()) for (i in 1 until arc.size) {
                if (i > arc.lastIndex * visible) break
                val clipped = map.breaks[index][track]
                if (clipped[i] || clipped[i-1]) continue
                val a = arc[i - 1]
                val b = arc[i]
                lines.line(cx+a.x*diameter, cy+a.y*diameter, cx+b.x*diameter, cy+b.y*diameter, .85f, ink)
            }
        }
        for ((from, to) in map.edges) {
            val active = hot != null && (hot == from.brand || hot == to.brand)
            val amount = if (to.ring == 1) inner else outer
            if (amount <= 0f) continue
            val dx = to.x - from.x
            val dy = to.y - from.y
            val distance = hypot(dx, dy)
            val enter = from.side * .5f / distance
            val exit = 1f - to.side * .49f / distance
            val end = Mth.lerp(amount, enter, exit)
            lines.line(cx + (from.x + dx*enter)*diameter, cy + (from.y + dy*enter)*diameter,
                cx + (from.x + dx*end)*diameter, cy + (from.y + dy*end)*diameter,
                if (active) 1.4f else .65f, BrandLines.ink(if (active) 0xd5b77b else 0x90b3cf,
                    opacity * amount * if (active) .85f else .5f))
        }
        g.flush()
        for (node in map.nodes) {
            if (node.ring == 0 && !drawCore) continue
            val entrance = when (node.ring) { 1 -> inner; 2 -> outer; else -> 1f }
            val radius = .72f + entrance * .28f
            val size = node.side * diameter * radius
            val x = cx + node.x * diameter * radius - size / 2f
            val y = cy + node.y * diameter * radius - size / 2f
            BrandClient.drawMark(g, node.brand, x, y, size, 1f, entrance * opacity, tone, false)
        }
    }

    fun warm(g: GuiGraphics, map: Map, diameter: Float) {
        for (node in map.nodes) BrandClient.prefetch(g, node.brand, node.side * diameter)
    }

    @JvmOverloads
    fun signature(g: GuiGraphics, project: Brand, x: Float, y: Float, side: Float,
                  tone: BrandClient.Tone = BrandClient.Tone.DARK_SURFACE, opacity: Float = 1f) {
        BrandClient.drawMark(g, BrandRegistry.GROUP, x, y, side, 1f, opacity, tone, false)
        BrandClient.drawMark(g, project, x + side * 1.2f, y, side, 1f, opacity, tone, false)
    }

}

/** GuiGraphics owns this batch and restores the GUI render state. */
internal class BrandLines(g: GuiGraphics) {
    private val matrix: Matrix4f = g.pose().last().pose()
    private val buffer: VertexConsumer = g.bufferSource().getBuffer(RenderType.gui())

    fun line(x1: Float, y1: Float, x2: Float, y2: Float, width: Float, ink: Int) {
        val length = hypot(x2 - x1, y2 - y1)
        if (length < .001f || ink ushr 24 == 0) return
        val dx = (y2 - y1) * width * .5f / length
        val dy = (x1 - x2) * width * .5f / length
        vertex(x1 + dx, y1 + dy, ink)
        vertex(x1 - dx, y1 - dy, ink)
        vertex(x2 - dx, y2 - dy, ink)
        vertex(x2 + dx, y2 + dy, ink)
    }

    fun triangle(cx: Float, cy: Float, ax: Float, ay: Float, bx: Float, by: Float, ink: Int) {
        vertex(cx, cy, ink)
        vertex(ax, ay, ink)
        vertex(bx, by, ink)
        vertex(bx, by, ink)
    }

    private fun vertex(x: Float, y: Float, ink: Int) {
        buffer.vertex(matrix, x, y, 0f)
            .color(ink shr 16 and 255, ink shr 8 and 255, ink and 255, ink ushr 24).endVertex()
    }

    companion object {
        fun ink(rgb: Int, alpha: Float) = (alpha.coerceIn(0f, 1f) * 255).toInt() shl 24 or rgb
    }
}
