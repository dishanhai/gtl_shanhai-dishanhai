package com.dishanhai.gt_shanhai.common.machine.starlifter

import com.dishanhai.gt_shanhai.GTDishanhaiMod
import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterProfile
import com.github.weisj.jsvg.SVGDocument
import com.github.weisj.jsvg.geometry.path.BuildHistory
import com.github.weisj.jsvg.geometry.path.PathParser
import com.github.weisj.jsvg.parser.LoaderContext
import com.github.weisj.jsvg.parser.SVGLoader
import com.github.weisj.jsvg.parser.resources.ResourcePolicy
import com.github.weisj.jsvg.view.ViewBox
import com.mojang.blaze3d.platform.NativeImage
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.renderer.LightTexture
import net.minecraft.client.renderer.RenderType
import net.minecraft.client.renderer.texture.DynamicTexture
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.packs.resources.ResourceManager
import net.minecraft.server.packs.resources.SimplePreparableReloadListener
import net.minecraft.util.profiling.ProfilerFiller
import net.minecraftforge.api.distmarker.Dist
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent
import net.minecraftforge.eventbus.api.SubscribeEvent
import net.minecraftforge.fml.common.Mod
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.awt.image.DataBufferInt
import java.awt.Shape
import java.awt.geom.Ellipse2D
import java.awt.geom.Path2D
import java.awt.geom.PathIterator
import java.io.IOException
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.hypot
import org.w3c.dom.Element

@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = [Dist.CLIENT], bus = Mod.EventBusSubscriber.Bus.MOD)
internal object StellarResearchVectors {
    private data class Sheet(val file: String, val columns: Int, val ratio: Int, val widths: List<Int>)
    private data class Upload(val id: ResourceLocation, val pixels: NativeImage)
    private data class Displacement(val x: Double, val y: Double, val stretch: Double) {
        companion object {
            val NONE = Displacement(0.0, 0.0, 0.0)
        }
    }
    private data class Stroke(val segments: DoubleArray, val length: Double, val color: Int,
                              val weight: Double, val reveal: Int, val displacement: Displacement)
    private data class Prepared(val indices: Map<String, Int>, val uploads: List<Upload>,
                                val geometry: Map<String, List<Stroke>> = emptyMap())
    private val icons = Sheet("research_icons", 8, 1, listOf(32, 64, 128, 256))
    private val drawings = Sheet("research_schematics", 4, 2, listOf(256, 512, 1024))
    private var iconIds = emptyMap<String, Int>()
    private var drawingIds = emptyMap<String, Int>()
    private var drawingGeometry = emptyMap<String, List<Stroke>>()

    @JvmStatic
    @SubscribeEvent
    fun register(event: RegisterClientReloadListenersEvent) {
        event.registerReloadListener(object : SimplePreparableReloadListener<List<Prepared>>() {
            override fun prepare(resources: ResourceManager, profiler: ProfilerFiller) = listOf(icons, drawings).map { sheet ->
                profiler.push(sheet.file)
                try {
                    load(resources, sheet)
                } catch (error: IOException) {
                    GTDishanhaiMod.LOGGER.warn("Unable to load stellar research vectors {}", sheet.file, error)
                    Prepared(emptyMap(), emptyList())
                } finally {
                    profiler.pop()
                }
            }

            override fun apply(prepared: List<Prepared>, resources: ResourceManager, profiler: ProfilerFiller) {
                val textures = Minecraft.getInstance().textureManager
                StarLifterProfile.begin("stellar.research.resource.upload", false).use {
                    for ((index, sheet) in listOf(icons, drawings).withIndex()) {
                        for (width in sheet.widths) textures.release(texture(sheet, width))
                        for ((id, pixels) in prepared[index].uploads) {
                            val texture = DynamicTexture(pixels)
                            texture.setFilter(true, false)
                            textures.register(id, texture)
                        }
                    }
                }
                iconIds = prepared[0].indices
                drawingIds = prepared[1].indices
                drawingGeometry = prepared[1].geometry
            }
        })
    }

    private fun load(resources: ResourceManager, sheet: Sheet): Prepared {
        val folder = "textures/gui/star_lifter/"
        val policy = LoaderContext.builder().externalResourcePolicy(ResourcePolicy.DENY_ALL).build()
        val bytes = resources.open(location(folder + sheet.file + ".svg")).use { it.readBytes() }
        val svg = StarLifterProfile.begin("stellar.research.svg.parse", false).use {
            SVGLoader().load(bytes.inputStream(), null, policy) ?: throw IOException(sheet.file)
        }
        val ids = resources.openAsReader(location(folder + sheet.file + ".txt")).use { it.readLines() }
        val rows = (ids.size + sheet.columns - 1) / sheet.columns
        if (ids.any(String::isBlank) || ids.distinct().size != ids.size || rows == 0) throw IOException(sheet.file)
        return StarLifterProfile.begin("stellar.research.svg.rasterize", false).use {
            Prepared(ids.withIndex().associate { it.value to it.index }, sheet.widths.map { width ->
                Upload(texture(sheet, width), rasterize(svg, sheet.columns * width, rows * width / sheet.ratio))
            }, if (sheet == drawings) geometry(bytes, ids) else emptyMap())
        }
    }

    private fun geometry(bytes: ByteArray, ids: List<String>): Map<String, List<Stroke>> {
        val factory = DocumentBuilderFactory.newInstance()
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
        val sheet = factory.newDocumentBuilder().parse(bytes.inputStream()).documentElement
        return elements(sheet).filter { it.getAttribute("id") in ids }.associate { graphic ->
            graphic.getAttribute("id") to buildList { collect(graphic, "", 1.0, null, Displacement.NONE, this) }
        }
    }

    private fun elements(element: Element) = (0 until element.childNodes.length).asSequence()
        .mapNotNull { element.childNodes.item(it) as? Element }

    private fun collect(element: Element, inheritedStroke: String, inheritedWidth: Double, inheritedLayer: Int?,
                        inheritedDisplacement: Displacement, result: MutableList<Stroke>) {
        val stroke = element.getAttribute("stroke").ifEmpty { inheritedStroke }
        val weight = element.getAttribute("stroke-width").toDoubleOrNull() ?: inheritedWidth
        val layer = element.getAttribute("data-motion").toIntOrNull() ?: inheritedLayer
        val reveal = layer ?: when (stroke) {
            "#41677b" -> 0
            "#caaf76" -> 3
            else -> if (element.getAttribute("fill") == "none") 2 else 1
        }
        val displacement = if (!element.hasAttribute("data-explode")) inheritedDisplacement else {
            val axes = element.getAttribute("data-explode").trim().split(Regex("\\s+")).mapNotNull(String::toDoubleOrNull)
            // Positive horizontal scale preserves path winding, subpaths and intersections.
            if (axes.size == 3 && axes.all(Double::isFinite) && axes[2] > -1.0)
                Displacement(axes[0], axes[1], axes[2])
            else Displacement.NONE
        }
        val shape = when (element.tagName) {
            "path" -> Path2D.Double().also { path ->
                val history = BuildHistory()
                PathParser(element.getAttribute("d")).parsePathCommand().forEach { it.appendPath(path, history) }
            }
            "circle" -> {
                val radius = element.getAttribute("r").toDouble()
                Ellipse2D.Double(element.getAttribute("cx").toDouble() - radius,
                    element.getAttribute("cy").toDouble() - radius, radius * 2, radius * 2)
            }
            else -> null
        }
        if (shape != null && stroke.startsWith('#') && stroke.length == 7) {
            val color = stroke.substring(1).toIntOrNull(16)
            if (color != null) flatten(shape, color or 0xff000000.toInt(), weight, reveal, displacement)?.let(result::add)
        }
        elements(element).forEach { collect(it, stroke, weight, layer, displacement, result) }
    }

    private fun flatten(shape: Shape, color: Int, weight: Double, reveal: Int, displacement: Displacement): Stroke? {
        val path = shape.getPathIterator(null, .06)
        val coordinates = DoubleArray(2)
        val lines = ArrayList<Double>()
        var length = 0.0
        var x = 0.0
        var y = 0.0
        var startX = 0.0
        var startY = 0.0
        while (!path.isDone) {
            val type = path.currentSegment(coordinates)
            if (type == PathIterator.SEG_MOVETO) {
                startX = coordinates[0]
                startY = coordinates[1]
            }
            val nextX = if (type == PathIterator.SEG_CLOSE) startX else coordinates[0]
            val nextY = if (type == PathIterator.SEG_CLOSE) startY else coordinates[1]
            if (type != PathIterator.SEG_MOVETO) {
                val step = hypot(nextX - x, nextY - y)
                if (step > 0) {
                    lines.add(x)
                    lines.add(y)
                    lines.add(nextX)
                    lines.add(nextY)
                    lines.add(step)
                    length += step
                }
            }
            x = nextX
            y = nextY
            path.next()
        }
        return if (length > 0) Stroke(lines.toDoubleArray(), length, color, weight, reveal, displacement) else null
    }

    private fun rasterize(svg: SVGDocument, width: Int, height: Int): NativeImage {
        val image = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
        val graphics = image.createGraphics()
        try {
            graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            graphics.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE)
            svg.render(null, graphics, ViewBox(0f, 0f, width.toFloat(), height.toFloat()))
        } finally {
            graphics.dispose()
        }
        return NativeImage(width, height, false).also { pixels ->
            val data = (image.raster.dataBuffer as DataBufferInt).data
            data.forEachIndexed { index, color ->
                pixels.setPixelRGBA(index % width, index / width,
                    color and 0xff00ff00.toInt() or ((color and 255) shl 16) or ((color ushr 16) and 255))
            }
        }
    }

    fun icon(g: GuiGraphics, id: String, x: Double, y: Double, size: Double) {
        val index = iconIds[id] ?: return
        submit(g, icons, iconIds.size, resolution(icons, size), index, x, y, size, size, 255)
    }

    fun schematic(technology: String, module: String) = if (technology in drawingIds) technology else module

    fun canExplode(id: String) = drawingGeometry[id]?.any { it.displacement != Displacement.NONE } == true

    fun drawing(g: GuiGraphics, id: String, x: Double, y: Double, width: Double, clip: ResearchArea? = null,
                progress: Double = 1.0, exploded: Double = 0.0): Boolean {
        val index = drawingIds[id] ?: return false
        if (clip == null || ResearchArea(x, y, x + width, y + width / 2).overlaps(clip)) {
            val geometry = drawingGeometry[id]
            if ((progress >= 1.0 && exploded <= 0.0) || geometry.isNullOrEmpty()) {
                submit(g, drawings, drawingIds.size, resolution(drawings, width), index, x, y, width, width / 2, 255)
            } else {
                val underlay = (255 * ((progress - .70) / .30).coerceIn(0.0, 1.0) * (1.0 - exploded)).toInt()
                if (underlay > 0)
                    submit(g, drawings, drawingIds.size, resolution(drawings, width), index, x, y, width, width / 2, underlay)
                drawPaths(g, geometry, x, y, width / 256, progress, 255 - underlay, exploded)
            }
        }
        return true
    }

    private fun drawPaths(g: GuiGraphics, strokes: List<Stroke>, x: Double, y: Double, scale: Double,
                          progress: Double, alpha: Int, exploded: Double) {
        StarLifterProfile.begin("stellar.research.motion.svg", false).use {
            var ink: ResearchInk? = null
            for (stroke in strokes) {
                var remaining = stroke.length * ((progress - stroke.reveal * .13) * 2.5).coerceIn(0.0, 1.0)
                if (remaining <= 0.0) continue
                val painter = ink ?: ResearchInk(g).also { ink = it }
                val segments = stroke.segments
                val color = StellarResearchGraphRenderer.alpha(stroke.color, alpha)
                val weight = (stroke.weight * scale).coerceAtLeast(.5)
                val horizontal = 1.0 + stroke.displacement.stretch * exploded
                val originX = x + (stroke.displacement.x * exploded + 128 * (1.0 - horizontal)) * scale
                val originY = y + stroke.displacement.y * exploded * scale
                val widthScale = horizontal * scale
                for (i in segments.indices step 5) {
                    if (remaining <= 0) break
                    val step = segments[i + 4]
                    val fraction = minOf(1.0, remaining / step)
                    val left = segments[i]
                    val top = segments[i + 1]
                    painter.line(originX + left * widthScale, originY + top * scale,
                        originX + (left + (segments[i + 2] - left) * fraction) * widthScale,
                        originY + (top + (segments[i + 3] - top) * fraction) * scale, color, weight)
                    remaining -= step
                }
            }
        }
    }

    class Icons {
        private data class Icon(val index: Int, val x: Double, val y: Double, val size: Double, val alpha: Int)
        private val batches = icons.widths.associateWith { ArrayList<Icon>() }

        fun queue(id: String, x: Double, y: Double, size: Double, alpha: Int): Boolean {
            val index = iconIds[id] ?: return false
            if (alpha >= 4) batches.getValue(resolution(icons, size)).add(Icon(index, x, y, size, alpha))
            return true
        }

        fun draw(g: GuiGraphics) = StarLifterProfile.begin("stellar.research.svg.submit", false).use {
            for ((width, batch) in batches) {
                for ((index, x, y, size, alpha) in batch) submit(g, icons, iconIds.size, width, index, x, y, size, size, alpha)
                batch.clear()
            }
        }
    }

    private fun resolution(sheet: Sheet, size: Double): Int {
        val physical = size * Minecraft.getInstance().window.guiScale
        return sheet.widths.firstOrNull { it >= physical * 1.15 } ?: sheet.widths.last()
    }

    private fun texture(sheet: Sheet, width: Int) = location("star_lifter/${sheet.file}_$width")
    private fun location(path: String) = ResourceLocation(GTDishanhaiMod.MOD_ID, path)

    private fun submit(g: GuiGraphics, sheet: Sheet, count: Int, tile: Int, index: Int,
                       x: Double, y: Double, width: Double, height: Double, alpha: Int) {
        val textureWidth = sheet.columns * tile
        val tileHeight = tile / sheet.ratio
        val textureHeight = ((count + sheet.columns - 1) / sheet.columns) * tileHeight
        val u = index % sheet.columns * tile
        val v = index / sheet.columns * tileHeight
        val matrix = g.pose().last().pose()
        val buffer = g.bufferSource().getBuffer(RenderType.text(texture(sheet, tile)))
        fun vertex(px: Double, py: Double, tu: Float, tv: Float) {
            buffer.vertex(matrix, px.toFloat(), py.toFloat(), 0f).color(255, 255, 255, alpha)
                .uv(tu / textureWidth, tv / textureHeight).uv2(LightTexture.FULL_BRIGHT).endVertex()
        }
        vertex(x, y, u + .5f, v + .5f)
        vertex(x, y + height, u + .5f, v + tileHeight - .5f)
        vertex(x + width, y + height, u + tile - .5f, v + tileHeight - .5f)
        vertex(x + width, y, u + tile - .5f, v + .5f)
    }
}
