package com.dishanhai.gt_shanhai.client.branding

import com.github.weisj.jsvg.SVGDocument
import com.github.weisj.jsvg.parser.LoaderContext
import com.github.weisj.jsvg.parser.SVGLoader
import com.github.weisj.jsvg.parser.resources.ResourcePolicy
import com.github.weisj.jsvg.view.ViewBox
import com.google.gson.Gson
import org.w3c.dom.Element
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.io.StringWriter
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.transform.TransformerFactory
import javax.xml.transform.dom.DOMSource
import javax.xml.transform.stream.StreamResult
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

/** One parsed vector per layer for all pixel densities. The atlas only stores coverage. */
internal class BrandArtwork private constructor(
    private val viewWidth: Float,
    private val viewHeight: Float,
    private val layers: List<Layer>,
    val animation: BrandAnimation?
) {
    private data class Layer(val id: String, val vector: SVGDocument, val ink: Int?)
    data class Cell(val name: String, val x: Int, val y: Int, val width: Int, val height: Int, val ink: Int?)
    data class Raster(val image: BufferedImage, val cells: List<Cell>, val animation: BrandAnimation?)

    fun fitLongSide(width: Float, height: Float): Float =
        minOf(width / viewWidth, height / viewHeight) * max(viewWidth, viewHeight)

    @Synchronized
    fun forEachLayerShape(visit: (String, Int?, java.awt.Shape) -> Unit) {
        val size = max(viewWidth, viewHeight)
        val viewport = ViewBox(0f, 0f, viewWidth, viewHeight)
        val normalize = java.awt.geom.AffineTransform.getScaleInstance(1.0 / size, 1.0 / size)
        for ((id, svg, ink) in layers) {
            val shape = svg.computeShape(viewport)
            if (!shape.bounds2D.isEmpty) visit(id, ink, normalize.createTransformedShape(shape))
        }
    }

    @Synchronized
    fun rasterize(size: Int): Raster {
        val width = (size * viewWidth / max(viewWidth, viewHeight)).roundToInt().coerceAtLeast(1)
        val height = (size * viewHeight / max(viewWidth, viewHeight)).roundToInt().coerceAtLeast(1)
        val columns = minOf(layers.size, 3)
        val rows = (layers.size + columns - 1) / columns
        val image = BufferedImage((width + 2) * columns, (height + 2) * rows, BufferedImage.TYPE_INT_ARGB)
        val cells = layers.mapIndexed { index, (name, svg, ink) ->
            val x = 1 + index % columns * (width + 2)
            val y = 1 + index / columns * (height + 2)
            val graphics = image.createGraphics()
            try {
                graphics.translate(x, y)
                graphics.clipRect(0, 0, width, height)
                graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
                graphics.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE)
                svg.render(null, graphics, ViewBox(0f, 0f, width.toFloat(), height.toFloat()))
            } finally {
                graphics.dispose()
            }
            Cell(name, x, y, width, height, ink)
        }
        return Raster(image, cells, animation)
    }

    companion object {
        const val PRIMARY = "_primary"
        const val ACCENT = "accent"
        private val SIZES = intArrayOf(16, 24, 32, 48, 64, 96, 128, 256, 512, 1024, 2048)
        fun tier(physical: Float): Int =
            SIZES.firstOrNull { it >= ceil(physical) } ?: SIZES.last()

        private val resourcePolicy = LoaderContext.builder().externalResourcePolicy(ResourcePolicy.DENY_ALL).build()
        private val reveals = setOf("none", "left", "right", "top", "horizontal", "vertical", "center", "sweep")
        private val safeElements = setOf("svg", "g", "path", "circle", "ellipse", "rect", "polygon", "title")

        fun load(svg: InputStream, timeline: InputStream?, layered: Boolean): BrandArtwork {
            val factory = DocumentBuilderFactory.newInstance().apply {
                isNamespaceAware = true
                setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
                setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "")
                setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "")
            }
            val xml = factory.newDocumentBuilder().parse(svg)
            val root = xml.documentElement
            val view = root.getAttribute("viewBox").trim().split(Regex("[ ,]+")).map(String::toFloat)
            require(root.localName == "svg" && view.size == 4 && view.all(Float::isFinite) && view[2] > 0 && view[3] > 0)
            val elements = xml.getElementsByTagName("*")
            for (i in 0 until elements.length) {
                val element = elements.item(i) as Element
                require(element.namespaceURI == "http://www.w3.org/2000/svg" && element.localName in safeElements) {
                    "Unsupported logo element: ${element.tagName}"
                }
            }
            val children = (0 until root.childNodes.length).mapNotNull { root.childNodes.item(it) as? Element }
                .filter { it.localName != "title" }
            val animation = timeline?.bufferedReader(Charsets.UTF_8)?.use { Gson().fromJson(it, BrandAnimation::class.java) }
            fun document(parts: List<Element>): SVGDocument {
                val copy = root.cloneNode(false) as Element
                parts.forEach { copy.appendChild(it.cloneNode(true)) }
                val output = StringWriter()
                TransformerFactory.newInstance().newTransformer().transform(DOMSource(copy), StreamResult(output))
                return requireNotNull(SVGLoader().load(ByteArrayInputStream(output.toString().toByteArray()), null, resourcePolicy))
            }
            val layers = buildList {
                val main = children.filterNot { layered && (it.id() == ACCENT || it.hasAttribute("data-ink")) }
                add(Layer(PRIMARY, document(main), null))
                if (layered) {
                    require(view[0] == 0f && view[1] == 0f && view[2] == view[3])
                    require(children.size in 2..8 && children.all { it.localName == "g" && it.id().isNotBlank() })
                    val ids = children.map { it.id() }
                    require(ids.distinct().size == ids.size && PRIMARY !in ids)
                    val tracks = requireNotNull(animation).tracks
                    require(animation.lock in 0f..1f && animation.exit in animation.lock..<1f)
                    require(tracks.map { it.layer }.distinct().size == tracks.size)
                    require(ids.all { id -> tracks.any { it.layer == id } })
                    require(tracks.all { it.start >= 0 && it.end <= animation.lock &&
                        it.start < it.end && it.reveal in reveals && it.scale.isFinite() && it.scale > 0 &&
                        it.x.isFinite() && it.y.isFinite() && it.rotation.isFinite() })
                    for (part in children) {
                        val ink = part.getAttribute("data-ink").takeIf(String::isNotEmpty)?.let {
                            require(it.matches(Regex("#[0-9a-fA-F]{6}")))
                            it.substring(1).toInt(16)
                        }
                        add(Layer(part.id(), document(listOf(part)), ink))
                    }
                }
            }
            return BrandArtwork(view[2], view[3], layers, animation)
        }

        private fun Element.id() = getAttribute("id")
    }
}
