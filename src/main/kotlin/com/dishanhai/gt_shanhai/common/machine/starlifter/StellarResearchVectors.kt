package com.dishanhai.gt_shanhai.common.machine.starlifter

import com.dishanhai.gt_shanhai.client.gui.starlifter.StellarEngineeringArt

import com.dishanhai.gt_shanhai.GTDishanhaiMod
import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterProfile
import com.dishanhai.sh_better_ui.client.visual.DynamicSvg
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
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.Optional
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.transform.TransformerFactory
import javax.xml.transform.dom.DOMSource
import javax.xml.transform.stream.StreamResult
import kotlin.math.hypot
import org.w3c.dom.Element

@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = [Dist.CLIENT], bus = Mod.EventBusSubscriber.Bus.MOD)
internal object StellarResearchVectors {
    private data class Sheet(val file: String, val columns: Int, val ratio: Int, val widths: List<Int>)
    private data class Upload(val width: Int, val image: BufferedImage)
    private data class Displacement(val x: Double, val y: Double, val stretch: Double) {
        companion object {
            val NONE = Displacement(0.0, 0.0, 0.0)
        }
    }
    private data class Stroke(val segments: DoubleArray, val length: Double, val color: Int,
                              val weight: Double, val reveal: Int, val displacement: Displacement, val morph: DoubleArray?)
    private data class Prepared(val indices: Map<String, Int>, val uploads: List<Upload>,
                                val geometry: Map<String, List<Stroke>> = emptyMap(),
                                val nativeSources: Map<String, ByteArray> = emptyMap(),
                                val parts: Map<String, List<StellarResearchSchematicParts.Part>> = emptyMap())
    private data class Assets(val icons: Prepared, val drawings: Prepared, val controls: Map<String, List<Stroke>>,
                              val mark: Map<String, List<Stroke>>, val flow: ByteArray?, val calibration: ByteArray?)
    private val icons = Sheet("research_icons", 8, 1, listOf(32, 64, 128, 256))
    private val drawings = Sheet("research_schematics", 4, 2, listOf(256, 512, 1024))
    internal class AtlasSlots {
        var current = 0
            private set
        private var live = emptyList<ResourceLocation>()

        fun replace(release: (ResourceLocation) -> Unit, upload: (Int, (ResourceLocation) -> Unit) -> Unit) {
            val next = 1 - current
            val staged = mutableListOf<ResourceLocation>()
            try {
                upload(next) { staged.add(it) }
            } catch (failure: Throwable) {
                staged.forEach(release)
                throw failure
            }
            val previous = live
            live = staged
            current = next
            previous.forEach(release)
        }
    }
    private val atlasSlots = AtlasSlots()
    private const val SVG_LIMIT = 256 * 1024
    private const val INDEX_LIMIT = 16 * 1024

    internal fun bounded(stream: InputStream, limit: Int): ByteArray =
        stream.readNBytes(limit + 1).also {
            if (it.size > limit) throw IOException("Research vector resource exceeds $limit bytes")
        }

    internal fun atlasRows(ids: List<String>, columns: Int, ratio: Int, widths: List<Int>): Int {
        if (ids.isEmpty() || ids.any { it.isBlank() || it.length > 128 } || ids.toSet().size != ids.size)
            throw IOException("Invalid research vector index")
        val rows = (ids.size.toLong() + columns - 1) / columns
        var pixels = 0L
        for (tile in widths) {
            val width = columns.toLong() * tile
            val height = rows * (tile / ratio)
            if (width > 4096 || height > 4096) throw IOException("Research atlas exceeds 4096 pixels per side")
            pixels += width * height
        }
        if (pixels > 20L * 1024 * 1024) throw IOException("Research atlas exceeds its total pixel budget")
        return rows.toInt()
    }

    private var iconIds = emptyMap<String, Int>()
    private var iconGeometry = emptyMap<String, List<Stroke>>()
    private var mark = emptyMap<String, List<Stroke>>()
    private var drawingIds = emptyMap<String, Int>()
    private var drawingGeometry = emptyMap<String, List<Stroke>>()
    private var drawingParts = emptyMap<String, List<StellarResearchSchematicParts.Part>>()
    private var nativeSources = emptyMap<String, ByteArray>()
    private val nativeDrawings = LinkedHashMap<String, DynamicSvg>(4, .75f, true)
    private var nativeUnavailable = false
    private val nativeFailures = HashSet<String>()
    const val ALL_LAYERS = 15
    private val nativeLayers = Array(ALL_LAYERS + 1) { mask ->
        (0..3).associate { "stc.layer.$it" to if (mask and (1 shl it) != 0) 1.0 else 0.0 }
    }
    private var controlGeometry = emptyMap<String, List<Stroke>>()
    private var flowSource: ByteArray? = null
    private var flow: DynamicSvg? = null

    @JvmStatic
    @SubscribeEvent
    fun register(event: RegisterClientReloadListenersEvent) {
        event.registerReloadListener(object : SimplePreparableReloadListener<Optional<Assets>>() {
            private fun prepareSheet(resources: ResourceManager, profiler: ProfilerFiller, sheet: Sheet): Prepared {
                profiler.push(sheet.file)
                try {
                    return load(resources, sheet)
                } finally {
                    profiler.pop()
                }
            }

            override fun prepare(resources: ResourceManager, profiler: ProfilerFiller): Optional<Assets> {
                val controls = try {
                    resources.open(location("textures/gui/star_lifter/research_controls.svg")).use { geometry(bounded(it, SVG_LIMIT)) }
                } catch (error: Exception) {
                    GTDishanhaiMod.LOGGER.warn("Unable to load stellar research control paths", error)
                    emptyMap()
                }
                val source = resources.getResource(location("textures/gui/star_lifter/research_flow.svg")).orElse(null)
                val bytes = try {
                    source?.open()?.use { it.readNBytes(16_385).takeIf { data -> data.size <= 16_384 } }
                } catch (error: IOException) {
                    GTDishanhaiMod.LOGGER.warn("Unable to read stellar research flow", error)
                    null
                }
                val mark = try {
                    resources.open(location("branding/cosmos_union/stellar_engineering/mark.svg")).use {
                        geometry(svgRoot(bounded(it, SVG_LIMIT)), null, "#efd39a", 16.0)
                    }
                } catch (error: Exception) {
                    GTDishanhaiMod.LOGGER.warn("Unable to load the stellar engineering seal", error)
                    emptyMap()
                }
                val calibration = try {
                    resources.open(location("textures/gui/star_lifter/stellar_calibration.svg")).use {
                        it.readNBytes(16385).takeIf { data -> data.size <= 16384 }
                    }
                } catch (error: IOException) {
                    GTDishanhaiMod.LOGGER.warn("Unable to read the stellar calibration scale", error)
                    null
                }
                return try {
                    Optional.of(Assets(prepareSheet(resources, profiler, icons), prepareSheet(resources, profiler, drawings),
                        controls, mark, bytes, calibration))
                } catch (error: Exception) {
                    GTDishanhaiMod.LOGGER.warn("Keeping previous stellar research atlases after resource read failure", error)
                    Optional.empty()
                }
            }

            override fun apply(candidate: Optional<Assets>, resources: ResourceManager, profiler: ProfilerFiller) {
                val prepared = candidate.orElse(null) ?: return
                val textures = Minecraft.getInstance().textureManager
                try {
                    atlasSlots.replace(textures::release) { next, registered ->
                        StarLifterProfile.begin("stellar.research.resource.upload", false).use {
                            for ((sheet, parsed) in listOf(icons to prepared.icons, drawings to prepared.drawings)) {
                                for ((width, image) in parsed.uploads) {
                                    val id = texture(sheet, width, next)
                                    val pixels = nativePixels(image)
                                    var texture: DynamicTexture? = null
                                    try {
                                        texture = DynamicTexture(pixels)
                                        texture.setFilter(true, false)
                                        textures.register(id, texture)
                                        registered(id)
                                    } catch (failure: Throwable) {
                                        if (texture != null) texture.close() else pixels.close()
                                        throw failure
                                    }
                                }
                            }
                        }
                    }
                } catch (failure: Exception) {
                    GTDishanhaiMod.LOGGER.warn("Keeping previous stellar research atlases after upload failure", failure)
                    return
                }
                iconIds = prepared.icons.indices
                iconGeometry = prepared.icons.geometry
                mark = prepared.mark
                drawingIds = prepared.drawings.indices
                drawingGeometry = prepared.drawings.geometry
                drawingParts = prepared.drawings.parts
                nativeSources = prepared.drawings.nativeSources + listOfNotNull(prepared.calibration?.let { "stellar_calibration" to it })
                releaseWorkspace()
                nativeUnavailable = false
                nativeFailures.clear()
                controlGeometry = prepared.controls
                flow?.close()
                flow = null
                flowSource = prepared.flow
            }
        })
    }

    private fun load(resources: ResourceManager, sheet: Sheet): Prepared {
        val folder = "textures/gui/star_lifter/"
        val policy = LoaderContext.builder().externalResourcePolicy(ResourcePolicy.DENY_ALL).build()
        val ids = resources.open(location(folder + sheet.file + ".txt")).use {
            bounded(it, INDEX_LIMIT).inputStream().bufferedReader(Charsets.UTF_8).readLines()
        }
        val rows = atlasRows(ids, sheet.columns, sheet.ratio, sheet.widths)
        val bytes = resources.open(location(folder + sheet.file + ".svg")).use { bounded(it, SVG_LIMIT) }
        val tiles = svgRoot(bytes)
        val svg = StarLifterProfile.begin("stellar.research.svg.parse", false).use {
            SVGLoader().load(bytes.inputStream(), null, policy) ?: throw IOException(sheet.file)
        }
        return StarLifterProfile.begin("stellar.research.svg.rasterize", false).use {
            val parts = if (sheet == drawings) {
                elements(tiles).filter { element -> element.hasAttribute("data-stc-modules") }.associate { element ->
                    element.getAttribute("id") to StellarResearchSchematicParts.parse(element.getAttribute("data-stc-modules"))
                }
            } else emptyMap()
            Prepared(ids.withIndex().associate { it.value to it.index }, sheet.widths.map { width ->
                Upload(width, rasterize(svg, sheet.columns * width, rows * width / sheet.ratio))
            }, geometry(tiles, ids), if (sheet == drawings) nativeSources(tiles, ids) else emptyMap(), parts)
        }
    }

    private fun svgRoot(bytes: ByteArray): Element {
        val factory = DocumentBuilderFactory.newInstance()
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
        factory.setAttribute("http://www.oracle.com/xml/jaxp/properties/maxElementDepth", 64)
        return factory.newDocumentBuilder().parse(bytes.inputStream()).documentElement
    }

    private fun geometry(bytes: ByteArray) = geometry(svgRoot(bytes), null)

    private fun geometry(sheet: Element, ids: List<String>?, defaultStroke: String = "",
                         defaultWeight: Double = 1.0): Map<String, List<Stroke>> {
        val stroke = sheet.getAttribute("stroke").ifEmpty { defaultStroke }
        val weight = sheet.getAttribute("stroke-width").toDoubleOrNull() ?: defaultWeight
        val selected = ids?.toHashSet()
        return elements(sheet).filter { it.hasAttribute("id") && (selected == null || it.getAttribute("id") in selected) }.associate { graphic ->
            graphic.getAttribute("id") to buildList { collect(graphic, stroke, weight, null, Displacement.NONE, this) }
        }
    }

    private fun nativeSources(sheet: Element, ids: List<String>): Map<String, ByteArray> {
        val shared = elements(sheet).filter { it.tagName == "defs" || it.tagName == "style" }.toList()
        val transformer = TransformerFactory.newInstance().newTransformer()
        val selected = ids.toHashSet()
        return elements(sheet).filter { it.getAttribute("id") in selected }.associate { element ->
            val root = sheet.cloneNode(false) as Element
            root.setAttribute("viewBox", "0 0 256 128")
            root.setAttribute("width", "256")
            root.setAttribute("height", "128")
            root.setAttribute("xmlns:uge", "urn:uge")
            shared.forEach { root.appendChild(it.cloneNode(true)) }
            val tile = element.cloneNode(true) as Element
            // The outer translation belongs to the packed atlas. Transforms inside the tile belong to the drawing.
            tile.removeAttribute("transform")
            for (part in elements(tile).toList()) {
                val layer = layer(part, part.getAttribute("stroke"))
                val group = root.ownerDocument.createElement("g")
                group.setAttribute("uge:bind-opacity", "stc.layer.$layer")
                tile.replaceChild(group, part)
                group.appendChild(part)
            }
            root.appendChild(tile)
            val bytes = ByteArrayOutputStream()
            transformer.transform(DOMSource(root), StreamResult(bytes))
            element.getAttribute("id") to bytes.toByteArray()
        }
    }

    fun releaseWorkspace() {
        nativeDrawings.values.forEach(DynamicSvg::close)
        nativeDrawings.clear()
    }

    private fun vectorDrawing(id: String): DynamicSvg? {
        nativeDrawings[id]?.let { return it }
        if (nativeUnavailable || id in nativeFailures) return null
        val source = nativeSources[id] ?: return null
        return try {
            StarLifterProfile.begin("stellar.research.svg.parse", false).use {
                DynamicSvg.compile(source.inputStream(), false)
            }.also { svg ->
                if (nativeDrawings.size >= 4) {
                    val oldest = nativeDrawings.entries.iterator()
                    oldest.next().value.close()
                    oldest.remove()
                }
                nativeDrawings[id] = svg
            }
        } catch (error: IOException) {
            nativeUnavailable = true
            GTDishanhaiMod.LOGGER.debug("Native stellar engineering SVG is unavailable", error)
            null
        } catch (error: LinkageError) {
            nativeUnavailable = true
            GTDishanhaiMod.LOGGER.debug("Native stellar engineering SVG linkage is unavailable", error)
            null
        } catch (error: IllegalArgumentException) {
            nativeFailures.add(id)
            GTDishanhaiMod.LOGGER.warn("Unable to compile stellar engineering plate {}", id, error)
            null
        }
    }

    private fun elements(element: Element) = (0 until element.childNodes.length).asSequence()
        .mapNotNull { element.childNodes.item(it) as? Element }

    private fun collect(element: Element, inheritedStroke: String, inheritedWidth: Double, inheritedLayer: Int?,
                        inheritedDisplacement: Displacement, result: MutableList<Stroke>) {
        val stroke = element.getAttribute("stroke").ifEmpty { inheritedStroke }
        val weight = element.getAttribute("stroke-width").toDoubleOrNull() ?: inheritedWidth
        val layer = element.getAttribute("data-motion").toIntOrNull() ?: inheritedLayer
        val reveal = layer ?: layer(element, stroke)
        val displacement = if (!element.hasAttribute("data-explode")) inheritedDisplacement else {
            val axes = element.getAttribute("data-explode").trim().split(Regex("\\s+")).mapNotNull(String::toDoubleOrNull)
            // Positive horizontal scale preserves path winding, subpaths and intersections.
            if (axes.size == 3 && axes.all(Double::isFinite) && axes[2] > -1.0)
                Displacement(axes[0], axes[1], axes[2])
            else Displacement.NONE
        }
        val shape = when (element.tagName) {
            "path" -> path(element.getAttribute("d"))
            "circle" -> {
                val radius = element.getAttribute("r").toDouble()
                Ellipse2D.Double(element.getAttribute("cx").toDouble() - radius,
                    element.getAttribute("cy").toDouble() - radius, radius * 2, radius * 2)
            }
            else -> null
        }
        if (shape != null && stroke.startsWith('#') && stroke.length == 7) {
            val color = stroke.substring(1).toIntOrNull(16)
            if (color != null) {
                flatten(shape, color or 0xff000000.toInt(), weight, reveal, displacement)?.let { base ->
                    val target = element.getAttribute("data-target")
                    val morph = if (target.isEmpty()) null else flatten(path(target), base.color, weight, reveal, displacement)
                        ?.segments?.takeIf { it.size == base.segments.size }
                    result.add(if (morph == null) base else base.copy(morph = morph))
                }
            }
        }
        elements(element).forEach { collect(it, stroke, weight, layer, displacement, result) }
    }

    private fun layer(element: Element, stroke: String): Int =
        element.getAttribute("data-motion").toIntOrNull()?.takeIf { it in 0..3 } ?: when (stroke) {
            "#41677b" -> 0
            "#caaf76" -> 3
            else -> if (element.getAttribute("fill") == "none") 2 else 1
        }

    private fun path(commands: String) = Path2D.Double().also { path ->
        val history = BuildHistory()
        PathParser(commands).parsePathCommand().forEach { it.appendPath(path, history) }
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
        return if (length > 0) Stroke(lines.toDoubleArray(), length, color, weight, reveal, displacement, null) else null
    }

    private fun rasterize(svg: SVGDocument, width: Int, height: Int): BufferedImage {
        val image = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
        val graphics = image.createGraphics()
        try {
            graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            graphics.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE)
            svg.render(null, graphics, ViewBox(0f, 0f, width.toFloat(), height.toFloat()))
        } finally {
            graphics.dispose()
        }
        return image
    }

    private fun nativePixels(image: BufferedImage): NativeImage {
        val width = image.width
        val pixels = NativeImage(width, image.height, false)
        try {
            val data = (image.raster.dataBuffer as DataBufferInt).data
            var index = 0
            for (y in 0 until image.height) for (x in 0 until width) {
                val color = data[index++]
                pixels.setPixelRGBA(x, y,
                    color and 0xff00ff00.toInt() or ((color and 255) shl 16) or ((color ushr 16) and 255))
            }
            return pixels
        } catch (failure: Throwable) {
            pixels.close()
            throw failure
        }
    }

    fun icon(g: GuiGraphics, id: String, x: Double, y: Double, size: Double) {
        val index = iconIds[id] ?: return
        submit(g, icons, iconIds.size, resolution(icons, size), index, x, y, size, size, 255)
    }

    fun hasIcon(id: String) = id in iconIds

    fun iconPath(g: GuiGraphics, id: String, x: Double, y: Double, size: Double, opacity: Int,
                 trim: Double): Boolean {
        val paths = iconGeometry[id]?.takeUnless(List<Stroke>::isEmpty) ?: return false
        drawPaths(g, paths, x, y, size / 64, 1.0, opacity, 0.0, trim = trim, feathered = true)
        return true
    }

    fun seal(g: GuiGraphics, x: Double, y: Double, size: Double, reveal: Double, opacity: Int) {
        for ((index, layer) in sealLayers.withIndex()) {
            val paths = mark[layer] ?: continue
            val trim = ((reveal - index * .11) / .56).coerceIn(0.0, 1.0)
            val tint = if (layer == "accent" || layer == "outer_frame") 0xffefd39a.toInt() else 0xffa4e5f4.toInt()
            drawPaths(g, paths, x - size / 2, y - size / 2, size / 1024, 1.0, opacity, 0.0,
                tint = StellarResearchGraphRenderer.alpha(tint, opacity), trim = trim, feathered = true)
        }
    }

    private val sealLayers = listOf("outer_frame", "central_axis", "secondary_orbit", "core", "accent")

    fun schematic(technology: String, module: String) = if (technology in drawingIds) technology else module
    fun hasDrawing(id: String) = id in drawingIds
    fun parts(id: String) = drawingParts[id].orEmpty()

    /** Only the visible, telemetry-driven flow uses the general-purpose native SVG renderer. */
    fun flow(g: GuiGraphics, clip: ResearchArea, frame: ResearchArea, seconds: Double, active: Boolean) {
        val intersection = frame.intersect(clip) ?: return
        if (flow == null) {
            val bytes = flowSource
            flowSource = null
            if (bytes != null) try {
                flow = DynamicSvg.compile(bytes.inputStream(), false).also { scene ->
                    if (scene.diagnostics().isNotEmpty())
                        GTDishanhaiMod.LOGGER.warn("Stellar research flow SVG: {}", scene.diagnostics())
                }
            } catch (error: IOException) {
                GTDishanhaiMod.LOGGER.warn("Unable to compile stellar research flow SVG", error)
            } catch (error: LinkageError) {
                GTDishanhaiMod.LOGGER.warn("Stellar research native SVG backend unavailable", error)
            }
        }
        val drawn = flow?.draw(g, seconds, frame.left.toFloat(), frame.top.toFloat(), frame.width.toFloat(), frame.height.toFloat(),
            intersection.left.toInt(), intersection.top.toInt(), intersection.right.toInt(), intersection.bottom.toInt(),
            if (active) FLOW_ACTIVE else FLOW_IDLE) == true
        if (!drawn) {
            val ink = ResearchInk(g)
            val y = frame.cy
            val left = frame.left + 8
            val right = frame.right - 8
            ink.line(left, y, right, y, 0xff526c7a.toInt(), 1.0)
            ink.mark(left, y, 2.2, 0xff829ca8.toInt())
            ink.mark(frame.cx, y, 2.8, 0xffa7c0c5.toInt())
            ink.mark(right, y, 2.2, 0xff829ca8.toInt())
            if (active) ink.mark(left + (right - left) * (seconds / 2.4).coerceIn(0.0, 1.0), y, 1.5, 0xffc4e2d8.toInt())
        }
    }

    private val FLOW_ACTIVE = mapOf("flow.active" to 1.0)
    private val FLOW_IDLE = mapOf("flow.active" to 0.0)

    fun calibration(g: GuiGraphics, viewport: ResearchArea, seconds: Double, activity: Float, risk: Float, opacity: Float) {
        val svg = vectorDrawing("stellar_calibration") ?: return
        val width = minOf(viewport.width * .40, viewport.height * 1.3, 242.0).toFloat()
        if (width < 54) return
        val height = width / 3
        val x = viewport.right.toFloat() - width - 9
        val y = viewport.bottom.toFloat() - height - 8
        svg.draw(g, seconds, x, y, width, height, viewport.left.toInt(), viewport.top.toInt(),
            viewport.right.toInt(), viewport.bottom.toInt(), mapOf("optics.frame" to opacity,
                "optics.signal" to activity.coerceIn(0f, 1f), "optics.risk" to risk.coerceIn(0f, 1f)))
    }

    fun canExplode(id: String) = drawingGeometry[id]?.any { it.displacement != Displacement.NONE } == true

    fun control(g: GuiGraphics, id: String, x: Double, y: Double, size: Double, color: Int, opening: Double,
                reveal: Double = 1.0): Boolean {
        val paths = controlGeometry[id]?.takeUnless(List<Stroke>::isEmpty) ?: return false
        drawPaths(g, paths, x, y, size / 24, reveal, color ushr 24, opening, 12.0, color)
        return true
    }

    fun drawing(g: GuiGraphics, id: String, x: Double, y: Double, width: Double, clip: ResearchArea? = null,
                progress: Double = 1.0, exploded: Double = 0.0, vector: Boolean = false, layers: Int = ALL_LAYERS): Boolean {
        val index = drawingIds[id] ?: return false
        if (clip == null || ResearchArea(x, y, x + width, y + width / 2).overlaps(clip)) {
            if (vector && clip != null && progress >= 1.0 && exploded <= 0.0 &&
                vectorDrawing(id)?.draw(g, 0.0, x.toFloat(), y.toFloat(), width.toFloat(), (width / 2).toFloat(),
                    clip.left.toInt(), clip.top.toInt(), clip.right.toInt(), clip.bottom.toInt(), nativeLayers[layers]) == true) return true
            val geometry = drawingGeometry[id]
            val scale = Minecraft.getInstance().window.guiScale
            val aboveAtlas = width * scale > drawings.widths.last()
            if (layers == ALL_LAYERS && ((progress >= 1.0 && exploded <= 0.0 && !aboveAtlas) || geometry.isNullOrEmpty())) {
                submit(g, drawings, drawingIds.size, resolution(drawings, width), index, x, y, width, width / 2, 255)
            } else if (!geometry.isNullOrEmpty()) {
                val underlay = if (layers != ALL_LAYERS) 0 else ((if (aboveAtlas) 80 else 255) *
                    ((progress - .70) / .30).coerceIn(0.0, 1.0) * (1.0 - exploded)).toInt()
                if (underlay > 0)
                    submit(g, drawings, drawingIds.size, resolution(drawings, width), index, x, y, width, width / 2, underlay)
                drawPaths(g, geometry, x, y, width / 256, progress, 255 - underlay, exploded, layers = layers)
            }
        }
        return true
    }

    private fun drawPaths(g: GuiGraphics, strokes: List<Stroke>, x: Double, y: Double, scale: Double,
                          progress: Double, alpha: Int, exploded: Double, center: Double = 128.0, tint: Int? = null,
                          layers: Int = ALL_LAYERS, trim: Double = 1.0, feathered: Boolean = false) {
        if (alpha <= 0 || trim <= 0.0) return
        var ink: ResearchInk? = null
        val featheredInk = if (feathered) StellarEngineeringArt.vector(g) else null
        val minimumWeight = .85 / Minecraft.getInstance().window.guiScale
        for (stroke in strokes) {
            if (layers and (1 shl stroke.reveal) == 0) continue
            var remaining = stroke.length * ((progress - stroke.reveal * .13) * 2.5).coerceIn(0.0, 1.0) * trim
            if (remaining <= 0.0) continue
            val segments = stroke.segments
            val color = tint ?: StellarResearchGraphRenderer.alpha(stroke.color, alpha)
            val weight = (stroke.weight * scale).coerceAtLeast(minimumWeight)
            val horizontal = 1.0 + stroke.displacement.stretch * exploded
            val originX = x + (stroke.displacement.x * exploded + center * (1.0 - horizontal)) * scale
            val originY = y + stroke.displacement.y * exploded * scale
            val widthScale = horizontal * scale
            for (i in segments.indices step 5) {
                if (remaining <= 0) break
                val step = segments[i + 4]
                val fraction = minOf(1.0, remaining / step)
                val shape = stroke.morph
                val left = if (shape == null) segments[i] else segments[i] + (shape[i] - segments[i]) * exploded
                val top = if (shape == null) segments[i + 1] else segments[i + 1] + (shape[i + 1] - segments[i + 1]) * exploded
                val right = if (shape == null) segments[i + 2] else segments[i + 2] + (shape[i + 2] - segments[i + 2]) * exploded
                val bottom = if (shape == null) segments[i + 3] else segments[i + 3] + (shape[i + 3] - segments[i + 3]) * exploded
                val startX = originX + left * widthScale
                val startY = originY + top * scale
                val endX = originX + (left + (right - left) * fraction) * widthScale
                val endY = originY + (top + (bottom - top) * fraction) * scale
                if (featheredInk == null) {
                    val painter = ink ?: ResearchInk(g).also { ink = it }
                    painter.line(startX, startY, endX, endY, color, weight)
                } else {
                    featheredInk.line(startX.toFloat(), startY.toFloat(), endX.toFloat(), endY.toFloat(),
                        color, (weight * .8).toFloat())
                }
                remaining -= step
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

    private fun texture(sheet: Sheet, width: Int, slot: Int = atlasSlots.current) = location("star_lifter/${sheet.file}_${width}_$slot")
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
