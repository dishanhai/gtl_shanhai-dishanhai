// Author: dishanhai
package com.dishanhai.gt_shanhai.common.machine.starlifter

import com.dishanhai.gt_shanhai.GTDishanhaiMod
import com.dishanhai.gt_shanhai.client.branding.BrandClient
import com.dishanhai.gt_shanhai.client.guide.KnowledgeAccess
import com.dishanhai.gt_shanhai.common.branding.BrandRegistry
import com.dishanhai.gt_shanhai.common.branding.BrandRegistry.Asset
import com.dishanhai.gt_shanhai.common.machine.starlifter.NexusSequence.Companion.mix
import com.dishanhai.gt_shanhai.common.machine.starlifter.NexusSequence.Companion.section
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarResearchGraphRenderer.Companion.CIRCLE
import com.dishanhai.sh_better_ui.client.gui.scaled.VisualReveal
import com.dishanhai.sh_better_ui.client.visual.DynamicSvg
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.packs.resources.ResourceManager
import net.minecraft.server.packs.resources.SimplePreparableReloadListener
import net.minecraft.util.profiling.ProfilerFiller
import org.w3c.dom.Element
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.roundToInt
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveDesign as D

/** Resource preparation compiles the actual group mark. Sampling only changes time and opacity. */
object NexusArtwork : SimplePreparableReloadListener<NexusArtwork.Prepared>() {
    class Prepared internal constructor(internal val mark: DynamicSvg?, internal val version: String?)
    private var current = Prepared(null, null)
    internal val version get() = current.version
    private val brand = BrandRegistry.GROUP
    private val logo = brand.asset(Asset.MARK)
    private val versionId = ResourceLocation(GTDishanhaiMod.MOD_ID, "ukn/version.txt")

    override fun prepare(manager: ResourceManager, profiler: ProfilerFiller): Prepared {
        val version = try {
            manager.open(versionId).use { it.readNBytes(128).toString(Charsets.UTF_8).trim() }
                .takeIf { it.matches(Regex("[a-zA-Z0-9._-]{1,48}")) }
        } catch (error: java.io.IOException) {
            GTDishanhaiMod.LOGGER.warn("Could not read UKN knowledge version {}", versionId, error)
            null
        }
        val mark = try {
            manager.open(logo).use { DynamicSvg.compile(animatedMark(it.readNBytes(65_537)).byteInputStream(), false) }
        } catch (error: Exception) {
            GTDishanhaiMod.LOGGER.warn("Could not prepare UKN vector mark {}", logo, error)
            null
        } catch (error: LinkageError) {
            GTDishanhaiMod.LOGGER.warn("UKN vector backend unavailable", error)
            null
        }
        return Prepared(mark, version)
    }

    override fun apply(prepared: Prepared, resources: ResourceManager, profiler: ProfilerFiller) {
        val old = current
        current = prepared
        old.mark?.close()
    }

    internal fun animatedMark(source: ByteArray): String {
        require(source.size <= 65_536)
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
            setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "")
            setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "")
        }
        val root = factory.newDocumentBuilder().parse(source.inputStream()).documentElement
        require(root.localName == "svg" && root.getAttribute("viewBox").trim() == "0 0 1024 1024")
        val layers = (0 until root.childNodes.length).mapNotNull { root.childNodes.item(it) as? Element }
        val primary = "#%06x".format(brand.ink)
        val accent = "#%06x".format(brand.highlight)
        return buildString {
            append("""<svg xmlns="http://www.w3.org/2000/svg" xmlns:uge="urn:uge" viewBox="0 0 1024 1024" fill-rule="evenodd"><g uge:bind-opacity="opacity">""")
            for (layer in layers) {
                val id = layer.getAttribute("id")
                val (offset, rotation) = when (id) {
                    "central_axis" -> 0 to 0
                    "core" -> 55 to 0
                    "outer_frame" -> 95 to 10
                    "secondary_orbit" -> 125 to -17
                    "primary_orbit" -> 155 to 16
                    "accent" -> 225 to 4
                    else -> continue
                }
                val paths = layer.getElementsByTagNameNS("http://www.w3.org/2000/svg", "path")
                val fill = if (id == "accent") accent else primary
                append("""<g id="$id" transform="translate(512 512)"><g>""")
                if (rotation != 0) append("""<animateTransform attributeName="transform" type="rotate" values="$rotation;0" begin="${offset}ms" dur="420ms" fill="freeze" calcMode="spline" keyTimes="0;1" keySplines=".18 .03 .25 1"/>""")
                if (id == "core") append("""<animateTransform attributeName="transform" type="scale" values=".58 .58;1.06 1.06;1 1" begin="${offset}ms" dur="420ms" fill="freeze" calcMode="spline" keyTimes="0;.72;1" keySplines=".19 .1 .28 1;.3 0 .5 1"/>""")
                append("""<g transform="translate(-512 -512)">""")
                for (index in 0 until paths.length) {
                    val geometry = (paths.item(index) as Element).getAttribute("d")
                    require(geometry.matches(Regex("[MmZzLlHhVvCcSsQqTtAaEe0-9+.,\\s-]+")))
                    append("""<path d="$geometry" fill="$fill" opacity="0"><animate attributeName="opacity" values="0;1" begin="${offset + 185}ms" dur="245ms" fill="freeze"/></path>""")
                    append("""<path d="$geometry" fill="none" stroke="#73d8f1" stroke-width="7" opacity="0" pathLength="100" stroke-dasharray="100 100" stroke-dashoffset="100">""")
                    append("""<animate attributeName="opacity" values="0;.94;.78;0" keyTimes="0;.1;.61;1" begin="${offset}ms" dur="460ms" fill="freeze"/>""")
                    append("""<animate attributeName="stroke-dashoffset" values="100;0" begin="${offset}ms" dur="350ms" fill="freeze" calcMode="spline" keyTimes="0;1" keySplines=".2 .1 .22 1"/></path>""")
                }
                append("</g></g></g>")
            }
            append("</g></svg>")
        }
    }

    internal fun mark(g: GuiGraphics, x: Float, y: Float, size: Float, time: Double, opacity: Float) {
        if (opacity <= .006f) return
        val drawn = current.mark?.draw(g, time, x, y, size, size, 0, 0, g.guiWidth(), g.guiHeight(),
            mapOf("opacity" to opacity)) == true
        if (!drawn) BrandClient.drawAnimated(g, brand, x, y, size, (time / .7).toFloat(), opacity)
    }
}

internal object NexusOpeningArt {
    private val topology = arrayOf(
        floatArrayOf(0f, 0f), floatArrayOf(-.46f, -.24f), floatArrayOf(.44f, -.24f),
        floatArrayOf(-.57f, .28f), floatArrayOf(.53f, .30f), floatArrayOf(-.79f, -.38f),
        floatArrayOf(.78f, -.42f), floatArrayOf(-.88f, .11f), floatArrayOf(.86f, .08f),
        floatArrayOf(-.32f, .51f), floatArrayOf(.32f, .52f), floatArrayOf(.03f, -.55f)
    )
    private val links = arrayOf(
        intArrayOf(0, 1), intArrayOf(0, 2), intArrayOf(0, 3), intArrayOf(0, 4), intArrayOf(1, 5),
        intArrayOf(2, 6), intArrayOf(3, 7), intArrayOf(4, 8), intArrayOf(3, 9), intArrayOf(4, 10),
        intArrayOf(1, 11), intArrayOf(2, 11), intArrayOf(5, 7), intArrayOf(6, 8)
    )

    fun atmosphere(g: GuiGraphics, frame: NexusSequence.Frame, light: Boolean, intensity: Float) {
        if (frame.art <= 0f || intensity <= 0f) return
        val t = frame.film
        val w = g.guiWidth()
        val h = g.guiHeight()
        val level = frame.art * intensity
        val cx = w / 2f
        val cy = h * .44f
        val reach = minOf(w * .49f, h * .75f)
        val grid = (26f * level).roundToInt()
        if (!light) VisualReveal.drawRadialGradient(g, 0, 0, w, h, .5f, .44f,
            D.alpha(0x50447d9f, level), 0x00040c17)
        val start = section(t, 0, 450)
        val interval = if (light) 48 else 32
        val gridInk = D.alpha(0xff649ab8.toInt(), grid / 255f)
        for (x in w / 2 % interval until w step interval) {
            g.fill(x, (cy * (1 - start)).roundToInt(), x + 1, mix(cy, h.toFloat(), start).roundToInt(), gridInk)
        }
        for (y in h / 2 % interval until h step interval) {
            g.fill((cx * (1 - start)).roundToInt(), y, mix(cx, w.toFloat(), start).roundToInt(), y + 1, gridInk)
        }

        val ink = ResearchInk(g)
        val pulse = section(t, 180, 520)
        if (pulse < 1f) ink.outline(CIRCLE, cx.toDouble(), cy.toDouble(), 3.0 + 34 * pulse,
            D.alpha(D.CYAN, .46f * (1f - pulse) * level), .7)
        ink.mark(cx.toDouble(), cy.toDouble(), 1.3 + 1.1 * start, D.alpha(D.CYAN, level * (1f - section(t, 500, 790))))
        val network = section(t, 1150, 1830)
        if (network <= 0f) return
        val visible = if (light) 8 else links.size
        val fade = level * (1f - section(t, 2480, 3290))
        for (i in 0 until visible) {
            val edge = links[i]
            val from = topology[edge[0]]
            val to = topology[edge[1]]
            val pull = section(t, 1150 + i * 23, 1440 + i * 28)
            if (pull <= 0f) continue
            val x = cx + from[0] * reach
            val y = cy + from[1] * reach
            val tx = cx + mix(from[0], to[0], pull) * reach
            val ty = cy + mix(from[1], to[1], pull) * reach
            ink.line(x.toDouble(), y.toDouble(), tx.toDouble(), ty.toDouble(), D.alpha(D.CYAN, .37f * fade), .7)
            ink.mark(tx.toDouble(), ty.toDouble(), 1.35, D.alpha(D.CYAN, .88f * fade))
            val flow = section(t, 1390 + i * 31, 1700 + i * 31)
            if (flow > 0f && flow < 1f) ink.mark(mix(x, tx, flow).toDouble(), mix(y, ty, flow).toDouble(),
                1.45, D.alpha(D.TEXT, fade * .84f))
        }
    }

    fun identity(g: GuiGraphics, font: Font, frame: NexusSequence.Frame, dockX: Float, dockY: Float,
                 dockSize: Float, intensity: Float) {
        val t = frame.film
        val side = minOf(g.guiWidth(), g.guiHeight()).times(.27f).coerceIn(30f, 118f)
        val x = (g.guiWidth() / 2f - side / 2f).roundToInt()
        val y = (g.guiHeight() * .44f - side / 2f).roundToInt()
        val opacity = frame.mark
        val settled = (1f - frame.dock)
        if (settled > 0f && opacity > 0f) {
            val logoTime = mix(.7f, ((t - 450f) / 1000f).coerceIn(0f, .7f), intensity * (1f - frame.dock))
            NexusArtwork.mark(g, mix(x.toFloat(), dockX, frame.dock), mix(y.toFloat(), dockY, frame.dock),
                mix(side, dockSize, frame.dock), logoTime.toDouble(), opacity)
        }
        val labelAlpha = section(t, 1850, 2120) * (1f - section(t, 2520, 2830)) * frame.art
        if (labelAlpha <= .02f) return
        val top = y + side.roundToInt() + 10
        fun label(key: String, y: Int, color: Int) {
            val caption = KnowledgeAccess.text(key)
            val span = minOf(font.width(caption), g.guiWidth() - 20).coerceAtLeast(1)
            D.label(g, font, caption, (g.guiWidth() - span) / 2, y, span, D.alpha(color, labelAlpha))
        }
        label("nexus.name", top, D.TEXT)
        label("nexus.name_en", top + 14, D.CYAN)
    }
}
