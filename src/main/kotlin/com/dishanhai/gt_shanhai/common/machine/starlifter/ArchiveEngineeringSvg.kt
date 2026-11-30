package com.dishanhai.gt_shanhai.common.machine.starlifter

import com.dishanhai.gt_shanhai.GTDishanhaiMod
import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterTerminalPreview
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterGeometry.Point
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterGeometry.Surface
import com.dishanhai.sh_better_ui.client.visual.DynamicSvg
import net.minecraft.Util
import java.util.concurrent.CompletableFuture
import org.joml.Quaternionf
import org.joml.Vector3f
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** Fixed inspection projection of the model's segmented shells and tier-gated rig. */
internal object ArchiveEngineeringSvg {
    private const val SPAN = 100f
    private const val CX = 151f
    private const val CY = 100f
    private const val DEPTH_SLICES = 16
    private const val TICKS = 160.0
    private val camera = Quaternionf().rotateX(.46f).rotateY(-.48f)

    private data class Paint(val depth: Int, val ring: Int, val gate: Int, val surface: Surface, val light: Boolean)
    internal data class Source(val svg: String, val parts: Map<String, StarLifterTerminalPreview.GuidePart>)
    internal data class Scene(val vector: DynamicSvg, val parts: Map<String, StarLifterTerminalPreview.GuidePart>)
    private var pending: CompletableFuture<Source>? = null
    private var compiled: Scene? = null
    var unavailable = false
        private set

    fun request() {
        if (!unavailable && pending == null && compiled == null) {
            pending = CompletableFuture.supplyAsync(::source, Util.backgroundExecutor())
        }
    }

    /** Native scenes are retained and shared across screens. Only SVG text generation runs off-thread. */
    fun scene(): Scene? {
        compiled?.let { return it }
        request()
        val ready = pending?.takeIf { it.isDone } ?: return null
        pending = null
        try {
            val source = ready.join()
            val scene = DynamicSvg.compile(source.svg.byteInputStream(), false)
            if (scene.diagnostics().isNotEmpty()) {
                GTDishanhaiMod.LOGGER.warn("UKN engineering projection: {}", scene.diagnostics())
            }
            return Scene(scene, source.parts).also { compiled = it }
        } catch (failure: Exception) {
            unavailable = true
            GTDishanhaiMod.LOGGER.warn("UKN engineering projection unavailable", failure)
        } catch (failure: LinkageError) {
            unavailable = true
            GTDishanhaiMod.LOGGER.warn("UKN vector backend unavailable", failure)
        }
        return null
    }

    internal fun resetBackendFailure() {
        unavailable = false
    }

    internal fun source(): Source {
        val geometry = mutableMapOf<Paint, StringBuilder>()
        val sections = mutableMapOf<Paint, StringBuilder>()
        val points = Array(4) { Vector3f() }
        val orientations = StarLifterGeometry.RINGS.map { camera.mul(it.orientation(TICKS), Quaternionf()) }
        for ((index, rotation) in orientations.withIndex()) {
            fun trace(gate: Int, surface: Surface, a: Point, b: Point, c: Point, d: Point, rig: Boolean) {
                project(rotation, a, points[0])
                project(rotation, b, points[1])
                project(rotation, c, points[2])
                project(rotation, d, points[3])
                val cut = Paint(0, index, gate, surface, true)
                if (points.any { it.z < 0 } && points.any { it.z >= 0 }) {
                    val crossSection = sections.getOrPut(cut, ::StringBuilder)
                    var first = true
                    for (i in points.indices) {
                        val start = points[i]
                        val end = points[(i + 1) % points.size]
                        if ((start.z < 0) == (end.z < 0)) continue
                        val ratio = start.z / (start.z - end.z)
                        crossSection.append(if (first) 'M' else 'L')
                        appendPoint(crossSection, start.x + (end.x - start.x) * ratio, start.y + (end.y - start.y) * ratio)
                        first = false
                    }
                }
                val area = (points[1].x - points[0].x) * (points[2].y - points[0].y) -
                    (points[1].y - points[0].y) * (points[2].x - points[0].x)
                if ((!rig && area <= .000004f) || (rig && area >= -.000004f)) return
                val depth = points.sumOf { it.z.toDouble() } / 4
                val slice = (depth * DEPTH_SLICES).toInt() + if (depth < 0) -1 else 1
                val key = Paint(slice, index, gate, surface, abs(area) > .00034f)
                val path = geometry.getOrPut(key, ::StringBuilder)
                for (i in points.indices) {
                    val point = points[if (rig) points.lastIndex - i else i]
                    path.append(if (i == 0) 'M' else 'L')
                    appendPoint(path, point.x, point.y)
                }
                path.append('Z')
            }
            StarLifterGeometry.ring(index) { surface, a, b, c, d -> trace(1, surface, a, b, c, d, false) }
            StarLifterTerminalPreview.archiveEquipment(index) { tier, surface, a, b, c, d -> trace(tier, surface, a, b, c, d, true) }
        }
        val parts = mutableMapOf<String, StarLifterTerminalPreview.GuidePart>()
        val svg = buildString {
            append("""<svg xmlns="http://www.w3.org/2000/svg" xmlns:uge="urn:uge" viewBox="0 0 302 200">
                <defs><radialGradient id="stellar-core">
                <stop offset="0" stop-color="#fff1bd"/><stop offset=".53" stop-color="#eaa553"/>
                <stop offset="1" stop-color="#6f371f"/></radialGradient>
                <radialGradient id="stellar-blue"><stop offset="0" stop-color="#f6feff"/>
                <stop offset=".55" stop-color="#79caff"/><stop offset="1" stop-color="#233a84"/></radialGradient>
                <radialGradient id="stellar-red"><stop offset="0" stop-color="#ffe5bd"/>
                <stop offset=".55" stop-color="#f88754"/><stop offset="1" stop-color="#722732"/></radialGradient>
                <clipPath id="stellar-slice"><circle cx="151" cy="100" r="43.5"/></clipPath></defs>
                <path fill="none" stroke="#294550" stroke-width=".65" d="M11 100H291M151 7V193 M22 40H280M22 160H280"/>
                <path fill="none" stroke="#547281" stroke-width=".8" pointer-events="none" d="M12 81V19H47M254 19H290V80M12 120v61h35m207 0h36v-61 M280 96l10 4-10 4"/>
                <circle cx="151" cy="100" r="49" fill="none" stroke="#966a47" stroke-width=".75" stroke-dasharray="2 5"/>
                """.trimIndent())
            fun bands(front: Boolean) {
                val faces = geometry.entries.filter { (it.key.depth > 0) == front }.sortedBy { it.key.depth }
                for ((paint, path) in faces) {
                    val id = "surface-${parts.size}"
                    parts[id] = StarLifterTerminalPreview.GuidePart(paint.ring, paint.surface)
                    val default = if (paint.gate == 1) 1 else 0
                    append("""<path id="$id" fill="${ink(paint)}" opacity="$default" uge:bind-opacity="ring.${paint.ring}.${paint.gate}" d="$path"/>""")
                }
            }
            append("""<g uge:bind-opacity="view.assembly">""")
            bands(false)
            val radius = StarLifterGeometry.STAR_RADIUS * SPAN
            append("""<circle cx="151" cy="100" r="$radius" fill="url(#stellar-core)" stroke="#edbc7a" stroke-width="1"/>
                <circle cx="151" cy="100" r="$radius" fill="url(#stellar-blue)" opacity="0" uge:bind-opacity="stellar.cool"/>
                <circle cx="151" cy="100" r="$radius" fill="url(#stellar-red)" opacity="0" uge:bind-opacity="stellar.warm"/>
                <g uge:bind-opacity="ring.0.1">""")
            val collector = orientations[StarLifterGeometry.COLLECTOR]
            val faultMarkers = StringBuilder()
            for (node in 0 until StarLifterGeometry.COLLECTOR_COUNT) {
                val angle = StarLifterGeometry.collectorFaceAngle(node)
                val ray = collector.transform(Vector3f(cos(angle).toFloat(), 0f, sin(angle).toFloat()))
                val inlet = StarLifterGeometry.collectorFaceRadius().toFloat()
                val surface = StarLifterGeometry.STAR_RADIUS.toFloat()
                if (ray.z >= 0) {
                    val cable = buildString {
                        append('M')
                        appendPoint(this, ray.x * surface, ray.y * surface)
                        append('L')
                        appendPoint(this, ray.x * inlet, ray.y * inlet)
                    }
                    append("""<g opacity="0" uge:bind-opacity="stellar.running"><path d="$cable" fill="none" pointer-events="none"
                        stroke="#a8f1f2" stroke-width="1.6" stroke-dasharray="3 5">
                        <animate attributeName="stroke-dashoffset" from="8" to="0" dur="1.3s" repeatCount="indefinite"/></path></g>""")
                }
                faultMarkers.append("""<circle cx="${CX + ray.x * inlet * SPAN}" cy="${CY - ray.y * inlet * SPAN}"
                    r="2.6" fill="none" stroke="#ff987e" stroke-width="1" pointer-events="none" opacity="0" uge:bind-opacity="fault.$node"/>""")
            }
            append("</g>")
            bands(true)
            append("""<g uge:bind-opacity="ring.0.1">$faultMarkers</g>""")
            for ((i, rotation) in orientations.withIndex()) {
                val radiusAtRing = StarLifterGeometry.RINGS[i].radius().toFloat()
                val direction = if (StarLifterGeometry.RINGS[i].spatialPeriod() +
                    StarLifterGeometry.RINGS[i].rimPeriod() < 0) -1 else 1
                val lap = buildString {
                    for (step in 0..96) {
                        val angle = (step / 96.0) * 2 * Math.PI * direction
                        val point = rotation.transform(Vector3f(radiusAtRing * cos(angle).toFloat(), 0f,
                            radiusAtRing * sin(angle).toFloat()))
                        append(if (step == 0) 'M' else 'L')
                        appendPoint(this, point.x, point.y)
                    }
                }
                append("""<g uge:bind-opacity="ring.$i.1"><g opacity="0" uge:bind-opacity="stellar.running">
                    <circle r="2.15" fill="#b4fff4" pointer-events="none"><animateMotion dur="${6 + i * 2}s"
                    path="$lap" repeatCount="indefinite"/></circle></g></g>""")
            }
            append("""</g><g opacity="0" uge:bind-opacity="view.section">
                <circle cx="151" cy="100" r="$radius" fill="#2b2526" stroke="#c7986d" stroke-width=".85"/>
                <path d="M127 134l56-56m-49 61 56-56m-46 57 46-46m-28 45 28-28m-77 12 56-56m-57 45 45-45"
                    fill="none" stroke="#7f594a" stroke-width=".8" pointer-events="none" clip-path="url(#stellar-slice)"/>""")
            for ((paint, path) in sections) {
                val id = "section-${parts.size}"
                parts[id] = StarLifterTerminalPreview.GuidePart(paint.ring, paint.surface)
                val default = if (paint.gate == 1) 1 else 0
                append("""<path id="$id" fill="none" stroke="${ink(paint.copy(depth = 1))}" stroke-width="1.45"
                    opacity="$default" uge:bind-opacity="ring.${paint.ring}.${paint.gate}" d="$path"/>""")
            }
            append("</g>")
            append("</svg>")
        }
        return Source(svg, parts)
    }

    private fun project(rotation: Quaternionf, point: Point, destination: Vector3f) {
        rotation.transform(destination.set(point.x().toFloat(), point.y().toFloat(), point.z().toFloat()))
    }

    private fun appendPoint(path: StringBuilder, x: Float, y: Float) {
        // A tenth of a unit bounds path data while retaining detail at fullscreen scale.
        path.append(((CX + x * SPAN) * 10).roundToInt() / 10.0).append(' ')
            .append(((CY - y * SPAN) * 10).roundToInt() / 10.0)
    }

    private fun ink(paint: Paint): String = when (paint.surface) {
        Surface.BEAM -> if (paint.light) "#7195a4" else "#345764"
        Surface.ARMOR -> if (paint.depth > 0) "#34536d" else "#253747"
        Surface.CERAMIC -> if (paint.gate >= 3) "#a39ed0" else "#8ea7b6"
        Surface.SOCKET -> "#4a7084"
        Surface.CONDUIT -> if (paint.depth > 0) "#69d9df" else "#428b95"
        Surface.MAGNET -> if (paint.depth > 0) "#d9ac67" else "#805e38"
        Surface.EXTRACTOR -> "#efc587"
        Surface.STELLAR -> "#f1db9c"
    }
}
