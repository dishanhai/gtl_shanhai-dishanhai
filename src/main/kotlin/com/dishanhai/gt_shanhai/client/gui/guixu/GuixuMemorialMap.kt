// Author: dishanhai
package com.dishanhai.gt_shanhai.client.gui.guixu

import com.dishanhai.gt_shanhai.common.culture.GuixuMemorial as Archive
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveDesign
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.core.BlockPos
import net.minecraft.network.chat.Component
import net.minecraft.util.FormattedCharSequence
import net.minecraft.Util
import org.lwjgl.glfw.GLFW
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

/** A local X/Z projection of recorded positions in one dimension. */
internal class GuixuMemorialMap {
    private data class Node(val x: Double, val y: Double, val rows: List<Archive.Row>, val tooltip: Component)
    private var left = 0
    private var top = 0
    private var right = 0
    private var bottom = 0
    private var caption = emptyList<FormattedCharSequence>()
    private var plotTop = 0
    private var nodes = emptyList<Node>()
    private var offsetX = 0.0
    private var offsetY = 0.0
    private var zoom = 1.0
    private var selected = 0
    private var rowIndex = 0
    private var destinationX = 0.0
    private var destinationY = 0.0
    private var pulseAt = 0L
    private var startX = 0.0
    private var startY = 0.0
    private var originX = 0.0
    private var originY = 0.0
    private var pressed = false
    private var moved = false
    private var hovered: Node? = null
    private var hoveredSince = 0L

    val interactive get() = nodes.isNotEmpty()
    val selection get() = nodes.getOrNull(selected)?.rows?.getOrNull(rowIndex)
    val selectionLabel get() = nodes.getOrNull(selected)?.let { node ->
        if (rowIndex == 0) node.tooltip else describe(node.rows[rowIndex], node.rows.size)
    }
    private val cx get() = (left + right) / 2.0
    private val cy get() = (plotTop + bottom) / 2.0

    var dimension: net.minecraft.resources.ResourceLocation? = null

    fun layout(x: Int, y: Int, width: Int, height: Int, rows: List<Archive.Row>, font: Font) {
        val previous = selection
        val oldNodes = nodes
        left = x
        top = y
        right = x + width
        bottom = y + height
        val dimension = dimension?.takeIf { chosen -> rows.any { it.site?.dimension == chosen } }
            ?: rows.firstNotNullOfOrNull { it.site?.dimension }
        this.dimension = dimension
        caption = font.split(
            if (dimension == null) GuixuMemorialScreen.label("decorative")
            else GuixuMemorialScreen.label("spatial", dimension),
            (width - 16).coerceAtLeast(1)
        )
        plotTop = y + 10 + caption.size * (font.lineHeight + 2) + 5
        val mapHeight = (bottom - plotTop - 22).coerceAtLeast(0)
        val mapWidth = (width - 28).coerceAtLeast(0)
        nodes = if (dimension == null || mapHeight == 0 || mapWidth == 0) emptyList()
        else {
            val sites = rows.asSequence().filter { it.site?.dimension == dimension }
                .map { it to BlockPos.of(requireNotNull(it.site).position) }.toList()
            val minX = sites.minOf { it.second.x }
            val maxX = sites.maxOf { it.second.x }
            val minZ = sites.minOf { it.second.z }
            val maxZ = sites.maxOf { it.second.z }
            val span = maxOf(maxX.toDouble() - minX, maxZ.toDouble() - minZ, 1.0)
            val scale = minOf(mapWidth, mapHeight) / span
            val centerX = (maxX.toDouble() + minX) / 2
            val centerZ = (maxZ.toDouble() + minZ) / 2
            val bin = if (sites.size > 288) span / 24 else 1.0
            sites.groupBy { (_, site) -> ((site.x - minX.toDouble()) / bin).toInt() to
                ((site.z - minZ.toDouble()) / bin).toInt() }.values.map { group ->
                val (row, site) = group.first()
                Node((site.x - centerX) * scale, (site.z - centerZ) * scale, group.map { it.first }, describe(row, group.size))
            }
        }
        if (nodes.size != oldNodes.size || nodes.indices.any { nodes[it].rows.first() !== oldNodes[it].rows.first() }) reset()
        selected = nodes.indexOfFirst { node -> node.rows.any { it === previous } }.coerceAtLeast(0)
        rowIndex = nodes.getOrNull(selected)?.rows?.indexOfFirst { it === previous }?.coerceAtLeast(0) ?: 0
        pressed = false
        hovered = null
    }

    private fun describe(row: Archive.Row, count: Int): Component {
        val label = GuixuMemorialScreen.label("map_node", GuixuMemorialScreen.event(row), row.tick,
            Archive.address(requireNotNull(row.site))).copy()
        if (count > 1) label.append("\n").append(GuixuMemorialScreen.label("map_cluster", count))
        return label
    }

    fun render(g: GuiGraphics, font: Font, ink: Int, accent: Int, alpha: Float, focused: Boolean,
               grid: Boolean, reduceMotion: Boolean = false) {
        if (right - left < 3 || bottom - top < 3 || alpha <= .05f) return
        val step = if (reduceMotion) 1.0 else .22
        offsetX += (destinationX - offsetX) * step
        offsetY += (destinationY - offsetY) * step
        g.enableScissor(left + 1, top + 1, right - 1, bottom - 1)
        try {
            for ((index, line) in caption.withIndex())
                g.drawString(font, line, left + 8, top + 8 + index * (font.lineHeight + 2),
                    ArchiveDesign.alpha(ink, alpha), false)
            if (bottom >= plotTop + 14) {
                val edge = ArchiveDesign.alpha(ink, alpha * .19f)
                if (grid) GuixuMemorialSky.grid(g, left + 7, plotTop, right - left - 14, bottom - plotTop - 3, alpha)
                if (interactive) {
                    g.renderOutline(left + 7, plotTop, right - left - 14, bottom - plotTop - 4, edge)
                    for (node in nodes) {
                        val x = (cx + node.x * zoom + offsetX).roundToInt()
                        val y = (cy + node.y * zoom + offsetY).roundToInt()
                        if (!contains(x.toDouble(), y.toDouble())) continue
                        val color = ArchiveDesign.alpha(accent, alpha)
                        val radius = if (node.rows.size > 1) 3 else 2
                        g.fill(x - radius, y - radius, x + radius + 1, y + radius + 1, color)
                        if (node.rows.size > 1) g.fill(x - 1, y - 1, x + 2, y + 2, GuixuArchiveTheme.SPACE)
                        if (node === hovered || focused && node === nodes[selected])
                            g.renderOutline(x - 4, y - 4, 9, 9, ArchiveDesign.alpha(ink, alpha))
                        if (!reduceMotion && node === nodes[selected]) {
                            val age = (Util.getMillis() - pulseAt) / 360f
                            if (age in 0f..1f) {
                                val ring = 6 + (age * 9).roundToInt()
                                g.renderOutline(x - ring, y - ring, 2 * ring + 1, 2 * ring + 1,
                                    ArchiveDesign.alpha(accent, (1 - age) * .62f))
                            }
                        }
                    }
                }
            }
        } finally { g.disableScissor() }
    }

    fun tooltip(g: GuiGraphics, font: Font, mx: Int, my: Int, now: Long) {
        val next = at(mx.toDouble(), my.toDouble())
        if (next !== hovered) {
            hovered = next
            hoveredSince = now
        }
        if (next != null && !pressed && now - hoveredSince >= 340L) g.renderTooltip(font, next.tooltip, mx, my)
    }

    fun contains(x: Double, y: Double) =
        x >= left + 7 && x < right - 7 && y >= plotTop && y < bottom - 4

    private fun at(x: Double, y: Double): Node? {
        if (!contains(x, y)) return null
        return nodes.firstOrNull {
            abs(x - (cx + it.x * zoom + offsetX).roundToInt()) <= 5 &&
                abs(y - (cy + it.y * zoom + offsetY).roundToInt()) <= 5 &&
                contains((cx + it.x * zoom + offsetX).roundToInt().toDouble(),
                    (cy + it.y * zoom + offsetY).roundToInt().toDouble())
        }
    }

    fun begin(x: Double, y: Double): Boolean {
        if (!interactive || !contains(x, y)) return false
        pressed = true
        moved = false
        startX = x
        startY = y
        originX = offsetX
        originY = offsetY
        return true
    }

    fun drag(x: Double, y: Double): Boolean {
        if (!pressed) return false
        val dx = x - startX
        val dy = y - startY
        moved = moved || abs(dx) >= 3 || abs(dy) >= 3
        if (moved) panTo(originX + dx, originY + dy)
        return true
    }

    fun finish(x: Double, y: Double): Archive.Row? {
        if (!pressed) return null
        pressed = false
        if (moved) return null
        val node = at(x, y) ?: return null
        val index = nodes.indexOf(node)
        rowIndex = if (selected == index) (rowIndex + 1) % node.rows.size else 0
        selected = index
        focusNode(node)
        return selection
    }

    fun focus(row: Archive.Row) {
        val index = nodes.indexOfFirst { node -> node.rows.any { it === row } }
        if (index < 0) return
        selected = index
        rowIndex = nodes[index].rows.indexOfFirst { it === row }
        focusNode(nodes[index])
    }

    private fun focusNode(node: Node) {
        val limit = zoom * maxOf(right - left, bottom - plotTop) / 2
        destinationX = (-node.x * zoom).coerceIn(-limit, limit)
        destinationY = (-node.y * zoom).coerceIn(-limit, limit)
        pulseAt = Util.getMillis()
    }

    fun cancel(): Boolean {
        if (!pressed) return false
        pressed = false
        panTo(originX, originY)
        return true
    }

    fun scroll(x: Double, y: Double, amount: Double): Boolean {
        if (!interactive || !contains(x, y)) return false
        zoomAt(x, y, amount)
        return true
    }

    fun key(key: Int): Boolean {
        if (!interactive) return false
        when (key) {
            GLFW.GLFW_KEY_LEFT -> panTo(offsetX - 14, offsetY)
            GLFW.GLFW_KEY_RIGHT -> panTo(offsetX + 14, offsetY)
            GLFW.GLFW_KEY_UP -> panTo(offsetX, offsetY - 14)
            GLFW.GLFW_KEY_DOWN -> panTo(offsetX, offsetY + 14)
            GLFW.GLFW_KEY_EQUAL, GLFW.GLFW_KEY_KP_ADD -> zoomAt(cx, cy, 1.0)
            GLFW.GLFW_KEY_MINUS, GLFW.GLFW_KEY_KP_SUBTRACT -> zoomAt(cx, cy, -1.0)
            GLFW.GLFW_KEY_PAGE_UP, GLFW.GLFW_KEY_PAGE_DOWN -> {
                selected = Math.floorMod(selected + if (key == GLFW.GLFW_KEY_PAGE_UP) -1 else 1, nodes.size)
                rowIndex = 0
                focusNode(nodes[selected])
            }
            GLFW.GLFW_KEY_HOME -> reset()
            else -> return false
        }
        return true
    }

    private fun panTo(x: Double, y: Double) {
        val limit = zoom * maxOf(right - left, bottom - plotTop) / 2
        offsetX = x.coerceIn(-limit, limit)
        offsetY = y.coerceIn(-limit, limit)
        destinationX = offsetX
        destinationY = offsetY
    }

    private fun zoomAt(x: Double, y: Double, amount: Double) {
        val next = (zoom * 1.23.pow(amount)).coerceIn(0.6, 5.0)
        val ratio = next / zoom
        zoom = next
        panTo((offsetX - x + cx) * ratio + x - cx, (offsetY - y + cy) * ratio + y - cy)
    }

    fun reset() {
        offsetX = 0.0
        offsetY = 0.0
        destinationX = 0.0
        destinationY = 0.0
        zoom = 1.0
        selected = 0
        rowIndex = 0
    }

    fun clear() {
        caption = emptyList()
        nodes = emptyList()
        hovered = null
        pressed = false
    }
}
